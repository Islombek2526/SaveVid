package uz.avtodiag.obd.care.logic

import uz.avtodiag.obd.care.model.ServiceType
import uz.avtodiag.obd.data.db.ServiceIntervalEntity
import uz.avtodiag.obd.data.db.ServiceRecordEntity
import java.time.LocalDate
import kotlin.math.roundToInt

enum class ServiceState { OVERDUE, SOON, GOOD, NO_DATA }

/**
 * Bitta xizmat turining holati. [used] — oraliqning qancha qismi o'tgan (1.0 = muddat keldi);
 * km va vaqtdan qaysi biri oldin tugasa, o'sha asos ([byKm]).
 */
data class ServiceStatus(
    val type: ServiceType,
    val interval: ServiceIntervalEntity,
    val lastDate: LocalDate?,
    val lastKm: Int?,
    val dueDate: LocalDate?,
    val dueKm: Int?,
    val daysLeft: Int?,
    val kmLeft: Int?,
    val byKm: Boolean,
    val used: Double?,
    val state: ServiceState,
) {
    /** Progress foizi (0–100+). */
    val percent: Int? get() = used?.let { (it * 100).roundToInt().coerceAtLeast(0) }
}

/**
 * Holat qoidalari: oraliqning 70% dan kami o'tgan — yashil, 70–100% — sariq, 100% dan oshgan — qizil,
 * hali birorta yozuv (yoki qo'lda kiritilgan "oxirgi marta") yo'q — kulrang.
 */
object ServiceStatusCalculator {
    const val SOON_AT = 0.7

    fun status(interval: ServiceIntervalEntity, last: ServiceRecordEntity?, currentKm: Int?, today: LocalDate): ServiceStatus {
        val type = ServiceType.of(interval.type)
        val baseDate = interval.baseDate?.let(Dates::ofEpochDay)
        val recDate = last?.let { Dates.ofEpochDay(it.date) }
        val (lastDate, lastKm) = when {
            recDate != null && (baseDate == null || !recDate.isBefore(baseDate)) -> recDate to last.mileage
            baseDate != null || interval.baseKm != null -> baseDate to interval.baseKm
            else -> null to null
        }
        val iKm = interval.intervalKm?.takeIf { it > 0 }
        val iMonths = interval.intervalMonths?.takeIf { it > 0 }

        val dueKm = if (iKm != null && lastKm != null) lastKm + iKm else null
        val km = currentKm?.let { maxOf(it, lastKm ?: 0) }
        val kmLeft = if (dueKm != null && km != null) dueKm - km else null
        val kmUsed = if (iKm != null && lastKm != null && km != null) (km - lastKm).toDouble() / iKm else null

        val dueDate = if (iMonths != null && lastDate != null) lastDate.plusMonths(iMonths.toLong()) else null
        val daysLeft = dueDate?.let { Dates.daysBetween(today, it) }
        val timeUsed = if (dueDate != null && lastDate != null) {
            val total = Dates.daysBetween(lastDate, dueDate).coerceAtLeast(1)
            Dates.daysBetween(lastDate, today).toDouble() / total
        } else null

        val used = listOfNotNull(kmUsed, timeUsed).maxOrNull()?.coerceAtLeast(0.0)
        val byKm = when {
            kmUsed == null -> false
            timeUsed == null -> true
            else -> kmUsed >= timeUsed
        }
        val state = when {
            used == null -> ServiceState.NO_DATA
            used > 1.0 -> ServiceState.OVERDUE
            used >= SOON_AT -> ServiceState.SOON
            else -> ServiceState.GOOD
        }
        return ServiceStatus(type, interval, lastDate, lastKm, dueDate, dueKm, daysLeft, kmLeft, byKm, used, state)
    }

    /** Har bir tur uchun oxirgi yozuv (sana, keyin probeg bo'yicha). */
    fun lastByType(records: List<ServiceRecordEntity>): Map<String, ServiceRecordEntity> =
        records.groupBy { it.type }.mapValues { (_, list) -> list.maxWith(compareBy({ it.date }, { it.mileage }, { it.id })) }

    /** Yoqilgan oraliqlar holati: muddati o'tgan birinchi, keyin eng ko'p o'tgani. */
    fun all(intervals: List<ServiceIntervalEntity>, records: List<ServiceRecordEntity>, currentKm: Int?, today: LocalDate): List<ServiceStatus> {
        val last = lastByType(records)
        return intervals.filter { it.enabled && ServiceType.of(it.type) != ServiceType.OTHER }
            .map { status(it, last[it.type], currentKm, today) }
            .sortedWith(compareBy({ it.state.ordinal }, { -(it.used ?: -1.0) }))
    }
}
