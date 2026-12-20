package uz.avtodiag.obd

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.avtodiag.obd.elm.Elm327
import uz.avtodiag.obd.obd.Dtc
import uz.avtodiag.obd.obd.DtcKind
import uz.avtodiag.obd.obd.CylinderMisfire
import uz.avtodiag.obd.obd.MisfireAnalyzer
import uz.avtodiag.obd.obd.MisfireResult
import uz.avtodiag.obd.obd.ObdService
import uz.avtodiag.obd.transport.ObdTransport

/**
 * Xato kodlarini o'qish: blok javob bermasa natija "xato yo'q" emas, balki noma'lum (null) bo'lishi kerak.
 */
class ObdServiceTest {

    /** Ssenariy bo'yicha darhol javob beradigan soddalashtirilgan ELM327. */
    private class ScriptedElm(private val replies: Map<String, String>) : ObdTransport {
        private val ch = Channel<ByteArray>(Channel.UNLIMITED)
        override val incoming: ReceiveChannel<ByteArray> = ch
        override val isConnected = true
        val sent = mutableListOf<String>()

        override suspend fun connect() {}
        override suspend fun close() { ch.close() }

        override suspend fun write(data: ByteArray) {
            val cmd = String(data, Charsets.US_ASCII).trim()
            if (cmd.isEmpty()) return
            sent += cmd
            ch.trySend("${replies[cmd] ?: "?"}\r\r>".toByteArray())
        }
    }

    private fun adapter(protocol: String, extra: Map<String, String>) = ScriptedElm(
        mapOf(
            "ATZ" to "ELM327 v1.5",
            "ATE0" to "OK", "ATL0" to "OK", "ATS0" to "OK", "ATH0" to "OK", "ATSP0" to "OK",
            "0100" to "4100BE3EB811",
            "ATDPN" to protocol,
            "ATDP" to "AUTO, TEST",
            "ATRV" to "12.6V",
        ) + extra,
    )

    /** @param protocol ATDPN javobi: "A6" — CAN, "A3"/"A5" — K-line. */
    private suspend fun readDtcs(protocol: String, vararg replies: Pair<String, String>): List<Dtc>? {
        val service = ObdService(Elm327(adapter(protocol, replies.toMap())))
        val info = service.initialize()
        assertEquals(protocol.removePrefix("A").first() in "6789ABC", info.isCan)
        return service.readDtcs()
    }

    @Test fun canSilentEngineEcuIsUnknown() = runTest {
        // CAN'da blok xato bo'lmasa ham "43 00" deydi — jimlik "xato yo'q" degani emas
        assertNull(readDtcs("A6", "03" to "NO DATA", "07" to "NO DATA", "0A" to "NO DATA"))
        assertNull(readDtcs("A6", "03" to "CAN ERROR"))
        assertNull(readDtcs("A6", "03" to "UNABLE TO CONNECT"))
    }

    @Test fun canNoCodes() = runTest {
        // 0A'ni qo'llamaydigan blok — bu me'yor, natija baribir ma'lum
        assertEquals(emptyList<Dtc>(), readDtcs("A6", "03" to "4300", "07" to "4700", "0A" to "NO DATA"))
    }

    @Test fun canStoredAndPendingCodes() = runTest {
        val list = readDtcs("A6", "03" to "430201330300", "07" to "47010171", "0A" to "4A00")!!
        assertEquals(
            listOf(Dtc("P0133", DtcKind.STORED), Dtc("P0300", DtcKind.STORED), Dtc("P0171", DtcKind.PENDING)),
            list,
        )
    }

    @Test fun kLineNoDataMeansNoCodes() = runTest {
        // Ba'zi eski K-line bloklari xato bo'lmasa jim qoladi
        assertEquals(emptyList<Dtc>(), readDtcs("A3", "03" to "NO DATA", "07" to "NO DATA", "0A" to "NO DATA"))
        // ...lekin shina xatosi baribir noma'lum holat
        assertNull(readDtcs("A5", "03" to "BUS ERROR"))
        val codes = readDtcs("A3", "03" to "43013300000000", "07" to "NO DATA", "0A" to "NO DATA")!!
        assertTrue(codes.single().code == "P0133")
    }

    private suspend fun readMisfire(protocol: String, vararg replies: Pair<String, String>): MisfireResult {
        val service = ObdService(Elm327(adapter(protocol, replies.toMap())))
        service.initialize()
        return service.readMisfire()
    }

    @Test fun misfireCountsPerCylinder() = runTest {
        // A1 (jami) va A2–A5 (4 silindr); 2-silindr ko'p kadrli javob (ISO-TP, sarlavhasiz)
        val r = readMisfire(
            "A6",
            "06A0" to "46A0F8000000",
            "06A1" to "013\r0:46A10B24000F\r1:0000FFFFA10C24\r2:001B0000FFFF00",
            "06A2" to "013\r0:46A20B240000\r1:0000FFFFA20C24\r2:00000000FFFF00",
            "06A3" to "013\r0:46A30B24000E\r1:0000FFFFA30C24\r2:00190000FFFF00",
            "06A4" to "013\r0:46A40B240001\r1:0000FFFFA40C24\r2:00020000FFFF00",
            "06A5" to "NO DATA",
        )
        assertEquals(MisfireResult.Status.OK, r.status)
        assertEquals(
            listOf(CylinderMisfire(1, 0, 0), CylinderMisfire(2, 25, 14), CylinderMisfire(3, 2, 1)),
            r.cylinders,
        )
        assertEquals(CylinderMisfire(0, 27, 15), r.total)
        val report = MisfireAnalyzer.analyze(r)!!
        assertEquals(MisfireAnalyzer.Verdict.ONE_CYLINDER, report.verdict)
        assertEquals(2, report.worstCylinder)
    }

    @Test fun misfireNotAvailable() = runTest {
        // K-line: Mode 06 formati ishlab chiqaruvchiga bog'liq — so'rov yuborilmaydi
        assertEquals(MisfireResult.Status.NOT_CAN, readMisfire("A3").status)
        // Salbiy javob (7F 06 12) yoki jimlik — blok qo'llamaydi
        assertEquals(MisfireResult.Status.NOT_SUPPORTED, readMisfire("A6", "06A0" to "7F0612").status)
        assertEquals(MisfireResult.Status.NOT_SUPPORTED, readMisfire("A6", "06A0" to "NO DATA").status)
        // A0 oralig'ida troit MID'lari yo'q
        assertEquals(MisfireResult.Status.NOT_SUPPORTED, readMisfire("A6", "06A0" to "46A000000001").status)
        assertEquals(MisfireResult.Status.NO_ANSWER, readMisfire("A6", "06A0" to "CAN ERROR").status)
    }
}
