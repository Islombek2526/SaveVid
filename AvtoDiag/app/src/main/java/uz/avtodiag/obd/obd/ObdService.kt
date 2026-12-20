package uz.avtodiag.obd.obd

import kotlinx.coroutines.delay
import uz.avtodiag.obd.elm.Elm327
import uz.avtodiag.obd.elm.ElmResponse
import uz.avtodiag.obd.elm.isOk
import uz.avtodiag.obd.modules.ModuleType

/** Adapter va avtomobil haqida ma'lumot (ishga tushirishdan keyin). */
data class AdapterInfo(
    val elmVersion: String,
    val protocolNumber: String,
    val protocolName: String,
    val voltage: String?,
    /** CAN protokollari: 6, 7, 8, 9 (yoki "A6" kabi avtomatik belgilangan). */
    val isCan: Boolean,
)

class ObdException(val reason: Reason, message: String) : Exception(message) {
    enum class Reason { ADAPTER_NOT_RESPONDING, UNABLE_TO_CONNECT, NOT_ELM }
}

data class MonitorStatus(val milOn: Boolean, val dtcCount: Int)

data class PidValue(val def: PidDef, val value: Float)

/**
 * Standart OBD-II funksiyalari (SAE J1979) — har qanday OBD-II avtomobil uchun.
 */
class ObdService(val elm: Elm327) {

    var info: AdapterInfo? = null
        private set

    private var supportedPids: Set<Int>? = null

    /**
     * Ishga tushirish: ATZ, ATE0, ATL0, ATS0, ATH0, ATSP0, so'ng protokolni aniqlash uchun 0100.
     */
    suspend fun initialize(): AdapterInfo {
        // ATZ — to'liq qayta ishga tushirish; javob 1-2 soniya kelishi mumkin
        var reset = elm.send("ATZ", 5_000)
        if (reset is ElmResponse.Timeout) {
            delay(500)
            reset = elm.send("ATZ", 5_000)
        }
        val versionText = (reset as? ElmResponse.Text)?.text.orEmpty()
        if (reset is ElmResponse.Timeout) {
            throw ObdException(ObdException.Reason.ADAPTER_NOT_RESPONDING, "No answer to ATZ")
        }
        delay(300)

        for (cmd in INIT_SEQUENCE) {
            val r = elm.send(cmd)
            if (!r.isOk) {
                // bitta qayta urinish (ba'zi klonlar ATZ dan keyin birinchi buyruqni yo'qotadi)
                delay(200)
                elm.send(cmd)
            }
        }

        // Protokolni avtomatik qidirish: birinchi so'rov "SEARCHING..." beradi
        val probe = elm.send("0100", Elm327.SEARCH_TIMEOUT)
        when (probe) {
            is ElmResponse.UnableToConnect ->
                throw ObdException(ObdException.Reason.UNABLE_TO_CONNECT, "UNABLE TO CONNECT")
            is ElmResponse.Data -> supportedPids = collectSupported(0x00, probe)
            else -> Unit
        }

        val dpn = (elm.send("ATDPN") as? ElmResponse.Text)?.text?.trim().orEmpty()
        val dp = (elm.send("ATDP") as? ElmResponse.Text)?.text?.trim().orEmpty()
        val rv = (elm.send("ATRV") as? ElmResponse.Text)?.text?.trim()
        val protoDigit = dpn.removePrefix("A").firstOrNull()
        val isCan = protoDigit != null && protoDigit in "6789ABC"

        return AdapterInfo(
            elmVersion = versionText.lines().lastOrNull { it.contains("ELM", true) } ?: versionText,
            protocolNumber = dpn,
            protocolName = dp.removePrefix("AUTO, "),
            voltage = rv,
            isCan = isCan,
        ).also { info = it }
    }

    suspend fun readVoltage(): String? =
        (elm.send("ATRV") as? ElmResponse.Text)?.text?.trim()

    /** Qo'llab-quvvatlanadigan Mode 01 PID'lar (0100, 0120, 0140, ...). */
    suspend fun supportedPids(): Set<Int> {
        fullSupported?.let { return it }
        val all = mutableSetOf<Int>()
        var base = 0x00
        while (base <= 0xA0) {
            val r = elm.send("01%02X".format(base))
            if (r !is ElmResponse.Data) break
            val s = collectSupported(base, r)
            all += s
            if ((base + 0x20) !in s) break
            base += 0x20
        }
        if (all.isEmpty()) supportedPids?.let { all += it }
        fullSupported = all
        return all
    }

    private var fullSupported: Set<Int>? = null

    private fun collectSupported(base: Int, r: ElmResponse.Data): Set<Int> =
        ObdMessageAssembler.assemble(r.lines)
            .filter { it.size >= 6 && it.u(0) == 0x41 && it.u(1) == base }
            .flatMap { ObdPids.parseSupported(base, it, 2) }
            .toSet()

    /** Mode 01 javobining birinchi mos xabari: [41, PID, A, B, ...]. */
    suspend fun readMode01(pid: Int, minDataBytes: Int = 1): ByteArray? {
        // CAN'da "1" qo'shimchasi — adapter birinchi javobdan keyin kutmaydi (tezroq)
        val suffix = if (info?.isCan == true) "1" else ""
        val r = elm.send("01%02X$suffix".format(pid))
        if (r !is ElmResponse.Data) return null
        return ObdMessageAssembler.assemble(r.lines)
            .firstOrNull { it.size >= 2 + minDataBytes && it.u(0) == 0x41 && it.u(1) == pid }
    }

    suspend fun readPid(def: PidDef): Float? {
        val msg = readMode01(def.pid) ?: return null
        return ObdPids.decode(def, msg, 2)
    }

    /** PID 01A6: probeg (km), 4 bayt / 10. Asosan 2019+ avtomobillarda. */
    suspend fun readOdometerKm(): Double? {
        val m = readMode01(0xA6, 4) ?: return null
        val raw = (m.u(2).toLong() shl 24) or (m.u(3).toLong() shl 16) or (m.u(4).toLong() shl 8) or m.u(5).toLong()
        return raw / 10.0
    }

    /** PID 017F: dvigatelning umumiy ishlagan vaqti (soat). */
    suspend fun readEngineHours(): Double? {
        val m = readMode01(0x7F, 5) ?: return null
        if (m.u(2) and 0x01 == 0) return null
        val secs = (m.u(3).toLong() shl 24) or (m.u(4).toLong() shl 16) or (m.u(5).toLong() shl 8) or m.u(6).toLong()
        return secs / 3600.0
    }

    /** 2 baytli PID qiymati (0131 km, 014E daqiqa) yoki 1 baytli (0130). */
    suspend fun readCounter(pid: Int, bytes: Int): Int? {
        val m = readMode01(pid, bytes) ?: return null
        return if (bytes == 1) m.u(2) else (m.u(2) shl 8) or m.u(3)
    }

    /**
     * Mode 09 08 (benzin) / 0B (dizel): In-use performance tracking.
     * 2-qiymat — IGNCNTR (zajiganie sikllari). Faqat CAN uchun ishonchli formatda.
     */
    suspend fun readIgnitionCycles(): Int? {
        if (info?.isCan != true) return null
        for (cmd in listOf("0908", "090B")) {
            val r = elm.send(cmd, 6_000)
            if (r !is ElmResponse.Data) continue
            val sid = cmd.substring(2).toInt(16)
            val m = ObdMessageAssembler.assemble(r.lines)
                .firstOrNull { it.size >= 7 && it.u(0) == 0x49 && it.u(1) == sid } ?: continue
            // [49, 08, NODI, OBDCOND(2), IGNCNTR(2), ...]
            return (m.u(5) shl 8) or m.u(6)
        }
        return null
    }

    /**
     * Mode 09 identifikatsiyasi har bir OBD bloki uchun alohida (sarlavhalar yoqilgan holda):
     * VIN (0902), CALID (0904), CVN (0906), blok nomi (090A).
     */
    suspend fun readObdIdentities(): List<EcuIdentity> {
        val inf = info ?: return emptyList()
        if (!inf.isCan) {
            val vin = readVin()
            return listOf(EcuIdentity("OBD_ENGINE", ModuleType.ENGINE, "OBD", vin != null, vin = vin))
        }
        val proto = inf.protocolNumber.removePrefix("A").firstOrNull()
        val headerLen = if (proto == '7' || proto == '9') 8 else 3
        return elm.exclusive {
            send("ATH1")
            try {
                val map = linkedMapOf<String, EcuIdentity>()
                fun update(h: String, f: (EcuIdentity) -> EcuIdentity) {
                    map[h] = f(map[h] ?: EcuIdentity("OBD_$h", obdType(h), h, responded = true))
                }
                for ((cmd, pid) in listOf("0902" to 0x02, "0904" to 0x04, "0906" to 0x06, "090A" to 0x0A)) {
                    val r = send(cmd, 8_000)
                    if (r !is ElmResponse.Data) continue
                    IsoTpAssembler.assemble(r.lines, headerLen)
                        .filter { it.data.size >= 3 && it.data.u(0) == 0x49 && it.data.u(1) == pid }
                        .forEach { m ->
                            when (pid) {
                                0x02 -> update(m.header) { it.copy(vin = Mode09.vin(m.data)) }
                                0x04 -> update(m.header) { it.copy(calIds = Mode09.calIds(m.data)) }
                                0x06 -> update(m.header) { it.copy(cvns = Mode09.cvns(m.data)) }
                                else -> update(m.header) { it.copy(ecuName = Mode09.ecuName(m.data)) }
                            }
                        }
                }
                map.values.toList()
            } finally {
                send("ATH0")
            }
        }
    }

    /** Standart OBD javob manzillari: 7E8 — dvigatel, 7E9 — uzatmalar qutisi. */
    private fun obdType(header: String): ModuleType? = when (header) {
        "7E8", "18DAF110" -> ModuleType.ENGINE
        "7E9", "18DAF118" -> ModuleType.TRANSMISSION
        else -> null
    }

    /**
     * Mode 06 (faqat CAN): silindrlar bo'yicha troit hisoblagichlari (OBDMID A1–AD).
     * Blok qo'llamasa yoki protokol CAN bo'lmasa — mos holat qaytadi, xato emas.
     */
    suspend fun readMisfire(): MisfireResult {
        if (info?.isCan != true) return MisfireResult(MisfireResult.Status.NOT_CAN)
        val sup = elm.send("06A0", 5_000)
        if (sup !is ElmResponse.Data) {
            return MisfireResult(if (sup is ElmResponse.NoData) MisfireResult.Status.NOT_SUPPORTED else MisfireResult.Status.NO_ANSWER)
        }
        val mids = Mode06.parseSupported(0xA0, ObdMessageAssembler.assemble(sup.lines))
            .filter { it in Mode06.MISFIRE_GENERAL..Mode06.MISFIRE_LAST }
            .sorted()
        if (mids.isEmpty()) return MisfireResult(MisfireResult.Status.NOT_SUPPORTED)
        val records = mutableListOf<Mode06Record>()
        var answered = false
        for (mid in mids) {
            val r = elm.send("06%02X".format(mid), 5_000)
            if (r is ElmResponse.Data) {
                answered = true
                records += Mode06.parseRecords(ObdMessageAssembler.assemble(r.lines))
            }
        }
        if (!answered) return MisfireResult(MisfireResult.Status.NO_ANSWER)
        return Mode06.misfire(records)
    }

    /** 0101 to'liq: texosmotr tayyorlik monitorlari. Bir nechta blok javob bersa — eng to'lig'i. */
    suspend fun readReadiness(): ReadinessStatus? {
        val r = elm.send("0101")
        if (r !is ElmResponse.Data) return null
        val best = ObdMessageAssembler.assemble(r.lines)
            .filter { it.size >= 6 && it.u(0) == 0x41 && it.u(1) == 0x01 }
            .maxByOrNull { Integer.bitCount(it.u(3) and 0x07) + Integer.bitCount(it.u(4)) } ?: return null
        return ReadinessParser.parse(intArrayOf(best.u(2), best.u(3), best.u(4), best.u(5)))
    }

    /** 0101: MIL (Check Engine) holati va saqlangan xatolar soni. */
    suspend fun readMonitorStatus(): MonitorStatus? {
        val r = elm.send("0101")
        if (r !is ElmResponse.Data) return null
        val msgs = ObdMessageAssembler.assemble(r.lines).filter { it.size >= 3 && it.u(0) == 0x41 && it.u(1) == 0x01 }
        if (msgs.isEmpty()) return null
        return MonitorStatus(
            milOn = msgs.any { it.u(2) and 0x80 != 0 },
            dtcCount = msgs.sumOf { it.u(2) and 0x7F },
        )
    }

    /**
     * 03 (saqlangan), 07 (kutilayotgan), 0A (doimiy) xatolar.
     * null — dvigatel bloki asosiy (03) so'rovga javob bermadi: buni "xato yo'q" deb ko'rsatib bo'lmaydi.
     */
    suspend fun readDtcs(): List<Dtc>? {
        val isCan = info?.isCan ?: true
        val out = mutableListOf<Dtc>()
        for ((mode, kind) in listOf("03" to DtcKind.STORED, "07" to DtcKind.PENDING, "0A" to DtcKind.PERMANENT)) {
            val r = elm.send(mode, 8_000)
            if (r is ElmResponse.Data) {
                val sid = mode.toInt(16) + 0x40
                out += DtcDecoder.parseObdDtcs(ObdMessageAssembler.assemble(r.lines), sid, isCan, kind)
            } else if (mode == "03" && (isCan || r !is ElmResponse.NoData)) {
                // Asosiy so'rovga javob yo'q (kalit o'chiq, shina xatosi, vaqt tugadi) — natija noma'lum.
                // CAN'da blok xato bo'lmasa ham "43 00" deb javob beradi, shuning uchun jimlik "xato yo'q" emas.
                // K-line'da esa NO DATA xato yo'q deb olinadi: ba'zi eski bloklar xato bo'lmaganda javob bermaydi.
                return null
            }
            // 07/0A javobsiz — eski bloklar bu rejimlarni qo'llamasligi mumkin, bu me'yor
        }
        return out
    }

    /** Mode 04 natijasi. */
    enum class ClearOutcome { ACCEPTED, REJECTED_CONDITIONS, REJECTED, NO_RESPONSE }

    /**
     * Mode 04: xatolarni, freeze frame va tayyorlik testlarini o'chirish (MIL ham o'chadi).
     * Dvigatel o'chiq, zajiganie yoqiq bo'lishi kerak. Ijobiy javob — 44. Rad etish — 7F 04 NRC (22 — sharoit mos emas, odatda dvigatel ishlab turibdi).
     */
    suspend fun clearDtcs(): ClearOutcome {
        val r = elm.send("04", 10_000)
        if (r !is ElmResponse.Data) return ClearOutcome.NO_RESPONSE
        val msgs = ObdMessageAssembler.assemble(r.lines)
        return when {
            msgs.any { it.isNotEmpty() && it.u(0) == 0x44 } -> ClearOutcome.ACCEPTED
            msgs.any { it.size >= 3 && it.u(0) == 0x7F && it.u(1) == 0x04 && it.u(2) == 0x22 } -> ClearOutcome.REJECTED_CONDITIONS
            msgs.any { it.size >= 2 && it.u(0) == 0x7F && it.u(1) == 0x04 } -> ClearOutcome.REJECTED
            else -> ClearOutcome.NO_RESPONSE
        }
    }

    /** 0902: VIN raqami. */
    suspend fun readVin(): String? {
        val r = elm.send("0902", 8_000)
        if (r !is ElmResponse.Data) return null
        val msgs = ObdMessageAssembler.assemble(r.lines).filter { it.size > 3 && it.u(0) == 0x49 && it.u(1) == 0x02 }
        if (msgs.isEmpty()) return null
        val bytes = if (msgs.size == 1) {
            msgs[0].copyOfRange(3, msgs[0].size) // CAN: 49 02 01 + 17 bayt
        } else {
            msgs.sortedBy { it.u(2) }.flatMap { it.copyOfRange(3, it.size).toList() }.toByteArray()
        }
        val vin = String(bytes.filter { it in 0x30..0x5A }.toByteArray(), Charsets.US_ASCII)
        return vin.takeLast(17).takeIf { it.length == 17 }
    }

    /** Mode 02: freeze frame (xato paydo bo'lgan paytdagi qiymatlar). */
    suspend fun readFreezeFrame(): Pair<String?, List<PidValue>> {
        var cause: String? = null
        val r = elm.send("020200")
        if (r is ElmResponse.Data) {
            ObdMessageAssembler.assemble(r.lines)
                .firstOrNull { it.size >= 5 && it.u(0) == 0x42 && it.u(1) == 0x02 }
                ?.let { cause = DtcDecoder.decode(it.u(3), it.u(4)) }
        }
        if (cause == null) return null to emptyList()
        val values = mutableListOf<PidValue>()
        for (pid in ObdPids.FREEZE_FRAME) {
            val def = ObdPids.BY_PID[pid] ?: continue
            val rr = elm.send("02${def.hex}00")
            if (rr !is ElmResponse.Data) continue
            val msg = ObdMessageAssembler.assemble(rr.lines)
                .firstOrNull { it.size >= 4 && it.u(0) == 0x42 && it.u(1) == pid } ?: continue
            ObdPids.decode(def, msg, 3)?.let { values += PidValue(def, it) }
        }
        return cause to values
    }

    companion object {
        val INIT_SEQUENCE = listOf("ATE0", "ATL0", "ATS0", "ATH0", "ATSP0")
    }
}
