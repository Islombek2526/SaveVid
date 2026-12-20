package uz.avtodiag.obd.care.ui.expense

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
import uz.avtodiag.obd.care.data.GarageRepository
import uz.avtodiag.obd.care.data.Ticker
import uz.avtodiag.obd.care.logic.BudgetLevel
import uz.avtodiag.obd.care.logic.DateRange
import uz.avtodiag.obd.care.logic.ExpenseAggregator
import uz.avtodiag.obd.care.logic.UnifiedExpense
import uz.avtodiag.obd.care.model.UnifiedCategory
import uz.avtodiag.obd.care.model.shortTitle
import uz.avtodiag.obd.care.ui.CarIcon
import uz.avtodiag.obd.care.ui.ChartColors
import uz.avtodiag.obd.care.ui.DonutChart
import uz.avtodiag.obd.care.ui.EmptyState
import uz.avtodiag.obd.care.ui.MoneyField
import uz.avtodiag.obd.care.ui.SectionHeader
import uz.avtodiag.obd.care.ui.Slice
import uz.avtodiag.obd.care.ui.UsageBar
import uz.avtodiag.obd.care.ui.icon
import uz.avtodiag.obd.care.ui.money
import uz.avtodiag.obd.care.ui.monthTitle
import uz.avtodiag.obd.care.ui.rememberMoneyFormat
import uz.avtodiag.obd.care.ui.slotMap
import uz.avtodiag.obd.ui.theme.StatusColors
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject
import kotlin.math.roundToInt

enum class HomeMode { MONTH, YEAR, ALL }

data class HomePeriod(val mode: HomeMode, val month: YearMonth, val year: Int) {
    fun range(): DateRange = when (mode) {
        HomeMode.MONTH -> DateRange.month(month)
        HomeMode.YEAR -> DateRange.year(year)
        HomeMode.ALL -> DateRange.ALL
    }

    fun previous(): DateRange? = when (mode) {
        HomeMode.MONTH -> DateRange.month(month.minusMonths(1))
        HomeMode.YEAR -> DateRange.year(year - 1)
        HomeMode.ALL -> null
    }
}

data class ExpenseHomeState(
    val vehicleId: Long?,
    val period: HomePeriod,
    val items: List<UnifiedExpense>,
    val total: Long,
    val change: Double?,
    val categories: List<Pair<UnifiedCategory, Long>>,
    val slots: Map<UnifiedCategory, Int>,
    val budget: Long?,
    val carNames: Map<Long, String>,
    val canGoNext: Boolean,
)

@HiltViewModel
class ExpenseHomeViewModel @Inject constructor(
    private val state: SavedStateHandle,
    private val repo: ExpenseRepository,
    garage: GarageRepository,
) : ViewModel() {
    val all: StateFlow<Boolean> = state.getStateFlow("expAll", false)
    private val period = MutableStateFlow(HomePeriod(HomeMode.MONTH, YearMonth.now(), LocalDate.now().year))
    val periodState: StateFlow<HomePeriod> = period

    fun setCar(id: Long) {
        state["expAll"] = id == 0L
    }

    fun setMode(m: HomeMode) {
        period.value = period.value.copy(mode = m)
    }

    fun shift(delta: Int) {
        val p = period.value
        period.value = when (p.mode) {
            HomeMode.MONTH -> p.copy(month = p.month.plusMonths(delta.toLong()).let { if (it.isAfter(YearMonth.now())) YearMonth.now() else it })
            HomeMode.YEAR -> p.copy(year = (p.year + delta).coerceAtMost(LocalDate.now().year))
            HomeMode.ALL -> p
        }
    }

    fun setBudget(vehicleId: Long, amount: Long?) = viewModelScope.launch { repo.setBudget(vehicleId, amount) }

    val ui: StateFlow<ExpenseHomeState?> = combine(
        repo.unified,
        garage.garage,
        garage.active,
        combine(all, period) { a, p -> a to p },
        combine(repo.budgets, Ticker.today) { b, t -> b to t },
    ) { list, cars, active, (allCars, p), (budgets, today) ->
        if (cars.isEmpty()) return@combine null
        val vid = if (allCars) null else (active ?: cars.first()).id
        val scope = list.filter { vid == null || it.vehicleId == vid }
        val items = ExpenseAggregator.filter(scope, p.range())
        val total = ExpenseAggregator.total(items)
        val prev = p.previous()?.let { ExpenseAggregator.total(ExpenseAggregator.filter(scope, it)) }
        ExpenseHomeState(
            vehicleId = vid,
            period = p,
            items = items,
            total = total,
            change = prev?.let { ExpenseAggregator.changePercent(total, it) },
            categories = ExpenseAggregator.byCategory(items),
            // Rang turkumga bog'liq: butun davr bo'yicha tartib (davr almashganda ranglar ko'chmaydi)
            slots = slotMap(ExpenseAggregator.byCategory(scope).associate { it.first to it.second.toDouble() }),
            budget = vid?.let { budgets[it] },
            carNames = cars.associate { it.id to it.shortTitle },
            canGoNext = when (p.mode) {
                HomeMode.MONTH -> p.month.isBefore(YearMonth.from(today))
                HomeMode.YEAR -> p.year < today.year
                HomeMode.ALL -> false
            },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

class ExpenseHomeActions(
    val onAdd: (vehicleId: Long, category: String) -> Unit,
    val onAddService: (Long) -> Unit,
    val onOpen: (UnifiedExpense) -> Unit,
    val onAll: (vehicleId: Long?, category: String, range: DateRange?) -> Unit,
    val onReport: (Long?) -> Unit,
)

@Composable
fun ExpenseHomeContent(
    vm: ExpenseHomeViewModel,
    hasCars: Boolean,
    actions: ExpenseHomeActions,
    onAddCar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val st by vm.ui.collectAsStateWithLifecycle()
    if (!hasCars) {
        EmptyState(CarIcon, stringResource(R.string.need_car_first), modifier, action = stringResource(R.string.car_add), onAction = onAddCar)
        return
    }
    val s = st ?: return
    var budgetDialog by remember { mutableStateOf(false) }
    var selectedSlice by rememberSaveable(s.period, s.vehicleId) { mutableStateOf<Int?>(null) }

    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "period") { PeriodBar(s, vm) }
        item(key = "total") { TotalCard(s) }
        if (s.vehicleId != null && s.period.mode == HomeMode.MONTH) {
            item(key = "budget") { BudgetCard(s.total, s.budget) { budgetDialog = true } }
        }
        if (s.items.isEmpty()) {
            item(key = "empty") {
                EmptyState(UnifiedCategory.OTHER.icon, stringResource(R.string.exp_empty), text = stringResource(R.string.exp_empty_text))
            }
        } else {
            item(key = "donut") {
                CategoryCard(s, selectedSlice, { selectedSlice = it }) { cat ->
                    actions.onAll(s.vehicleId, cat.name, s.period.range().takeIf { s.period.mode != HomeMode.ALL })
                }
            }
            item(key = "recentHeader") {
                SectionHeader(
                    stringResource(R.string.exp_recent),
                    action = stringResource(R.string.all_items),
                    onAction = { actions.onAll(s.vehicleId, "", s.period.range().takeIf { s.period.mode != HomeMode.ALL }) },
                )
            }
            items(s.items.take(5), key = { it.source.name + it.id }) { e ->
                UnifiedRow(e, if (s.vehicleId == null) s.carNames[e.vehicleId] else null, onClick = { actions.onOpen(e) })
            }
        }
    }

    if (budgetDialog && s.vehicleId != null) {
        BudgetDialog(
            current = s.budget,
            onSave = { vm.setBudget(s.vehicleId, it); budgetDialog = false },
            onDismiss = { budgetDialog = false },
        )
    }
}

@Composable
private fun PeriodBar(s: ExpenseHomeState, vm: ExpenseHomeViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            val modes = HomeMode.entries
            modes.forEachIndexed { i, m ->
                SegmentedButton(
                    selected = s.period.mode == m,
                    onClick = { vm.setMode(m) },
                    shape = SegmentedButtonDefaults.itemShape(i, modes.size),
                ) {
                    Text(
                        stringResource(
                            when (m) {
                                HomeMode.MONTH -> R.string.period_month
                                HomeMode.YEAR -> R.string.period_year
                                HomeMode.ALL -> R.string.period_all
                            },
                        ),
                        maxLines = 1,
                    )
                }
            }
        }
        if (s.period.mode != HomeMode.ALL) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { vm.shift(-1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.period_prev)) }
                Text(
                    if (s.period.mode == HomeMode.MONTH) monthTitle(s.period.month) else s.period.year.toString(),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                IconButton(onClick = { vm.shift(1) }, enabled = s.canGoNext) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.period_next))
                }
            }
        }
    }
}

@Composable
private fun TotalCard(s: ExpenseHomeState) {
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.exp_total), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(money(s.total), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.SemiBold)
            s.change?.let { ch ->
                val pct = ch.roundToInt()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    when {
                        pct >= 1 -> {
                            Icon(Icons.Default.ArrowUpward, null, Modifier.size(18.dp), tint = StatusColors.bad)
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.exp_change_up, pct), color = StatusColors.bad, style = MaterialTheme.typography.bodyMedium)
                        }
                        pct <= -1 -> {
                            Icon(Icons.Default.ArrowDownward, null, Modifier.size(18.dp), tint = StatusColors.good)
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.exp_change_down, -pct), color = StatusColors.good, style = MaterialTheme.typography.bodyMedium)
                        }
                        else -> Text(stringResource(R.string.exp_change_same), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

@Composable
fun BudgetCard(spent: Long, budget: Long?, onClick: () -> Unit) {
    OutlinedCard(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.exp_budget), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                if (budget == null) {
                    Text(stringResource(R.string.exp_budget_set), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                } else {
                    Text(stringResource(R.string.exp_budget_of, money(spent), money(budget)), style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (budget != null && budget > 0) {
                val level = ExpenseAggregator.budgetLevel(spent, budget)
                val color = when (level) {
                    BudgetLevel.OK -> StatusColors.good
                    BudgetLevel.WARN -> StatusColors.soon
                    BudgetLevel.OVER -> StatusColors.bad
                }
                UsageBar(spent.toDouble() / budget, color, Modifier.height(8.dp))
                Text(
                    if (spent <= budget) stringResource(R.string.exp_budget_left, money(budget - spent)) else stringResource(R.string.exp_budget_over, money(spent - budget)),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (level == BudgetLevel.OK) MaterialTheme.colorScheme.onSurfaceVariant else color,
                )
            }
        }
    }
}

@Composable
fun BudgetDialog(current: Long?, onSave: (Long?) -> Unit, onDismiss: () -> Unit) {
    var digits by remember { mutableStateOf(current?.toString().orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.exp_budget)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.exp_budget_text), style = MaterialTheme.typography.bodyMedium)
                MoneyField(digits, { digits = it }, stringResource(R.string.field_amount))
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(digits.toLongOrNull()?.takeIf { it > 0 }) }) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = {
            Row {
                if (current != null) TextButton(onClick = { onSave(null) }) { Text(stringResource(R.string.exp_budget_remove)) }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
            }
        },
    )
}

/** Halqa + tartiblangan ro'yxat (izoh va aniq qiymatlar). Qatorni bosish — shu turkum ro'yxati. */
@Composable
private fun CategoryCard(s: ExpenseHomeState, selected: Int?, onSelect: (Int?) -> Unit, onCategory: (UnifiedCategory) -> Unit) {
    val moneyFmt = rememberMoneyFormat()
    // 8 dan ko'p turkum bo'lsa — oxirgilari "Boshqalar" bo'lagiga yig'iladi
    val otherName = stringResource(R.string.exp_other_slice)
    val grouped = s.categories.groupBy { (c, _) -> s.slots[c] ?: (ChartColors.MAX_SLICES - 1) }.toSortedMap()
    val slices = grouped.map { (slot, list) ->
        val name = if (list.size == 1) stringResource(list[0].first.label) else otherName
        Slice(name, list.sumOf { it.second }.toDouble(), ChartColors.slot(slot))
    }.sortedByDescending { it.value }
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.exp_by_category), style = MaterialTheme.typography.titleMedium)
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                DonutChart(
                    slices = slices,
                    centerValue = moneyFmt(s.total.toDouble()),
                    centerLabel = stringResource(R.string.total),
                    valueText = moneyFmt,
                    selected = selected,
                    onSelect = onSelect,
                    description = stringResource(R.string.exp_by_category),
                )
            }
            s.categories.forEach { (c, amount) ->
                val pct = if (s.total > 0) (amount * 100.0 / s.total).roundToInt() else 0
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { onCategory(c) }.padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(12.dp).clip(RoundedCornerShape(3.dp)).background(categoryColor(c, s.slots)))
                    Spacer(Modifier.width(10.dp))
                    Icon(c.icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(c.label), Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(stringResource(R.string.exp_share_of_total, money(amount), pct), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
