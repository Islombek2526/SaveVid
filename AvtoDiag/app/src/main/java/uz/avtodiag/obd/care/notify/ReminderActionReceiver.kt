package uz.avtodiag.obd.care.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Bildirishnomadagi tugmalar: "Bajarildi", "Ertaga eslat", "1 haftadan keyin". */
class ReminderActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val key = intent.getStringExtra(EXTRA_KEY) ?: return
        val nid = intent.getIntExtra(EXTRA_NID, ReminderNotifier.notificationId(key))
        val action = intent.action
        val days = intent.getIntExtra(EXTRA_DAYS, 1)
        val app = context.applicationContext
        val result = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val ep = EntryPointAccessors.fromApplication(app, CareEntryPoint::class.java)
                when (action) {
                    ACTION_DONE -> key.removePrefix("rem:").toLongOrNull()?.let { ep.reminders().done(it) }
                    ACTION_SNOOZE -> ep.reminders().snoozeByKey(key, ReminderScheduler.snoozeUntil(days))
                }
                NotificationManagerCompat.from(app).cancel(nid)
                ep.notifier().updateSummary()
            } finally {
                result.finish()
            }
        }
    }

    companion object {
        const val ACTION_DONE = "uz.avtodiag.obd.action.REMINDER_DONE"
        const val ACTION_SNOOZE = "uz.avtodiag.obd.action.REMINDER_SNOOZE"
        const val EXTRA_KEY = "key"
        const val EXTRA_NID = "nid"
        const val EXTRA_DAYS = "days"
    }
}
