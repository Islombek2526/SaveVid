package uz.avtodiag.obd.obd

/** Qoldiq qayerdan olindi. */
enum class RangeSource {
    /** Bak datchigi (OBD 012F) — faqat benzin/dizel. */
    SENSOR,
    /** Quyilgan miqdordan sarflangan yoqilg'ini ayirish orqali. */
    TRACKED,
}

data class RangeEstimate(
    /** Bakdagi qoldiq (L yoki m³). */
    val remaining: Double,
    /** Necha km ga yetadi; o'rtacha sarf noma'lum bo'lsa — null. */
    val km: Double?,
    val source: RangeSource,
    /** Datchik bo'yicha foiz (bo'lsa). */
    val levelPercent: Double? = null,
)

/** Uzoq muddatli o'rtacha sarf uchun yig'indi (oxirgi ~[WINDOW_KM] km ko'proq ta'sir qiladi). */
data class FuelStats(val fuel: Double = 0.0, val km: Double = 0.0) {
    val averagePer100km: Double?
        get() = if (km >= MIN_KM) (fuel / km * 100.0).takeIf { it in 1.0..60.0 } else null

    fun add(dFuel: Double, dKm: Double): FuelStats {
        if (dFuel < 0 || dKm < 0) return this
        var f = fuel + dFuel
        var k = km + dKm
        // eski ma'lumotning ta'sirini kamaytirish: yig'indini oyna hajmida ushlab turamiz
        if (k > WINDOW_KM) {
            val scale = WINDOW_KM / k
            f *= scale
            k = WINDOW_KM
        }
        return FuelStats(f, k)
    }

    companion object {
        const val WINDOW_KM = 500.0
        const val MIN_KM = 20.0
    }
}

object FuelRange {
    /**
     * @param levelPercent bak datchigi (012F), faqat benzin/dizel uchun beriladi
     * @param capacity bak (ballon) hajmi; 0 — kiritilmagan
     * @param tracked quyilganidan beri hisoblangan qoldiq
     * @param averagePer100 o'rtacha sarf (uzoq muddatli, bo'lmasa joriy safar)
     */
    fun estimate(levelPercent: Double?, capacity: Double, tracked: Double?, averagePer100: Double?): RangeEstimate? {
        val (remaining, source) = when {
            levelPercent != null && capacity > 0 -> levelPercent.coerceIn(0.0, 100.0) / 100.0 * capacity to RangeSource.SENSOR
            tracked != null -> tracked.coerceAtLeast(0.0) to RangeSource.TRACKED
            else -> return null
        }
        val km = averagePer100?.takeIf { it > 0 }?.let { remaining / it * 100.0 }
        return RangeEstimate(remaining, km, source, if (source == RangeSource.SENSOR) levelPercent else null)
    }
}
