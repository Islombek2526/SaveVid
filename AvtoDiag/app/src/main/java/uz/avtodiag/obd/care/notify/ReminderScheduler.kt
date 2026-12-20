package uz.avtodiag.obd.care.notify

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.hilt.android.EntryPointAccessors
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

/**
 * Kunlik tekshiruv (standart 09:00). WorkManager vazifasi telefon qayta yoqilganda va ilova yangilanganda ham
 * saqlanib qoladi; har bir ishga tushishdan keyin keyingi kunga qayta rejalashtiriladi (vaqt surilib ketmaydi).
 */
object ReminderScheduler {
    private const val DAILY = "care-daily-check"
    private const val NOW = "care-check-now"
    const val TAG_DAILY = "care-daily"

    /** [now] dan keyingi eng yaqin hh:mm gacha (millisekund). Aynan shu vaqt bo'lsa — ertangi kun. */
    fun delayMillis(hour: Int, minute: Int, now: ZonedDateTime): Long {
        val today = now.toLocalDate().atTime(LocalTime.of(hour.coerceIn(0, 23), minute.coerceIn(0, 59))).atZone(now.zone)
        val next = if (today.isAfter(now)) today else today.plusDays(1)
        return java.time.Duration.between(now, next).toMillis()
    }

    /** "Ertaga" / "N kundan keyin": o'sha kunning boshigacha (kunlik tekshiruv o'sha kuni yana eslatadi). */
    fun snoozeUntil(days: Int, today: LocalDate = LocalDate.now(), zone: ZoneId = ZoneId.systemDefault()): Long =
        today.plusDays(days.coerceAtLeast(1).toLong()).atStartOfDay(zone).toInstant().toEpochMilli()

    /** [replace] = true — vaqt o'zgarganda; false — ilova ochilganda (mavjud bo'lsa tegilmaydi). */
    fun schedule(context: Context, hour: Int, minute: Int, replace: Boolean) {
        WorkManager.getInstance(context).enqueueUniqueWork(
            DAILY,
            if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
            request(hour, minute),
        )
    }

    /** Ish ichidan: joriy vazifa tugagach keyingisi boshlanadi (o'zini bekor qilmaslik uchun APPEND). */
    internal fun scheduleNext(context: Context, hour: Int, minute: Int) {
        WorkManager.getInstance(context).enqueueUniqueWork(DAILY, ExistingWorkPolicy.APPEND_OR_REPLACE, request(hour, minute))
    }

    /** Darhol bir martalik tekshiruv (zaxiradan tiklangandan keyin va h.k.). */
    fun checkNow(context: Context) {
        WorkManager.getInstance(context).enqueueUniqueWork(
            NOW, ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<ReminderCheckWorker>().build(),
        )
    }

    private fun request(hour: Int, minute: Int) = OneTimeWorkRequestBuilder<ReminderCheckWorker>()
        .setInitialDelay(delayMillis(hour, minute, ZonedDateTime.now()), TimeUnit.MILLISECONDS)
        .addTag(TAG_DAILY)
        .build()
}

class ReminderCheckWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val ep = EntryPointAccessors.fromApplication(applicationContext, CareEntryPoint::class.java)
        val s = ep.prefs().current()
        runCatching { ep.notifier().checkAndNotify() }
        if (ReminderScheduler.TAG_DAILY in tags) ReminderScheduler.scheduleNext(applicationContext, s.notifyHour, s.notifyMinute)
        return Result.success()
    }
}
