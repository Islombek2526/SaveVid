package uz.avtodiag.obd

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.avtodiag.obd.obd.FuelCalculator
import uz.avtodiag.obd.obd.FuelInputs
import uz.avtodiag.obd.obd.FuelMethod
import uz.avtodiag.obd.obd.FuelTrip
import uz.avtodiag.obd.obd.FuelType
import uz.avtodiag.obd.obd.OdometerAnalyzer
import uz.avtodiag.obd.obd.OdometerSources
import uz.avtodiag.obd.obd.OdometerVerdict
import uz.avtodiag.obd.obd.ReadinessParser

class FeaturesTest {

    @Test fun `readiness spark all complete`() {
        // A=00 (MIL off), B=07 (3 continuous supported, all complete), C=65 supported, D=00 none incomplete
        val st = ReadinessParser.parse(intArrayOf(0x00, 0x07, 0x65, 0x00))
        assertFalse(st.compressionIgnition)
        assertEquals(0, st.incompleteCount)
        assertEquals(3 + 4, st.supportedMonitors.size) // 0x65 = catalyst, evap, O2, O2 heater
        assertTrue(st.ready)
    }

    @Test fun `readiness after clear not ready`() {
        val st = ReadinessParser.parse(intArrayOf(0x00, 0x07, 0x65, 0x65))
        assertEquals(4, st.incompleteCount)
        assertFalse(st.ready)
    }

    @Test fun `readiness mil on`() {
        val st = ReadinessParser.parse(intArrayOf(0x82, 0x07, 0x65, 0x00))
        assertTrue(st.milOn)
        assertEquals(2, st.dtcCount)
        assertFalse(st.ready)
    }

    @Test fun `odometer dash lower than ecm is rollback`() {
        val r = OdometerAnalyzer.analyze(OdometerSources(ecmKm = 187_400.0, dashboardKm = 92_000.0))
        assertEquals(OdometerVerdict.LIKELY_ROLLED_BACK, r.verdict)
    }

    @Test fun `odometer consistent`() {
        val r = OdometerAnalyzer.analyze(
            OdometerSources(ecmKm = 120_050.0, dashboardKm = 120_000.0, ignitionCycles = 9_000, engineHours = 3_200.0, kmSinceCleared = 5000, warmupsSinceCleared = 200),
        )
        assertEquals(OdometerVerdict.OK, r.verdict)
    }

    @Test fun `odometer decreased since last check`() {
        val r = OdometerAnalyzer.analyze(OdometerSources(dashboardKm = 80_000.0, previousMaxKm = 150_000.0))
        assertEquals(OdometerVerdict.LIKELY_ROLLED_BACK, r.verdict)
    }

    @Test fun `too many starts for low mileage is suspicious`() {
        val r = OdometerAnalyzer.analyze(OdometerSources(dashboardKm = 40_000.0, ignitionCycles = 65_535))
        assertEquals(OdometerVerdict.SUSPICIOUS, r.verdict)
    }

    @Test fun `no data`() {
        assertEquals(OdometerVerdict.INSUFFICIENT_DATA, OdometerAnalyzer.analyze(OdometerSources()).verdict)
    }

    @Test fun `fuel from maf petrol`() {
        // 10 g/s havo -> 10/14.7 g/s benzin -> 3.287 L/soat
        val r = FuelCalculator.rate(FuelInputs(mafGs = 10.0), FuelType.PETROL, 1.5)!!
        assertEquals(FuelMethod.MAF, r.method)
        assertEquals(3.287, r.unitsPerHour, 0.01)
        assertEquals(3.287 / 60 * 100, FuelCalculator.per100km(r.unitsPerHour, 60.0)!!, 0.01)
        assertNull(FuelCalculator.per100km(r.unitsPerHour, 0.0))
    }

    @Test fun `fuel speed density and gas`() {
        // 1.5 L, 3000 rpm, 60 kPa, 30°C: ~ 0.69 kg/m3 * 0.0319 m3/s ≈ 22 g/s havo
        val air = FuelCalculator.speedDensityAir(3000.0, 60.0, 30.0, 1.5)
        assertEquals(22.0, air, 1.0)
        val cng = FuelCalculator.rate(FuelInputs(rpm = 3000.0, mapKpa = 60.0, iatC = 30.0), FuelType.CNG, 1.5)!!
        assertEquals(FuelMethod.SPEED_DENSITY, cng.method)
        assertNotNull(cng.unitsPerHour)
        // Gazda blokning 015E qiymati e'tiborga olinmaydi
        val lpg = FuelCalculator.rate(FuelInputs(mafGs = 10.0, ecuRateLph = 99.0), FuelType.LPG, 1.5)!!
        assertEquals(FuelMethod.MAF, lpg.method)
    }

    @Test fun `trip integration`() {
        val t = FuelTrip()
        repeat(3600) { t.add(6.0, 60.0, 1.0) } // 1 soat, 60 km/soat, 6 L/soat
        assertEquals(60.0, t.distanceKm, 0.01)
        assertEquals(6.0, t.fuelUnits, 0.01)
        assertEquals(10.0, t.averagePer100km!!, 0.01)
    }
}
