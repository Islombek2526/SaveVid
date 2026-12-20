package uz.avtodiag.obd.obd

import androidx.annotation.StringRes
import uz.avtodiag.obd.R

/**
 * Xato kodi bo'yicha amaliy maslahat ("nima qilish kerak").
 *
 * Kodlar SAE J2012 bo'yicha umumiy ma'noga ega (P0xxx, P2xxx, U0xxx, B00xx), shuning uchun
 * maslahatlar Spark va boshqa UzAuto modellariga ham mos. C0035–C0051 g'ildirak datchiklari — GM
 * raqamlashi. Ishlab chiqaruvchiga xos kodlar (P1xxx va h.k.) uchun maslahat berilmaydi: ularning
 * ma'nosi faqat rasmiy servis qo'llanmasida.
 */
object DtcAdvice {

    /** Kodlar oralig'i (16 lik sanoqda, harfsiz: "0301" → 0x0301) va maslahat. Birinchi mos qoida ishlaydi. */
    private class Rule(val from: Int, val to: Int, @param:StringRes val res: Int)

    private fun r(from: String, to: String, @StringRes res: Int) = Rule(from.toInt(16), to.toInt(16), res)
    private fun r(code: String, @StringRes res: Int) = r(code, code, res)

    private val P = listOf(
        // Faza regulyatori va GRM
        r("0010", "0015", R.string.adv_vvt),
        r("0016", "0019", R.string.adv_cam_crank),
        r("0020", "0025", R.string.adv_vvt),
        // Kislorod datchigi isitgichi — umumiy O2 qoidasidan oldin turishi shart
        r("0030", "0032", R.string.adv_o2_heater),
        r("0036", "0038", R.string.adv_o2_heater),
        r("0050", "0054", R.string.adv_o2_heater),
        r("0056", "0060", R.string.adv_o2_heater),
        r("0135", R.string.adv_o2_heater),
        r("0141", R.string.adv_o2_heater),
        r("0147", R.string.adv_o2_heater),
        r("0155", R.string.adv_o2_heater),
        r("0161", R.string.adv_o2_heater),
        r("0167", R.string.adv_o2_heater),
        // Havo va harorat datchiklari
        r("0100", "0104", R.string.adv_maf),
        r("0105", "0109", R.string.adv_map),
        r("0110", "0114", R.string.adv_iat),
        r("0115", "0119", R.string.adv_ect),
        r("0120", "0124", R.string.adv_tps),
        r("0125", "0126", R.string.adv_thermostat),
        r("0128", R.string.adv_thermostat),
        r("0130", "0167", R.string.adv_o2),
        // Aralashma
        r("0171", R.string.adv_lean),
        r("0174", R.string.adv_lean),
        r("0172", R.string.adv_rich),
        r("0175", R.string.adv_rich),
        // Forsunkalar, nasos, qizish
        r("0200", "0208", R.string.adv_injector_circuit),
        r("0217", R.string.adv_overheat),
        r("0220", "0224", R.string.adv_tps),
        r("0230", "0232", R.string.adv_fuel_pump),
        r("0261", "0262", R.string.adv_injector_circuit),
        r("0264", "0265", R.string.adv_injector_circuit),
        r("0267", "0268", R.string.adv_injector_circuit),
        r("0270", "0271", R.string.adv_injector_circuit),
        // O't oldirish
        r("0300", R.string.adv_misfire_random),
        r("0301", "0308", R.string.adv_misfire_cyl),
        r("0313", R.string.adv_low_fuel_misfire),
        r("0324", "0334", R.string.adv_knock),
        r("0335", "0339", R.string.adv_ckp),
        r("0340", "0349", R.string.adv_cmp),
        r("0350", "0358", R.string.adv_coil),
        r("0365", "0369", R.string.adv_cmp),
        r("0385", "0389", R.string.adv_ckp),
        // Ekologiya tizimlari
        r("0400", "0409", R.string.adv_egr),
        r("0420", "0424", R.string.adv_catalyst),
        r("0430", "0434", R.string.adv_catalyst),
        r("0440", "0459", R.string.adv_evap),
        r("0460", "0464", R.string.adv_fuel_level),
        r("0480", "0482", R.string.adv_fan),
        r("0496", "0497", R.string.adv_evap),
        // Tezlik, salt yurish, kuchlanish
        r("0500", "0503", R.string.adv_vss),
        r("0504", R.string.adv_brake_switch),
        r("0505", "0509", R.string.adv_idle),
        r("0511", R.string.adv_idle),
        r("0530", "0534", R.string.adv_ac_pressure),
        r("0560", "0563", R.string.adv_voltage),
        r("0571", "0573", R.string.adv_brake_switch),
        // Blok va uning zanjirlari
        r("0600", "0607", R.string.adv_ecm),
        r("0615", "0617", R.string.adv_starter),
        r("0620", "0622", R.string.adv_voltage),
        r("0627", "0629", R.string.adv_fuel_pump),
        r("0630", R.string.adv_vin_programming),
        r("0633", R.string.adv_vin_programming),
        r("0641", R.string.adv_ref_5v),
        r("0650", R.string.adv_mil_circuit),
        r("0651", R.string.adv_ref_5v),
        r("0685", "0690", R.string.adv_ecm_relay),
        r("0691", "0694", R.string.adv_fan),
        r("0697", R.string.adv_ref_5v),
        // Avtomat korobka
        r("0700", R.string.adv_tcm_mil),
        r("0705", "0728", R.string.adv_trans_sensor),
        r("0729", "0736", R.string.adv_trans_ratio),
        r("0740", "0744", R.string.adv_trans_tcc),
        r("0750", "0770", R.string.adv_trans_solenoid),
        r("0780", R.string.adv_trans_ratio),
        // Elektron drossel va pedal
        r("2100", "2112", R.string.adv_etc),
        r("2118", "2119", R.string.adv_etc),
        r("2120", "2128", R.string.adv_pedal),
        r("2135", R.string.adv_tps),
        r("2138", R.string.adv_pedal),
        r("2176", R.string.adv_etc),
        r("2177", R.string.adv_lean),
        r("2178", R.string.adv_rich),
        r("2179", R.string.adv_lean),
        r("2180", R.string.adv_rich),
        r("2187", R.string.adv_lean),
        r("2188", R.string.adv_rich),
        r("2189", R.string.adv_lean),
        r("2190", R.string.adv_rich),
        r("2195", "2198", R.string.adv_o2),
        r("2270", "2273", R.string.adv_o2),
        r("2A00", "2A03", R.string.adv_o2),
    )

    private val C = listOf(
        r("0035", "0051", R.string.adv_wheel_speed),
        r("0110", R.string.adv_abs_pump),
        r("0161", R.string.adv_brake_switch),
    )

    private val B = listOf(
        r("0051", R.string.adv_srs_crash),
        r("0001", "0099", R.string.adv_srs),
        r("1000", R.string.adv_module_internal),
        r("1325", R.string.adv_voltage),
    )

    private val U = listOf(
        r("0001", "0009", R.string.adv_bus),
        r("0073", "0077", R.string.adv_bus),
        r("0100", R.string.adv_lost_ecm),
        r("0101", "02FF", R.string.adv_comm),
        r("0300", "03FF", R.string.adv_sw_mismatch),
        r("0400", "04FF", R.string.adv_invalid_data),
    )

    @StringRes
    fun res(code: String): Int? {
        val c = code.substringBefore('-').trim().uppercase()
        if (c.length != 5) return null
        val n = c.substring(1).toIntOrNull(16) ?: return null
        val rules = when (c[0]) {
            'P' -> P
            'C' -> C
            'B' -> B
            'U' -> U
            else -> return null
        }
        return rules.firstOrNull { n in it.from..it.to }?.res
    }
}
