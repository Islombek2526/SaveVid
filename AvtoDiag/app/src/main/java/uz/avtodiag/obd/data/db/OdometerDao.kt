package uz.avtodiag.obd.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface OdometerDao {
    @Insert
    suspend fun insert(r: OdometerReadingEntity): Long

    @Query("SELECT * FROM odometer_readings WHERE vin = :vin ORDER BY timestamp DESC")
    fun observeForVin(vin: String): Flow<List<OdometerReadingEntity>>

    @Query("SELECT * FROM odometer_readings WHERE vin = :vin ORDER BY timestamp DESC")
    suspend fun forVin(vin: String): List<OdometerReadingEntity>
}
