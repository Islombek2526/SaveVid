package uz.avtodiag.obd.care.data

import kotlinx.coroutines.flow.first
import uz.avtodiag.obd.care.logic.BudgetLevel
import uz.avtodiag.obd.care.logic.ExpenseAggregator
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject
import javax.inject.Singleton

/** Saqlashdan keyin: shu oy byudjetining holati (80% dan oshsa — ogohlantirish, 100% dan oshsa — oshib ketdi). */
@Singleton
class BudgetChecker @Inject constructor(
    private val expenses: ExpenseRepository,
    private val prefs: CarePrefs,
) {
    data class Status(val level: BudgetLevel, val spent: Long, val limit: Long?) {
        val percent: Int get() = if (limit != null && limit > 0) (spent * 100 / limit).toInt() else 0
    }

    /** Faqat joriy oyga tegishli yozuvlar uchun ogohlantiradi (eski sana kiritilsa — jim). */
    suspend fun check(vehicleId: Long, date: LocalDate): Status {
        val limit = prefs.budget(vehicleId).first()
        val ym = YearMonth.from(date)
        if (limit == null || limit <= 0 || ym != YearMonth.now()) return Status(BudgetLevel.OK, 0, limit)
        val spent = expenses.unified.first()
            .filter { it.vehicleId == vehicleId && YearMonth.from(it.date) == ym }
            .sumOf { it.amount }
        return Status(ExpenseAggregator.budgetLevel(spent, limit), spent, limit)
    }
}
