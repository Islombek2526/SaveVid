package uz.avtodiag.obd.care.ui.reminders

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Snooze
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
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
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import uz.avtodiag.obd.R
import uz.avtodiag.obd.care.data.CarePrefs
import uz.avtodiag.obd.care.data.GarageRepository
import uz.avtodiag.obd.care.data.ReminderRepository
import uz.avtodiag.obd.care.logic.Dates
import uz.avtodiag.obd.care.logic.Money
import uz.avtodiag.obd.care.logic.ReminderItem
import uz.avtodiag.obd.care.logic.ReminderSource
import uz.avtodiag.obd.care.logic.ReminderState
import uz.avtodiag.obd.care.model.ReminderType
import uz.avtodiag.obd.care.model.TriggerMode
import uz.avtodiag.obd.care.model.km
import uz.avtodiag.obd.care.model.shortTitle
import uz.avtodiag.obd.care.model.usesGas
import uz.avtodiag.obd.care.notify.ReminderNotifier
import uz.avtodiag.obd.care.notify.ReminderScheduler
import uz.avtodiag.obd.care.ui.CarIcon
import uz.avtodiag.obd.care.ui.CarSwitcherBar
import uz.avtodiag.obd.care.ui.EmptyState
import uz.avtodiag.obd.care.ui.MileageDialog
import uz.avtodiag.obd.care.ui.SectionHeader
import uz.avtodiag.obd.care.ui.Snack
import uz.avtodiag.obd.data.db.ReminderEntity
import uz.avtodiag.obd.data.db.VehicleEntity
import javax.inject.Inject

data class RemindersState(
    val cars: List<VehicleEntity>,
    val vehicleId: Long?,
    val overdue: List<ReminderItem>,
    val soon: List<ReminderItem>,
    val later: List<ReminderItem>,
    val disabled: List<ReminderItem>,
    val carNames: Map<Long, String>,
    /** "Tezkor sozlash" kartasi shu avtomobil uchun (hali hujjat eslatmasi yo'q). */
    val quickCar: VehicleEntity?,
    /** Gaz uskunasi bor, lekin ballon attestatsiyasi eslatmasi yo'q. */
    val gasCar: VehicleEntity?,
    val notificationsOn: Boolean,
) {
    val isEmpty get() = overdue.isEmpty() && soon.isEmpty() && later.isEmpty() && disabled.isEmpty()
}

@HiltViewModel
class RemindersViewModel @Inject constructor(
    private val state: SavedStateHandle,
    private val repo: ReminderRepository,
    private val garage: GarageRepository,
    private val prefs: CarePrefs,
    private val notifier: ReminderNotifier,
) : ViewModel() {
    private val car = state.getStateFlow("remCar", 0L)

    fun setCar(id: Long?) {
        state["remCar"] = id ?: 0L
    }

    val ui: StateFlow<RemindersState?> = combine(repo.items, garage.garage, garage.active, car, prefs.settings) { items, cars, active, c, s ->
        if (cars.isEmpty()) {
            return@combine RemindersState(emptyList(), null, emptyList(), emptyList(), emptyList(), emptyList(), emptyMap(), null, null, s.notificationsOn)
        }
        val vid = c.takeIf { id -> id > 0 && cars.any { it.id == id } }
        val list = items.filter { vid == null || it.vehicleId == vid }
        val (off, on) = list.partition { !it.enabled }
        val target = cars.firstOrNull { it.id == vid } ?: active ?: cars.first()
        val userTypes = items.filter { it.source == ReminderSource.REMINDER && it.vehicleId == target.id }.map { it.type }.toSet()
        RemindersState(
            cars = cars,
            vehicleId = vid,
            overdue = on.filter { it.state == ReminderState.OVERDUE },
            soon = on.filter { it.state == ReminderState.SOON },
            later = on.filter { it.state == ReminderState.OK },
            disabled = off,
            carNames = cars.associate { it.id to it.shortTitle },
            quickCar = target.takeIf { !s.quickSetupDismissed && ReminderType.QUICK_SETUP.none { t -> t in userTypes } },
            gasCar = target.takeIf { it.usesGas && ReminderType.GAS_CYLINDER !in userTypes },
            notificationsOn = s.notificationsOn,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun systemAllowed() = notifier.systemAllowed()

    fun enableNotifications() = viewModelScope.launch { prefs.setNotifications(true) }

    fun dismissQuick() = viewModelScope.launch { prefs.setQuickSetupDismissed() }

    fun snooze(item: ReminderItem, days: Int) = viewModelScope.launch {
        repo.snooze(item, ReminderScheduler.snoozeUntil(days))
        notifier.cancel(item.key)
    }

    fun unsnooze(item: ReminderItem) = viewModelScope.launch { repo.unsnooze(item) }

    /** "Bajarildi" (eslatmalar jadvalidagilar uchun). */
    fun done(item: ReminderItem, context: Context) = viewModelScope.launch {
        val id = item.reminder?.id ?: return@launch
        val next = repo.done(id) ?: return@launch
        notifier.cancel(item.key)
        Snack.show(doneMessage(context, next))
    }

    fun setMileage(vehicleId: Long, km: Int) = viewModelScope.launch { garage.setMileage(vehicleId, km) }

    companion object {
        fun doneMessage(context: Context, next: ReminderEntity): String {
            if (!next.enabled) return context.getString(R.string.rem_done_off)
            val mode = TriggerMode.of(next.mode)
            val parts = listOfNotNull(
                next.dueDate?.takeIf { mode.usesDate }?.let { Dates.format(Dates.ofEpochDay(it)) },
                next.dueKm?.takeIf { mode.usesKm }?.let { context.getString(R.string.fmt_km, Money.group(it.toLong())) },
            )
            return context.getString(R.string.rem_next_due, parts.joinToString(" / "))
        }
    }
}

class RemindersActions(
    val onAddCar: () -> Unit,
    val onAdd: (vehicleId: Long) -> Unit,
    val onAddType: (vehicleId: Long, type: String) -> Unit,
    val onOpen: (ReminderItem) -> Unit,
    val onQuickSetup: (Long) -> Unit,
    val onGuide: () -> Unit,
    val onServiceRecord: (vehicleId: Long, type: String) -> Unit,
    val onPayExpense: (vehicleId: Long, expenseId: Long) -> Unit,
)

@Composable
fun RemindersScreen(actions: RemindersActions, vm: RemindersViewModel = hiltViewModel()) {
    val st by vm.ui.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(true) }
    LifecycleResumeEffect(Unit) {
        allowed = vm.systemAllowed()
        onPauseOrDispose { }
    }
    var snoozeFor by remember { mutableStateOf<ReminderItem?>(null) }
    var mileageFor by remember { mutableStateOf<ReminderItem?>(null) }
    val s = st

    /** Chapga surish / asosiy amal: eslatma turiga qarab "bajarish". */
    val primary: (ReminderItem) -> Unit = { item ->
        when (item.source) {
            ReminderSource.REMINDER -> vm.done(item, context)
            ReminderSource.SERVICE -> item.serviceType?.let { actions.onServiceRecord(item.vehicleId, it.name) }
            ReminderSource.EXPENSE -> item.expense?.let { actions.onPayExpense(item.vehicleId, it.id) }
            ReminderSource.MILEAGE -> mileageFor = item
        }
    }

    Scaffold(
        topBar = {
            CarSwitcherBar(
                cars = s?.cars.orEmpty(),
                selectedId = s?.vehicleId,
                onSelect = vm::setCar,
                fallbackTitle = stringResource(R.string.tab_reminders),
                allowAll = true,
            ) {
                IconButton(onClick = actions.onGuide) { Icon(Icons.AutoMirrored.Filled.HelpOutline, stringResource(R.string.ng_title)) }
            }
        },
        floatingActionButton = {
            if (s != null && s.cars.isNotEmpty()) {
                val target = s.vehicleId ?: s.quickCar?.id ?: s.gasCar?.id ?: s.cars.first().id
                ExtendedFloatingActionButton(
                    onClick = { actions.onAdd(s.vehicleId ?: target) },
                    icon = { Icon(Icons.Default.Add, null) },
                    text = { Text(stringResource(R.string.rem_add)) },
                )
            }
        },
    ) { pad ->
        if (s == null) return@Scaffold
        if (s.cars.isEmpty()) {
            EmptyState(CarIcon, stringResource(R.string.need_car_first), Modifier.padding(pad), action = stringResource(R.string.car_add), onAction = actions.onAddCar)
            return@Scaffold
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(top = 4.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (!s.isEmpty && (!allowed || !s.notificationsOn)) {
                item(key = "notif") {
                    NotifWarning(
                        appOff = !s.notificationsOn,
                        onEnable = vm::enableNotifications,
                        onSettings = { openNotificationSettings(context) },
                        onGuide = actions.onGuide,
                    )
                }
            }
            s.quickCar?.let { car ->
                item(key = "quick") {
                    QuickCard(carName = s.carNames[car.id].takeIf { s.cars.size > 1 }, onStart = { actions.onQuickSetup(car.id) }, onHide = vm::dismissQuick)
                }
            }
            s.gasCar?.takeIf { s.quickCar == null }?.let { car ->
                item(key = "gas") {
                    HintCard(stringResource(R.string.rem_gas_suggest), stringResource(R.string.rem_add)) {
                        actions.onAddType(car.id, ReminderType.GAS_CYLINDER.name)
                    }
                }
            }
            if (s.isEmpty) {
                item(key = "empty") {
                    EmptyState(
                        Icons.Default.Notifications,
                        stringResource(R.string.rem_empty),
                        Modifier.padding(top = 24.dp),
                        text = stringResource(R.string.rem_empty_text),
                    )
                }
                return@LazyColumn
            }
            item(key = "hint") {
                Text(
                    stringResource(R.string.rem_swipe_hint),
                    Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            listOf(
                R.string.rem_group_overdue to s.overdue,
                R.string.rem_group_soon to s.soon,
                R.string.rem_group_later to s.later,
                R.string.rem_group_disabled to s.disabled,
            ).forEach { (title, list) ->
                if (list.isNotEmpty()) {
                    item(key = "h$title") { SectionHeader("${stringResource(title)} · ${list.size}", Modifier.padding(horizontal = 16.dp)) }
                    items(list, key = { it.key }) { item ->
                        SwipeReminder(
                            item = item,
                            carName = s.carNames[item.vehicleId].takeIf { s.vehicleId == null && s.cars.size > 1 },
                            onClick = { actions.onOpen(item) },
                            onPrimary = { primary(item) },
                            onSnooze = { snoozeFor = item },
                        )
                    }
                }
            }
        }
    }

    snoozeFor?.let { item ->
        SnoozeDialog(
            onPick = { d -> vm.snooze(item, d); snoozeFor = null },
            onUnsnooze = if (item.snoozed) ({ vm.unsnooze(item); snoozeFor = null }) else null,
            onDismiss = { snoozeFor = null },
        )
    }
    mileageFor?.let { item ->
        val car = s?.cars?.firstOrNull { it.id == item.vehicleId }
        MileageDialog(car?.km, onSave = { km -> vm.setMileage(item.vehicleId, km); mileageFor = null }, onDismiss = { mileageFor = null })
    }
}

@Composable
private fun SwipeReminder(item: ReminderItem, carName: String?, onClick: () -> Unit, onPrimary: () -> Unit, onSnooze: () -> Unit) {
    val scope = rememberCoroutineScope()
    val state = rememberSwipeToDismissBoxState()
    val canDone = item.enabled
    SwipeToDismissBox(
        state = state,
        enableDismissFromStartToEnd = item.enabled,
        enableDismissFromEndToStart = canDone,
        onDismiss = { v ->
            when (v) {
                SwipeToDismissBoxValue.EndToStart -> onPrimary()
                SwipeToDismissBoxValue.StartToEnd -> onSnooze()
                SwipeToDismissBoxValue.Settled -> Unit
            }
            scope.launch { state.reset() }
        },
        backgroundContent = {
            val toStart = state.dismissDirection == SwipeToDismissBoxValue.EndToStart
            val (bg, fg) = if (toStart) {
                MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
            }
            Box(
                Modifier.fillMaxSize().background(bg).padding(horizontal = 20.dp),
                contentAlignment = if (toStart) Alignment.CenterEnd else Alignment.CenterStart,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (toStart) Icons.Default.Check else Icons.Default.Snooze, null, tint = fg)
                    Text(
                        stringResource(if (toStart) primaryLabel(item) else R.string.rem_snooze),
                        Modifier.padding(start = 8.dp),
                        color = fg,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        },
    ) {
        Surface(color = MaterialTheme.colorScheme.surface) {
            ReminderRow(item, carName, onClick)
        }
    }
}

/** Asosiy amal nomi: turiga qarab. */
fun primaryLabel(item: ReminderItem): Int = when (item.source) {
    ReminderSource.REMINDER -> R.string.rem_done
    ReminderSource.SERVICE -> R.string.rem_add_service
    ReminderSource.EXPENSE -> R.string.rem_pay_record
    ReminderSource.MILEAGE -> R.string.rem_update_mileage
}

@Composable
private fun NotifWarning(appOff: Boolean, onEnable: () -> Unit, onSettings: () -> Unit, onGuide: () -> Unit) {
    Card(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.NotificationsOff, null, tint = MaterialTheme.colorScheme.onErrorContainer)
                Text(
                    stringResource(R.string.notif_off_title),
                    Modifier.padding(start = 8.dp),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
            Text(
                stringResource(if (appOff) R.string.notif_off_app_text else R.string.notif_off_text),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = if (appOff) onEnable else onSettings) {
                    Text(stringResource(if (appOff) R.string.notif_enable else R.string.notif_open_settings))
                }
                TextButton(onClick = onGuide) { Text(stringResource(R.string.ng_title)) }
            }
        }
    }
}

@Composable
private fun QuickCard(carName: String?, onStart: () -> Unit, onHide: () -> Unit) {
    Card(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Bolt, null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                Text(
                    listOfNotNull(stringResource(R.string.rem_quick_title), carName).joinToString(" · "),
                    Modifier.padding(start = 8.dp),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
            Text(stringResource(R.string.rem_quick_text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onStart) { Text(stringResource(R.string.rem_quick_start)) }
                TextButton(onClick = onHide) { Text(stringResource(R.string.rem_quick_hide)) }
            }
        }
    }
}

@Composable
private fun HintCard(text: String, action: String, onAction: () -> Unit) {
    Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(text, style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = onAction) { Text(action) }
        }
    }
}
