package uz.avtodiag.obd.care.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import uz.avtodiag.obd.care.logic.CostSplit
import uz.avtodiag.obd.care.logic.ReminderEvaluator
import uz.avtodiag.obd.care.logic.ServiceStatus
import uz.avtodiag.obd.care.logic.ServiceStatusCalculator
import uz.avtodiag.obd.care.model.ServiceType
import uz.avtodiag.obd.care.model.km
import uz.avtodiag.obd.data.db.Migrations
import uz.avtodiag.obd.data.db.NotifyStateDao
import uz.avtodiag.obd.data.db.ServiceDao
import uz.avtodiag.obd.data.db.ServiceIntervalEntity
import uz.avtodiag.obd.data.db.ServiceRecordEntity
import uz.avtodiag.obd.data.db.VehicleDao
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/** Bir yoki bir nechta xizmat bitta tashrifda (umumiy sana, probeg va chek). */
data class ServiceVisit(
    val types: List<ServiceType>,
    val customTitle: String?,
    val date: LocalDate,
    val mileage: Int,
    val partsCost: Long?,
    val laborCost: Long?,
    val partBrand: String?,
    val serviceCenter: String?,
    val notes: String?,
)

@Singleton
class ServiceRepository @Inject constructor(
    private val dao: ServiceDao,
    private val vehicles: VehicleDao,
    private val notifyStates: NotifyStateDao,
    private val garage: GarageRepository,
) {
    fun records(vehicleId: Long): Flow<List<ServiceRecordEntity>> = dao.observeRecords(vehicleId)
    val allRecords: Flow<List<ServiceRecordEntity>> = dao.observeAllRecords()
    fun intervals(vehicleId: Long): Flow<List<ServiceIntervalEntity>> = dao.observeIntervals(vehicleId)
    suspend fun record(id: Long): ServiceRecordEntity? = dao.record(id)

    fun statuses(vehicleId: Long): Flow<List<ServiceStatus>> =
        combine(dao.observeIntervals(vehicleId), dao.observeRecords(vehicleId), vehicles.observeById(vehicleId), Ticker.today) { i, r, v, today ->
            ServiceStatusCalculator.all(i, r, v?.km, today)
        }

    /** Garajdagi barcha avtomobillar holati (eslatmalar va badge uchun). */
    val allStatuses: Flow<Map<Long, List<ServiceStatus>>> =
        combine(dao.observeAllIntervals(), dao.observeAllRecords(), vehicles.observeGarage(), Ticker.today) { ints, recs, cars, today ->
            val iBy = ints.groupBy { it.vehicleId }
            val rBy = recs.groupBy { it.vehicleId }
            cars.associate { v -> v.id to ServiceStatusCalculator.all(iBy[v.id].orEmpty(), rBy[v.id].orEmpty(), v.km, today) }
        }

    /**
     * Tashrifni saqlash: har bir tur alohida yozuv. Ehtiyot qism va ish haqi turlarga teng bo'linadi
     * (qoldiq birinchisiga). Probeg avtomobil probegidan katta bo'lsa — avtomobil probegi ham yangilanadi.
     */
    suspend fun add(vehicleId: Long, v: ServiceVisit): List<Long> {
        if (v.types.isEmpty()) return emptyList()
        val parts = CostSplit.split(v.partsCost, v.types.size)
        val labor = CostSplit.split(v.laborCost, v.types.size)
        val now = System.currentTimeMillis()
        val items = v.types.mapIndexed { i, t ->
            ServiceRecordEntity(
                vehicleId = vehicleId, type = t.name,
                customTitle = v.customTitle?.trim()?.takeIf { it.isNotEmpty() && t == ServiceType.OTHER },
                date = v.date.toEpochDay(), mileage = v.mileage, partsCost = parts[i], laborCost = labor[i],
                totalCost = (parts[i] ?: 0) + (labor[i] ?: 0), partBrand = v.partBrand?.trim()?.ifEmpty { null },
                serviceCenter = v.serviceCenter?.trim()?.ifEmpty { null }, notes = v.notes?.trim()?.ifEmpty { null },
                createdAt = now,
            )
        }
        val ids = dao.insertRecords(items)
        v.types.forEach { clearNotify(vehicleId, it) }
        garage.raiseMileage(vehicleId, v.mileage)
        return ids
    }

    suspend fun update(r: ServiceRecordEntity) {
        dao.updateRecord(r.copy(totalCost = (r.partsCost ?: 0) + (r.laborCost ?: 0)))
        clearNotify(r.vehicleId, ServiceType.of(r.type))
        garage.raiseMileage(r.vehicleId, r.mileage)
    }

    suspend fun delete(id: Long) = dao.deleteRecord(id)

    /** Xizmat bajarildi — shu tur bo'yicha eski bildirishnoma holati tozalanadi (keyingi safar yana eslatsin). */
    private suspend fun clearNotify(vehicleId: Long, type: ServiceType) =
        notifyStates.delete(ReminderEvaluator.serviceKey(vehicleId, type))

    suspend fun saveIntervals(list: List<ServiceIntervalEntity>) = dao.upsertIntervals(list)

    /** "Standart qiymatlarni tiklash": km/oy va yoqilganlik standartga qaytadi, qo'lda kiritilgan "oxirgi marta" qoladi. */
    suspend fun resetIntervals(vehicleId: Long) {
        val cur = dao.intervals(vehicleId).associateBy { it.type }
        dao.upsertIntervals(
            Migrations.defaultIntervals(vehicleId).map { d ->
                cur[d.type]?.copy(intervalKm = d.intervalKm, intervalMonths = d.intervalMonths, enabled = d.enabled) ?: d
            },
        )
    }

    suspend fun ensureIntervals(vehicleId: Long) = dao.insertIntervals(Migrations.defaultIntervals(vehicleId))

    suspend fun brandSuggestions(): List<String> = dao.brandSuggestions()
    suspend fun centerSuggestions(): List<String> = dao.centerSuggestions()
}
