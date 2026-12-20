package uz.avtodiag.obd.transport

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket

/**
 * Wi-Fi ELM327 (TCP, odatda 192.168.0.10:35000).
 *
 * Muhim: adapter Wi-Fi tarmog'ida internet yo'q, shuning uchun Android trafikni
 * mobil internetga yo'naltirishi mumkin. Soketni aynan Wi-Fi tarmog'iga bog'laymiz.
 */
class WifiTransport(
    private val context: Context,
    private val host: String,
    private val port: Int,
    private val connectTimeoutMs: Int = 7000,
) : StreamTransport() {

    private var socket: Socket? = null

    override suspend fun open(): Pair<InputStream, OutputStream> {
        val s = createWifiBoundSocket() ?: Socket()
        try {
            s.tcpNoDelay = true
            s.connect(InetSocketAddress(host, port), connectTimeoutMs)
        } catch (e: Exception) {
            runCatching { s.close() }
            throw TransportException("Wi-Fi connection failed ($host:$port): ${e.message}", e)
        }
        socket = s
        return s.getInputStream() to s.getOutputStream()
    }

    @Suppress("DEPRECATION")
    private fun createWifiBoundSocket(): Socket? = runCatching {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val wifi = cm.allNetworks.firstOrNull { n ->
            cm.getNetworkCapabilities(n)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        }
        wifi?.socketFactory?.createSocket()
    }.getOrNull()

    override fun closeUnderlying() {
        socket?.close()
        socket = null
    }

    companion object {
        const val DEFAULT_HOST = "192.168.0.10"
        const val DEFAULT_PORT = 35000
    }
}
