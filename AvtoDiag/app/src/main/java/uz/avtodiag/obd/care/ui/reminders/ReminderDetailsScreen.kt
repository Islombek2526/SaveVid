package uz.avtodiag.obd.care.ui.reminders

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Snooze
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import uz.avtodiag.obd.R
import uz.avtodiag.obd.care.data.GarageRepository
import uz.avtodiag.obd.care.data.ReminderRepository
import uz.avtodiag.obd.care.logic.ReminderEvaluator
import uz.avtodiag.obd.care.logic.ReminderItem
import uz.avtodiag.obd.care.logic.ReminderSource
import uz.avtodiag.obd.care.model.TriggerMode
import uz.avtodiag.obd.care.model.km
import uz.avtodiag.obd.care.model.title
import uz.avtodiag.obd.care.notify.ReminderNotifier
import uz.avtodiag.obd.care.notify.ReminderScheduler
import uz.avtodiag.obd.care.ui.CareTopBar
import uz.avtodiag.obd.care.ui.ConfirmDialog
import uz.avtodiag.obd.care.ui.EmptyState
import uz.avtodiag.obd.care.ui.IconBadge
import uz.avtodiag.obd.care.ui.LabelValue
import uz.avtodiag.obd.care.ui.MileageDialog
import uz.avtodiag.obd.care.ui.Snack
import uz.avtodiag.obd.care.ui.StatusPill
import uz.avtodiag.obd.care.ui.UsageBar
import uz.avtodiag.obd.care.ui.dateText
import uz.avtodiag.obd.care.ui.icon
import uz.avtodiag.obd.care.ui.kmText
import uz.avtodiag.obd.data.db.VehicleEntity
import javax.inject.Inject

data class ReminderDetailsUi(val loaded: Boolean, val item: ReminderItem?, val car: VehicleEntity?)

@HiltViewModel
class ReminderDetailsViewModel @Inject constructor(
    state: SavedStateHandle,
    private val repo: ReminderRepository,
    private val garage: GarageRepository,
    private val notifier: ReminderNotifier,
) : ViewModel() {
    private val key: String = state.get<String>("key").orEmpty()

    val ui: StateFlow<ReminderDetailsUi> = combine(repo.items, garage.garage) { items, cars ->
        val item = items.firstOrNull { it.key == key }
        ReminderDetailsUi(true, item, item?.let { i -> cars.firstOrNull { it.id == i.vehicleId } })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReminderDetailsUi(false, null, null))

    fun done(item: ReminderItem, context: android.content.Context, then: () -> Unit) = viewModelScope.launch {
        val next = item.reminder?.let { repo.done(it.id) } ?: return@launch
        notifier.cancel(item.key)
        Snack.show(RemindersViewModel.doneMessage(context, next))
        then()
    }

    fun snooze(item: ReminderItem, days: Int, context: android.content.Context) = viewModelScope.launch {
        val until = ReminderScheduler.snoozeUntil(days)
        repo.snooze(item, until)
        notifier.cancel(item.key)
        Snack.show(context.getString(R.string.rem_snoozed_msg, uz.avtodiag.obd.care.logic.Dates.format(uz.avtodiag.obd.care.logic.Dates.ofMillis(until, java.time.ZoneId.systemDefault()))))
    }

    fun unsnooze(item: ReminderItem) = viewModelScope.launch { repo.unsnooze(item) }

    fun delete(item: ReminderItem, then: () -> Unit) = viewModelScope.launch {
        item.reminder?.let { repo.delete(it.id) }
        notifier.cancel(item.key)
        then()
    }

    fun setMileage(vehicleId: Long, km: Int) = viewModelScope.launch { garage.setMileage(vehicleId, km) }
}

class ReminderDetailsActions(
    val onBack: () -> Unit,
    val onEdit: (vehicleId: Long, id: Long) -> Unit,
    val onServiceRecord: (vehicleId: Long, type: String) -> Unit,
    val onIntervals: (vehicleId: Long) -> Unit,
    val onPayExpense: (vehicleId: Long, expenseId: Long) -> Unit,
    val onOpenExpense: (vehicleId: Long, expenseId: Long) -> Unit,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReminderDetailsScreen(actions: ReminderDetailsActions, vm: ReminderDetailsViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var snooze by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var mileage by remember { mutableStateOf(false) }
    val item = ui.item
    val isUser = item?.source == ReminderSource.REMINDER

    Scaffold(
        topBar = {
            CareTopBar(stringResource(R.string.rem_details), actions.onBack) {
                if (item != null && isUser) {
                    IconButton(onClick = { actions.onEdit(item.vehicleId, item.reminder!!.id) }) { Icon(Icons.Default.Edit, stringResource(R.string.action_edit)) }
                    IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Default.Delete, stringResource(R.string.action_delete)) }
                }
            }
        },
    ) { pad ->
        if (!ui.loaded) return@Scaffold
        if (item == null) {
            EmptyState(Icons.Default.Snooze, stringResource(R.string.rem_not_found), Modifier.padding(pad))
            return@Scaffold
        }
        val color = reminderColor(item)
        Column(
            Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        IconBadge(item.serviceType?.icon ?: item.type.icon, color)
                        Column(Modifier.weight(1f)) {
                            Text(reminderTitle(item), style = MaterialTheme.typography.titleLarge)
                            ui.car?.let { Text(it.title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                    }
                    StatusPill(reminderStateText(item), color)
                    reminderLeft(item)?.let { Text(it, style = MaterialTheme.typography.titleMedium) }
                    snoozeDate(item)?.let { Text(stringResource(R.string.rem_snoozed_until, dateText(it)), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    item.progress?.takeIf { item.source != ReminderSource.MILEAGE && item.enabled }?.let { UsageBar(it, color) }
                }
            }

            // Ma'lumotlar
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item.dueDate?.let { LabelValue(stringResource(R.string.rem_info_due), dateText(it)) }
                    item.dueKm?.let { km ->
                        val cur = ui.car?.km
                        LabelValue(
                            stringResource(R.string.rem_info_due_km),
                            kmText(km) + (cur?.let { " · " + stringResource(R.string.rem_current_km, kmText(it)) } ?: ""),
                        )
                    }
                    val r = item.reminder
                    if (r != null) {
                        val mode = TriggerMode.of(r.mode)
                        val days = ReminderEvaluator.parseDays(r.remindDays).sortedDescending()
                        if (mode.usesDate && days.isNotEmpty() || mode.usesKm && r.remindKm != null) {
                            Text(stringResource(R.string.rem_info_remind), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (mode.usesDate) {
                                    days.forEach { d ->
                                        AssistChip(
                                            onClick = {},
                                            label = { Text(if (d == 0) stringResource(R.string.rem_day_same) else stringResource(R.string.rem_days_before, remindDayLabel(d))) },
                                        )
                                    }
                                }
                                if (mode.usesKm) r.remindKm?.let { AssistChip(onClick = {}, label = { Text(stringResource(R.string.rem_km_before, kmText(it))) }) }
                            }
                        }
                        val repeat = listOfNotNull(
                            r.repeatMonths?.takeIf { it > 0 && mode.usesDate }?.let { stringResource(R.string.rem_every, repeatMonthsLabel(it)) },
                            r.repeatKm?.takeIf { it > 0 && mode.usesKm }?.let { stringResource(R.string.rem_every, kmText(it)) },
                        ).joinToString(" · ")
                        LabelValue(stringResource(R.string.rem_info_repeat), repeat.ifEmpty { stringResource(R.string.rem_repeat_none) })
                        r.notes?.takeIf { it.isNotBlank() }?.let { LabelValue(stringResource(R.string.field_notes), it) }
                    }
                    val source = when (item.source) {
                        ReminderSource.SERVICE -> R.string.rem_info_source_service
                        ReminderSource.EXPENSE -> R.string.rem_info_source_expense
                        ReminderSource.MILEAGE -> R.string.rem_info_source_mileage
                        ReminderSource.REMINDER -> null
                    }
                    source?.let { Text(stringResource(it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }

            // Amallar
            if (item.enabled) {
                Button(
                    onClick = {
                        when (item.source) {
                            ReminderSource.REMINDER -> vm.done(item, context, actions.onBack)
                            ReminderSource.SERVICE -> item.serviceType?.let { actions.onServiceRecord(item.vehicleId, it.name) }
                            ReminderSource.EXPENSE -> item.expense?.let { actions.onPayExpense(item.vehicleId, it.id) }
                            ReminderSource.MILEAGE -> mileage = true
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(primaryLabel(item))) }
                OutlinedButton(onClick = { snooze = true }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Snooze, null)
                    Text(stringResource(R.string.rem_snooze), Modifier.padding(start = 8.dp))
                }
            }
            when (item.source) {
                ReminderSource.SERVICE -> TextButton(onClick = { actions.onIntervals(item.vehicleId) }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.rem_open_intervals))
                }
                ReminderSource.EXPENSE -> item.expense?.let { e ->
                    TextButton(onClick = { actions.onOpenExpense(item.vehicleId, e.id) }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.rem_open_expense))
                    }
                }
                else -> Unit
            }
        }
    }

    if (snooze && item != null) {
        SnoozeDialog(
            onPick = { d -> vm.snooze(item, d, context); snooze = false },
            onUnsnooze = if (item.snoozed) ({ vm.unsnooze(item); snooze = false }) else null,
            onDismiss = { snooze = false },
        )
    }
    if (confirmDelete && item != null) {
        ConfirmDialog(stringResource(R.string.rem_delete_confirm), onConfirm = { vm.delete(item, actions.onBack) }, onDismiss = { confirmDelete = false })
    }
    if (mileage && item != null) {
        MileageDialog(ui.car?.km, onSave = { km -> vm.setMileage(item.vehicleId, km); mileage = false }, onDismiss = { mileage = false })
    }
}
