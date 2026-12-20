package uz.qarzdaftari

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.util.Calendar

/** Har kuni soat 9:00 atrofida muddati kelgan/o'tgan qarzlar haqida eslatma. */
object Reminder {
    fun schedule(c: Context) {
        val am = c.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(c, 0, Intent(c, ReminderReceiver::class.java), PendingIntent.FLAG_IMMUTABLE)
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 9); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
        }
        am.setInexactRepeating(AlarmManager.RTC_WAKEUP, cal.timeInMillis, AlarmManager.INTERVAL_DAY, pi)
    }

    fun check(c: Context) {
        val todayEnd = Ui.dayStart() + 86_400_000L
        val due = Db(c).all().filter { !it.closed && it.due in 1 until todayEnd }
        if (due.isEmpty()) return
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("due", "Qarz muddati", NotificationManager.IMPORTANCE_HIGH))
        val lines = due.joinToString("\n") {
            (if (it.type == 0) "📥 " else "📤 ") + "${it.name}: ${Ui.money(it.remaining, it.currency)} (${Ui.date(it.due)})"
        }
        val n = Notification.Builder(c, "due")
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle("Muddati kelgan qarzlar: ${due.size} ta")
            .setContentText(lines.lineSequence().first())
            .setStyle(Notification.BigTextStyle().bigText(lines))
            .setAutoCancel(true)
            .setContentIntent(PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
            .build()
        nm.notify(100, n)
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) = Reminder.check(c)
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action == Intent.ACTION_BOOT_COMPLETED || i.action == Intent.ACTION_MY_PACKAGE_REPLACED) Reminder.schedule(c)
    }
}
