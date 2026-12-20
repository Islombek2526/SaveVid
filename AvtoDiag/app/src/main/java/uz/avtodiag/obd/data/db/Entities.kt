package uz.avtodiag.obd.data.db

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import kotlinx.serialization.Serializable

@Entity(tableName = "scan_sessions")
@Serializable
data class ScanSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long,
    val vin: String?,
    val protocol: String?,
    val vehicleProfile: String?,
    val milOn: Boolean,
    /** "ENGINE" yoki blok skani uchun "MODULES". */
    val scanType: String,
    /** Qaysi mashina guruhiga tegishli (eski yozuvlarda — null). */
    @ColumnInfo(defaultValue = "NULL") val vehicleId: Long? = null,
    /** Foydalanuvchi xulosasi (ixtiyoriy). */
    @ColumnInfo(defaultValue = "NULL") val note: String? = null,
)

/**
 * Avtomobil: garajdagi mashina va diagnostika tarixi guruhi bitta jadvalda.
 * [inGarage] = false — faqat diagnostika qilingan (masalan, bozorda tekshirilgan) mashina.
 * Sanalar: [purchaseDate] — epochDay; vaqtlar — millisekund.
 */
@Entity(tableName = "vehicles", indices = [Index("vin")])
@Serializable
data class VehicleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val vin: String?,
    val profileId: String?,
    val createdAt: Long,
    val lastSeen: Long,
    /** Joriy probeg (garajda kiritilgan yoki adapterdan o'qilgan). */
    @ColumnInfo(defaultValue = "NULL") val lastKm: Double? = null,
    @ColumnInfo(defaultValue = "NULL") val lastKmAt: Long? = null,
    @ColumnInfo(defaultValue = "NULL") val brand: String? = null,
    @ColumnInfo(defaultValue = "NULL") val model: String? = null,
    @ColumnInfo(defaultValue = "NULL") val year: Int? = null,
    @ColumnInfo(defaultValue = "NULL") val plate: String? = null,
    @ColumnInfo(defaultValue = "NULL") val color: String? = null,
    /** [uz.avtodiag.obd.care.model.CarFuel] nomi. */
    @ColumnInfo(defaultValue = "PETROL") val fuel: String = "PETROL",
    /** Ikkinchi yoqilg'i (gaz uskunasi). */
    @ColumnInfo(defaultValue = "NULL") val fuel2: String? = null,
    @ColumnInfo(defaultValue = "NULL") val purchaseDate: Long? = null,
    /** Ichki xotiradagi rasm fayli nomi (files/photos/). */
    @ColumnInfo(defaultValue = "NULL") val photo: String? = null,
    @ColumnInfo(defaultValue = "NULL") val notes: String? = null,
    @ColumnInfo(defaultValue = "1") val inGarage: Boolean = true,
    @ColumnInfo(defaultValue = "0") val isActive: Boolean = false,
)

@Entity(
    tableName = "dtc_records",
    foreignKeys = [ForeignKey(
        entity = ScanSessionEntity::class,
        parentColumns = ["id"],
        childColumns = ["sessionId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("sessionId")],
)
@Serializable
data class DtcRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val code: String,
    val kind: String,
    val module: String?,
    val status: Int?,
)

data class SessionWithDtcs(
    @Embedded val session: ScanSessionEntity,
    @Relation(parentColumn = "id", entityColumn = "sessionId")
    val dtcs: List<DtcRecordEntity>,
)

/** Probeg o'lchovlari — VIN bo'yicha vaqt o'tishi bilan kamayganini aniqlash uchun. */
@Entity(tableName = "odometer_readings", indices = [Index("vin")])
@Serializable
data class OdometerReadingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val vin: String,
    val timestamp: Long,
    val ecmKm: Double?,
    val dashboardKm: Double?,
    val ignitionCycles: Int?,
    val engineHours: Double?,
)

/** Blok proshivkasi izi — keyingi tekshiruvda o'zgarganini aniqlash uchun. */
@Entity(tableName = "ecu_fingerprints", indices = [Index("vin")])
@Serializable
data class EcuFingerprintEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val vin: String,
    val timestamp: Long,
    val ecuKey: String,
    /** Bir nechta qiymat ";" bilan ajratilgan. */
    val calIds: String,
    val cvns: String,
    val software: String,
)
