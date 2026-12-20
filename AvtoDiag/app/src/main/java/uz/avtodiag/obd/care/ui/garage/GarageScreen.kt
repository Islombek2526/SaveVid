package uz.avtodiag.obd.care.ui.garage

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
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
import uz.avtodiag.obd.care.data.ExpenseRepository
import uz.avtodiag.obd.care.data.FuelLogRepository
import uz.avtodiag.obd.care.data.GarageRepository
import uz.avtodiag.obd.care.data.PhotoStore
import uz.avtodiag.obd.care.data.ReminderRepository
import uz.avtodiag.obd.care.logic.DateRange
import uz.avtodiag.obd.care.logic.ExpenseAggregator
import uz.avtodiag.obd.care.logic.FuelConsumptionCalculator
import uz.avtodiag.obd.care.logic.ReminderItem
import uz.avtodiag.obd.care.logic.ReminderSource
import uz.avtodiag.obd.care.model.CarFuel
import uz.avtodiag.obd.care.model.fuels
import uz.avtodiag.obd.care.model.km
import uz.avtodiag.obd.care.model.title
import uz.avtodiag.obd.care.ui.CarAvatar
import uz.avtodiag.obd.care.ui.EmptyState
import uz.avtodiag.obd.care.ui.MileageDialog
import uz.avtodiag.obd.care.ui.PhotoImage
import uz.avtodiag.obd.care.ui.SectionHeader
import uz.avtodiag.obd.care.ui.StatTile
import uz.avtodiag.obd.care.ui.StatusPill
import uz.avtodiag.obd.care.ui.CarIcon
import uz.avtodiag.obd.care.ui.kmText
import uz.avtodiag.obd.care.ui.money
import uz.avtodiag.obd.care.ui.per100Text
import uz.avtodiag.obd.care.ui.reminders.ReminderRow
import uz.avtodiag.obd.data.db.VehicleEntity
import uz.avtodiag.obd.ui.theme.StatusColors
import java.time.YearMonth
import java.time.ZoneId
import uz.avtodiag.obd.care.data.CarePrefs
import uz.avtodiag.obd.care.ui.settings.BackupAdvice
import javax.inject.Inject

/** Faol avtomobil bo'yicha qisqa ko'rsatkichlar. */
data class GarageSummary(
    val car: VehicleEntity,
    val monthSpent: Long,
    val averages: List<Pair<CarFuel, Double>>,
    val upcoming: List<ReminderItem>,
)

@HiltViewModel
class GarageViewModel @Inject constructor(
    private val garage: GarageRepository,
    fuel: FuelLogRepository,
    expenses: ExpenseRepository,
    reminders: ReminderRepository,
    prefs: CarePrefs,
    val photos: PhotoStore,
) : ViewModel() {
    /** Zaxira nusxa olinmaganiga 30 kundan oshdi (yoki umuman olinmagan, garaj esa 30 kundan beri bor). */
    val backupAdvice: StateFlow<Boolean> = combine(prefs.settings, garage.garage) { s, cars ->
        cars.isNotEmpty() && BackupAdvice.needed(s.lastBackupAt, cars.minOfOrNull { it.createdAt })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val cars: StateFlow<List<VehicleEntity>?> = garage.garage.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val others: StateFlow<List<VehicleEntity>> = garage.others.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val summary: StateFlow<GarageSummary?> = combine(garage.active, expenses.unified, fuel.all, reminders.items) { car, unified, fuelAll, items ->
        car ?: return@combine null
        val month = ExpenseAggregator.filter(unified, DateRange.month(YearMonth.now()), car.id)
        val records = fuelAll.filter { it.vehicleId == car.id }
        val zone = ZoneId.systemDefault()
        GarageSummary(
            car = car,
            monthSpent = ExpenseAggregator.total(month),
            averages = car.fuels.mapNotNull { f -> FuelConsumptionCalculator.stats(records, f, zone).average?.let { f to it } },
            upcoming = items.filter { it.vehicleId == car.id && it.enabled && !it.snoozed }.take(3),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setActive(id: Long) = viewModelScope.launch { garage.setActive(id) }
    fun setMileage(id: Long, km: Int) = viewModelScope.launch { garage.setMileage(id, km) }
    fun addToGarage(id: Long) = viewModelScope.launch { garage.addToGarage(id) }
}

/** Garaj ekrani uchun o'tishlar. */
class GarageActions(
    val onAddCar: () -> Unit,
    val onOpenCar: (Long) -> Unit,
    val onAddFuel: (Long) -> Unit,
    val onAddService: (Long) -> Unit,
    val onAddExpense: (Long) -> Unit,
    val onOpenReminder: (ReminderItem) -> Unit,
    val onAllReminders: () -> Unit,
    val onSettings: () -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GarageScreen(actions: GarageActions, vm: GarageViewModel = hiltViewModel()) {
    val cars by vm.cars.collectAsStateWithLifecycle()
    val others by vm.others.collectAsStateWithLifecycle()
    val summary by vm.summary.collectAsStateWithLifecycle()
    val backupAdvice by vm.backupAdvice.collectAsStateWithLifecycle()
    var kmFor by remember { mutableStateOf<VehicleEntity?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.tab_garage)) },
                actions = {
                    IconButton(onClick = actions.onSettings) { Icon(Icons.Default.Settings, stringResource(R.string.settings_title)) }
                },
            )
        },
        floatingActionButton = {
            if (!cars.isNullOrEmpty()) {
                ExtendedFloatingActionButton(
                    onClick = actions.onAddCar,
                    icon = { Icon(Icons.Default.Add, null) },
                    text = { Text(stringResource(R.string.car_add)) },
                )
            }
        },
    ) { padding ->
        val list = cars ?: return@Scaffold
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (list.isEmpty()) {
                item {
                    EmptyState(
                        CarIcon, stringResource(R.string.garage_empty_title),
                        text = stringResource(R.string.garage_empty_text),
                        action = stringResource(R.string.car_add), onAction = actions.onAddCar,
                    )
                }
            }
            summary?.let { s ->
                item(key = "active") {
                    ActiveCarCard(s.car, vm.photos.file(s.car.photo.orEmpty()).takeIf { s.car.photo != null }, { actions.onOpenCar(s.car.id) }) { kmFor = s.car }
                }
                item(key = "quick") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        QuickButton(Icons.Default.LocalGasStation, stringResource(R.string.quick_fuel), Modifier.weight(1f)) { actions.onAddFuel(s.car.id) }
                        QuickButton(Icons.Default.Build, stringResource(R.string.quick_service), Modifier.weight(1f)) { actions.onAddService(s.car.id) }
                        QuickButton(Icons.Default.Payments, stringResource(R.string.quick_expense), Modifier.weight(1f)) { actions.onAddExpense(s.car.id) }
                    }
                }
                item(key = "stats") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatTile(stringResource(R.string.garage_month_spent), money(s.monthSpent), Modifier.weight(1f))
                        StatTile(
                            stringResource(R.string.garage_avg_consumption),
                            s.averages.firstOrNull()?.let { (f, v) -> per100Text(v, f) } ?: "—",
                            Modifier.weight(1f),
                            sub = s.averages.getOrNull(1)?.let { (f, v) -> per100Text(v, f) },
                        )
                    }
                }
                item(key = "upcoming_h") {
                    SectionHeader(stringResource(R.string.garage_upcoming), action = stringResource(R.string.garage_all_reminders), onAction = actions.onAllReminders)
                }
                item(key = "upcoming") {
                    Card(Modifier.fillMaxWidth()) {
                        if (s.upcoming.isEmpty()) {
                            Text(
                                stringResource(R.string.garage_no_upcoming),
                                Modifier.padding(16.dp),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        s.upcoming.forEachIndexed { i, item ->
                            if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                            ReminderRow(item, carName = null, onClick = {
                                if (item.source == ReminderSource.MILEAGE) kmFor = s.car else actions.onOpenReminder(item)
                            })
                        }
                    }
                }
            }
            if (backupAdvice) {
                item(key = "backup") { BackupAdviceCard(actions.onSettings) }
            }
            val rest = list.filter { it.id != summary?.car?.id }
            if (rest.isNotEmpty()) {
                item(key = "others_h") { SectionHeader(stringResource(R.string.garage_other_cars)) }
                items(rest, key = { "car${it.id}" }) { car ->
                    CarRow(car, vm.photos.file(car.photo.orEmpty()).takeIf { car.photo != null }, { actions.onOpenCar(car.id) }) {
                        TextButton(onClick = { vm.setActive(car.id) }) { Text(stringResource(R.string.car_make_active)) }
                    }
                }
            }
            if (others.isNotEmpty()) {
                item(key = "diag_h") {
                    Column {
                        SectionHeader(stringResource(R.string.garage_diag_groups))
                        Text(
                            stringResource(R.string.garage_diag_groups_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(others, key = { "diag${it.id}" }) { car ->
                    CarRow(car, null, onClick = null) {
                        TextButton(onClick = { vm.addToGarage(car.id) }) { Text(stringResource(R.string.car_add_to_garage)) }
                    }
                }
            }
        }
    }
    kmFor?.let { car -> MileageDialog(car.km, onSave = { vm.setMileage(car.id, it) }, onDismiss = { kmFor = null }) }
}

@Composable
private fun ActiveCarCard(car: VehicleEntity, photo: java.io.File?, onClick: () -> Unit, onMileage: () -> Unit) {
    ElevatedCard(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        if (photo != null) {
            PhotoImage(photo, Modifier.fillMaxWidth().height(160.dp))
        }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (photo == null) {
                    CarAvatar(null, size = 48.dp)
                    Spacer(Modifier.width(12.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(car.title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val sub = listOfNotNull(car.plate?.takeIf { it.isNotBlank() }, car.year?.toString()).joinToString(" · ")
                    if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                StatusPill(stringResource(R.string.car_active), StatusColors.good)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Speed, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(
                    car.km?.let { kmText(it) } ?: stringResource(R.string.km_never),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                OutlinedButton(onClick = onMileage) { Text(stringResource(R.string.km_update_title)) }
            }
        }
    }
}

@Composable
private fun QuickButton(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    FilledTonalButton(onClick = onClick, modifier = modifier, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 12.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null)
            Spacer(Modifier.height(4.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

@Composable
fun CarRow(car: VehicleEntity, photo: java.io.File?, onClick: (() -> Unit)?, trailing: @Composable () -> Unit = {}) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors()) {
        ListItem(
            headlineContent = { Text(car.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            supportingContent = {
                val parts = listOfNotNull(car.plate?.takeIf { it.isNotBlank() }, car.km?.let { kmText(it) }, car.vin?.takeLast(6)?.let { "VIN …$it" })
                if (parts.isNotEmpty()) Text(parts.joinToString(" · "), maxLines = 1, overflow = TextOverflow.Ellipsis)
            },
            leadingContent = { CarAvatar(photo, size = 44.dp) },
            trailingContent = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    trailing()
                    if (onClick != null) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
                }
            },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            modifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier,
        )
    }
}

/** "Zaxira nusxa yaratish tavsiya etiladi" — Sozlamalardagi zaxira bo'limiga olib boradi. */
@Composable
private fun BackupAdviceCard(onOpen: () -> Unit) {
    Card(
        onClick = onOpen,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Backup, null, tint = MaterialTheme.colorScheme.onTertiaryContainer)
            Column(Modifier.weight(1f).padding(start = 16.dp)) {
                Text(
                    stringResource(R.string.bk_recommend),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
                Text(
                    stringResource(R.string.bk_recommend_text),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
            }
        }
    }
}
