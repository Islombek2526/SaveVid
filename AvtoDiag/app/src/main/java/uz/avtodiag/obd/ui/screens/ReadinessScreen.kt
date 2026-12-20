package uz.avtodiag.obd.ui.screens

import uz.avtodiag.obd.ui.components.Units
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import uz.avtodiag.obd.R
import uz.avtodiag.obd.connection.ConnectionManager
import uz.avtodiag.obd.connection.ConnectionState
import uz.avtodiag.obd.obd.ReadinessMonitor
import uz.avtodiag.obd.obd.ReadinessStatus
import uz.avtodiag.obd.ui.ObdViewModel
import uz.avtodiag.obd.ui.components.InfoRow
import uz.avtodiag.obd.ui.components.NotConnectedPlaceholder
import uz.avtodiag.obd.ui.theme.OkColor
import uz.avtodiag.obd.ui.theme.WarningColor
import javax.inject.Inject

data class ReadinessUi(
    val loading: Boolean = false,
    val checked: Boolean = false,
    val status: ReadinessStatus? = null,
    val kmSinceCleared: Int? = null,
    val warmupsSinceCleared: Int? = null,
    /** O'qish paytida aloqa uzildi — "qo'llab-quvvatlanmaydi" deb ko'rsatilmaydi. */
    val lost: Boolean = false,
)

@HiltViewModel
class ReadinessViewModel @Inject constructor(connection: ConnectionManager) : ObdViewModel(connection) {
    private val _ui = MutableStateFlow(ReadinessUi())
    val ui = _ui.asStateFlow()

    fun check() = viewModelScope.launch {
        _ui.update { it.copy(loading = true, lost = false) }
        val session = connection.obd
        val status = withObd { it.readReadiness() }
        val km = withObd { it.readCounter(0x31, 2) }
        val warm = withObd { it.readCounter(0x30, 1) }
        _ui.value = if (stillConnected(session)) ReadinessUi(false, true, status, km, warm) else ReadinessUi(lost = true)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReadinessScreen(onBack: () -> Unit, onConnect: () -> Unit, vm: ReadinessViewModel = hiltViewModel()) {
    val state by vm.connectionState.collectAsStateWithLifecycle()
    val ui by vm.ui.collectAsStateWithLifecycle()
    val connected = state is ConnectionState.Connected
    LaunchedEffect(connected) { if (connected && !ui.checked) vm.check() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.ready_title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) } },
            )
        },
    ) { padding ->
        if (!connected) {
            Column(Modifier.padding(padding)) { NotConnectedPlaceholder(onConnect) }
            return@Scaffold
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Button(onClick = { vm.check() }, enabled = !ui.loading, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.action_refresh))
                }
                if (ui.loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
                if (ui.lost) Text(stringResource(R.string.err_connection_lost), color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp))
            }
            val st = ui.status
            if (ui.checked && st == null) {
                item { Text(stringResource(R.string.ready_unavailable)) }
            }
            if (st != null) {
                item { ReadyVerdict(st) }
                item {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp)) {
                            InfoRow(stringResource(R.string.ready_engine_type),
                                stringResource(if (st.compressionIgnition) R.string.ready_diesel else R.string.ready_petrol))
                            InfoRow(stringResource(R.string.ready_incomplete), "${st.incompleteCount} / ${st.supportedMonitors.size}")
                            InfoRow(stringResource(R.string.odo_src_km_cleared), ui.kmSinceCleared?.let { Units.km(LocalContext.current, it) } ?: "—")
                            InfoRow(stringResource(R.string.odo_src_warmups), ui.warmupsSinceCleared?.toString() ?: "—")
                        }
                    }
                }
                items(st.monitors.sortedByDescending { it.supported }) { MonitorRow(it) }
                item {
                    Text(stringResource(R.string.ready_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                }
            }
        }
    }
}

@Composable
private fun ReadyVerdict(st: ReadinessStatus) {
    val color = if (st.ready) OkColor else MaterialTheme.colorScheme.error
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.12f))) {
        Column(Modifier.padding(16.dp)) {
            Text(
                stringResource(if (st.ready) R.string.ready_yes else R.string.ready_no),
                style = MaterialTheme.typography.titleLarge, color = color, fontWeight = FontWeight.Bold,
            )
            val reason = when {
                st.milOn -> stringResource(R.string.ready_reason_mil, st.dtcCount)
                st.incompleteCount > 1 -> stringResource(R.string.ready_reason_incomplete, st.incompleteCount)
                else -> stringResource(R.string.ready_reason_ok)
            }
            Text(reason, Modifier.padding(top = 4.dp))
        }
    }
}

@Composable
private fun MonitorRow(m: ReadinessMonitor) {
    val (icon, color, label) = when {
        !m.supported -> Triple(Icons.Default.RemoveCircleOutline, MaterialTheme.colorScheme.outline, R.string.mon_not_supported)
        m.complete -> Triple(Icons.Default.CheckCircle, OkColor, R.string.mon_complete)
        else -> Triple(Icons.Default.HourglassTop, WarningColor, R.string.mon_incomplete)
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = color, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Text(
            stringResource(m.nameRes), Modifier.weight(1f),
            color = if (m.supported) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline,
        )
        Text(stringResource(label), color = color, style = MaterialTheme.typography.labelMedium)
    }
}
