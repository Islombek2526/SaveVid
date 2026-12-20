package uz.avtodiag.obd.transport

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothSocket
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

/**
 * Bluetooth Classic (SPP / RFCOMM) orqali ELM327 ga ulanish.
 * Arzon klon adapterlar uchun 3 ta usul ketma-ket sinab ko'riladi.
 */
@SuppressLint("MissingPermission") // ruxsatlar UI qatlamida tekshiriladi
class BluetoothClassicTransport(
    private val adapter: BluetoothAdapter,
    private val address: String,
) : StreamTransport() {

    private var socket: BluetoothSocket? = null

    override suspend fun open(): Pair<InputStream, OutputStream> {
        val device = adapter.getRemoteDevice(address)
        runCatching { adapter.cancelDiscovery() } // discovery ulanishni sekinlashtiradi

        val attempts: List<() -> BluetoothSocket> = listOf(
            { device.createRfcommSocketToServiceRecord(SPP_UUID) },
            { device.createInsecureRfcommSocketToServiceRecord(SPP_UUID) },
            {
                // Ba'zi klonlarda SDP yozuvi yo'q — 1-kanalga to'g'ridan-to'g'ri ulanamiz
                val m = device.javaClass.getMethod("createRfcommSocket", Int::class.javaPrimitiveType)
                m.invoke(device, 1) as BluetoothSocket
            },
        )
        var last: Exception? = null
        for (create in attempts) {
            val s = try { create() } catch (e: Exception) { last = e; continue }
            try {
                s.connect()
                socket = s
                return s.inputStream to s.outputStream
            } catch (e: IOException) {
                last = e
                runCatching { s.close() }
            }
        }
        throw TransportException("Bluetooth connection failed: ${last?.message}", last)
    }

    override fun closeUnderlying() {
        socket?.close()
        socket = null
    }

    companion object {
        val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    }
}
