package uz.ustahisob.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Saqlangan hisob-kitob (10-bosqichda tahrirlash/nusxa bilan kengaytiriladi). */
@Entity(tableName = "saved_calculations")
data class SavedCalculation(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String,          // hisoblagich turi, masalan "brick"
    val title: String,
    val summary: String,       // o'qish uchun matnli natija
    val total: Double,         // jami narx, so'm
    val createdAt: Long = System.currentTimeMillis(),
)
