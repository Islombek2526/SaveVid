package uz.avtodiag.obd.ui.screens

import uz.avtodiag.obd.util.cleanDecimal
import uz.avtodiag.obd.ui.components.Units
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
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
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardType
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.withContext
import uz.avtodiag.obd.data.FuelState
import uz.avtodiag.obd.data.FuelStatsRepository
import uz.avtodiag.obd.obd.FuelRange
import uz.avtodiag.obd.obd.RangeSource
import uz.avtodiag.obd.R
import uz.avtodiag.obd.connection.ConnectionManager
import uz.avtodiag.obd.connection.ConnectionState
import uz.avtodiag.obd.data.settings.AppSettings
import uz.avtodiag.obd.data.settings.SettingsRepository
import uz.avtodiag.obd.modules.VehicleProfiles
import uz.avtodiag.obd.obd.FuelCalculator
import uz.avtodiag.obd.obd.FuelInputs
import uz.avtodiag.obd.obd.FuelMethod
import uz.avtodiag.obd.obd.FuelTrip
import uz.avtodiag.obd.obd.FuelType
import uz.avtodiag.obd.obd.ObdPids
import uz.avtodiag.obd.ui.ObdViewModel
import uz.avtodiag.obd.ui.components.InfoRow
import uz.avtodiag.obd.ui.components.NotConnectedPlaceholder
import javax.inject.Inject
import javax.inject.Singleton

/** Safar hisoblagichi ekrandan chiqqanda ham saqlanib qoladi (ilova jarayoni davomida). */
@Singleton
class FuelTripStore @Inject constructor() {
    val trip = FuelTrip()
}

data class FuelUi(
    val method: FuelMethod = FuelMethod.NONE,
    val ratePerHour: Double? = null,
    val per100: Double? = null,
    val speed: Double? = null,
    val tripFuel: Double = 0.0,
    val tripKm: Double = 0.0,
    val tripSeconds: Double = 0.0,
    val tripAvg: Double? = null,
    val unsupported: Boolean = false,
    /** Bak datchigi (012F), %. Faqat benzin/dizel. */
    val levelPercent: Double? = null,
)

@HiltViewModel
class FuelViewModel @Inject constructor(
    connection: ConnectionManager,
    private val settingsRepo: SettingsRepository,
    private val store: FuelTripStore,
    private val stats: FuelStatsRepository,
) : ObdViewModel(connection) {

    val settings = settingsRepo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())
    private val _ui = MutableStateFlow(FuelUi())
    val ui = _ui.asStateFlow()
    private var job: Job? = null

    @OptIn(ExperimentalCoroutinesApi::class)
    val fuelState = settings.flatMapLatest { stats.observe(it.fuelType) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, FuelState())

    fun fillUp() = viewModelScope.launch {
        val s = settings.value
        stats.fillUp(s.fuelType, s.capacityFor(s.fuelType))
    }

    fun addFuel(amount: Double) = viewModelScope.launch {
        val s = settings.value
        if (amount > 0) stats.addFuel(s.fuelType, amount, s.capacityFor(s.fuelType))
    }

    fun setFuelType(t: FuelType) = viewModelScope.launch { settingsRepo.setFuelType(t) }

    fun resetTrip() {
        store.trip.reset()
        publishTrip()
    }

    private fun publishTrip() {
        val t = store.trip
        _ui.value = _ui.value.copy(tripFuel = t.fuelUnits, tripKm = t.distanceKm, tripSeconds = t.seconds, tripAvg = t.averagePer100km)
    }

    fun start() {
        if (job?.isActive == true) return
        job = viewModelScope.launch {
            val supported = withObd { it.supportedPids() } ?: return@launch
            var lambda: Double? = null
            var iat: Double? = null
            var last = System.nanoTime()
            var cycle = 0
            var level: Double? = null
            // Saqlanmagan sarf va masofa — har ~15 soniyada (va chiqishda) yoziladi
            var pendingFuel = 0.0
            var pendingKm = 0.0
            var pendingType = settings.value.fuelType
            var lastFlush = System.nanoTime()
            suspend fun flush() {
                if (pendingFuel > 0 || pendingKm > 0) stats.add(pendingType, pendingFuel, pendingKm)
                pendingFuel = 0.0
                pendingKm = 0.0
                lastFlush = System.nanoTime()
            }
            try {
                while (isActive && connection.obd != null) {
                    val s = settings.value
                    val displacement = if (s.displacementL > 0) s.displacementL else VehicleProfiles.byId(s.vehicleProfileId).engineL
                    suspend fun pid(p: Int): Double? =
                        if (p in supported) withObd { o -> o.readPid(ObdPids.BY_PID.getValue(p)) }?.toDouble() else null

                    val speed = pid(0x0D)
                    val maf = pid(0x10)
                    val ecuRate = if (s.fuelType == FuelType.PETROL || s.fuelType == FuelType.DIESEL) pid(0x5E) else null
                    val needSd = maf == null && ecuRate == null
                    val rpm = if (needSd) pid(0x0C) else null
                    val map = if (needSd) pid(0x0B) else null
                    // sekin o'zgaradiganlar har 10-siklda
                    if (cycle % 10 == 0) {
                        level = if (s.fuelType == FuelType.PETROL || s.fuelType == FuelType.DIESEL) pid(0x2F) else null
                        lambda = pid(0x44)
                        if (needSd) iat = pid(0x0F)
                    }
                    cycle++

                    val rate = FuelCalculator.rate(FuelInputs(speed, rpm, maf, map, iat, lambda, ecuRate), s.fuelType, displacement)
                    val now = System.nanoTime()
                    val dt = (now - last) / 1e9
                    last = now
                    if (s.fuelType != pendingType) { flush(); pendingType = s.fuelType }
                    if (rate != null && speed != null) {
                        store.trip.add(rate.unitsPerHour, speed, dt)
                        if (dt > 0 && dt <= 10) {
                            pendingFuel += rate.unitsPerHour * dt / 3600.0
                            pendingKm += speed * dt / 3600.0
                        }
                    }
                    if (now - lastFlush > 15_000_000_000L) flush()
                    val t = store.trip
                    _ui.value = FuelUi(
                        method = rate?.method ?: FuelMethod.NONE,
                        ratePerHour = rate?.unitsPerHour,
                        per100 = rate?.let { FuelCalculator.per100km(it.unitsPerHour, speed) },
                        speed = speed,
                        tripFuel = t.fuelUnits, tripKm = t.distanceKm, tripSeconds = t.seconds, tripAvg = t.averagePer100km,
                        unsupported = rate == null,
                        levelPercent = level,
                    )
                    delay(200)
                }
            } finally {
                withContext(NonCancellable) { flush() }
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FuelScreen(onBack: () -> Unit, onConnect: () -> Unit, vm: FuelViewModel = hiltViewModel()) {
    val state by vm.connectionState.collectAsStateWithLifecycle()
    val ui by vm.ui.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val connected = state is ConnectionState.Connected

    DisposableEffect(connected) {
        if (connected) vm.start()
        onDispose { vm.stop() }
    }

    val unit = stringResource(if (settings.fuelType.isVolumeGas) R.string.unit_m3 else R.string.unit_l)
    val fuelState by vm.fuelState.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.fuel_title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) } },
            )
        },
    ) { padding ->
        if (!connected) {
            Column(Modifier.padding(padding)) { NotConnectedPlaceholder(onConnect) }
            return@Scaffold
        }
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FuelType.entries.forEach { t ->
                    FilterChip(
                        selected = settings.fuelType == t,
                        onClick = { vm.setFuelType(t) },
                        label = { Text(stringResource(fuelName(t))) },
                    )
                }
            }
            RangeCard(ui, settings, fuelState, unit, onFull = vm::fillUp, onAdd = vm::addFuel)
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(stringResource(R.string.fuel_now), style = MaterialTheme.typography.titleMedium)
                    val big = when {
                        ui.per100 != null -> stringResource(R.string.fmt_per_100km, "%.1f".format(ui.per100), unit)
                        ui.ratePerHour != null -> stringResource(R.string.fmt_per_hour, "%.2f".format(ui.ratePerHour), unit)
                        else -> "—"
                    }
                    Text(big, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.SemiBold)
                    ui.ratePerHour?.let { InfoRow(stringResource(R.string.fuel_per_hour), stringResource(R.string.fmt_per_hour, "%.2f".format(it), unit)) }
                    InfoRow(stringResource(R.string.pid_speed), ui.speed?.let { "%.0f %s".format(it, stringResource(R.string.unit_kmh)) } ?: "—")
                    InfoRow(stringResource(R.string.fuel_method), stringResource(methodName(ui.method)))
                }
            }
            if (ui.unsupported) {
                Text(stringResource(R.string.fuel_unsupported), color = MaterialTheme.colorScheme.error)
            }
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(stringResource(R.string.fuel_trip), style = MaterialTheme.typography.titleMedium)
                    InfoRow(stringResource(R.string.fuel_trip_distance), Units.km(LocalContext.current, ui.tripKm, 1))
                    InfoRow(stringResource(R.string.fuel_trip_used), "%.2f %s".format(ui.tripFuel, unit))
                    InfoRow(stringResource(R.string.fuel_trip_avg), ui.tripAvg?.let { stringResource(R.string.fmt_per_100km, "%.1f".format(it), unit) } ?: "—")
                    val secs = ui.tripSeconds.toLong()
                    InfoRow(stringResource(R.string.fuel_trip_time), "%d:%02d:%02d".format(secs / 3600, secs / 60 % 60, secs % 60))
                    if (settings.fuelPrice > 0) {
                        InfoRow(stringResource(R.string.fuel_trip_cost), "%,.0f %s".format(ui.tripFuel * settings.fuelPrice, stringResource(R.string.currency)))
                    }
                    OutlinedButton(onClick = vm::resetTrip, modifier = Modifier.padding(top = 8.dp)) {
                        Text(stringResource(R.string.fuel_trip_reset))
                    }
                }
            }
            Text(stringResource(R.string.fuel_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
        }
    }
}

fun fuelName(t: FuelType) = when (t) {
    FuelType.PETROL -> R.string.fuel_petrol
    FuelType.DIESEL -> R.string.fuel_diesel
    FuelType.LPG -> R.string.fuel_lpg
    FuelType.CNG -> R.string.fuel_cng
}

private fun methodName(m: FuelMethod) = when (m) {
    FuelMethod.ECU_RATE -> R.string.fuel_method_ecu
    FuelMethod.MAF -> R.string.fuel_method_maf
    FuelMethod.SPEED_DENSITY -> R.string.fuel_method_sd
    FuelMethod.NONE -> R.string.fuel_method_none
}

@Composable
private fun RangeCard(ui: FuelUi, settings: AppSettings, state: FuelState, unit: String, onFull: () -> Unit, onAdd: (Double) -> Unit) {
    val capacity = settings.capacityFor(settings.fuelType)
    val average = state.stats.averagePer100km ?: ui.tripAvg
    val estimate = FuelRange.estimate(ui.levelPercent, capacity, state.remaining, average)
    var showAdd by remember { mutableStateOf(false) }
    val low = estimate?.km?.let { it < 50 } == true

    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = if (low) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.range_title), style = MaterialTheme.typography.titleMedium)
            Text(
                estimate?.km?.let { stringResource(R.string.range_km, "%,.0f".format(it)) } ?: "—",
                style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold,
            )
            if (low) Text(stringResource(R.string.range_low), color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
            estimate?.let { e ->
                val amount = "%.1f %s".format(e.remaining, unit)
                Text(
                    if (e.source == RangeSource.SENSOR) stringResource(R.string.range_in_tank_sensor, amount, (e.levelPercent ?: 0.0).toInt())
                    else stringResource(R.string.range_in_tank_tracked, amount),
                )
            }
            Text(
                average?.let { stringResource(R.string.range_avg, stringResource(R.string.fmt_per_100km, "%.1f".format(it), unit)) }
                    ?: stringResource(R.string.range_avg_collecting),
                style = MaterialTheme.typography.bodySmall,
            )
            when {
                capacity <= 0 -> Text(stringResource(R.string.range_set_capacity), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                estimate == null -> Text(stringResource(R.string.range_need_fill), style = MaterialTheme.typography.bodySmall)
            }
            if (ui.levelPercent == null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onFull, enabled = capacity > 0) { Text(stringResource(R.string.range_full)) }
                    OutlinedButton(onClick = { showAdd = true }) { Text(stringResource(R.string.range_added)) }
                }
            }
            Text(
                stringResource(if (ui.levelPercent != null) R.string.range_note_sensor else R.string.range_note_tracked),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline,
            )
        }
    }

    if (showAdd) {
        var text by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text(stringResource(R.string.range_added_title)) },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { v -> text = cleanDecimal(v, maxLength = 6) },
                    label = { Text(stringResource(R.string.range_added_label)) },
                    suffix = { Text(unit) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
            },
            confirmButton = {
                TextButton(onClick = { showAdd = false; text.toDoubleOrNull()?.let(onAdd) }) { Text(stringResource(R.string.range_added)) }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}
