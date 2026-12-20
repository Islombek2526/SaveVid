package uz.avtodiag.obd.care.model

import androidx.annotation.StringRes
import uz.avtodiag.obd.R
import uz.avtodiag.obd.obd.FuelType

/** Bazada enum nomi matn sifatida saqlanadi; noma'lum qiymat (masalan, buzuq zaxira) ilovani yiqitmasin. */
inline fun <reified E : Enum<E>> enumOrNull(name: String?): E? =
    name?.let { n -> enumValues<E>().firstOrNull { it.name == n } }

/** Avtomobil yoqilg'isi. [unit] — o'lchov birligi (l, m³, kVt·soat). */
enum class CarFuel(@StringRes val label: Int, val unit: FuelUnit) {
    PETROL(R.string.cf_petrol, FuelUnit.LITRE),
    CNG(R.string.cf_cng, FuelUnit.CUBIC_METRE),
    LPG(R.string.cf_lpg, FuelUnit.LITRE),
    DIESEL(R.string.cf_diesel, FuelUnit.LITRE),
    ELECTRIC(R.string.cf_electric, FuelUnit.KWH),
    HYBRID(R.string.cf_hybrid, FuelUnit.LITRE),
    ;

    val isGas get() = this == CNG || this == LPG

    /** OBD sarf hisoblagichi uchun mos tur (elektrda yo'q). */
    val obd: FuelType?
        get() = when (this) {
            PETROL, HYBRID -> FuelType.PETROL
            DIESEL -> FuelType.DIESEL
            LPG -> FuelType.LPG
            CNG -> FuelType.CNG
            ELECTRIC -> null
        }

    companion object {
        fun of(name: String?): CarFuel = enumOrNull<CarFuel>(name) ?: PETROL
    }
}

enum class FuelUnit(@StringRes val short: Int, @StringRes val per100: Int) {
    LITRE(R.string.unit_l, R.string.fl_per100_l),
    CUBIC_METRE(R.string.unit_m3, R.string.fl_per100_m3),
    KWH(R.string.unit_kwh, R.string.fl_per100_kwh),
}

/** Xizmat turlari guruhi — tarixdagi filtr chiplari uchun. */
enum class ServiceGroup(@StringRes val label: Int) {
    OIL(R.string.sg_oil), FILTERS(R.string.sg_filters), BRAKES(R.string.sg_brakes),
    ENGINE(R.string.sg_engine), TIRES(R.string.sg_tires), OTHER(R.string.sg_other),
}

/**
 * Xizmat turlari. [defKm]/[defMonths] — foydalanuvchi bergan umumiy standart oraliqlar
 * (o'zgartirish mumkin); qolganlari uchun standart yo'q — kuzatish o'chiq turadi.
 */
enum class ServiceType(@StringRes val label: Int, val group: ServiceGroup, val defKm: Int? = null, val defMonths: Int? = null) {
    OIL(R.string.st_oil, ServiceGroup.OIL, 8000, 6),
    OIL_FILTER(R.string.st_oil_filter, ServiceGroup.FILTERS, 8000, 6),
    AIR_FILTER(R.string.st_air_filter, ServiceGroup.FILTERS, 15000, 12),
    CABIN_FILTER(R.string.st_cabin_filter, ServiceGroup.FILTERS, 15000, 12),
    FUEL_FILTER(R.string.st_fuel_filter, ServiceGroup.FILTERS),
    BRAKE_PADS(R.string.st_brake_pads, ServiceGroup.BRAKES),
    BRAKE_FLUID(R.string.st_brake_fluid, ServiceGroup.BRAKES, 40000, 24),
    COOLANT(R.string.st_coolant, ServiceGroup.ENGINE, 60000, 36),
    GEARBOX_OIL(R.string.st_gearbox_oil, ServiceGroup.OIL),
    SPARK_PLUGS(R.string.st_spark_plugs, ServiceGroup.ENGINE, 30000, 24),
    TIMING_BELT(R.string.st_timing_belt, ServiceGroup.ENGINE, 60000, 48),
    BATTERY(R.string.st_battery, ServiceGroup.ENGINE),
    TIRES(R.string.st_tires, ServiceGroup.TIRES),
    ALIGNMENT(R.string.st_alignment, ServiceGroup.TIRES),
    GAS_EQUIPMENT(R.string.st_gas_equipment, ServiceGroup.OTHER),
    OTHER(R.string.st_other, ServiceGroup.OTHER),
    ;

    val hasDefault get() = defKm != null || defMonths != null

    companion object {
        fun of(name: String?): ServiceType = enumOrNull<ServiceType>(name) ?: OTHER

        /** Oraliq kuzatiladigan turlar ("Boshqa"dan tashqari). */
        val TRACKABLE = entries.filter { it != OTHER }
    }
}

/** Boshqa xarajatlar turkumlari (xizmat va yoqilg'i o'z jadvalida). */
enum class ExpenseCategory(@StringRes val label: Int) {
    REPAIR(R.string.ec_repair),
    INSURANCE(R.string.ec_insurance),
    INSPECTION(R.string.ec_inspection),
    FINE(R.string.ec_fine),
    WASH(R.string.ec_wash),
    PARKING(R.string.ec_parking),
    TOLL(R.string.ec_toll),
    TIRES(R.string.ec_tires),
    ACCESSORIES(R.string.ec_accessories),
    TAX(R.string.ec_tax),
    LOAN(R.string.ec_loan),
    TOW(R.string.ec_tow),
    OTHER(R.string.ec_other),
    ;

    companion object {
        fun of(name: String?): ExpenseCategory = enumOrNull<ExpenseCategory>(name) ?: OTHER
    }
}

/** Yagona hisobot turkumi: 13 ta xarajat turkumi + "Texnik xizmat" + "Yoqilg'i" = 15. */
enum class UnifiedCategory(@StringRes val label: Int) {
    FUEL(R.string.uc_fuel),
    SERVICE(R.string.uc_service),
    REPAIR(R.string.ec_repair),
    INSURANCE(R.string.ec_insurance),
    INSPECTION(R.string.ec_inspection),
    FINE(R.string.ec_fine),
    WASH(R.string.ec_wash),
    PARKING(R.string.ec_parking),
    TOLL(R.string.ec_toll),
    TIRES(R.string.ec_tires),
    ACCESSORIES(R.string.ec_accessories),
    TAX(R.string.ec_tax),
    LOAN(R.string.ec_loan),
    TOW(R.string.ec_tow),
    OTHER(R.string.ec_other),
    ;

    companion object {
        fun of(c: ExpenseCategory): UnifiedCategory = valueOf(c.name)
    }
}

enum class PaymentMethod(@StringRes val label: Int) {
    CASH(R.string.pm_cash), CARD(R.string.pm_card), TRANSFER(R.string.pm_transfer);

    companion object {
        fun of(name: String?): PaymentMethod? = enumOrNull<PaymentMethod>(name)
    }
}

enum class ReminderGroup(@StringRes val label: Int) {
    DOCUMENTS(R.string.rg_documents), TECH(R.string.rg_tech), OTHER(R.string.rg_other),
}

/**
 * Eslatma turlari. [userCreatable] = false — bazada saqlanmaydi, boshqa ma'lumotdan hisoblanadi
 * (xizmat oraliqlari, takrorlanadigan xarajatlar, probeg eslatmasi).
 */
enum class ReminderType(
    @StringRes val label: Int,
    val group: ReminderGroup,
    val userCreatable: Boolean = true,
    /** Faqat sana bo'yicha (hujjatlar). */
    val dateOnly: Boolean = false,
) {
    OSAGO(R.string.rt_osago, ReminderGroup.DOCUMENTS, dateOnly = true),
    KASKO(R.string.rt_kasko, ReminderGroup.DOCUMENTS, dateOnly = true),
    INSPECTION(R.string.rt_inspection, ReminderGroup.DOCUMENTS, dateOnly = true),
    LICENSE(R.string.rt_license, ReminderGroup.DOCUMENTS, dateOnly = true),
    POWER_OF_ATTORNEY(R.string.rt_attorney, ReminderGroup.DOCUMENTS, dateOnly = true),
    TINT_PERMIT(R.string.rt_tint, ReminderGroup.DOCUMENTS, dateOnly = true),
    GAS_CYLINDER(R.string.rt_gas_cylinder, ReminderGroup.DOCUMENTS, dateOnly = true),
    SERVICE(R.string.rt_service, ReminderGroup.TECH, userCreatable = false),
    SEASONAL_TIRES(R.string.rt_seasonal_tires, ReminderGroup.TECH, dateOnly = true),
    BATTERY_CHECK(R.string.rt_battery, ReminderGroup.TECH),
    TIRE_PRESSURE(R.string.rt_tire_pressure, ReminderGroup.TECH),
    RECURRING_EXPENSE(R.string.rt_recurring, ReminderGroup.OTHER, userCreatable = false),
    MILEAGE_UPDATE(R.string.rt_mileage, ReminderGroup.OTHER, userCreatable = false),
    CUSTOM(R.string.rt_custom, ReminderGroup.OTHER),
    ;

    /** "Muhim muddatlar" kanali: hujjatlar. */
    val important get() = group == ReminderGroup.DOCUMENTS

    companion object {
        fun of(name: String?): ReminderType = enumOrNull<ReminderType>(name) ?: CUSTOM

        /** Tezkor sozlashdagi asosiy hujjatlar. */
        val QUICK_SETUP = listOf(OSAGO, INSPECTION, LICENSE, KASKO, POWER_OF_ATTORNEY, TINT_PERMIT)
    }
}

enum class TriggerMode(@StringRes val label: Int) {
    DATE(R.string.tm_date), MILEAGE(R.string.tm_mileage), BOTH(R.string.tm_both);

    val usesDate get() = this != MILEAGE
    val usesKm get() = this != DATE

    companion object {
        fun of(name: String?): TriggerMode = enumOrNull<TriggerMode>(name) ?: DATE
    }
}
