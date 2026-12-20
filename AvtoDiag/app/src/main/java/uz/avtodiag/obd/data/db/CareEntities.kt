package uz.avtodiag.obd.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/*
 * Garaj ma'lumotlari. Sanalar (kun aniqligida) — epochDay (LocalDate.toEpochDay),
 * vaqtlar — millisekund. Summalar — butun so'm (Long). Enum'lar nomi matn sifatida saqlanadi.
 * Avtomobil o'chirilsa, unga tegishli barcha yozuvlar ham o'chadi (CASCADE).
 */

/** Almashtirish oralig'i (har bir xizmat turi uchun bittadan). */
@Entity(
    tableName = "service_intervals",
    foreignKeys = [ForeignKey(VehicleEntity::class, ["id"], ["vehicleId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["vehicleId", "type"], unique = true)],
)
@Serializable
data class ServiceIntervalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val vehicleId: Long,
    val type: String,
    val intervalKm: Int?,
    val intervalMonths: Int?,
    val enabled: Boolean,
    /** Yozuv kiritilmagan bo'lsa — "oxirgi marta qachon" (qo'lda). */
    @ColumnInfo(defaultValue = "NULL") val baseKm: Int? = null,
    @ColumnInfo(defaultValue = "NULL") val baseDate: Long? = null,
)

/** Bajarilgan xizmat yozuvi. */
@Entity(
    tableName = "service_records",
    foreignKeys = [ForeignKey(VehicleEntity::class, ["id"], ["vehicleId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("vehicleId"), Index(value = ["vehicleId", "type"])],
)
@Serializable
data class ServiceRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val vehicleId: Long,
    val type: String,
    val customTitle: String? = null,
    val date: Long,
    val mileage: Int,
    val partsCost: Long? = null,
    val laborCost: Long? = null,
    val totalCost: Long,
    val partBrand: String? = null,
    val serviceCenter: String? = null,
    val notes: String? = null,
    val createdAt: Long,
)

/** Yoqilg'i quyish yozuvi. [quantity] — l / m³ / kVt·soat. */
@Entity(
    tableName = "fuel_records",
    foreignKeys = [ForeignKey(VehicleEntity::class, ["id"], ["vehicleId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["vehicleId", "time"])],
)
@Serializable
data class FuelRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val vehicleId: Long,
    val fuel: String,
    val time: Long,
    val mileage: Int,
    val quantity: Double,
    val price: Double,
    val total: Long,
    val fullTank: Boolean,
    val missedPrevious: Boolean = false,
    val station: String? = null,
    val notes: String? = null,
    val createdAt: Long,
)

/** Boshqa xarajat (sug'urta, jarima, yuvish...). */
@Entity(
    tableName = "expenses",
    foreignKeys = [ForeignKey(VehicleEntity::class, ["id"], ["vehicleId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["vehicleId", "date"])],
)
@Serializable
data class ExpenseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val vehicleId: Long,
    val category: String,
    val title: String? = null,
    val amount: Long,
    val date: Long,
    val mileage: Int? = null,
    val payment: String? = null,
    /** Chek rasmi (files/photos/). */
    val receipt: String? = null,
    val recurring: Boolean = false,
    val recurrenceMonths: Int? = null,
    val notes: String? = null,
    val createdAt: Long,
)

/**
 * Eslatma. [remindDays] — necha kun oldin eslatish, vergul bilan ("30,7,1,0").
 * [lastNotifiedKey] — oxirgi yuborilgan bildirishnoma bosqichi (bir xil xabar takrorlanmasin).
 */
@Entity(
    tableName = "reminders",
    foreignKeys = [ForeignKey(VehicleEntity::class, ["id"], ["vehicleId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("vehicleId")],
)
@Serializable
data class ReminderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val vehicleId: Long,
    val type: String,
    val title: String? = null,
    val mode: String,
    val dueDate: Long? = null,
    val dueKm: Int? = null,
    val remindDays: String = "30,7,1",
    val remindKm: Int? = null,
    val repeatMonths: Int? = null,
    val repeatKm: Int? = null,
    val enabled: Boolean = true,
    val snoozedUntil: Long? = null,
    val lastNotifiedAt: Long? = null,
    val lastNotifiedKey: String? = null,
    val serviceType: String? = null,
    val expenseId: Long? = null,
    val notes: String? = null,
    val createdAt: Long,
)

/** Hisoblanadigan eslatmalar (xizmat, takrorlanadigan xarajat, probeg) uchun bildirishnoma holati. */
@Entity(tableName = "notify_state")
@Serializable
data class NotifyStateEntity(
    @PrimaryKey val key: String,
    val snoozedUntil: Long? = null,
    val lastNotifiedAt: Long? = null,
    val lastKey: String? = null,
)

/** Belgilar (simptom) bo'yicha tekshiruv natijasi. [answers] — "savol=javob;...", [causes] — "id,id". */
@Entity(
    tableName = "symptom_checks",
    foreignKeys = [ForeignKey(VehicleEntity::class, ["id"], ["vehicleId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("vehicleId")],
)
@Serializable
data class SymptomCheckEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val vehicleId: Long?,
    val symptomId: String,
    val answers: String,
    val causes: String,
    val note: String? = null,
    val createdAt: Long,
)
