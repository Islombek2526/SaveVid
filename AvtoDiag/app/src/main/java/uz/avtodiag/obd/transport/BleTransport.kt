package uz.avtodiag.obd.transport

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.content.Context
import android.os.Build
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID

/**
 * Bluetooth LE ELM327 adapterlari (Vgate iCar Pro BLE, Veepeak BLE, OBDLink CX, klonlar).
 *
 * Adapterlar odatda UART-ga o'xshash servis beradi: bitta xarakteristika "notify"
 * (javoblar), boshqasi (yoki o'sha) "write" (buyruqlar). Ma'lum UUID'lar avval
 * tekshiriladi, topilmasa — mos xususiyatli istalgan xarakteristika olinadi.
 */
@SuppressLint("MissingPermission") // ruxsatlar UI qatlamida tekshiriladi
class BleTransport(
    private val context: Context,
    private val adapter: BluetoothAdapter,
    private val address: String,
) : ObdTransport {

    private val channel = newIncomingChannel()
    override val incoming get() = channel

    @Volatile
    private var connected = false
    override val isConnected get() = connected

    private var gatt: BluetoothGatt? = null
    private var writeChar: BluetoothGattCharacteristic? = null
    private var mtuPayload = 20
    private val writeMutex = Mutex()

    private var connectDeferred = CompletableDeferred<Unit>()
    private var servicesDeferred = CompletableDeferred<Unit>()
    private var descriptorDeferred = CompletableDeferred<Unit>()
    private var mtuDeferred = CompletableDeferred<Int>()
    @Volatile
    private var writeDeferred: CompletableDeferred<Unit>? = null

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                connectDeferred.complete(Unit)
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                connected = false
                val ex = TransportException("BLE disconnected (status=$status)")
                connectDeferred.completeExceptionally(ex)
                servicesDeferred.completeExceptionally(ex)
                writeDeferred?.completeExceptionally(ex)
                channel.close()
                runCatching { g.close() }
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) servicesDeferred.complete(Unit)
            else servicesDeferred.completeExceptionally(TransportException("Service discovery failed: $status"))
        }

        override fun onMtuChanged(g: BluetoothGatt, mtu: Int, status: Int) {
            mtuDeferred.complete(if (status == BluetoothGatt.GATT_SUCCESS) mtu else 23)
        }

        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) {
            descriptorDeferred.complete(Unit)
        }

        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
            writeDeferred?.complete(Unit)
        }

        // Android 13+
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) {
            channel.trySend(value.copyOf())
        }

        // Android 12 va pastroq
        @Deprecated("Deprecated in Java")
        @Suppress("DEPRECATION")
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                c.value?.let { channel.trySend(it.copyOf()) }
            }
        }
    }

    override suspend fun connect() {
        val device: BluetoothDevice = adapter.getRemoteDevice(address)
        val g = device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
            ?: throw TransportException("connectGatt returned null")
        gatt = g
        try {
            withTimeout(15_000) { connectDeferred.await() }
            // MTU kattaroq bo'lsa, uzun buyruqlar bitta paketda ketadi
            if (g.requestMtu(185)) {
                val mtu = withTimeoutOrNull(3_000) { mtuDeferred.await() } ?: 23
                mtuPayload = (mtu - 3).coerceIn(20, 180)
            }
            if (!g.discoverServices()) throw TransportException("discoverServices failed")
            withTimeout(10_000) { servicesDeferred.await() }
            setupCharacteristics(g)
            connected = true
        } catch (e: Exception) {
            runCatching { g.disconnect(); g.close() }
            gatt = null
            // Foydalanuvchi bekor qildi — xato emas; vaqt tugashi esa ulanish xatosi
            if (e is CancellationException && e !is TimeoutCancellationException) throw e
            throw if (e is TransportException) e else TransportException("BLE connection failed: ${e.message}", e)
        }
    }

    private suspend fun setupCharacteristics(g: BluetoothGatt) {
        val all = g.services.flatMap { it.characteristics }
        fun BluetoothGattCharacteristic.canNotify() =
            properties and (BluetoothGattCharacteristic.PROPERTY_NOTIFY or BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0
        fun BluetoothGattCharacteristic.canWrite() =
            properties and (BluetoothGattCharacteristic.PROPERTY_WRITE or BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0

        val known = KNOWN_PAIRS.firstNotNullOfOrNull { (svc, notifyId, writeId) ->
            val s = g.getService(svc) ?: return@firstNotNullOfOrNull null
            val n = s.getCharacteristic(notifyId)
            val w = s.getCharacteristic(writeId)
            if (n != null && w != null) n to w else null
        }
        val (notifyChar, wChar) = known ?: run {
            val candidates = all.filter { it.service.uuid !in STANDARD_SERVICES }
            val n = candidates.firstOrNull { it.canNotify() && it.canWrite() }
                ?: candidates.firstOrNull { it.canNotify() }
            val w = if (n != null && n.canWrite()) n
            else candidates.firstOrNull { it.canWrite() && it.service.uuid == n?.service?.uuid }
                ?: candidates.firstOrNull { it.canWrite() }
            if (n == null || w == null) throw TransportException("No UART-like BLE characteristic found")
            n to w
        }
        writeChar = wChar

        g.setCharacteristicNotification(notifyChar, true)
        val cccd = notifyChar.getDescriptor(CCCD_UUID)
        if (cccd != null) {
            val value = if (notifyChar.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0)
                BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            else BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
            descriptorDeferred = CompletableDeferred()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                g.writeDescriptor(cccd, value)
            } else {
                @Suppress("DEPRECATION")
                cccd.value = value
                @Suppress("DEPRECATION")
                g.writeDescriptor(cccd)
            }
            withTimeoutOrNull(3_000) { descriptorDeferred.await() }
        }
    }

    override suspend fun write(data: ByteArray) {
        val g = gatt ?: throw TransportException("Not connected")
        val c = writeChar ?: throw TransportException("Not connected")
        val noResponse = c.properties and BluetoothGattCharacteristic.PROPERTY_WRITE == 0
        val type = if (noResponse) BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
        else BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        writeMutex.withLock {
            data.toList().chunked(mtuPayload).forEach { chunkList ->
                val chunk = chunkList.toByteArray()
                val d = CompletableDeferred<Unit>()
                writeDeferred = d
                // Bluetooth steki band bo'lsa yozish rad etiladi — biroz kutib qayta urinamiz
                var ok = false
                for (attempt in 1..WRITE_ATTEMPTS) {
                    if (!connected) throw TransportException("BLE disconnected")
                    ok = writeChunk(g, c, chunk, type)
                    if (ok) break
                    delay(25L * attempt)
                }
                if (!ok) throw TransportException("BLE write failed")
                // NO_RESPONSE turida ham ko'p telefonlar callback chaqiradi; bo'lmasa qisqa pauza
                val acked = withTimeoutOrNull(if (noResponse) 150L else 2_000L) { d.await() } != null
                if (!acked) {
                    if (!noResponse) throw TransportException("BLE write timeout") else delay(10)
                }
            }
        }
    }

    private fun writeChunk(g: BluetoothGatt, c: BluetoothGattCharacteristic, chunk: ByteArray, type: Int): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            g.writeCharacteristic(c, chunk, type) == BluetoothStatusCodes.SUCCESS
        } else {
            @Suppress("DEPRECATION")
            c.writeType = type
            @Suppress("DEPRECATION")
            c.value = chunk
            @Suppress("DEPRECATION")
            g.writeCharacteristic(c)
        }

    override suspend fun close() {
        connected = false
        gatt?.let { runCatching { it.disconnect(); it.close() } }
        gatt = null
        channel.close()
    }

    companion object {
        private const val WRITE_ATTEMPTS = 5
        val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
        private fun u(s: String) = UUID.fromString("0000$s-0000-1000-8000-00805f9b34fb")

        /** (servis, notify, write) — mashhur ELM327 BLE adapterlari. */
        val KNOWN_PAIRS: List<Triple<UUID, UUID, UUID>> = listOf(
            Triple(u("fff0"), u("fff1"), u("fff2")), // ko'plab klonlar
            Triple(u("ffe0"), u("ffe1"), u("ffe1")), // HM-10 asosidagi klonlar
            Triple(u("18f0"), u("2af0"), u("2af1")), // Vgate iCar Pro
            Triple(
                UUID.fromString("e7810a71-73ae-499d-8c15-faa9aef0c3f2"),
                UUID.fromString("bef8d6c9-9c21-4c9e-b632-bd58c1009f9f"),
                UUID.fromString("bef8d6c9-9c21-4c9e-b632-bd58c1009f9f"),
            ), // Veepeak / OBDLink
        )

        /** Generic Access / Generic Attribute / Device Info / Battery — UART emas. */
        val STANDARD_SERVICES = setOf(u("1800"), u("1801"), u("180a"), u("180f"))
    }
}
