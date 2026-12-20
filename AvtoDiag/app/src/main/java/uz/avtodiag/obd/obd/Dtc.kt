package uz.avtodiag.obd.obd

/** Xato kodining turi. */
enum class DtcKind { STORED, PENDING, PERMANENT, MODULE }

data class Dtc(
    /** Masalan "P0301" yoki "C0035-5A" (FTB — nosozlik turi bayti). */
    val code: String,
    val kind: DtcKind,
    /** Qaysi blokdan o'qildi (dvigatel uchun null). */
    val module: String? = null,
    /** UDS/KWP status bayti (bo'lsa). */
    val status: Int? = null,
) {
    val baseCode: String get() = code.substringBefore('-')
    val system: Char get() = code.first()
}

object DtcDecoder {
    private val LETTERS = charArrayOf('P', 'C', 'B', 'U')

    /** SAE J2012: 2 bayt -> "P0301". 0000 -> null. */
    fun decode(a: Int, b: Int): String? {
        if (a == 0 && b == 0) return null
        val letter = LETTERS[(a shr 6) and 0x03]
        val d1 = (a shr 4) and 0x03
        val d2 = a and 0x0F
        return "%c%d%X%02X".format(letter, d1, d2, b)
    }

    /**
     * 03 / 07 / 0A rejimlari javoblari.
     * CAN: [43, count, A, B, A, B...]; K-line/J1850: [43, A, B, A, B, A, B] (har qatorda 3 tadan).
     */
    fun parseObdDtcs(messages: List<ByteArray>, responseSid: Int, isCan: Boolean, kind: DtcKind): List<Dtc> {
        val codes = linkedSetOf<String>()
        for (m in messages) {
            if (m.isEmpty() || m.u(0) != responseSid) continue
            val start = if (isCan) 2 else 1
            var i = start
            while (i + 1 < m.size) {
                decode(m.u(i), m.u(i + 1))?.let { codes += it }
                i += 2
            }
        }
        return codes.map { Dtc(it, kind) }
    }

    /** UDS 19 02: [59, 02, availMask, (H, M, L, status)*]. */
    fun parseUds(msg: ByteArray, module: String): List<Dtc> {
        if (msg.size < 3 || msg.u(0) != 0x59) return emptyList()
        val out = mutableListOf<Dtc>()
        var i = 3
        while (i + 3 < msg.size) {
            val code = decode(msg.u(i), msg.u(i + 1))
            if (code != null) out += Dtc("$code-%02X".format(msg.u(i + 2)), DtcKind.MODULE, module, msg.u(i + 3))
            i += 4
        }
        return out
    }

    /** KWP2000 18: [58, count, (H, L, status)*]. */
    fun parseKwp(msg: ByteArray, module: String): List<Dtc> {
        if (msg.size < 2 || msg.u(0) != 0x58) return emptyList()
        val out = mutableListOf<Dtc>()
        var i = 2
        while (i + 2 < msg.size) {
            decode(msg.u(i), msg.u(i + 1))?.let { out += Dtc(it, DtcKind.MODULE, module, msg.u(i + 2)) }
            i += 3
        }
        return out
    }

    /** GMLAN A9 (UUDT kadrlar): [81, H, L, FTB, status, ...]. */
    fun parseGmlanFrame(frame: ByteArray, module: String): Dtc? {
        if (frame.size < 5 || frame.u(0) != 0x81) return null
        val code = decode(frame.u(1), frame.u(2)) ?: return null
        val ftb = frame.u(3)
        val full = if (ftb != 0) "$code-%02X".format(ftb) else code
        return Dtc(full, DtcKind.MODULE, module, frame.u(4))
    }
}
