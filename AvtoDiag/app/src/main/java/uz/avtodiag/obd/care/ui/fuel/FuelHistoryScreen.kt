package uz.avtodiag.obd.care.ui.fuel

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import uz.avtodiag.obd.R
import uz.avtodiag.obd.care.data.FuelLogRepository
import uz.avtodiag.obd.care.data.GarageRepository
import uz.avtodiag.obd.care.logic.FuelConsumptionCalculator
import uz.avtodiag.obd.care.model.CarFuel
import uz.avtodiag.obd.care.model.fuels
import uz.avtodiag.obd.care.model.title
import uz.avtodiag.obd.care.ui.CareTopBar
import uz.avtodiag.obd.care.ui.EmptyState
import uz.avtodiag.obd.care.ui.icon
import uz.avtodiag.obd.care.ui.money
import uz.avtodiag.obd.care.ui.monthTitle
import uz.avtodiag.obd.care.ui.quantityText
import uz.avtodiag.obd.data.db.FuelRecordEntity
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import javax.inject.Inject

data class FuelMonth(
    val month: YearMonth,
    val records: List<FuelRecordEntity>,
    val total: Long,
    /** Har bir yoqilg'i bo'yicha jami miqdor (birliklari har xil — alohida). */
    val quantities: List<Pair<CarFuel, Double>>,
)

data class FuelHistoryState(
    val title: String = "",
    val fuels: List<CarFuel> = emptyList(),
    val months: List<FuelMonth> = emptyList(),
    val perRecord: Map<Long, Double> = emptyMap(),
    val empty: Boolean = false,
    val loaded: Boolean = false,
)

@HiltViewModel
class FuelHistoryViewModel @Inject constructor(
    state: SavedStateHandle,
    repo: FuelLogRepository,
    garage: GarageRepository,
) : ViewModel() {
    val vehicleId: Long = state.get<Long>("vehicleId") ?: 0L
    val filter = MutableStateFlow<CarFuel?>(null)

    val ui: StateFlow<FuelHistoryState> = combine(repo.records(vehicleId), garage.observe(vehicleId), filter) { recs, car, f ->
        val zone = ZoneId.systemDefault()
        val shown = if (f == null) recs else recs.filter { CarFuel.of(it.fuel) == f }
        val months = shown.groupBy { YearMonth.from(Instant.ofEpochMilli(it.time).atZone(zone)) }
            .toSortedMap(compareByDescending { it })
            .map { (m, list) ->
                FuelMonth(
                    month = m,
                    records = list.sortedWith(compareByDescending<FuelRecordEntity> { it.time }.thenByDescending { it.id }),
                    total = list.sumOf { it.total },
                    quantities = list.groupBy { CarFuel.of(it.fuel) }.map { (fu, l) -> fu to l.sumOf { it.quantity } },
                )
            }
        FuelHistoryState(
            title = car?.title.orEmpty(),
            fuels = car?.fuels.orEmpty(),
            months = months,
            perRecord = FuelConsumptionCalculator.perRecord(recs),
            empty = recs.isEmpty(),
            loaded = true,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FuelHistoryState())
}

@Composable
fun FuelHistoryScreen(
    onBack: () -> Unit,
    onAdd: (Long) -> Unit,
    onEdit: (vehicleId: Long, id: Long) -> Unit,
    vm: FuelHistoryViewModel = hiltViewModel(),
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val filter by vm.filter.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            CareTopBar(stringResource(R.string.fuel_history) + if (ui.title.isNotEmpty()) " · " + ui.title else "", onBack)
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { onAdd(vm.vehicleId) },
                icon = { Icon(Icons.Default.Add, null) },
                text = { Text(stringResource(R.string.fuel_add)) },
            )
        },
    ) { padding ->
        if (!ui.loaded) return@Scaffold
        if (ui.empty) {
            EmptyState(
                CarFuel.PETROL.icon, stringResource(R.string.fuel_empty), Modifier.padding(padding),
                text = stringResource(R.string.fuel_empty_text),
                action = stringResource(R.string.fuel_add), onAction = { onAdd(vm.vehicleId) },
            )
            return@Scaffold
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (ui.fuels.size > 1) {
                item(key = "chips") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = filter == null, onClick = { vm.filter.value = null }, label = { Text(stringResource(R.string.all_items)) })
                        ui.fuels.forEach { f ->
                            FilterChip(
                                selected = filter == f,
                                onClick = { vm.filter.value = if (filter == f) null else f },
                                label = { Text(stringResource(f.label)) },
                                leadingIcon = { Icon(f.icon, null, Modifier.size(18.dp)) },
                            )
                        }
                    }
                }
            }
            ui.months.forEach { m ->
                item(key = "m" + m.month) { MonthHeader(m) }
                items(m.records, key = { it.id }) { r ->
                    FuelRecordRow(r, ui.perRecord[r.id]) { onEdit(vm.vehicleId, r.id) }
                }
            }
        }
    }
}

@Composable
private fun MonthHeader(m: FuelMonth) {
    val qty = m.quantities.map { (f, q) -> quantityText(q, f) }.joinToString(" + ")
    Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 2.dp), verticalAlignment = Alignment.Bottom) {
        Column(Modifier.weight(1f)) {
            Text(monthTitle(m.month), style = MaterialTheme.typography.titleMedium)
            Text(
                pluralStringResource(R.plurals.n_records, m.records.size, m.records.size) + " · " + qty,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(money(m.total), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    }
}
