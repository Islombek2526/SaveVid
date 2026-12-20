package uz.avtodiag.obd.data.db

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        ScanSessionEntity::class, DtcRecordEntity::class, OdometerReadingEntity::class, EcuFingerprintEntity::class,
        VehicleEntity::class, ServiceIntervalEntity::class, ServiceRecordEntity::class, FuelRecordEntity::class,
        ExpenseEntity::class, ReminderEntity::class, NotifyStateEntity::class, SymptomCheckEntity::class,
    ],
    version = AppDatabase.VERSION,
    exportSchema = true,
    // 4 → 5 — qo'lda yozilgan migratsiya (Migrations.kt): ma'lumotlar saqlanadi
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4)],
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun scanDao(): ScanDao
    abstract fun odometerDao(): OdometerDao
    abstract fun fingerprintDao(): FingerprintDao
    abstract fun vehicleDao(): VehicleDao
    abstract fun serviceDao(): ServiceDao
    abstract fun fuelDao(): FuelDao
    abstract fun expenseDao(): ExpenseDao
    abstract fun reminderDao(): ReminderDao
    abstract fun notifyStateDao(): NotifyStateDao
    abstract fun symptomCheckDao(): SymptomCheckDao
    abstract fun backupDao(): BackupDao

    companion object {
        const val NAME = "avtodiag.db"
        const val VERSION = 5
    }
}
