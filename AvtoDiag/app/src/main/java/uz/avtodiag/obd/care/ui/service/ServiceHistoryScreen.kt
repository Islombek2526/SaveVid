package uz.avtodiag.obd.care.ui.service

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import kotlinx.coroutines.launch
import uz.avtodiag.obd.R
import uz.avtodiag.obd.care.data.GarageRepository
import uz.avtodiag.obd.care.data.ServiceRepository
import uz.avtodiag.obd.care.model.ServiceGroup
import uz.avtodiag.obd.care.model.ServiceType
import uz.avtodiag.obd.care.model.enumOrNull
import uz.avtodiag.obd.care.model.title
import uz.avtodiag.obd.care.ui.CareTopBar
import uz.avtodiag.obd.care.ui.ConfirmDialog
import uz.avtodiag.obd.care.ui.EmptyState
import uz.avtodiag.obd.care.ui.IconBadge
import uz.avtodiag.obd.care.ui.LabelValue
import uz.avtodiag.obd.care.ui.dateText
import uz.avtodiag.obd.care.ui.icon
import uz.avtodiag.obd.care.ui.kmText
import uz.avtodiag.obd.care.ui.money
import uz.avtodiag.obd.data.db.ServiceRecordEntity
import uz.avtodiag.obd.data.db.VehicleEntity
import java.time.LocalDate
import javax.inject.Inject

data class ServiceHistoryState(
    val all: List<ServiceRecordEntity> = emptyList(),
    val shown: List<ServiceRecordEntity> = emptyList(),
    val groups: List<ServiceGroup> = emptyList(),
    val total: Long = 0,
    val loaded: Boolean = false,
)

@HiltViewModel
class ServiceHistoryViewModel @Inject constructor(
    state: SavedStateHandle,
    private val repo: ServiceRepository,
    garage: GarageRepository,
) : ViewModel() {
    val vehicleId: Long = state.get<Long>("vehicleId") ?: 0L
    val group = MutableStateFlow(enumOrNull<ServiceGroup>(state.get<String>("group")))
    val car: StateFlow<VehicleEntity?> = garage.observe(vehicleId).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val ui: StateFlow<ServiceHistoryState> = combine(repo.records(vehicleId), group) { list, g ->
        val shown = if (g == null) list else list.filter { ServiceType.of(it.type).group == g }
        ServiceHistoryState(
            all = list,
            shown = shown.sortedWith(compareByDescending<ServiceRecordEntity> { it.date }.thenByDescending { it.mileage }.thenByDescending { it.id }),
            // Faqat yozuvi bor guruhlar (tanlangani ham ko'rinib tursin)
            groups = ServiceGroup.entries.filter { gr -> gr == g || list.any { ServiceType.of(it.type).group == gr } },
            total = shown.sumOf { it.totalCost },
            loaded = true,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ServiceHistoryState())

    fun delete(id: Long) = viewModelScope.launch { repo.delete(id) }
}

/** Yozuv nomi: "Boshqa" uchun foydalanuvchi kiritgan nom. */
@Composable
fun serviceRecordTitle(r: ServiceRecordEntity): String {
    val t = ServiceType.of(r.type)
    return r.customTitle?.takeIf { t == ServiceType.OTHER && it.isNotBlank() } ?: stringResource(t.label)
}

@Composable
fun ServiceHistoryScreen(
    onBack: () -> Unit,
    onAdd: (Long) -> Unit,
    onEdit: (vehicleId: Long, id: Long) -> Unit,
    vm: ServiceHistoryViewModel = hiltViewModel(),
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val car by vm.car.collectAsStateWithLifecycle()
    val group by vm.group.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf<ServiceRecordEntity?>(null) }
    var confirmDelete by remember { mutableStateOf<ServiceRecordEntity?>(null) }

    Scaffold(
        topBar = { CareTopBar(car?.title?.let { stringResource(R.string.car_service_history) + " · " + it } ?: stringResource(R.string.car_service_history), onBack) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { onAdd(vm.vehicleId) },
                icon = { Icon(Icons.Default.Add, null) },
                text = { Text(stringResource(R.string.svc_add)) },
            )
        },
    ) { padding ->
        if (!ui.loaded) return@Scaffold
        if (ui.all.isEmpty()) {
            EmptyState(
                icon = ServiceType.OIL.icon,
                title = stringResource(R.string.svc_empty_history),
                modifier = Modifier.padding(padding),
                action = stringResource(R.string.svc_add),
                onAction = { onAdd(vm.vehicleId) },
            )
            return@Scaffold
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { FilterChip(selected = group == null, onClick = { vm.group.value = null }, label = { Text(stringResource(R.string.all_items)) }) }
                    items(ui.groups) { g ->
                        FilterChip(selected = group == g, onClick = { vm.group.value = if (group == g) null else g }, label = { Text(stringResource(g.label)) })
                    }
                }
            }
            item {
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(pluralStringResource(R.plurals.n_records, ui.shown.size, ui.shown.size), Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(stringResource(R.string.svc_total_spent, money(ui.total)), style = MaterialTheme.typography.titleMedium)
                }
            }
            items(ui.shown, key = { it.id }) { r ->
                RecordRow(r) { open = r }
            }
        }
    }

    open?.let { r ->
        RecordDialog(
            r = r,
            onDismiss = { open = null },
            onEdit = { open = null; onEdit(r.vehicleId, r.id) },
            onDelete = { open = null; confirmDelete = r },
        )
    }
    confirmDelete?.let { r ->
        ConfirmDialog(
            stringResource(R.string.svc_record_delete),
            onConfirm = { vm.delete(r.id); confirmDelete = null },
            onDismiss = { confirmDelete = null },
        )
    }
}

@Composable
private fun RecordRow(r: ServiceRecordEntity, onClick: () -> Unit) {
    val t = ServiceType.of(r.type)
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconBadge(t.icon, MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f)) {
                Text(serviceRecordTitle(r), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    dateText(LocalDate.ofEpochDay(r.date)) + " · " + kmText(r.mileage),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                r.serviceCenter?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (r.totalCost > 0) Text(money(r.totalCost), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun RecordDialog(r: ServiceRecordEntity, onDismiss: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(ServiceType.of(r.type).icon, null) },
        title = { Text(serviceRecordTitle(r)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                LabelValue(stringResource(R.string.field_date), dateText(LocalDate.ofEpochDay(r.date)))
                LabelValue(stringResource(R.string.field_mileage), kmText(r.mileage))
                if (r.partsCost != null || r.laborCost != null) {
                    LabelValue(stringResource(R.string.svc_parts_cost), money(r.partsCost ?: 0))
                    LabelValue(stringResource(R.string.svc_labor_cost), money(r.laborCost ?: 0))
                }
                LabelValue(stringResource(R.string.total), money(r.totalCost))
                r.partBrand?.let { LabelValue(stringResource(R.string.svc_part_brand), it) }
                r.serviceCenter?.let { LabelValue(stringResource(R.string.svc_center), it) }
                r.notes?.let {
                    HorizontalDivider()
                    Text(it, style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = { TextButton(onClick = onEdit) { Text(stringResource(R.string.action_edit)) } },
        dismissButton = {
            Row {
                TextButton(onClick = onDelete) { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) }
            }
        },
    )
}
