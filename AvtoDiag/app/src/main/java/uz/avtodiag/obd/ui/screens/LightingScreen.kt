package uz.avtodiag.obd.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import uz.avtodiag.obd.modules.VehicleProfile
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import uz.avtodiag.obd.R
import uz.avtodiag.obd.connection.ConnectionManager
import uz.avtodiag.obd.connection.ConnectionState
import uz.avtodiag.obd.data.settings.SettingsRepository
import uz.avtodiag.obd.modules.EcuModule
import uz.avtodiag.obd.modules.ModuleResult
import uz.avtodiag.obd.modules.ModuleScanner
import uz.avtodiag.obd.modules.ModuleType
import uz.avtodiag.obd.modules.VehicleProfiles
import uz.avtodiag.obd.obd.ActuatorPlan
import uz.avtodiag.obd.obd.Dtc
import uz.avtodiag.obd.obd.FailureType
import uz.avtodiag.obd.obd.LightingFaults
import uz.avtodiag.obd.obd.Nrc
import uz.avtodiag.obd.ui.ObdViewModel
import uz.avtodiag.obd.ui.components.DtcCard
import uz.avtodiag.obd.ui.components.rejectedText
import uz.avtodiag.obd.ui.components.ModelInfoRow
import uz.avtodiag.obd.ui.components.NotConnectedPlaceholder
import uz.avtodiag.obd.ui.components.SectionTitle
import uz.avtodiag.obd.ui.theme.WarningColor
import javax.inject.Inject

/** Lampalar bilan bog'liq bloklar: kuzov, asboblar paneli, iqlim. Xavfli bloklar (SRS, ABS, dvigatel) kiritilmagan. */
private val LIGHTING_TYPES = setOf(ModuleType.BODY, ModuleType.INSTRUMENT, ModuleType.CLIMATE)

data class LightingUi(
    val scanning: Boolean = false,
    val results: List<ModuleResult> = emptyList(),
    val scanned: Boolean = false,
    /** O'qish paytida aloqa uzildi — natija to'liq emas. */
    val lost: Boolean = false,
    val actuatorRunning: Boolean = false,
    val actuatorLog: List<String> = emptyList(),
    val actuatorResult: ModuleScanner.ActuatorResult? = null,
    val voltage: String? = null,
)

@HiltViewModel
class LightingViewModel @Inject constructor(
    connection: ConnectionManager,
    private val settings: SettingsRepository,
) : ObdViewModel(connection) {

    private val _ui = MutableStateFlow(LightingUi())
    val ui = _ui.asStateFlow()

    /** null — sozlamalar hali o'qilmadi (birinchi ochiladigan bo'lim profilga bog'liq). */
    val profile: StateFlow<VehicleProfile?> = settings.settings.map { VehicleProfiles.byId(it.vehicleProfileId) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private var actuatorJob: Job? = null


    fun readFaults() = viewModelScope.launch {
        val p = profile.value ?: VehicleProfiles.byId(settings.current().vehicleProfileId)
        val modules = p.modules.filter { it.type in LIGHTING_TYPES }
        _ui.update { it.copy(scanning = true, results = emptyList(), lost = false) }
        val out = mutableListOf<ModuleResult>()
        var lost = false
        for (m in modules) {
            val r = withModules { it.readDtcs(m) }
            if (r == null) { lost = true; break } // aloqa uzildi
            out += r
            _ui.update { it.copy(results = out.toList()) }
        }
        _ui.update { it.copy(scanning = false, scanned = true, lost = lost) }
    }

    fun runActuator(module: EcuModule, plan: ActuatorPlan, seconds: Int) {
        if (actuatorJob?.isActive == true) return
        _ui.update { it.copy(actuatorRunning = true, actuatorLog = emptyList(), actuatorResult = null) }
        actuatorJob = viewModelScope.launch {
            try {
                val result = withModules { s ->
                    s.runActuator(module, plan, seconds * 1_000L) { line ->
                        _ui.update { it.copy(actuatorLog = it.actuatorLog + line) }
                    }
                }
                _ui.update { it.copy(actuatorResult = result ?: ModuleScanner.ActuatorResult.NoResponse) }
            } finally {
                _ui.update { it.copy(actuatorRunning = false) }
            }
        }
    }

    /** Bekor qilinganda ham ModuleScanner o'chirish buyruqlarini yuboradi. */
    fun stopActuator() {
        actuatorJob?.cancel()
    }

    fun measureVoltage() = viewModelScope.launch {
        val v = withObd { it.readVoltage() }
        _ui.update { it.copy(voltage = v ?: "—") }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LightingScreen(onBack: () -> Unit, onConnect: () -> Unit, onSettings: () -> Unit, vm: LightingViewModel = hiltViewModel()) {
    val state by vm.connectionState.collectAsStateWithLifecycle()
    val ui by vm.ui.collectAsStateWithLifecycle()
    val loadedProfile by vm.profile.collectAsStateWithLifecycle()
    val profile = loadedProfile ?: VehicleProfiles.ALL.first()
    // Spark kabi modellarda oddiy ELM327 bilan xatolarni o'qib bo'lmaydi — yo'riqnoma birinchi ochiladi.
    // Bo'lim profil (sozlamalar) o'qilgandan keyin tanlanadi, aks holda standart profil bo'yicha tanlanib qolardi.
    var tab by rememberSaveable { mutableIntStateOf(-1) }
    LaunchedEffect(loadedProfile != null) {
        val p = loadedProfile
        if (tab < 0 && p != null) tab = if (p.lowSpeedBody) 2 else 0
    }
    val connected = state is ConnectionState.Connected

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.light_title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) } },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (tab < 0) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                return@Column
            }
            PrimaryTabRow(selectedTabIndex = tab) {
                listOf(R.string.light_tab_faults, R.string.light_tab_test, R.string.light_tab_guide).forEachIndexed { i, res ->
                    Tab(selected = tab == i, onClick = { tab = i }, text = { Text(stringResource(res)) })
                }
            }
            if (tab != 2 && !connected) {
                NotConnectedPlaceholder(onConnect)
                return@Column
            }
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                when (tab) {
                    0 -> faultsTab(ui, profile, vm, onSettings)
                    1 -> item { ActuatorTab(ui, profile.modules.filter { it.type in LIGHTING_TYPES }, profile.lowSpeedBody, vm) }
                    else -> guideTab(ui, connected, vm)
                }
            }
        }
    }
}

private fun LazyListScope.faultsTab(ui: LightingUi, profile: VehicleProfile, vm: LightingViewModel, onSettings: () -> Unit) {
    val lowSpeed = profile.lowSpeedBody
    item { Text(stringResource(R.string.light_faults_intro), style = MaterialTheme.typography.bodySmall) }
    item { ModelInfoRow(profile, onSettings) }
    if (lowSpeed) item { LowSpeedCard() }
    item {
        Button(onClick = { vm.readFaults() }, enabled = !ui.scanning, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.light_action_read))
        }
        if (ui.scanning) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
    }
    ui.results.forEach { r ->
        item(key = "h_" + r.module.key) {
            SectionTitle("${stringResource(r.module.type.nameRes)} (${r.module.txHex}/${r.module.rxHex})")
        }
        when (r) {
            is ModuleResult.Ok -> {
                if (r.dtcs.isEmpty()) {
                    item(key = "e_" + r.module.key) { Text(stringResource(R.string.light_no_faults, stringResource(r.module.type.nameRes))) }
                } else {
                    val split = LightingFaults.split(r.dtcs)
                    if (split.circuit.isNotEmpty()) {
                        item(key = "c_" + r.module.key) { Text(stringResource(R.string.light_circuit_title), fontWeight = FontWeight.Bold) }
                        items(split.circuit) { LightingFaultCard(it) }
                        item(key = "w_" + r.module.key) {
                            Text(stringResource(R.string.light_which_lamp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                        }
                    }
                    if (split.other.isNotEmpty()) {
                        item(key = "o_" + r.module.key) { Text(stringResource(R.string.light_other_title), fontWeight = FontWeight.Bold) }
                        items(split.other) { LightingFaultCard(it) }
                    }
                }
            }
            is ModuleResult.NoResponse -> item(key = "n_" + r.module.key) { Text(stringResource(R.string.module_no_response), style = MaterialTheme.typography.bodySmall) }
            is ModuleResult.Rejected -> item(key = "r_" + r.module.key) {
                Text(rejectedText(r.nrc), style = MaterialTheme.typography.bodySmall)
            }
            is ModuleResult.Failed -> item(key = "f_" + r.module.key) { Text(r.message, color = MaterialTheme.colorScheme.error) }
        }
    }
    if (ui.lost) item { Text(stringResource(R.string.err_connection_lost), color = MaterialTheme.colorScheme.error) }
    else if (ui.scanned && ui.results.isEmpty()) item { Text(stringResource(R.string.module_no_response)) }
}

@Composable
private fun LowSpeedCard() {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = WarningColor.copy(alpha = 0.12f))) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.light_low_speed_title), fontWeight = FontWeight.Bold, color = WarningColor)
            Text(stringResource(R.string.light_low_speed_text), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

@Composable
private fun LightingFaultCard(dtc: Dtc) {
    val ftb = FailureType.of(dtc)
    Column {
        DtcCard(dtc)
        FailureType.lampHintRes(ftb)?.let {
            Text(stringResource(it), style = MaterialTheme.typography.bodySmall, color = WarningColor, modifier = Modifier.padding(start = 8.dp))
        }
    }
}

@Composable
private fun ActuatorTab(ui: LightingUi, modules: List<EcuModule>, lowSpeed: Boolean, vm: LightingViewModel) {
    var udsMode by rememberSaveable { mutableStateOf(true) }
    var moduleIndex by rememberSaveable { mutableIntStateOf(0) }
    var customTx by rememberSaveable { mutableStateOf("") }
    var customRx by rememberSaveable { mutableStateOf("") }
    var did by rememberSaveable { mutableStateOf("") }
    var stateBytes by rememberSaveable { mutableStateOf("01") }
    var startCmds by rememberSaveable { mutableStateOf("") }
    var stopCmds by rememberSaveable { mutableStateOf("") }
    var seconds by rememberSaveable { mutableIntStateOf(3) }
    var confirmed by rememberSaveable { mutableStateOf(false) }
    var showConfirm by remember { mutableStateOf(false) }
    var invalid by remember { mutableStateOf(false) }

    // Ro'yxat oxirida — qo'lda kiritiladigan manzil
    val customIndex = modules.size
    val module: EcuModule? = if (moduleIndex < modules.size) modules[moduleIndex] else {
        val tx = customTx.toIntOrNull(16)
        val rx = customRx.toIntOrNull(16)
        if (tx != null && rx != null && tx in 0..0x7FF && rx in 0..0x7FF) EcuModule(ModuleType.BODY, tx, rx, emptyList()) else null
    }
    val plan = if (udsMode) ActuatorPlan.uds(did, stateBytes) else ActuatorPlan.raw(startCmds, stopCmds)

    fun start() {
        if (module == null || plan == null) { invalid = true; return }
        invalid = false
        vm.runActuator(module, plan, seconds)
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.act_intro), style = MaterialTheme.typography.bodySmall)
        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
            Text(stringResource(R.string.act_warning), Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium)
        }
        if (lowSpeed) Text(stringResource(R.string.act_spark_note), color = WarningColor, style = MaterialTheme.typography.bodyMedium)

        // Blok tanlash
        var expanded by remember { mutableStateOf(false) }
        val labels = modules.map { "${stringResource(it.type.nameRes)} (${it.txHex}/${it.rxHex})" } + stringResource(R.string.action_custom_module)
        Box(Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = labels[moduleIndex.coerceIn(0, customIndex)],
                onValueChange = {},
                readOnly = true,
                label = { Text(stringResource(R.string.act_module)) },
                trailingIcon = { Icon(Icons.Default.ArrowDropDown, null) },
                modifier = Modifier.fillMaxWidth(),
            )
            Box(Modifier.matchParentSize().clickable { expanded = true })
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                labels.forEachIndexed { i, l -> DropdownMenuItem(text = { Text(l) }, onClick = { moduleIndex = i; expanded = false }) }
            }
        }
        if (moduleIndex >= customIndex) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HexField(customTx, { customTx = it.take(3) }, stringResource(R.string.label_tx), Modifier.weight(1f))
                HexField(customRx, { customRx = it.take(3) }, stringResource(R.string.label_rx), Modifier.weight(1f))
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = udsMode, onClick = { udsMode = true }, label = { Text(stringResource(R.string.act_mode_uds)) })
            FilterChip(selected = !udsMode, onClick = { udsMode = false }, label = { Text(stringResource(R.string.act_mode_raw)) })
        }
        if (udsMode) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HexField(did, { did = it.take(4) }, stringResource(R.string.act_did), Modifier.weight(1f))
                HexField(stateBytes, { stateBytes = it.take(8) }, stringResource(R.string.act_state), Modifier.weight(1f))
            }
        } else {
            HexField(startCmds, { startCmds = it }, stringResource(R.string.act_start_cmds), Modifier.fillMaxWidth(), singleLine = false)
            HexField(stopCmds, { stopCmds = it }, stringResource(R.string.act_stop_cmds), Modifier.fillMaxWidth(), singleLine = false)
        }
        Text(stringResource(R.string.act_duration, seconds))
        Slider(value = seconds.toFloat(), onValueChange = { seconds = it.toInt() }, valueRange = 1f..10f, steps = 8)

        if (invalid) Text(stringResource(R.string.act_invalid), color = MaterialTheme.colorScheme.error)
        if (!ui.actuatorRunning) {
            Button(onClick = { if (confirmed) start() else showConfirm = true }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.act_run))
            }
        } else {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Button(
                onClick = vm::stopActuator,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.act_stop)) }
        }

        ui.actuatorResult?.let { r ->
            val text = when (r) {
                ModuleScanner.ActuatorResult.Ok -> stringResource(R.string.act_result_ok)
                ModuleScanner.ActuatorResult.NoResponse -> stringResource(R.string.act_result_no_response)
                is ModuleScanner.ActuatorResult.Rejected ->
                    stringResource(R.string.act_result_rejected, r.command, "%02X — ".format(r.nrc) + stringResource(Nrc.res(r.nrc)))
            }
            Text(text, fontWeight = FontWeight.Bold)
        }
        if (ui.actuatorLog.isNotEmpty()) {
            SectionTitle(stringResource(R.string.act_log))
            ui.actuatorLog.forEach { Text(it, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall) }
        }
    }

    if (showConfirm) {
        AlertDialog(
            onDismissRequest = { showConfirm = false },
            title = { Text(stringResource(R.string.act_confirm_title)) },
            text = { Text(stringResource(R.string.act_confirm_text)) },
            confirmButton = {
                TextButton(onClick = { showConfirm = false; confirmed = true; start() }) { Text(stringResource(R.string.act_confirm_ok)) }
            },
            dismissButton = { TextButton(onClick = { showConfirm = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@Composable
private fun HexField(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier, singleLine: Boolean = true) {
    OutlinedTextField(
        value = value,
        onValueChange = { t -> onChange(t.uppercase().filter { it.isDigit() || it in 'A'..'F' || (!singleLine && (it == '\n' || it == ' ')) }) },
        label = { Text(label) },
        singleLine = singleLine,
        minLines = if (singleLine) 1 else 2,
        textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
        modifier = modifier,
    )
}

private fun LazyListScope.guideTab(ui: LightingUi, connected: Boolean, vm: LightingViewModel) {
    item { Text(stringResource(R.string.guide_intro), style = MaterialTheme.typography.bodyMedium) }
    item {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text(stringResource(R.string.guide_voltage_title), fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.guide_voltage_text), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 6.dp))
                if (connected) {
                    OutlinedButton(onClick = { vm.measureVoltage() }) { Text(stringResource(R.string.guide_voltage_measure)) }
                    ui.voltage?.let { Text(stringResource(R.string.guide_voltage_value, it), fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
    val sections = listOf(
        R.string.guide_s1_title to R.string.guide_s1_text,
        R.string.guide_s2_title to R.string.guide_s2_text,
        R.string.guide_s3_title to R.string.guide_s3_text,
        R.string.guide_s4_title to R.string.guide_s4_text,
        R.string.guide_s5_title to R.string.guide_s5_text,
        R.string.guide_s6_title to R.string.guide_s6_text,
        R.string.guide_advanced_title to R.string.guide_advanced_text,
    )
    items(sections, key = { it.first }) { (title, text) ->
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text(stringResource(title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(stringResource(text), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp))
            }
        }
    }
}
