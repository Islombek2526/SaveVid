package uz.avtodiag.obd.obd

import androidx.annotation.StringRes
import uz.avtodiag.obd.R

/**
 * Kod ma'nosining manbai — unga qanchalik ishonish mumkinligi.
 * Kutubxonada faqat ma'nosi aniq kodlar bor; qolganlari uchun faqat toifa aytiladi.
 */
enum class DtcSource(@StringRes val labelRes: Int, @StringRes val noteRes: Int) {
    /** SAE J2012 bo'yicha barcha avtomobillar uchun bir xil ma'no. */
    SAE(R.string.dtcl_src_sae, R.string.dtcl_src_sae_note),
    /** GM (UzAuto) raqamlashi: ma'no keng tarqalgan, lekin modelda tasdiqlash kerak. */
    MAKER_KNOWN(R.string.dtcl_src_gm, R.string.dtcl_src_gm_note),
    /** Faqat kodlar oralig'i ma'lum (masalan, xavfsizlik yostiqlari oralig'i). */
    RANGE(R.string.dtcl_src_range, R.string.dtcl_src_range_note),
    /** Ishlab chiqaruvchiga xos kod: ma'nosi faqat rasmiy servis qo'llanmasida. */
    MANUFACTURER(R.string.dtcl_src_mfr, R.string.dtcl_src_mfr_note),
    /** Umumiy kod, lekin kutubxonada tavsifi yo'q. */
    NOT_LISTED(R.string.dtcl_src_unlisted, R.string.dtcl_src_unlisted_note),
}

/** Xavfli nosozliklar uchun ogohlantirish. [stop] — haydashni to'xtatish tavsiya etiladi. */
enum class DtcSafety(@StringRes val textRes: Int, val stop: Boolean) {
    OVERHEAT(R.string.safety_overheat, true),
    OIL_PRESSURE(R.string.safety_oil_pressure, true),
    OIL_SENSOR(R.string.safety_oil_sensor, false),
    TRANS_HEAT(R.string.safety_trans_heat, true),
    MISFIRE(R.string.safety_misfire, false),
    THROTTLE(R.string.safety_throttle, false),
    ABS(R.string.safety_abs, false),
    SRS(R.string.safety_srs, false),
}

enum class DtcFilter(@StringRes val labelRes: Int) {
    ALL(R.string.dtcl_filter_all),
    P(R.string.dtcl_filter_p),
    B(R.string.dtcl_filter_b),
    C(R.string.dtcl_filter_c),
    U(R.string.dtcl_filter_u),
    FAVORITES(R.string.dtcl_filter_fav),
}

object DtcLibrary {
    private val CODE = Regex("^[PBCU][0-3][0-9A-F]{3}$")

    /** "p0300", " P0300-1A " → "P0300" (yoki null — kod emas). */
    fun parseCode(text: String): String? {
        val c = text.trim().uppercase().substringBefore('-').replace(" ", "")
        return c.takeIf { CODE.matches(it) }
    }

    /** SAE J2012: P0/P2/P34–P3F va B0/C0/U0/U3 — umumiy; qolganlari ishlab chiqaruvchiga xos. */
    fun isGeneric(code: String): Boolean {
        val c = code.uppercase()
        if (c.length != 5) return false
        return when (c[0]) {
            'P' -> c[1] == '0' || c[1] == '2' || (c[1] == '3' && c[2] in "456789ABCDEF")
            'U' -> c[1] == '0' || c[1] == '3'
            else -> c[1] == '0'
        }
    }

    fun source(code: String): DtcSource {
        val c = code.uppercase()
        val listed = DtcDescriptions.has(c)
        return when {
            // C0035–C0051 va boshqa shassi kodlari GM raqamlashida; B1xxx — ishlab chiqaruvchi oralig'i
            listed && (c[0] == 'C' || !isGeneric(c)) -> DtcSource.MAKER_KNOWN
            listed -> DtcSource.SAE
            DtcDescriptions.isSrsRange(c) -> DtcSource.RANGE
            !isGeneric(c) -> DtcSource.MANUFACTURER
            else -> DtcSource.NOT_LISTED
        }
    }

    fun safety(code: String): DtcSafety? {
        val c = code.uppercase().substringBefore('-')
        if (c.length != 5) return null
        val n = c.substring(1).toIntOrNull(16) ?: return null
        return when (c[0]) {
            'P' -> when (n) {
                0x0217 -> DtcSafety.OVERHEAT
                0x0218 -> DtcSafety.TRANS_HEAT
                0x0524 -> DtcSafety.OIL_PRESSURE
                in 0x0520..0x0523 -> DtcSafety.OIL_SENSOR
                in 0x0300..0x0312 -> DtcSafety.MISFIRE
                in 0x2100..0x2119, 0x2135, 0x2138 -> DtcSafety.THROTTLE
                else -> null
            }
            'C' -> if (n <= 0x0FFF) DtcSafety.ABS else null
            'B' -> if (DtcDescriptions.isSrsRange(c)) DtcSafety.SRS else null
            else -> null
        }
    }

    /**
     * Qidiruv: kod boshlanishi yoki tavsifdagi so'zlar (katta-kichik harf farqsiz).
     * [describe] — ilova tilidagi tavsif.
     */
    fun search(query: String, filter: DtcFilter, favorites: Set<String>, describe: (String) -> String?): List<String> {
        val q = query.trim().lowercase()
        val compact = q.replace(" ", "")
        // Sevimlilarda kutubxonada yo'q kodlar ham bo'lishi mumkin (qidiruvdan qo'shilgan)
        val pool = if (filter == DtcFilter.FAVORITES) (DtcDescriptions.codes + favorites).distinct().sorted() else DtcDescriptions.codes
        return pool.filter { code ->
            val byFilter = when (filter) {
                DtcFilter.ALL -> true
                DtcFilter.FAVORITES -> code in favorites
                else -> code[0] == filter.name[0]
            }
            byFilter && (q.isEmpty() || code.lowercase().startsWith(compact) || matchesWords(describe(code), q))
        }
    }

    private fun matchesWords(text: String?, q: String): Boolean {
        if (text == null) return false
        val t = normalize(text)
        return normalize(q).split(' ').filter { it.isNotBlank() }.all { it in t }
    }

    /** O'zbekcha ʻ/ʼ va oddiy apostrof bir xil hisoblanadi. */
    private fun normalize(s: String) = s.lowercase().replace('ʻ', '\'').replace('ʼ', '\'').replace('‘', '\'').replace('’', '\'')
}
