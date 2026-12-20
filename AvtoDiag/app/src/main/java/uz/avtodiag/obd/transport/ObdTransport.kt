package uz.avtodiag.obd.transport

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel

/**
 * Adapter bilan past darajadagi aloqa (bayt oqimi).
 * Har bir realizatsiya kelgan baytlarni [incoming] kanaliga yozadi.
 */
interface ObdTransport {
    /** Kelgan ma'lumot bo'laklari. Ulanish uzilganda kanal yopiladi. */
    val incoming: ReceiveChannel<ByteArray>
    val isConnected: Boolean
    suspend fun connect()
    suspend fun write(data: ByteArray)
    suspend fun close()
}

/** Ulanish maqsadi (qaysi adapterga va qanday ulanish). */
sealed interface ConnectionTarget {
    val displayName: String

    data class BluetoothClassic(val address: String, val name: String?) : ConnectionTarget {
        override val displayName get() = name ?: address
    }

    data class BluetoothLe(val address: String, val name: String?) : ConnectionTarget {
        override val displayName get() = name ?: address
    }

    data class Wifi(val host: String, val port: Int) : ConnectionTarget {
        override val displayName get() = "$host:$port"
    }
}

enum class ConnectionType { BLUETOOTH_CLASSIC, BLUETOOTH_LE, WIFI }

class TransportException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** Yordamchi: o'qilgan baytlar uchun cheksiz bufer kanal. */
internal fun newIncomingChannel() = Channel<ByteArray>(Channel.UNLIMITED)
