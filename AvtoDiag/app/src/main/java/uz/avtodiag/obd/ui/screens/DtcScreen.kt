package uz.avtodiag.obd.ui.screens

import uz.avtodiag.obd.ui.components.Units
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import uz.avtodiag.obd.R
import uz.avtodiag.obd.obd.ObdService
import kotlinx.coroutines.delay
import uz.avtodiag.obd.connection.ConnectionManager
import uz.avtodiag.obd.connection.ConnectionState
import uz.avtodiag.obd.data.HistoryRepository
import uz.avtodiag.obd.obd.Dtc
import uz.avtodiag.obd.obd.MonitorStatus
import uz.avtodiag.obd.obd.PidValue
import uz.avtodiag.obd.ui.ObdViewModel
import uz.avtodiag.obd.ui.components.DtcCard
import uz.avtodiag.obd.ui.components.InfoRow
import uz.avtodiag.obd.ui.components.NotConnectedPlaceholder
import uz.avtodiag.obd.ui.components.SectionTitle
import uz.avtodiag.obd.ui.theme.OkColor
import javax.inject.Inject

data class DtcUiState(
    val loading: Boolean = false,
    val scanned: Boolean = false,
    val dtcs: List<Dtc> = emptyList(),
    val monitor: MonitorStatus? = null,
    val freezeCause: String? = null,
    val freezeFrame: List<PidValue> = emptyList(),
)

@HiltViewModel
class DtcViewModel @Inject constructor(
    connection: ConnectionManager,
    private val history: HistoryRepository,
) : ObdViewModel(connection) {

    private val _ui = MutableStateFlow(DtcUiState())
    val ui = _ui.asStateFlow()

    /** Xabar: matn resursi va (bo'lsa) son argumenti. */
    data class Msg(val res: Int, val count: Int? = null)

    private val _events = MutableSharedFlow<Msg>()
    val events = _events.asSharedFlow()

    fun scan() = viewModelScope.launch { doScan() }

    /** @return false — natija yo'q: aloqa uzildi yoki blok javob bermadi (ko'rsatilmaydi va tarixga yozilmaydi). */
    private suspend fun doScan(): Boolean {
        _ui.update { it.copy(loading = true) }
        val session = connection.obd
        val monitor = withObd { it.readMonitorStatus() }
        val dtcs = withObd { it.readDtcs() }
        if (dtcs == null) {
            // Bo'sh ro'yxatni "xato yo'q" deb ko'rsatib bo'lmaydi
            _ui.update { it.copy(loading = false) }
            _events.emit(Msg(if (stillConnected(session)) R.string.dtc_no_answer else R.string.err_connection_lost))
            return false
        }
        val (cause, ff) = withObd { it.readFreezeFrame() } ?: (null to emptyList())
        _ui.value = DtcUiState(false, true, dtcs, monitor, cause, ff)

        val info = connection.obd?.info
        val vin = withObd { it.readVin() }
        history.saveScan(dtcs, vin, info?.protocolName, null, monitor?.milOn == true, "ENGINE")
        return true
    }

    fun clear() = viewModelScope.launch {
        _ui.update { it.copy(loading = true) }
        val outcome = withObd { it.clearDtcs() }
        if (outcome == ObdService.ClearOutcome.REJECTED_CONDITIONS) {
            _events.emit(Msg(R.string.clear_rejected_engine_running))
            _ui.update { it.copy(loading = false) }
            return@launch
        }
        if (outcome != ObdService.ClearOutcome.ACCEPTED) {
            _events.emit(Msg(R.string.clear_failed))
            _ui.update { it.copy(loading = false) }
            return@launch
        }
        // Tekshirish: qayta o'qiymiz (doimiy xatolar darhol o'chmaydi — bu me'yor)
        delay(1_000)
        if (!doScan()) return@launch
        val left = _ui.value.dtcs.size
        _events.emit(if (left == 0) Msg(R.string.clear_verified) else Msg(R.string.clear_remaining, left))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DtcScreen(onBack: () -> Unit, onConnect: () -> Unit, vm: DtcViewModel = hiltViewModel()) {
    val state by vm.connectionState.collectAsStateWithLifecycle()
    val ui by vm.ui.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var confirmClear by remember { mutableStateOf(false) }

    val resources by rememberUpdatedState(LocalResources.current)
    LaunchedEffect(Unit) {
        vm.events.collect { m ->
            val text = if (m.count != null) resources.getString(m.res, m.count) else resources.getString(m.res)
            // Xabarlar uzun bo'lishi mumkin — o'qishga ulgurish uchun Long; foydalanuvchi o'zi yopa oladi
            snackbar.showSnackbar(text, withDismissAction = true, duration = SnackbarDuration.Long)
        }
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.dtc_title)) }, navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) } }) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        if (state !is ConnectionState.Connected) {
            Column(Modifier.padding(padding)) { NotConnectedPlaceholder(onConnect) }
            return@Scaffold
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { vm.scan() }, enabled = !ui.loading) { Text(stringResource(R.string.action_read_dtc)) }
                    OutlinedButton(onClick = { confirmClear = true }, enabled = !ui.loading && ui.scanned) {
                        Text(stringResource(R.string.action_clear_dtc))
                    }
                }
                if (ui.loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
            }
            ui.monitor?.let { m ->
                item {
                    Text(
                        if (m.milOn) stringResource(R.string.mil_on, m.dtcCount) else stringResource(R.string.mil_off, m.dtcCount),
                        color = if (m.milOn) MaterialTheme.colorScheme.error else OkColor,
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
            }
            if (ui.scanned && ui.dtcs.isEmpty()) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 24.dp)) {
                        Icon(Icons.Default.CheckCircle, null, tint = OkColor)
                        Text(stringResource(R.string.no_dtcs), Modifier.padding(start = 8.dp), style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
            items(ui.dtcs, key = { it.kind.name + it.code }) { DtcCard(it) }

            if (ui.freezeCause != null) {
                item {
                    SectionTitle(stringResource(R.string.freeze_frame_title, ui.freezeCause!!))
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp)) {
                            ui.freezeFrame.forEach { v ->
                                InfoRow(stringResource(v.def.nameRes), Units.value(LocalContext.current, v.value, v.def.decimals, v.def.unit))
                            }
                        }
                    }
                }
            }
            if (!ui.scanned) {
                item { Text(stringResource(R.string.dtc_hint), style = MaterialTheme.typography.bodySmall) }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(stringResource(R.string.clear_confirm_title)) },
            text = {
                Column {
                    Text(stringResource(R.string.clear_confirm_text))
                    Text(stringResource(R.string.clear_saved_note), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
                }
            },
            confirmButton = {
                TextButton(onClick = { confirmClear = false; vm.clear() }) { Text(stringResource(R.string.action_clear_dtc)) }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}
