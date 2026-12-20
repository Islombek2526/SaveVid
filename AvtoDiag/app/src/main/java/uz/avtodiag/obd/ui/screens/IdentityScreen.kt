package uz.avtodiag.obd.ui.screens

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
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uz.avtodiag.obd.R
import uz.avtodiag.obd.connection.ConnectionManager
import uz.avtodiag.obd.connection.ConnectionState
import uz.avtodiag.obd.data.FingerprintRepository
import uz.avtodiag.obd.data.settings.SettingsRepository
import uz.avtodiag.obd.modules.VehicleProfiles
import uz.avtodiag.obd.obd.EcuIdentity
import uz.avtodiag.obd.obd.IdentityAnalyzer
import uz.avtodiag.obd.obd.IdentityReport
import uz.avtodiag.obd.obd.IdentityVerdict
import uz.avtodiag.obd.obd.VinDecoder
import uz.avtodiag.obd.report.PdfReportGenerator
import uz.avtodiag.obd.report.ReportData
import uz.avtodiag.obd.report.ReportSharer
import uz.avtodiag.obd.ui.ObdViewModel
import uz.avtodiag.obd.ui.components.FindingRow
import uz.avtodiag.obd.ui.components.InfoRow
import uz.avtodiag.obd.ui.components.ModelInfoRow
import uz.avtodiag.obd.ui.components.NotConnectedPlaceholder
import uz.avtodiag.obd.ui.components.SectionTitle
import uz.avtodiag.obd.ui.theme.OkColor
import uz.avtodiag.obd.ui.theme.WarningColor
import java.util.Calendar
import javax.inject.Inject

data class IdentityUi(
    val running: Boolean = false,
    /** Hozir tekshirilayotgan blok nomi (resurs) yoki null — standart OBD. */
    val currentModuleRes: Int? = null,
    val progress: Float = 0f,
    val identities: List<EcuIdentity> = emptyList(),
    val report: IdentityReport? = null,
    /** Tekshiruv paytida aloqa uzildi: natija to'liq emas, namuna sifatida saqlanmadi. */
    val lost: Boolean = false,
)

@HiltViewModel
class IdentityViewModel @Inject constructor(
    connection: ConnectionManager,
    private val settings: SettingsRepository,
    private val fingerprints: FingerprintRepository,
) : ObdViewModel(connection) {

    private val _ui = MutableStateFlow(IdentityUi())
    val ui = _ui.asStateFlow()

    val profile = settings.settings.map { VehicleProfiles.byId(it.vehicleProfileId) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, VehicleProfiles.ALL.first())

    /** Avval standart OBD bloklari (Mode 09), keyin tanlangan modeldagi har bir blok. */
    fun check() = viewModelScope.launch {
        val modules = VehicleProfiles.byId(settings.current().vehicleProfileId).modules
        val total = modules.size + 1
        _ui.value = IdentityUi(running = true, progress = 0f)

        val ids = mutableListOf<EcuIdentity>()
        // null — aloqa uzildi: chala ma'lumotdan xulosa chiqarilmaydi va saqlanmaydi
        ids += withObd { it.readObdIdentities() } ?: return@launch abort(ids)
        _ui.update { it.copy(identities = ids.toList(), progress = 1f / total) }

        for ((i, m) in modules.withIndex()) {
            _ui.update { it.copy(currentModuleRes = m.type.nameRes) }
            ids += withModules { it.readIdentity(m) } ?: return@launch abort(ids)
            _ui.update { it.copy(identities = ids.toList(), progress = (i + 2f) / total) }
        }

        val prelim = IdentityAnalyzer.analyze(ids, emptyMap())
        val vin = prelim.referenceVin
        val previous = vin?.let { fingerprints.latest(it) } ?: emptyMap()
        val report = IdentityAnalyzer.analyze(ids, previous)
        // Natija ko'rsatilgandan keyin saqlanadi — keyingi tekshiruv uchun namuna
        if (vin != null && VinDecoder.isValidFormat(vin)) fingerprints.save(vin, ids)

        _ui.update { it.copy(running = false, currentModuleRes = null, progress = 1f, identities = ids.toList(), report = report) }
    }

    private fun abort(ids: List<EcuIdentity>) {
        _ui.update { it.copy(running = false, currentModuleRes = null, identities = ids.toList(), report = null, lost = true) }
    }

    fun reportData(): ReportData? {
        val u = _ui.value
        val report = u.report ?: return null
        val p = profile.value
        val info = connection.obd?.info
        return ReportData(
            timestamp = System.currentTimeMillis(),
            vehicleName = "${p.name} (${p.years})",
            vin = report.referenceVin,
            adapter = info?.elmVersion,
            protocol = info?.protocolName,
            voltage = null,
            milOn = null,
            dtcs = emptyList(),
            dtcsRead = false,
            identities = u.identities,
            identityReport = report,
            scanType = "IDENTITY",
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IdentityScreen(onBack: () -> Unit, onConnect: () -> Unit, onSettings: () -> Unit, vm: IdentityViewModel = hiltViewModel()) {
    val state by vm.connectionState.collectAsStateWithLifecycle()
    val ui by vm.ui.collectAsStateWithLifecycle()
    val profile by vm.profile.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.id_title)) },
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
            item { Text(stringResource(R.string.id_intro), style = MaterialTheme.typography.bodySmall) }
            item { ModelInfoRow(profile, onSettings) }
            item {
                Button(onClick = { vm.check() }, enabled = !ui.running, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.id_action_start))
                }
                if (ui.lost) {
                    Text(stringResource(R.string.err_connection_lost), color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp))
                }
                if (ui.running) {
                    val name = ui.currentModuleRes?.let { stringResource(it) } ?: stringResource(R.string.id_progress_obd)
                    Text(stringResource(R.string.id_progress, name), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
                    LinearProgressIndicator(progress = { ui.progress }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
                }
            }
            ui.report?.let { report ->
                item { IdentityVerdictCard(report) }
                report.referenceVin?.let { vin -> item { VinCard(vin) } }
                item { SectionTitle(stringResource(R.string.id_findings_title)) }
                items(report.findings) { FindingRow(it) }
                item {
                    OutlinedButton(
                        onClick = {
                            val data = vm.reportData() ?: return@OutlinedButton
                            scope.launch {
                                val f = runCatching { withContext(Dispatchers.IO) { PdfReportGenerator(context).generate(data) } }.getOrNull()
                                f?.let { ReportSharer.share(context, it) }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Default.PictureAsPdf, null)
                        Text(stringResource(R.string.report_share), Modifier.padding(start = 8.dp))
                    }
                }
            }
            if (ui.identities.isNotEmpty()) {
                item { SectionTitle(stringResource(R.string.id_modules_title)) }
                items(ui.identities, key = { it.key }) { EcuIdentityCard(it, ui.report?.referenceVin) }
            }
            if (ui.report != null) {
                item {
                    Text(
                        stringResource(R.string.id_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline,
                    )
                }
            }
        }
    }
}

@Composable
private fun IdentityVerdictCard(report: IdentityReport) {
    val color = when (report.verdict) {
        IdentityVerdict.OK -> OkColor
        IdentityVerdict.ATTENTION -> WarningColor
        IdentityVerdict.SUSPICIOUS -> MaterialTheme.colorScheme.error
        IdentityVerdict.INSUFFICIENT_DATA -> MaterialTheme.colorScheme.outline
    }
    val icon = when (report.verdict) {
        IdentityVerdict.OK -> Icons.Default.CheckCircle
        IdentityVerdict.ATTENTION -> Icons.Default.Warning
        IdentityVerdict.SUSPICIOUS -> Icons.Default.Error
        IdentityVerdict.INSUFFICIENT_DATA -> Icons.Default.Info
    }
    val (title, text) = when (report.verdict) {
        IdentityVerdict.OK -> R.string.id_verdict_ok to R.string.id_verdict_ok_text
        IdentityVerdict.ATTENTION -> R.string.id_verdict_attention to R.string.id_verdict_attention_text
        IdentityVerdict.SUSPICIOUS -> R.string.id_verdict_suspicious to R.string.id_verdict_suspicious_text
        IdentityVerdict.INSUFFICIENT_DATA -> R.string.id_verdict_insufficient to R.string.id_verdict_insufficient_text
    }
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.12f))) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, tint = color, modifier = Modifier.size(32.dp))
                Spacer(Modifier.width(12.dp))
                Text(stringResource(title), style = MaterialTheme.typography.titleLarge, color = color, fontWeight = FontWeight.Bold)
            }
            Text(stringResource(text), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

@Composable
private fun VinCard(vin: String) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.id_vin_card), style = MaterialTheme.typography.labelLarge)
            Text(vin, style = MaterialTheme.typography.titleMedium, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
            InfoRow(stringResource(R.string.id_manufacturer), VinDecoder.manufacturer(vin) ?: stringResource(R.string.id_unknown))
            InfoRow(
                stringResource(R.string.id_model_year),
                VinDecoder.modelYear(vin, Calendar.getInstance().get(Calendar.YEAR))?.toString() ?: stringResource(R.string.id_unknown),
            )
        }
    }
}

@Composable
private fun EcuIdentityCard(id: EcuIdentity, referenceVin: String?) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            val name = id.type?.let { stringResource(it.nameRes) } ?: stringResource(R.string.id_unknown_module)
            Text(name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.id_address, id.address), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
            if (!id.responded) {
                Text(stringResource(R.string.id_no_response), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                return@Column
            }
            val vin = id.vin
            if (vin == null) {
                Text(stringResource(R.string.id_no_vin), style = MaterialTheme.typography.bodySmall)
            } else {
                val same = referenceVin != null && !VinDecoder.isBlank(vin) && VinDecoder.sameVehicle(referenceVin, vin)
                val color = if (same) OkColor else MaterialTheme.colorScheme.error
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (same) Icons.Default.CheckCircle else Icons.Default.Error, null, tint = color, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "${stringResource(R.string.id_vin)}: ${vin.ifEmpty { "—" }} · " +
                            stringResource(if (same) R.string.id_vin_same else R.string.id_vin_other),
                        style = MaterialTheme.typography.bodySmall,
                        color = color,
                    )
                }
            }
            id.ecuName?.let { InfoRow(stringResource(R.string.id_ecu_name), it) }
            if (id.calIds.isNotEmpty()) InfoRow(stringResource(R.string.id_calid), id.calIds.joinToString(", "))
            if (id.cvns.isNotEmpty()) InfoRow(stringResource(R.string.id_cvn), id.cvns.joinToString(", "))
            id.details.forEach { (field, value) -> InfoRow(stringResource(field.labelRes), value) }
        }
    }
}
