package uz.avtodiag.obd.obd

import androidx.annotation.StringRes
import uz.avtodiag.obd.R

/**
 * Nosozlik turi bayti (FTB, SAE J2012-DA). UDS bloklari xato kodidan keyin "-13" kabi qo'shadi.
 * Bu bayt standart — qaysi blok bo'lishidan qat'i nazar bir xil ma'noga ega.
 */
object FailureType {
    private val NAMES = mapOf(
        0x01 to R.string.ftb_01, 0x02 to R.string.ftb_02, 0x04 to R.string.ftb_04,
        0x11 to R.string.ftb_11, 0x12 to R.string.ftb_12, 0x13 to R.string.ftb_13,
        0x14 to R.string.ftb_14, 0x15 to R.string.ftb_15, 0x16 to R.string.ftb_16,
        0x17 to R.string.ftb_17, 0x18 to R.string.ftb_18, 0x19 to R.string.ftb_19,
        0x1A to R.string.ftb_1a, 0x1B to R.string.ftb_1b, 0x1C to R.string.ftb_1c,
        0x1D to R.string.ftb_1d, 0x1E to R.string.ftb_1e, 0x1F to R.string.ftb_1f,
    )

    /** Lampa yoki sim nosozligi bilan bog'liq bo'lishi mumkin bo'lgan turlar va ularning amaliy izohi. */
    private val LAMP_HINTS = mapOf(
        0x11 to R.string.lamp_hint_short_ground,
        0x12 to R.string.lamp_hint_short_battery,
        0x13 to R.string.lamp_hint_open,
        0x14 to R.string.lamp_hint_open,
        0x15 to R.string.lamp_hint_short_battery,
        0x18 to R.string.lamp_hint_current_low,
        0x19 to R.string.lamp_hint_current_high,
        0x1F to R.string.lamp_hint_intermittent,
    )

    fun of(dtc: Dtc): Int? = dtc.code.substringAfter('-', "").takeIf { it.length == 2 }?.toIntOrNull(16)

    @StringRes fun nameRes(ftb: Int?): Int? = ftb?.let { NAMES[it] }

    @StringRes fun lampHintRes(ftb: Int?): Int? = ftb?.let { LAMP_HINTS[it] }

    /** Elektr zanjiri nosozligi (11–1F yoki umumiy elektr nosozligi 01). */
    fun isCircuit(ftb: Int?): Boolean = ftb != null && (ftb == 0x01 || ftb in 0x11..0x1F)
}

/** Kuzov blokidagi xatolarni "zanjir nosozligi" va "boshqa" guruhlariga ajratish. */
data class LightingFaults(val circuit: List<Dtc>, val other: List<Dtc>) {
    companion object {
        fun split(dtcs: List<Dtc>): LightingFaults {
            val (c, o) = dtcs.partition { FailureType.isCircuit(FailureType.of(it)) }
            return LightingFaults(c, o)
        }
    }
}

/** Aktuator (ijro qurilmasi) sinovi uchun buyruqlar. */
data class ActuatorPlan(
    val start: List<String>,
    val stop: List<String>,
    /** Sessiya uzilib qolmasligi uchun har ~1.5 s yuboriladi. */
    val keepAlive: String?,
) {
    companion object {
        private val HEX = Regex("^[0-9A-F]+$")

        fun cleanHex(s: String): String = s.uppercase().filter { it.isDigit() || it in 'A'..'F' }

        fun isHex(s: String, minBytes: Int = 1, maxBytes: Int = 7): Boolean =
            s.matches(HEX) && s.length % 2 == 0 && s.length / 2 in minBytes..maxBytes

        /**
         * UDS InputOutputControlByIdentifier (ISO 14229, $2F):
         * kengaytirilgan sessiya (10 03) → 2F DID 03 holat (vaqtincha boshqarish) →
         * oxirida 2F DID 00 (boshqaruvni blokka qaytarish) va oddiy sessiya (10 01).
         */
        fun uds(did: String, state: String): ActuatorPlan? {
            val d = cleanHex(did)
            val st = cleanHex(state)
            if (!isHex(d, 2, 2) || !isHex(st, 1, 4)) return null
            return ActuatorPlan(listOf("1003", "2F${d}03$st"), listOf("2F${d}00", "1001"), "3E00")
        }

        /** Qo'lda kiritilgan buyruqlar: bo'sh joy, vergul yoki yangi qator bilan ajratiladi. */
        fun raw(start: String, stop: String): ActuatorPlan? {
            fun parse(t: String) = t.split(Regex("[\\s,;]+")).map { cleanHex(it) }.filter { it.isNotEmpty() }
            val a = parse(start)
            val b = parse(stop)
            if (a.isEmpty() || b.isEmpty() || (a + b).any { !isHex(it) }) return null
            return ActuatorPlan(a, b, "3E00")
        }
    }
}

/** Salbiy javob kodi (NRC, ISO 14229) ma'nosi. */
object Nrc {
    @StringRes fun res(nrc: Int): Int = when (nrc) {
        0x11 -> R.string.nrc_11
        0x12 -> R.string.nrc_12
        0x13 -> R.string.nrc_13
        0x22 -> R.string.nrc_22
        0x31 -> R.string.nrc_31
        0x33 -> R.string.nrc_33
        0x7E, 0x7F -> R.string.nrc_7f
        else -> R.string.nrc_other
    }
}
