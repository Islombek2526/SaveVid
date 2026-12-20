package uz.avtodiag.obd

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import uz.avtodiag.obd.obd.FuelRange
import uz.avtodiag.obd.obd.FuelStats
import uz.avtodiag.obd.obd.RangeSource

class RangeTest {
    @Test fun sensorBasedRange() {
        // 35 L bak, 50% => 17.5 L, 7 L/100 km => 250 km
        val e = FuelRange.estimate(50.0, 35.0, null, 7.0)!!
        assertEquals(RangeSource.SENSOR, e.source)
        assertEquals(17.5, e.remaining, 1e-9)
        assertEquals(250.0, e.km!!, 1e-9)
    }

    @Test fun trackedRangeWhenNoSensor() {
        val e = FuelRange.estimate(null, 35.0, 10.0, 8.0)!!
        assertEquals(RangeSource.TRACKED, e.source)
        assertEquals(125.0, e.km!!, 1e-9)
    }

    @Test fun nothingKnown() {
        assertNull(FuelRange.estimate(null, 35.0, null, 7.0))
        assertNull(FuelRange.estimate(50.0, 35.0, null, null)!!.km)
    }

    @Test fun statsWindowKeepsAverage() {
        var s = FuelStats()
        assertNull(s.add(1.0, 10.0).averagePer100km) // 20 km dan kam
        s = s.add(70.0, 1000.0)
        assertEquals(500.0, s.km, 1e-9)
        assertEquals(7.0, s.averagePer100km!!, 1e-9)
        // yangi sarf oshsa, o'rtacha unga qarab siljiydi
        s = s.add(10.0, 100.0)
        assertEquals(500.0, s.km, 1e-9)
        assertEquals(7.5, s.averagePer100km!!, 0.01)
    }
}
