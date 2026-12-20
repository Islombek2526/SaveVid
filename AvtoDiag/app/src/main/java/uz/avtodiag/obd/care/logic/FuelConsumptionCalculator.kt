package uz.avtodiag.obd.care.logic

import uz.avtodiag.obd.care.model.CarFuel
import uz.avtodiag.obd.data.db.FuelRecordEntity
import java.time.ZoneId

/** Ikki to'liq quyish orasidagi oraliq: shu oraliqda quyilgan jami miqdor va bosib o'tilgan masofa. */
data class FuelInterval(
    val fuel: CarFuel,
    val fromId: Long,
    val toId: Long,
    val startKm: Int,
    val endKm: Int,
    val quantity: Double,
    val cost: Long,
    val endTime: Long,
) {
    val km: Int get() = endKm - startKm
    val per100: Double get() = quantity / km * 100.0
}

data class FuelStats(
    val fuel: CarFuel,
    val intervals: List<FuelInterval>,
    val last: Double?,
    val average: Double?,
    val best: Double?,
    val worst: Double?,
    val costPerKm: Double?,
    val monthlyCost: Double?,
    val totalQuantity: Double,
    val totalCost: Long,
    val records: Int,
) {
    /** Kamida ikkita to'liq quyish (bitta yaroqli oraliq) bo'lmasa — sarfni hisoblab bo'lmaydi. */
    val enough: Boolean get() = intervals.isNotEmpty()
    val costPer100: Double? get() = costPerKm?.times(100)
    val totalKm: Int get() = intervals.sumOf { it.km }
}

/**
 * "To'liq bak" usuli: ikki ketma-ket to'liq quyish orasidagi masofa va shu oraliqda quyilgan barcha miqdor.
 * sarf = jami miqdor ÷ km × 100. Har bir yoqilg'i turi alohida hisoblanadi; oldingi quyish yozilmay qolgan
 * ("missedPrevious") oraliq hisobga kirmaydi.
 */
object FuelConsumptionCalculator {
    /** Odatdagidan shuncha marta yuqori bo'lsa — ogohlantirish. */
    const val HIGH_FACTOR = 1.2

    private fun ordered(records: List<FuelRecordEntity>, fuel: CarFuel) =
        records.filter { CarFuel.of(it.fuel) == fuel }.sortedWith(compareBy({ it.time }, { it.mileage }, { it.id }))

    fun intervals(records: List<FuelRecordEntity>, fuel: CarFuel): List<FuelInterval> {
        val out = mutableListOf<FuelInterval>()
        var anchor: FuelRecordEntity? = null
        var qty = 0.0
        var cost = 0L
        var missed = false
        for (r in ordered(records, fuel)) {
            val a = anchor
            if (a == null) {
                if (r.fullTank) anchor = r
                continue
            }
            qty += r.quantity
            cost += r.total
            if (r.missedPrevious) missed = true
            if (r.fullTank) {
                val km = r.mileage - a.mileage
                if (!missed && km > 0 && qty > 0) {
                    out += FuelInterval(fuel, a.id, r.id, a.mileage, r.mileage, qty, cost, r.time)
                }
                anchor = r
                qty = 0.0
                cost = 0L
                missed = false
            }
        }
        return out
    }

    fun stats(records: List<FuelRecordEntity>, fuel: CarFuel, zone: ZoneId): FuelStats {
        val list = ordered(records, fuel)
        val ints = intervals(records, fuel)
        val km = ints.sumOf { it.km }
        val qty = ints.sumOf { it.quantity }
        val totalCost = list.sumOf { it.total }
        val months = if (list.isEmpty()) null else
            Dates.monthsInclusive(Dates.ofMillis(list.first().time, zone), Dates.ofMillis(list.last().time, zone))
        return FuelStats(
            fuel = fuel,
            intervals = ints,
            last = ints.lastOrNull()?.per100,
            average = if (km > 0) qty / km * 100.0 else null,
            best = ints.minOfOrNull { it.per100 },
            worst = ints.maxOfOrNull { it.per100 },
            costPerKm = if (km > 0) ints.sumOf { it.cost }.toDouble() / km else null,
            monthlyCost = months?.let { totalCost.toDouble() / it },
            totalQuantity = list.sumOf { it.quantity },
            totalCost = totalCost,
            records = list.size,
        )
    }

    /** Har bir yozuv uchun — shu yozuv bilan tugagan oraliq sarfi (tarix ro'yxati uchun). */
    fun perRecord(records: List<FuelRecordEntity>): Map<Long, Double> =
        records.map { CarFuel.of(it.fuel) }.distinct()
            .flatMap { f -> intervals(records, f) }
            .associate { it.toId to it.per100 }

    fun isHigh(value: Double, average: Double?): Boolean = average != null && average > 0 && value > average * HIGH_FACTOR

    /**
     * Gaz uskunasi tufayli tejalgan pul (taxminiy): gazda yurilgan masofa benzinda yurilganda ketadigan pul
     * minus gazga ketgan pul. Gazda yurilgan km = quyilgan gaz ÷ gazning o'rtacha sarfi × 100.
     */
    fun gasSavings(gas: FuelStats, petrolAverage: Double?, petrolPrice: Double?): Double? {
        val gasAvg = gas.average ?: return null
        if (petrolAverage == null || petrolPrice == null || petrolAverage <= 0 || petrolPrice <= 0) return null
        val kmOnGas = gas.totalQuantity / gasAvg * 100.0
        return kmOnGas * petrolAverage / 100.0 * petrolPrice - gas.totalCost
    }
}

/** Miqdor, narx va summa: istalgan ikkitasidan uchinchisi. */
object FuelMath {
    fun total(quantity: Double, price: Double): Long = Math.round(quantity * price)
    fun quantity(total: Long, price: Double): Double? = if (price > 0) total / price else null
    fun price(total: Long, quantity: Double): Double? = if (quantity > 0) total / quantity else null
}
