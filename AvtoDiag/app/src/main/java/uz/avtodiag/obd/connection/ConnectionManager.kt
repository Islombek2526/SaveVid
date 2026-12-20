package uz.avtodiag.obd.connection

import android.bluetooth.BluetoothManager
import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import uz.avtodiag.obd.data.settings.SettingsRepository
import uz.avtodiag.obd.elm.Elm327
import uz.avtodiag.obd.modules.ModuleScanner
import uz.avtodiag.obd.obd.AdapterInfo
import uz.avtodiag.obd.obd.ObdException
import uz.avtodiag.obd.obd.ObdService
import uz.avtodiag.obd.transport.BleTransport
import uz.avtodiag.obd.transport.BluetoothClassicTransport
import uz.avtodiag.obd.transport.ConnectionTarget
import uz.avtodiag.obd.transport.ObdTransport
import uz.avtodiag.obd.transport.TransportException
import uz.avtodiag.obd.transport.WifiTransport
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

sealed interface ConnectionState {
    data object Disconnected : ConnectionState
    data class Connecting(val target: ConnectionTarget) : ConnectionState
    data class Initializing(val target: ConnectionTarget) : ConnectionState
    data class Connected(val target: ConnectionTarget, val info: AdapterInfo) : ConnectionState
    data class Failed(val target: ConnectionTarget?, val error: ConnectionError, val details: String?) : ConnectionState
}

enum class ConnectionError { BLUETOOTH_OFF, CONNECT_FAILED, ADAPTER_SILENT, NO_VEHICLE, CONNECTION_LOST }

/**
 * Ilova bo'ylab yagona adapter ulanishi.
 * ViewModel'lar [obd] va [modules] orqali buyruq yuboradi.
 */
@Singleton
class ConnectionManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
    private val vehicles: uz.avtodiag.obd.data.VehicleSession,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()

    private val _state = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val state: StateFlow<ConnectionState> = _state.asStateFlow()

    private val _log = MutableStateFlow<List<String>>(emptyList())
    /** Terminal / jurnal: oxirgi [LOG_LINES] qator (to'liq tekshiruv ham sig'adi — ulashish uchun). */
    val log: StateFlow<List<String>> = _log.asStateFlow()

    private var transport: ObdTransport? = null
    var obd: ObdService? = null
        private set
    var modules: ModuleScanner? = null
        private set

    private companion object {
        const val AUTO_ATTEMPTS = 3
        const val AUTO_RETRY_MS = 5_000L
        const val LOG_LINES = 3_000
    }

    private val timeFmt = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

    private fun appendLog(direction: Char, text: String) {
        val line = "${timeFmt.format(Date())} $direction ${text.replace("\r", " ").replace("\n", " | ")}"
        _log.update { (it + line).takeLast(LOG_LINES) }
    }

    fun clearLog() = _log.update { emptyList() }

    fun connect(target: ConnectionTarget) {
        scope.launch { connectNow(target) }
    }

    /**
     * Sozlamalarda yoqilgan bo'lsa — oxirgi adapterga avtomatik ulanish (bir necha urinish).
     * Adapter razyomda doim qolib, ilova ochilganda o'zi ulanadi.
     */
    fun autoConnectIfEnabled() {
        scope.launch {
            val s = settings.current()
            if (!s.autoConnect) return@launch
            val target = lastTarget(s) ?: return@launch
            if (target !is ConnectionTarget.Wifi && !hasBluetoothPermission()) return@launch
            repeat(AUTO_ATTEMPTS) { attempt ->
                val st = _state.value
                if (st is ConnectionState.Connected || st is ConnectionState.Connecting || st is ConnectionState.Initializing) return@launch
                if (attempt > 0) kotlinx.coroutines.delay(AUTO_RETRY_MS)
                if (_state.value is ConnectionState.Connected) return@launch
                appendLog('*', "Auto-connect attempt ${attempt + 1}")
                connectNow(target)
                if (_state.value is ConnectionState.Connected) return@launch
            }
        }
    }

    private fun lastTarget(s: uz.avtodiag.obd.data.settings.AppSettings): ConnectionTarget? = when (s.connectionType) {
        uz.avtodiag.obd.transport.ConnectionType.BLUETOOTH_CLASSIC -> s.lastDeviceAddress?.let { ConnectionTarget.BluetoothClassic(it, s.lastDeviceName) }
        uz.avtodiag.obd.transport.ConnectionType.BLUETOOTH_LE -> s.lastDeviceAddress?.let { ConnectionTarget.BluetoothLe(it, s.lastDeviceName) }
        uz.avtodiag.obd.transport.ConnectionType.WIFI -> ConnectionTarget.Wifi(s.wifiHost, s.wifiPort)
    }

    private fun hasBluetoothPermission(): Boolean =
        android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S ||
            androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.BLUETOOTH_CONNECT) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED

    private suspend fun connectNow(target: ConnectionTarget) = lock.withLock {
        closeCurrent()
        _state.value = ConnectionState.Connecting(target)
        appendLog('*', "Connecting to ${target.displayName}")

        val t: ObdTransport = try {
            createTransport(target)
        } catch (e: TransportException) {
            _state.value = ConnectionState.Failed(target, ConnectionError.BLUETOOTH_OFF, e.message)
            return@withLock
        }
        try {
            t.connect()
        } catch (e: Exception) {
            appendLog('!', "Connect failed: ${e.message}")
            _state.value = ConnectionState.Failed(target, ConnectionError.CONNECT_FAILED, e.message)
            runCatching { t.close() }
            return@withLock
        }
        transport = t
        _state.value = ConnectionState.Initializing(target)

        val elm = Elm327(t, ::appendLog)
        val service = ObdService(elm)
        try {
            val info = service.initialize()
            obd = service
            modules = ModuleScanner(elm)
            _state.value = ConnectionState.Connected(target, info)
            appendLog('*', "Connected: ${info.elmVersion}, protocol ${info.protocolName} (${info.protocolNumber})")
            when (target) {
                is ConnectionTarget.BluetoothClassic -> {
                    settings.setLastDevice(target.address, target.name)
                    settings.setConnectionType(uz.avtodiag.obd.transport.ConnectionType.BLUETOOTH_CLASSIC)
                }
                is ConnectionTarget.BluetoothLe -> {
                    settings.setLastDevice(target.address, target.name)
                    settings.setConnectionType(uz.avtodiag.obd.transport.ConnectionType.BLUETOOTH_LE)
                }
                is ConnectionTarget.Wifi -> {
                    settings.setWifi(target.host, target.port)
                    settings.setConnectionType(uz.avtodiag.obd.transport.ConnectionType.WIFI)
                }
            }
            watchDisconnect(t, target)
            // Qaysi mashina ekanini aniqlash (VIN bo'yicha) — tarix guruhlari uchun
            scope.launch { vehicles.onConnected(runCatching { service.readVin() }.getOrNull()) }
        } catch (e: ObdException) {
            val err = when (e.reason) {
                ObdException.Reason.UNABLE_TO_CONNECT -> ConnectionError.NO_VEHICLE
                else -> ConnectionError.ADAPTER_SILENT
            }
            _state.value = ConnectionState.Failed(target, err, e.message)
            closeCurrent()
        } catch (e: Exception) {
            _state.value = ConnectionState.Failed(target, ConnectionError.CONNECTION_LOST, e.message)
            closeCurrent()
        }
    }

    private fun watchDisconnect(t: ObdTransport, target: ConnectionTarget) {
        scope.launch {
            // kanal yopilishini kuzatamiz (o'qilgan ma'lumotga tegmasdan)
            while (t.isConnected) kotlinx.coroutines.delay(1_000)
            if (transport === t) {
                appendLog('!', "Connection lost")
                _state.value = ConnectionState.Failed(target, ConnectionError.CONNECTION_LOST, null)
                lock.withLock { closeCurrent() }
                // Dvigatel qayta o't oldirilganda adapter qisqa uzilishi mumkin — qayta ulanib ko'ramiz
                autoConnectIfEnabled()
            }
        }
    }

    private fun createTransport(target: ConnectionTarget): ObdTransport {
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
        return when (target) {
            is ConnectionTarget.BluetoothClassic -> {
                if (adapter == null || !adapter.isEnabled) throw TransportException("Bluetooth is off")
                BluetoothClassicTransport(adapter, target.address)
            }
            is ConnectionTarget.BluetoothLe -> {
                if (adapter == null || !adapter.isEnabled) throw TransportException("Bluetooth is off")
                BleTransport(context, adapter, target.address)
            }
            is ConnectionTarget.Wifi -> WifiTransport(context, target.host, target.port)
        }
    }

    fun disconnect() {
        scope.launch {
            lock.withLock {
                closeCurrent()
                vehicles.onDisconnected()
                _state.value = ConnectionState.Disconnected
                appendLog('*', "Disconnected")
            }
        }
    }

    private suspend fun closeCurrent() {
        val t = transport
        transport = null
        obd = null
        modules = null
        t?.let { runCatching { it.close() } }
    }

    /** Ulanish yo'qolganda chaqiriladi (masalan, buyruq paytida TransportException). */
    fun reportLost(e: Throwable) {
        val target = (state.value as? ConnectionState.Connected)?.target
        appendLog('!', "Error: ${e.message}")
        _state.value = ConnectionState.Failed(target, ConnectionError.CONNECTION_LOST, e.message)
        scope.launch {
            lock.withLock { closeCurrent() }
            autoConnectIfEnabled()
        }
    }
}
