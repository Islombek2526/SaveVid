package uz.avtodiag.obd.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface ServiceDao {
    @Query("SELECT * FROM service_intervals WHERE vehicleId = :vehicleId ORDER BY id")
    fun observeIntervals(vehicleId: Long): Flow<List<ServiceIntervalEntity>>

    @Query("SELECT * FROM service_intervals ORDER BY id")
    fun observeAllIntervals(): Flow<List<ServiceIntervalEntity>>

    @Query("SELECT * FROM service_intervals WHERE vehicleId = :vehicleId ORDER BY id")
    suspend fun intervals(vehicleId: Long): List<ServiceIntervalEntity>

    /** Standart oraliqlar: bor bo'lsa tegmaydi. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIntervals(items: List<ServiceIntervalEntity>)

    @Upsert
    suspend fun upsertIntervals(items: List<ServiceIntervalEntity>)

    @Query("SELECT * FROM service_records WHERE vehicleId = :vehicleId ORDER BY date DESC, id DESC")
    fun observeRecords(vehicleId: Long): Flow<List<ServiceRecordEntity>>

    @Query("SELECT * FROM service_records ORDER BY date DESC, id DESC")
    fun observeAllRecords(): Flow<List<ServiceRecordEntity>>

    @Query("SELECT * FROM service_records WHERE vehicleId = :vehicleId ORDER BY date DESC, id DESC")
    suspend fun records(vehicleId: Long): List<ServiceRecordEntity>

    @Query("SELECT * FROM service_records WHERE id = :id")
    suspend fun record(id: Long): ServiceRecordEntity?

    @Insert
    suspend fun insertRecords(items: List<ServiceRecordEntity>): List<Long>

    @Update
    suspend fun updateRecord(item: ServiceRecordEntity)

    @Query("DELETE FROM service_records WHERE id = :id")
    suspend fun deleteRecord(id: Long)

    @Query("SELECT COALESCE(SUM(totalCost), 0) FROM service_records WHERE vehicleId = :vehicleId")
    fun observeTotal(vehicleId: Long): Flow<Long>

    @Query(
        "SELECT partBrand FROM service_records WHERE partBrand IS NOT NULL AND partBrand != '' " +
            "GROUP BY partBrand ORDER BY MAX(date) DESC, MAX(id) DESC LIMIT 20",
    )
    suspend fun brandSuggestions(): List<String>

    @Query(
        "SELECT serviceCenter FROM service_records WHERE serviceCenter IS NOT NULL AND serviceCenter != '' " +
            "GROUP BY serviceCenter ORDER BY MAX(date) DESC, MAX(id) DESC LIMIT 20",
    )
    suspend fun centerSuggestions(): List<String>
}

@Dao
interface FuelDao {
    @Query("SELECT * FROM fuel_records WHERE vehicleId = :vehicleId ORDER BY time DESC, id DESC")
    fun observe(vehicleId: Long): Flow<List<FuelRecordEntity>>

    @Query("SELECT * FROM fuel_records ORDER BY time DESC, id DESC")
    fun observeAll(): Flow<List<FuelRecordEntity>>

    @Query("SELECT * FROM fuel_records WHERE vehicleId = :vehicleId ORDER BY time DESC, id DESC")
    suspend fun all(vehicleId: Long): List<FuelRecordEntity>

    @Query("SELECT * FROM fuel_records WHERE id = :id")
    suspend fun byId(id: Long): FuelRecordEntity?

    @Insert
    suspend fun insert(item: FuelRecordEntity): Long

    @Update
    suspend fun update(item: FuelRecordEntity)

    @Query("DELETE FROM fuel_records WHERE id = :id")
    suspend fun delete(id: Long)

    /** Shu yoqilg'ining oxirgi narxi: avval shu mashinada, bo'lmasa istalgan mashinada. */
    @Query(
        "SELECT price FROM fuel_records WHERE fuel = :fuel AND price > 0 " +
            "ORDER BY (vehicleId = :vehicleId) DESC, time DESC LIMIT 1",
    )
    suspend fun lastPrice(vehicleId: Long, fuel: String): Double?

    @Query("SELECT fuel FROM fuel_records WHERE vehicleId = :vehicleId ORDER BY time DESC, id DESC LIMIT 1")
    suspend fun lastFuel(vehicleId: Long): String?

    @Query(
        "SELECT station FROM fuel_records WHERE station IS NOT NULL AND station != '' " +
            "GROUP BY station ORDER BY COUNT(*) DESC, MAX(time) DESC LIMIT 20",
    )
    suspend fun stationSuggestions(): List<String>
}

@Dao
interface ExpenseDao {
    @Query("SELECT * FROM expenses WHERE vehicleId = :vehicleId ORDER BY date DESC, id DESC")
    fun observe(vehicleId: Long): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses ORDER BY date DESC, id DESC")
    fun observeAll(): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses WHERE id = :id")
    suspend fun byId(id: Long): ExpenseEntity?

    @Insert
    suspend fun insert(item: ExpenseEntity): Long

    @Update
    suspend fun update(item: ExpenseEntity)

    @Query("DELETE FROM expenses WHERE id = :id")
    suspend fun delete(id: Long)

    /** Takrorlanadigan xarajatlar — eslatmalar uchun. */
    @Query("SELECT * FROM expenses WHERE recurring = 1 ORDER BY date DESC, id DESC")
    fun observeRecurring(): Flow<List<ExpenseEntity>>

    @Query(
        "SELECT title FROM expenses WHERE title IS NOT NULL AND title != '' " +
            "GROUP BY title ORDER BY COUNT(*) DESC, MAX(date) DESC LIMIT 30",
    )
    suspend fun titleSuggestions(): List<String>
}

@Dao
interface ReminderDao {
    @Query("SELECT * FROM reminders ORDER BY id")
    fun observeAll(): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminders ORDER BY id")
    suspend fun all(): List<ReminderEntity>

    @Query("SELECT * FROM reminders WHERE id = :id")
    suspend fun byId(id: Long): ReminderEntity?

    @Query("SELECT * FROM reminders WHERE id = :id")
    fun observeById(id: Long): Flow<ReminderEntity?>

    @Query("SELECT COUNT(*) FROM reminders")
    suspend fun count(): Int

    @Insert
    suspend fun insert(item: ReminderEntity): Long

    @Insert
    suspend fun insertAll(items: List<ReminderEntity>)

    @Update
    suspend fun update(item: ReminderEntity)

    @Query("DELETE FROM reminders WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("UPDATE reminders SET enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean)

    /** Keyinga qoldirilganda oxirgi bildirishnoma bosqichi tozalanadi — muddat tugagach qayta eslatadi. */
    @Query("UPDATE reminders SET snoozedUntil = :until, lastNotifiedKey = NULL WHERE id = :id")
    suspend fun snooze(id: Long, until: Long?)

    @Query("UPDATE reminders SET lastNotifiedAt = :at, lastNotifiedKey = :key WHERE id = :id")
    suspend fun markNotified(id: Long, at: Long, key: String)
}

@Dao
interface NotifyStateDao {
    @Query("SELECT * FROM notify_state")
    fun observeAll(): Flow<List<NotifyStateEntity>>

    @Query("SELECT * FROM notify_state")
    suspend fun all(): List<NotifyStateEntity>

    @Query("SELECT * FROM notify_state WHERE `key` = :key")
    suspend fun get(key: String): NotifyStateEntity?

    @Upsert
    suspend fun upsert(item: NotifyStateEntity)

    @Query("DELETE FROM notify_state WHERE `key` = :key")
    suspend fun delete(key: String)
}

@Dao
interface SymptomCheckDao {
    @Query("SELECT * FROM symptom_checks ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<SymptomCheckEntity>>

    @Insert
    suspend fun insert(item: SymptomCheckEntity): Long

    @Query("DELETE FROM symptom_checks WHERE id = :id")
    suspend fun delete(id: Long)
}

/** Zaxira nusxa va tiklash uchun: barcha jadvallarni o'qish va to'liq almashtirish. */
@Dao
interface BackupDao {
    @Query("SELECT * FROM vehicles") suspend fun vehicles(): List<VehicleEntity>
    @Query("SELECT * FROM scan_sessions") suspend fun sessions(): List<ScanSessionEntity>
    @Query("SELECT * FROM dtc_records") suspend fun dtcs(): List<DtcRecordEntity>
    @Query("SELECT * FROM odometer_readings") suspend fun odometer(): List<OdometerReadingEntity>
    @Query("SELECT * FROM ecu_fingerprints") suspend fun fingerprints(): List<EcuFingerprintEntity>
    @Query("SELECT * FROM service_intervals") suspend fun intervals(): List<ServiceIntervalEntity>
    @Query("SELECT * FROM service_records") suspend fun serviceRecords(): List<ServiceRecordEntity>
    @Query("SELECT * FROM fuel_records") suspend fun fuelRecords(): List<FuelRecordEntity>
    @Query("SELECT * FROM expenses") suspend fun expenses(): List<ExpenseEntity>
    @Query("SELECT * FROM reminders") suspend fun reminders(): List<ReminderEntity>
    @Query("SELECT * FROM notify_state") suspend fun notifyStates(): List<NotifyStateEntity>
    @Query("SELECT * FROM symptom_checks") suspend fun symptomChecks(): List<SymptomCheckEntity>

    @Query("SELECT (SELECT COUNT(*) FROM vehicles) + (SELECT COUNT(*) FROM scan_sessions) + (SELECT COUNT(*) FROM odometer_readings)")
    suspend fun rowCount(): Int

    /** Barcha jadvallar bitta tranzaksiyada (bir lahzadagi holat). */
    @Transaction
    suspend fun readAll(): BackupTables = BackupTables(
        vehicles = vehicles(), sessions = sessions(), dtcs = dtcs(), odometer = odometer(), fingerprints = fingerprints(),
        intervals = intervals(), serviceRecords = serviceRecords(), fuelRecords = fuelRecords(), expenses = expenses(),
        reminders = reminders(), notifyStates = notifyStates(), symptomChecks = symptomChecks(),
    )

    @Query("DELETE FROM vehicles") suspend fun clearVehicles()
    @Query("DELETE FROM scan_sessions") suspend fun clearSessions()
    @Query("DELETE FROM odometer_readings") suspend fun clearOdometer()
    @Query("DELETE FROM ecu_fingerprints") suspend fun clearFingerprints()
    @Query("DELETE FROM notify_state") suspend fun clearNotifyStates()

    @Insert suspend fun insertVehicles(items: List<VehicleEntity>)
    @Insert suspend fun insertSessions(items: List<ScanSessionEntity>)
    @Insert suspend fun insertDtcs(items: List<DtcRecordEntity>)
    @Insert suspend fun insertOdometer(items: List<OdometerReadingEntity>)
    @Insert suspend fun insertFingerprints(items: List<EcuFingerprintEntity>)
    @Insert suspend fun insertIntervals(items: List<ServiceIntervalEntity>)
    @Insert suspend fun insertServiceRecords(items: List<ServiceRecordEntity>)
    @Insert suspend fun insertFuelRecords(items: List<FuelRecordEntity>)
    @Insert suspend fun insertExpenses(items: List<ExpenseEntity>)
    @Insert suspend fun insertReminders(items: List<ReminderEntity>)
    @Insert suspend fun insertNotifyStates(items: List<NotifyStateEntity>)
    @Insert suspend fun insertSymptomChecks(items: List<SymptomCheckEntity>)

    /** Hammasini bitta tranzaksiyada almashtirish: xato bo'lsa — hech narsa o'zgarmaydi. */
    @Transaction
    suspend fun replaceAll(d: BackupTables) {
        clearSessions() // dtc_records — CASCADE
        clearVehicles() // garaj jadvallari — CASCADE
        clearOdometer()
        clearFingerprints()
        clearNotifyStates()
        insertVehicles(d.vehicles)
        insertSessions(d.sessions)
        insertDtcs(d.dtcs)
        insertOdometer(d.odometer)
        insertFingerprints(d.fingerprints)
        insertIntervals(d.intervals)
        insertServiceRecords(d.serviceRecords)
        insertFuelRecords(d.fuelRecords)
        insertExpenses(d.expenses)
        insertReminders(d.reminders)
        insertNotifyStates(d.notifyStates)
        insertSymptomChecks(d.symptomChecks)
    }
}

/** Zaxira faylidagi jadvallar (yangi maydonlar keyin qo'shilsa ham eski fayl o'qiladi). */
@kotlinx.serialization.Serializable
data class BackupTables(
    val vehicles: List<VehicleEntity> = emptyList(),
    val sessions: List<ScanSessionEntity> = emptyList(),
    val dtcs: List<DtcRecordEntity> = emptyList(),
    val odometer: List<OdometerReadingEntity> = emptyList(),
    val fingerprints: List<EcuFingerprintEntity> = emptyList(),
    val intervals: List<ServiceIntervalEntity> = emptyList(),
    val serviceRecords: List<ServiceRecordEntity> = emptyList(),
    val fuelRecords: List<FuelRecordEntity> = emptyList(),
    val expenses: List<ExpenseEntity> = emptyList(),
    val reminders: List<ReminderEntity> = emptyList(),
    val notifyStates: List<NotifyStateEntity> = emptyList(),
    val symptomChecks: List<SymptomCheckEntity> = emptyList(),
)
