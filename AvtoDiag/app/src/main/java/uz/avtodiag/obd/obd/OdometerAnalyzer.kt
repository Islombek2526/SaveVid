package uz.avtodiag.obd.obd

import androidx.annotation.StringRes
import uz.avtodiag.obd.R
import kotlin.math.abs
import kotlin.math.max

/** Probeg tekshiruvi uchun yig'ilgan barcha manbalar. */
data class OdometerSources(
    /** PID 01A6 — dvigatel bloki bergan probeg (km). */
    val ecmKm: Double? = null,
    /** Foydalanuvchi kiritgan, paneldagi probeg (km). */
    val dashboardKm: Double? = null,
    /** Shu VIN uchun avval saqlangan eng katta probeg (km). */
    val previousMaxKm: Double? = null,
    /** Mode 09 08/0B — zajiganie sikllari soni (IGNCNTR, 16-bit). */
    val ignitionCycles: Int? = null,
    /** PID 017F — dvigatelning umumiy ishlagan vaqti (soat). */
    val engineHours: Double? = null,
    /** PID 0131 / 014E / 0130 — xatolar o'chirilgandan beri. */
    val kmSinceCleared: Int? = null,
    val minutesSinceCleared: Int? = null,
    val warmupsSinceCleared: Int? = null,
)

enum class Severity { OK, INFO, WARNING, HIGH }

data class Finding(val severity: Severity, @StringRes val textRes: Int, val args: List<Any> = emptyList())

enum class OdometerVerdict { OK, SUSPICIOUS, LIKELY_ROLLED_BACK, INSUFFICIENT_DATA }

data class OdometerReport(val verdict: OdometerVerdict, val referenceKm: Double?, val findings: List<Finding>)

/**
 * Probeg burilganini avtomatik baholash. Hech bir belgi 100% isbot emas —
 * natija "ehtimol" sifatida ko'rsatiladi, sabablari bilan.
 */
object OdometerAnalyzer {

    /** IGNCNTR 16-bitli hisoblagich; 0xFFFF da to'xtaydi. */
    const val COUNTER_MAX = 0xFFFF

    fun analyze(s: OdometerSources): OdometerReport {
        val f = mutableListOf<Finding>()
        var checks = 0

        // 1) Dvigatel bloki va panel solishtiruvi
        if (s.ecmKm != null && s.dashboardKm != null) {
            checks++
            val diff = s.ecmKm - s.dashboardKm
            val tolerance = max(300.0, s.ecmKm * 0.01)
            when {
                diff > tolerance -> f += Finding(Severity.HIGH, R.string.odo_f_dash_lower, listOf(km(diff)))
                diff < -tolerance -> f += Finding(Severity.WARNING, R.string.odo_f_dash_higher, listOf(km(-diff)))
                else -> f += Finding(Severity.OK, R.string.odo_f_match, listOf(km(abs(diff))))
            }
        }

        val reference = s.ecmKm ?: s.dashboardKm

        // 2) Avvalgi tekshiruvlarga nisbatan kamaygan
        if (reference != null && s.previousMaxKm != null) {
            checks++
            val drop = s.previousMaxKm - reference
            if (drop > 50) f += Finding(Severity.HIGH, R.string.odo_f_decreased, listOf(km(s.previousMaxKm), km(drop)))
            else f += Finding(Severity.OK, R.string.odo_f_history_ok)
        }

        // 3) Har bir ishga tushirishga to'g'ri keladigan masofa
        if (reference != null && s.ignitionCycles != null && s.ignitionCycles >= 300) {
            checks++
            val perStart = reference / s.ignitionCycles
            val saturated = s.ignitionCycles >= COUNTER_MAX
            when {
                perStart < 1.5 -> f += Finding(
                    Severity.WARNING,
                    if (saturated) R.string.odo_f_starts_saturated else R.string.odo_f_starts_low,
                    listOf(s.ignitionCycles, "%.1f".format(perStart)),
                )
                else -> f += Finding(Severity.OK, R.string.odo_f_starts_ok, listOf(s.ignitionCycles, "%.1f".format(perStart)))
            }
        }

        // 4) O'rtacha tezlik = probeg / dvigatel soatlari
        if (reference != null && s.engineHours != null && s.engineHours >= 100) {
            checks++
            val avg = reference / s.engineHours
            if (avg < 10) f += Finding(Severity.WARNING, R.string.odo_f_avg_speed_low, listOf("%.0f".format(s.engineHours), "%.1f".format(avg)))
            else f += Finding(Severity.OK, R.string.odo_f_avg_speed_ok, listOf("%.0f".format(s.engineHours), "%.1f".format(avg)))
        }

        // 5) Xatolar yaqinda o'chirilgan (sotuvchi nosozlikni yashirgan bo'lishi mumkin)
        val recentlyCleared = (s.kmSinceCleared != null && s.kmSinceCleared < 100) ||
            (s.warmupsSinceCleared != null && s.warmupsSinceCleared < 10)
        if (recentlyCleared) {
            f += Finding(Severity.INFO, R.string.odo_f_recently_cleared, listOf(s.kmSinceCleared ?: "—", s.warmupsSinceCleared ?: "—"))
        }

        if (s.ecmKm == null) f += Finding(Severity.INFO, R.string.odo_f_no_ecm)
        if (s.dashboardKm == null) f += Finding(Severity.INFO, R.string.odo_f_enter_dash)

        val verdict = when {
            f.any { it.severity == Severity.HIGH } -> OdometerVerdict.LIKELY_ROLLED_BACK
            f.any { it.severity == Severity.WARNING } -> OdometerVerdict.SUSPICIOUS
            checks == 0 -> OdometerVerdict.INSUFFICIENT_DATA
            else -> OdometerVerdict.OK
        }
        return OdometerReport(verdict, reference, f.sortedByDescending { it.severity.ordinal })
    }

    private fun km(v: Double) = "%,.0f".format(v)
}
