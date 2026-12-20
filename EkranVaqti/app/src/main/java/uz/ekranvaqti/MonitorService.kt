package uz.ekranvaqti

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper

/**
 * Doimiy ishlovchi servis: oldingi plandagi ilovani kuzatadi, vaqtni hisoblaydi,
 * limit tugasa qulf oynasini chiqaradi va statistikani bazaga yozadi.
 */
class MonitorService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var usm: UsageStatsManager
    private lateinit var db: Db
    private lateinit var overlay: LockOverlay
    private lateinit var tracker: DayTracker
    private var lastSave = 0L
    private var lastNotif = 0L

    private val loop = object : Runnable {
        override fun run() {
            try { tick() } catch (_: Exception) {}
            handler.postDelayed(this, 1500)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        usm = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        db = Db(this)
        overlay = LockOverlay(this)
        tracker = DayTracker(DayTracker.todayStart())
        createChannels()
        startFg("Kuzatilmoqda…")
        Thread { backfill() }.start()
        handler.post(loop)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        handler.removeCallbacks(loop)
        overlay.hide()
        try { db.save(tracker.day, tracker.snapshot(System.currentTimeMillis())) } catch (_: Exception) {}
        super.onDestroy()
    }

    /** Tizimda saqlangan oxirgi 7 kunlik ma'lumotni bazaga ko'chirish (agar hali yo'q bo'lsa). */
    private fun backfill() {
        try {
            var start = DayTracker.todayStart()
            repeat(7) {
                start = DayTracker.prevDayStart(start)
                val key = DayTracker.dayKey(start)
                if (!db.hasDay(key)) {
                    val t = DayTracker(start)
                    t.update(usm, t.dayEnd)
                    db.save(key, t.snapshot(t.dayEnd))
                }
            }
        } catch (_: Exception) {}
    }

    private fun tick() {
        if (!Ui.hasUsageAccess(this)) { overlay.hide(); return }
        val now = System.currentTimeMillis()

        // Yangi kun boshlandi: kechagi kunni yakunlab saqlash
        if (now >= tracker.dayEnd) {
            tracker.update(usm, tracker.dayEnd)
            db.save(tracker.day, tracker.snapshot(tracker.dayEnd))
            tracker = DayTracker(DayTracker.todayStart(now))
        }
        tracker.update(usm, now)

        val fg = tracker.foreground()
        if (fg == null || fg == packageName) {
            overlay.hide()
        } else {
            val limit = Prefs.limit(this, fg)
            if (limit <= 0) {
                overlay.hide()
            } else {
                val used = tracker.usage(fg, now)
                val limitMs = limit * 60_000L
                val unlocked = now < Prefs.unlockUntil(this, fg)
                if (used >= limitMs && !unlocked) {
                    overlay.show(fg, used, limit)
                } else {
                    if (overlay.shownFor != fg) overlay.hide() else if (unlocked) overlay.hide()
                    val left = limitMs - used
                    if (!unlocked && left in 1..5 * 60_000L && !Prefs.wasWarned(this, tracker.day, fg)) {
                        Prefs.setWarned(this, tracker.day, fg)
                        warn(fg, left)
                    }
                }
            }
        }

        if (now - lastSave > 60_000) {
            lastSave = now
            db.save(tracker.day, tracker.snapshot(now))
        }
        if (now - lastNotif > 30_000) {
            lastNotif = now
            val total = tracker.snapshot(now).filterKeys { it != packageName }.values.sum()
            startFg("Bugun jami: ${Ui.fmt(total)}")
        }
    }

    private fun createChannels() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("monitor", "Kuzatuv", NotificationManager.IMPORTANCE_LOW))
        nm.createNotificationChannel(NotificationChannel("warn", "Ogohlantirishlar", NotificationManager.IMPORTANCE_HIGH))
    }

    private fun openAppIntent() = PendingIntent.getActivity(
        this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
    )

    private fun startFg(text: String) {
        val n = Notification.Builder(this, "monitor")
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle("Ekran Vaqti")
            .setContentText(text)
            .setOngoing(true)
            .setContentIntent(openAppIntent())
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(1, n)
        }
    }

    private fun warn(pkg: String, leftMs: Long) {
        val n = Notification.Builder(this, "warn")
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle("${Ui.label(this, pkg)}: ${leftMs / 60_000 + 1} daqiqa qoldi")
            .setContentText("Kunlik limit tugashi bilan ilova bloklanadi")
            .setAutoCancel(true)
            .setContentIntent(openAppIntent())
            .build()
        getSystemService(NotificationManager::class.java).notify(pkg.hashCode(), n)
    }

    companion object {
        fun start(c: Context) {
            if (!Ui.hasUsageAccess(c)) return
            try { c.startForegroundService(Intent(c, MonitorService::class.java)) } catch (_: Exception) {}
        }
    }
}
