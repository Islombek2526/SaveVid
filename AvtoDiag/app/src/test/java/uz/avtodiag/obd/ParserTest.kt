package uz.avtodiag.obd

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.avtodiag.obd.elm.ElmResponse
import uz.avtodiag.obd.elm.ElmResponseParser
import uz.avtodiag.obd.obd.DtcDecoder
import uz.avtodiag.obd.obd.DtcKind
import uz.avtodiag.obd.obd.IsoTpAssembler
import uz.avtodiag.obd.obd.ObdMessageAssembler
import uz.avtodiag.obd.obd.ObdPids
import uz.avtodiag.obd.obd.hexToBytes
import uz.avtodiag.obd.obd.toHex

class ParserTest {

    @Test fun `searching then data`() {
        val r = ElmResponseParser.parse("SEARCHING...\r41 00 BE 3F A8 13\r\r", "0100")
        assertTrue(r is ElmResponse.Data)
        assertEquals(listOf("4100BE3FA813"), (r as ElmResponse.Data).lines)
    }

    @Test fun `status words`() {
        assertTrue(ElmResponseParser.parse("NO DATA\r", "0105") is ElmResponse.NoData)
        assertTrue(ElmResponseParser.parse("SEARCHING...\rUNABLE TO CONNECT\r", "0100") is ElmResponse.UnableToConnect)
        assertTrue(ElmResponseParser.parse("STOPPED\r", "010C") is ElmResponse.Stopped)
        assertTrue(ElmResponseParser.parse("?\r", "ATXYZ") is ElmResponse.Unknown)
        assertTrue(ElmResponseParser.parse("CAN ERROR\r", "0100") is ElmResponse.BusError)
        assertTrue(ElmResponseParser.parse("BUFFER FULL\r", "0100") is ElmResponse.BusError)
    }

    @Test fun `echo removed and AT text`() {
        val r = ElmResponseParser.parse("ATZ\r\r\rELM327 v1.5\r", "ATZ")
        assertEquals("ELM327 v1.5".uppercase(), (r as ElmResponse.Text).text)
        val dpn = ElmResponseParser.parse("A6\r", "ATDPN")
        assertEquals("A6", (dpn as ElmResponse.Text).text)
    }

    @Test fun `can multi frame vin`() {
        val lines = listOf("014", "0:490201314731", "1:4A433534343452", "2:37323532333637")
        val msgs = ObdMessageAssembler.assemble(lines)
        assertEquals(1, msgs.size)
        assertEquals(20, msgs[0].size)
        val vin = String(msgs[0].copyOfRange(3, 20), Charsets.US_ASCII)
        assertEquals("1G1JC5444R7252367", vin)
    }

    @Test fun `dtc decode`() {
        assertEquals("P0301", DtcDecoder.decode(0x03, 0x01))
        assertEquals("C0035", DtcDecoder.decode(0x40, 0x35))
        assertEquals("B1000", DtcDecoder.decode(0x90, 0x00))
        assertEquals("U0100", DtcDecoder.decode(0xC1, 0x00))
        assertEquals(null, DtcDecoder.decode(0, 0))
    }

    @Test fun `mode 03 can and kline`() {
        val can = ObdMessageAssembler.assemble(listOf("43020301 0171"))
        val d1 = DtcDecoder.parseObdDtcs(can, 0x43, true, DtcKind.STORED).map { it.code }
        assertEquals(listOf("P0301", "P0171"), d1)
        val kline = ObdMessageAssembler.assemble(listOf("430301017100000"+"0"))
        val d2 = DtcDecoder.parseObdDtcs(kline, 0x43, false, DtcKind.STORED).map { it.code }
        assertEquals(listOf("P0301", "P0171"), d2)
    }

    @Test fun `pid formulas`() {
        val rpm = ObdPids.BY_PID[0x0C]!!
        assertEquals(1726.0f, ObdPids.decode(rpm, "410C1AF8".hexToBytes(), 2)!!, 0.01f)
        val ect = ObdPids.BY_PID[0x05]!!
        assertEquals(90f, ObdPids.decode(ect, "410582".hexToBytes(), 2)!!, 0.01f)
        val sup = ObdPids.parseSupported(0, "4100BE3FA813".hexToBytes(), 2)
        assertTrue(0x0C in sup && 0x0D in sup && 0x20 in sup && 0x02 !in sup)
    }

    @Test fun `iso-tp with headers uds`() {
        val lines = listOf("64310 0B 59 02 FF 40 35 00 2F 01".replace(" ", ""), "643 21 05 00 08 C1 00 00".replace(" ", ""))
        val msgs = IsoTpAssembler.assemble(lines)
        assertEquals(1, msgs.size)
        assertEquals("643", msgs[0].header)
        assertEquals("59 02 FF 40 35 00 2F 01 05 00 08", msgs[0].data.toHex())
        val dtcs = DtcDecoder.parseUds(msgs[0].data, "ABS")
        assertEquals(listOf("C0035-00", "P0105-00"), dtcs.map { it.code })
    }

    @Test fun `gmlan uudt frame`() {
        val frames = IsoTpAssembler.rawFrames(listOf("5438140355A0000"+"00"))
        val dtc = DtcDecoder.parseGmlanFrame(frames[0].data, "ABS")!!
        assertEquals("C0035-5A", dtc.code)
    }
}
