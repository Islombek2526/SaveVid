package uz.avtodiag.obd.obd

import androidx.annotation.StringRes
import uz.avtodiag.obd.R

/** Bitta tayyorlik monitori (o'z-o'zini tekshirish testi). */
data class ReadinessMonitor(
    @StringRes val nameRes: Int,
    val supported: Boolean,
    val complete: Boolean,
)

data class ReadinessStatus(
    val milOn: Boolean,
    val dtcCount: Int,
    /** Dizel (siqish orqali o'tlanish) dvigatel. */
    val compressionIgnition: Boolean,
    val monitors: List<ReadinessMonitor>,
) {
    val supportedMonitors get() = monitors.filter { it.supported }
    val incompleteCount get() = supportedMonitors.count { !it.complete }

    /**
     * Odatiy qoida (AQSh/Yevropa OBD tekshiruvi, 2001+ benzin): Check Engine o'chiq
     * va ko'pi bilan 1 ta monitor tugallanmagan.
     */
    val ready get() = !milOn && incompleteCount <= 1
}

/** SAE J1979 PID 01 01 (A, B, C, D baytlari) tahlili. */
object ReadinessParser {

    private val SPARK = listOf(
        R.string.mon_catalyst, R.string.mon_heated_catalyst, R.string.mon_evap, R.string.mon_secondary_air,
        R.string.mon_gpf_ac, R.string.mon_o2_sensor, R.string.mon_o2_heater, R.string.mon_egr_vvt,
    )
    private val COMPRESSION = listOf(
        R.string.mon_nmhc_catalyst, R.string.mon_nox_scr, null, R.string.mon_boost,
        null, R.string.mon_exhaust_sensor, R.string.mon_pm_filter, R.string.mon_egr_vvt,
    )

    /** @param d PID ma'lumot baytlari [A, B, C, D] */
    fun parse(d: IntArray): ReadinessStatus {
        val (a, b, c, dd) = d
        val compression = b and 0x08 != 0
        val monitors = mutableListOf<ReadinessMonitor>()
        // Uzluksiz monitorlar: B bayt, 0-2 bitlar qo'llab-quvvatlanadi, 4-6 bitlar tugallanmagan
        listOf(R.string.mon_misfire, R.string.mon_fuel_system, R.string.mon_components).forEachIndexed { i, res ->
            monitors += ReadinessMonitor(res, b and (1 shl i) != 0, b and (1 shl (i + 4)) == 0)
        }
        val names = if (compression) COMPRESSION else SPARK
        names.forEachIndexed { bit, res ->
            if (res != null) monitors += ReadinessMonitor(res, c and (1 shl bit) != 0, dd and (1 shl bit) == 0)
        }
        return ReadinessStatus(a and 0x80 != 0, a and 0x7F, compression, monitors)
    }
}
