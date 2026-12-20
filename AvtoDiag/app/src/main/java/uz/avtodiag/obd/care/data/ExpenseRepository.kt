package uz.avtodiag.obd.care.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import uz.avtodiag.obd.care.logic.ExpenseAggregator
import uz.avtodiag.obd.care.logic.ReminderEvaluator
import uz.avtodiag.obd.care.logic.UnifiedExpense
import uz.avtodiag.obd.data.db.ExpenseDao
import uz.avtodiag.obd.data.db.ExpenseEntity
import uz.avtodiag.obd.data.db.FuelDao
import uz.avtodiag.obd.data.db.ServiceDao
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ExpenseRepository @Inject constructor(
    private val dao: ExpenseDao,
    serviceDao: ServiceDao,
    fuelDao: FuelDao,
    private val garage: GarageRepository,
    private val photos: PhotoStore,
    private val prefs: CarePrefs,
) {
    fun observe(vehicleId: Long): Flow<List<ExpenseEntity>> = dao.observe(vehicleId)
    suspend fun byId(id: Long): ExpenseEntity? = dao.byId(id)

    /**
     * Barcha xarajatlar yagona ro'yxatda: yoqilg'i + texnik xizmat + boshqa (asl jadvallardan o'qiladi, nusxa olinmaydi).
     * Faqat garajdagi avtomobillar.
     */
    val unified: Flow<List<UnifiedExpense>> =
        combine(serviceDao.observeAllRecords(), fuelDao.observeAll(), dao.observeAll(), garage.garage) { s, f, e, cars ->
            val ids = cars.mapTo(HashSet()) { it.id }
            ExpenseAggregator.unify(
                s.filter { it.vehicleId in ids }, f.filter { it.vehicleId in ids }, e.filter { it.vehicleId in ids },
                ZoneId.systemDefault(),
            )
        }

    /** Takrorlanadigan xarajatlar va keyingi to'lov sanasi (har bir seriyadan oxirgisi). */
    val upcomingRecurring: Flow<List<Pair<ExpenseEntity, LocalDate>>> = dao.observeRecurring().map { list ->
        ReminderEvaluator.activeRecurring(list).mapNotNull { e -> ReminderEvaluator.nextPayment(e)?.let { e to it } }
            .sortedBy { it.second }
    }

    suspend fun save(e: ExpenseEntity): Long {
        val clean = e.copy(
            title = e.title?.trim()?.ifEmpty { null }, notes = e.notes?.trim()?.ifEmpty { null },
            recurrenceMonths = if (e.recurring) e.recurrenceMonths else null,
        )
        val id = if (e.id == 0L) dao.insert(clean.copy(createdAt = System.currentTimeMillis())) else {
            val old = dao.byId(e.id)
            dao.update(clean)
            if (old?.receipt != null && old.receipt != e.receipt) photos.delete(old.receipt)
            e.id
        }
        garage.raiseMileage(e.vehicleId, e.mileage)
        return id
    }

    suspend fun delete(id: Long) {
        val e = dao.byId(id) ?: return
        dao.delete(id)
        photos.delete(e.receipt)
    }

    suspend fun titles(): List<String> = dao.titleSuggestions()

    fun budget(vehicleId: Long): Flow<Long?> = prefs.budget(vehicleId)
    val budgets: Flow<Map<Long, Long>> = prefs.budgets
    suspend fun setBudget(vehicleId: Long, amount: Long?) = prefs.setBudget(vehicleId, amount)
}
