package uz.avtodiag.obd.ui.screens

import uz.avtodiag.obd.ui.components.unitLabel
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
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
import uz.avtodiag.obd.data.VehicleSession
import uz.avtodiag.obd.connection.ConnectionManager
import uz.avtodiag.obd.connection.ConnectionState
import uz.avtodiag.obd.data.OdometerRepository
import uz.avtodiag.obd.data.db.OdometerReadingEntity
import uz.avtodiag.obd.obd.Finding
import uz.avtodiag.obd.obd.OdometerAnalyzer
import uz.avtodiag.obd.obd.OdometerReport
import uz.avtodiag.obd.obd.OdometerSources
import uz.avtodiag.obd.obd.OdometerVerdict
import uz.avtodiag.obd.obd.Severity
import uz.avtodiag.obd.ui.ObdViewModel
import uz.avtodiag.obd.ui.components.FindingRow
import uz.avtodiag.obd.ui.components.InfoRow
import uz.avtodiag.obd.ui.components.NotConnectedPlaceholder
import uz.avtodiag.obd.ui.components.SectionTitle
import uz.avtodiag.obd.ui.theme.OkColor
import uz.avtodiag.obd.ui.theme.WarningColor
import javax.inject.Inject

data class OdometerUi(
    val loading: Boolean = false,
    val checked: Boolean = false,
    val vin: String? = null,
    val sources: OdometerSources = OdometerSources(),
    val dashboardInput: String = "",
    val report: OdometerReport? = null,
    val historyCount: Int = 0,
    /** O'qish paytida aloqa uzildi — chala natijadan xulosa chiqarilmadi va saqlanmadi. */
    val lost: Boolean = false,
)

@HiltViewModel
class OdometerViewModel @Inject constructor(
    connection: ConnectionManager,
    private val repo: OdometerRepository,
    private val vehicles: VehicleSession,
) : ObdViewModel(connection) {

    private val _ui = MutableStateFlow(OdometerUi())
    val ui = _ui.asStateFlow()

    /** Barcha manbalarni avtomatik o'qib, tahlil qiladi va natijani VIN bo'yicha saqlaydi. */
    fun check() = viewModelScope.launch {
        _ui.update { it.copy(loading = true, lost = false) }
        val session = connection.obd
        val vin = withObd { it.readVin() }
        val ecm = withObd { it.readOdometerKm() }
        val hours = withObd { it.readEngineHours() }
        val ign = withObd { it.readIgnitionCycles() }
        val kmCleared = withObd { it.readCounter(0x31, 2) }
        val minCleared = withObd { it.readCounter(0x4E, 2) }
        val warmups = withObd { it.readCounter(0x30, 1) }
        if (!stillConnected(session)) {
            _ui.update { it.copy(loading = false, checked = false, report = null, lost = true) }
            return@launch
        }
        val dash = _ui.value.dashboardInput.toDoubleOrNull()
        val previous = vin?.let { repo.previousMax(it) }
        val history = vin?.let { repo.count(it) } ?: 0

        val sources = OdometerSources(ecm, dash, previous, ign, hours, kmCleared, minCleared, warmups)
        _ui.update {
            it.copy(
                loading = false, checked = true, vin = vin, sources = sources,
                report = OdometerAnalyzer.analyze(sources), historyCount = history,
            )
        }
        if (vin != null && (ecm != null || dash != null)) {
            repo.save(OdometerReadingEntity(0, vin, System.currentTimeMillis(), ecm, dash, ign, hours))
        }
        // Texnik xizmat eslatmalari uchun joriy probeg (faqat oshsa yoziladi)
        (dash ?: ecm)?.let { vehicles.recordKm(it) }
    }

    fun setDashboard(text: String) {
        val clean = text.filter { it.isDigit() }.take(7)
        _ui.update { u ->
            val sources = u.sources.copy(dashboardKm = clean.toDoubleOrNull())
            u.copy(dashboardInput = clean, sources = sources, report = if (u.checked) OdometerAnalyzer.analyze(sources) else null)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OdometerScreen(onBack: () -> Unit, onConnect: () -> Unit, vm: OdometerViewModel = hiltViewModel()) {
    val state by vm.connectionState.collectAsStateWithLifecycle()
    val ui by vm.ui.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.odo_title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) } },
            )
        },
    ) { padding ->
        if (state !is ConnectionState.Connected) {
            Column(Modifier.padding(padding)) { NotConnectedPlaceholder(onConnect) }
            return@Scaffold
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Text(stringResource(R.string.odo_intro), style = MaterialTheme.typography.bodySmall)
            }
            item {
                OutlinedTextField(
                    value = ui.dashboardInput,
                    onValueChange = vm::setDashboard,
                    label = { Text(stringResource(R.string.odo_dashboard_label)) },
                    supportingText = { Text(stringResource(R.string.odo_dashboard_hint)) },
                    suffix = { Text(unitLabel("km")) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                Button(onClick = { vm.check() }, enabled = !ui.loading, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.odo_action_check))
                }
                if (ui.loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
                if (ui.lost) Text(stringResource(R.string.err_connection_lost), color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp))
            }
            ui.report?.let { report ->
                item { VerdictCard(report) }
                item { SectionTitle(stringResource(R.string.odo_sources)) }
                item { SourcesCard(ui) }
                item { SectionTitle(stringResource(R.string.odo_findings)) }
                items(report.findings) { FindingRow(it) }
                item {
                    Text(
                        stringResource(R.string.odo_disclaimer),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline,
                    )
                }
            }
        }
    }
}

@Composable
private fun VerdictCard(report: OdometerReport) {
    val (color, icon, title, text) = when (report.verdict) {
        OdometerVerdict.OK -> Quad(OkColor, Icons.Default.CheckCircle, R.string.odo_verdict_ok, R.string.odo_verdict_ok_text)
        OdometerVerdict.SUSPICIOUS -> Quad(WarningColor, Icons.Default.Warning, R.string.odo_verdict_suspicious, R.string.odo_verdict_suspicious_text)
        OdometerVerdict.LIKELY_ROLLED_BACK -> Quad(MaterialTheme.colorScheme.error, Icons.Default.Error, R.string.odo_verdict_rolled, R.string.odo_verdict_rolled_text)
        OdometerVerdict.INSUFFICIENT_DATA -> Quad(MaterialTheme.colorScheme.outline, Icons.Default.Info, R.string.odo_verdict_insufficient, R.string.odo_verdict_insufficient_text)
    }
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.12f)),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, tint = color, modifier = Modifier.size(32.dp))
                Spacer(Modifier.width(12.dp))
                Text(stringResource(title), style = MaterialTheme.typography.titleLarge, color = color, fontWeight = FontWeight.Bold)
            }
            Text(stringResource(text), Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyMedium)
            report.referenceKm?.let {
                Text(
                    stringResource(R.string.odo_reference, Units.km(LocalContext.current, it)),
                    Modifier.padding(top = 6.dp), style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }
}

private data class Quad(val color: Color, val icon: androidx.compose.ui.graphics.vector.ImageVector, val title: Int, val text: Int)

@Composable
private fun SourcesCard(ui: OdometerUi) {
    val s = ui.sources
    val na = stringResource(R.string.not_supported)
    val ctx = LocalContext.current
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            InfoRow(stringResource(R.string.label_vin), ui.vin ?: na)
            InfoRow(stringResource(R.string.odo_src_ecm), s.ecmKm?.let { Units.km(ctx, it, 1) } ?: na)
            InfoRow(stringResource(R.string.odo_src_dashboard), s.dashboardKm?.let { Units.km(ctx, it) } ?: "—")
            InfoRow(stringResource(R.string.odo_src_previous), s.previousMaxKm?.let { Units.km(ctx, it) } ?: "—")
            InfoRow(
                stringResource(R.string.odo_src_ignitions),
                s.ignitionCycles?.let { if (it >= OdometerAnalyzer.COUNTER_MAX) "≥ $it" else it.toString() } ?: na,
            )
            InfoRow(stringResource(R.string.odo_src_hours), s.engineHours?.let { Units.hours(ctx, it) } ?: na)
            InfoRow(stringResource(R.string.odo_src_km_cleared), s.kmSinceCleared?.let { Units.km(ctx, it) } ?: na)
            InfoRow(stringResource(R.string.odo_src_time_cleared), s.minutesSinceCleared?.let { Units.hoursMinutes(ctx, it) } ?: na)
            InfoRow(stringResource(R.string.odo_src_warmups), s.warmupsSinceCleared?.toString() ?: na)
            if (ui.historyCount > 0) {
                InfoRow(stringResource(R.string.odo_src_history_count), ui.historyCount.toString())
            }
        }
    }
}

