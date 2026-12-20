package uz.avtodiag.obd.di

import android.content.Context
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import uz.avtodiag.obd.data.db.AppDatabase
import uz.avtodiag.obd.data.db.BackupDao
import uz.avtodiag.obd.data.db.ExpenseDao
import uz.avtodiag.obd.data.db.FingerprintDao
import uz.avtodiag.obd.data.db.FuelDao
import uz.avtodiag.obd.data.db.Migrations
import uz.avtodiag.obd.data.db.NotifyStateDao
import uz.avtodiag.obd.data.db.OdometerDao
import uz.avtodiag.obd.data.db.ReminderDao
import uz.avtodiag.obd.data.db.ScanDao
import uz.avtodiag.obd.data.db.ServiceDao
import uz.avtodiag.obd.data.db.SymptomCheckDao
import uz.avtodiag.obd.data.db.VehicleDao
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    /** fallbackToDestructiveMigration ishlatilmaydi — yangilanishda ma'lumotlar o'chmaydi. */
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, AppDatabase.NAME)
            .addMigrations(*Migrations.ALL)
            .build()

    @Provides fun provideScanDao(db: AppDatabase): ScanDao = db.scanDao()
    @Provides fun provideOdometerDao(db: AppDatabase): OdometerDao = db.odometerDao()
    @Provides fun provideFingerprintDao(db: AppDatabase): FingerprintDao = db.fingerprintDao()
    @Provides fun provideVehicleDao(db: AppDatabase): VehicleDao = db.vehicleDao()
    @Provides fun provideServiceDao(db: AppDatabase): ServiceDao = db.serviceDao()
    @Provides fun provideFuelDao(db: AppDatabase): FuelDao = db.fuelDao()
    @Provides fun provideExpenseDao(db: AppDatabase): ExpenseDao = db.expenseDao()
    @Provides fun provideReminderDao(db: AppDatabase): ReminderDao = db.reminderDao()
    @Provides fun provideNotifyStateDao(db: AppDatabase): NotifyStateDao = db.notifyStateDao()
    @Provides fun provideSymptomCheckDao(db: AppDatabase): SymptomCheckDao = db.symptomCheckDao()
    @Provides fun provideBackupDao(db: AppDatabase): BackupDao = db.backupDao()
}
