package uz.avtodiag.obd

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.avtodiag.obd.care.notify.ReminderNotifier
import uz.avtodiag.obd.care.notify.ReminderScheduler
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime

class NotifyTest {
    private val tashkent = ZoneId.of("Asia/Tashkent")
    private val hour = 3_600_000L

    private fun at(y: Int, m: Int, d: Int, h: Int, min: Int, s: Int = 0, zone: ZoneId = tashkent) =
        ZonedDateTime.of(y, m, d, h, min, s, 0, zone)

    @Test
    fun dailyDelay() {
        assertEquals(hour, ReminderScheduler.delayMillis(9, 0, at(2026, 12, 19, 8, 0)))
        // Aynan 09:00 — keyingi tekshiruv ertaga (bugungisi hozir bajarilmoqda)
        assertEquals(24 * hour, ReminderScheduler.delayMillis(9, 0, at(2026, 12, 19, 9, 0)))
        assertEquals(23 * hour, ReminderScheduler.delayMillis(9, 0, at(2026, 12, 19, 10, 0)))
        assertEquals(15_000L, ReminderScheduler.delayMillis(9, 0, at(2026, 12, 19, 8, 59, 45)))
        // Noto'g'ri qiymatlar chegaraga keltiriladi
        assertEquals(hour, ReminderScheduler.delayMillis(25, -3, at(2026, 12, 19, 22, 0)))
    }

    @Test
    fun dailyDelayAcrossDst() {
        // Yevropada 2026-03-29 da soat bir soat oldinga suriladi: 09:00 gacha 22 soat qoladi
        val berlin = ZoneId.of("Europe/Berlin")
        assertEquals(22 * hour, ReminderScheduler.delayMillis(9, 0, at(2026, 3, 28, 10, 0, zone = berlin)))
    }

    @Test
    fun snoozeUntilStartOfDay() {
        val today = LocalDate.of(2026, 12, 19)
        assertEquals(
            LocalDate.of(2026, 12, 20).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            ReminderScheduler.snoozeUntil(1, today, ZoneOffset.UTC),
        )
        assertEquals(
            LocalDate.of(2026, 12, 26).atStartOfDay(tashkent).toInstant().toEpochMilli(),
            ReminderScheduler.snoozeUntil(7, today, tashkent),
        )
        // 0 yoki manfiy — kamida ertaga
        assertEquals(ReminderScheduler.snoozeUntil(1, today, tashkent), ReminderScheduler.snoozeUntil(0, today, tashkent))
    }

    @Test
    fun notificationIdsAndRoutes() {
        val a = ReminderNotifier.notificationId("rem:12")
        assertEquals(a, ReminderNotifier.notificationId("rem:12"))
        assertTrue(a >= 10_000)
        assertTrue(ReminderNotifier.notificationId("svc:3:OIL") != ReminderNotifier.notificationId("svc:3:AIR_FILTER"))
        assertTrue(ReminderNotifier.isAllowedRoute("reminder/view/rem%3A12"))
        assertFalse(ReminderNotifier.isAllowedRoute("settings"))
        assertFalse(ReminderNotifier.isAllowedRoute(null))
    }
}
