package uz.avtodiag.obd.transport

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/**
 * InputStream/OutputStream asosidagi transportlar uchun umumiy baza
 * (Bluetooth Classic RFCOMM va Wi-Fi TCP).
 */
abstract class StreamTransport : ObdTransport {
    private val channel = newIncomingChannel()
    override val incoming get() = channel

    private var scope: CoroutineScope? = null
    private var readerJob: Job? = null
    private var output: OutputStream? = null

    @Volatile
    private var connected = false
    override val isConnected get() = connected

    /** Ochilgan oqimlar juftligi. */
    protected abstract suspend fun open(): Pair<InputStream, OutputStream>
    protected abstract fun closeUnderlying()

    override suspend fun connect() {
        val (input, out) = withContext(Dispatchers.IO) { open() }
        output = out
        connected = true
        val s = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope = s
        readerJob = s.launch {
            val buf = ByteArray(1024)
            try {
                while (isActive) {
                    val n = input.read(buf)
                    if (n < 0) break
                    if (n > 0) channel.trySend(buf.copyOf(n))
                }
            } catch (_: IOException) {
                // ulanish uzildi
            } finally {
                connected = false
                channel.close()
            }
        }
    }

    override suspend fun write(data: ByteArray) {
        val out = output ?: throw TransportException("Not connected")
        withContext(Dispatchers.IO) {
            try {
                out.write(data)
                out.flush()
            } catch (e: IOException) {
                connected = false
                throw TransportException("Write failed", e)
            }
        }
    }

    override suspend fun close() {
        connected = false
        withContext(Dispatchers.IO) { runCatching { closeUnderlying() } }
        readerJob?.cancel()
        scope?.cancel()
        channel.close()
    }
}
