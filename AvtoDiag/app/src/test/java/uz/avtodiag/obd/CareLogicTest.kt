package uz.avtodiag.obd

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.avtodiag.obd.care.logic.CostSplit
import uz.avtodiag.obd.care.logic.BudgetLevel
import uz.avtodiag.obd.care.logic.DateRange
import uz.avtodiag.obd.care.logic.ExpenseAggregator
import uz.avtodiag.obd.care.logic.ExpenseSource
import uz.avtodiag.obd.care.logic.FuelConsumptionCalculator
import uz.avtodiag.obd.care.logic.FuelMath
import uz.avtodiag.obd.care.logic.Money
import uz.avtodiag.obd.care.logic.Num
import uz.avtodiag.obd.care.logic.ReminderEvaluator
import uz.avtodiag.obd.care.logic.ReminderSource
import uz.avtodiag.obd.care.logic.ReminderState
import uz.avtodiag.obd.care.logic.ServiceState
import uz.avtodiag.obd.care.logic.ServiceStatusCalculator
import uz.avtodiag.obd.care.logic.TireSeason
import uz.avtodiag.obd.care.model.CarFuel
import uz.avtodiag.obd.care.model.ServiceType
import uz.avtodiag.obd.care.model.UnifiedCategory
import uz.avtodiag.obd.data.db.ExpenseEntity
import uz.avtodiag.obd.data.db.FuelRecordEntity
import uz.avtodiag.obd.data.db.NotifyStateEntity
import uz.avtodiag.obd.data.db.ReminderEntity
import uz.avtodiag.obd.data.db.ServiceIntervalEntity
import uz.avtodiag.obd.data.db.ServiceRecordEntity
import uz.avtodiag.obd.data.db.VehicleEntity
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale

class CareLogicTest {
    private val today = LocalDate.of(2026, 12, 19)
    private val zone = ZoneOffset.UTC
    private val now = today.atStartOfDay(zone).toInstant().toEpochMilli() + 9 * 3_600_000L

    private fun oil(km: Int? = 8000, months: Int? = 6, baseKm: Int? = null, baseDate: LocalDate? = null) =
        ServiceIntervalEntity(1, 1, "OIL", km, months, true, baseKm, baseDate?.toEpochDay())

    private fun record(type: String, date: LocalDate, km: Int, cost: Long = 0, id: Long = 1) =
        ServiceRecordEntity(id, 1, type, null, date.toEpochDay(), km, null, null, cost, null, null, null, 0)

    // ---------- Xizmat holati ----------

    @Test
    fun serviceGreenYellowRed() {
        val last = record("OIL", today.minusMonths(1), 80_000)
        assertEquals(ServiceState.GOOD, ServiceStatusCalculator.status(oil(), last, 83_000, today).state) // 37%
        val soon = ServiceStatusCalculator.status(oil(), last, 86_000, today) // 75%
        assertEquals(ServiceState.SOON, soon.state)
        assertEquals(2_000, soon.kmLeft)
        assertTrue(soon.byKm)
        val over = ServiceStatusCalculator.status(oil(), last, 89_200, today)
        assertEquals(ServiceState.OVERDUE, over.state)
        assertEquals(-1_200, over.kmLeft)
        assertEquals(115, over.percent)
    }

    @Test
    fun serviceTimeComesFirst() {
        // 5 oy o'tgan, km kam yurilgan — vaqt asos bo'ladi
        val last = record("OIL", today.minusMonths(5), 80_000)
        val s = ServiceStatusCalculator.status(oil(), last, 81_000, today)
        assertFalse(s.byKm)
        assertEquals(ServiceState.SOON, s.state)
        assertEquals(today.minusMonths(5).plusMonths(6), s.dueDate)
        assertTrue(s.daysLeft!! in 28..31)
    }

    @Test
    fun serviceNoDataAndBaseline() {
        assertEquals(ServiceState.NO_DATA, ServiceStatusCalculator.status(oil(), null, 50_000, today).state)
        // Qo'lda kiritilgan "oxirgi marta" — yozuv bo'lmasa ham hisoblanadi
        val s = ServiceStatusCalculator.status(oil(baseKm = 45_000, baseDate = today.minusMonths(2)), null, 50_000, today)
        assertEquals(ServiceState.GOOD, s.state)
        assertEquals(53_000, s.dueKm)
        // Yangiroq yozuv qo'lda kiritilganidan ustun
        val r = record("OIL", today.minusDays(10), 49_000)
        assertEquals(57_000, ServiceStatusCalculator.status(oil(baseKm = 45_000, baseDate = today.minusMonths(2)), r, 50_000, today).dueKm)
    }

    @Test
    fun serviceSortedOverdueFirst() {
        val intervals = listOf(
            oil(),
            ServiceIntervalEntity(2, 1, "AIR_FILTER", 15000, 12, true),
            ServiceIntervalEntity(3, 1, "BRAKE_PADS", null, null, false),
        )
        val records = listOf(record("OIL", today.minusMonths(1), 80_000, id = 1), record("AIR_FILTER", today.minusMonths(13), 60_000, id = 2))
        val all = ServiceStatusCalculator.all(intervals, records, 82_000, today)
        assertEquals(listOf(ServiceType.AIR_FILTER, ServiceType.OIL), all.map { it.type }) // o'chirilgani yo'q
        assertEquals(ServiceState.OVERDUE, all.first().state)
    }

    // ---------- Yoqilg'i sarfi ----------

    private var fid = 0L
    private fun fill(fuel: CarFuel, day: Int, km: Int, qty: Double, full: Boolean = true, missed: Boolean = false, price: Double = 10_000.0) =
        FuelRecordEntity(++fid, 1, fuel.name, today.minusDays(100L - day).atStartOfDay(zone).toInstant().toEpochMilli(), km, qty, price,
            FuelMath.total(qty, price), full, missed, null, null, 0)

    @Test
    fun fuelFullTankMethodWithPartialFill() {
        val r = listOf(
            fill(CarFuel.PETROL, 1, 10_000, 30.0),
            fill(CarFuel.PETROL, 5, 10_200, 10.0, full = false),
            fill(CarFuel.PETROL, 9, 10_500, 32.0), // 42 l / 500 km = 8.4
            fill(CarFuel.PETROL, 15, 11_000, 45.0), // 45 / 500 = 9.0
        )
        val s = FuelConsumptionCalculator.stats(r, CarFuel.PETROL, zone)
        assertEquals(2, s.intervals.size)
        assertEquals(8.4, s.intervals[0].per100, 1e-9)
        assertEquals(9.0, s.last!!, 1e-9)
        assertEquals(87.0 / 1000 * 100, s.average!!, 1e-9)
        assertEquals(8.4, s.best!!, 1e-9)
        assertEquals(9.0, s.worst!!, 1e-9)
        assertEquals(870_000.0 / 1000, s.costPerKm!!, 1e-6)
        assertEquals(87_000.0, s.costPer100!!, 1e-6)
    }

    @Test
    fun fuelMissedPreviousExcluded() {
        val r = listOf(
            fill(CarFuel.PETROL, 1, 10_000, 30.0),
            fill(CarFuel.PETROL, 9, 10_500, 40.0, missed = true), // oraliq hisobga kirmaydi, lekin yangi boshlanish
            fill(CarFuel.PETROL, 15, 11_000, 42.0), // 8.4
        )
        val s = FuelConsumptionCalculator.stats(r, CarFuel.PETROL, zone)
        assertEquals(1, s.intervals.size)
        assertEquals(8.4, s.average!!, 1e-9)
    }

    @Test
    fun fuelBiFuelSeparateAndNotEnough() {
        val r = listOf(
            fill(CarFuel.PETROL, 1, 10_000, 30.0),
            fill(CarFuel.CNG, 2, 10_050, 12.0),
            fill(CarFuel.CNG, 6, 10_250, 20.0), // 20 m³ / 200 km = 10.0
            fill(CarFuel.PETROL, 9, 10_500, 40.0),
        )
        val cng = FuelConsumptionCalculator.stats(r, CarFuel.CNG, zone)
        assertEquals(10.0, cng.average!!, 1e-9)
        val petrol = FuelConsumptionCalculator.stats(r, CarFuel.PETROL, zone)
        assertEquals(8.0, petrol.average!!, 1e-9) // faqat benzin yozuvlari: 40 l / 500 km
        // Bitta to'liq quyish — yetarli emas
        val one = FuelConsumptionCalculator.stats(listOf(fill(CarFuel.LPG, 1, 1000, 30.0)), CarFuel.LPG, zone)
        assertFalse(one.enough)
        assertNull(one.average)
        // Yozuv bo'yicha sarf
        val per = FuelConsumptionCalculator.perRecord(r)
        assertEquals(10.0, per[r[2].id]!!, 1e-9)
        assertTrue(FuelConsumptionCalculator.isHigh(10.2, 8.4))
        assertFalse(FuelConsumptionCalculator.isHigh(9.9, 8.4))
    }

    @Test
    fun fuelMathAndSavings() {
        assertEquals(50.0, FuelMath.quantity(200_000, 4_000.0)!!, 1e-9)
        assertEquals(4_000.0, FuelMath.price(200_000, 50.0)!!, 1e-9)
        assertEquals(200_000, FuelMath.total(50.0, 4_000.0))
        val r = listOf(fill(CarFuel.CNG, 1, 10_000, 10.0, price = 4_000.0), fill(CarFuel.CNG, 9, 10_200, 20.0, price = 4_000.0))
        val gas = FuelConsumptionCalculator.stats(r, CarFuel.CNG, zone) // 10 m³/100 km, 30 m³ = 300 km, 120 000 so'm
        // Benzinda 300 km: 8 l/100 km × 12 000 = 288 000; tejaldi 168 000
        assertEquals(168_000.0, FuelConsumptionCalculator.gasSavings(gas, 8.0, 12_000.0)!!, 1e-6)
    }

    // ---------- Xarajatlar ----------

    @Test
    fun unifiedExpensesNoDoubleCounting() {
        val services = listOf(record("OIL", today.minusDays(3), 80_000, cost = 350_000))
        val fuels = listOf(fill(CarFuel.PETROL, 99, 80_100, 40.0, price = 12_000.0))
        val others = listOf(
            ExpenseEntity(1, 1, "WASH", "Yuvish", 50_000, today.minusDays(1).toEpochDay(), null, null, null, false, null, null, 0),
            ExpenseEntity(2, 1, "INSURANCE", "OSAGO", 400_000, today.minusMonths(2).toEpochDay(), null, null, null, true, 12, null, 0),
        )
        val all = ExpenseAggregator.unify(services, fuels, others, zone)
        assertEquals(4, all.size)
        assertEquals(350_000 + 480_000 + 50_000 + 400_000L, ExpenseAggregator.total(all))
        val month = ExpenseAggregator.filter(all, DateRange.month(java.time.YearMonth.from(today)))
        assertEquals(3, month.size)
        val cats = ExpenseAggregator.byCategory(month)
        assertEquals(UnifiedCategory.FUEL to 480_000L, cats.first())
        assertEquals(setOf(ExpenseSource.SERVICE, ExpenseSource.FUEL, ExpenseSource.OTHER), month.map { it.source }.toSet())
        assertEquals(BudgetLevel.WARN, ExpenseAggregator.budgetLevel(850_000, 1_000_000))
        assertEquals(BudgetLevel.OVER, ExpenseAggregator.budgetLevel(1_000_001, 1_000_000))
        assertEquals(BudgetLevel.OK, ExpenseAggregator.budgetLevel(800_000, 1_000_000))
        assertEquals(-50.0, ExpenseAggregator.changePercent(50, 100)!!, 1e-9)
        val k = ExpenseAggregator.kpis(month, DateRange.month(java.time.YearMonth.from(today)), today)
        assertEquals(100, k.kmDriven)
        assertEquals(8_800.0, k.perKm!!, 1e-6)
        assertEquals(480_000, k.biggest!!.amount)
    }

    // ---------- Eslatmalar ----------

    private val car = VehicleEntity(1, "Cobalt", null, null, 0, 0, lastKm = 80_000.0, lastKmAt = now - 86_400_000L, inGarage = true)

    private fun rem(due: LocalDate? = null, dueKm: Int? = null, mode: String = "DATE", days: String = "30,7,1,0", lastKey: String? = null, repeatMonths: Int? = null, type: String = "OSAGO") =
        ReminderEntity(5, 1, type, null, mode, due?.toEpochDay(), dueKm, days, if (dueKm != null) 500 else null, repeatMonths, null, true, null, null, lastKey, null, null, null, 0)

    @Test
    fun reminderDateThresholdsAndDedupe() {
        val r = rem(today.plusDays(7))
        val i = ReminderEvaluator.fromReminder(r, 80_000, now, today)
        assertEquals(ReminderState.SOON, i.state)
        assertEquals("d7", i.notifyKey)
        // Shu bosqich yuborilgan — qayta yo'q
        assertNull(ReminderEvaluator.fromReminder(rem(today.plusDays(7), lastKey = "d7"), 80_000, now, today).notifyKey)
        // 3 kun qoldi — keyingi chegara 7 (hali yuborilgan), 1-kun chegarasi kelmagan
        assertNull(ReminderEvaluator.fromReminder(rem(today.plusDays(3), lastKey = "d7"), 80_000, now, today).notifyKey)
        assertEquals("d1", ReminderEvaluator.fromReminder(rem(today.plusDays(1), lastKey = "d7"), 80_000, now, today).notifyKey)
        val over = ReminderEvaluator.fromReminder(rem(today.minusDays(5)), 80_000, now, today)
        assertEquals(ReminderState.OVERDUE, over.state)
        assertEquals("od", over.notifyKey)
        assertEquals(ReminderState.OK, ReminderEvaluator.fromReminder(rem(today.plusDays(60)), 80_000, now, today).state)
    }

    @Test
    fun reminderMileageAndSnooze() {
        val km = ReminderEvaluator.fromReminder(rem(dueKm = 80_300, mode = "MILEAGE"), 80_000, now, today)
        assertEquals(300, km.kmLeft)
        assertEquals("k", km.notifyKey)
        assertEquals(ReminderState.SOON, km.state)
        val snoozed = rem(today.plusDays(1)).copy(snoozedUntil = now + 3_600_000)
        val s = ReminderEvaluator.fromReminder(snoozed, 80_000, now, today)
        assertTrue(s.snoozed)
        assertNull(s.notifyKey)
    }

    @Test
    fun reminderDoneRepeatsOrDisables() {
        val season = TireSeason()
        val yearly = rem(today.plusDays(10), repeatMonths = 12)
        assertEquals(today.plusDays(10).plusMonths(12).toEpochDay(), ReminderEvaluator.done(yearly, 80_000, today, season).dueDate)
        val late = rem(today.minusDays(20), repeatMonths = 12)
        assertEquals(today.plusMonths(12).toEpochDay(), ReminderEvaluator.done(late, 80_000, today, season).dueDate)
        assertFalse(ReminderEvaluator.done(rem(today), 80_000, today, season).enabled)
        val tires = rem(LocalDate.of(2026, 11, 15), type = "SEASONAL_TIRES")
        assertEquals(LocalDate.of(2027, 3, 15).toEpochDay(), ReminderEvaluator.done(tires, 80_000, today, season).dueDate)
        assertTrue(season.isWinter(LocalDate.of(2026, 11, 15)))
        assertFalse(season.isWinter(LocalDate.of(2027, 3, 15)))
        assertEquals(LocalDate.of(2027, 3, 15), season.nextAfter(today))
    }

    @Test
    fun evaluateMergesSources() {
        val oilInterval = oil()
        val statuses = ServiceStatusCalculator.all(listOf(oilInterval), listOf(record("OIL", today.minusMonths(1), 72_500)), 80_000, today)
        val e1 = ExpenseEntity(1, 1, "INSURANCE", "OSAGO", 400_000, today.minusMonths(12).plusDays(5).toEpochDay(), null, null, null, true, 12, null, 0)
        val e0 = e1.copy(id = 0, date = today.minusMonths(24).toEpochDay()) // eski to'lov — e'tiborga olinmaydi
        val items = ReminderEvaluator.evaluate(
            ReminderEvaluator.Input(
                reminders = listOf(rem(today.plusDays(7))),
                vehicles = listOf(car),
                services = mapOf(1L to statuses),
                recurring = listOf(e0, e1),
                states = mapOf("exp:1" to NotifyStateEntity("exp:1", lastKey = "d7", lastNotifiedAt = now)),
                now = now,
                today = today,
            ),
        )
        assertEquals(setOf(ReminderSource.REMINDER, ReminderSource.SERVICE, ReminderSource.EXPENSE), items.map { it.source }.toSet())
        val exp = items.single { it.source == ReminderSource.EXPENSE }
        assertEquals(5, exp.daysLeft)
        assertNull(exp.notifyKey) // "d7" yuborilgan, 1 kunlik chegara hali kelmagan
        val svc = items.single { it.source == ReminderSource.SERVICE }
        assertEquals(ReminderState.SOON, svc.state) // 7500 / 8000 km
        assertEquals("soon", svc.notifyKey)
        assertEquals(3, items.count(ReminderEvaluator::countsForBadge)) // 7 kun, 5 kun, 500 km
    }

    @Test
    fun mileageNudgeWhenStale() {
        val stale = car.copy(lastKmAt = now - 9 * 86_400_000L)
        val statuses = ServiceStatusCalculator.all(listOf(oil()), listOf(record("OIL", today.minusMonths(1), 76_000)), 80_000, today)
        val items = ReminderEvaluator.evaluate(
            ReminderEvaluator.Input(emptyList(), listOf(stale), mapOf(1L to statuses), emptyList(), emptyMap(), now, today),
        )
        val nudge = items.single { it.source == ReminderSource.MILEAGE }
        assertEquals("km", nudge.notifyKey)
        // Hech qanday yozuv yo'q (masalan, diagnostikada tekshirilgan boshqa mashina) — probeg so'ralmaydi
        val empty = ServiceStatusCalculator.all(listOf(oil()), emptyList(), 80_000, today)
        val none = ReminderEvaluator.evaluate(
            ReminderEvaluator.Input(emptyList(), listOf(stale), mapOf(1L to empty), emptyList(), emptyMap(), now, today),
        )
        assertTrue(none.none { it.source == ReminderSource.MILEAGE })
    }

    @Test
    fun costSplitKeepsTotal() {
        assertEquals(listOf<Long?>(333_334, 333_333, 333_333), CostSplit.split(1_000_000, 3))
        assertEquals(listOf<Long?>(null, null), CostSplit.split(null, 2))
        assertEquals(listOf<Long?>(500), CostSplit.split(500, 1))
    }

    // ---------- Formatlash ----------

    @Test
    fun moneyAndNumbers() {
        assertEquals("1\u00A0250\u00A0000", Money.group(1_250_000))
        assertEquals("1\u00A0250\u00A0000\u00A0so'm", Money.format(1_250_000, "so'm"))
        assertEquals("999", Money.group(999))
        assertEquals(1_250_000L, Money.parse("1 250 000"))
        assertNull(Money.parse(""))
        assertEquals("8,4", Num.fmt(8.44, 1, Locale.forLanguageTag("uz")))
        assertEquals("8,4", Num.fmt(8.44, 1, Locale.forLanguageTag("ru")))
        assertEquals("8.4", Num.fmt(8.44, 1, Locale.ENGLISH))
        assertEquals("42,50", Num.fmt(42.5, 2, Locale.forLanguageTag("ru")))
        assertEquals(8.5, Num.parse("8,5")!!, 1e-9)
        assertEquals(8.5, Num.parse("8.5")!!, 1e-9)
        assertNull(Num.parse("8.5.1"))
    }
}
