package uz.avtodiag.obd.ui.screens

import android.Manifest
import kotlinx.coroutines.flow.combine
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.TextButton
import androidx.compose.material3.Surface
import androidx.compose.material3.OutlinedCard
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.PaddingValues
import androidx.annotation.StringRes
import android.bluetooth.BluetoothDevice
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import uz.avtodiag.obd.R
import uz.avtodiag.obd.connection.ConnectionManager
import uz.avtodiag.obd.connection.ConnectionState
import uz.avtodiag.obd.data.settings.AppSettings
import uz.avtodiag.obd.data.settings.SettingsRepository
import uz.avtodiag.obd.transport.ConnectionTarget
import uz.avtodiag.obd.transport.ConnectionType
import javax.inject.Inject

/** [ble] — qurilmaga BLE orqali ulaniladi (aks holda oddiy Bluetooth SPP). */
data class BtDevice(val address: String, val name: String?, val likelyObd: Boolean, val ble: Boolean = false)

private val OBD_NAME_HINTS = listOf("OBD", "ELM", "V-LINK", "VLINK", "ICAR", "VGATE", "VEEPEAK", "KONNWEI", "CAN", "SCAN", "OBDII", "CARISTA", "LELINK")

private fun isLikelyObd(name: String?) = name != null && OBD_NAME_HINTS.any { name.uppercase().contains(it) }

/** Android 12+ uchun BLUETOOTH_SCAN/CONNECT, eskilar uchun joylashuv (BLE skan). */
fun requiredBluetoothPermissions(): Array<String> =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
    } else {
        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    }

fun hasBluetoothPermissions(context: Context) = requiredBluetoothPermissions().all {
    ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
}

@HiltViewModel
class ConnectViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val connection: ConnectionManager,
    private val settingsRepo: SettingsRepository,
) : ViewModel() {

    val state = connection.state
    val settings = settingsRepo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    /** Oxirgi ulanish turi — sozlamalar o'qilgach (null — hali o'qilmadi). Wi-Fi bo'lsa, Wi-Fi bo'limi tepada turadi. */
    val lastType: StateFlow<ConnectionType?> = settingsRepo.settings.map { it.connectionType }.take(1)
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val adapter: BluetoothAdapter? = context.getSystemService(BluetoothManager::class.java)?.adapter

    private val bonded = MutableStateFlow<List<BtDevice>>(emptyList())
    private val found = MutableStateFlow<List<BtDevice>>(emptyList())

    /** Juftlangan qurilmalar va BLE qidiruvida topilganlar — bitta ro'yxat, OBD adapterga o'xshaganlari tepada. */
    val devices: StateFlow<List<BtDevice>> = combine(bonded, found) { paired, scanned ->
        val known = paired.mapTo(HashSet()) { it.address }
        (paired + scanned.filter { it.address !in known })
            .sortedWith(compareByDescending<BtDevice> { it.likelyObd }.thenBy { it.name == null })
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _scanning = MutableStateFlow(false)
    val scanning = _scanning.asStateFlow()

    private var scanJob: Job? = null

    val bluetoothEnabled get() = adapter?.isEnabled == true
    val bluetoothAvailable get() = adapter != null

    @SuppressLint("MissingPermission")
    fun loadBonded() {
        val a = adapter ?: return
        if (!hasBluetoothPermissions(context)) return
        bonded.value = runCatching {
            a.bondedDevices.map {
                // Faqat BLE ishlaydigan juftlangan adapterga SPP orqali ulanib bo'lmaydi.
                BtDevice(it.address, it.name, isLikelyObd(it.name), ble = it.type == BluetoothDevice.DEVICE_TYPE_LE)
            }
        }.getOrDefault(emptyList())
    }

    private val scanCallback = object : ScanCallback() {
        @SuppressLint("MissingPermission")
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val name = result.scanRecord?.deviceName ?: runCatching { result.device.name }.getOrNull()
            val dev = BtDevice(result.device.address, name, isLikelyObd(name), ble = true)
            found.update { list -> if (list.any { it.address == dev.address }) list else list + dev }
        }
    }

    /** Juftlanganlarni qayta o'qiydi va BLE qidiruvini (12 s) boshlaydi. */
    fun refresh() {
        loadBonded()
        startBleScan()
    }

    @SuppressLint("MissingPermission")
    private fun startBleScan() {
        val scanner = adapter?.bluetoothLeScanner ?: return
        if (!hasBluetoothPermissions(context)) return
        stopBleScan()
        found.value = emptyList()
        _scanning.value = true
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
        runCatching { scanner.startScan(null, settings, scanCallback) }
            .onFailure { _scanning.value = false; return }
        scanJob = viewModelScope.launch {
            delay(12_000)
            stopBleScan()
        }
    }

    @SuppressLint("MissingPermission")
    fun stopBleScan() {
        if (_scanning.value) runCatching { adapter?.bluetoothLeScanner?.stopScan(scanCallback) }
        _scanning.value = false
        scanJob?.cancel()
    }

    fun connect(target: ConnectionTarget) {
        stopBleScan()
        viewModelScope.launch {
            settingsRepo.setConnectionType(
                when (target) {
                    is ConnectionTarget.BluetoothClassic -> ConnectionType.BLUETOOTH_CLASSIC
                    is ConnectionTarget.BluetoothLe -> ConnectionType.BLUETOOTH_LE
                    is ConnectionTarget.Wifi -> ConnectionType.WIFI
                },
            )
        }
        connection.connect(target)
    }

    fun connect(d: BtDevice) = connect(
        if (d.ble) ConnectionTarget.BluetoothLe(d.address, d.name) else ConnectionTarget.BluetoothClassic(d.address, d.name),
    )

    override fun onCleared() {
        stopBleScan()
    }
}

/**
 * Bitta ekran: Bluetooth adapterlar (juftlanganlar + BLE qidiruvi bitta ro'yxatda, turi belgida)
 * va alohida Wi-Fi bo'limi.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConnectScreen(onBack: () -> Unit, vm: ConnectViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val state by vm.state.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val lastType by vm.lastType.collectAsStateWithLifecycle()
    val devices by vm.devices.collectAsStateWithLifecycle()
    val scanning by vm.scanning.collectAsStateWithLifecycle()
    val last = lastType ?: return // sozlamalar o'qilmoqda (bir lahza)
    val wifiFirst = last == ConnectionType.WIFI

    var hasPerms by remember { mutableStateOf(hasBluetoothPermissions(context)) }
    var btOn by remember { mutableStateOf(vm.bluetoothEnabled) }
    var showUnnamed by rememberSaveable { mutableStateOf(false) }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        hasPerms = res.values.all { it }
    }
    val enableBt = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        btOn = vm.bluetoothEnabled
    }

    // Oxirgi marta Wi-Fi ishlatilgan bo'lsa, Bluetooth ruxsatini o'zimiz so'ramaymiz (tugma bor).
    LaunchedEffect(Unit) {
        if (!wifiFirst && vm.bluetoothAvailable && !hasPerms) permLauncher.launch(requiredBluetoothPermissions())
    }
    LaunchedEffect(hasPerms, btOn) {
        if (hasPerms && btOn) vm.refresh()
    }
    // Telefonning Bluetooth sozlamalaridan (juftlashdan) qaytganda ro'yxatni yangilash
    LifecycleResumeEffect(Unit) {
        hasPerms = hasBluetoothPermissions(context)
        btOn = vm.bluetoothEnabled
        vm.loadBonded()
        onPauseOrDispose { }
    }

    // Muvaffaqiyatli ulanishdan keyin orqaga qaytish
    LaunchedEffect(state) { if (state is ConnectionState.Connected) onBack() }

    val (named, unnamed) = devices.partition { !(it.ble && it.name == null) }
    val wifiSection: LazyListScope.() -> Unit = {
        item(key = "wifi") {
            WifiCard(settings) { host, port -> vm.connect(ConnectionTarget.Wifi(host, port)) }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.connect_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) }
                },
            )
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = 24.dp)) {
            item(key = "status") { StatusLine(state) }
            if (wifiFirst) wifiSection()

            item(key = "bt_title") { SectionTitle(Icons.Default.Bluetooth, R.string.conn_bt_title) }
            when {
                !vm.bluetoothAvailable -> item(key = "bt_msg") { Message(stringResource(R.string.bt_not_available)) }
                !hasPerms -> item(key = "bt_msg") {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Text(stringResource(R.string.perm_bt_rationale))
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = { permLauncher.launch(requiredBluetoothPermissions()) }) {
                            Text(stringResource(R.string.action_grant))
                        }
                    }
                }
                !btOn -> item(key = "bt_msg") {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Text(stringResource(R.string.err_bluetooth_off))
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = { enableBt.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) }) {
                            Text(stringResource(R.string.action_enable_bt))
                        }
                    }
                }
                else -> {
                    item(key = "bt_hint") {
                        BtHeader(
                            scanning = scanning,
                            onScan = vm::refresh,
                            onOpenSettings = { context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) },
                        )
                    }
                    if (named.isEmpty() && !scanning) item(key = "bt_empty") { Message(stringResource(R.string.no_paired_devices)) }
                    items(named, key = { it.address }) { d -> DeviceItem(d) { vm.connect(d) } }
                    if (unnamed.isNotEmpty()) {
                        item(key = "unnamed") {
                            TextButton(onClick = { showUnnamed = !showUnnamed }, modifier = Modifier.padding(horizontal = 8.dp)) {
                                Text(stringResource(R.string.conn_unnamed, unnamed.size))
                                Icon(if (showUnnamed) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null)
                            }
                        }
                        if (showUnnamed) items(unnamed, key = { it.address }) { d -> DeviceItem(d) { vm.connect(d) } }
                    }
                }
            }

            if (!wifiFirst) wifiSection()
        }
    }
}

@Composable
private fun StatusLine(state: ConnectionState) {
    when (state) {
        is ConnectionState.Connecting, is ConnectionState.Initializing -> Row(
            Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            Text(
                if (state is ConnectionState.Initializing) stringResource(R.string.state_initializing)
                else stringResource(R.string.state_connecting, (state as ConnectionState.Connecting).target.displayName),
                Modifier.padding(start = 12.dp),
            )
        }
        is ConnectionState.Failed -> Text(
            stringResource(errorText(state.error)),
            Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error,
        )
        else -> Unit
    }
}

@Composable
private fun SectionTitle(icon: ImageVector, @StringRes title: Int) {
    Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Text(stringResource(title), Modifier.padding(start = 8.dp), style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun BtHeader(scanning: Boolean, onScan: () -> Unit, onOpenSettings: () -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.bt_classic_hint), style = MaterialTheme.typography.bodySmall)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (scanning) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                Text(stringResource(R.string.ble_scanning), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
            } else {
                OutlinedButton(onClick = onScan) { Text(stringResource(R.string.action_scan)) }
                Spacer(Modifier.weight(1f))
            }
            TextButton(onClick = onOpenSettings) { Text(stringResource(R.string.action_open_bt_settings)) }
        }
    }
}

@Composable
private fun Message(text: String) {
    Text(text, Modifier.padding(16.dp))
}

@Composable
private fun DeviceItem(d: BtDevice, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(d.name ?: stringResource(R.string.unknown_device)) },
        supportingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TypeBadge(stringResource(if (d.ble) R.string.conn_ble else R.string.conn_bt_classic))
                Text(d.address, Modifier.padding(start = 8.dp))
            }
        },
        leadingContent = { Icon(Icons.Default.Bluetooth, null) },
        trailingContent = { if (d.likelyObd) Icon(Icons.Default.Star, stringResource(R.string.likely_obd), tint = MaterialTheme.colorScheme.tertiary) },
        modifier = Modifier.clickable(onClick = onClick),
    )
    HorizontalDivider()
}

@Composable
private fun TypeBadge(text: String) {
    Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.small) {
        Text(
            text, Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSecondaryContainer,
        )
    }
}

@Composable
private fun WifiCard(settings: AppSettings, onConnect: (String, Int) -> Unit) {
    var host by rememberSaveable(settings.wifiHost) { mutableStateOf(settings.wifiHost) }
    var port by rememberSaveable(settings.wifiPort) { mutableStateOf(settings.wifiPort.toString()) }
    Column {
        SectionTitle(Icons.Default.Wifi, R.string.conn_wifi_title)
        OutlinedCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.wifi_hint), style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        host, { host = it.trim() }, label = { Text(stringResource(R.string.wifi_host)) },
                        singleLine = true, modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    )
                    OutlinedTextField(
                        port, { port = it.filter(Char::isDigit).take(5) }, label = { Text(stringResource(R.string.wifi_port)) },
                        singleLine = true, modifier = Modifier.width(110.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                }
                val portNum = port.toIntOrNull()
                Button(
                    onClick = { onConnect(host, portNum ?: 35000) },
                    enabled = host.isNotBlank() && portNum != null && portNum in 1..65535,
                ) { Text(stringResource(R.string.action_connect)) }
            }
        }
    }
}
