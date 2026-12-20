package uz.ustahisob.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SavedCalculationDao {
    @Query("SELECT * FROM saved_calculations ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<SavedCalculation>>

    @Insert
    suspend fun insert(item: SavedCalculation): Long

    @Delete
    suspend fun delete(item: SavedCalculation)
}
