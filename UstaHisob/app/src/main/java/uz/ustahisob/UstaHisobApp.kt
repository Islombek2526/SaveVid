package uz.ustahisob

import android.app.Application
import uz.ustahisob.data.AppDatabase
import uz.ustahisob.data.HistoryRepository

/** Oddiy qo'lda DI: kichik ilova uchun Hilt kerak emas, APK hajmi kichik qoladi. */
class UstaHisobApp : Application() {
    val database by lazy { AppDatabase.create(this) }
    val history by lazy { HistoryRepository(database.savedCalculations()) }
}
