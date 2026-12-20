package uz.avtodiag.obd.care.ui.service

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import uz.avtodiag.obd.R
import uz.avtodiag.obd.care.data.ServiceRepository
import uz.avtodiag.obd.care.logic.CareLimits
import uz.avtodiag.obd.care.model.ServiceType
import uz.avtodiag.obd.care.ui.CareTopBar
import uz.avtodiag.obd.care.ui.ConfirmDialog
import uz.avtodiag.obd.care.ui.DateField
import uz.avtodiag.obd.care.ui.IconBadge
import uz.avtodiag.obd.care.ui.IntField
import uz.avtodiag.obd.care.ui.icon
import uz.avtodiag.obd.data.db.ServiceIntervalEntity
import java.time.LocalDate
import javax.inject.Inject

/** Tahrirlanayotgan bitta oraliq (matn maydonlari bilan). */
class IntervalRow(val source: ServiceIntervalEntity) {
    val type: ServiceType = ServiceType.of(source.type)
    var enabled by mutableStateOf(source.enabled)
    var km by mutableStateOf(source.intervalKm?.toString().orEmpty())
    var months by mutableStateOf(source.intervalMonths?.toString().orEmpty())
    var baseDate by mutableStateOf(source.baseDate?.let(LocalDate::ofEpochDay))
    var baseKm by mutableStateOf(source.baseKm?.toString().orEmpty())
    var error by mutableStateOf<Int?>(null)

    /** O'chirilgan qatordagi noto'g'ri qiymatlar saqlanmaydi (avvalgisi qoladi). */
    fun toEntity(): ServiceIntervalEntity = if (!enabled && error == null && !valid()) source.copy(enabled = false) else source.copy(
        enabled = enabled,
        intervalKm = km.toIntOrNull()?.takeIf { it > 0 },
        intervalMonths = months.toIntOrNull()?.takeIf { it > 0 },
        baseDate = baseDate?.toEpochDay(),
        baseKm = baseKm.toIntOrNull(),
    )

    private fun valid(): Boolean =
        (km.toIntOrNull() ?: 0) <= 500_000 && (months.toIntOrNull() ?: 0) <= 240 && (baseKm.toIntOrNull() ?: 0) <= CareLimits.MAX_KM
}

@HiltViewModel
class ServiceIntervalsViewModel @Inject constructor(
    state: SavedStateHandle,
    private val repo: ServiceRepository,
) : ViewModel() {
    private val vehicleId: Long = state.get<Long>("vehicleId") ?: 0L
    val rows = mutableStateListOf<IntervalRow>()
    var loaded by mutableStateOf(false)

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        repo.ensureIntervals(vehicleId)
        val list = repo.intervals(vehicleId).first()
            .filter { ServiceType.of(it.type) != ServiceType.OTHER }
            .sortedBy { ServiceType.of(it.type).ordinal }
        rows.clear()
        rows.addAll(list.map(::IntervalRow))
        loaded = true
    }

    /** Tekshirib saqlaydi; xato bo'lsa — false (xato qatorlarda ko'rsatiladi). */
    suspend fun save(): Boolean {
        var ok = true
        rows.forEach { r ->
            val km = r.km.toIntOrNull()
            val months = r.months.toIntOrNull()
            r.error = when {
                !r.enabled -> null
                (km != null && km > MAX_INTERVAL_KM) || (months != null && months > MAX_MONTHS) -> R.string.field_invalid
                r.baseKm.isNotEmpty() && (r.baseKm.toIntOrNull() ?: Int.MAX_VALUE) > CareLimits.MAX_KM -> R.string.field_invalid
                r.enabled && (km ?: 0) <= 0 && (months ?: 0) <= 0 -> R.string.svc_interval_need
                else -> null
            }
            if (r.error != null) ok = false
        }
        if (!ok) return false
        repo.saveIntervals(rows.map { it.toEntity() })
        return true
    }

    fun reset() = viewModelScope.launch {
        repo.resetIntervals(vehicleId)
        load()
    }

    private companion object {
        const val MAX_INTERVAL_KM = 500_000
        const val MAX_MONTHS = 240
    }
}

@Composable
fun ServiceIntervalsScreen(onBack: () -> Unit, vm: ServiceIntervalsViewModel = hiltViewModel()) {
    val scope = rememberCoroutineScope()
    var confirmReset by remember { mutableStateOf(false) }
    Scaffold(
        topBar = {
            CareTopBar(stringResource(R.string.svc_intervals), onBack) {
                IconButton(onClick = { confirmReset = true }) { Icon(Icons.Default.Restore, stringResource(R.string.svc_reset)) }
                TextButton(onClick = { scope.launch { if (vm.save()) onBack() } }, enabled = vm.loaded) {
                    Text(stringResource(R.string.action_save))
                }
            }
        },
    ) { padding ->
        if (!vm.loaded) return@Scaffold
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).imePadding(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                    Text(stringResource(R.string.general_defaults_note), Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall)
                }
            }
            items(vm.rows, key = { it.source.type }) { row -> IntervalCard(row) }
            item {
                TextButton(onClick = { confirmReset = true }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Restore, null)
                    Text(stringResource(R.string.svc_reset), Modifier.padding(start = 8.dp))
                }
            }
        }
    }
    if (confirmReset) {
        ConfirmDialog(
            stringResource(R.string.svc_reset_confirm),
            onConfirm = { vm.reset() },
            onDismiss = { confirmReset = false },
            confirm = stringResource(R.string.svc_reset),
            destructive = false,
        )
    }
}

@Composable
private fun IntervalCard(row: IntervalRow) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                IconBadge(row.type.icon, MaterialTheme.colorScheme.primary, size = 36.dp)
                Text(stringResource(row.type.label), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                Switch(checked = row.enabled, onCheckedChange = { row.enabled = it; row.error = null })
            }
            if (row.enabled) {
                if (!row.type.hasDefault) {
                    Text(stringResource(R.string.svc_no_default), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IntField(row.km, { row.km = it; row.error = null }, stringResource(R.string.svc_interval_km), Modifier.weight(1f), maxLength = 6)
                    IntField(row.months, { row.months = it; row.error = null }, stringResource(R.string.svc_interval_months), Modifier.weight(1f), maxLength = 3, grouping = false)
                }
                row.error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                Text(stringResource(R.string.svc_baseline), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DateField(stringResource(R.string.field_date), row.baseDate, { row.baseDate = it }, Modifier.weight(1f), max = LocalDate.now(), clearable = true)
                    IntField(row.baseKm, { row.baseKm = it; row.error = null }, stringResource(R.string.field_mileage), Modifier.weight(1f))
                }
            }
        }
    }
}
