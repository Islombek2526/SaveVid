package uz.avtodiag.obd.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import uz.avtodiag.obd.R
import uz.avtodiag.obd.ui.components.ModelInfoRow
import uz.avtodiag.obd.connection.ConnectionManager
import uz.avtodiag.obd.connection.ConnectionState
import uz.avtodiag.obd.data.HistoryRepository
import uz.avtodiag.obd.data.settings.SettingsRepository
import uz.avtodiag.obd.modules.DiagProtocol
import uz.avtodiag.obd.modules.EcuModule
import uz.avtodiag.obd.modules.ModuleResult
import uz.avtodiag.obd.modules.ModuleType
import uz.avtodiag.obd.modules.VehicleProfiles
import uz.avtodiag.obd.ui.ObdViewModel
import uz.avtodiag.obd.ui.components.DtcCard
import uz.avtodiag.obd.ui.components.rejectedText
import uz.avtodiag.obd.ui.components.NotConnectedPlaceholder
import uz.avtodiag.obd.ui.theme.OkColor
import uz.avtodiag.obd.ui.theme.WarningColor
import javax.inject.Inject

data class ModulesUi(
    val scanning: Boolean = false,
    val current: EcuModule? = null,
    val results: Map<String, ModuleResult> = emptyMap(),
    val message: Int? = null,
    val messageCount: Int? = null,
)

@HiltViewModel
class ModulesViewModel @Inject constructor(
    connection: ConnectionManager,
    private val settings: SettingsRepository,
    private val history: HistoryRepository,
) : ObdViewModel(connection) {

    val profile = settings.settings.map { VehicleProfiles.byId(it.vehicleProfileId) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, VehicleProfiles.ALL.first())

    private val _ui = MutableStateFlow(ModulesUi())
    val ui = _ui.asStateFlow()
    private var job: Job? = null

    init {
        // Model Sozlamalarda o'zgarsa — eski modelning natijalari tozalanadi
        viewModelScope.launch {
            settings.settings.map { it.vehicleProfileId }.distinctUntilChanged().drop(1).collect { _ui.value = ModulesUi() }
        }
    }

    fun scanAll() = scan(profile.value.modules, save = true)

    fun scanOne(m: EcuModule) = scan(listOf(m), save = false)

    /** Qo'lda kiritilgan manzillar bo'yicha blok (masalan, profil noto'g'ri bo'lsa). */
    fun scanCustom(tx: Int, rx: Int) = scan(
        listOf(EcuModule(ModuleType.BODY, tx, rx, listOf(DiagProtocol.UDS, DiagProtocol.GMLAN, DiagProtocol.KWP2000))),
        save = false,
    )

    private fun scan(modules: List<EcuModule>, save: Boolean) {
        if (job?.isActive == true) return
        job = viewModelScope.launch {
            _ui.update { it.copy(scanning = true, message = null) }
            var interrupted = false
            for (m in modules) {
                _ui.update { it.copy(current = m) }
                val r = withModules { it.readDtcs(m) }
                if (r == null) { interrupted = true; break } // aloqa uzildi
                _ui.update { it.copy(results = it.results + (m.key to r)) }
            }
            _ui.update {
                it.copy(scanning = false, current = null, message = if (interrupted) R.string.err_connection_lost else null)
            }
            // Chala (aloqa uzilgan) natija tarixga yozilmaydi
            if (save && !interrupted) {
                val all = _ui.value.results.values.filterIsInstance<ModuleResult.Ok>().flatMap { it.dtcs }
                history.saveScan(all, null, connection.obd?.info?.protocolName, profile.value.id, false, "MODULES")
            }
        }
    }

    fun clear(result: ModuleResult.Ok) = viewModelScope.launch {
        _ui.update { it.copy(scanning = true, current = result.module) }
        val ok = withModules { it.clearDtcs(result.module, result.protocol) } == true
        _ui.update { it.copy(scanning = false, current = null) }
        // Natijani qayta o'qib tekshiramiz (javob kechiksa ham haqiqiy holat ko'rinadi)
        scanOne(result.module)
        job?.join()
        if (_ui.value.message == R.string.err_connection_lost) return@launch
        val after = _ui.value.results[result.module.key]
        val msg = when {
            after is ModuleResult.Ok && after.dtcs.isEmpty() -> R.string.clear_verified
            after is ModuleResult.Ok -> R.string.clear_remaining
            ok -> R.string.clear_success
            else -> R.string.clear_failed
        }
        _ui.update { it.copy(message = msg, messageCount = (after as? ModuleResult.Ok)?.dtcs?.size) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModulesScreen(onBack: () -> Unit, onConnect: () -> Unit, onSettings: () -> Unit, vm: ModulesViewModel = hiltViewModel()) {
    val state by vm.connectionState.collectAsStateWithLifecycle()
    val profile by vm.profile.collectAsStateWithLifecycle()
    val ui by vm.ui.collectAsStateWithLifecycle()
    var clearTarget by remember { mutableStateOf<ModuleResult.Ok?>(null) }
    var showCustom by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.modules_title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) } },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item { ModelInfoRow(profile, onSettings) }
            profile.noteRes?.let { note ->
                item { Text(stringResource(note), style = MaterialTheme.typography.bodySmall, color = WarningColor) }
            }
            item {
                Text(stringResource(R.string.modules_disclaimer), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
            }
            if (state !is ConnectionState.Connected) {
                item { NotConnectedPlaceholder(onConnect) }
                return@LazyColumn
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = vm::scanAll, enabled = !ui.scanning && profile.modules.isNotEmpty()) {
                        Text(stringResource(R.string.action_scan_modules))
                    }
                    OutlinedButton(onClick = { showCustom = true }, enabled = !ui.scanning) {
                        Text(stringResource(R.string.action_custom_module))
                    }
                }
                ui.message?.let { Text(if (it == R.string.clear_remaining) stringResource(it, ui.messageCount ?: 0) else stringResource(it), Modifier.padding(top = 4.dp)) }
            }
            items(profile.modules, key = { it.key }) { m ->
                ModuleCard(m, ui.results[m.key], ui.current == m, onClear = { clearTarget = it }, onRetry = { vm.scanOne(m) }, enabled = !ui.scanning)
            }
            // Qo'lda kiritilgan bloklar natijalari
            ui.results.filterKeys { k -> profile.modules.none { it.key == k } }.values.forEach { r ->
                item(key = "custom_" + r.module.key) {
                    ModuleCard(r.module, r, false, onClear = { clearTarget = it }, onRetry = { vm.scanOne(r.module) }, enabled = !ui.scanning)
                }
            }
        }
    }

    clearTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { clearTarget = null },
            title = { Text(stringResource(R.string.clear_confirm_title)) },
            text = { Text(stringResource(R.string.clear_module_confirm, stringResource(target.module.type.nameRes))) },
            confirmButton = { TextButton(onClick = { vm.clear(target); clearTarget = null }) { Text(stringResource(R.string.action_clear_dtc)) } },
            dismissButton = { TextButton(onClick = { clearTarget = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
    if (showCustom) CustomModuleDialog(onDismiss = { showCustom = false }) { tx, rx -> showCustom = false; vm.scanCustom(tx, rx) }
}

@Composable
private fun ModuleCard(
    m: EcuModule,
    result: ModuleResult?,
    inProgress: Boolean,
    onClear: (ModuleResult.Ok) -> Unit,
    onRetry: () -> Unit,
    enabled: Boolean,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                when {
                    inProgress -> CircularProgressIndicator(Modifier.width(20.dp).height(20.dp), strokeWidth = 2.dp)
                    result is ModuleResult.Ok && result.dtcs.isEmpty() -> Icon(Icons.Default.CheckCircle, null, tint = OkColor)
                    result is ModuleResult.Ok -> Icon(Icons.Default.Error, null, tint = MaterialTheme.colorScheme.error)
                    result is ModuleResult.NoResponse -> Icon(Icons.Default.RemoveCircleOutline, null, tint = MaterialTheme.colorScheme.outline)
                    result != null -> Icon(Icons.Default.Error, null, tint = WarningColor)
                    else -> Icon(Icons.AutoMirrored.Filled.HelpOutline, null, tint = MaterialTheme.colorScheme.outline)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(m.type.nameRes), style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(R.string.module_ids, m.txHex, m.rxHex) + ((result as? ModuleResult.Ok)?.let { " · ${it.protocol}" } ?: ""),
                        style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.outline,
                    )
                }
                if (result != null && !inProgress) TextButton(onClick = onRetry, enabled = enabled) { Text(stringResource(R.string.action_retry)) }
            }
            when (result) {
                is ModuleResult.Ok -> {
                    Text(
                        if (result.dtcs.isEmpty()) stringResource(R.string.no_dtcs)
                        else stringResource(R.string.dtc_count, result.dtcs.size),
                        Modifier.padding(vertical = 4.dp),
                    )
                    result.dtcs.forEach { DtcCard(it, Modifier.padding(vertical = 4.dp)) }
                    if (result.dtcs.isNotEmpty()) {
                        OutlinedButton(onClick = { onClear(result) }, enabled = enabled) { Text(stringResource(R.string.action_clear_dtc)) }
                    }
                }
                is ModuleResult.NoResponse -> Text(stringResource(R.string.module_no_response), style = MaterialTheme.typography.bodySmall)
                is ModuleResult.Rejected -> Text(rejectedText(result.nrc), style = MaterialTheme.typography.bodySmall)
                is ModuleResult.Failed -> Text(result.message, style = MaterialTheme.typography.bodySmall)
                null -> Unit
            }
        }
    }
}

@Composable
private fun CustomModuleDialog(onDismiss: () -> Unit, onScan: (Int, Int) -> Unit) {
    var tx by remember { mutableStateOf("") }
    var rx by remember { mutableStateOf("") }
    val txVal = tx.toIntOrNull(16)?.takeIf { it in 0..0x7FF }
    val rxVal = rx.toIntOrNull(16)?.takeIf { it in 0..0x7FF }
    val hexKb = KeyboardOptions(capitalization = KeyboardCapitalization.Characters)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.action_custom_module)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.custom_module_hint), style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(tx, { tx = it.uppercase().filter { c -> c.isDigit() || c in 'A'..'F' }.take(3) },
                    label = { Text(stringResource(R.string.label_tx)) }, singleLine = true, keyboardOptions = hexKb)
                OutlinedTextField(rx, { rx = it.uppercase().filter { c -> c.isDigit() || c in 'A'..'F' }.take(3) },
                    label = { Text(stringResource(R.string.label_rx)) }, singleLine = true, keyboardOptions = hexKb)
            }
        },
        confirmButton = {
            TextButton(onClick = { onScan(txVal!!, rxVal!!) }, enabled = txVal != null && rxVal != null) {
                Text(stringResource(R.string.action_scan))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
