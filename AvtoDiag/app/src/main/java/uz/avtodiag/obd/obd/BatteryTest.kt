package uz.avtodiag.obd.obd

import androidx.annotation.StringRes
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import uz.avtodiag.obd.R

/** Akkumulyator va generator testi bosqichlari. */
enum class BatteryStep(@StringRes val titleRes: Int, @StringRes val howRes: Int, @StringRes val normRes: Int, @StringRes val shortRes: Int) {
    REST(R.string.bat_rest_title, R.string.bat_rest_how, R.string.bat_norm_rest, R.string.bat_short_rest),
    CRANK(R.string.bat_crank_title, R.string.bat_crank_how, R.string.bat_norm_crank, R.string.bat_short_crank),
    IDLE(R.string.bat_idle_title, R.string.bat_idle_how, R.string.bat_norm_idle, R.string.bat_short_idle),
    LOAD(R.string.bat_load_title, R.string.bat_load_how, R.string.bat_norm_load, R.string.bat_short_load),
}

enum class BatteryVerdict(@StringRes val labelRes: Int) {
    GOOD(R.string.bat_v_good),
    FAIR(R.string.bat_v_fair),
    LOW(R.string.bat_v_low),
    HIGH(R.string.bat_v_high),
}

/** Saqlangan test natijasi (volt; o'lchanmagan bosqich — null). */
@Serializable
data class BatteryRecord(
    val at: Long,
    val vehicleId: Long? = null,
    val rest: Double? = null,
    val crank: Double? = null,
    val idle: Double? = null,
    val load: Double? = null,
) {
    fun value(step: BatteryStep): Double? = when (step) {
        BatteryStep.REST -> rest
        BatteryStep.CRANK -> crank
        BatteryStep.IDLE -> idle
        BatteryStep.LOAD -> load
    }
}

/**
 * Umumiy me'yorlar: 12 V qo'rg'oshin-kislotali akkumulyator, taxminan 20–25 °C.
 * Bu ishlab chiqaruvchi talabi o'rnida emas — ekranda shunday deb yoziladi.
 */
object BatteryRules {
    /** Dam holatida bundan yuqori — yuzaki zaryad yoki dvigatel ishlayapti (o'lchash sharoiti noto'g'ri). */
    const val SURFACE_CHARGE_V = 13.0
    /** Starter aylantirilganini bilish uchun eng kam pasayish. */
    const val CRANK_DIP_V = 0.8
    /** Dvigatel o't olgach generator ishga tushganini bildiradigan kuchlanish. */
    const val CHARGING_V = 13.0
    const val RUNNING_RPM = 300

    fun verdict(step: BatteryStep, v: Double): BatteryVerdict = when (step) {
        BatteryStep.REST -> when {
            v >= 12.6 -> BatteryVerdict.GOOD
            v >= 12.4 -> BatteryVerdict.FAIR
            else -> BatteryVerdict.LOW
        }
        BatteryStep.CRANK -> when {
            v >= 10.0 -> BatteryVerdict.GOOD
            v >= 9.6 -> BatteryVerdict.FAIR
            else -> BatteryVerdict.LOW
        }
        BatteryStep.IDLE -> when {
            v > 14.8 -> BatteryVerdict.HIGH
            v >= 13.5 -> BatteryVerdict.GOOD
            v >= 13.2 -> BatteryVerdict.FAIR
            else -> BatteryVerdict.LOW
        }
        BatteryStep.LOAD -> when {
            v > 14.8 -> BatteryVerdict.HIGH
            v >= 13.0 -> BatteryVerdict.GOOD
            v >= 12.7 -> BatteryVerdict.FAIR
            else -> BatteryVerdict.LOW
        }
    }

    @StringRes
    fun adviceRes(step: BatteryStep, v: BatteryVerdict): Int = when (v) {
        BatteryVerdict.HIGH -> R.string.bat_adv_high
        BatteryVerdict.GOOD -> when (step) {
            BatteryStep.REST -> R.string.bat_adv_rest_good
            BatteryStep.CRANK -> R.string.bat_adv_crank_good
            BatteryStep.IDLE -> R.string.bat_adv_idle_good
            BatteryStep.LOAD -> R.string.bat_adv_load_good
        }
        BatteryVerdict.FAIR -> when (step) {
            BatteryStep.REST -> R.string.bat_adv_rest_fair
            BatteryStep.CRANK -> R.string.bat_adv_crank_fair
            BatteryStep.IDLE -> R.string.bat_adv_idle_fair
            BatteryStep.LOAD -> R.string.bat_adv_load_fair
        }
        BatteryVerdict.LOW -> when (step) {
            BatteryStep.REST -> R.string.bat_adv_rest_low
            BatteryStep.CRANK -> R.string.bat_adv_crank_low
            BatteryStep.IDLE -> R.string.bat_adv_idle_low
            BatteryStep.LOAD -> R.string.bat_adv_load_low
        }
    }

    /** Dam holatidagi kuchlanish bo'yicha taxminiy zaryad (umumiy jadval). */
    fun restCharge(v: Double): Int = when {
        v >= 12.6 -> 100
        v >= 12.4 -> 75
        v >= 12.2 -> 50
        v >= 12.0 -> 25
        else -> 0
    }

    /** Starter paytidagi o'lchov ishonchi past: adapter qisqa (millisekundlik) pasayishni o'tkazib yuborishi mumkin. */
    @StringRes
    fun confidenceRes(step: BatteryStep): Int = if (step == BatteryStep.CRANK) R.string.bat_conf_low else R.string.bat_conf_medium

    private val VOLTS = Regex("""(\d{1,2}(?:[.,]\d{1,2})?)""")

    /** ELM327 "ATRV" javobi ("12.4V", "12,4 V") → volt. Aqlga sig'maydigan qiymat — null. */
    fun parseVolts(text: String?): Double? {
        val m = VOLTS.find(text ?: return null) ?: return null
        return m.value.replace(',', '.').toDoubleOrNull()?.takeIf { it in 3.0..20.0 }
    }

    /** Starter haqiqatan aylantirildimi: yetarli pasayish bo'ldi yoki dvigatel o't oldi. */
    fun crankDetected(before: Double?, min: Double?, started: Boolean): Boolean =
        started || (before != null && min != null && before - min >= CRANK_DIP_V)

    private val json = Json { ignoreUnknownKeys = true }

    fun encode(list: List<BatteryRecord>): String = json.encodeToString(list)

    fun decode(text: String?): List<BatteryRecord> =
        if (text.isNullOrBlank()) emptyList() else runCatching { json.decodeFromString<List<BatteryRecord>>(text) }.getOrDefault(emptyList())
}
