package uz.avtodiag.obd.data

import uz.avtodiag.obd.data.db.OdometerDao
import uz.avtodiag.obd.data.db.OdometerReadingEntity
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class OdometerRepository @Inject constructor(private val dao: OdometerDao) {
    fun observe(vin: String) = dao.observeForVin(vin)

    /** Shu VIN uchun avval ko'rilgan eng katta probeg (panel yoki blok). */
    suspend fun previousMax(vin: String): Double? =
        dao.forVin(vin).mapNotNull { listOfNotNull(it.ecmKm, it.dashboardKm).maxOrNull() }.maxOrNull()

    suspend fun count(vin: String): Int = dao.forVin(vin).size

    suspend fun save(r: OdometerReadingEntity) = dao.insert(r)
}
