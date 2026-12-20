package uz.avtodiag.obd.care.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.os.LocaleListCompat
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import uz.avtodiag.obd.MainActivity
import uz.avtodiag.obd.R
import uz.avtodiag.obd.care.data.CarePrefs
import uz.avtodiag.obd.care.data.GarageRepository
import uz.avtodiag.obd.care.data.ReminderRepository
import uz.avtodiag.obd.care.logic.Dates
import uz.avtodiag.obd.care.logic.Money
import uz.avtodiag.obd.care.logic.ReminderItem
import uz.avtodiag.obd.care.logic.ReminderSource
import uz.avtodiag.obd.care.logic.ReminderState
import uz.avtodiag.obd.care.model.ExpenseCategory
import uz.avtodiag.obd.care.model.ReminderGroup
import uz.avtodiag.obd.care.model.shortTitle
import uz.avtodiag.obd.care.ui.CareRoutes
import uz.avtodiag.obd.data.db.VehicleEntity
import javax.inject.Inject
import javax.inject.Singleton

/** Fon ishlari (WorkManager, BroadcastReceiver) uchun bog'liqliklar. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface CareEntryPoint {
    fun reminders(): ReminderRepository
    fun prefs(): CarePrefs
    fun notifier(): ReminderNotifier
}

/**
 * Eslatma bildirishnomalari: 3 ta kanal (muhim muddatlar, texnik xizmat, umumiy), har bir eslatma — alohida
 * xabar ("Bajarildi" / "Ertaga eslat" / "1 haftadan keyin"), 2 tadan ko'p bo'lsa — guruh xulosasi.
 */
@Singleton
class ReminderNotifier @Inject constructor(
    @ApplicationContext private val context: Context,
    private val reminders: ReminderRepository,
    private val garage: GarageRepository,
    private val prefs: CarePrefs,
) {
    companion object {
        const val CH_IMPORTANT = "deadlines"
        const val CH_SERVICE = "maintenance"
        const val CH_GENERAL = "general"
        const val GROUP = "uz.avtodiag.obd.REMINDERS"
        const val SUMMARY_ID = 7_000
        const val TEST_ID = 7_001
        const val EXTRA_ROUTE = "uz.avtodiag.obd.extra.ROUTE"

        /** Har bir eslatma kaliti uchun barqaror xabar raqami. */
        fun notificationId(key: String): Int = 10_000 + Math.floorMod(key.hashCode(), 1_000_000)

        /** Bildirishnoma ochadigan ekran: faqat eslatma sahifasi (boshqa manzillar qabul qilinmaydi). */
        fun isAllowedRoute(route: String?): Boolean = route != null && route.startsWith("reminder/")
    }

    /** Ilova tilidagi matnlar (fonda ham): Android 13+ — tizimdan, eski versiyalarda — saqlangan tanlov. */
    suspend fun localized(): Context {
        val app = AppCompatDelegate.getApplicationLocales()
        val tags = if (!app.isEmpty) app.toLanguageTags() else prefs.current().language
        if (tags.isBlank()) return context
        val locale = LocaleListCompat.forLanguageTags(tags)[0] ?: return context
        val cfg = Configuration(context.resources.configuration)
        cfg.setLocale(locale)
        return context.createConfigurationContext(cfg)
    }

    suspend fun ensureChannels() {
        val ctx = localized()
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        fun ch(id: String, name: Int, desc: Int, importance: Int) = NotificationChannel(id, ctx.getString(name), importance).apply {
            description = ctx.getString(desc)
        }
        nm.createNotificationChannels(
            listOf(
                ch(CH_IMPORTANT, R.string.notif_ch_important, R.string.notif_ch_important_desc, NotificationManager.IMPORTANCE_HIGH),
                ch(CH_SERVICE, R.string.notif_ch_service, R.string.notif_ch_service_desc, NotificationManager.IMPORTANCE_DEFAULT),
                ch(CH_GENERAL, R.string.notif_ch_general, R.string.notif_ch_general_desc, NotificationManager.IMPORTANCE_DEFAULT),
            ),
        )
    }

    /** Tizim darajasida ruxsat bormi (Android 13+ da POST_NOTIFICATIONS ham). */
    fun systemAllowed(): Boolean {
        val granted = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        return granted && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    /** Kunlik tekshiruv: yuborilishi kerak bo'lgan eslatmalarni yuboradi. Qaytaradi — yuborilganlar soni. */
    suspend fun checkAndNotify(): Int {
        val settings = prefs.current()
        if (!settings.notificationsOn || !systemAllowed()) return 0
        val due = reminders.evaluateNow().filter { it.enabled && it.notifyKey != null }
        if (due.isEmpty()) return 0
        ensureChannels()
        val ctx = localized()
        val cars = garage.garageNow().associateBy { it.id }
        val now = System.currentTimeMillis()
        var sent = 0
        due.forEach { item ->
            if (post(notificationId(item.key), build(ctx, item, cars[item.vehicleId]))) {
                reminders.markNotified(item, item.notifyKey!!, now)
                sent++
            }
        }
        updateSummary(ctx)
        return sent
    }

    private fun post(id: Int, n: android.app.Notification): Boolean = try {
        if (systemAllowed()) {
            @Suppress("MissingPermission")
            NotificationManagerCompat.from(context).notify(id, n)
            true
        } else {
            false
        }
    } catch (_: SecurityException) {
        false
    }

    fun channelFor(item: ReminderItem): String = when {
        item.source == ReminderSource.SERVICE || item.type.group == ReminderGroup.TECH -> CH_SERVICE
        item.type.important -> CH_IMPORTANT
        else -> CH_GENERAL
    }

    fun titleOf(ctx: Context, item: ReminderItem): String = when (item.source) {
        ReminderSource.REMINDER -> item.title?.takeIf { it.isNotBlank() } ?: ctx.getString(item.type.label)
        ReminderSource.SERVICE -> item.serviceType?.let { ctx.getString(it.label) } ?: ctx.getString(item.type.label)
        ReminderSource.EXPENSE -> item.title?.takeIf { it.isNotBlank() }
            ?: item.expense?.let { ctx.getString(ExpenseCategory.of(it.category).label) } ?: ctx.getString(item.type.label)
        ReminderSource.MILEAGE -> ctx.getString(R.string.rem_mileage_title)
    }

    /** "7 kun qoldi", "300 km qoldi", "5 kun o'tib ketgan", "Muddati — bugun". */
    fun leftOf(ctx: Context, kmLeft: Int?, daysLeft: Int?): String? {
        val res = ctx.resources
        fun km(v: Int) = ctx.getString(R.string.fmt_km, Money.group(v.toLong()))
        fun days(v: Int) = res.getQuantityString(R.plurals.n_days, v, v)
        return when {
            kmLeft != null && kmLeft < 0 -> ctx.getString(R.string.over_one, km(-kmLeft))
            daysLeft != null && daysLeft < 0 -> ctx.getString(R.string.over_one, days(-daysLeft))
            daysLeft == 0 -> ctx.getString(R.string.due_today)
            kmLeft != null && daysLeft != null -> ctx.getString(R.string.left_km_or_days, km(kmLeft), days(daysLeft))
            kmLeft != null -> ctx.getString(R.string.left_one, km(kmLeft))
            daysLeft != null -> ctx.getString(R.string.left_one, days(daysLeft))
            else -> null
        }
    }

    fun build(ctx: Context, item: ReminderItem, car: VehicleEntity?): android.app.Notification {
        val id = notificationId(item.key)
        val carName = car?.shortTitle.orEmpty()
        val name = titleOf(ctx, item)
        val overdue = item.state == ReminderState.OVERDUE
        val title = when (item.source) {
            ReminderSource.MILEAGE -> ctx.getString(R.string.notif_title_mileage, carName)
            ReminderSource.SERVICE -> ctx.getString(if (overdue) R.string.notif_title_service_over else R.string.notif_title_service, carName, name)
            ReminderSource.EXPENSE -> ctx.getString(R.string.notif_title_payment, carName, name)
            ReminderSource.REMINDER -> ctx.getString(if (overdue) R.string.notif_title_overdue else R.string.notif_title_due, carName, name)
        }.removePrefix(": ")
        val text = if (item.source == ReminderSource.MILEAGE) {
            ctx.getString(R.string.notif_text_mileage)
        } else {
            listOfNotNull(leftOf(ctx, item.kmLeft, item.daysLeft), item.dueDate?.let { "(" + Dates.format(it) + ")" }).joinToString(" ")
        }
        val open = Intent(context, MainActivity::class.java).apply {
            putExtra(EXTRA_ROUTE, CareRoutes.reminder(item.key))
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val b = NotificationCompat.Builder(context, channelFor(item))
            .setSmallIcon(R.drawable.ic_stat_notify)
            .setColor(0xFF1565C0.toInt())
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setGroup(GROUP)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(PendingIntent.getActivity(context, id, open, flags))
        if (item.source == ReminderSource.REMINDER) {
            b.addAction(0, ctx.getString(R.string.notif_action_done), action(id, item.key, ReminderActionReceiver.ACTION_DONE, 0))
        }
        b.addAction(0, ctx.getString(R.string.notif_action_tomorrow), action(id, item.key, ReminderActionReceiver.ACTION_SNOOZE, 1))
        b.addAction(0, ctx.getString(R.string.notif_action_week), action(id, item.key, ReminderActionReceiver.ACTION_SNOOZE, 7))
        return b.build()
    }

    private fun action(nid: Int, key: String, action: String, days: Int): PendingIntent {
        val i = Intent(context, ReminderActionReceiver::class.java).apply {
            this.action = action
            putExtra(ReminderActionReceiver.EXTRA_KEY, key)
            putExtra(ReminderActionReceiver.EXTRA_NID, nid)
            putExtra(ReminderActionReceiver.EXTRA_DAYS, days)
        }
        val code = nid * 4 + when {
            action == ReminderActionReceiver.ACTION_DONE -> 1
            days >= 7 -> 2
            else -> 3
        }
        return PendingIntent.getBroadcast(context, code, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    /** Guruh xulosasi ("3 ta eslatma"): 2 va undan ko'p xabar bo'lsa; bittaga tushsa — olib tashlanadi. */
    suspend fun updateSummary(ctx0: Context? = null) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val active = runCatching { nm.activeNotifications.filter { it.notification.group == GROUP && it.id != SUMMARY_ID } }
            .getOrDefault(emptyList())
        if (active.size < 2) {
            nm.cancel(SUMMARY_ID)
            return
        }
        val ctx = ctx0 ?: localized()
        val count = ctx.resources.getQuantityString(R.plurals.n_reminders, active.size, active.size)
        val style = NotificationCompat.InboxStyle().setSummaryText(count)
        active.take(6).forEach { sbn -> sbn.notification.extras.getCharSequence(NotificationCompat.EXTRA_TITLE)?.let(style::addLine) }
        val open = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val n = NotificationCompat.Builder(context, active.first().notification.channelId ?: CH_GENERAL)
            .setSmallIcon(R.drawable.ic_stat_notify)
            .setColor(0xFF1565C0.toInt())
            .setContentTitle(count)
            .setStyle(style)
            .setGroup(GROUP)
            .setGroupSummary(true)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .setAutoCancel(true)
            .setContentIntent(PendingIntent.getActivity(context, SUMMARY_ID, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            .build()
        post(SUMMARY_ID, n)
    }

    /** Sinov xabari ("Eslatmalar kelmayaptimi?" sahifasidan). */
    suspend fun sendTest(): Boolean {
        if (!systemAllowed()) return false
        ensureChannels()
        val ctx = localized()
        val n = NotificationCompat.Builder(context, CH_GENERAL)
            .setSmallIcon(R.drawable.ic_stat_notify)
            .setColor(0xFF1565C0.toInt())
            .setContentTitle(ctx.getString(R.string.ng_test_title))
            .setContentText(ctx.getString(R.string.ng_test_text))
            .setAutoCancel(true)
            .build()
        return post(TEST_ID, n)
    }

    fun cancel(key: String) {
        NotificationManagerCompat.from(context).cancel(notificationId(key))
    }

    /** Barcha eslatma xabarlarini yopish (bildirishnomalar o'chirilganda yoki zaxiradan tiklanganda). */
    fun cancelAll() {
        NotificationManagerCompat.from(context).cancelAll()
    }
}
