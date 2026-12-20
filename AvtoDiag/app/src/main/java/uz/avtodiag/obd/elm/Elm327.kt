package uz.avtodiag.obd.elm

import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.ClosedReceiveChannelException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import uz.avtodiag.obd.transport.ObdTransport
import uz.avtodiag.obd.transport.TransportException

/**
 * ELM327 buyruqlarini ketma-ket bajaruvchi.
 *
 * Qoidalar:
 *  - bir vaqtda faqat bitta buyruq (Mutex) — aks holda adapter "STOPPED" qaytaradi;
 *  - javob ">" (prompt) belgisi kelguncha yig'iladi;
 *  - yuborishdan oldin eski, o'qilmagan ma'lumot tashlab yuboriladi;
 *  - oldingi buyruq javobi kutilmay qolgan bo'lsa (vaqt tugadi yoki bekor qilindi),
 *    avval adapter to'xtatilib, uning ">" belgisi kutiladi — kechikkan javob keyingi
 *    buyruq javobiga aralashib ketmasligi uchun.
 */
class Elm327(
    private val transport: ObdTransport,
    private val logger: (direction: Char, text: String) -> Unit = { _, _ -> },
) {
    private val mutex = Mutex()

    /** Oxirgi buyruqning ">" belgisi hali kelmagan (javob o'qilmay qoldi). */
    private var promptPending = false

    val isConnected get() = transport.isConnected

    suspend fun send(command: String, timeoutMs: Long = DEFAULT_TIMEOUT): ElmResponse = mutex.withLock {
        sendLocked(command, timeoutMs)
    }

    /** Bir nechta buyruqni boshqa buyruqlar aralashmasdan bajarish. */
    suspend fun <T> exclusive(block: suspend Exclusive.() -> T): T = mutex.withLock {
        block(Exclusive())
    }

    inner class Exclusive {
        suspend fun send(command: String, timeoutMs: Long = DEFAULT_TIMEOUT) = sendLocked(command, timeoutMs)
    }

    private fun drain() {
        while (transport.incoming.tryReceive().isSuccess) { /* eski qoldiqni tashlaymiz */ }
    }

    /**
     * Adapterni "tinch" holatga qaytarish. Bo'sh joy belgisi band adapterni to'xtatadi
     * ("STOPPED" va ">"), bo'sh adapter esa uni keyingi buyruq bilan birga e'tiborsiz qoldiradi.
     * CR yuborilmaydi: ELM327 bo'sh CR olganda oxirgi buyruqni takrorlaydi.
     */
    private suspend fun resync() {
        logger('!', "Resync")
        runCatching { transport.write(" ".toByteArray(Charsets.US_ASCII)) }
        val sb = StringBuilder()
        withTimeoutOrNull(RESYNC_TIMEOUT) {
            while (sb.indexOf(">") < 0) {
                val chunk = transport.incoming.receiveCatching().getOrNull() ?: break
                sb.append(String(chunk, Charsets.ISO_8859_1))
            }
        }
        promptPending = false
    }

    private suspend fun sendLocked(command: String, timeoutMs: Long): ElmResponse {
        if (promptPending) resync()
        drain()

        logger('>', command)
        promptPending = true
        transport.write((command + "\r").toByteArray(Charsets.US_ASCII))

        val sb = StringBuilder()
        return try {
            withTimeout(timeoutMs) {
                while (true) {
                    val chunk = transport.incoming.receive()
                    sb.append(String(chunk, Charsets.ISO_8859_1))
                    if (sb.indexOf(">") >= 0) break
                }
            }
            promptPending = false
            val raw = sb.substring(0, sb.indexOf(">"))
            logger('<', raw.trim())
            ElmResponseParser.parse(raw, command)
        } catch (_: TimeoutCancellationException) {
            logger('!', "TIMEOUT: ${sb.toString().trim()}")
            // Adapter hali band bo'lishi mumkin — to'xtatib, ">" ni kutamiz
            resync()
            ElmResponse.Timeout(sb.toString())
        } catch (e: ClosedReceiveChannelException) {
            throw TransportException("Connection lost", e)
        }
    }

    companion object {
        const val DEFAULT_TIMEOUT = 5_000L
        const val SEARCH_TIMEOUT = 15_000L
        private const val RESYNC_TIMEOUT = 1_500L
    }
}
