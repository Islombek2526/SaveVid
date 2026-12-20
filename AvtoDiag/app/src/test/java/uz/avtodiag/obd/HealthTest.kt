package uz.avtodiag.obd

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.avtodiag.obd.obd.Dtc
import uz.avtodiag.obd.obd.DtcAdvice
import uz.avtodiag.obd.obd.DtcKind
import uz.avtodiag.obd.obd.EngineContext
import uz.avtodiag.obd.obd.EngineHealth
import uz.avtodiag.obd.obd.EngineNorms
import uz.avtodiag.obd.obd.NormStatus

class HealthTest {
    private fun idle(stft: Float, ltft: Float, rpm: Float = 800f, maf: Float = 3f) =
        mapOf(0x0C to rpm, 0x0D to 0f, 0x05 to 90f, 0x06 to stft, 0x07 to ltft, 0x10 to maf)

    private fun high(stft: Float, ltft: Float) = mapOf(0x0C to 2500f, 0x0D to 0f, 0x05 to 90f, 0x06 to stft, 0x07 to ltft)

    @Test fun normsRespectConditions() {
        val norms = EngineNorms.forEngine(1.25).associateBy { it.pid }
        val warmIdle = EngineContext(800f, 0f, 90f)
        val driving = EngineContext(2500f, 60f, 90f)
        assertEquals(NormStatus.OK, EngineNorms.evaluate(norms.getValue(0x0C), 800f, warmIdle))
        assertEquals(NormStatus.HIGH, EngineNorms.evaluate(norms.getValue(0x0B), 60f, warmIdle))
        assertEquals(NormStatus.NOT_APPLICABLE, EngineNorms.evaluate(norms.getValue(0x0B), 60f, driving))
        // Qizimagan dvigatelda past harorat — nosozlik emas
        assertEquals(NormStatus.NOT_APPLICABLE, EngineNorms.evaluate(norms.getValue(0x05), 40f, EngineContext(1100f, 0f, 40f)))
        // MAF me'yori dvigatel hajmiga moslashadi: 1.25 L -> 2.0..4.375 g/s
        assertEquals(2.0f, norms.getValue(0x10).min, 0.01f)
    }

    @Test fun vacuumLeakPattern() {
        val f = EngineHealth.analyze(List(6) { idle(8f, 9f) }, List(6) { high(1f, 2f) }, 1.25, emptyList())
        assertTrue(f.any { it.textRes == R.string.eh_vacuum_leak })
    }

    @Test fun fuelStarvationPattern() {
        val f = EngineHealth.analyze(List(6) { idle(7f, 8f) }, List(6) { high(6f, 8f) }, 1.25, emptyList())
        assertTrue(f.any { it.textRes == R.string.eh_lean_both })
    }

    @Test fun healthyEngine() {
        val rpms = listOf(790f, 800f, 810f, 805f, 795f, 800f)
        val f = EngineHealth.analyze(rpms.map { idle(1f, 2f, it) }, null, 1.25, emptyList())
        assertTrue(f.any { it.textRes == R.string.eh_trims_ok })
        assertTrue(f.any { it.textRes == R.string.eh_idle_ok })
    }

    @Test fun unstableIdleAndMisfire() {
        val rpms = listOf(700f, 900f, 650f, 950f, 720f, 880f)
        val dtcs = listOf(Dtc("P0302", DtcKind.STORED))
        val f = EngineHealth.analyze(rpms.map { idle(0f, 0f, it) }, null, 1.25, dtcs)
        assertTrue(f.any { it.textRes == R.string.eh_idle_unstable })
        assertTrue(f.any { it.textRes == R.string.eh_misfire })
    }

    @Test fun engineOff() {
        val f = EngineHealth.analyze(listOf(mapOf(0x0C to 0f)), null, 1.25, emptyList())
        assertEquals(R.string.eh_not_running, f.single().textRes)
    }

    @Test fun adviceLookup() {
        assertEquals(R.string.adv_lean, DtcAdvice.res("P0171"))
        assertEquals(R.string.adv_misfire_cyl, DtcAdvice.res("P0303"))
        assertEquals(R.string.adv_lost_ecm, DtcAdvice.res("U0100-00"))
        assertEquals(R.string.adv_comm, DtcAdvice.res("U0121-00"))
        assertEquals(null, DtcAdvice.res("P1234"))
        assertEquals(null, DtcAdvice.res(""))
        assertEquals(null, DtcAdvice.res("X0100"))
    }

    @Test fun adviceSparkCodes() {
        // Faza regulyatori, GRM
        assertEquals(R.string.adv_vvt, DtcAdvice.res("P0011"))
        assertEquals(R.string.adv_vvt, DtcAdvice.res("P0014"))
        assertEquals(R.string.adv_cam_crank, DtcAdvice.res("P0016"))
        // Isitgich kodlari umumiy O2 qoidasidan oldin ushlanadi
        assertEquals(R.string.adv_o2_heater, DtcAdvice.res("P0135"))
        assertEquals(R.string.adv_o2_heater, DtcAdvice.res("P0141"))
        assertEquals(R.string.adv_o2_heater, DtcAdvice.res("P0031"))
        assertEquals(R.string.adv_o2, DtcAdvice.res("P0133"))
        assertEquals(R.string.adv_o2, DtcAdvice.res("P013A"))
        assertEquals(R.string.adv_o2, DtcAdvice.res("P2A00"))
        // Elektron drossel va pedal
        assertEquals(R.string.adv_etc, DtcAdvice.res("P2101"))
        assertEquals(R.string.adv_etc, DtcAdvice.res("P2176"))
        assertEquals(R.string.adv_pedal, DtcAdvice.res("P2138"))
        assertEquals(R.string.adv_tps, DtcAdvice.res("P2135"))
        // Boshqa guruhlar
        assertEquals(R.string.adv_thermostat, DtcAdvice.res("P0128"))
        assertEquals(R.string.adv_overheat, DtcAdvice.res("P0217"))
        assertEquals(R.string.adv_evap, DtcAdvice.res("P0455"))
        assertEquals(R.string.adv_evap, DtcAdvice.res("P0496"))
        assertEquals(R.string.adv_fuel_level, DtcAdvice.res("P0463"))
        assertEquals(R.string.adv_fan, DtcAdvice.res("P0480"))
        assertEquals(R.string.adv_fan, DtcAdvice.res("P0691"))
        assertEquals(R.string.adv_voltage, DtcAdvice.res("P0562"))
        assertEquals(R.string.adv_ecm, DtcAdvice.res("P0603"))
        assertEquals(R.string.adv_vin_programming, DtcAdvice.res("P0630"))
        assertEquals(R.string.adv_tcm_mil, DtcAdvice.res("P0700"))
        assertEquals(R.string.adv_trans_ratio, DtcAdvice.res("P0729"))
        assertEquals(R.string.adv_srs_crash, DtcAdvice.res("B0051-00"))
        assertEquals(R.string.adv_srs, DtcAdvice.res("B0012-01"))
        assertEquals(R.string.adv_wheel_speed, DtcAdvice.res("C0035-5A"))
        assertEquals(R.string.adv_bus, DtcAdvice.res("U0073"))
        assertEquals(R.string.adv_sw_mismatch, DtcAdvice.res("U0300"))
        assertEquals(R.string.adv_invalid_data, DtcAdvice.res("U0401"))
        // Kichik harf va bo'sh joy
        assertEquals(R.string.adv_misfire_random, DtcAdvice.res(" p0300 "))
    }
}
