package uz.avtodiag.obd

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.avtodiag.obd.elm.Elm327
import uz.avtodiag.obd.elm.ElmResponse
import uz.avtodiag.obd.transport.ObdTransport

/**
 * Javob vaqtida kelmasa yoki buyruq bekor qilinsa, kechikkan javob keyingi buyruq javobiga
 * aralashib ketmasligini tekshiradi.
 */
class Elm327Test {

    /** Soddalashtirilgan ELM327: javobni kechiktirib beradi; band paytida kelgan har qanday bayt — "STOPPED". */
    private class FakeElm(private val scope: CoroutineScope) : ObdTransport {
        private val ch = Channel<ByteArray>(Channel.UNLIMITED)
        override val incoming: ReceiveChannel<ByteArray> = ch
        override val isConnected = true
        val written = mutableListOf<String>()
        /** buyruq -> (kechikish ms, javob ">"siz) */
        var replies: Map<String, Pair<Long, String>> = emptyMap()
        private var busy: Job? = null

        override suspend fun connect() {}
        override suspend fun close() { ch.close() }

        override suspend fun write(data: ByteArray) {
            val s = String(data, Charsets.US_ASCII)
            written += s
            val running = busy
            if (running != null && running.isActive) {
                running.cancel()
                ch.trySend("STOPPED\r\r>".toByteArray())
                return
            }
            val cmd = s.trim()
            if (cmd.isEmpty()) return // bo'sh adapter bo'sh joyni e'tiborsiz qoldiradi
            val (wait, reply) = replies[cmd] ?: (0L to "?")
            busy = scope.launch {
                delay(wait)
                ch.trySend("$reply\r\r>".toByteArray())
            }
        }
    }

    private val replies = mapOf(
        "0100" to (3_000L to "41 00 BE 3E B8 11"),
        "ATRV" to (10L to "12.6V"),
    )

    @Test fun timeoutDoesNotShiftNextAnswer() = runTest {
        val fake = FakeElm(this).also { it.replies = replies }
        val elm = Elm327(fake)
        assertTrue(elm.send("0100", timeoutMs = 1_000) is ElmResponse.Timeout)
        val r = elm.send("ATRV")
        assertEquals("12.6V", (r as ElmResponse.Text).text)
        // ELM327 bo'sh CR olsa oxirgi buyruqni takrorlaydi — tiklash uchun CR yuborilmasligi kerak
        assertFalse(fake.written.any { it == "\r" })
    }

    @Test fun cancelledCommandIsResynced() = runTest {
        val fake = FakeElm(this).also { it.replies = replies }
        val elm = Elm327(fake)
        val job = launch { elm.send("0100") }
        advanceTimeBy(500)
        job.cancel()
        job.join()
        val r = elm.send("ATRV")
        assertEquals("12.6V", (r as ElmResponse.Text).text)
    }

    @Test fun lateAnswerAlreadyArrivedIsDiscarded() = runTest {
        val fake = FakeElm(this).also { it.replies = replies }
        val elm = Elm327(fake)
        val job = launch { elm.send("0100") }
        advanceTimeBy(500)
        job.cancel()
        job.join()
        advanceTimeBy(5_000) // kechikkan "41 00 ..." javobi kanalga tushdi
        val r = elm.send("ATRV")
        assertEquals("12.6V", (r as ElmResponse.Text).text)
    }
}
