package uz.avtodiag.obd.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query

@Dao
interface FingerprintDao {
    @Insert
    suspend fun insertAll(items: List<EcuFingerprintEntity>)

    @Query("SELECT * FROM ecu_fingerprints WHERE vin = :vin ORDER BY timestamp DESC")
    suspend fun forVin(vin: String): List<EcuFingerprintEntity>
}
