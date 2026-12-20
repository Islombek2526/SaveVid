package uz.avtodiag.obd

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import uz.avtodiag.obd.care.data.CarePrefs
import uz.avtodiag.obd.care.notify.ReminderNotifier
import uz.avtodiag.obd.care.notify.ReminderScheduler
import uz.avtodiag.obd.ui.theme.AppTheme
import javax.inject.Inject

@HiltAndroidApp
class AvtoDiagApp : Application() {
    @Inject lateinit var carePrefs: CarePrefs
    @Inject lateinit var notifier: ReminderNotifier

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        // Mavzu birinchi oyna ochilishidan oldin qo'yiladi (aks holda ekran bir lahza boshqa rangda chiqib, qayta chiziladi)
        runCatching { AppTheme.apply(runBlocking { carePrefs.current().theme }) }
        // Kanallar va kunlik tekshiruv: mavjud rejalashtirish saqlanadi (KEEP), yo'q bo'lsa — yaratiladi
        scope.launch {
            runCatching {
                notifier.ensureChannels()
                val s = carePrefs.current()
                ReminderScheduler.schedule(this@AvtoDiagApp, s.notifyHour, s.notifyMinute, replace = false)
            }
        }
    }
}
