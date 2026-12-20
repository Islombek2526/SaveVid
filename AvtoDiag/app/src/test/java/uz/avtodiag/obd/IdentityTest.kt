package uz.avtodiag.obd

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.avtodiag.obd.modules.ModuleType
import uz.avtodiag.obd.obd.EcuIdentity
import uz.avtodiag.obd.obd.Fingerprint
import uz.avtodiag.obd.obd.IdentityAnalyzer
import uz.avtodiag.obd.obd.IdentityVerdict
import uz.avtodiag.obd.obd.IsoTpAssembler
import uz.avtodiag.obd.obd.Mode09
import uz.avtodiag.obd.obd.Severity
import uz.avtodiag.obd.obd.VinDecoder
import uz.avtodiag.obd.obd.hexToBytes

class IdentityTest {
    private val vin = "XWB4A11CDAA123456"
    private val vinHex = vin.toByteArray().joinToString("") { "%02X".format(it) }

    @Test fun vinFormatAndDecode() {
        assertTrue(VinDecoder.isValidFormat(vin))
        assertFalse(VinDecoder.isValidFormat("XWB4A11CDOA123456")) // O harfi
        assertEquals("GM Uzbekistan / UzAuto Motors", VinDecoder.manufacturer(vin))
        assertEquals(2010, VinDecoder.modelYear(vin, 2026)) // 'A' -> 2010 (2040 hali kelmagan)
        assertTrue(VinDecoder.isBlank("00000000000000000"))
        assertTrue(VinDecoder.sameVehicle(vin, "A123456"))
        assertFalse(VinDecoder.sameVehicle(vin, "XWB4A11CDAA999999"))
    }

    @Test fun mode09VinFromHeadersOnCan() {
        // 7E8: First frame 0x014 bayt = 49 02 01 + 17 bayt VIN
        val payload = "490201$vinHex"
        val lines = mutableListOf("7E8" + "1014" + payload.substring(0, 12))
        var rest = payload.substring(12)
        var sn = 1
        while (rest.isNotEmpty()) {
            val chunk = rest.take(14)
            rest = rest.drop(14)
            lines += "7E8" + "2" + (sn++ % 16).toString(16).uppercase() + chunk.padEnd(14, '0')
        }
        val msgs = IsoTpAssembler.assemble(lines, 3)
        assertEquals(1, msgs.size)
        assertEquals("7E8", msgs[0].header)
        assertEquals(vin, Mode09.vin(msgs[0].data))
    }

    @Test fun mode09CalIdAndCvn() {
        val cal = "12345678ABCD".toByteArray().copyOf(16).joinToString("") { "%02X".format(it) }
        assertEquals(listOf("12345678ABCD"), Mode09.calIds("490401$cal".hexToBytes()))
        assertEquals(listOf("1A2B3C4D", "00000000"), Mode09.cvns("4906021A2B3C4D00000000".hexToBytes()))
        assertNull(Mode09.vin("4904".hexToBytes()))
    }

    private fun ecu(key: String, type: ModuleType?, v: String?, cal: List<String> = emptyList(), cvn: List<String> = emptyList()) =
        EcuIdentity(key, type, key.takeLast(3), responded = true, vin = v, calIds = cal, cvns = cvn)

    @Test fun vinMismatchIsSuspicious() {
        val ids = listOf(
            ecu("OBD_7E8", ModuleType.ENGINE, vin),
            ecu("ABS_643", ModuleType.ABS, "XWB4A11CDAA999999"),
            ecu("BCM_640", ModuleType.BODY, vin),
        )
        val r = IdentityAnalyzer.analyze(ids, emptyMap())
        assertEquals(IdentityVerdict.SUSPICIOUS, r.verdict)
        assertEquals(vin, r.referenceVin)
        assertEquals(Severity.HIGH, r.findings.first().severity)
    }

    @Test fun allMatchFirstCheckIsOk() {
        val ids = listOf(
            ecu("OBD_7E8", ModuleType.ENGINE, vin, listOf("CAL1"), listOf("AAAA0001")),
            ecu("TCM_7E9", ModuleType.TRANSMISSION, vin),
        )
        val r = IdentityAnalyzer.analyze(ids, emptyMap())
        assertEquals(IdentityVerdict.OK, r.verdict)
        assertTrue(r.findings.any { it.textRes == R.string.id_f_fw_first })
    }

    @Test fun cvnChangedWithSameCalIdIsSuspicious() {
        val ids = listOf(ecu("OBD_7E8", ModuleType.ENGINE, vin, listOf("CAL1"), listOf("BBBB0002")))
        val prev = mapOf("OBD_7E8" to Fingerprint(listOf("CAL1"), listOf("AAAA0001"), ""))
        val r = IdentityAnalyzer.analyze(ids, prev)
        assertEquals(IdentityVerdict.SUSPICIOUS, r.verdict)
        assertTrue(r.findings.any { it.textRes == R.string.id_f_cvn_changed })
    }

    @Test fun calIdChangedIsAttention() {
        val ids = listOf(ecu("OBD_7E8", ModuleType.ENGINE, vin, listOf("CAL2"), listOf("BBBB0002")))
        val prev = mapOf("OBD_7E8" to Fingerprint(listOf("CAL1"), listOf("AAAA0001"), ""))
        val r = IdentityAnalyzer.analyze(ids, prev)
        assertEquals(IdentityVerdict.ATTENTION, r.verdict)
    }

    @Test fun unchangedFirmware() {
        val ids = listOf(ecu("OBD_7E8", ModuleType.ENGINE, vin, listOf("CAL1"), listOf("AAAA0001")))
        val prev = mapOf("OBD_7E8" to Fingerprint(listOf("CAL1"), listOf("AAAA0001"), ""))
        val r = IdentityAnalyzer.analyze(ids, prev)
        assertEquals(IdentityVerdict.OK, r.verdict)
        assertTrue(r.findings.any { it.textRes == R.string.id_f_fw_unchanged })
    }

    @Test fun noResponseIsInsufficient() {
        val r = IdentityAnalyzer.analyze(listOf(EcuIdentity("ABS_643", ModuleType.ABS, "643", responded = false)), emptyMap())
        assertEquals(IdentityVerdict.INSUFFICIENT_DATA, r.verdict)
    }
}
