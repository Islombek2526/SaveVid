package uz.avtodiag.obd.care.ui.reminders

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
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
import uz.avtodiag.obd.care.data.CarePrefs
import uz.avtodiag.obd.care.data.GarageRepository
import uz.avtodiag.obd.care.data.ReminderRepository
import uz.avtodiag.obd.care.logic.CareLimits
import uz.avtodiag.obd.care.logic.ReminderEvaluator
import uz.avtodiag.obd.care.logic.TireSeason
import uz.avtodiag.obd.care.model.ReminderGroup
import uz.avtodiag.obd.care.model.ReminderType
import uz.avtodiag.obd.care.model.TriggerMode
import uz.avtodiag.obd.care.model.enumOrNull
import uz.avtodiag.obd.care.model.km
import uz.avtodiag.obd.care.model.title
import uz.avtodiag.obd.care.notify.ReminderNotifier
import uz.avtodiag.obd.care.ui.CareTopBar
import uz.avtodiag.obd.care.ui.ConfirmDialog
import uz.avtodiag.obd.care.ui.DateField
import uz.avtodiag.obd.care.ui.DropdownField
import uz.avtodiag.obd.care.ui.IntField
import uz.avtodiag.obd.care.ui.SectionHeader
import uz.avtodiag.obd.care.ui.Snack
import uz.avtodiag.obd.care.ui.TextInput
import uz.avtodiag.obd.care.ui.icon
import uz.avtodiag.obd.care.ui.kmText
import uz.avtodiag.obd.data.db.ReminderEntity
import uz.avtodiag.obd.data.db.VehicleEntity
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import javax.inject.Inject

@HiltViewModel
class ReminderEditViewModel @Inject constructor(
    state: SavedStateHandle,
    private val repo: ReminderRepository,
    private val garage: GarageRepository,
    private val prefs: CarePrefs,
    private val notifier: ReminderNotifier,
) : ViewModel() {
    val id: Long = state.get<Long>("id") ?: 0L
    val isEdit get() = id != 0L

    var cars by mutableStateOf<List<VehicleEntity>>(emptyList())
    var vehicleId by mutableLongStateOf(state.get<Long>("vehicleId") ?: 0L)
    var type by mutableStateOf(enumOrNull<ReminderType>(state.get<String>("type"))?.takeIf { it.userCreatable })
        private set
    var title by mutableStateOf("")
    var mode by mutableStateOf(TriggerMode.DATE)
        private set
    var dueDate by mutableStateOf<LocalDate?>(null)
    var dueKm by mutableStateOf("")
    var days by mutableStateOf(setOf(30, 7, 1))
        private set
    var remindKm by mutableStateOf<Int?>(null)
    var repeatMonths by mutableStateOf<Int?>(null)
    var repeatKm by mutableStateOf("")
    var enabled by mutableStateOf(true)
    var notes by mutableStateOf("")
    var errors by mutableStateOf<Map<String, Int>>(emptyMap())
    var loaded by mutableStateOf(false)
        private set
    var season by mutableStateOf(TireSeason())
        private set
    var permissionAsked by mutableStateOf(true)
        private set
    private var original: ReminderEntity? = null

    val carKm: Int? get() = cars.firstOrNull { it.id == vehicleId }?.km

    init {
        viewModelScope.launch {
            cars = garage.garageNow()
            val s = prefs.current()
            season = s.season
            permissionAsked = s.notifPermissionAsked
            if (cars.none { it.id == vehicleId }) vehicleId = (garage.active.first() ?: cars.firstOrNull())?.id ?: 0L
            val r = if (isEdit) repo.byId(id) else null
            if (r != null) {
                original = r
                vehicleId = r.vehicleId
                type = ReminderType.of(r.type)
                title = r.title.orEmpty()
                mode = TriggerMode.of(r.mode)
                dueDate = r.dueDate?.let(LocalDate::ofEpochDay)
                dueKm = r.dueKm?.toString().orEmpty()
                days = ReminderEvaluator.parseDays(r.remindDays).toSet()
                remindKm = r.remindKm
                repeatMonths = r.repeatMonths
                repeatKm = r.repeatKm?.toString().orEmpty()
                enabled = r.enabled
                notes = r.notes.orEmpty()
            } else {
                type?.let(::applyDefaults)
            }
            loaded = true
        }
    }

    fun selectType(t: ReminderType) {
        type = t
        errors = errors - "type"
        applyDefaults(t)
    }

    private fun applyDefaults(t: ReminderType) {
        if (t.dateOnly) mode = TriggerMode.DATE
        if (t == ReminderType.SEASONAL_TIRES) {
            if (dueDate == null) dueDate = season.nextAfter(LocalDate.now().minusDays(1))
            repeatMonths = null
        }
    }

    fun selectMode(m: TriggerMode) {
        mode = m
        if (m.usesKm && remindKm == null) remindKm = 500
        errors = errors - "date" - "km"
    }

    fun toggleDay(d: Int) {
        days = if (d in days) days - d else days + d
    }

    /** [typeLabel] — tanlangan tur nomi (ilova tilida): nomi u bilan bir xil bo'lsa saqlanmaydi (til almashsa ham to'g'ri). */
    suspend fun save(typeLabel: String?): Boolean {
        val e = mutableMapOf<String, Int>()
        val t = type
        val name = title.trim()
        if (t == null) e["type"] = R.string.field_required
        if (t == ReminderType.CUSTOM && name.isEmpty()) e["title"] = R.string.rem_need_name
        if (mode.usesDate && dueDate == null) e["date"] = R.string.rem_need_date
        val km = dueKm.toIntOrNull()
        if (mode.usesKm && (km == null || km <= 0 || km > CareLimits.MAX_KM)) {
            e["km"] = if (dueKm.isBlank()) R.string.rem_need_km else R.string.field_invalid
        }
        val rKm = repeatKm.toIntOrNull()?.takeIf { it > 0 }
        if (rKm != null && rKm > 500_000) e["repeatKm"] = R.string.field_invalid
        if (cars.none { it.id == vehicleId }) e["car"] = R.string.field_required
        errors = e
        if (e.isNotEmpty() || t == null) return false
        val base = original ?: ReminderEntity(vehicleId = vehicleId, type = t.name, mode = mode.name, createdAt = 0)
        repo.save(
            base.copy(
                vehicleId = vehicleId,
                type = t.name,
                title = name.takeIf { it.isNotEmpty() && it != typeLabel },
                mode = mode.name,
                dueDate = if (mode.usesDate) dueDate?.toEpochDay() else null,
                dueKm = if (mode.usesKm) km else null,
                remindDays = days.sortedDescending().joinToString(","),
                remindKm = if (mode.usesKm) remindKm else null,
                repeatMonths = if (mode.usesDate && t != ReminderType.SEASONAL_TIRES) repeatMonths else null,
                repeatKm = if (mode.usesKm) rKm else null,
                enabled = enabled,
                notes = notes,
            ),
        )
        // Tahrirlangan eslatmaning eski xabari endi noto'g'ri bo'lishi mumkin
        original?.let { notifier.cancel("rem:${it.id}") }
        return true
    }

    suspend fun delete() {
        repo.delete(id)
        notifier.cancel("rem:$id")
    }

    fun markAsked() = viewModelScope.launch {
        prefs.setPermissionAsked()
        permissionAsked = true
    }
}

private val DAY_OPTIONS = listOf(30, 14, 7, 3, 1, 0)
private val KM_OPTIONS = listOf(1000, 500, 200)
private val REPEAT_OPTIONS = listOf(1, 3, 6, 12, 24, 36)
private val MONTH_DAY = DateTimeFormatter.ofPattern("dd.MM")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReminderEditScreen(onBack: () -> Unit, vm: ReminderEditViewModel = hiltViewModel()) {
    val scope = rememberCoroutineScope()
    val res = LocalResources.current
    var confirmDelete by remember { mutableStateOf(false) }
    val type = vm.type
    val typeLabel = type?.let { stringResource(it.label) }
    var lastLabel by rememberSaveable { mutableStateOf<String?>(null) }
    val gate = rememberNotificationGate(asked = vm.permissionAsked, onAsked = { vm.markAsked() }, onFinished = onBack)
    val save: () -> Unit = {
        scope.launch {
            if (vm.save(typeLabel)) {
                Snack.show(res.getString(R.string.rem_saved))
                gate()
            }
        }
    }
    // Tur tanlanganda nomi avtomatik to'ldiriladi (foydalanuvchi o'zi yozgan bo'lsa — tegilmaydi)
    LaunchedEffect(typeLabel, vm.loaded) {
        if (!vm.loaded) return@LaunchedEffect
        if (typeLabel != null && (vm.title.isBlank() || vm.title == lastLabel)) vm.title = typeLabel
        lastLabel = typeLabel
    }

    Scaffold(
        topBar = {
            CareTopBar(stringResource(if (vm.isEdit) R.string.rem_edit_title else R.string.rem_new_title), onBack) {
                if (vm.isEdit) IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Default.Delete, stringResource(R.string.action_delete)) }
                TextButton(onClick = save, enabled = vm.loaded) { Text(stringResource(R.string.action_save)) }
            }
        },
    ) { pad ->
        if (!vm.loaded) return@Scaffold
        Column(
            Modifier.fillMaxSize().padding(pad).imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (vm.cars.size > 1) {
                DropdownField(
                    stringResource(R.string.choose_car),
                    vm.cars,
                    vm.cars.firstOrNull { it.id == vm.vehicleId } ?: vm.cars.first(),
                    { vm.vehicleId = it.id },
                    { it.title },
                    Modifier.fillMaxWidth(),
                )
            }

            // Turi
            Text(stringResource(R.string.rem_type), style = MaterialTheme.typography.titleSmall)
            vm.errors["type"]?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            ReminderGroup.entries.forEach { g ->
                val types = ReminderType.entries.filter { it.userCreatable && it.group == g }
                if (types.isNotEmpty()) {
                    Text(stringResource(g.label), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        types.forEach { t ->
                            FilterChip(
                                selected = type == t,
                                onClick = { vm.selectType(t) },
                                label = { Text(stringResource(t.label)) },
                                leadingIcon = { Icon(t.icon, null, Modifier.size(18.dp)) },
                            )
                        }
                    }
                }
            }
            if (type == null) return@Column

            TextInput(
                vm.title, { vm.title = it; vm.errors = vm.errors - "title" }, stringResource(R.string.rem_name), Modifier.fillMaxWidth(),
                error = vm.errors["title"]?.let { stringResource(it) },
            )

            // Nima bo'yicha
            if (!type.dateOnly) {
                Text(stringResource(R.string.rem_mode), style = MaterialTheme.typography.titleSmall)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    TriggerMode.entries.forEachIndexed { i, m ->
                        SegmentedButton(
                            selected = vm.mode == m,
                            onClick = { vm.selectMode(m) },
                            shape = SegmentedButtonDefaults.itemShape(i, TriggerMode.entries.size),
                        ) { Text(stringResource(m.label)) }
                    }
                }
            }

            val today = LocalDate.now()
            if (vm.mode.usesDate) {
                val past = vm.dueDate?.isBefore(today) == true
                DateField(
                    stringResource(R.string.rem_due_date), vm.dueDate, { vm.dueDate = it; vm.errors = vm.errors - "date" }, Modifier.fillMaxWidth(),
                    error = vm.errors["date"]?.let { stringResource(it) },
                    supporting = when {
                        past -> stringResource(R.string.rem_past_warning)
                        type == ReminderType.SEASONAL_TIRES ->
                            stringResource(R.string.rem_season_hint, vm.season.winter.format(MONTH_DAY), vm.season.summer.format(MONTH_DAY))
                        type.group == ReminderGroup.DOCUMENTS -> stringResource(R.string.rem_doc_hint)
                        else -> null
                    },
                )
            }
            if (vm.mode.usesKm) {
                val km = vm.dueKm.toIntOrNull()
                val carKm = vm.carKm
                IntField(
                    vm.dueKm, { vm.dueKm = it; vm.errors = vm.errors - "km" }, stringResource(R.string.rem_due_km), Modifier.fillMaxWidth(),
                    error = vm.errors["km"]?.let { stringResource(it) },
                    supporting = when {
                        km != null && carKm != null && km <= carKm -> stringResource(R.string.rem_km_passed)
                        carKm != null -> stringResource(R.string.rem_current_km, kmText(carKm))
                        else -> null
                    },
                    suffix = "km",
                )
            }

            // Qachon eslatish
            if (vm.mode.usesDate) {
                SectionHeader(stringResource(R.string.rem_remind_days))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    DAY_OPTIONS.forEach { d ->
                        FilterChip(selected = d in vm.days, onClick = { vm.toggleDay(d) }, label = { Text(remindDayLabel(d)) })
                    }
                }
            }
            if (vm.mode.usesKm) {
                SectionHeader(stringResource(R.string.rem_remind_km))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KM_OPTIONS.forEach { k ->
                        FilterChip(
                            selected = vm.remindKm == k,
                            onClick = { vm.remindKm = if (vm.remindKm == k) null else k },
                            label = { Text(kmText(k)) },
                        )
                    }
                }
            }

            // Takrorlash
            if (type != ReminderType.SEASONAL_TIRES) {
                SectionHeader(stringResource(R.string.rem_repeat))
                if (vm.mode.usesDate) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        FilterChip(selected = vm.repeatMonths == null, onClick = { vm.repeatMonths = null }, label = { Text(stringResource(R.string.rem_repeat_none)) })
                        REPEAT_OPTIONS.forEach { m ->
                            FilterChip(selected = vm.repeatMonths == m, onClick = { vm.repeatMonths = m }, label = { Text(repeatMonthsLabel(m)) })
                        }
                    }
                }
                if (vm.mode.usesKm) {
                    IntField(
                        vm.repeatKm, { vm.repeatKm = it; vm.errors = vm.errors - "repeatKm" }, stringResource(R.string.rem_repeat_km), Modifier.fillMaxWidth(),
                        error = vm.errors["repeatKm"]?.let { stringResource(it) },
                        suffix = "km",
                    )
                }
            }

            TextInput(vm.notes, { vm.notes = it }, stringResource(R.string.field_notes), Modifier.fillMaxWidth(), singleLine = false, maxLength = 500)

            if (vm.isEdit) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.rem_enabled), Modifier.weight(1f))
                    Switch(checked = vm.enabled, onCheckedChange = { vm.enabled = it })
                }
            }
        }
    }

    if (confirmDelete) {
        ConfirmDialog(
            stringResource(R.string.rem_delete_confirm),
            onConfirm = { scope.launch { vm.delete(); onBack() } },
            onDismiss = { confirmDelete = false },
        )
    }
}
