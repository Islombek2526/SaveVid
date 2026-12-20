package uz.avtodiag.obd.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface VehicleDao {
    @Insert
    suspend fun insert(v: VehicleEntity): Long

    @Update
    suspend fun update(v: VehicleEntity)

    @Query("SELECT * FROM vehicles ORDER BY lastSeen DESC")
    fun observeAll(): Flow<List<VehicleEntity>>

    @Query("SELECT * FROM vehicles ORDER BY lastSeen DESC")
    suspend fun all(): List<VehicleEntity>

    /** Garajdagi avtomobillar: faoli birinchi, keyin qo'shilgan tartibda. */
    @Query("SELECT * FROM vehicles WHERE inGarage = 1 ORDER BY isActive DESC, createdAt ASC")
    fun observeGarage(): Flow<List<VehicleEntity>>

    @Query("SELECT * FROM vehicles WHERE inGarage = 1 ORDER BY isActive DESC, createdAt ASC")
    suspend fun garage(): List<VehicleEntity>

    @Query("SELECT * FROM vehicles WHERE id = :id")
    fun observeById(id: Long): Flow<VehicleEntity?>

    @Query("SELECT * FROM vehicles WHERE vin = :vin LIMIT 1")
    suspend fun byVin(vin: String): VehicleEntity?

    @Query("SELECT * FROM vehicles WHERE id = :id")
    suspend fun byId(id: Long): VehicleEntity?

    // Faqat kerakli ustunni yangilaydi — eski nusxadan butun qatorni qayta yozib, boshqa maydonlarni o'chirib yubormaslik uchun
    @Query("UPDATE vehicles SET lastSeen = :ts WHERE id = :id")
    suspend fun touch(id: Long, ts: Long)

    @Query("UPDATE vehicles SET vin = :vin WHERE id = :id")
    suspend fun setVin(id: Long, vin: String)

    @Query("UPDATE vehicles SET name = :name WHERE id = :id")
    suspend fun setName(id: Long, name: String)

    @Query("UPDATE vehicles SET profileId = :profileId WHERE id = :id")
    suspend fun setProfile(id: Long, profileId: String)

    @Query("UPDATE vehicles SET lastKm = :km, lastKmAt = :at WHERE id = :id")
    suspend fun setKm(id: Long, km: Double, at: Long)

    @Query("UPDATE vehicles SET inGarage = :inGarage WHERE id = :id")
    suspend fun setInGarage(id: Long, inGarage: Boolean)

    @Query("UPDATE vehicles SET isActive = CASE WHEN id = :id THEN 1 ELSE 0 END")
    suspend fun setActive(id: Long)

    @Query("UPDATE scan_sessions SET vehicleId = :vehicleId WHERE id = :sessionId")
    suspend fun moveSession(sessionId: Long, vehicleId: Long?)

    @Query("DELETE FROM scan_sessions WHERE vehicleId = :id")
    suspend fun deleteSessionsOf(id: Long)

    @Query("DELETE FROM vehicles WHERE id = :id")
    suspend fun deleteVehicle(id: Long)

    /**
     * Avtomobilni tekshiruvlari bilan birga o'chirish (xizmat, yoqilg'i, xarajat, eslatmalar — CASCADE).
     * Faol avtomobil o'chirilsa, garajdagi oxirgi qo'shilgani faol bo'ladi.
     */
    @Transaction
    suspend fun deleteWithSessions(id: Long) {
        val wasActive = byId(id)?.isActive == true
        deleteSessionsOf(id)
        deleteVehicle(id)
        if (wasActive) garage().maxByOrNull { it.createdAt }?.let { setActive(it.id) }
    }
}
