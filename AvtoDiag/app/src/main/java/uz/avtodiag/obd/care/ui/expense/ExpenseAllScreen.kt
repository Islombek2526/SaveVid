package uz.avtodiag.obd.care.ui.expense

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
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
import uz.avtodiag.obd.care.data.ExpenseRepository
import uz.avtodiag.obd.care.data.FuelLogRepository
import uz.avtodiag.obd.care.data.GarageRepository
import uz.avtodiag.obd.care.data.ServiceRepository
import uz.avtodiag.obd.care.data.Ticker
import uz.avtodiag.obd.care.logic.DateRange
import uz.avtodiag.obd.care.logic.ExpenseAggregator
import uz.avtodiag.obd.care.logic.ExpenseSource
import uz.avtodiag.obd.care.logic.UnifiedExpense
import uz.avtodiag.obd.care.model.CarFuel
import uz.avtodiag.obd.care.model.ServiceType
import uz.avtodiag.obd.care.model.UnifiedCategory
import uz.avtodiag.obd.care.model.enumOrNull
import uz.avtodiag.obd.care.model.shortTitle
import uz.avtodiag.obd.care.model.title
import uz.avtodiag.obd.care.ui.CareTopBar
import uz.avtodiag.obd.care.ui.ConfirmDialog
import uz.avtodiag.obd.care.ui.DateField
import uz.avtodiag.obd.care.ui.EmptyState
import uz.avtodiag.obd.care.ui.MoneyField
import uz.avtodiag.obd.care.ui.dateText
import uz.avtodiag.obd.care.ui.icon
import uz.avtodiag.obd.care.ui.money
import java.time.LocalDate
import javax.inject.Inject

data class ExpenseFilter(
    val query: String = "",
    val categories: Set<UnifiedCategory> = emptySet(),
    val preset: PeriodPreset = PeriodPreset.ALL,
    val custom: DateRange? = null,
    val min: Long? = null,
    val max: Long? = null,
) {
    /** Qidiruvdan tashqari faol filtrlar soni (belgi ustidagi raqam). */
    val count: Int get() = (if (categories.isNotEmpty()) 1 else 0) + (if (preset != PeriodPreset.ALL) 1 else 0) + (if (min != null || max != null) 1 else 0)
}

data class ExpenseAllState(
    val title: String = "",
    val days: List<Pair<LocalDate, List<UnifiedExpense>>> = emptyList(),
    val total: Long = 0,
    val count: Int = 0,
    val carNames: Map<Long, String> = emptyMap(),
    val showCar: Boolean = false,
    val loaded: Boolean = false,
)

@HiltViewModel
class ExpenseAllViewModel @Inject constructor(
    state: SavedStateHandle,
    garage: GarageRepository,
    private val expenses: ExpenseRepository,
    private val fuels: FuelLogRepository,
    private val services: ServiceRepository,
) : ViewModel() {
    private val vehicleId: Long? = state.get<Long>("vehicleId")?.takeIf { it > 0 }
    val filter = MutableStateFlow(
        ExpenseFilter(
            categories = setOfNotNull(enumOrNull<UnifiedCategory>(state.get<String>("category"))),
            preset = if ((state.get<Long>("from") ?: -1L) >= 0 || (state.get<Long>("to") ?: -1L) >= 0) PeriodPreset.CUSTOM else PeriodPreset.ALL,
            custom = DateRange(
                state.get<Long>("from")?.takeIf { it >= 0 }?.let(LocalDate::ofEpochDay),
                state.get<Long>("to")?.takeIf { it >= 0 }?.let(LocalDate::ofEpochDay),
            ).takeIf { it.from != null || it.to != null },
        ),
    )

    /** Qidiruv uchun nomlar (UI beradi: turkum, xizmat turi, yoqilg'i nomlari). */
    private val labels = MutableStateFlow<Map<String, String>>(emptyMap())
    fun setLabels(map: Map<String, String>) { labels.value = map }

    val ui: StateFlow<ExpenseAllState> = combine(expenses.unified, garage.garage, filter, labels, Ticker.today) { list, cars, f, names, today ->
        val range = f.preset.range(today, f.custom)
        val q = f.query.trim().lowercase()
        val shown = list.filter { e ->
            (vehicleId == null || e.vehicleId == vehicleId) &&
                e.date in range &&
                (f.categories.isEmpty() || e.category in f.categories) &&
                (f.min == null || e.amount >= f.min) && (f.max == null || e.amount <= f.max) &&
                (q.isEmpty() || searchText(e, names).contains(q))
        }
        ExpenseAllState(
            title = vehicleId?.let { id -> cars.firstOrNull { it.id == id }?.title }.orEmpty(),
            days = ExpenseAggregator.byDay(shown),
            total = ExpenseAggregator.total(shown),
            count = shown.size,
            carNames = cars.associate { it.id to it.shortTitle },
            showCar = vehicleId == null && cars.size > 1,
            loaded = true,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ExpenseAllState())

    private fun searchText(e: UnifiedExpense, names: Map<String, String>): String = buildString {
        append(e.title.orEmpty()).append(' ').append(e.notes.orEmpty()).append(' ')
        append(names["c:" + e.category.name].orEmpty()).append(' ')
        e.serviceType?.let { append(names["s:" + it.name].orEmpty()).append(' ') }
        e.fuel?.let { append(names["f:" + it.name].orEmpty()) }
    }.lowercase()

    fun delete(e: UnifiedExpense) = viewModelScope.launch {
        when (e.source) {
            ExpenseSource.FUEL -> fuels.delete(e.id)
            ExpenseSource.SERVICE -> services.delete(e.id)
            ExpenseSource.OTHER -> expenses.delete(e.id)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpenseAllScreen(onBack: () -> Unit, onOpen: (UnifiedExpense) -> Unit, vm: ExpenseAllViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val f by vm.filter.collectAsStateWithLifecycle()
    var sheet by remember { mutableStateOf(false) }
    var toDelete by remember { mutableStateOf<UnifiedExpense?>(null) }

    // Qidiruv uchun nomlar (barcha tillarda to'g'ri ishlashi uchun resurslardan)
    val names = buildMap {
        UnifiedCategory.entries.forEach { put("c:" + it.name, stringResource(it.label)) }
        ServiceType.entries.forEach { put("s:" + it.name, stringResource(it.label)) }
        CarFuel.entries.forEach { put("f:" + it.name, stringResource(it.label)) }
    }
    LaunchedEffect(names) { vm.setLabels(names) }

    Scaffold(
        topBar = {
            CareTopBar(stringResource(R.string.exp_all_title) + if (ui.title.isNotEmpty()) " · " + ui.title else "", onBack) {
                IconButton(onClick = { sheet = true }) {
                    BadgedBox(badge = { if (f.count > 0) Badge { Text(f.count.toString()) } }) {
                        Icon(Icons.Default.FilterList, stringResource(R.string.exp_filter_title))
                    }
                }
            }
        },
    ) { padding ->
        if (!ui.loaded) return@Scaffold
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "search") {
                OutlinedTextField(
                    value = f.query,
                    onValueChange = { q -> vm.filter.value = vm.filter.value.copy(query = q.take(60)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                    trailingIcon = {
                        if (f.query.isNotEmpty()) {
                            IconButton(onClick = { vm.filter.value = vm.filter.value.copy(query = "") }) { Icon(Icons.Default.Close, stringResource(R.string.action_clear)) }
                        }
                    },
                    placeholder = { Text(stringResource(R.string.exp_search_hint)) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                )
            }
            item(key = "summary") {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(periodLabel(f.preset, f.custom), style = MaterialTheme.typography.labelLarge)
                        Text(
                            pluralStringResource(R.plurals.n_records, ui.count, ui.count) + " · " + stringResource(R.string.exp_swipe_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(money(ui.total), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                }
            }
            if (ui.days.isEmpty()) {
                item(key = "empty") { EmptyState(Icons.Default.Search, stringResource(R.string.exp_none_found)) }
            }
            ui.days.forEach { (day, list) ->
                item(key = "d$day") {
                    Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(dateText(day), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(money(list.sumOf { it.amount }), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                items(list, key = { it.source.name + it.id }) { e ->
                    SwipeRow(e, if (ui.showCar) ui.carNames[e.vehicleId] else null, onOpen = { onOpen(e) }, onDelete = { toDelete = e })
                }
            }
        }
    }

    if (sheet) {
        FilterSheet(f, onApply = { vm.filter.value = it.copy(query = vm.filter.value.query); sheet = false }, onDismiss = { sheet = false })
    }
    toDelete?.let { e ->
        ConfirmDialog(
            stringResource(R.string.delete_confirm) + "\n\n" + unifiedTitle(e) + " — " + money(e.amount),
            onConfirm = { vm.delete(e) },
            onDismiss = { toDelete = null },
        )
    }
}

/** Chapga surilsa — o'chirish so'raladi (tasdiqsiz o'chmaydi, qator joyiga qaytadi). */
@Composable
private fun SwipeRow(e: UnifiedExpense, carName: String?, onOpen: () -> Unit, onDelete: () -> Unit) {
    val state = rememberSwipeToDismissBoxState()
    val scope = rememberCoroutineScope()
    SwipeToDismissBox(
        state = state,
        enableDismissFromStartToEnd = false,
        enableDismissFromEndToStart = true,
        onDismiss = { v ->
            if (v == SwipeToDismissBoxValue.EndToStart) onDelete()
            scope.launch { state.reset() }
        },
        backgroundContent = {
            Box(
                Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.errorContainer).padding(horizontal = 20.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Icon(Icons.Default.Delete, stringResource(R.string.action_delete), tint = MaterialTheme.colorScheme.onErrorContainer)
            }
        },
    ) {
        UnifiedRow(e, carName, onClick = onOpen, showDate = false)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilterSheet(initial: ExpenseFilter, onApply: (ExpenseFilter) -> Unit, onDismiss: () -> Unit) {
    var f by remember { mutableStateOf(initial) }
    var minText by remember { mutableStateOf(initial.min?.toString().orEmpty()) }
    var maxText by remember { mutableStateOf(initial.max?.toString().orEmpty()) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(stringResource(R.string.exp_filter_title), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.exp_filter_period), style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                PeriodPreset.entries.forEach { p ->
                    FilterChip(
                        selected = f.preset == p,
                        onClick = { f = f.copy(preset = p) },
                        label = { Text(if (p == PeriodPreset.CUSTOM) stringResource(R.string.period_custom) else periodLabel(p, null)) },
                    )
                }
            }
            if (f.preset == PeriodPreset.CUSTOM) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DateField(
                        stringResource(R.string.period_from), f.custom?.from,
                        { d -> f = f.copy(custom = DateRange(d, f.custom?.to)) }, Modifier.weight(1f),
                        max = f.custom?.to ?: LocalDate.now(), clearable = true,
                    )
                    DateField(
                        stringResource(R.string.period_to), f.custom?.to,
                        { d -> f = f.copy(custom = DateRange(f.custom?.from, d)) }, Modifier.weight(1f),
                        min = f.custom?.from, max = LocalDate.now(), clearable = true,
                    )
                }
            }
            Text(stringResource(R.string.exp_filter_categories), style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                UnifiedCategory.entries.forEach { c ->
                    val on = c in f.categories
                    FilterChip(
                        selected = on,
                        onClick = { f = f.copy(categories = if (on) f.categories - c else f.categories + c) },
                        label = { Text(stringResource(c.label)) },
                        leadingIcon = { Icon(c.icon, null, Modifier.size(18.dp)) },
                    )
                }
            }
            Text(stringResource(R.string.exp_filter_amount), style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MoneyField(minText, { minText = it }, stringResource(R.string.exp_amount_from), Modifier.weight(1f))
                MoneyField(maxText, { maxText = it }, stringResource(R.string.exp_amount_to), Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp, bottom = 16.dp)) {
                OutlinedButton(onClick = { onApply(ExpenseFilter()) }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.exp_filter_reset)) }
                Button(
                    onClick = {
                        val lo = minText.toLongOrNull()
                        val hi = maxText.toLongOrNull()
                        val (a, b) = if (lo != null && hi != null && lo > hi) hi to lo else lo to hi
                        onApply(f.copy(min = a, max = b, custom = if (f.preset == PeriodPreset.CUSTOM) f.custom else null))
                    },
                    modifier = Modifier.weight(1f),
                ) { Text(stringResource(R.string.exp_filter_apply)) }
            }
        }
    }
}
