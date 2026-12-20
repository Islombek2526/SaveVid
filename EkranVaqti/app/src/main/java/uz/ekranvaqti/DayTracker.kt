package uz.ekranvaqti

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Bitta kun uchun ilovalar ekranda qancha turganini UsageEvents asosida hisoblaydi.
 * Bosqichma-bosqich (incremental) yangilanadi, shuning uchun servis har 1.5 soniyada chaqira oladi.
 */
class DayTracker(val dayStart: Long) {
    val dayEnd: Long = nextDayStart(dayStart)
    val day: String = dayKey(dayStart)

    private val totals = HashMap<String, Long>()
    private var current: String? = null
    private var curStart = 0L
    private var lastQuery = dayStart - 3 * 3600_000L // kechadan davom etayotgan sessiyani ushlash uchun

    fun update(usm: UsageStatsManager, now: Long) {
        val end = minOf(now, dayEnd)
        if (end <= lastQuery) return
        val events = usm.queryEvents(lastQuery, end) ?: return
        val e = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            handle(e.eventType, e.packageName, e.timeStamp)
        }
        lastQuery = end
    }

    private fun close(t: Long) {
        val p = current ?: return
        val s = maxOf(curStart, dayStart)
        val en = minOf(t, dayEnd)
        if (en > s) totals[p] = (totals[p] ?: 0L) + (en - s)
        current = null
    }

    private fun handle(type: Int, pkg: String?, t: Long) {
        when (type) {
            1 -> { // ACTIVITY_RESUMED / MOVE_TO_FOREGROUND
                if (pkg != null && current != pkg) {
                    close(t); current = pkg; curStart = t
                }
            }
            2 -> if (current == pkg) close(t) // ACTIVITY_PAUSED
            16, 26 -> close(t) // SCREEN_NON_INTERACTIVE, DEVICE_SHUTDOWN
        }
    }

    fun foreground(): String? = current

    fun usage(pkg: String, now: Long): Long {
        var v = totals[pkg] ?: 0L
        if (current == pkg) v += (minOf(now, dayEnd) - maxOf(curStart, dayStart)).coerceAtLeast(0)
        return v
    }

    fun snapshot(now: Long): Map<String, Long> {
        val m = HashMap(totals)
        current?.let { m[it] = usage(it, now) }
        return m
    }

    companion object {
        private val fmt get() = SimpleDateFormat("yyyy-MM-dd", Locale.US)

        fun todayStart(now: Long = System.currentTimeMillis()): Long {
            val c = Calendar.getInstance()
            c.timeInMillis = now
            c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0)
            c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
            return c.timeInMillis
        }

        fun nextDayStart(start: Long): Long {
            val c = Calendar.getInstance()
            c.timeInMillis = start
            c.add(Calendar.DAY_OF_YEAR, 1)
            return todayStart(c.timeInMillis)
        }

        fun prevDayStart(start: Long): Long {
            val c = Calendar.getInstance()
            c.timeInMillis = start
            c.add(Calendar.DAY_OF_YEAR, -1)
            return todayStart(c.timeInMillis + 3600_000L)
        }

        fun dayKey(t: Long): String = fmt.format(Date(t))
    }
}
