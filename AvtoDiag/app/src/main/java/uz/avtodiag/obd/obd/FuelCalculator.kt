package uz.avtodiag.obd.obd

/**
 * Yoqilg'i turlari. [afr] — stexiometrik havo/yoqilg'i nisbati,
 * [gramsPerUnit] — 1 litr (yoki metan uchun 1 m³) massasi.
 */
enum class FuelType(val afr: Double, val gramsPerUnit: Double, val isVolumeGas: Boolean = false) {
    PETROL(14.7, 745.0),
    DIESEL(14.5, 832.0),
    /** Propan-butan (suyultirilgan, litr). */
    LPG(15.5, 540.0),
    /** Metan (siqilgan, m³). */
    CNG(17.2, 720.0, isVolumeGas = true),
}

/** Bir lahzadagi o'lchovlar (mavjud bo'lmaganlari null). */
data class FuelInputs(
    val speedKmh: Double? = null,
    val rpm: Double? = null,
    val mafGs: Double? = null,
    val mapKpa: Double? = null,
    val iatC: Double? = null,
    val lambda: Double? = null,
    /** PID 015E — blok hisoblagan sarf (L/soat). */
    val ecuRateLph: Double? = null,
)

enum class FuelMethod { ECU_RATE, MAF, SPEED_DENSITY, NONE }

data class FuelRate(val unitsPerHour: Double, val method: FuelMethod)

object FuelCalculator {
    /** Hajmiy samaradorlik (speed-density uchun taxminiy). */
    const val VOLUMETRIC_EFFICIENCY = 0.85
    private const val R_AIR = 287.05

    /**
     * Sarfni hisoblash. Gaz (metan/propan) uchun blokning 015E qiymati ishlatilmaydi —
     * u benzin forsunkalariga tegishli; o'rniga havo sarfi va gazning AFR'idan hisoblanadi.
     */
    fun rate(input: FuelInputs, fuel: FuelType, displacementL: Double): FuelRate? {
        if (input.ecuRateLph != null && (fuel == FuelType.PETROL || fuel == FuelType.DIESEL)) {
            return FuelRate(input.ecuRateLph, FuelMethod.ECU_RATE)
        }
        if (fuel == FuelType.DIESEL) return null // dizel kambag'al aralashmada ishlaydi — havodan hisoblab bo'lmaydi
        val (air, method) = when {
            input.mafGs != null -> input.mafGs to FuelMethod.MAF
            input.mapKpa != null && input.rpm != null && input.iatC != null && displacementL > 0 ->
                speedDensityAir(input.rpm, input.mapKpa, input.iatC, displacementL) to FuelMethod.SPEED_DENSITY
            else -> return null
        }
        val lambda = input.lambda?.takeIf { it in 0.5..2.0 } ?: 1.0
        val fuelGs = air / (fuel.afr * lambda)
        return FuelRate(fuelGs * 3600.0 / fuel.gramsPerUnit, method)
    }

    /** Havo massasi (g/s) = aylanish/120 × hajm × VE × zichlik(P/RT). */
    fun speedDensityAir(rpm: Double, mapKpa: Double, iatC: Double, displacementL: Double): Double {
        val density = (mapKpa * 1000.0) / (R_AIR * (iatC + 273.15)) // kg/m³
        val volumePerSec = rpm / 120.0 * (displacementL / 1000.0) * VOLUMETRIC_EFFICIENCY // m³/s
        return density * volumePerSec * 1000.0
    }

    /** 100 km ga sarf (harakatda bo'lsa). */
    fun per100km(unitsPerHour: Double, speedKmh: Double?): Double? =
        if (speedKmh != null && speedKmh >= 5) unitsPerHour / speedKmh * 100.0 else null
}

/** Safar hisoblagichi: yoqilg'i va masofani vaqt bo'yicha integrallaydi. */
class FuelTrip {
    var fuelUnits = 0.0; private set
    var distanceKm = 0.0; private set
    var seconds = 0.0; private set

    fun add(unitsPerHour: Double, speedKmh: Double, dtSec: Double) {
        if (dtSec <= 0 || dtSec > 10) return // uzilishlardan keyingi katta bo'shliqlarni hisobga olmaymiz
        fuelUnits += unitsPerHour * dtSec / 3600.0
        distanceKm += speedKmh * dtSec / 3600.0
        seconds += dtSec
    }

    val averagePer100km: Double? get() = if (distanceKm >= 0.5) fuelUnits / distanceKm * 100.0 else null

    fun reset() { fuelUnits = 0.0; distanceKm = 0.0; seconds = 0.0 }
}
