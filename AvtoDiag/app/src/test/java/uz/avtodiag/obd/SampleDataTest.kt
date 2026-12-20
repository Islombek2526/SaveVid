package uz.avtodiag.obd

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.avtodiag.obd.care.data.SampleData
import uz.avtodiag.obd.care.logic.FuelConsumptionCalculator
import uz.avtodiag.obd.care.model.CarFuel
import java.time.LocalDate
import java.time.ZoneOffset

class SampleDataTest {
    private val today = LocalDate.of(2026, 12, 20)
    private val fills = SampleData.sparkFuel(1, 61_200, today, ZoneOffset.UTC)
        .mapIndexed { i, r -> r.copy(id = i + 1L) }

    @Test
    fun `3 oyda 15-20 ta quyish`() {
        assertTrue("quyishlar soni: ${fills.size}", fills.size in 15..20)
        val days = fills.map { java.time.Instant.ofEpochMilli(it.time).atZone(ZoneOffset.UTC).toLocalDate() }
        assertTrue(days.min() >= today.minusDays(90) && days.max() < today)
    }

    @Test
    fun `probeg vaqt bo'yicha o'sib boradi`() {
        val sorted = fills.sortedBy { it.time }
        sorted.zipWithNext().forEach { (a, b) -> assertTrue("${a.mileage} -> ${b.mileage}", b.mileage > a.mileage) }
    }

    @Test
    fun `sarf topshiriqdagi oraliqda`() {
        val petrol = FuelConsumptionCalculator.intervals(fills, CarFuel.PETROL)
        val cng = FuelConsumptionCalculator.intervals(fills, CarFuel.CNG)
        assertTrue(petrol.size >= 3 && cng.size >= 10)
        petrol.forEach { assertTrue("benzin ${it.per100}", it.per100 in 7.9..9.1) }
        cng.forEach { assertTrue("metan ${it.per100}", it.per100 in 8.9..11.1) }
        // Spark baki ~35 l: bitta quyish undan oshmasin
        fills.filter { it.fuel == CarFuel.PETROL.name }.forEach { assertTrue("${it.quantity} l", it.quantity <= 35.5) }
    }

    @Test
    fun `har safar bir xil`() {
        assertEquals(fills.map { it.mileage }, SampleData.sparkFuel(1, 61_200, today, ZoneOffset.UTC).map { it.mileage })
    }
}
