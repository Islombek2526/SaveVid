package uz.avtodiag.obd.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uz.avtodiag.obd.R
import uz.avtodiag.obd.care.data.ExportService
import uz.avtodiag.obd.care.data.Sheet
import uz.avtodiag.obd.care.data.XCell
import uz.avtodiag.obd.care.data.XlsxWriter
import uz.avtodiag.obd.care.ui.LineChart
import uz.avtodiag.obd.care.ui.LinePoint
import uz.avtodiag.obd.connection.ConnectionManager
import uz.avtodiag.obd.connection.ConnectionState
import uz.avtodiag.obd.data.settings.SettingsRepository
import uz.avtodiag.obd.modules.VehicleProfiles
import uz.avtodiag.obd.obd.EngineContext
import uz.avtodiag.obd.obd.EngineNorms
import uz.avtodiag.obd.obd.Norm
import uz.avtodiag.obd.obd.NormStatus
import uz.avtodiag.obd.obd.ObdPids
import uz.avtodiag.obd.obd.PidDef
import uz.avtodiag.obd.obd.rangeText
import uz.avtodiag.obd.report.ReportSharer
import uz.avtodiag.obd.ui.ObdViewModel
import uz.avtodiag.obd.ui.components.NotConnectedPlaceholder
import uz.avtodiag.obd.ui.components.unitLabel
import uz.avtodiag.obd.ui.theme.OkColor
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject

/** Jonli ko'rsatkichning bitta o'lchovi: vaqt (ms) va qiymat. */
data class LiveSample(val t: Long, val v: Float)

/** Yozuvning bitta qatori: shu so'rov siklida o'qilgan ko'rsatkichlar. */
class LiveRow(val t: Long, val values: Map<Int, Float>)

data class LiveUi(
    val loading: Boolean = true,
    val pids: List<PidDef> = emptyList(),
    val values: Map<Int, Float> = emptyMap(),
    val norms: Map<Int, Norm> = emptyMap(),
    /** Grafigi ochilgan ko'rsatkich va uning oxirgi [LiveData.WINDOW_MS] dagi qiymatlari. */
    val selected: Int? = null,
    val series: List<LiveSample> = emptyList(),
    val recording: Boolean = false,
    val recordStart: Long = 0L,
    val recordRows: Int = 0,
    val limitReached: Boolean = false,
    val exporting: Boolean = false,
    val ready: File? = null,
    val failed: Boolean = false,
)

/** Yozuv va grafik chegaralari hamda Excel faylini tuzish (sinov uchun alohida). */
object LiveData {
    /** Grafikda ko'rinadigan oyna: oxirgi 5 daqiqa. */
    const val WINDOW_MS = 5 * 60_000L
    const val MAX_SAMPLES = 3_000
    /** Yozuv chegarasi: ~1 soat (sekundiga bir necha sikl). */
    const val MAX_ROWS = 20_000

    /** Oynadan chiqqan va ortiqcha o'lchovlarni olib tashlaydi. */
    fun prune(q: ArrayDeque<LiveSample>, now: Long) {
        while (q.isNotEmpty() && (q.size > MAX_SAMPLES || now - q.first().t > WINDOW_MS)) q.removeFirst()
    }

    /**
     * Har bir qator — bitta sikl. Faqat yozuvda uchragan ko'rsatkichlar ustun bo'ladi;
     * siklda o'qilmagan ko'rsatkich katagi bo'sh qoladi (eski qiymat takrorlanmaydi).
     */
    fun sheet(records: List<LiveRow>, pids: List<PidDef>, labels: Map<Int, String>, name: String, timeHeader: String, secondsHeader: String, zone: ZoneId): Sheet {
        val used = records.flatMapTo(HashSet()) { it.values.keys }
        val cols = pids.filter { it.pid in used }
        val clock = DateTimeFormatter.ofPattern("HH:mm:ss.SSS").withZone(zone)
        val t0 = records.firstOrNull()?.t ?: 0L
        return Sheet(name).apply {
            freeze = true
            widths(14.0, 10.0, *DoubleArray(cols.size) { 18.0 })
            row(XCell.Bold(timeHeader), XCell.Bold(secondsHeader), *cols.map { XCell.Bold(labels[it.pid] ?: it.hex) }.toTypedArray())
            for (r in records) {
                val cells = ArrayList<XCell>(cols.size + 2)
                cells += XCell.Text(clock.format(Instant.ofEpochMilli(r.t)))
                cells += XCell.Dec((r.t - t0) / 1000.0)
                cols.forEach { c -> cells += r.values[c.pid]?.let { XCell.Dec(it.toDouble()) } ?: XCell.Empty }
                this.rows += cells
            }
        }
    }

    fun fileName(start: Long, zone: ZoneId): String =
        "AvtoDiag_live_" + DateTimeFormatter.ofPattern("yyyy-MM-dd_HHmmss").withZone(zone).format(Instant.ofEpochMilli(start)) + ".xlsx"
}

@HiltViewModel
class LiveDataViewModel @Inject constructor(
    connection: ConnectionManager,
    private val settings: SettingsRepository,
    private val export: ExportService,
) : ObdViewModel(connection) {
    private val _ui = MutableStateFlow(LiveUi())
    val ui = _ui.asStateFlow()
    private var job: Job? = null
    // Faqat asosiy oqimda o'zgartiriladi (viewModelScope).
    private val history = HashMap<Int, ArrayDeque<LiveSample>>()
    private val rows = ArrayList<LiveRow>()

    fun start() {
        if (job?.isActive == true) return
        job = viewModelScope.launch {
            val supported = withObd { it.supportedPids() } ?: return@launch
            val pids = ObdPids.DEFAULT_LIVE.filter { it in supported }.mapNotNull { ObdPids.BY_PID[it] } +
                ObdPids.ALL.filter { it.pid in supported && it.pid !in ObdPids.DEFAULT_LIVE }
            val s = settings.current()
            val displacement = if (s.displacementL > 0) s.displacementL else VehicleProfiles.byId(s.vehicleProfileId).engineL
            val norms = EngineNorms.forEngine(displacement).associateBy { it.pid }
            _ui.update { it.copy(loading = false, pids = pids, norms = norms) }
            // tez o'zgaruvchilar (RPM, tezlik) va grafigi ochilgani har siklda, qolganlari har 5-siklda
            val fast = setOf(0x0C, 0x0D, 0x11, 0x04, 0x0B, 0x10, 0x49, 0x45)
            var cycle = 0
            val cycleValues = HashMap<Int, Float>()
            while (isActive && connection.obd != null) {
                cycleValues.clear()
                for (def in pids) {
                    if (def.pid !in fast && def.pid != _ui.value.selected && cycle % 5 != 0) continue
                    val v = withObd { it.readPid(def) } ?: continue
                    onValue(def.pid, System.currentTimeMillis(), v)
                    cycleValues[def.pid] = v
                }
                if (_ui.value.recording && cycleValues.isNotEmpty()) addRow(LiveRow(System.currentTimeMillis(), HashMap(cycleValues)))
                cycle++
                delay(50)
            }
        }
    }

    private fun onValue(pid: Int, t: Long, v: Float) {
        val q = history.getOrPut(pid) { ArrayDeque() }
        q.addLast(LiveSample(t, v))
        LiveData.prune(q, t)
        _ui.update { s -> s.copy(values = s.values + (pid to v), series = if (s.selected == pid) q.toList() else s.series) }
    }

    fun stop() {
        job?.cancel()
        job = null
    }

    fun select(pid: Int?) = _ui.update { it.copy(selected = pid, series = pid?.let { p -> history[p]?.toList() }.orEmpty()) }

    fun startRecording() {
        rows.clear()
        _ui.update { it.copy(recording = true, recordStart = System.currentTimeMillis(), recordRows = 0, limitReached = false) }
    }

    fun stopRecording() = _ui.update { it.copy(recording = false) }

    fun discardRecording() {
        rows.clear()
        _ui.update { it.copy(recording = false, recordRows = 0, limitReached = false) }
    }

    private fun addRow(row: LiveRow) {
        rows += row
        val full = rows.size >= LiveData.MAX_ROWS
        _ui.update { it.copy(recordRows = rows.size, recording = !full, limitReached = full) }
    }

    /** Yozuvni Excel fayliga yozadi; tayyor bo'lgach [LiveUi.ready] orqali ulashiladi. */
    fun exportRecording(labels: Map<Int, String>, sheetName: String, timeHeader: String, secondsHeader: String) {
        if (rows.isEmpty() || _ui.value.exporting) return
        val snapshot = rows.toList()
        val pids = _ui.value.pids
        val start = _ui.value.recordStart
        _ui.update { it.copy(exporting = true, failed = false) }
        viewModelScope.launch {
            val file = runCatching {
                withContext(Dispatchers.IO) {
                    val zone = ZoneId.systemDefault()
                    val sheet = LiveData.sheet(snapshot, pids, labels, sheetName, timeHeader, secondsHeader, zone)
                    File(export.exportDir(), LiveData.fileName(start, zone)).also { f ->
                        f.outputStream().use { XlsxWriter.write(it, listOf(sheet)) }
                    }
                }
            }.getOrNull()
            _ui.update { it.copy(exporting = false, ready = file, failed = file == null) }
        }
    }

    fun consumeReady() = _ui.update { it.copy(ready = null, failed = false) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveDataScreen(onBack: () -> Unit, onConnect: () -> Unit, vm: LiveDataViewModel = hiltViewModel()) {
    val state by vm.connectionState.collectAsStateWithLifecycle()
    val ui by vm.ui.collectAsStateWithLifecycle()
    val connected = state is ConnectionState.Connected
    val context = LocalContext.current
    val res = LocalResources.current

    DisposableEffect(connected) {
        if (connected) vm.start()
        onDispose { vm.stop() }
    }

    LaunchedEffect(ui.ready) {
        ui.ready?.let { f ->
            ReportSharer.shareFile(context, f, ExportService.MIME_XLSX, res.getString(R.string.live_share_title))
            vm.consumeReady()
        }
    }

    // Ustun sarlavhalari ilova tilida: "Nomi (birlik)"
    val labels = ui.pids.associate { def ->
        val unit = unitLabel(def.unit)
        def.pid to (stringResource(def.nameRes) + if (unit.isBlank()) "" else " ($unit)")
    }
    val export = {
        vm.exportRecording(labels, res.getString(R.string.live_sheet), res.getString(R.string.live_col_time), res.getString(R.string.live_col_seconds))
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.live_title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) } },
                actions = {
                    if (connected && !ui.loading && ui.pids.isNotEmpty()) {
                        if (ui.recording) {
                            IconButton(onClick = vm::stopRecording) { Icon(Icons.Default.Stop, stringResource(R.string.live_stop)) }
                        } else if (ui.recordRows == 0) {
                            IconButton(onClick = vm::startRecording) {
                                Icon(Icons.Default.FiberManualRecord, stringResource(R.string.live_record), tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                },
            )
        },
    ) { padding ->
        if (!connected && ui.recordRows == 0) {
            Column(Modifier.padding(padding)) { NotConnectedPlaceholder(onConnect) }
            return@Scaffold
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(160.dp),
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (ui.recording || ui.recordRows > 0) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    RecordCard(ui, onStop = vm::stopRecording, onShare = export, onDiscard = vm::discardRecording)
                }
            }
            if (!connected) {
                item(span = { GridItemSpan(maxLineSpan) }) { NotConnectedPlaceholder(onConnect) }
                return@LazyVerticalGrid
            }
            if (ui.loading) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column {
                        Text(stringResource(R.string.live_loading))
                        LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
                    }
                }
            } else if (ui.pids.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) { Text(stringResource(R.string.live_no_pids)) }
            } else {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(stringResource(R.string.live_tap_hint), style = MaterialTheme.typography.bodySmall)
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(stringResource(R.string.norm_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
            }
            val ctx = EngineContext.of(ui.values)
            items(ui.pids, key = { it.pid }) { def ->
                PidTile(def, ui.values[def.pid], ui.norms[def.pid], ctx) { vm.select(def.pid) }
            }
        }
    }

    ui.selected?.let { pid ->
        ui.pids.firstOrNull { it.pid == pid }?.let { def ->
            GraphSheet(def, ui.series, ui.norms[pid], onDismiss = { vm.select(null) })
        }
    }
}

@Composable
private fun RecordCard(ui: LiveUi, onStop: () -> Unit, onShare: () -> Unit, onDiscard: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            if (ui.recording) {
                // Har yangi qator qayta chizadi — soniya hisoblagichi qatorlar bilan birga yangilanadi
                val sec = ((System.currentTimeMillis() - ui.recordStart) / 1000).coerceAtLeast(0)
                val time = "%d:%02d".format(sec / 60, sec % 60)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.FiberManualRecord, null, tint = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.live_recording, time, ui.recordRows), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    TextButton(onClick = onStop) { Text(stringResource(R.string.live_stop)) }
                }
            } else {
                Text(stringResource(R.string.live_recorded, ui.recordRows), style = MaterialTheme.typography.titleSmall)
                if (ui.limitReached) Text(stringResource(R.string.live_record_limit), style = MaterialTheme.typography.bodySmall)
                Text(stringResource(R.string.live_record_note), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
                if (ui.failed) Text(stringResource(R.string.live_export_failed), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = onShare, enabled = !ui.exporting) { Text(stringResource(R.string.live_share_excel)) }
                    OutlinedButton(onClick = onDiscard, enabled = !ui.exporting) { Text(stringResource(R.string.live_discard)) }
                    if (ui.exporting) CircularProgressIndicator(Modifier.padding(start = 4.dp).size(24.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GraphSheet(def: PidDef, series: List<LiveSample>, norm: Norm?, onDismiss: () -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var frozen by remember { mutableStateOf<List<LiveSample>?>(null) }
    val shown = frozen ?: series
    val unit = unitLabel(def.unit)
    val name = stringResource(def.nameRes)
    val fmt: (Double) -> String = { v -> "%.${def.decimals}f".format(v) + if (unit.isBlank()) "" else " $unit" }
    val clock = remember { DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault()) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).navigationBarsPadding()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(name, style = MaterialTheme.typography.titleLarge)
                    Text(stringResource(R.string.live_window), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                }
                IconButton(onClick = { frozen = if (frozen == null) series else null }) {
                    if (frozen == null) Icon(Icons.Default.Pause, stringResource(R.string.live_pause))
                    else Icon(Icons.Default.PlayArrow, stringResource(R.string.live_resume))
                }
            }
            if (shown.size < 2) {
                Text(stringResource(R.string.chart_no_data), modifier = Modifier.padding(vertical = 24.dp))
            } else {
                val t0 = shown.first().t
                val points = shown.map { LinePoint((it.t - t0) / 1000.0, it.v.toDouble(), clock.format(Instant.ofEpochMilli(it.t))) }
                val values = shown.map { it.v }
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Stat(stringResource(R.string.live_now), fmt(values.last().toDouble()))
                    Stat(stringResource(R.string.live_min), fmt(values.min().toDouble()))
                    Stat(stringResource(R.string.live_max), fmt(values.max().toDouble()))
                    Stat(stringResource(R.string.live_avg), fmt(values.average()))
                }
                LineChart(points = points, valueText = fmt, height = 220.dp, description = stringResource(R.string.live_graph_desc, name))
                if (frozen != null) Text(stringResource(R.string.live_paused_hint), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
            }
            norm?.let { n ->
                Text(
                    stringResource(R.string.norm_label, n.rangeText(def.decimals)) + " · " + stringResource(n.condition.labelRes),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 8.dp),
                )
                n.hintRes?.let { Text(stringResource(it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline) }
            }
            TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End).padding(vertical = 8.dp)) { Text(stringResource(R.string.action_close)) }
        }
    }
}

@Composable
private fun Stat(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
        Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun PidTile(def: PidDef, value: Float?, norm: Norm?, ctx: EngineContext, onClick: () -> Unit) {
    val status = if (norm != null && value != null) EngineNorms.evaluate(norm, value, ctx) else null
    val statusColor = when (status) {
        NormStatus.OK -> OkColor
        NormStatus.LOW, NormStatus.HIGH -> MaterialTheme.colorScheme.error
        else -> null
    }
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        border = statusColor?.let { BorderStroke(2.dp, it) },
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(stringResource(def.nameRes), style = MaterialTheme.typography.labelMedium, maxLines = 2)
            Text(
                value?.let { "%.${def.decimals}f".format(it) } ?: "—",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(unitLabel(def.unit), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
            val progress = value?.let { ((it - def.min) / (def.max - def.min)).coerceIn(0f, 1f) } ?: 0f
            LinearProgressIndicator(
                progress = { progress },
                color = statusColor ?: MaterialTheme.colorScheme.primary,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            )
            norm?.let { n ->
                Text(
                    stringResource(R.string.norm_label, n.rangeText(def.decimals)) + " · " + stringResource(n.condition.labelRes),
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(top = 4.dp),
                )
                status?.let { st ->
                    val res = when (st) {
                        NormStatus.OK -> R.string.norm_status_ok
                        NormStatus.LOW -> R.string.norm_status_low
                        NormStatus.HIGH -> R.string.norm_status_high
                        else -> R.string.norm_status_na
                    }
                    if (st != NormStatus.INFO) Text(stringResource(res), style = MaterialTheme.typography.labelSmall, color = statusColor ?: MaterialTheme.colorScheme.outline, fontWeight = FontWeight.Bold)
                }
                n.hintRes?.let { Text(stringResource(it), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline) }
            }
        }
    }
}
