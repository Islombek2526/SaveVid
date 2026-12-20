package uz.avtodiag.obd.ui.screens

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Engineering
import androidx.compose.material.icons.filled.Troubleshoot
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.ui.graphics.Color
import uz.avtodiag.obd.ui.components.Units
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.PlaylistAddCheck
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import uz.avtodiag.obd.R
import androidx.compose.material.icons.filled.LocalFireDepartment
import uz.avtodiag.obd.ui.theme.WarningColor
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.SharingStarted
import androidx.compose.material.icons.filled.Build
import uz.avtodiag.obd.connection.ConnectionError
import uz.avtodiag.obd.connection.ConnectionManager
import uz.avtodiag.obd.connection.ConnectionState
import uz.avtodiag.obd.obd.MonitorStatus
import uz.avtodiag.obd.ui.ObdViewModel
import uz.avtodiag.obd.ui.Routes
import uz.avtodiag.obd.ui.components.InfoRow
import uz.avtodiag.obd.ui.theme.OkColor
import javax.inject.Inject

data class VehicleSummary(
    val vin: String? = null,
    val voltage: String? = null,
    val monitor: MonitorStatus? = null,
    val odometerKm: Double? = null,
    val loading: Boolean = false,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    connection: ConnectionManager,
) : ObdViewModel(connection) {

    private val _summary = MutableStateFlow(VehicleSummary())
    val summary = _summary.asStateFlow()

    fun refresh() = viewModelScope.launch {
        _summary.value = _summary.value.copy(loading = true)
        val vin = withObd { it.readVin() }
        val voltage = withObd { it.readVoltage() }
        val monitor = withObd { it.readMonitorStatus() }
        val odo = withObd { it.readOdometerKm() }
        _summary.value = VehicleSummary(vin, voltage, monitor, odo, loading = false)
    }

    fun disconnect() {
        connection.disconnect()
        _summary.value = VehicleSummary()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onConnect: () -> Unit,
    onSettings: () -> Unit,
    onOpenScreen: (String) -> Unit,
    vm: HomeViewModel = hiltViewModel(),
) {
    val state by vm.connectionState.collectAsStateWithLifecycle()
    val summary by vm.summary.collectAsStateWithLifecycle()

    LaunchedEffect(state is ConnectionState.Connected) {
        if (state is ConnectionState.Connected && summary.vin == null && summary.monitor == null) vm.refresh()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.tab_diag)) },
                actions = {
                    IconButton(onClick = onSettings) { Icon(Icons.Default.Settings, stringResource(R.string.settings_title)) }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ConnectionCard(state, onConnect, vm::disconnect)

            if (state is ConnectionState.Connected) {
                val info = (state as ConnectionState.Connected).info
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text(stringResource(R.string.vehicle_info), style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(8.dp))
                        InfoRow(stringResource(R.string.label_adapter), info.elmVersion.ifBlank { "ELM327" })
                        InfoRow(stringResource(R.string.label_protocol), info.protocolName.ifBlank { info.protocolNumber })
                        InfoRow(stringResource(R.string.label_voltage), summary.voltage ?: info.voltage ?: "—")
                        InfoRow(stringResource(R.string.label_vin), summary.vin ?: "—")
                        InfoRow(stringResource(R.string.label_odometer), summary.odometerKm?.let { Units.km(LocalContext.current, it) } ?: stringResource(R.string.not_supported))
                        Spacer(Modifier.height(8.dp))
                        summary.monitor?.let { MilRow(it) }
                        if (summary.loading) CircularProgressIndicator(Modifier.size(24.dp))
                        else OutlinedButton(onClick = vm::refresh) { Text(stringResource(R.string.action_refresh)) }
                    }
                }
            }


            Text(stringResource(R.string.quick_actions), style = MaterialTheme.typography.titleMedium)
            Button(
                onClick = { onOpenScreen(Routes.FULL_CHECK) },
                modifier = Modifier.fillMaxWidth().height(56.dp),
            ) {
                Icon(Icons.Default.PlaylistAddCheck, null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.fc_button), style = MaterialTheme.typography.titleMedium)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                QuickTile(Icons.Default.Warning, stringResource(R.string.tab_dtc), Modifier.weight(1f)) { onOpenScreen(Routes.DTC) }
                QuickTile(Icons.Default.Dashboard, stringResource(R.string.tab_live), Modifier.weight(1f)) { onOpenScreen(Routes.LIVE) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                QuickTile(Icons.Default.History, stringResource(R.string.tab_history), Modifier.weight(1f)) { onOpenScreen(Routes.HISTORY) }
                QuickTile(Icons.Default.LocalGasStation, stringResource(R.string.tile_fuel_obd), Modifier.weight(1f)) { onOpenScreen(Routes.FUEL) }
            }

            // Adaptersiz ishlaydigan yordam: belgilar, kodlar kutubxonasi, tizimlar
            Text(stringResource(R.string.offline_title), style = MaterialTheme.typography.titleMedium)
            Card(Modifier.fillMaxWidth()) {
                MoreRow(Icons.Default.Troubleshoot, R.string.sym_title, R.string.sym_desc) { onOpenScreen(Routes.SYMPTOMS) }
                MoreRow(Icons.AutoMirrored.Filled.MenuBook, R.string.dtcl_title, R.string.dtcl_desc) { onOpenScreen(Routes.DTC_LIBRARY) }
                MoreRow(Icons.Default.Engineering, R.string.sys_title, R.string.sys_desc, last = true) { onOpenScreen(Routes.SYSTEMS) }
            }

            // Kam ishlatiladigan bo'limlar — bitta ro'yxatda
            Text(stringResource(R.string.more_title), style = MaterialTheme.typography.titleMedium)
            Card(Modifier.fillMaxWidth()) {
                MoreRow(Icons.Default.BatteryChargingFull, R.string.bat_title, R.string.bat_desc) { onOpenScreen(Routes.BATTERY) }
                MoreRow(Icons.Default.Memory, R.string.tab_modules, R.string.more_modules_desc) { onOpenScreen(Routes.MODULES) }
                MoreRow(Icons.Default.LocalFireDepartment, R.string.mf_title, R.string.more_mf_desc) { onOpenScreen(Routes.MISFIRE) }
                MoreRow(Icons.Default.Speed, R.string.tile_odometer, R.string.more_odometer_desc) { onOpenScreen(Routes.ODOMETER) }
                MoreRow(Icons.Default.FactCheck, R.string.tile_readiness, R.string.more_readiness_desc) { onOpenScreen(Routes.READINESS) }
                MoreRow(Icons.Default.VerifiedUser, R.string.id_title, R.string.more_identity_desc) { onOpenScreen(Routes.IDENTITY) }
                MoreRow(Icons.Default.Lightbulb, R.string.light_title, R.string.more_lighting_desc) { onOpenScreen(Routes.LIGHTING) }
                MoreRow(Icons.Default.Radio, R.string.sw_title, R.string.more_swcan_desc) { onOpenScreen(Routes.SWCAN) }
                MoreRow(Icons.Default.Terminal, R.string.terminal_title, R.string.more_terminal_desc, last = true) { onOpenScreen(Routes.TERMINAL) }
            }
            Text(
                stringResource(R.string.safety_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline,
            )
        }
    }
}

@Composable
private fun MilRow(m: MonitorStatus) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            if (m.milOn) Icons.Default.Error else Icons.Default.CheckCircle, null,
            tint = if (m.milOn) MaterialTheme.colorScheme.error else OkColor,
        )
        Spacer(Modifier.width(8.dp))
        Text(
            if (m.milOn) stringResource(R.string.mil_on, m.dtcCount) else stringResource(R.string.mil_off, m.dtcCount),
            style = MaterialTheme.typography.bodyLarge,
        )
    }
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun ConnectionCard(state: ConnectionState, onConnect: () -> Unit, onDisconnect: () -> Unit) {
    val container = when (state) {
        is ConnectionState.Connected -> MaterialTheme.colorScheme.primaryContainer
        is ConnectionState.Failed -> MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = container)) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Bluetooth, null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.connection_title), style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(8.dp))
            when (state) {
                ConnectionState.Disconnected -> {
                    Text(stringResource(R.string.state_disconnected))
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = onConnect) { Text(stringResource(R.string.action_connect)) }
                }
                is ConnectionState.Connecting -> Progress(stringResource(R.string.state_connecting, state.target.displayName))
                is ConnectionState.Initializing -> Progress(stringResource(R.string.state_initializing))
                is ConnectionState.Connected -> {
                    Text(stringResource(R.string.state_connected, state.target.displayName))
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = onDisconnect) { Text(stringResource(R.string.action_disconnect)) }
                }
                is ConnectionState.Failed -> {
                    Text(stringResource(errorText(state.error)))
                    state.details?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                    }
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = onConnect) { Text(stringResource(R.string.action_retry)) }
                }
            }
        }
    }
}

fun errorText(e: ConnectionError): Int = when (e) {
    ConnectionError.BLUETOOTH_OFF -> R.string.err_bluetooth_off
    ConnectionError.CONNECT_FAILED -> R.string.err_connect_failed
    ConnectionError.ADAPTER_SILENT -> R.string.err_adapter_silent
    ConnectionError.NO_VEHICLE -> R.string.err_no_vehicle
    ConnectionError.CONNECTION_LOST -> R.string.err_connection_lost
}

@Composable
private fun Progress(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        Spacer(Modifier.width(12.dp))
        Text(text)
    }
}

/** "Qo'shimcha" ro'yxatining bir qatori: belgi, nom va qisqa izoh. */
@Composable
private fun MoreRow(icon: ImageVector, @StringRes title: Int, @StringRes desc: Int, last: Boolean = false, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(stringResource(title)) },
        supportingContent = { Text(stringResource(desc), style = MaterialTheme.typography.bodySmall) },
        leadingContent = { Icon(icon, null, tint = MaterialTheme.colorScheme.primary) },
        trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(onClick = onClick),
    )
    if (!last) HorizontalDivider(Modifier.padding(horizontal = 16.dp))
}

@Composable
private fun QuickTile(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = modifier) {
        Column(
            Modifier.fillMaxWidth().padding(vertical = 16.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(icon, null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(6.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}
