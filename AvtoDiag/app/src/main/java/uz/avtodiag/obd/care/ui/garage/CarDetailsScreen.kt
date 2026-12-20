package uz.avtodiag.obd.care.ui.garage

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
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
import uz.avtodiag.obd.care.data.ExpenseRepository
import uz.avtodiag.obd.care.data.FuelLogRepository
import uz.avtodiag.obd.care.data.GarageRepository
import uz.avtodiag.obd.care.data.PhotoStore
import uz.avtodiag.obd.care.data.ReminderRepository
import uz.avtodiag.obd.care.data.ServiceRepository
import uz.avtodiag.obd.care.logic.DateRange
import uz.avtodiag.obd.care.logic.Dates
import uz.avtodiag.obd.care.logic.ExpenseAggregator
import uz.avtodiag.obd.care.logic.FuelConsumptionCalculator
import uz.avtodiag.obd.care.logic.ReminderItem
import uz.avtodiag.obd.care.logic.ReminderSource
import uz.avtodiag.obd.care.logic.ServiceStatusCalculator
import uz.avtodiag.obd.care.model.CarFuel
import uz.avtodiag.obd.care.model.ServiceType
import uz.avtodiag.obd.care.model.fuels
import uz.avtodiag.obd.care.model.km
import uz.avtodiag.obd.care.model.title
import uz.avtodiag.obd.care.ui.ConfirmDialog
import uz.avtodiag.obd.care.ui.LabelValue
import uz.avtodiag.obd.care.ui.MileageDialog
import uz.avtodiag.obd.care.ui.PhotoImage
import uz.avtodiag.obd.care.ui.SectionHeader
import uz.avtodiag.obd.care.ui.StatusPill
import uz.avtodiag.obd.care.ui.dateText
import uz.avtodiag.obd.care.ui.kmText
import uz.avtodiag.obd.care.ui.money
import uz.avtodiag.obd.care.ui.per100Text
import uz.avtodiag.obd.care.ui.reminders.ReminderRow
import uz.avtodiag.obd.data.db.ServiceRecordEntity
import uz.avtodiag.obd.data.db.VehicleEntity
import uz.avtodiag.obd.ui.theme.StatusColors
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import javax.inject.Inject

data class CarDetails(
    val lastOil: ServiceRecordEntity?,
    val averages: List<Pair<CarFuel, Double>>,
    val monthSpent: Long,
    val totalSpent: Long,
    val upcoming: List<ReminderItem>,
)

@HiltViewModel
class CarDetailsViewModel @Inject constructor(
    state: SavedStateHandle,
    private val garage: GarageRepository,
    services: ServiceRepository,
    fuel: FuelLogRepository,
    expenses: ExpenseRepository,
    reminders: ReminderRepository,
    val photos: PhotoStore,
) : ViewModel() {
    val id: Long = state.get<Long>("id") ?: 0L
    val car: StateFlow<VehicleEntity?> = garage.observe(id).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val details: StateFlow<CarDetails?> = combine(services.records(id), fuel.records(id), expenses.unified, reminders.items, car) { recs, fuels, unified, items, car ->
        car ?: return@combine null
        val mine = unified.filter { it.vehicleId == id }
        val zone = ZoneId.systemDefault()
        CarDetails(
            lastOil = ServiceStatusCalculator.lastByType(recs)[ServiceType.OIL.name],
            averages = car.fuels.mapNotNull { f -> FuelConsumptionCalculator.stats(fuels, f, zone).average?.let { f to it } },
            monthSpent = ExpenseAggregator.total(ExpenseAggregator.filter(mine, DateRange.month(YearMonth.now()))),
            totalSpent = ExpenseAggregator.total(mine),
            upcoming = items.filter { it.vehicleId == id && it.enabled && !it.snoozed }.take(3),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setActive() = viewModelScope.launch { garage.setActive(id) }
    fun setMileage(km: Int) = viewModelScope.launch { garage.setMileage(id, km) }
    suspend fun delete() = garage.delete(id)
    suspend fun removeFromGarage() = garage.removeFromGarage(id)
}

@Composable
fun CarDetailsScreen(
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    onServiceHistory: (Long) -> Unit,
    onOpenReminder: (ReminderItem) -> Unit,
    vm: CarDetailsViewModel = hiltViewModel(),
) {
    val car by vm.car.collectAsStateWithLifecycle()
    val d by vm.details.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var menu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf(false) }
    var kmDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            uz.avtodiag.obd.care.ui.CareTopBar(car?.title.orEmpty(), onBack) {
                IconButton(onClick = { onEdit(vm.id) }) { Icon(Icons.Default.Edit, stringResource(R.string.action_edit)) }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, stringResource(R.string.action_more)) }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        if (car?.isActive == false) {
                            DropdownMenuItem(text = { Text(stringResource(R.string.car_make_active)) }, onClick = { menu = false; vm.setActive() })
                        }
                        DropdownMenuItem(text = { Text(stringResource(R.string.car_remove_garage)) }, onClick = { menu = false; confirmRemove = true })
                        DropdownMenuItem(text = { Text(stringResource(R.string.action_delete)) }, onClick = { menu = false; confirmDelete = true })
                    }
                }
            }
        },
    ) { padding ->
        val c = car ?: return@Scaffold
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            c.photo?.let { p ->
                PhotoImage(vm.photos.file(p), Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(16.dp)))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(c.title, style = MaterialTheme.typography.headlineSmall)
                    c.plate?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                if (c.isActive) StatusPill(stringResource(R.string.car_active), StatusColors.good)
            }

            // Probeg
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Speed, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text(c.km?.let { kmText(it) } ?: stringResource(R.string.km_never), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    }
                    c.lastKmAt?.let {
                        Text(
                            stringResource(R.string.km_updated_at, dateText(Dates.ofMillis(it, ZoneId.systemDefault()))),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = { kmDialog = true }) { Text(stringResource(R.string.km_update_title)) }
                }
            }

            // Xizmat, yoqilg'i, xarajat
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(vertical = 8.dp)) {
                    val oil = d?.lastOil
                    InfoLine(
                        Icons.Default.Build,
                        oil?.let { stringResource(R.string.car_last_oil, dateText(Dates.ofEpochDay(it.date)), kmText(it.mileage)) }
                            ?: stringResource(R.string.car_last_oil_none),
                    )
                    Row(Modifier.padding(start = 52.dp)) {
                        androidx.compose.material3.TextButton(onClick = { onServiceHistory(c.id) }) { Text(stringResource(R.string.car_service_history)) }
                    }
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    val av = d?.averages.orEmpty()
                    if (av.isEmpty()) InfoLine(Icons.Default.LocalGasStation, stringResource(R.string.garage_avg_consumption) + ": " + stringResource(R.string.not_enough_data))
                    av.forEach { (f, v) -> InfoLine(Icons.Default.LocalGasStation, stringResource(R.string.car_avg_line, stringResource(f.label), per100Text(v, f))) }
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    InfoLine(Icons.Default.Payments, stringResource(R.string.car_spent_line, money(d?.monthSpent ?: 0), money(d?.totalSpent ?: 0)))
                }
            }

            // Yaqin eslatmalar
            SectionHeader(stringResource(R.string.garage_upcoming))
            Card(Modifier.fillMaxWidth()) {
                val up = d?.upcoming.orEmpty()
                if (up.isEmpty()) {
                    Text(stringResource(R.string.garage_no_upcoming), Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                up.forEachIndexed { i, item ->
                    if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    ReminderRow(item, carName = null, onClick = { if (item.source == ReminderSource.MILEAGE) kmDialog = true else onOpenReminder(item) })
                }
            }

            // Ma'lumotlar
            SectionHeader(stringResource(R.string.car_section_info))
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    LabelValue(stringResource(R.string.car_brand).trimEnd('*', ' '), c.brand.orEmpty().ifBlank { "—" })
                    LabelValue(stringResource(R.string.car_model).trimEnd('*', ' '), c.model.orEmpty().ifBlank { "—" })
                    c.year?.let { LabelValue(stringResource(R.string.car_year), it.toString()) }
                    c.color?.let { LabelValue(stringResource(R.string.car_color), it) }
                    LabelValue(stringResource(R.string.car_fuel), c.fuels.map { stringResource(it.label) }.joinToString(" + "))
                    c.vin?.let { LabelValue("VIN", it) }
                    c.purchaseDate?.let { LabelValue(stringResource(R.string.car_purchase), dateText(Dates.ofEpochDay(it))) }
                    LabelValue(stringResource(R.string.field_date), dateText(Instant.ofEpochMilli(c.createdAt).atZone(ZoneId.systemDefault()).toLocalDate()))
                    if (c.name != c.title) LabelValue(stringResource(R.string.car_diag_group), c.name)
                    c.notes?.let {
                        Spacer(Modifier.height(8.dp))
                        Text(it, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            if (!c.isActive) {
                Button(onClick = vm::setActive, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.car_make_active)) }
            }
            OutlinedButton(
                onClick = { confirmDelete = true },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) { Text(stringResource(R.string.action_delete)) }
        }
    }

    if (kmDialog) MileageDialog(car?.km, onSave = vm::setMileage, onDismiss = { kmDialog = false })
    if (confirmDelete) {
        ConfirmDialog(
            stringResource(R.string.car_delete_text),
            onConfirm = { scope.launch { vm.delete(); onBack() } },
            onDismiss = { confirmDelete = false },
            title = car?.title,
        )
    }
    if (confirmRemove) {
        ConfirmDialog(
            stringResource(R.string.car_remove_garage_text),
            onConfirm = { scope.launch { vm.removeFromGarage(); onBack() } },
            onDismiss = { confirmRemove = false },
            title = stringResource(R.string.car_remove_garage),
            confirm = stringResource(R.string.car_remove_garage),
            destructive = false,
        )
    }
}

@Composable
private fun InfoLine(icon: ImageVector, text: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}
