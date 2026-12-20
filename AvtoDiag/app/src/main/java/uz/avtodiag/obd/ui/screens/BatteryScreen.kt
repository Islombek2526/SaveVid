package uz.avtodiag.obd.ui.screens

import android.os.SystemClock
import androidx.annotation.StringRes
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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import uz.avtodiag.obd.R
import uz.avtodiag.obd.care.data.CarePrefs
import uz.avtodiag.obd.care.data.GarageRepository
import uz.avtodiag.obd.connection.ConnectionManager
import uz.avtodiag.obd.connection.ConnectionState
import uz.avtodiag.obd.obd.BatteryRecord
import uz.avtodiag.obd.obd.BatteryRules
import uz.avtodiag.obd.obd.BatteryStep
import uz.avtodiag.obd.obd.BatteryVerdict
import uz.avtodiag.obd.obd.ObdPids
import uz.avtodiag.obd.ui.ObdViewModel
import uz.avtodiag.obd.ui.components.NotConnectedPlaceholder
import uz.avtodiag.obd.ui.theme.OkColor
import uz.avtodiag.obd.ui.theme.WarningColor
import java.text.DateFormat
import java.util.Date
import javax.inject.Inject

/** Bitta bosqich holati. [problem] — o'lchash sharoiti noto'g'ri (natija baholanmaydi). */
data class StepState(
    val running: Boolean = false,
    val countdown: Int? = null,
    val volts: Double? = null,
    val verdict: BatteryVerdict? = null,
    val rpm: Int? = null,
    @param:StringRes val problem: Int? = null,
) {
    /** Saqlashga yaroqli qiymat: sharoit to'g'ri bo'lgan o'lchov. */
    val valid: Double? get() = volts?.takeIf { problem == null && verdict != null }
}

data class BatteryUi(
    val live: Double? = null,
    val steps: Map<BatteryStep, StepState> = emptyMap(),
    val saved: Boolean = false,
)

@HiltViewModel
class BatteryViewModel @Inject constructor(
    connection: ConnectionManager,
    private val prefs: CarePrefs,
    private val garage: GarageRepository,
) : ObdViewModel(connection) {
    private val _ui = MutableStateFlow(BatteryUi())
    val ui = _ui.asStateFlow()
    val history = prefs.batteryTests.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    private var monitor: Job? = null
    private var stepJob: Job? = null
    private val rpmDef = ObdPids.BY_PID.getValue(0x0C)

    /** Hozirgi kuchlanish har soniyada (bosqich o'lchanayotganda to'xtab turadi). */
    fun startMonitor() {
        if (monitor?.isActive == true) return
        monitor = viewModelScope.launch {
            while (isActive && connection.obd != null) {
                if (stepJob?.isActive != true) {
                    val v = BatteryRules.parseVolts(withObd { it.readVoltage() })
                    _ui.update { it.copy(live = v) }
                }
                delay(1_000)
            }
        }
    }

    fun stopMonitor() {
        monitor?.cancel()
        monitor = null
    }

    private fun set(step: BatteryStep, s: StepState) = _ui.update { it.copy(steps = it.steps + (step to s), saved = false) }

    fun measure(step: BatteryStep) {
        if (stepJob?.isActive == true) return
        stepJob = viewModelScope.launch {
            set(step, StepState(running = true))
            set(step, if (step == BatteryStep.CRANK) crank() else steady(step))
        }
    }

    private suspend fun volts(): Double? = BatteryRules.parseVolts(withObd { it.readVoltage() })

    /** Aylanish (ayl/min) yoki null — dvigatel bloki javob bermadi (kalit o'chiq bo'lsa ham shunday). */
    private suspend fun rpm(): Int? = withObd { it.readPid(rpmDef) }?.toInt()

    private suspend fun steady(step: BatteryStep): StepState {
        val rpm = rpm()
        val running = (rpm ?: 0) > BatteryRules.RUNNING_RPM
        if (step == BatteryStep.REST && running) return StepState(rpm = rpm, problem = R.string.bat_cond_engine_on)
        if (step != BatteryStep.REST && rpm != null && !running) return StepState(rpm = rpm, problem = R.string.bat_cond_engine_off)
        val samples = ArrayList<Double>()
        repeat(SAMPLES) {
            volts()?.let { samples += it }
            delay(150)
        }
        if (samples.isEmpty()) return StepState(problem = R.string.bat_cond_no_voltage)
        val v = samples.average()
        if (step == BatteryStep.REST && v > BatteryRules.SURFACE_CHARGE_V) return StepState(volts = v, rpm = rpm, problem = R.string.bat_cond_surface)
        return StepState(volts = v, verdict = BatteryRules.verdict(step, v), rpm = rpm)
    }

    /**
     * Starter sinovi: 10 soniya davomida imkon qadar tez o'lchab, eng past qiymatni oladi.
     * Dvigatel o't olgani kuchlanish pasayishdan keyin generator darajasiga ko'tarilganidan bilinadi.
     */
    private suspend fun crank(): StepState {
        if ((rpm() ?: 0) > BatteryRules.RUNNING_RPM) return StepState(problem = R.string.bat_cond_engine_on)
        val before = volts() ?: return StepState(problem = R.string.bat_cond_no_voltage)
        var min: Double? = null
        var started = false
        var startedAt = 0L
        val t0 = SystemClock.elapsedRealtime()
        var shown = -1
        while (connection.obd != null) {
            val now = SystemClock.elapsedRealtime()
            if (now - t0 > CRANK_WINDOW_MS || (started && now - startedAt > AFTER_START_MS)) break
            val left = ((CRANK_WINDOW_MS - (now - t0)) / 1000).toInt().coerceAtLeast(0)
            if (left != shown) {
                shown = left
                set(BatteryStep.CRANK, StepState(running = true, countdown = left))
            }
            val v = volts() ?: continue
            if (min == null || v < min) min = v
            if (!started && before - (min ?: v) >= BatteryRules.CRANK_DIP_V && v >= BatteryRules.CHARGING_V) {
                started = true
                startedAt = SystemClock.elapsedRealtime()
            }
        }
        if (!BatteryRules.crankDetected(before, min, started)) return StepState(volts = min, problem = R.string.bat_cond_no_crank)
        val m = min ?: return StepState(problem = R.string.bat_cond_no_voltage)
        return StepState(volts = m, verdict = BatteryRules.verdict(BatteryStep.CRANK, m))
    }

    fun save() {
        val s = _ui.value.steps
        if (s.values.none { it.valid != null }) return
        viewModelScope.launch {
            prefs.addBatteryTest(
                BatteryRecord(
                    at = System.currentTimeMillis(),
                    vehicleId = garage.active.first()?.id,
                    rest = s[BatteryStep.REST]?.valid,
                    crank = s[BatteryStep.CRANK]?.valid,
                    idle = s[BatteryStep.IDLE]?.valid,
                    load = s[BatteryStep.LOAD]?.valid,
                ),
            )
            _ui.update { it.copy(saved = true) }
        }
    }

    fun delete(at: Long) {
        viewModelScope.launch { prefs.deleteBatteryTest(at) }
    }

    private companion object {
        const val SAMPLES = 10
        const val CRANK_WINDOW_MS = 10_000L
        const val AFTER_START_MS = 1_500L
    }
}

private fun volt(v: Double) = "%.2f V".format(v)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BatteryScreen(onBack: () -> Unit, onConnect: () -> Unit, vm: BatteryViewModel = hiltViewModel()) {
    val state by vm.connectionState.collectAsStateWithLifecycle()
    val ui by vm.ui.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val connected = state is ConnectionState.Connected

    DisposableEffect(connected) {
        if (connected) vm.startMonitor()
        onDispose { vm.stopMonitor() }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.bat_title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) } },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!connected) {
                item { NotConnectedPlaceholder(onConnect) }
            } else {
                item {
                    Text(
                        stringResource(R.string.bat_live, ui.live?.let(::volt) ?: "—"),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
            item {
                Text(stringResource(R.string.bat_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
            }
            val busy = ui.steps.values.any { it.running }
            items(BatteryStep.entries) { step ->
                StepCard(
                    step = step,
                    s = ui.steps[step] ?: StepState(),
                    previous = history.firstOrNull { it.value(step) != null },
                    enabled = connected && !busy,
                    onMeasure = { vm.measure(step) },
                )
            }
            if (ui.steps.values.any { it.valid != null }) {
                item {
                    Button(onClick = vm::save, enabled = !ui.saved && !busy, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(if (ui.saved) R.string.bat_saved else R.string.bat_save))
                    }
                }
            }
            item { Text(stringResource(R.string.bat_history), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp)) }
            if (history.isEmpty()) {
                item { Text(stringResource(R.string.bat_history_empty), style = MaterialTheme.typography.bodyMedium) }
            }
            items(history, key = { it.at }) { r -> HistoryRow(r) { vm.delete(r.at) } }
        }
    }
}

@Composable
private fun StepCard(step: BatteryStep, s: StepState, previous: BatteryRecord?, enabled: Boolean, onMeasure: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(step.titleRes), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(step.howRes), style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(step.normRes), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)

            when {
                s.running -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        if (s.countdown != null) stringResource(R.string.bat_crank_now, s.countdown) else stringResource(R.string.bat_measuring),
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
                s.problem != null -> Row {
                    Icon(Icons.Default.Info, null, tint = WarningColor)
                    Spacer(Modifier.width(8.dp))
                    Column {
                        s.volts?.let { Text(stringResource(R.string.bat_result, volt(it)), fontWeight = FontWeight.SemiBold) }
                        Text(stringResource(s.problem), style = MaterialTheme.typography.bodyMedium)
                    }
                }
                s.volts != null && s.verdict != null -> Result(step, s, previous)
            }

            if (!s.running) {
                val label = when {
                    s.volts != null || s.problem != null -> R.string.bat_again
                    step == BatteryStep.CRANK -> R.string.bat_start
                    else -> R.string.bat_measure
                }
                if (s.volts == null && s.problem == null) {
                    Button(onClick = onMeasure, enabled = enabled) { Text(stringResource(label)) }
                } else {
                    OutlinedButton(onClick = onMeasure, enabled = enabled) { Text(stringResource(label)) }
                }
            }
        }
    }
}

@Composable
private fun Result(step: BatteryStep, s: StepState, previous: BatteryRecord?) {
    val v = s.volts ?: return
    val verdict = s.verdict ?: return
    val (icon, color) = verdictLook(verdict)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = color)
        Spacer(Modifier.width(8.dp))
        Text(volt(v), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.width(8.dp))
        Text(stringResource(verdict.labelRes), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
    }
    if (step == BatteryStep.REST) Text(stringResource(R.string.bat_charge, BatteryRules.restCharge(v)), style = MaterialTheme.typography.bodyMedium)
    s.rpm?.takeIf { it > 0 }?.let { Text(stringResource(R.string.bat_rpm, it), style = MaterialTheme.typography.bodySmall) }
    Text(stringResource(BatteryRules.adviceRes(step, verdict)), style = MaterialTheme.typography.bodyMedium)
    Text(
        stringResource(R.string.bat_confidence, stringResource(BatteryRules.confidenceRes(step))),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.outline,
    )
    previous?.value(step)?.let { p ->
        val d = v - p
        Text(
            stringResource(R.string.bat_previous, volt(p), (if (d >= 0) "+" else "−") + "%.2f".format(kotlin.math.abs(d))),
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun verdictLook(v: BatteryVerdict): Pair<androidx.compose.ui.graphics.vector.ImageVector, Color> = when (v) {
    BatteryVerdict.GOOD -> Icons.Default.CheckCircle to OkColor
    BatteryVerdict.FAIR -> Icons.Default.Warning to WarningColor
    BatteryVerdict.LOW, BatteryVerdict.HIGH -> Icons.Default.Error to MaterialTheme.colorScheme.error
}

@Composable
private fun HistoryRow(r: BatteryRecord, onDelete: () -> Unit) {
    val date = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(r.at))
    val parts = BatteryStep.entries.mapNotNull { st -> r.value(st)?.let { stringResource(st.shortRes) + " " + volt(it) } }
    Card(Modifier.fillMaxWidth()) {
        ListItem(
            headlineContent = { Text(date) },
            supportingContent = { Text(parts.joinToString(" · ")) },
            trailingContent = { IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, stringResource(R.string.bat_delete)) } },
        )
    }
}
