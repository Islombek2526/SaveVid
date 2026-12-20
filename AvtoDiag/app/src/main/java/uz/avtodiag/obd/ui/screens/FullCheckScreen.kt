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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardType
import uz.avtodiag.obd.ui.components.unitLabel
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uz.avtodiag.obd.R
import uz.avtodiag.obd.data.VehicleSession
import uz.avtodiag.obd.connection.ConnectionManager
import uz.avtodiag.obd.connection.ConnectionState
import uz.avtodiag.obd.data.FingerprintRepository
import uz.avtodiag.obd.data.HistoryRepository
import uz.avtodiag.obd.data.OdometerRepository
import uz.avtodiag.obd.data.settings.SettingsRepository
import uz.avtodiag.obd.modules.CanBus
import uz.avtodiag.obd.ui.components.rejectedText
import uz.avtodiag.obd.data.db.OdometerReadingEntity
import uz.avtodiag.obd.obd.VinDecoder
import uz.avtodiag.obd.modules.ModuleType
import uz.avtodiag.obd.modules.ModuleResult
import uz.avtodiag.obd.modules.VehicleProfiles
import uz.avtodiag.obd.obd.Dtc
import uz.avtodiag.obd.obd.EcuIdentity
import uz.avtodiag.obd.obd.EngineHealth
import uz.avtodiag.obd.obd.EngineNorms
import uz.avtodiag.obd.obd.MisfireAnalyzer
import uz.avtodiag.obd.obd.MisfireResult
import uz.avtodiag.obd.obd.Finding
import uz.avtodiag.obd.obd.IdentityAnalyzer
import uz.avtodiag.obd.obd.IdentityReport
import uz.avtodiag.obd.obd.IdentityVerdict
import uz.avtodiag.obd.obd.NormResult
import uz.avtodiag.obd.obd.NormStatus
import uz.avtodiag.obd.obd.ObdPids
import uz.avtodiag.obd.obd.ObdService
import uz.avtodiag.obd.obd.OdometerAnalyzer
import uz.avtodiag.obd.obd.OdometerReport
import uz.avtodiag.obd.obd.OdometerSources
import uz.avtodiag.obd.obd.OdometerVerdict
import uz.avtodiag.obd.obd.PidValue
import uz.avtodiag.obd.obd.ReadinessStatus
import uz.avtodiag.obd.obd.rangeText
import uz.avtodiag.obd.obd.Severity
import uz.avtodiag.obd.report.PdfReportGenerator
import uz.avtodiag.obd.report.ReportData
import uz.avtodiag.obd.report.ReportSharer
import uz.avtodiag.obd.ui.ObdViewModel
import uz.avtodiag.obd.ui.components.DtcCard
import uz.avtodiag.obd.ui.components.FindingRow
import uz.avtodiag.obd.ui.components.InfoRow
import uz.avtodiag.obd.ui.components.NotConnectedPlaceholder
import uz.avtodiag.obd.ui.components.SectionTitle
import uz.avtodiag.obd.ui.theme.OkColor
import uz.avtodiag.obd.ui.theme.WarningColor
import javax.inject.Inject

/** Salt yurishda o'lchanadigan PID'lar. */
private val LIVE_PIDS = listOf(0x0C, 0x0D, 0x05, 0x06, 0x07, 0x0B, 0x10, 0x04, 0x0E, 0x11, 0x14, 0x15, 0x42, 0x44, 0x0F, 0x5C, 0x33)

data class FullCheckResult(
    /** Model nomi (PDF hisobot uchun). */
    val vehicleName: String? = null,
    val vin: String? = null,
    val voltage: String? = null,
    val milOn: Boolean? = null,
    val engineDtcs: List<Dtc> = emptyList(),
    /** Dvigatel bloki xato kodlari so'roviga javob bermadi — [engineDtcs] bo'sh, lekin bu "xato yo'q" degani emas. */
    val engineDtcsUnknown: Boolean = false,
    val freezeCause: String? = null,
    val freezeFrame: List<PidValue> = emptyList(),
    val readiness: ReadinessStatus? = null,
    val idleSamples: List<Map<Int, Float>> = emptyList(),
    val highSamples: List<Map<Int, Float>>? = null,
    val live: List<NormResult> = emptyList(),
    val health: List<Finding> = emptyList(),
    val modules: List<ModuleResult> = emptyList(),
    val odometerSources: OdometerSources? = null,
    val odometer: OdometerReport? = null,
    val identities: List<EcuIdentity> = emptyList(),
    val identity: IdentityReport? = null,
    /** Kuzov bloki va panel sekin GMLAN shinasida (oddiy ELM327 ko'rmaydi). */
    val lowSpeedBody: Boolean = false,
    /** Silindrlar bo'yicha yonmaslik (Mode 06) — xulosasi [health] ichida. */
    val misfire: MisfireResult? = null,
) {
    val moduleDtcs: List<Dtc> get() = modules.filterIsInstance<ModuleResult.Ok>().flatMap { it.dtcs }

    /** Muammolar soni: xatolar, me'yordan chiqqan ko'rsatkichlar, ogohlantirishlar. */
    val issueCount: Int
        get() = engineDtcs.size + moduleDtcs.size + (if (engineDtcsUnknown) 1 else 0) +
            live.count { it.status == NormStatus.LOW || it.status == NormStatus.HIGH } +
            health.count { it.severity == Severity.WARNING || it.severity == Severity.HIGH } +
            (if (odometer?.verdict == OdometerVerdict.SUSPICIOUS || odometer?.verdict == OdometerVerdict.LIKELY_ROLLED_BACK) 1 else 0) +
            (if (identity?.verdict == IdentityVerdict.SUSPICIOUS) 1 else 0)
}

data class FullCheckUi(
    val running: Boolean = false,
    val stepIndex: Int = 0,
    val stepRes: Int? = null,
    val result: FullCheckResult? = null,
    val highRunning: Boolean = false,
    val highCount: Int = 0,
    val highFailed: Boolean = false,
    /** Oxirgi tekshiruv aloqa uzilgani sababli to'xtatildi. */
    val interrupted: Boolean = false,
)

@HiltViewModel
class FullCheckViewModel @Inject constructor(
    connection: ConnectionManager,
    private val settings: SettingsRepository,
    private val odometerRepo: OdometerRepository,
    private val fingerprints: FingerprintRepository,
    private val history: HistoryRepository,
    private val vehicles: VehicleSession,
) : ObdViewModel(connection) {

    private val _ui = MutableStateFlow(FullCheckUi())
    val ui = _ui.asStateFlow()

    private suspend fun displacement(): Double {
        val s = settings.current()
        return if (s.displacementL > 0) s.displacementL else VehicleProfiles.byId(s.vehicleProfileId).engineL
    }

    private fun step(i: Int, res: Int) = _ui.update { it.copy(stepIndex = i, stepRes = res) }

    private suspend fun sample(pids: List<Int>): Map<Int, Float> {
        val out = mutableMapOf<Int, Float>()
        for (p in pids) {
            val def = ObdPids.BY_PID[p] ?: continue
            withObd { it.readPid(def) }?.let { out[p] = it }
        }
        return out
    }

    /** Aloqa uzildi (yoki o'rtada qayta ulandi): [session] — tekshiruv boshidagi ulanish. */
    private fun lost(session: ObdService?) = !stillConnected(session)

    private fun abort() = _ui.update { it.copy(running = false, stepRes = null, interrupted = true) }

    /** @param dashboardKm asboblar panelidagi probeg (foydalanuvchi kiritadi, ixtiyoriy). */
    fun start(dashboardKm: Double? = null) = viewModelScope.launch {
        if (_ui.value.running) return@launch
        _ui.value = FullCheckUi(running = true)
        val session = connection.obd
        val profile = VehicleProfiles.byId(settings.current().vehicleProfileId)
        var r = FullCheckResult(vehicleName = "${profile.name} (${profile.years})")

        step(1, R.string.fc_step_voltage)
        r = r.copy(vin = withObd { it.readVin() }, voltage = withObd { it.readVoltage() })
        if (lost(session)) return@launch abort()

        step(2, R.string.fc_step_dtc)
        val monitor = withObd { it.readMonitorStatus() }
        // null — aloqa uzildi yoki blok javob bermadi; ikkalasida ham "xato yo'q" deb ko'rsatib bo'lmaydi
        val read = withObd { it.readDtcs() }
        if (read == null && lost(session)) return@launch abort()
        val dtcs = read.orEmpty()
        val (cause, ff) = withObd { it.readFreezeFrame() } ?: (null to emptyList())
        r = r.copy(milOn = monitor?.milOn, engineDtcs = dtcs, engineDtcsUnknown = read == null, freezeCause = cause, freezeFrame = ff)

        step(3, R.string.fc_step_readiness)
        r = r.copy(readiness = withObd { it.readReadiness() })
        if (lost(session)) return@launch abort()

        step(4, R.string.fc_step_live)
        val supported = withObd { it.supportedPids() } ?: emptySet()
        val pids = LIVE_PIDS.filter { it in supported }
        val samples = mutableListOf<Map<Int, Float>>()
        val first = sample(pids)
        samples += first
        if ((first[0x0C] ?: 0f) > 400f) {
            val end = System.currentTimeMillis() + 15_000
            while (System.currentTimeMillis() < end && !lost(session)) samples += sample(pids)
        }
        if (lost(session)) return@launch abort()
        // Silindrlar bo'yicha yonmaslik hisoblagichlari (Mode 06): qo'llab-quvvatlanmasa — shunday deb yoziladi
        val misfire = withObd { it.readMisfire() } ?: MisfireResult(MisfireResult.Status.NO_ANSWER)
        if (lost(session)) return@launch abort()
        val disp = displacement()
        r = r.copy(
            idleSamples = samples,
            live = EngineNorms.evaluateSamples(EngineNorms.forEngine(disp), samples),
            health = EngineHealth.analyze(samples, null, disp, dtcs) + MisfireAnalyzer.findings(misfire),
            misfire = misfire,
        )

        step(5, R.string.fc_step_modules)
        val modules = mutableListOf<ModuleResult>()
        for (m in profile.modules.filter { it.bus == CanBus.HS }) {
            modules += withModules { it.readDtcs(m) } ?: return@launch abort()
        }
        r = r.copy(modules = modules, lowSpeedBody = profile.lowSpeedBody)

        step(6, R.string.fc_step_odometer)
        val sources = OdometerSources(
            ecmKm = withObd { it.readOdometerKm() },
            dashboardKm = dashboardKm,
            previousMaxKm = r.vin?.let { odometerRepo.previousMax(it) },
            ignitionCycles = withObd { it.readIgnitionCycles() },
            engineHours = withObd { it.readEngineHours() },
            kmSinceCleared = withObd { it.readCounter(0x31, 2) },
            minutesSinceCleared = withObd { it.readCounter(0x4E, 2) },
            warmupsSinceCleared = withObd { it.readCounter(0x30, 1) },
        )
        if (lost(session)) return@launch abort()
        r = r.copy(odometerSources = sources, odometer = OdometerAnalyzer.analyze(sources))

        step(7, R.string.fc_step_identity)
        val ids = withObd { it.readObdIdentities() } ?: return@launch abort()
        val validVin = r.vin?.takeIf { VinDecoder.isValidFormat(it) }
        r = r.copy(identities = ids, identity = IdentityAnalyzer.analyze(ids, validVin?.let { fingerprints.latest(it) } ?: emptyMap()))

        // Keyingi tekshiruvlar solishtirishi uchun: probeg va proshivka izi (faqat to'liq tekshiruvdan keyin)
        val now = System.currentTimeMillis()
        if (validVin != null) {
            if (sources.ecmKm != null || dashboardKm != null) {
                odometerRepo.save(OdometerReadingEntity(0, validVin, now, sources.ecmKm, dashboardKm, sources.ignitionCycles, sources.engineHours))
            }
            fingerprints.save(validVin, ids, now)
        }
        // Dvigatel xatolari noma'lum bo'lsa — tarixga "xatosiz" yozuv tushmasligi uchun saqlanmaydi
        if (!r.engineDtcsUnknown) {
            history.saveScan(dtcs + r.moduleDtcs, r.vin, connection.obd?.info?.protocolName, profile.id, monitor?.milOn == true, "FULL")
        }
        // Texnik xizmat eslatmalari uchun joriy probeg: paneldagi, bo'lmasa blokdagi
        (dashboardKm ?: sources.ecmKm)?.let { vehicles.recordKm(it) }
        _ui.update { it.copy(running = false, stepRes = null, result = r) }
    }

    /** 2500 ayl/min sinovi: 30 soniya ichida kamida 5 ta mos o'lchov yig'iladi. */
    fun runHighRpm() = viewModelScope.launch {
        val r = _ui.value.result ?: return@launch
        _ui.update { it.copy(highRunning = true, highCount = 0, highFailed = false) }
        val session = connection.obd
        val supported = withObd { it.supportedPids() } ?: emptySet()
        val pids = listOf(0x0C, 0x0D, 0x06, 0x07, 0x10, 0x14).filter { it in supported }
        val good = mutableListOf<Map<Int, Float>>()
        val end = System.currentTimeMillis() + 30_000
        while (System.currentTimeMillis() < end && good.size < 10 && !lost(session)) {
            val s = sample(pids)
            if (EngineHealth.isHighRpmSample(s)) {
                good += s
                _ui.update { it.copy(highCount = good.size) }
            } else {
                delay(200)
            }
        }
        if (good.size < 5) {
            _ui.update { it.copy(highRunning = false, highFailed = true) }
            return@launch
        }
        val health = EngineHealth.analyze(r.idleSamples, good, displacement(), r.engineDtcs) +
            (r.misfire?.let { MisfireAnalyzer.findings(it) } ?: emptyList())
        _ui.update { it.copy(highRunning = false, result = r.copy(highSamples = good, health = health)) }
    }

    fun reportData(): ReportData? {
        val r = _ui.value.result ?: return null
        val info = connection.obd?.info
        // Troit xulosasi PDF da o'z bo'limida (silindrlar jadvali bilan) — umumiy ro'yxatda takrorlanmasin
        val misfireFindings = r.misfire?.let { MisfireAnalyzer.findings(it) }.orEmpty()
        return ReportData(
            timestamp = System.currentTimeMillis(),
            vehicleName = r.vehicleName,
            vin = r.vin,
            adapter = info?.elmVersion,
            protocol = info?.protocolName,
            voltage = r.voltage,
            milOn = r.milOn,
            dtcs = r.engineDtcs + r.moduleDtcs,
            engineDtcsUnknown = r.engineDtcsUnknown,
            freezeCause = r.freezeCause,
            freezeFrame = r.freezeFrame,
            readiness = r.readiness,
            odometerSources = r.odometerSources,
            odometerReport = r.odometer,
            identities = r.identities,
            identityReport = r.identity,
            liveChecks = r.live,
            healthFindings = r.health.filterNot { it in misfireFindings },
            misfire = r.misfire,
            scanType = "FULL",
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FullCheckScreen(onBack: () -> Unit, onConnect: () -> Unit, vm: FullCheckViewModel = hiltViewModel()) {
    val state by vm.connectionState.collectAsStateWithLifecycle()
    val ui by vm.ui.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var dashboard by rememberSaveable { mutableStateOf("") }
    var pdfError by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.fc_title)) },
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
            item { Text(stringResource(R.string.fc_intro), style = MaterialTheme.typography.bodySmall) }
            item {
                // Panel probegi: probeg tahlili uchun mustaqil manba va texnik xizmat hisobi uchun joriy km
                OutlinedTextField(
                    value = dashboard,
                    onValueChange = { dashboard = it.filter(Char::isDigit).take(7) },
                    label = { Text(stringResource(R.string.odo_dashboard_label)) },
                    supportingText = { Text(stringResource(R.string.odo_dashboard_hint)) },
                    suffix = { Text(unitLabel("km")) },
                    singleLine = true,
                    enabled = !ui.running,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                Button(
                    onClick = { pdfError = false; vm.start(dashboard.toDoubleOrNull()?.takeIf { it > 0 }) },
                    enabled = !ui.running && !ui.highRunning,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.fc_start))
                }
                if (ui.running) {
                    ui.stepRes?.let { Text(stringResource(R.string.fc_step, ui.stepIndex, 7, stringResource(it)), modifier = Modifier.padding(top = 8.dp)) }
                    LinearProgressIndicator(progress = { ui.stepIndex / 7f }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
                }
                if (ui.interrupted && !ui.running) {
                    Text(stringResource(R.string.fc_interrupted), color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp))
                }
            }
            ui.result?.let { r ->
                item { SummaryCard(r) }
                batterySection(r)
                engineSection(r)
                liveSection(r, ui, vm)
                modulesSection(r)
                otherSections(r)
                item {
                    OutlinedButton(
                        onClick = {
                            val data = vm.reportData() ?: return@OutlinedButton
                            scope.launch {
                                val f = runCatching { withContext(Dispatchers.IO) { PdfReportGenerator(context).generate(data) } }.getOrNull()
                                pdfError = f == null
                                f?.let { ReportSharer.share(context, it) }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Default.PictureAsPdf, null)
                        Text(stringResource(R.string.fc_share), Modifier.padding(start = 8.dp))
                    }
                    if (pdfError) Text(stringResource(R.string.report_error), color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
private fun SummaryCard(r: FullCheckResult) {
    val ok = r.issueCount == 0
    val color = if (ok) OkColor else WarningColor
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.12f))) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (ok) Icons.Default.CheckCircle else Icons.Default.Warning, null, tint = color, modifier = Modifier.size(32.dp))
            Spacer(Modifier.width(12.dp))
            Text(
                if (ok) stringResource(R.string.fc_summary_ok) else stringResource(R.string.fc_summary_issues, r.issueCount),
                style = MaterialTheme.typography.titleLarge, color = color, fontWeight = FontWeight.Bold,
            )
        }
    }
}

private fun LazyListScope.batterySection(r: FullCheckResult) {
    item { SectionTitle(stringResource(R.string.fc_section_battery)) }
    item {
        Column {
            InfoRow(stringResource(R.string.label_voltage), r.voltage ?: "—")
            Text(stringResource(R.string.guide_voltage_text), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
        }
    }
}

private fun LazyListScope.engineSection(r: FullCheckResult) {
    item { SectionTitle(stringResource(R.string.fc_step_dtc)) }
    r.milOn?.let { mil ->
        item {
            Text(
                stringResource(R.string.fc_mil, stringResource(if (mil) R.string.fc_on else R.string.fc_off)),
                color = if (mil) MaterialTheme.colorScheme.error else OkColor, fontWeight = FontWeight.Bold,
            )
        }
    }
    when {
        r.engineDtcsUnknown -> item { Text(stringResource(R.string.dtc_no_answer), color = MaterialTheme.colorScheme.error) }
        r.engineDtcs.isEmpty() -> item { Text(stringResource(R.string.no_dtcs), color = OkColor) }
    }
    items(r.engineDtcs) { DtcCard(it) }
    r.readiness?.let { rd ->
        item { SectionTitle(stringResource(R.string.fc_step_readiness)) }
        item {
            Column {
                Text(stringResource(if (rd.ready) R.string.ready_yes else R.string.ready_no), color = if (rd.ready) OkColor else WarningColor, fontWeight = FontWeight.Bold)
                InfoRow(stringResource(R.string.ready_incomplete), "${rd.incompleteCount} / ${rd.supportedMonitors.size}")
            }
        }
    }
}

private fun LazyListScope.liveSection(r: FullCheckResult, ui: FullCheckUi, vm: FullCheckViewModel) {
    item { SectionTitle(stringResource(R.string.fc_live_title)) }
    item { Text(stringResource(R.string.norm_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline) }
    items(r.live, key = { "live_" + it.pid }) { LiveRow(it) }
    item { SectionTitle(stringResource(R.string.eh_title)) }
    items(r.health) { FindingRow(it) }
    if (r.highSamples == null && r.idleSamples.any { (it[0x0C] ?: 0f) > 400f }) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.fc_2500_hint), style = MaterialTheme.typography.bodySmall)
                OutlinedButton(onClick = { vm.runHighRpm() }, enabled = !ui.highRunning && !ui.running) { Text(stringResource(R.string.fc_2500)) }
                if (ui.highRunning) {
                    Text(stringResource(R.string.fc_2500_waiting, ui.highCount))
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
                if (ui.highFailed) Text(stringResource(R.string.fc_2500_failed), color = MaterialTheme.colorScheme.error)
            }
        }
    }
    item { Text(stringResource(R.string.eh_disclaimer), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline) }
}

@Composable
private fun LiveRow(n: NormResult) {
    val def = ObdPids.BY_PID[n.pid] ?: return
    val color = when (n.status) {
        NormStatus.OK -> OkColor
        NormStatus.LOW, NormStatus.HIGH -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.outline
    }
    val statusRes = when (n.status) {
        NormStatus.OK -> R.string.norm_status_ok
        NormStatus.LOW -> R.string.norm_status_low
        NormStatus.HIGH -> R.string.norm_status_high
        else -> R.string.norm_status_na
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(def.nameRes), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Text("%.${def.decimals}f %s".format(n.value, unitLabel(def.unit)), fontWeight = FontWeight.Bold, color = color)
            }
            Text(
                stringResource(R.string.norm_label, n.norm.rangeText(def.decimals)) + " · " + stringResource(n.norm.condition.labelRes) +
                    (if (n.status != NormStatus.INFO) " · " + stringResource(statusRes) else ""),
                style = MaterialTheme.typography.labelSmall, color = color,
            )
            if (n.status == NormStatus.LOW || n.status == NormStatus.HIGH || n.status == NormStatus.INFO) {
                n.norm.hintRes?.let { Text(stringResource(it), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline) }
            }
        }
    }
}

private fun LazyListScope.modulesSection(r: FullCheckResult) {
    item { SectionTitle(stringResource(R.string.fc_step_modules)) }
    if (r.modules.isEmpty()) {
        item { Text(stringResource(R.string.fc_modules_empty), style = MaterialTheme.typography.bodySmall) }
        return
    }
    // Har bir blok holati: xato yo'q / xatolar / javob bermadi / rad etdi
    r.modules.forEach { m ->
        item(key = "m_" + m.module.key) { ModuleStatus(m, r.lowSpeedBody) }
        if (m is ModuleResult.Ok) items(m.dtcs) { DtcCard(it) }
    }
}

@Composable
private fun ModuleStatus(m: ModuleResult, lowSpeedBody: Boolean) {
    val outline = MaterialTheme.colorScheme.outline
    val (text, color) = when (m) {
        is ModuleResult.Ok ->
            if (m.dtcs.isEmpty()) stringResource(R.string.no_dtcs) to OkColor
            else stringResource(R.string.dtc_count, m.dtcs.size) to MaterialTheme.colorScheme.error
        is ModuleResult.NoResponse ->
            if (lowSpeedBody && m.module.type in LOW_SPEED_TYPES) stringResource(R.string.fc_modules_lowspeed) to outline
            else stringResource(R.string.module_no_response) to outline
        is ModuleResult.Rejected -> rejectedText(m.nrc) to WarningColor
        is ModuleResult.Failed -> m.message to WarningColor
    }
    Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Text(stringResource(m.module.type.nameRes), fontWeight = FontWeight.Bold)
        Text(text, color = color, style = MaterialTheme.typography.bodySmall)
    }
}

/** Sekin GMLAN shinasidagi bloklar (Spark, Cobalt va boshqalarda). */
private val LOW_SPEED_TYPES = setOf(ModuleType.BODY, ModuleType.INSTRUMENT)

private fun LazyListScope.otherSections(r: FullCheckResult) {
    r.odometer?.let { o ->
        item { SectionTitle(stringResource(R.string.fc_step_odometer)) }
        item {
            val (res, color) = when (o.verdict) {
                OdometerVerdict.OK -> R.string.odo_verdict_ok to OkColor
                OdometerVerdict.SUSPICIOUS -> R.string.odo_verdict_suspicious to WarningColor
                OdometerVerdict.LIKELY_ROLLED_BACK -> R.string.odo_verdict_rolled to MaterialTheme.colorScheme.error
                OdometerVerdict.INSUFFICIENT_DATA -> R.string.odo_verdict_insufficient to MaterialTheme.colorScheme.outline
            }
            Text(stringResource(res), color = color, fontWeight = FontWeight.Bold)
        }
        items(o.findings.filter { it.severity != Severity.INFO }) { FindingRow(it) }
    }
    r.identity?.let { id ->
        item { SectionTitle(stringResource(R.string.fc_step_identity)) }
        item {
            val (res, color) = when (id.verdict) {
                IdentityVerdict.OK -> R.string.id_verdict_ok to OkColor
                IdentityVerdict.ATTENTION -> R.string.id_verdict_attention to WarningColor
                IdentityVerdict.SUSPICIOUS -> R.string.id_verdict_suspicious to MaterialTheme.colorScheme.error
                IdentityVerdict.INSUFFICIENT_DATA -> R.string.id_verdict_insufficient to MaterialTheme.colorScheme.outline
            }
            Text(stringResource(res), color = color, fontWeight = FontWeight.Bold)
        }
        items(id.findings) { FindingRow(it) }
    }
}
