package uz.avtodiag.obd.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface ScanDao {
    @Insert
    suspend fun insertSession(session: ScanSessionEntity): Long

    @Insert
    suspend fun insertDtcs(dtcs: List<DtcRecordEntity>)

    @Transaction
    suspend fun insertScan(session: ScanSessionEntity, dtcs: List<DtcRecordEntity>): Long {
        val id = insertSession(session)
        insertDtcs(dtcs.map { it.copy(sessionId = id) })
        return id
    }

    @Transaction
    @Query("SELECT * FROM scan_sessions ORDER BY timestamp DESC")
    fun observeSessions(): Flow<List<SessionWithDtcs>>

    @Query("DELETE FROM scan_sessions WHERE id = :id")
    suspend fun deleteSession(id: Long)

    @Query("DELETE FROM scan_sessions")
    suspend fun deleteAll()
}
