package uz.avtodiag.obd.care.ui.service

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import uz.avtodiag.obd.R
import uz.avtodiag.obd.care.data.GarageRepository
import uz.avtodiag.obd.care.data.BudgetChecker
import uz.avtodiag.obd.care.data.ServiceRepository
import uz.avtodiag.obd.care.data.ServiceVisit
import uz.avtodiag.obd.care.logic.CareLimits
import uz.avtodiag.obd.care.model.ServiceType
import uz.avtodiag.obd.care.model.enumOrNull
import uz.avtodiag.obd.care.model.km
import uz.avtodiag.obd.care.ui.CareTopBar
import uz.avtodiag.obd.care.ui.Snack
import uz.avtodiag.obd.care.ui.expense.rememberBudgetText
import uz.avtodiag.obd.care.ui.ConfirmDialog
import uz.avtodiag.obd.care.ui.DateField
import uz.avtodiag.obd.care.ui.IntField
import uz.avtodiag.obd.care.ui.MoneyField
import uz.avtodiag.obd.care.ui.SuggestField
import uz.avtodiag.obd.care.ui.TextInput
import uz.avtodiag.obd.care.ui.icon
import uz.avtodiag.obd.care.ui.kmText
import uz.avtodiag.obd.care.ui.money
import uz.avtodiag.obd.data.db.ServiceRecordEntity
import java.time.LocalDate
import javax.inject.Inject

@HiltViewModel
class ServiceEditViewModel @Inject constructor(
    state: SavedStateHandle,
    private val repo: ServiceRepository,
    private val garage: GarageRepository,
    private val budgets: BudgetChecker,
) : ViewModel() {
    val vehicleId: Long = state.get<Long>("vehicleId") ?: 0L
    val id: Long = state.get<Long>("id") ?: 0L

    val selected = mutableStateListOf<ServiceType>().apply {
        addAll(state.get<String>("types").orEmpty().split(',').mapNotNull { enumOrNull<ServiceType>(it.trim()) }.distinct())
    }
    var customTitle by mutableStateOf("")
    var date by mutableStateOf(LocalDate.now())
    var mileage by mutableStateOf("")
    var parts by mutableStateOf("")
    var labor by mutableStateOf("")
    var partBrand by mutableStateOf("")
    var center by mutableStateOf("")
    var notes by mutableStateOf("")
    var carKm by mutableStateOf<Int?>(null)
    var brands by mutableStateOf(emptyList<String>())
    var centers by mutableStateOf(emptyList<String>())
    var loaded by mutableStateOf(false)
    var errors by mutableStateOf<Map<String, Int>>(emptyMap())
    private var original: ServiceRecordEntity? = null

    init {
        viewModelScope.launch {
            val car = garage.byId(vehicleId)
            carKm = car?.km
            brands = repo.brandSuggestions()
            centers = repo.centerSuggestions()
            if (id != 0L) {
                repo.record(id)?.let { r ->
                    original = r
                    selected.clear()
                    selected.add(ServiceType.of(r.type))
                    customTitle = r.customTitle.orEmpty()
                    date = LocalDate.ofEpochDay(r.date)
                    mileage = r.mileage.toString()
                    parts = r.partsCost?.toString().orEmpty()
                    labor = r.laborCost?.toString().orEmpty()
                    partBrand = r.partBrand.orEmpty()
                    center = r.serviceCenter.orEmpty()
                    notes = r.notes.orEmpty()
                }
            } else {
                mileage = carKm?.toString().orEmpty()
            }
            loaded = true
        }
    }

    val isEdit get() = id != 0L
    val total: Long get() = (parts.toLongOrNull() ?: 0) + (labor.toLongOrNull() ?: 0)

    fun toggle(t: ServiceType) {
        if (isEdit) {
            selected.clear()
            selected.add(t)
        } else if (t in selected) selected.remove(t) else selected.add(t)
    }

    suspend fun save(): Boolean {
        val e = mutableMapOf<String, Int>()
        if (selected.isEmpty()) e["types"] = R.string.svc_select_type
        val km = mileage.toIntOrNull()
        if (km == null || km > CareLimits.MAX_KM) e["mileage"] = if (mileage.isBlank()) R.string.field_required else R.string.field_invalid
        if (date.isAfter(LocalDate.now())) e["date"] = R.string.date_future
        errors = e
        if (e.isNotEmpty() || km == null) return false
        val p = parts.toLongOrNull()
        val l = labor.toLongOrNull()
        val o = original
        if (o != null) {
            val t = selected.first()
            repo.update(
                o.copy(
                    type = t.name, customTitle = customTitle.trim().takeIf { it.isNotEmpty() && t == ServiceType.OTHER },
                    date = date.toEpochDay(), mileage = km, partsCost = p, laborCost = l,
                    partBrand = partBrand.trim().ifEmpty { null }, serviceCenter = center.trim().ifEmpty { null },
                    notes = notes.trim().ifEmpty { null },
                ),
            )
        } else {
            repo.add(vehicleId, ServiceVisit(selected.toList(), customTitle, date, km, p, l, partBrand, center, notes))
        }
        return true
    }

    suspend fun delete() = repo.delete(id)

    /** Saqlangandan keyin: shu oy byudjeti holati (xarajat bo'lsa). */
    suspend fun budgetStatus(): BudgetChecker.Status? =
        if ((parts.toLongOrNull() ?: 0) + (labor.toLongOrNull() ?: 0) > 0) budgets.check(vehicleId, date) else null
}

@Composable
fun ServiceEditScreen(onBack: () -> Unit, vm: ServiceEditViewModel = hiltViewModel()) {
    val scope = rememberCoroutineScope()
    var confirmDelete by remember { mutableStateOf(false) }
    val res = LocalResources.current
    val budgetText = rememberBudgetText()
    val save: () -> Unit = {
        scope.launch {
            if (vm.save()) {
                val b = vm.budgetStatus()?.let(budgetText)
                Snack.show(listOfNotNull(res.getString(R.string.saved), b).joinToString("\n"), long = b != null)
                onBack()
            }
        }
    }
    Scaffold(
        topBar = {
            CareTopBar(stringResource(if (vm.isEdit) R.string.svc_edit_title else R.string.svc_new_title), onBack) {
                if (vm.isEdit) IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Default.Delete, stringResource(R.string.action_delete)) }
                TextButton(onClick = save, enabled = vm.loaded) { Text(stringResource(R.string.action_save)) }
            }
        },
    ) { padding ->
        if (!vm.loaded) return@Scaffold
        val err = vm.errors
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(R.string.svc_types), style = MaterialTheme.typography.titleMedium)
            if (!vm.isEdit) Text(stringResource(R.string.svc_types_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            err["types"]?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            TypeGrid(vm.selected, vm::toggle)

            if (ServiceType.OTHER in vm.selected) {
                TextInput(vm.customTitle, { vm.customTitle = it }, stringResource(R.string.svc_custom_title))
            }
            DateField(stringResource(R.string.field_date), vm.date, { it?.let { d -> vm.date = d } }, max = LocalDate.now(), error = err["date"]?.let { stringResource(it) })
            IntField(
                vm.mileage, { vm.mileage = it }, stringResource(R.string.field_mileage),
                error = err["mileage"]?.let { stringResource(it) },
                supporting = vm.carKm?.let { stringResource(R.string.svc_mileage_hint, kmText(it)) },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MoneyField(vm.parts, { vm.parts = it }, stringResource(R.string.svc_parts_cost), Modifier.weight(1f))
                MoneyField(vm.labor, { vm.labor = it }, stringResource(R.string.svc_labor_cost), Modifier.weight(1f))
            }
            Text(stringResource(R.string.svc_total, money(vm.total)), style = MaterialTheme.typography.titleMedium)
            if (vm.selected.size > 1) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                    Text(
                        stringResource(R.string.svc_split_note, vm.selected.size),
                        Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            SuggestField(vm.partBrand, { vm.partBrand = it }, stringResource(R.string.svc_part_brand), vm.brands)
            SuggestField(vm.center, { vm.center = it }, stringResource(R.string.svc_center), vm.centers)
            TextInput(vm.notes, { vm.notes = it }, stringResource(R.string.field_notes), singleLine = false, maxLength = 500)
            Spacer(Modifier.height(8.dp))
            Button(onClick = save, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text(stringResource(R.string.action_save)) }
        }
    }
    if (confirmDelete) {
        ConfirmDialog(stringResource(R.string.svc_record_delete), onConfirm = { scope.launch { vm.delete(); onBack() } }, onDismiss = { confirmDelete = false })
    }
}

/** Xizmat turlari jadvali (3 ustun): belgi va nom, tanlanganlari ajralib turadi. */
@Composable
private fun TypeGrid(selected: List<ServiceType>, onToggle: (ServiceType) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ServiceType.entries.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { t ->
                    val on = t in selected
                    OutlinedCard(
                        onClick = { onToggle(t) },
                        modifier = Modifier.weight(1f).heightIn(min = 84.dp),
                        colors = CardDefaults.outlinedCardColors(
                            containerColor = if (on) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                        ),
                        border = BorderStroke(if (on) 2.dp else 1.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Column(
                            Modifier.fillMaxWidth().padding(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(t.icon, null, Modifier.size(26.dp), tint = if (on) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary)
                            Text(
                                stringResource(t.label),
                                style = MaterialTheme.typography.labelMedium,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                color = if (on) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}
