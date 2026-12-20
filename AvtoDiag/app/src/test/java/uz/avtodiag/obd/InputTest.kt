package uz.avtodiag.obd

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.avtodiag.obd.obd.DtcDescriptions
import uz.avtodiag.obd.util.cleanDecimal

class InputTest {

    @Test fun decimalCommaBecomesDot() {
        assertEquals("1.25", cleanDecimal("1,25"))
        assertEquals("1.25", cleanDecimal("1.25"))
        assertEquals("1.2", cleanDecimal("1.2.5").take(3))
        assertEquals("125", cleanDecimal("1a2b5"))
        assertEquals("12.5", cleanDecimal("12,5,"))
        assertEquals("123456", cleanDecimal("1234567", maxLength = 6))
        assertEquals("", cleanDecimal("abc"))
    }

    @Test fun srsCodesGetGenericDescription() {
        val d = DtcDescriptions.describe("B0022-01", "en")
        assertTrue(d!!.contains("SRS"))
        // Aniq tavsifi bor kod umumiy tavsifga almashmaydi
        assertTrue(DtcDescriptions.describe("B0051", "en")!!.contains("crash"))
        // SRS diapazonidan tashqarida — tavsif yo'q (toifa ko'rsatiladi)
        assertNull(DtcDescriptions.describe("B0150", "en"))
        assertNull(DtcDescriptions.describe("P1234", "en"))
    }

    @Test fun uzbekDescriptionsUseProperApostrophes() {
        val d = DtcDescriptions.describe("P0128", "uz")!!
        assertTrue(d, '\'' !in d)
    }
}
