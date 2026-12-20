package uz.avtodiag.obd

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.avtodiag.obd.obd.ActuatorPlan
import uz.avtodiag.obd.obd.Dtc
import uz.avtodiag.obd.obd.DtcKind
import uz.avtodiag.obd.obd.FailureType
import uz.avtodiag.obd.obd.LightingFaults

class LightingTest {
    private fun dtc(code: String) = Dtc(code, DtcKind.MODULE, "BODY", 0x09)

    @Test fun failureTypeParsing() {
        assertEquals(0x13, FailureType.of(dtc("B1234-13")))
        assertNull(FailureType.of(dtc("B1234")))
        assertEquals(R.string.ftb_13, FailureType.nameRes(0x13))
        assertEquals(R.string.lamp_hint_open, FailureType.lampHintRes(0x13))
        assertTrue(FailureType.isCircuit(0x18))
        assertFalse(FailureType.isCircuit(0x04))
    }

    @Test fun splitCircuitAndOther() {
        val f = LightingFaults.split(listOf(dtc("B1234-13"), dtc("U0100-00"), dtc("B2222-18"), dtc("B3333")))
        assertEquals(listOf("B1234-13", "B2222-18"), f.circuit.map { it.code })
        assertEquals(2, f.other.size)
    }

    @Test fun udsPlanAlwaysReturnsControl() {
        val p = ActuatorPlan.uds("4a10", "01")!!
        assertEquals(listOf("1003", "2F4A100301"), p.start)
        assertEquals(listOf("2F4A1000", "1001"), p.stop)
        assertNull(ActuatorPlan.uds("4A1", "01"))
        assertNull(ActuatorPlan.uds("4A10", ""))
    }

    @Test fun rawPlanValidation() {
        val p = ActuatorPlan.raw("AE 1001\n", "20")!!
        assertEquals(listOf("AE", "1001"), p.start)
        assertNull(ActuatorPlan.raw("AE1", "20"))   // toq uzunlik
        assertNull(ActuatorPlan.raw("AE10", ""))    // o'chirish buyrug'isiz ruxsat yo'q
    }
}

class SwCanTest {
    @Test fun swModuleKeyDiffersFromHs() {
        val hs = uz.avtodiag.obd.modules.EcuModule(uz.avtodiag.obd.modules.ModuleType.BODY, 0x241, 0x641, emptyList())
        val sw = hs.copy(bus = uz.avtodiag.obd.modules.CanBus.SW)
        org.junit.Assert.assertNotEquals(hs.key, sw.key)
        assertEquals("541", sw.uudtHex)
    }
}
