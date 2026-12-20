package uz.avtodiag.obd.modules

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import uz.avtodiag.obd.elm.Elm327
import uz.avtodiag.obd.obd.ActuatorPlan
import uz.avtodiag.obd.elm.ElmResponse
import uz.avtodiag.obd.elm.isOk
import uz.avtodiag.obd.obd.Dtc
import uz.avtodiag.obd.obd.DtcDecoder
import uz.avtodiag.obd.obd.EcuIdentity
import uz.avtodiag.obd.obd.IdField
import uz.avtodiag.obd.obd.Mode09
import uz.avtodiag.obd.obd.hexToBytes
import uz.avtodiag.obd.obd.toHex
import uz.avtodiag.obd.obd.IsoTpAssembler
import uz.avtodiag.obd.obd.u
import uz.avtodiag.obd.transport.TransportException

/** Adapter sekin GMLAN (SW-CAN) ni qo'llab-quvvatlamaydi (oddiy ELM327). */
class SwCanUnsupportedException : Exception("SW-CAN not supported by this adapter")

sealed interface ModuleResult {
    val module: EcuModule
    data class Ok(override val module: EcuModule, val protocol: DiagProtocol, val dtcs: List<Dtc>) : ModuleResult
    /** Blok javob bermadi (mavjud emas yoki boshqa shinada). */
    data class NoResponse(override val module: EcuModule) : ModuleResult
    /** Blok javob berdi, lekin so'rovni rad etdi. */
    data class Rejected(override val module: EcuModule, val nrc: Int) : ModuleResult
    data class Failed(override val module: EcuModule, val message: String) : ModuleResult
}

/**
 * Dvigateldan boshqa bloklarni (ABS, korobka, SRS, kuzov...) CAN orqali o'qish.
 * Faqat HS-CAN 500 kbit/s 11-bit (ELM protokol 6) qo'llab-quvvatlanadi.
 */
class ModuleScanner(private val elm: Elm327) {

    suspend fun readDtcs(module: EcuModule): ModuleResult = elm.exclusive {
        try {
            setup(this, module)
            var lastNrc: Int? = null
            for (p in module.protocols) {
                when (val r = readWith(this, module, p)) {
                    is Attempt.Success -> return@exclusive ModuleResult.Ok(module, p, r.dtcs)
                    is Attempt.Negative -> lastNrc = r.nrc
                    Attempt.Silent -> Unit
                }
            }
            if (lastNrc != null) ModuleResult.Rejected(module, lastNrc) else ModuleResult.NoResponse(module)
        } catch (e: CancellationException) {
            throw e
        } catch (e: TransportException) {
            throw e // ulanish uzildi — yuqorida "ulanish yo'qoldi" deb ko'rsatiladi
        } catch (e: Exception) {
            ModuleResult.Failed(module, e.message ?: e.javaClass.simpleName)
        } finally {
            restoreSafely(this)
        }
    }

    suspend fun clearDtcs(module: EcuModule, protocol: DiagProtocol): Boolean = elm.exclusive {
        try {
            setup(this, module)
            val (cmd, positive) = when (protocol) {
                DiagProtocol.UDS -> "14FFFFFF" to 0x54
                DiagProtocol.KWP2000 -> "14FF00" to 0x54
                DiagProtocol.GMLAN -> "04" to 0x44
            }
            val r = send(cmd, 8_000)
            if (r !is ElmResponse.Data) return@exclusive false
            if (messages(r, module).any { it.isNotEmpty() && it.u(0) == positive }) return@exclusive true
            // 7F xx 78 — "bajarilmoqda": o'chirish ko'p bloklarda bir necha soniya davom etadi.
            // ELM yakuniy javobni kutmay qolishi mumkin, shuning uchun biroz kutamiz;
            // haqiqiy natija keyin xatolarni qayta o'qish orqali tekshiriladi.
            val pending = IsoTpAssembler.assemble(r.lines).any { it.header == module.rxHex && it.data.size >= 3 && it.data.u(0) == 0x7F && it.data.u(2) == 0x78 }
            if (pending) { delay(3_000); true } else false
        } finally {
            restoreSafely(this)
        }
    }

    /**
     * Blok identifikatsiyasi: VIN va dastur raqamlari.
     * Avval UDS (22 F1xx), javob bo'lmasa — GM GMLAN (1A xx).
     */
    suspend fun readIdentity(module: EcuModule): EcuIdentity = elm.exclusive {
        val base = EcuIdentity(module.key, module.type, module.rxHex, responded = false)
        try {
            setup(this, module)
            val udsVin = readDid(this, module, "22F190", 0x62, 3)
            if (udsVin is Did.Value) {
                val details = UDS_DIDS.mapNotNull { (did, field) ->
                    (readDid(this, module, "22$did", 0x62, 3) as? Did.Value)?.let { field to text(it.data) }
                }
                return@exclusive base.copy(responded = true, vin = Mode09.ascii(udsVin.data), details = details, protocol = DiagProtocol.UDS)
            }
            val gmVin = readDid(this, module, "1A90", 0x5A, 2)
            if (gmVin is Did.Value) {
                val details = GM_DIDS.mapNotNull { (did, field) ->
                    (readDid(this, module, "1A$did", 0x5A, 2) as? Did.Value)?.let { field to gmNumber(it.data) }
                }
                return@exclusive base.copy(responded = true, vin = Mode09.ascii(gmVin.data), details = details, protocol = DiagProtocol.GMLAN)
            }
            // VIN berilmadi, lekin blok javob qaytardi (rad etdi) — blok mavjud
            base.copy(responded = udsVin is Did.Negative || gmVin is Did.Negative)
        } catch (e: CancellationException) {
            throw e
        } catch (e: TransportException) {
            throw e
        } catch (_: Exception) {
            base
        } finally {
            restoreSafely(this)
        }
    }

    /** Aktuator sinovi natijasi. */
    sealed interface ActuatorResult {
        data object Ok : ActuatorResult
        data object NoResponse : ActuatorResult
        data class Rejected(val command: String, val nrc: Int) : ActuatorResult
    }

    /**
     * Ijro qurilmasini (masalan, lampani) vaqtincha boshqarish. [holdMs] davomida ushlab turadi,
     * so'ng — xato yoki bekor qilinganda ham — [ActuatorPlan.stop] buyruqlari albatta yuboriladi.
     */
    suspend fun runActuator(
        module: EcuModule, plan: ActuatorPlan, holdMs: Long, log: (String) -> Unit,
    ): ActuatorResult = elm.exclusive {
        try {
            setup(this, module)
            for (cmd in plan.start) {
                val r = send(cmd, 3_000)
                log("> $cmd  ${describe(r, module)}")
                val msgs = (r as? ElmResponse.Data)?.let { messages(it, module) } ?: emptyList()
                val sid = cmd.substring(0, 2).toInt(16)
                if (msgs.none { it.isNotEmpty() && it.u(0) == sid + 0x40 }) {
                    val neg = msgs.firstOrNull { it.size >= 3 && it.u(0) == 0x7F && it.u(1) == sid }
                    return@exclusive if (neg != null) ActuatorResult.Rejected(cmd, neg.u(2)) else ActuatorResult.NoResponse
                }
            }
            var left = holdMs
            while (left > 0) {
                val step = minOf(1_500L, left)
                delay(step)
                left -= step
                if (left > 0) plan.keepAlive?.let { send(it, 1_000) }
            }
            ActuatorResult.Ok
        } finally {
            withContext(NonCancellable) {
                for (cmd in plan.stop) {
                    val r = runCatching { send(cmd, 3_000) }.getOrNull()
                    log("> $cmd  ${r?.let { describe(it, module) } ?: "-"}")
                }
            }
            restoreSafely(this)
        }
    }

    private fun describe(r: ElmResponse, m: EcuModule): String = when (r) {
        is ElmResponse.Data -> messages(r, m).joinToString(" | ") { it.toHex(" ") }.ifEmpty { "-" }
        else -> r.javaClass.simpleName
    }

    private sealed interface Did {
        class Value(val data: ByteArray) : Did
        data object Negative : Did
        data object Silent : Did
    }

    /** Bitta identifikatorni o'qish. [dataOffset] — javobda ma'lumot boshlanadigan joy. */
    private suspend fun readDid(ex: Elm327.Exclusive, m: EcuModule, cmd: String, positive: Int, dataOffset: Int): Did {
        val r = ex.send(cmd, 3_000)
        if (r !is ElmResponse.Data) return Did.Silent
        val req = cmd.hexToBytes()
        val msgs = messages(r, m)
        msgs.firstOrNull { msg ->
            msg.size > dataOffset && msg.u(0) == positive &&
                (1 until dataOffset).all { i -> msg.u(i) == req.u(i) }
        }?.let { return Did.Value(it.copyOfRange(dataOffset, it.size)) }
        if (msgs.any { it.size >= 3 && it.u(0) == 0x7F && it.u(1) == req.u(0) }) return Did.Negative
        return Did.Silent
    }

    /** Matn bo'lsa — matn, aks holda hex. */
    private fun text(b: ByteArray): String {
        val printable = b.count { it in 0x20..0x7E }
        return if (b.isNotEmpty() && printable >= b.size * 0.8) Mode09.ascii(b) else b.toHex("")
    }

    /** GM ehtiyot qism raqamlari odatda 4 baytli butun son (masalan 12345678). */
    private fun gmNumber(b: ByteArray): String =
        if (b.size == 4) ((b.u(0).toLong() shl 24) or (b.u(1).toLong() shl 16) or (b.u(2).toLong() shl 8) or b.u(3).toLong()).toString()
        else text(b)

    private sealed interface Attempt {
        data class Success(val dtcs: List<Dtc>) : Attempt
        data class Negative(val nrc: Int) : Attempt
        data object Silent : Attempt
    }

    companion object {
        /** Standart UDS identifikatorlari (ISO 14229-1). */
        val UDS_DIDS = listOf(
            "F187" to IdField.PART_NUMBER,
            "F188" to IdField.SW_NUMBER,
            "F189" to IdField.SW_VERSION,
            "F191" to IdField.HW_NUMBER,
            "F195" to IdField.SUPPLIER_SW,
        )
        /** GM GMLAN identifikatorlari (real avtomobilda tekshirilishi kerak). */
        val GM_DIDS = listOf(
            "C1" to IdField.GM_SW_MODULE,
            "CB" to IdField.GM_END_MODEL,
        )
    }

    private suspend fun setup(ex: Elm327.Exclusive, m: EcuModule) {
        if (m.bus == CanBus.SW) selectSwCan(ex) else ex.send("ATSP6")      // ISO 15765-4 CAN 11-bit 500 kbit/s
        ex.send("ATH1")       // sarlavhalar: qaysi blok javob berganini ko'rish
        ex.send("ATCAF1")
        ex.send("ATSH${m.txHex}")
        ex.send("ATCRA${m.rxHex}")
        // ISO-TP flow control nostandart manzillar uchun (ELM v1.4+; klonlarda "?" bo'lishi mumkin)
        ex.send("ATFCSH${m.txHex}")
        ex.send("ATFCSD300000")
        ex.send("ATFCSM1")
        ex.send(if (m.bus == CanBus.SW) "ATSTFF" else "ATST96")     // ~600 ms (sekin shinada ~1 s) javob kutish
    }

    /** STN chipini sekin GMLAN (SW-CAN 33.3 kbit/s, 11-bit, ISO 15765) protokoliga o'tkazish. */
    private suspend fun selectSwCan(ex: Elm327.Exclusive) {
        if (!ex.send("STP51").isOk) throw SwCanUnsupportedException()
        ex.send("STCSWM2") // SW-CAN qabul qilgich: oddiy rejim (ba'zi proshivkalarda "?" — e'tiborsiz)
    }

    // ---------------- Sekin GMLAN (OBDLink MX+ va boshqa STN adapterlar) ----------------

    /** Adapter chipi haqida ma'lumot: STN bo'lsa — nomi, oddiy ELM327 bo'lsa — null. */
    suspend fun stnInfo(): String? = elm.exclusive {
        val r = send("STI")
        val text = when (r) {
            is ElmResponse.Text -> r.text
            is ElmResponse.Data -> r.lines.joinToString(" ")
            else -> null
        }?.trim()
        text?.takeIf { it.contains("STN", ignoreCase = true) }?.let { chip ->
            val dev = (send("STDI") as? ElmResponse.Text)?.text?.trim()
            listOfNotNull(dev, chip).joinToString(" · ")
        }
    }

    /**
     * Sekin shinadagi bloklarni qidirish: har bir manzilga "3E" (tester present) yuboriladi.
     * Javob bergan (ijobiy 7E yoki rad etish 7F) manzil — blok mavjud.
     * @return topilgan bloklar; adapter SW-CAN'ni qo'llab-quvvatlamasa — [SwCanUnsupportedException]
     */
    suspend fun scanSwCan(range: IntRange = 0x240..0x25F, onProgress: (Int) -> Unit = {}): List<EcuModule> = elm.exclusive {
        val found = mutableListOf<EcuModule>()
        try {
            selectSwCan(this)
            send("ATH1")
            send("ATCAF1")
            send("ATST40") // ~250 ms
            for (tx in range) {
                onProgress(tx)
                val m = EcuModule(ModuleType.OTHER, tx, tx + 0x400, listOf(DiagProtocol.GMLAN, DiagProtocol.UDS), CanBus.SW)
                send("ATSH${m.txHex}")
                send("ATCRA${m.rxHex}")
                val r = send("3E", 1_000)
                if (r is ElmResponse.Data && messages(r, m).any { it.isNotEmpty() && (it.u(0) == 0x7E || it.u(0) == 0x7F) }) found += m
            }
            found
        } finally {
            restoreSafely(this)
        }
    }

    /**
     * Standart OBD holatiga qaytish: ATD barcha sozlamalarni tiklaydi.
     * O'qish bekor qilinganda (ekran yopildi) ham albatta bajariladi — aks holda adapter
     * blok rejimida (ATSH/ATCRA) qolib, keyingi dvigatel so'rovlari javobsiz qolardi.
     */
    private suspend fun restoreSafely(ex: Elm327.Exclusive) {
        withContext(NonCancellable) {
            runCatching {
                ex.send("ATD")
                for (c in listOf("ATE0", "ATL0", "ATS0", "ATH0", "ATSP0")) ex.send(c)
            }
        }
    }

    private fun messages(r: ElmResponse.Data, m: EcuModule): List<ByteArray> =
        IsoTpAssembler.assemble(r.lines)
            .filter { it.header == m.rxHex }
            .map { it.data }
            // 7F xx 78 = "javob tayyorlanmoqda" — keyingi xabarni kutamiz
            .filterNot { it.size >= 3 && it.u(0) == 0x7F && it.u(2) == 0x78 }

    private suspend fun readWith(ex: Elm327.Exclusive, m: EcuModule, p: DiagProtocol): Attempt = when (p) {
        DiagProtocol.UDS -> isoTpRequest(ex, m, "1902FF", 0x59, 0x19) { DtcDecoder.parseUds(it, m.type.name) }
        DiagProtocol.KWP2000 -> isoTpRequest(ex, m, "1800FF00", 0x58, 0x18) { DtcDecoder.parseKwp(it, m.type.name) }
        DiagProtocol.GMLAN -> gmlanRequest(ex, m)
    }

    private suspend fun isoTpRequest(
        ex: Elm327.Exclusive, m: EcuModule, cmd: String, positive: Int, sid: Int,
        parse: (ByteArray) -> List<Dtc>,
    ): Attempt {
        val r = ex.send(cmd, 6_000)
        if (r !is ElmResponse.Data) return Attempt.Silent
        val msgs = messages(r, m)
        msgs.firstOrNull { it.isNotEmpty() && it.u(0) == positive }?.let { return Attempt.Success(parse(it)) }
        msgs.firstOrNull { it.size >= 3 && it.u(0) == 0x7F && it.u(1) == sid }?.let { return Attempt.Negative(it.u(2)) }
        return Attempt.Silent
    }

    /**
     * GMLAN $A9 $81: blok har bir xatoni alohida UUDT kadrida (0x5xx) yuboradi,
     * ISO-TP emas. Shuning uchun CAF0 (avtomatik formatlash o'chiq) rejimida
     * PCI baytini o'zimiz qo'shamiz va xom kadrlarni o'qiymiz.
     */
    private suspend fun gmlanRequest(ex: Elm327.Exclusive, m: EcuModule): Attempt {
        ex.send("ATCAF0")
        // 0x5xx (UUDT) va 0x6xx (USDT) ikkalasini ham qabul qilish: 0x100/0x200 bitlari ahamiyatsiz
        ex.send("ATCF%03X".format(m.rxId and 0x4FF))
        ex.send("ATCM4FF")
        val r = try {
            ex.send("03A98112", 6_000)
        } finally {
            ex.send("ATCAF1")
            ex.send("ATCRA${m.rxHex}")
        }
        if (r !is ElmResponse.Data) return Attempt.Silent
        val frames = IsoTpAssembler.rawFrames(r.lines)
        val dtcs = frames.filter { it.header == m.uudtHex }
            .mapNotNull { DtcDecoder.parseGmlanFrame(it.data, m.type.name) }
            .distinctBy { it.code }
        // ISO-TP single frame on 6xx: [PCI, 7F, A9, NRC]
        val negative = frames.firstOrNull { it.header == m.rxHex && it.data.size >= 4 && it.data.u(1) == 0x7F && it.data.u(2) == 0xA9 }
        if (negative != null && dtcs.isEmpty()) return Attempt.Negative(negative.data.u(3))
        // Javob kelgan (hatto xatosiz bo'lsa ham) — blok mavjud
        return if (frames.any { it.header == m.uudtHex || it.header == m.rxHex }) Attempt.Success(dtcs) else Attempt.Silent
    }
}
