package uz.avtodiag.obd.care.ui.expense

import android.content.res.Resources
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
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
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import uz.avtodiag.obd.R
import uz.avtodiag.obd.care.data.ExpenseRepository
import uz.avtodiag.obd.care.data.ExportService
import uz.avtodiag.obd.care.data.GarageRepository
import uz.avtodiag.obd.care.data.ReportData
import uz.avtodiag.obd.care.data.Ticker
import uz.avtodiag.obd.care.logic.DateRange
import uz.avtodiag.obd.care.logic.Dates
import uz.avtodiag.obd.care.logic.ExpenseAggregator
import uz.avtodiag.obd.care.logic.ExpenseKpis
import uz.avtodiag.obd.care.logic.ExpenseSource
import uz.avtodiag.obd.care.logic.UnifiedExpense
import uz.avtodiag.obd.care.model.UnifiedCategory
import uz.avtodiag.obd.care.model.shortTitle
import uz.avtodiag.obd.care.model.title
import uz.avtodiag.obd.care.ui.CarSwitcherBar
import uz.avtodiag.obd.care.ui.ChartCard
import uz.avtodiag.obd.care.ui.ChartColors
import uz.avtodiag.obd.care.ui.ChartLegend
import uz.avtodiag.obd.care.ui.ChartTable
import uz.avtodiag.obd.care.ui.DateField
import uz.avtodiag.obd.care.ui.EmptyState
import uz.avtodiag.obd.care.ui.SectionHeader
import uz.avtodiag.obd.care.ui.Snack
import uz.avtodiag.obd.care.ui.StackItem
import uz.avtodiag.obd.care.ui.StackedBarChart
import uz.avtodiag.obd.care.ui.StatTile
import uz.avtodiag.obd.care.ui.UsageBar
import uz.avtodiag.obd.care.ui.appLocale
import uz.avtodiag.obd.care.ui.dateText
import uz.avtodiag.obd.care.ui.icon
import uz.avtodiag.obd.care.ui.kmText
import uz.avtodiag.obd.care.ui.money
import uz.avtodiag.obd.care.ui.monthShort
import uz.avtodiag.obd.care.ui.rememberCompact
import uz.avtodiag.obd.care.ui.rememberMoneyFormat
import uz.avtodiag.obd.care.ui.slotMap
import uz.avtodiag.obd.data.db.VehicleEntity
import uz.avtodiag.obd.report.ReportSharer
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale
import javax.inject.Inject
import kotlin.math.roundToInt

/** Grafik ustuni: oy (yoki davr uzun bo'lsa — yil). [parts] — [ReportState.series] tartibida. */
data class ReportBucket(val month: YearMonth?, val year: Int, val parts: List<Double>, val total: Long)

data class CarCompare(val id: Long, val name: String, val total: Long, val count: Int, val km: Int?, val perKm: Double?)

data class ReportState(
    val cars: List<VehicleEntity>,
    val vehicleId: Long?,
    val preset: PeriodPreset,
    val custom: DateRange?,
    val range: DateRange,
    val items: List<UnifiedExpense>,
    val kpis: ExpenseKpis,
    val categories: List<Pair<UnifiedCategory, Long>>,
    val slots: Map<UnifiedCategory, Int>,
    /** Grafik qatlamlari (rang o'rni bo'yicha). null — "Boshqalar" (8 tadan ortiq turkum yig'indisi). */
    val series: List<Pair<Int, UnifiedCategory?>>,
    val buckets: List<ReportBucket>,
    val bySource: List<Pair<ExpenseSource, Long>>,
    val compare: List<CarCompare>,
    val carNames: Map<Long, String>,
)

enum class ExportKind(val ext: String, val mime: String) {
    PDF("pdf", ExportService.MIME_PDF),
    XLSX("xlsx", ExportService.MIME_XLSX),
}

data class ExportReady(val file: File, val kind: ExportKind)

@HiltViewModel
class ExpenseReportViewModel @Inject constructor(
    private val state: SavedStateHandle,
    repo: ExpenseRepository,
    garage: GarageRepository,
    private val export: ExportService,
) : ViewModel() {
    private val vehicle = state.getStateFlow("vehicleId", 0L)
    private val preset = state.getStateFlow("preset", PeriodPreset.M6.name)
    private val from = state.getStateFlow("from", -1L)
    private val to = state.getStateFlow("to", -1L)

    private val _busy = MutableStateFlow<ExportKind?>(null)
    val busy: StateFlow<ExportKind?> = _busy.asStateFlow()
    private val _ready = MutableStateFlow<ExportReady?>(null)
    val ready: StateFlow<ExportReady?> = _ready.asStateFlow()

    fun setVehicle(id: Long?) {
        state["vehicleId"] = id ?: 0L
    }

    fun setPreset(p: PeriodPreset) {
        state["preset"] = p.name
    }

    fun setCustom(r: DateRange) {
        state["from"] = r.from?.toEpochDay() ?: -1L
        state["to"] = r.to?.toEpochDay() ?: -1L
    }

    fun dismissReady() {
        _ready.value = null
    }

    /** Android 9 va undan past: saqlash joyi tanlanayotgan fayl (oyna qaytguncha). */
    private var pendingSave: ExportReady? = null

    fun beginSave(r: ExportReady) {
        pendingSave = r
        _ready.value = null
    }

    fun finishSave(target: android.net.Uri?, res: Resources) {
        val r = pendingSave ?: return
        pendingSave = null
        if (target != null) copyTo(r, target, res)
    }

    val ui: StateFlow<ReportState?> = combine(
        repo.unified,
        garage.garage,
        combine(vehicle, preset, from, to) { v, p, f, t ->
            Triple(v, runCatching { PeriodPreset.valueOf(p) }.getOrDefault(PeriodPreset.M6), DateRange(f.toDate(), t.toDate()))
        },
        Ticker.today,
    ) { list, cars, (v, p, custom), today ->
        if (cars.isEmpty()) return@combine null
        val vid = v.takeIf { id -> id > 0 && cars.any { it.id == id } }
        val scope = list.filter { vid == null || it.vehicleId == vid }
        val range = p.range(today, custom.takeIf { p == PeriodPreset.CUSTOM })
        val items = ExpenseAggregator.filter(scope, range)
        val slots = slotMap(ExpenseAggregator.byCategory(scope).associate { it.first to it.second.toDouble() })
        val categories = ExpenseAggregator.byCategory(items)
        val series = categories.map { slots[it.first] ?: (ChartColors.MAX_SLICES - 1) }.distinct().sorted().map { s ->
            val inSlot = slots.filterValues { it == s }.keys
            s to (if (inSlot.size == 1) inSlot.first() else null)
        }
        ReportState(
            cars = cars,
            vehicleId = vid,
            preset = p,
            custom = custom.takeIf { it.from != null || it.to != null },
            range = range,
            items = items,
            kpis = ExpenseAggregator.kpis(items, range, today),
            categories = categories,
            slots = slots,
            series = series,
            buckets = buckets(items, range, today, series.map { it.first }, slots),
            bySource = ExpenseSource.entries.map { s -> s to items.filter { it.source == s }.sumOf { it.amount } }.filter { it.second > 0 },
            compare = if (vid == null && cars.size > 1) {
                cars.mapNotNull { c ->
                    val ci = items.filter { it.vehicleId == c.id }
                    if (ci.isEmpty()) return@mapNotNull null
                    val total = ExpenseAggregator.total(ci)
                    val km = ExpenseAggregator.kmDriven(ci)
                    CarCompare(c.id, c.title, total, ci.size, km, km?.let { total.toDouble() / it })
                }.sortedByDescending { it.total }
            } else {
                emptyList()
            },
            carNames = cars.associate { it.id to it.shortTitle },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private fun Long.toDate(): LocalDate? = takeIf { it >= 0 }?.let(LocalDate::ofEpochDay)

    /** Oylar bo'yicha (24 oydan uzun davr — yillar bo'yicha) qatlamli ustunlar. */
    private fun buckets(
        items: List<UnifiedExpense>,
        range: DateRange,
        today: LocalDate,
        seriesSlots: List<Int>,
        slots: Map<UnifiedCategory, Int>,
    ): List<ReportBucket> {
        if (items.isEmpty()) return emptyList()
        val start = range.from ?: items.minOf { it.date }
        val end = minOf(range.to ?: today, today).let { if (it.isBefore(start)) start else it }
        val months = Dates.monthsInclusive(start, end)
        fun parts(l: List<UnifiedExpense>) = seriesSlots.map { s ->
            l.filter { (slots[it.category] ?: (ChartColors.MAX_SLICES - 1)) == s }.sumOf { it.amount }.toDouble()
        }
        return if (months <= 24) {
            val byMonth = items.groupBy { YearMonth.from(it.date) }
            generateSequence(YearMonth.from(start)) { it.plusMonths(1) }.take(months).map { ym ->
                val l = byMonth[ym].orEmpty()
                ReportBucket(ym, ym.year, parts(l), l.sumOf { it.amount })
            }.toList()
        } else {
            val byYear = items.groupBy { it.date.year }
            (start.year..end.year).map { y ->
                val l = byYear[y].orEmpty()
                ReportBucket(null, y, parts(l), l.sumOf { it.amount })
            }
        }
    }

    fun export(kind: ExportKind, res: Resources, locale: Locale, scopeTitle: String, periodText: String) {
        val s = ui.value ?: return
        if (_busy.value != null) return
        _busy.value = kind
        viewModelScope.launch {
            val data = ReportData(
                scopeTitle = scopeTitle,
                range = s.range,
                periodText = periodText,
                items = s.items,
                kpis = s.kpis,
                categories = s.categories,
                chart = s.buckets.map { b -> (b.month?.let { Dates.monthShort(it, locale) } ?: b.year.toString()) to b.total },
                chartYearly = s.buckets.firstOrNull()?.month == null,
                carNames = s.carNames,
                multiCar = s.vehicleId == null && s.cars.size > 1,
            )
            val file = runCatching {
                when (kind) {
                    ExportKind.PDF -> export.pdf(data, res, locale)
                    ExportKind.XLSX -> export.xlsx(data, res, locale)
                }
            }.getOrNull()
            _busy.value = null
            if (file == null) Snack.show(res.getString(R.string.rep_export_failed)) else _ready.value = ExportReady(file, kind)
        }
    }

    /** Android 10+ : "Yuklanmalar/AvtoDiag" ga saqlash. */
    fun saveToDownloads(r: ExportReady, res: Resources) = viewModelScope.launch {
        val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) export.saveToDownloads(r.file, r.kind.mime) else null
        Snack.show(if (uri != null) res.getString(R.string.rep_saved_to, r.file.name) else res.getString(R.string.rep_export_failed), long = uri != null)
    }

    fun copyTo(r: ExportReady, target: android.net.Uri, res: Resources) = viewModelScope.launch {
        val ok = export.copyTo(r.file, target)
        Snack.show(if (ok) res.getString(R.string.rep_saved, r.file.name) else res.getString(R.string.rep_export_failed))
    }
}

@Composable
fun ExpenseReportScreen(
    onBack: () -> Unit,
    onCategory: (vehicleId: Long?, category: String, range: DateRange) -> Unit,
    vm: ExpenseReportViewModel = hiltViewModel(),
) {
    val st by vm.ui.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val ready by vm.ready.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val res = LocalResources.current
    val locale = appLocale()
    val s = st

    // Eski Android (9 va undan past): foydalanuvchi saqlash joyini tanlaydi
    val createPdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ExportService.MIME_PDF)) { uri ->
        vm.finishSave(uri, res)
    }
    val createXlsx = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ExportService.MIME_XLSX)) { uri ->
        vm.finishSave(uri, res)
    }

    val scopeTitle = s?.let { r -> r.cars.firstOrNull { it.id == r.vehicleId }?.title } ?: stringResource(R.string.rep_scope_all)
    val periodText = s?.let {
        val label = periodLabel(it.preset, it.custom)
        val bounded = it.range.from != null || it.range.to != null
        if (it.preset == PeriodPreset.CUSTOM || !bounded) label else label + " · " + rangeText(it.range)
    } ?: ""

    Scaffold(
        topBar = {
            CarSwitcherBar(
                cars = s?.cars.orEmpty(),
                selectedId = s?.vehicleId,
                onSelect = { vm.setVehicle(it) },
                fallbackTitle = stringResource(R.string.exp_report_title),
                allowAll = true,
                onBack = onBack,
            )
        },
    ) { pad ->
        if (s == null) return@Scaffold
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "period") { PeriodChips(s, vm) }
            if (s.items.isEmpty()) {
                item(key = "empty") {
                    EmptyState(Icons.Default.Description, stringResource(R.string.rep_no_data), Modifier.padding(top = 32.dp))
                }
                return@LazyColumn
            }
            item(key = "kpi") { KpiGrid(s) }
            item(key = "owner") { OwnershipCard(s) }
            item(key = "monthly") { MonthlyCard(s) }
            item(key = "cats") { CategoryTable(s) { c -> onCategory(s.vehicleId, c.name, s.range) } }
            if (s.compare.size > 1) item(key = "compare") { CompareCard(s.compare) }
            item(key = "export") {
                ExportCard(busy) { kind -> vm.export(kind, res, locale, scopeTitle, periodText) }
            }
        }
    }

    ready?.let { r ->
        AlertDialog(
            onDismissRequest = vm::dismissReady,
            icon = { Icon(if (r.kind == ExportKind.PDF) Icons.Default.Description else Icons.Default.TableChart, null) },
            title = { Text(stringResource(R.string.rep_file_ready, r.file.name)) },
            text = { Text(stringResource(R.string.rep_export_hint)) },
            confirmButton = {
                TextButton(onClick = {
                    ReportSharer.shareFile(context, r.file, r.kind.mime, res.getString(R.string.rep_share))
                    vm.dismissReady()
                }) { Text(stringResource(R.string.rep_share)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        vm.saveToDownloads(r, res)
                        vm.dismissReady()
                    } else {
                        vm.beginSave(r)
                        (if (r.kind == ExportKind.PDF) createPdf else createXlsx).launch(r.file.name)
                    }
                }) { Text(stringResource(R.string.rep_save)) }
            },
        )
    }
}

@Composable
private fun PeriodChips(s: ReportState, vm: ExpenseReportViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PeriodPreset.entries.forEach { p ->
                FilterChip(
                    selected = s.preset == p,
                    onClick = { vm.setPreset(p) },
                    label = { Text(if (p == PeriodPreset.CUSTOM) stringResource(R.string.period_custom) else periodLabel(p, null)) },
                )
            }
        }
        if (s.preset == PeriodPreset.CUSTOM) {
            val c = s.custom
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DateField(
                    stringResource(R.string.period_from), c?.from, { d -> vm.setCustom(DateRange(d, c?.to)) }, Modifier.weight(1f),
                    max = c?.to ?: LocalDate.now(), clearable = true,
                )
                DateField(
                    stringResource(R.string.period_to), c?.to, { d -> vm.setCustom(DateRange(c?.from, d)) }, Modifier.weight(1f),
                    min = c?.from, max = LocalDate.now(), clearable = true,
                )
            }
        } else {
            Text(rangeText(s.range), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun KpiGrid(s: ReportState) {
    val k = s.kpis
    val tiles = buildList<Pair<String, String>> {
        add(stringResource(R.string.rep_total) to money(k.total))
        k.monthlyAverage?.let { add(stringResource(R.string.rep_month_avg) to money(it)) }
        k.dailyAverage?.let { add(stringResource(R.string.rep_day_avg) to money(it)) }
        k.perKm?.let { add(stringResource(R.string.rep_per_km) to stringResource(R.string.rep_per_km_value, money(it))) }
        k.kmDriven?.let { add(stringResource(R.string.rep_km_driven) to kmText(it)) }
        k.topCategory?.let { add(stringResource(R.string.rep_top_category) to stringResource(it.first.label)) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHeader(stringResource(R.string.rep_kpis))
        tiles.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (l, v) -> StatTile(l, v, Modifier.weight(1f)) }
                if (row.size == 1) Box(Modifier.weight(1f))
            }
        }
        k.biggest?.let { b ->
            StatTile(
                stringResource(R.string.rep_biggest),
                money(b.amount),
                Modifier.fillMaxWidth(),
                sub = listOfNotNull(dateText(b.date), unifiedTitle(b), s.carNames[b.vehicleId]?.takeIf { s.vehicleId == null }).joinToString(" · "),
            )
        }
    }
}

@Composable
private fun OwnershipCard(s: ReportState) {
    val total = s.kpis.total.coerceAtLeast(1)
    ChartCard(stringResource(R.string.rep_ownership), subtitle = stringResource(R.string.rep_ownership_text)) {
        s.bySource.forEach { (src, v) ->
            val label = stringResource(
                when (src) {
                    ExpenseSource.FUEL -> R.string.sheet_fuel
                    ExpenseSource.SERVICE -> R.string.sheet_service
                    ExpenseSource.OTHER -> R.string.sheet_other
                },
            )
            val pct = (v * 100.0 / total).roundToInt()
            Column(Modifier.padding(vertical = 4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Text(stringResource(R.string.exp_share_of_total, money(v), pct), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                }
                // Bir xil o'lchov (so'm) — bitta rang; nom va qiymat yonida yozilgan
                UsageBar(v.toDouble() / total, ChartColors.series, Modifier.padding(top = 4.dp))
            }
        }
    }
}

@Composable
private fun MonthlyCard(s: ReportState) {
    val moneyFmt = rememberMoneyFormat()
    val compact = rememberCompact()
    val names = s.series.map { (_, c) -> c?.let { stringResource(it.label) } ?: stringResource(R.string.exp_other_slice) }
    val colors = s.series.map { (slot, _) -> ChartColors.slot(slot) }
    val yearly = s.buckets.firstOrNull()?.month == null
    val multiYear = s.buckets.map { it.year }.distinct().size > 1
    val stacks = s.buckets.map { b ->
        val label = b.month?.let { monthShort(it) } ?: b.year.toString()
        val detail = b.month?.let { m -> monthShort(m) + " " + m.year } ?: b.year.toString()
        StackItem(if (!yearly && multiYear && b.month?.monthValue == 1) "${b.year}" else label, b.parts, detail)
    }
    ChartCard(stringResource(if (yearly) R.string.rep_yearly else R.string.rep_monthly), subtitle = stringResource(R.string.rep_monthly_desc)) {
        if (names.size >= 2) ChartLegend(names.zip(colors))
        StackedBarChart(
            stacks = stacks,
            colors = colors,
            names = names,
            valueText = moneyFmt,
            axisText = compact,
            modifier = Modifier.padding(top = 8.dp),
            description = stringResource(R.string.rep_monthly_desc),
        )
        ChartTable(s.buckets.zip(stacks).reversed().map { (b, st) -> st.detail to money(b.total) })
    }
}

@Composable
private fun CategoryTable(s: ReportState, onClick: (UnifiedCategory) -> Unit) {
    val total = s.kpis.total.coerceAtLeast(1)
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 8.dp)) {
            Text(
                stringResource(R.string.rep_by_category),
                Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                style = MaterialTheme.typography.titleMedium,
            )
            s.categories.forEach { (c, v) ->
                Row(
                    Modifier.fillMaxWidth().clickable { onClick(c) }.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(Modifier.size(12.dp).clip(RoundedCornerShape(3.dp)).background(categoryColor(c, s.slots)))
                    Icon(c.icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(stringResource(c.label), Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Column(horizontalAlignment = Alignment.End) {
                        Text(money(v), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            "${(v * 100.0 / total).roundToInt()}%",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CompareCard(list: List<CarCompare>) {
    val max = list.maxOf { it.total }.coerceAtLeast(1)
    ChartCard(stringResource(R.string.rep_compare_cars)) {
        list.forEach { c ->
            Column(Modifier.padding(vertical = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(c.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(money(c.total), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                }
                UsageBar(c.total.toDouble() / max, ChartColors.series, Modifier.padding(vertical = 4.dp))
                val sub = listOfNotNull(
                    stringResource(R.string.rep_car_count, c.count),
                    c.km?.let { kmText(it) },
                    c.perKm?.let { stringResource(R.string.rep_per_km_value, money(it)) },
                ).joinToString(" · ")
                Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun ExportCard(busy: ExportKind?, onExport: (ExportKind) -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.rep_export), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.rep_export_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onExport(ExportKind.PDF) }, enabled = busy == null, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Description, null, Modifier.size(18.dp))
                    Text(stringResource(R.string.rep_export_pdf), Modifier.padding(start = 6.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(onClick = { onExport(ExportKind.XLSX) }, enabled = busy == null, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.TableChart, null, Modifier.size(18.dp))
                    Text(stringResource(R.string.rep_export_xlsx), Modifier.padding(start = 6.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (busy != null) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(stringResource(R.string.rep_exporting), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
