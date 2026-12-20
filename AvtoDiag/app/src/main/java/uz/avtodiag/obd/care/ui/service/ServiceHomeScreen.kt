package uz.avtodiag.obd.care.ui.service

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Card
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import uz.avtodiag.obd.R
import uz.avtodiag.obd.care.data.GarageRepository
import uz.avtodiag.obd.care.data.ServiceRepository
import uz.avtodiag.obd.care.logic.ServiceState
import uz.avtodiag.obd.care.logic.ServiceStatus
import uz.avtodiag.obd.care.model.ServiceType
import uz.avtodiag.obd.care.ui.CarIcon
import uz.avtodiag.obd.care.ui.CarSwitcherBar
import uz.avtodiag.obd.care.ui.EmptyState
import uz.avtodiag.obd.care.ui.IconBadge
import uz.avtodiag.obd.care.ui.StatusPill
import uz.avtodiag.obd.care.ui.UsageBar
import uz.avtodiag.obd.care.ui.dateText
import uz.avtodiag.obd.care.ui.icon
import uz.avtodiag.obd.care.ui.kmText
import uz.avtodiag.obd.care.ui.leftText
import uz.avtodiag.obd.data.db.VehicleEntity
import uz.avtodiag.obd.ui.theme.StatusColors
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ServiceHomeViewModel @Inject constructor(
    private val garage: GarageRepository,
    services: ServiceRepository,
) : ViewModel() {
    val cars: StateFlow<List<VehicleEntity>?> = garage.garage.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val active: StateFlow<VehicleEntity?> = garage.active.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val statuses: StateFlow<List<ServiceStatus>> = garage.active.flatMapLatest { car ->
        car?.let { services.statuses(it.id) } ?: flowOf(emptyList())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun select(id: Long?) {
        id?.let { viewModelScope.launch { garage.setActive(it) } }
    }
}

@Composable
@ReadOnlyComposable
fun serviceColor(state: ServiceState): Color = when (state) {
    ServiceState.OVERDUE -> StatusColors.bad
    ServiceState.SOON -> StatusColors.soon
    ServiceState.GOOD -> StatusColors.good
    ServiceState.NO_DATA -> StatusColors.none
}

@Composable
fun serviceStateText(state: ServiceState): String = stringResource(
    when (state) {
        ServiceState.OVERDUE -> R.string.state_overdue
        ServiceState.SOON -> R.string.state_soon
        ServiceState.GOOD -> R.string.state_ok
        ServiceState.NO_DATA -> R.string.state_no_data
    },
)

class ServiceHomeActions(
    val onAddCar: () -> Unit,
    val onAdd: (vehicleId: Long, types: String) -> Unit,
    val onHistory: (Long) -> Unit,
    val onIntervals: (Long) -> Unit,
)

@Composable
fun ServiceHomeScreen(actions: ServiceHomeActions, vm: ServiceHomeViewModel = hiltViewModel()) {
    val cars by vm.cars.collectAsStateWithLifecycle()
    val car by vm.active.collectAsStateWithLifecycle()
    val statuses by vm.statuses.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            CarSwitcherBar(cars.orEmpty(), car?.id, vm::select, stringResource(R.string.svc_title)) {
                car?.let { c ->
                    IconButton(onClick = { actions.onHistory(c.id) }) { Icon(Icons.Default.History, stringResource(R.string.car_service_history)) }
                    IconButton(onClick = { actions.onIntervals(c.id) }) { Icon(Icons.Default.Tune, stringResource(R.string.svc_intervals)) }
                }
            }
        },
        floatingActionButton = {
            car?.let { c ->
                ExtendedFloatingActionButton(
                    onClick = { actions.onAdd(c.id, "") },
                    icon = { Icon(Icons.Default.Add, null) },
                    text = { Text(stringResource(R.string.svc_add)) },
                )
            }
        },
    ) { padding ->
        val list = cars ?: return@Scaffold
        val c = car
        if (list.isEmpty() || c == null) {
            EmptyState(
                CarIcon, stringResource(R.string.need_car_first), Modifier.padding(padding),
                action = stringResource(R.string.car_add), onAction = actions.onAddCar,
            )
            return@Scaffold
        }
        val oil = statuses.firstOrNull { it.type == ServiceType.OIL }
        val rest = statuses.filter { it.type != ServiceType.OIL }
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            oil?.let { s -> item(key = "oil") { OilCard(s) { actions.onAdd(c.id, s.type.name) } } }
            items(rest, key = { it.type.name }) { s -> StatusCard(s) { actions.onAdd(c.id, s.type.name) } }
            item(key = "note") {
                Text(
                    stringResource(R.string.general_defaults_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun lastLine(s: ServiceStatus): String? {
    val d = s.lastDate ?: return null
    return if (s.lastKm != null) stringResource(R.string.svc_last_done, dateText(d), kmText(s.lastKm)) else stringResource(R.string.svc_last_done, dateText(d), "—")
}

@Composable
private fun nextLine(s: ServiceStatus): String? = when {
    s.dueKm != null && s.dueDate != null -> stringResource(R.string.svc_next_due_both, kmText(s.dueKm), dateText(s.dueDate))
    s.dueKm != null -> stringResource(R.string.svc_next_due, kmText(s.dueKm))
    s.dueDate != null -> stringResource(R.string.svc_next_due, dateText(s.dueDate))
    else -> null
}

/** Motor moyi — eng ko'p kerak bo'ladigani, shuning uchun katta karta. */
@Composable
private fun OilCard(s: ServiceStatus, onClick: () -> Unit) {
    val color = serviceColor(s.state)
    ElevatedCard(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(s.type.icon, color, size = 48.dp)
                Spacer(Modifier.width(12.dp))
                Text(stringResource(s.type.label), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                StatusPill(serviceStateText(s.state), color)
            }
            if (s.state == ServiceState.NO_DATA) {
                Text(stringResource(R.string.svc_no_data_hint), style = MaterialTheme.typography.bodyMedium)
            } else {
                leftText(s.kmLeft, s.daysLeft)?.let {
                    Text(it, style = MaterialTheme.typography.headlineSmall, color = color, fontWeight = FontWeight.SemiBold)
                }
                s.percent?.let { p ->
                    UsageBar(s.used ?: 0.0, color, Modifier.height(10.dp))
                    Text(stringResource(R.string.svc_used, p), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                lastLine(s)?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                nextLine(s)?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            }
        }
    }
}

@Composable
private fun StatusCard(s: ServiceStatus, onClick: () -> Unit) {
    val color = serviceColor(s.state)
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBadge(s.type.icon, color)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(s.type.label), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    s.percent?.let { Text("$it%", style = MaterialTheme.typography.labelLarge, color = color) }
                }
                if (s.state == ServiceState.NO_DATA) {
                    Text(stringResource(R.string.svc_no_data), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    leftText(s.kmLeft, s.daysLeft)?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = color) }
                    UsageBar(s.used ?: 0.0, color)
                }
            }
        }
    }
}
