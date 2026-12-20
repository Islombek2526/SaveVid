package uz.avtodiag.obd.care.data

import kotlinx.coroutines.flow.Flow
import uz.avtodiag.obd.care.logic.FuelConsumptionCalculator
import uz.avtodiag.obd.care.model.CarFuel
import uz.avtodiag.obd.data.db.FuelDao
import uz.avtodiag.obd.data.db.FuelRecordEntity
import javax.inject.Inject
import javax.inject.Singleton

/** Saqlash natijasi: shu quyish bilan yopilgan oraliq sarfi (bo'lsa) va u odatdagidan 20% dan yuqorimi. */
data class FuelSaveResult(val id: Long, val fuel: CarFuel, val per100: Double?, val average: Double?, val high: Boolean)

@Singleton
class FuelLogRepository @Inject constructor(
    private val dao: FuelDao,
    private val garage: GarageRepository,
) {
    fun records(vehicleId: Long): Flow<List<FuelRecordEntity>> = dao.observe(vehicleId)
    val all: Flow<List<FuelRecordEntity>> = dao.observeAll()
    suspend fun byId(id: Long): FuelRecordEntity? = dao.byId(id)
    suspend fun list(vehicleId: Long): List<FuelRecordEntity> = dao.all(vehicleId)
    suspend fun lastPrice(vehicleId: Long, fuel: CarFuel): Double? = dao.lastPrice(vehicleId, fuel.name)
    suspend fun lastFuel(vehicleId: Long): CarFuel? = dao.lastFuel(vehicleId)?.let { CarFuel.of(it) }
    suspend fun stations(): List<String> = dao.stationSuggestions()

    suspend fun save(r: FuelRecordEntity): FuelSaveResult {
        val clean = r.copy(station = r.station?.trim()?.ifEmpty { null }, notes = r.notes?.trim()?.ifEmpty { null })
        val id = if (r.id == 0L) dao.insert(clean.copy(createdAt = System.currentTimeMillis())) else {
            dao.update(clean)
            r.id
        }
        garage.raiseMileage(r.vehicleId, r.mileage)
        val fuel = CarFuel.of(r.fuel)
        val ints = FuelConsumptionCalculator.intervals(dao.all(r.vehicleId), fuel)
        val per = ints.firstOrNull { it.toId == id }?.per100
        // Odatdagi sarf — shu oraliqdan tashqari barcha oraliqlar bo'yicha
        val others = ints.filter { it.toId != id }
        val km = others.sumOf { it.km }
        val avg = if (km > 0) others.sumOf { it.quantity } / km * 100.0 else null
        return FuelSaveResult(id, fuel, per, avg, per != null && FuelConsumptionCalculator.isHigh(per, avg))
    }

    suspend fun delete(id: Long) = dao.delete(id)
}
