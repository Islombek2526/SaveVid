package uz.avtodiag.obd.care.ui.fuel

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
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
import uz.avtodiag.obd.R
import uz.avtodiag.obd.care.data.FuelLogRepository
import uz.avtodiag.obd.care.data.GarageRepository
import uz.avtodiag.obd.care.data.Ticker
import uz.avtodiag.obd.care.logic.FuelConsumptionCalculator
import uz.avtodiag.obd.care.logic.FuelStats
import uz.avtodiag.obd.care.model.CarFuel
import uz.avtodiag.obd.care.model.fuels
import uz.avtodiag.obd.care.model.title
import uz.avtodiag.obd.care.ui.BarChart
import uz.avtodiag.obd.care.ui.BarItem
import uz.avtodiag.obd.care.ui.CareTopBar
import uz.avtodiag.obd.care.ui.ChartCard
import uz.avtodiag.obd.care.ui.ChartTable
import uz.avtodiag.obd.care.ui.EmptyState
import uz.avtodiag.obd.care.ui.LabelValue
import uz.avtodiag.obd.care.ui.LinePoint
import uz.avtodiag.obd.care.ui.LineChart
import uz.avtodiag.obd.care.ui.dateText
import uz.avtodiag.obd.care.ui.icon
import uz.avtodiag.obd.care.ui.kmText
import uz.avtodiag.obd.care.ui.money
import uz.avtodiag.obd.care.ui.monthShort
import uz.avtodiag.obd.care.ui.monthTitle
import uz.avtodiag.obd.care.ui.per100Text
import uz.avtodiag.obd.care.ui.quantityText
import uz.avtodiag.obd.care.ui.rememberCompact
import uz.avtodiag.obd.care.ui.rememberMoneyFormat
import uz.avtodiag.obd.care.ui.rememberPer100Format
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import javax.inject.Inject

data class FuelStatsState(
    val title: String = "",
    val perFuel: List<FuelStats> = emptyList(),
    val monthly: List<Pair<YearMonth, Long>> = emptyList(),
    val savings: Double? = null,
    /** Benzin + gaz avtomobili: tejov bo'limi ko'rsatiladi. */
    val biFuelGas: Boolean = false,
    val empty: Boolean = false,
    val loaded: Boolean = false,
)

@HiltViewModel
class FuelStatsViewModel @Inject constructor(
    state: SavedStateHandle,
    repo: FuelLogRepository,
    garage: GarageRepository,
) : ViewModel() {
    private val vehicleId: Long = state.get<Long>("vehicleId") ?: 0L

    /** Davr (oy); 0 — hammasi. */
    val months = MutableStateFlow(6)

    val ui: StateFlow<FuelStatsState> = combine(repo.records(vehicleId), garage.observe(vehicleId), months, Ticker.today) { recs, car, m, today ->
        val zone = ZoneId.systemDefault()
        val start: LocalDate? = if (m > 0) today.minusMonths(m.toLong()) else null
        val inPeriod = if (start == null) recs else {
            val from = start.atStartOfDay(zone).toInstant().toEpochMilli()
            recs.filter { it.time >= from }
        }
        val fuels = ((car?.fuels.orEmpty()) + recs.map { CarFuel.of(it.fuel) }).distinct()
        val perFuel = fuels.map { FuelConsumptionCalculator.stats(inPeriod, it, zone) }.filter { it.records > 0 }

        // Oylik xarajat: davr boshidan (yoki birinchi yozuvdan) shu oygacha, bo'sh oylar 0 bilan
        val monthly = if (inPeriod.isEmpty()) emptyList() else {
            val byMonth = inPeriod.groupBy { YearMonth.from(Instant.ofEpochMilli(it.time).atZone(zone)) }.mapValues { (_, l) -> l.sumOf { it.total } }
            val first = byMonth.keys.min().let { f -> start?.let { maxOf(f, YearMonth.from(it)) } ?: f }
            val last = YearMonth.from(today)
            generateSequence(first) { it.plusMonths(1) }.takeWhile { !it.isAfter(last) }.map { it to (byMonth[it] ?: 0L) }.toList()
        }

        val gas = perFuel.firstOrNull { it.fuel.isGas }
        val petrol = perFuel.firstOrNull { it.fuel == CarFuel.PETROL || it.fuel == CarFuel.HYBRID }
        val petrolPrice = recs.firstOrNull { CarFuel.of(it.fuel) == petrol?.fuel }?.price
        FuelStatsState(
            title = car?.title.orEmpty(),
            perFuel = perFuel,
            monthly = monthly,
            savings = if (gas != null && petrol != null) FuelConsumptionCalculator.gasSavings(gas, petrol.average, petrolPrice) else null,
            biFuelGas = fuels.any { it.isGas } && fuels.any { it == CarFuel.PETROL || it == CarFuel.HYBRID },
            empty = recs.isEmpty(),
            loaded = true,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FuelStatsState())
}

private val PERIODS = listOf(1, 3, 6, 12, 0)

@Composable
fun FuelStatsScreen(onBack: () -> Unit, vm: FuelStatsViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val months by vm.months.collectAsStateWithLifecycle()
    val moneyFmt = rememberMoneyFormat()
    val compact = rememberCompact()
    Scaffold(
        topBar = { CareTopBar(stringResource(R.string.fuel_stats_title) + if (ui.title.isNotEmpty()) " · " + ui.title else "", onBack) },
    ) { padding ->
        if (!ui.loaded) return@Scaffold
        if (ui.empty) {
            EmptyState(CarFuel.PETROL.icon, stringResource(R.string.fuel_empty), Modifier.padding(padding), text = stringResource(R.string.fuel_empty_text))
            return@Scaffold
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Davr filtri — barcha grafik va jadvallarga taalluqli, ularning tepasida bitta qatorda
            item(key = "periods") {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PERIODS.forEach { p ->
                        FilterChip(
                            selected = months == p,
                            onClick = { vm.months.value = p },
                            label = { Text(if (p == 0) stringResource(R.string.period_all) else pluralStringResource(R.plurals.n_months, p, p)) },
                        )
                    }
                }
            }
            item(key = "hint") {
                Text(stringResource(R.string.fuel_chart_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            ui.perFuel.forEach { s ->
                item(key = "line" + s.fuel) { ConsumptionCard(s) }
            }
            if (ui.monthly.isNotEmpty()) {
                item(key = "monthly") {
                    val bars = ui.monthly.map { (ym, v) -> BarItem(monthShort(ym), v.toDouble(), monthTitle(ym)) }
                    ChartCard(stringResource(R.string.fuel_chart_monthly)) {
                        BarChart(
                            bars, moneyFmt, compact,
                            description = stringResource(R.string.fuel_chart_monthly) + ": " + (ui.monthly.lastOrNull()?.let { moneyFmt(it.second.toDouble()) } ?: ""),
                        )
                        ChartTable(ui.monthly.reversed().map { (ym, v) -> monthTitle(ym) to money(v) })
                    }
                }
            }
            if (ui.biFuelGas) {
                item(key = "compare") { CompareCard(ui) }
            }
            item(key = "totals") { TotalsCard(ui.perFuel) }
        }
    }
}

@Composable
private fun ConsumptionCard(s: FuelStats) {
    val f = s.fuel
    val perFmt = rememberPer100Format(f)
    val title = stringResource(R.string.fuel_chart_consumption) + " — " + stringResource(f.label)
    ChartCard(title, subtitle = s.average?.let { stringResource(R.string.fuel_avg_title) + ": " + per100Text(it, f) }) {
        if (!s.enough) {
            Text(stringResource(R.string.not_enough_data), style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(R.string.fuel_need_two), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@ChartCard
        }
        val zone = ZoneId.systemDefault()
        val points = s.intervals.map {
            val d = Instant.ofEpochMilli(it.endTime).atZone(zone).toLocalDate()
            LinePoint(d.toEpochDay().toDouble(), it.per100, dateText(d))
        }
        val loc = uz.avtodiag.obd.care.ui.appLocale()
        LineChart(
            points = points,
            valueText = { v -> uz.avtodiag.obd.care.logic.Num.fmt(v, 1, loc) },
            reference = s.average?.let { stringResource(R.string.average) to it },
            description = title + ": " + (s.last?.let(perFmt) ?: ""),
        )
        ChartTable(points.reversed().map { it.label to perFmt(it.y) })
    }
}

@Composable
private fun CompareCard(ui: FuelStatsState) {
    ChartCard(stringResource(R.string.fuel_compare_title)) {
        ui.perFuel.forEach { s ->
            Text(stringResource(s.fuel.label), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            LabelValue(stringResource(R.string.fuel_avg_title), s.average?.let { per100Text(it, s.fuel) } ?: "—")
            LabelValue(stringResource(R.string.fuel_cost_100), s.costPer100?.let { money(it) } ?: "—")
            LabelValue(stringResource(R.string.fuel_total_cost), money(s.totalCost))
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
        }
        val sv = ui.savings
        if (sv != null) {
            Text(stringResource(R.string.fuel_gas_savings, money(sv)), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.fuel_gas_savings_explain), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Text(stringResource(R.string.fuel_savings_need), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun TotalsCard(list: List<FuelStats>) {
    ChartCard(stringResource(R.string.fuel_totals)) {
        list.forEachIndexed { i, s ->
            if (list.size > 1) Text(stringResource(s.fuel.label), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            LabelValue(stringResource(R.string.fuel_total_qty), quantityText(s.totalQuantity, s.fuel))
            LabelValue(stringResource(R.string.fuel_total_cost), money(s.totalCost))
            LabelValue(stringResource(R.string.fuel_total_km), if (s.totalKm > 0) kmText(s.totalKm) else "—")
            LabelValue(stringResource(R.string.fuel_fills), s.records.toString())
            LabelValue(
                stringResource(R.string.fuel_avg_price),
                if (s.totalQuantity > 0) priceText(s.totalCost / s.totalQuantity) + "/" + stringResource(s.fuel.unit.short) else "—",
            )
            if (i < list.lastIndex) HorizontalDivider(Modifier.padding(vertical = 4.dp))
        }
    }
}
