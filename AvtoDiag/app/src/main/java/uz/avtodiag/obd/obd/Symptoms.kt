package uz.avtodiag.obd.obd

import androidx.annotation.StringRes
import uz.avtodiag.obd.R

/** Tekshirish uchun kerakli asbob. */
enum class Tool(@StringRes val res: Int) {
    ADAPTER(R.string.tool_adapter),
    MULTIMETER(R.string.tool_multimeter),
    BATTERY_TESTER(R.string.tool_battery_tester),
    FUEL_GAUGE(R.string.tool_fuel_gauge),
    SPARK_TESTER(R.string.tool_spark_tester),
    COMPRESSION(R.string.tool_compression),
    SMOKE(R.string.tool_smoke),
    IR_THERMO(R.string.tool_ir_thermo),
    COOLANT_TESTER(R.string.tool_coolant_tester),
    BRAKE_TESTER(R.string.tool_brake_tester),
    STETHOSCOPE(R.string.tool_stethoscope),
    TYRE_GAUGE(R.string.tool_tyre_gauge),
    ABS_SCANNER(R.string.tool_abs_scanner),
    OIL_GAUGE(R.string.tool_oil_gauge),
    EYES(R.string.tool_eyes),
}

/** Ehtimoliy sabab: nomi, qanday tekshiriladi va qaysi asbob kerak. */
class Cause(val id: String, @param:StringRes val name: Int, @param:StringRes val check: Int, val tools: List<Tool>)

/** Ogohlantirish matni; [stop] — haydashni to'xtatish tavsiya etiladi. */
class Danger(@param:StringRes val text: Int, val stop: Boolean)

/**
 * Aniqlashtiruvchi savol. "Ha" javobi [yes] dagi sabablar og'irligiga qo'shiladi,
 * "Yo'q" — [no] dagiga; "Bilmayman" hech narsani o'zgartirmaydi.
 */
class Question(
    val id: String,
    @param:StringRes val text: Int,
    val yes: Map<String, Int>,
    val no: Map<String, Int> = emptyMap(),
    val dangerOnYes: Danger? = null,
)

/** Belgi: boshlang'ich sabablar (eng keng tarqalganidan) va savollar. [route] — yordam beradigan ilova bo'limi. */
class Symptom(
    val id: String,
    @param:StringRes val title: Int,
    val causes: List<Pair<String, Int>>,
    val questions: List<Question>,
    @param:StringRes val hint: Int,
    val route: String? = null,
    val danger: Danger? = null,
)

enum class Answer(val code: Char) { YES('Y'), NO('N'), UNKNOWN('U') }

enum class Likelihood(@StringRes val res: Int) {
    HIGH(R.string.sym_likely_high),
    MEDIUM(R.string.sym_likely_medium),
    LOW(R.string.sym_likely_low),
}

data class RankedCause(val cause: Cause, val score: Int, val likelihood: Likelihood)

/**
 * Belgilar bo'yicha qoidalar. Natija faqat javoblarga bog'liq va har doim bir xil (tasodif yo'q):
 * boshlang'ich og'irlik + javoblar ta'siri, so'ng kamayish tartibida saralanadi.
 */
object Symptoms {
    private const val BATTERY_ROUTE = "battery"
    private const val LIVE_ROUTE = "live"
    private const val DTC_ROUTE = "dtc"
    private const val MISFIRE_ROUTE = "misfire"
    private const val MODULES_ROUTE = "modules"

    private fun c(id: String, name: Int, check: Int, vararg tools: Tool) = Cause(id, name, check, tools.toList())

    val CAUSES: Map<String, Cause> = listOf(
        c("battery", R.string.cz_battery, R.string.cz_battery_chk, Tool.MULTIMETER, Tool.BATTERY_TESTER, Tool.ADAPTER),
        c("terminals", R.string.cz_terminals, R.string.cz_terminals_chk, Tool.EYES, Tool.MULTIMETER),
        c("ground", R.string.cz_ground, R.string.cz_ground_chk, Tool.MULTIMETER),
        c("starter", R.string.cz_starter, R.string.cz_starter_chk, Tool.MULTIMETER),
        c("relay", R.string.cz_relay, R.string.cz_relay_chk, Tool.MULTIMETER),
        c("immo", R.string.cz_immo, R.string.cz_immo_chk, Tool.EYES),
        c("fuel_pump", R.string.cz_fuel_pump, R.string.cz_fuel_pump_chk, Tool.FUEL_GAUGE),
        c("fuel_filter", R.string.cz_fuel_filter, R.string.cz_fuel_filter_chk, Tool.FUEL_GAUGE),
        c("no_fuel", R.string.cz_no_fuel, R.string.cz_no_fuel_chk, Tool.EYES),
        c("plugs", R.string.cz_plugs, R.string.cz_plugs_chk, Tool.EYES),
        c("coil", R.string.cz_coil, R.string.cz_coil_chk, Tool.SPARK_TESTER, Tool.ADAPTER),
        c("ckp", R.string.cz_ckp, R.string.cz_ckp_chk, Tool.ADAPTER, Tool.MULTIMETER),
        c("ect", R.string.cz_ect, R.string.cz_ect_chk, Tool.ADAPTER, Tool.IR_THERMO),
        c("vacuum", R.string.cz_vacuum, R.string.cz_vacuum_chk, Tool.ADAPTER, Tool.SMOKE),
        c("throttle", R.string.cz_throttle, R.string.cz_throttle_chk, Tool.EYES),
        c("injectors", R.string.cz_injectors, R.string.cz_injectors_chk, Tool.ADAPTER),
        c("maf_map", R.string.cz_maf_map, R.string.cz_maf_map_chk, Tool.ADAPTER),
        c("air_filter", R.string.cz_air_filter, R.string.cz_air_filter_chk, Tool.EYES),
        c("o2", R.string.cz_o2, R.string.cz_o2_chk, Tool.ADAPTER),
        c("catalyst", R.string.cz_catalyst, R.string.cz_catalyst_chk, Tool.IR_THERMO),
        c("thermo_open", R.string.cz_thermo_open, R.string.cz_thermo_open_chk, Tool.ADAPTER),
        c("thermo_closed", R.string.cz_thermo_closed, R.string.cz_thermo_closed_chk, Tool.IR_THERMO),
        c("coolant", R.string.cz_coolant, R.string.cz_coolant_chk, Tool.EYES, Tool.COOLANT_TESTER),
        c("fan", R.string.cz_fan, R.string.cz_fan_chk, Tool.MULTIMETER),
        c("radiator", R.string.cz_radiator, R.string.cz_radiator_chk, Tool.IR_THERMO),
        c("water_pump", R.string.cz_water_pump, R.string.cz_water_pump_chk, Tool.EYES),
        c("head_gasket", R.string.cz_head_gasket, R.string.cz_head_gasket_chk, Tool.COOLANT_TESTER, Tool.COMPRESSION),
        c("compression", R.string.cz_compression, R.string.cz_compression_chk, Tool.COMPRESSION),
        c("timing", R.string.cz_timing, R.string.cz_timing_chk, Tool.ADAPTER),
        c("alternator", R.string.cz_alternator, R.string.cz_alternator_chk, Tool.ADAPTER, Tool.MULTIMETER),
        c("belt", R.string.cz_belt, R.string.cz_belt_chk, Tool.EYES),
        c("alt_wiring", R.string.cz_alt_wiring, R.string.cz_alt_wiring_chk, Tool.MULTIMETER),
        c("drain", R.string.cz_drain, R.string.cz_drain_chk, Tool.MULTIMETER),
        c("short_trips", R.string.cz_short_trips, R.string.cz_short_trips_chk, Tool.EYES),
        c("oil", R.string.cz_oil, R.string.cz_oil_chk, Tool.EYES),
        c("detonation", R.string.cz_detonation, R.string.cz_detonation_chk, Tool.ADAPTER),
        c("bearings", R.string.cz_bearings, R.string.cz_bearings_chk, Tool.OIL_GAUGE, Tool.STETHOSCOPE),
        c("valvetrain", R.string.cz_valvetrain, R.string.cz_valvetrain_chk, Tool.STETHOSCOPE),
        c("accessory", R.string.cz_accessory, R.string.cz_accessory_chk, Tool.STETHOSCOPE),
        c("exhaust_leak", R.string.cz_exhaust_leak, R.string.cz_exhaust_leak_chk, Tool.EYES),
        c("pads", R.string.cz_pads, R.string.cz_pads_chk, Tool.EYES),
        c("discs", R.string.cz_discs, R.string.cz_discs_chk, Tool.EYES),
        c("brake_fluid", R.string.cz_brake_fluid, R.string.cz_brake_fluid_chk, Tool.BRAKE_TESTER),
        c("caliper", R.string.cz_caliper, R.string.cz_caliper_chk, Tool.IR_THERMO),
        c("abs_sensor", R.string.cz_abs_sensor, R.string.cz_abs_sensor_chk, Tool.ABS_SCANNER),
        c("booster", R.string.cz_booster, R.string.cz_booster_chk, Tool.EYES),
        c("clutch", R.string.cz_clutch, R.string.cz_clutch_chk, Tool.EYES),
        c("clutch_drive", R.string.cz_clutch_drive, R.string.cz_clutch_drive_chk, Tool.EYES),
        c("gear_oil", R.string.cz_gear_oil, R.string.cz_gear_oil_chk, Tool.EYES),
        c("mounts", R.string.cz_mounts, R.string.cz_mounts_chk, Tool.EYES),
        c("tcm", R.string.cz_tcm, R.string.cz_tcm_chk, Tool.ADAPTER),
        c("tyres", R.string.cz_tyres, R.string.cz_tyres_chk, Tool.TYRE_GAUGE),
        c("driving", R.string.cz_driving, R.string.cz_driving_chk, Tool.EYES),
        c("evap", R.string.cz_evap, R.string.cz_evap_chk, Tool.ADAPTER),
        c("oil_burning", R.string.cz_oil_burning, R.string.cz_oil_burning_chk, Tool.COMPRESSION),
        c("fuel_pressure_high", R.string.cz_fuel_pressure_high, R.string.cz_fuel_pressure_high_chk, Tool.FUEL_GAUGE),
        c("condensation", R.string.cz_condensation, R.string.cz_condensation_chk, Tool.EYES),
        c("pedal", R.string.cz_pedal, R.string.cz_pedal_chk, Tool.ADAPTER),
        c("starter_gear", R.string.cz_starter_gear, R.string.cz_starter_gear_chk, Tool.EYES),
    ).associateBy { it.id }

    private fun q(id: String, text: Int, yes: Map<String, Int>, no: Map<String, Int> = emptyMap(), danger: Danger? = null) =
        Question(id, text, yes, no, danger)

    val ALL: List<Symptom> = listOf(
        Symptom(
            "no_crank", R.string.sym_no_crank,
            listOf("battery" to 5, "terminals" to 4, "starter" to 3, "relay" to 2, "ground" to 2, "immo" to 1),
            listOf(
                q("q1", R.string.sym_no_crank_q1, mapOf("battery" to 3, "terminals" to 2), mapOf("battery" to -2)),
                q("q2", R.string.sym_no_crank_q2, mapOf("battery" to 2, "terminals" to 2, "starter" to 1), mapOf("starter" to 2, "relay" to 2)),
                q("q3", R.string.sym_no_crank_q3, mapOf("battery" to 4), mapOf("starter" to 2, "ground" to 1, "battery" to -2)),
                q("q4", R.string.sym_no_crank_q4, mapOf("immo" to 5), mapOf("immo" to -1)),
            ),
            R.string.sym_no_crank_hint, BATTERY_ROUTE,
        ),
        Symptom(
            "crank_no_start", R.string.sym_crank_no_start,
            listOf("fuel_pump" to 5, "ckp" to 3, "coil" to 3, "immo" to 3, "plugs" to 2, "no_fuel" to 2, "timing" to 2, "fuel_filter" to 1, "compression" to 1),
            listOf(
                q("q1", R.string.sym_crank_no_start_q1, mapOf("fuel_pump" to -3), mapOf("fuel_pump" to 4)),
                q("q2", R.string.sym_crank_no_start_q2, mapOf("no_fuel" to -2), mapOf("no_fuel" to 4)),
                q("q3", R.string.sym_crank_no_start_q3, mapOf("immo" to 5), mapOf("immo" to -2)),
                q("q4", R.string.sym_crank_no_start_q4, mapOf("timing" to 4, "compression" to 2)),
                q("q5", R.string.sym_crank_no_start_q5, mapOf("coil" to 3, "plugs" to 2, "ckp" to 1, "fuel_pump" to -2), mapOf("fuel_pump" to 1)),
            ),
            R.string.sym_crank_no_start_hint, LIVE_ROUTE,
        ),
        Symptom(
            "cold_start", R.string.sym_cold_start,
            listOf("battery" to 4, "plugs" to 4, "ect" to 3, "fuel_pump" to 2, "coil" to 2, "throttle" to 2, "compression" to 1),
            listOf(
                q("q1", R.string.sym_cold_start_q1, mapOf("battery" to 4), mapOf("battery" to -2)),
                q("q2", R.string.sym_cold_start_q2, mapOf("plugs" to 3), mapOf("plugs" to -1)),
                q("q3", R.string.sym_cold_start_q3, mapOf("fuel_pump" to 4), mapOf("fuel_pump" to -1)),
                q("q4", R.string.sym_cold_start_q4, mapOf("plugs" to 1, "coil" to 1, "ect" to 1, "throttle" to 1)),
            ),
            R.string.sym_cold_start_hint, LIVE_ROUTE,
        ),
        Symptom(
            "hot_start", R.string.sym_hot_start,
            listOf("fuel_pump" to 3, "injectors" to 3, "ect" to 3, "ckp" to 3, "coil" to 2),
            listOf(
                q("q1", R.string.sym_hot_start_q1, mapOf("injectors" to 2, "fuel_pump" to 2)),
                q("q2", R.string.sym_hot_start_q2, mapOf("injectors" to 3, "ect" to 1), mapOf("injectors" to -1)),
                q("q3", R.string.sym_hot_start_q3, mapOf("ckp" to 4, "coil" to 2), mapOf("ckp" to -1)),
                q("q4", R.string.sym_hot_start_q4, mapOf("ect" to 5), mapOf("ect" to -2)),
            ),
            R.string.sym_hot_start_hint, LIVE_ROUTE,
        ),
        Symptom(
            "rough_idle", R.string.sym_rough_idle,
            listOf("plugs" to 4, "coil" to 4, "vacuum" to 3, "throttle" to 3, "injectors" to 2, "mounts" to 2, "maf_map" to 1, "compression" to 1),
            listOf(
                q("q1", R.string.sym_rough_idle_q1, mapOf("coil" to 2, "plugs" to 2, "injectors" to 1), mapOf("mounts" to 1)),
                q("q2", R.string.sym_rough_idle_q2, mapOf("throttle" to 2, "vacuum" to 2, "mounts" to 2), mapOf("coil" to 1, "plugs" to 1)),
                q("q3", R.string.sym_rough_idle_q3, mapOf("vacuum" to 5), mapOf("vacuum" to -1)),
                q("q4", R.string.sym_rough_idle_q4, mapOf("throttle" to 2, "mounts" to 2)),
                q("q5", R.string.sym_rough_idle_q5, mapOf("coil" to 4, "plugs" to 1)),
            ),
            R.string.sym_rough_idle_hint, MISFIRE_ROUTE,
        ),
        Symptom(
            "power_loss", R.string.sym_power_loss,
            listOf(
                "fuel_filter" to 3, "fuel_pump" to 3, "air_filter" to 3, "catalyst" to 3, "plugs" to 3, "coil" to 2,
                "maf_map" to 2, "pedal" to 2, "clutch" to 2, "compression" to 1, "timing" to 1,
            ),
            listOf(
                q("q1", R.string.sym_power_loss_q1, mapOf("maf_map" to 2, "coil" to 2, "pedal" to 2, "catalyst" to 1), mapOf("fuel_filter" to 1, "clutch" to 1, "air_filter" to 1)),
                q("q2", R.string.sym_power_loss_q2, mapOf("fuel_pump" to 2, "fuel_filter" to 2, "catalyst" to 2)),
                q("q3", R.string.sym_power_loss_q3, mapOf("clutch" to 6), mapOf("clutch" to -2)),
                q("q4", R.string.sym_power_loss_q4, mapOf("pedal" to 4)),
                q("q5", R.string.sym_power_loss_q5, mapOf("catalyst" to 4)),
            ),
            R.string.sym_power_loss_hint, DTC_ROUTE,
        ),
        Symptom(
            "high_fuel", R.string.sym_high_fuel,
            listOf(
                "driving" to 4, "tyres" to 3, "o2" to 3, "ect" to 3, "thermo_open" to 3, "air_filter" to 2,
                "plugs" to 2, "injectors" to 2, "caliper" to 2, "maf_map" to 2,
            ),
            listOf(
                q("q1", R.string.sym_high_fuel_q1, mapOf("driving" to 4, "thermo_open" to 1), mapOf("driving" to -2)),
                q("q2", R.string.sym_high_fuel_q2, mapOf("thermo_open" to 4, "ect" to 2)),
                q("q3", R.string.sym_high_fuel_q3, mapOf("tyres" to -2), mapOf("tyres" to 2)),
                q("q4", R.string.sym_high_fuel_q4, mapOf("caliper" to 5)),
                q("q5", R.string.sym_high_fuel_q5, mapOf("o2" to 2, "maf_map" to 2, "ect" to 1)),
            ),
            R.string.sym_high_fuel_hint, LIVE_ROUTE,
        ),
        Symptom(
            "smoke", R.string.sym_smoke,
            listOf("condensation" to 3, "head_gasket" to 3, "oil_burning" to 3, "injectors" to 2, "fuel_pressure_high" to 2, "ect" to 2, "air_filter" to 2),
            listOf(
                q("q1", R.string.sym_smoke_q1, mapOf("head_gasket" to 4, "condensation" to -3), mapOf("condensation" to 3)),
                q("q2", R.string.sym_smoke_q2, mapOf("head_gasket" to 5), mapOf("head_gasket" to -2), Danger(R.string.safety_head_gasket, true)),
                q("q3", R.string.sym_smoke_q3, mapOf("oil_burning" to 6), mapOf("oil_burning" to -2)),
                q("q4", R.string.sym_smoke_q4, mapOf("injectors" to 3, "fuel_pressure_high" to 3, "ect" to 2, "air_filter" to 1), mapOf("injectors" to -1)),
            ),
            R.string.sym_smoke_hint, LIVE_ROUTE,
        ),
        Symptom(
            "overheat", R.string.sym_overheat,
            listOf("coolant" to 5, "fan" to 4, "thermo_closed" to 4, "radiator" to 2, "water_pump" to 2, "head_gasket" to 2),
            listOf(
                q("q1", R.string.sym_overheat_q1, mapOf("coolant" to 4, "head_gasket" to 1), mapOf("coolant" to -3)),
                q("q2", R.string.sym_overheat_q2, mapOf("fan" to 5), mapOf("thermo_closed" to 1, "water_pump" to 1, "radiator" to 1)),
                q("q3", R.string.sym_overheat_q3, mapOf("thermo_closed" to 5)),
                q("q4", R.string.sym_overheat_q4, mapOf("coolant" to 2, "water_pump" to 2, "head_gasket" to 1)),
                q("q5", R.string.sym_overheat_q5, mapOf("head_gasket" to 5)),
            ),
            R.string.sym_overheat_hint, LIVE_ROUTE,
            danger = Danger(R.string.safety_overheat, true),
        ),
        Symptom(
            "check_engine", R.string.sym_check_engine,
            listOf("o2" to 2, "coil" to 2, "plugs" to 2, "evap" to 2, "catalyst" to 2, "maf_map" to 2, "vacuum" to 2, "injectors" to 1),
            listOf(
                q("q1", R.string.sym_check_engine_q1, mapOf("coil" to 3, "plugs" to 3, "injectors" to 1), danger = Danger(R.string.safety_misfire, true)),
                q("q2", R.string.sym_check_engine_q2, mapOf("evap" to 4)),
                q("q3", R.string.sym_check_engine_q3, mapOf("coil" to 2, "plugs" to 2, "maf_map" to 1, "vacuum" to 1), mapOf("evap" to 1, "o2" to 1, "catalyst" to 1)),
            ),
            R.string.sym_check_engine_hint, DTC_ROUTE,
        ),
        Symptom(
            "battery_drain", R.string.sym_battery_drain,
            listOf("drain" to 4, "battery" to 4, "alternator" to 3, "short_trips" to 3, "terminals" to 2, "belt" to 1),
            listOf(
                q("q1", R.string.sym_battery_drain_q1, mapOf("battery" to 3), mapOf("battery" to -1)),
                q("q2", R.string.sym_battery_drain_q2, mapOf("drain" to 4, "battery" to 1)),
                q("q3", R.string.sym_battery_drain_q3, mapOf("short_trips" to 4), mapOf("short_trips" to -2)),
                q("q4", R.string.sym_battery_drain_q4, mapOf("alternator" to 5, "belt" to 2), mapOf("alternator" to -1)),
                q("q5", R.string.sym_battery_drain_q5, mapOf("drain" to 4)),
            ),
            R.string.sym_battery_drain_hint, BATTERY_ROUTE,
        ),
        Symptom(
            "no_charge", R.string.sym_no_charge,
            listOf("alternator" to 5, "belt" to 4, "alt_wiring" to 3, "terminals" to 2, "ground" to 2),
            listOf(
                q("q1", R.string.sym_no_charge_q1, mapOf("belt" to 4), mapOf("belt" to -1)),
                q("q2", R.string.sym_no_charge_q2, mapOf("alternator" to 2, "alt_wiring" to 2, "belt" to 1)),
                q("q3", R.string.sym_no_charge_q3, mapOf("alternator" to 3)),
                q("q4", R.string.sym_no_charge_q4, mapOf("alternator" to 2, "belt" to 1, "alt_wiring" to 1), mapOf("alternator" to -2)),
            ),
            R.string.sym_no_charge_hint, BATTERY_ROUTE,
        ),
        Symptom(
            "starter", R.string.sym_starter,
            listOf("starter" to 4, "starter_gear" to 3, "battery" to 3, "terminals" to 3, "relay" to 2, "ground" to 2),
            listOf(
                q("q1", R.string.sym_starter_q1, mapOf("starter_gear" to 5)),
                q("q2", R.string.sym_starter_q2, mapOf("starter" to 3, "terminals" to 2, "battery" to 1)),
                q("q3", R.string.sym_starter_q3, mapOf("relay" to 4, "starter" to 2)),
                q("q4", R.string.sym_starter_q4, mapOf("relay" to 3, "starter" to 2), danger = Danger(R.string.safety_starter_stuck, true)),
            ),
            R.string.sym_starter_hint, BATTERY_ROUTE,
        ),
        Symptom(
            "noise", R.string.sym_noise,
            listOf("valvetrain" to 3, "accessory" to 3, "detonation" to 3, "oil" to 3, "exhaust_leak" to 2, "bearings" to 2, "timing" to 2),
            listOf(
                q("q1", R.string.sym_noise_q1, mapOf("valvetrain" to 4, "oil" to 2)),
                q("q2", R.string.sym_noise_q2, mapOf("bearings" to 5, "oil" to 2), danger = Danger(R.string.safety_knock, true)),
                q("q3", R.string.sym_noise_q3, mapOf("detonation" to 5)),
                q("q4", R.string.sym_noise_q4, mapOf("accessory" to 4, "timing" to 1)),
                q("q5", R.string.sym_noise_q5, mapOf("exhaust_leak" to 4)),
                q("q6", R.string.sym_noise_q6, mapOf("oil" to 4, "bearings" to 2), danger = Danger(R.string.safety_oil_pressure, true)),
            ),
            R.string.sym_noise_hint, LIVE_ROUTE,
        ),
        Symptom(
            "no_accel", R.string.sym_no_accel,
            listOf("pedal" to 4, "fuel_pump" to 3, "fuel_filter" to 3, "catalyst" to 3, "clutch" to 2, "maf_map" to 2, "tcm" to 2, "coil" to 1),
            listOf(
                q("q1", R.string.sym_no_accel_q1, mapOf("pedal" to 3, "maf_map" to 2)),
                q("q2", R.string.sym_no_accel_q2, mapOf("pedal" to 4, "tcm" to 1)),
                q("q3", R.string.sym_no_accel_q3, mapOf("tcm" to 5)),
                q("q4", R.string.sym_no_accel_q4, mapOf("fuel_pump" to 2, "fuel_filter" to 2, "coil" to 2)),
                q("q5", R.string.sym_no_accel_q5, mapOf("catalyst" to 4)),
            ),
            R.string.sym_no_accel_hint, DTC_ROUTE,
            danger = Danger(R.string.safety_throttle, false),
        ),
        Symptom(
            "brakes", R.string.sym_brakes,
            listOf("pads" to 4, "brake_fluid" to 4, "discs" to 3, "caliper" to 3, "abs_sensor" to 2, "booster" to 2),
            listOf(
                q("q1", R.string.sym_brakes_q1, mapOf("pads" to 4, "discs" to 1)),
                q("q2", R.string.sym_brakes_q2, mapOf("brake_fluid" to 5)),
                q("q3", R.string.sym_brakes_q3, mapOf("booster" to 5)),
                q("q4", R.string.sym_brakes_q4, mapOf("discs" to 5)),
                q("q5", R.string.sym_brakes_q5, mapOf("caliper" to 4, "pads" to 1)),
                q("q6", R.string.sym_brakes_q6, mapOf("abs_sensor" to 5)),
            ),
            R.string.sym_brakes_hint, MODULES_ROUTE,
            danger = Danger(R.string.safety_brakes, true),
        ),
        Symptom(
            "gearbox", R.string.sym_gearbox,
            listOf("gear_oil" to 4, "clutch" to 3, "mounts" to 3, "tcm" to 3, "clutch_drive" to 2),
            listOf(
                q("q1", R.string.sym_gearbox_q1, mapOf("clutch" to 2, "clutch_drive" to 2, "tcm" to -4), mapOf("clutch" to -4, "clutch_drive" to -4, "tcm" to 2, "gear_oil" to 1)),
                q("q2", R.string.sym_gearbox_q2, mapOf("clutch" to 3, "gear_oil" to 2, "tcm" to 1)),
                q("q3", R.string.sym_gearbox_q3, mapOf("mounts" to 4)),
                q("q4", R.string.sym_gearbox_q4, mapOf("gear_oil" to 3, "tcm" to 3)),
                q("q5", R.string.sym_gearbox_q5, mapOf("gear_oil" to 3)),
            ),
            R.string.sym_gearbox_hint, DTC_ROUTE,
            danger = Danger(R.string.safety_gearbox, false),
        ),
    )

    private val BY_ID = ALL.associateBy { it.id }

    fun byId(id: String): Symptom? = BY_ID[id]

    fun likelihood(score: Int): Likelihood = when {
        score >= 7 -> Likelihood.HIGH
        score >= 4 -> Likelihood.MEDIUM
        else -> Likelihood.LOW
    }

    /** Sabablarni javoblar bo'yicha saralaydi; teng og'irlikda boshlang'ich tartib saqlanadi. */
    fun rank(s: Symptom, answers: Map<String, Answer>): List<RankedCause> {
        val scores = LinkedHashMap<String, Int>()
        s.causes.forEach { (id, w) -> scores[id] = w }
        for (q in s.questions) {
            val delta = when (answers[q.id]) {
                Answer.YES -> q.yes
                Answer.NO -> q.no
                else -> null
            } ?: continue
            delta.forEach { (id, d) -> scores[id] = (scores[id] ?: 0) + d }
        }
        return scores.entries.withIndex()
            .sortedWith(compareByDescending<IndexedValue<Map.Entry<String, Int>>> { it.value.value }.thenBy { it.index })
            .map { (_, e) -> RankedCause(CAUSES.getValue(e.key), e.value, likelihood(e.value)) }
    }

    /** Faol ogohlantirishlar: belgining o'zi va "Ha" javobi berilgan xavfli savollar. */
    fun dangers(s: Symptom, answers: Map<String, Answer>): List<Danger> =
        listOfNotNull(s.danger) + s.questions.filter { answers[it.id] == Answer.YES }.mapNotNull { it.dangerOnYes }

    /** "q1=Y;q2=N" ko'rinishida saqlash va qayta o'qish (noma'lum savollar tashlab yuboriladi). */
    fun encodeAnswers(answers: Map<String, Answer>): String =
        answers.entries.sortedBy { it.key }.joinToString(";") { "${it.key}=${it.value.code}" }

    fun decodeAnswers(s: Symptom, text: String?): Map<String, Answer> {
        if (text.isNullOrBlank()) return emptyMap()
        val ids = s.questions.mapTo(HashSet()) { it.id }
        return text.split(';').mapNotNull { part ->
            val k = part.substringBefore('=', "")
            val a = Answer.entries.firstOrNull { it.code == part.substringAfter('=', "").firstOrNull() }
            if (k in ids && a != null) k to a else null
        }.toMap()
    }
}
