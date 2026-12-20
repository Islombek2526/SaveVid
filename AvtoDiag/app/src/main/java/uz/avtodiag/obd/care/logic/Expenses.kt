package uz.avtodiag.obd.care.logic

import uz.avtodiag.obd.care.model.CarFuel
import uz.avtodiag.obd.care.model.ExpenseCategory
import uz.avtodiag.obd.care.model.ServiceType
import uz.avtodiag.obd.care.model.UnifiedCategory
import uz.avtodiag.obd.data.db.ExpenseEntity
import uz.avtodiag.obd.data.db.FuelRecordEntity
import uz.avtodiag.obd.data.db.ServiceRecordEntity
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

enum class ExpenseSource { FUEL, SERVICE, OTHER }

/**
 * Yagona ko'rinishdagi xarajat. Asl yozuvlar o'z jadvalida qoladi (nusxa olinmaydi) — shuning uchun
 * hech bir summa ikki marta hisoblanmaydi. [id] — asl yozuv id'si ([source] jadvalida).
 */
data class UnifiedExpense(
    val source: ExpenseSource,
    val id: Long,
    val vehicleId: Long,
    val category: UnifiedCategory,
    val title: String?,
    val serviceType: ServiceType? = null,
    val fuel: CarFuel? = null,
    val quantity: Double? = null,
    val amount: Long,
    val date: LocalDate,
    val mileage: Int?,
    val notes: String? = null,
    val payment: String? = null,
)

/** Davr: [from]..[to] (ikkalasi ham kiradi); null — chegara yo'q. */
data class DateRange(val from: LocalDate?, val to: LocalDate?) {
    operator fun contains(d: LocalDate) = (from == null || !d.isBefore(from)) && (to == null || !d.isAfter(to))

    companion object {
        val ALL = DateRange(null, null)
        fun month(ym: YearMonth) = DateRange(ym.atDay(1), ym.atEndOfMonth())
        fun year(y: Int) = DateRange(LocalDate.of(y, 1, 1), LocalDate.of(y, 12, 31))
    }
}

enum class BudgetLevel { OK, WARN, OVER }

data class ExpenseKpis(
    val total: Long,
    val monthlyAverage: Double?,
    val dailyAverage: Double?,
    val perKm: Double?,
    val biggest: UnifiedExpense?,
    val topCategory: Pair<UnifiedCategory, Long>?,
    val kmDriven: Int?,
)

object ExpenseAggregator {
    /** Byudjet: 80% dan oshsa — sariq, 100% dan oshsa — qizil. */
    const val WARN_AT = 0.8

    fun unify(
        services: List<ServiceRecordEntity>,
        fuels: List<FuelRecordEntity>,
        others: List<ExpenseEntity>,
        zone: ZoneId,
    ): List<UnifiedExpense> = buildList {
        services.forEach {
            val t = ServiceType.of(it.type)
            add(
                UnifiedExpense(
                    ExpenseSource.SERVICE, it.id, it.vehicleId, UnifiedCategory.SERVICE,
                    it.customTitle?.takeIf { s -> s.isNotBlank() && t == ServiceType.OTHER }, t, null, null,
                    it.totalCost, Dates.ofEpochDay(it.date), it.mileage, it.notes,
                ),
            )
        }
        fuels.forEach {
            add(
                UnifiedExpense(
                    ExpenseSource.FUEL, it.id, it.vehicleId, UnifiedCategory.FUEL, it.station, null,
                    CarFuel.of(it.fuel), it.quantity, it.total, Dates.ofMillis(it.time, zone), it.mileage, it.notes,
                ),
            )
        }
        others.forEach {
            add(
                UnifiedExpense(
                    ExpenseSource.OTHER, it.id, it.vehicleId, UnifiedCategory.of(ExpenseCategory.of(it.category)),
                    it.title, null, null, null, it.amount, Dates.ofEpochDay(it.date), it.mileage, it.notes, it.payment,
                ),
            )
        }
    }.sortedWith(compareByDescending<UnifiedExpense> { it.date }.thenByDescending { it.mileage ?: 0 }.thenByDescending { it.id })

    fun filter(list: List<UnifiedExpense>, range: DateRange, vehicleId: Long? = null) =
        list.filter { it.date in range && (vehicleId == null || it.vehicleId == vehicleId) }

    fun total(list: List<UnifiedExpense>): Long = list.sumOf { it.amount }

    /** Turkumlar bo'yicha jami (kattasi birinchi). */
    fun byCategory(list: List<UnifiedExpense>): List<Pair<UnifiedCategory, Long>> =
        list.groupBy { it.category }.map { (c, l) -> c to l.sumOf { it.amount } }
            .filter { it.second > 0 }.sortedByDescending { it.second }

    fun byMonth(list: List<UnifiedExpense>): Map<YearMonth, Long> =
        list.groupBy { YearMonth.from(it.date) }.mapValues { (_, l) -> l.sumOf { it.amount } }.toSortedMap()

    fun byMonthAndSource(list: List<UnifiedExpense>): Map<YearMonth, Map<ExpenseSource, Long>> =
        list.groupBy { YearMonth.from(it.date) }
            .mapValues { (_, l) -> l.groupBy { it.source }.mapValues { (_, x) -> x.sumOf { it.amount } } }
            .toSortedMap()

    fun byDay(list: List<UnifiedExpense>): List<Pair<LocalDate, List<UnifiedExpense>>> =
        list.groupBy { it.date }.toSortedMap(compareByDescending { it }).map { it.key to it.value }

    /** O'zgarish foizi (oldingi davr 0 bo'lsa — null). */
    fun changePercent(current: Long, previous: Long): Double? =
        if (previous > 0) (current - previous) * 100.0 / previous else null

    fun budgetLevel(spent: Long, limit: Long?): BudgetLevel = when {
        limit == null || limit <= 0 -> BudgetLevel.OK
        spent > limit -> BudgetLevel.OVER
        spent > limit * WARN_AT -> BudgetLevel.WARN
        else -> BudgetLevel.OK
    }

    /** Davrda bosib o'tilgan km: yozuvlardagi eng katta va eng kichik probeg farqi. */
    fun kmDriven(list: List<UnifiedExpense>): Int? {
        val kms = list.mapNotNull { it.mileage }.filter { it > 0 }
        if (kms.size < 2) return null
        return (kms.max() - kms.min()).takeIf { it > 0 }
    }

    /**
     * Asosiy ko'rsatkichlar. Davr chegarasi yo'q bo'lsa — birinchi yozuvdan bugungacha.
     * Bir nechta mashina bo'lsa km har biri uchun alohida hisoblanib qo'shiladi.
     */
    fun kpis(list: List<UnifiedExpense>, range: DateRange, today: LocalDate): ExpenseKpis {
        val total = total(list)
        val from = range.from ?: list.minOfOrNull { it.date }
        val to = minOf(range.to ?: today, today).let { t -> if (from != null && t.isBefore(from)) from else t }
        val days = if (from != null) Dates.daysBetween(from, to) + 1 else null
        val months = if (from != null) Dates.monthsInclusive(from, to) else null
        val km = list.groupBy { it.vehicleId }.values.mapNotNull { kmDriven(it) }.sum().takeIf { it > 0 }
        return ExpenseKpis(
            total = total,
            monthlyAverage = months?.let { total.toDouble() / it },
            dailyAverage = days?.let { total.toDouble() / it },
            perKm = km?.let { total.toDouble() / it },
            biggest = list.maxByOrNull { it.amount },
            topCategory = byCategory(list).firstOrNull(),
            kmDriven = km,
        )
    }
}
