package uz.avtodiag.obd.care.ui.fuel

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import kotlinx.coroutines.launch
import uz.avtodiag.obd.R
import uz.avtodiag.obd.care.data.FuelLogRepository
import uz.avtodiag.obd.care.data.BudgetChecker
import uz.avtodiag.obd.care.data.FuelSaveResult
import uz.avtodiag.obd.care.data.GarageRepository
import uz.avtodiag.obd.care.logic.CareLimits
import uz.avtodiag.obd.care.logic.FuelMath
import uz.avtodiag.obd.care.logic.Num
import uz.avtodiag.obd.care.model.CarFuel
import uz.avtodiag.obd.care.model.fuels
import uz.avtodiag.obd.care.model.km
import uz.avtodiag.obd.care.ui.CareTopBar
import uz.avtodiag.obd.care.ui.ConfirmDialog
import uz.avtodiag.obd.care.ui.DateField
import uz.avtodiag.obd.care.ui.DecimalField
import uz.avtodiag.obd.care.ui.IntField
import uz.avtodiag.obd.care.ui.MoneyField
import uz.avtodiag.obd.care.ui.Snack
import uz.avtodiag.obd.care.ui.SuggestField
import uz.avtodiag.obd.care.ui.TextInput
import uz.avtodiag.obd.care.ui.TimeField
import uz.avtodiag.obd.care.ui.appLocale
import uz.avtodiag.obd.care.ui.expense.rememberBudgetText
import uz.avtodiag.obd.care.ui.kmText
import uz.avtodiag.obd.data.db.FuelRecordEntity
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale
import javax.inject.Inject

private enum class FuelField { QTY, PRICE, TOTAL }

@HiltViewModel
class FuelEditViewModel @Inject constructor(
    state: SavedStateHandle,
    private val repo: FuelLogRepository,
    private val garage: GarageRepository,
    private val budgets: BudgetChecker,
) : ViewModel() {
    val vehicleId: Long = state.get<Long>("vehicleId") ?: 0L
    val id: Long = state.get<Long>("id") ?: 0L
    val isEdit get() = id != 0L
    private val zone: ZoneId = ZoneId.systemDefault()

    var fuels by mutableStateOf(listOf(CarFuel.PETROL))
    var fuel by mutableStateOf(CarFuel.PETROL)
        private set
    var date by mutableStateOf(LocalDate.now())
    var time by mutableStateOf(LocalTime.now().withSecond(0).withNano(0))
    var mileage by mutableStateOf("")
    var quantity by mutableStateOf("")
        private set
    var price by mutableStateOf("")
        private set
    var total by mutableStateOf("")
        private set
    var full by mutableStateOf(true)
    var missed by mutableStateOf(false)
    var station by mutableStateOf("")
    var notes by mutableStateOf("")
    var stations by mutableStateOf(emptyList<String>())
    var prevKm by mutableStateOf<Int?>(null)
    var loaded by mutableStateOf(false)
    var errors by mutableStateOf<Map<String, Int>>(emptyMap())
    var lowerWarning by mutableStateOf<Int?>(null)
    private var original: FuelRecordEntity? = null
    private var others: List<FuelRecordEntity> = emptyList()

    /** Oxirgi tahrirlangan ikki maydon; uchinchisi ulardan hisoblanadi. */
    private val order = ArrayDeque<FuelField>()
    private var priceTouched = false

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        val car = garage.byId(vehicleId)
        val list = repo.list(vehicleId)
        stations = repo.stations()
        val r = if (id != 0L) repo.byId(id) else null
        others = list.filter { it.id != id }
        fuels = ((car?.fuels ?: listOf(CarFuel.PETROL)) + listOfNotNull(r?.let { CarFuel.of(it.fuel) })).distinct()
        if (r != null) {
            original = r
            fuel = CarFuel.of(r.fuel)
            val dt = Instant.ofEpochMilli(r.time).atZone(zone)
            date = dt.toLocalDate()
            time = dt.toLocalTime().withSecond(0).withNano(0)
            mileage = r.mileage.toString()
            quantity = plain(r.quantity)
            price = plain(r.price)
            total = r.total.toString()
            full = r.fullTank
            missed = r.missedPrevious
            station = r.station.orEmpty()
            notes = r.notes.orEmpty()
            order.addAll(listOf(FuelField.QTY, FuelField.TOTAL))
            priceTouched = true
        } else {
            fuel = repo.lastFuel(vehicleId)?.takeIf { it in fuels } ?: fuels.first()
            prefillPrice()
        }
        updatePrevKm()
        loaded = true
    }

    /** Shu sanadan oldingi oxirgi yozuv probegi (maslahat va tekshiruv uchun). */
    private fun previousRecord(millis: Long): FuelRecordEntity? = others.filter { it.time <= millis }.maxByOrNull { it.time }

    fun updatePrevKm() {
        prevKm = previousRecord(millisOf())?.mileage
    }

    private fun millisOf(): Long = date.atTime(time).atZone(zone).toInstant().toEpochMilli()

    private suspend fun prefillPrice() {
        // Miqdor va summa kiritilgan bo'lsa — narx ulardan hisoblanadi, oxirgi narx qo'yilmaydi
        if (FuelField.QTY in order && FuelField.TOTAL in order) return
        val p = repo.lastPrice(vehicleId, fuel)
        order.remove(FuelField.PRICE)
        if (p != null) {
            price = plain(p)
            order.addFirst(FuelField.PRICE)
            while (order.size > 2) order.removeLast()
        } else {
            price = ""
        }
        recompute()
    }

    fun selectFuel(f: CarFuel) {
        if (f == fuel) return
        fuel = f
        if (!priceTouched) viewModelScope.launch { prefillPrice() }
    }

    fun onQuantity(v: String) { quantity = v; touch(FuelField.QTY) }
    fun onPrice(v: String) { price = v; priceTouched = true; touch(FuelField.PRICE) }
    fun onTotal(v: String) { total = v; touch(FuelField.TOTAL) }

    private fun touch(f: FuelField) {
        order.remove(f)
        order.addLast(f)
        while (order.size > 2) order.removeFirst()
        errors = errors - f.name.lowercase()
        recompute()
    }

    private fun recompute() {
        if (order.size < 2) return
        val missing = FuelField.entries.first { it !in order }
        val q = Num.parse(quantity)?.takeIf { it > 0 }
        val p = Num.parse(price)?.takeIf { it > 0 }
        val t = total.toLongOrNull()?.takeIf { it > 0 }
        when (missing) {
            FuelField.TOTAL -> total = if (q != null && p != null) FuelMath.total(q, p).toString() else ""
            FuelField.QTY -> quantity = if (t != null && p != null) FuelMath.quantity(t, p)?.let(::plain).orEmpty() else ""
            FuelField.PRICE -> price = if (t != null && q != null) FuelMath.price(t, q)?.let(::plain).orEmpty() else ""
        }
    }

    /** Saqlash. Probeg oldingi yozuvdan kam bo'lsa — avval ogohlantirish ([confirmLower] bilan qayta chaqiriladi). */
    suspend fun save(confirmLower: Boolean = false): FuelSaveResult? {
        val e = mutableMapOf<String, Int>()
        val km = mileage.toIntOrNull()
        if (km == null) e["mileage"] = R.string.field_required else if (km > CareLimits.MAX_KM) e["mileage"] = R.string.field_invalid
        val q = Num.parse(quantity)
        if (q == null || q <= 0 || q > 10_000) e["qty"] = if (quantity.isBlank()) R.string.field_required else R.string.field_positive
        val t = total.toLongOrNull()
        if (t == null || t <= 0 || t > CareLimits.MAX_AMOUNT) e["total"] = if (total.isBlank()) R.string.field_required else R.string.field_positive
        val millis = millisOf()
        if (millis > System.currentTimeMillis() + 60_000) e["date"] = R.string.date_future
        errors = e
        if (e.isNotEmpty() || km == null || q == null || t == null) return null
        val prev = previousRecord(millis)
        if (!confirmLower && prev != null && km < prev.mileage) {
            lowerWarning = prev.mileage
            return null
        }
        val p = Num.parse(price)?.takeIf { it > 0 } ?: (t / q)
        val base = original ?: FuelRecordEntity(
            vehicleId = vehicleId, fuel = fuel.name, time = millis, mileage = km, quantity = q, price = p,
            total = t, fullTank = full, createdAt = 0,
        )
        return repo.save(
            base.copy(
                fuel = fuel.name, time = millis, mileage = km, quantity = q, price = p, total = t,
                fullTank = full, missedPrevious = missed, station = station, notes = notes,
            ),
        )
    }

    suspend fun delete() = repo.delete(id)

    /** Saqlangandan keyin: shu oy byudjeti holati. */
    suspend fun budgetStatus(): BudgetChecker.Status = budgets.check(vehicleId, date)

    companion object {
        /** Kiritish maydoni uchun: ortiqcha nollarsiz, o'zbek/rus tilida — vergul bilan. */
        fun plain(v: Double): String {
            val s = BigDecimal.valueOf(v).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
            return if (Locale.getDefault().language in setOf("uz", "ru")) s.replace('.', ',') else s
        }
    }
}

@Composable
fun FuelEditScreen(onBack: () -> Unit, vm: FuelEditViewModel = hiltViewModel()) {
    val scope = rememberCoroutineScope()
    val res = LocalResources.current
    val locale = appLocale()
    var confirmDelete by remember { mutableStateOf(false) }
    var help by remember { mutableStateOf(false) }

    val budgetText = rememberBudgetText()

    fun announce(r: FuelSaveResult, budget: String?) {
        fun per(v: Double) = res.getString(r.fuel.unit.per100, Num.fmt(v, 1, locale))
        val per100 = r.per100
        val high = per100 != null && r.high && r.average != null
        val msg = when {
            high -> res.getString(R.string.fuel_saved_high, per(per100), per(r.average))
            per100 != null -> res.getString(R.string.fuel_saved_per, per(per100))
            else -> res.getString(R.string.fuel_saved)
        }
        Snack.show(listOfNotNull(msg, budget).joinToString("\n"), long = high || budget != null)
    }

    val save: (Boolean) -> Unit = { confirm ->
        scope.launch {
            vm.save(confirm)?.let {
                announce(it, budgetText(vm.budgetStatus()))
                onBack()
            }
        }
    }

    Scaffold(
        topBar = {
            CareTopBar(stringResource(if (vm.isEdit) R.string.fuel_edit_title else R.string.fuel_new_title), onBack) {
                if (vm.isEdit) IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Default.Delete, stringResource(R.string.action_delete)) }
                TextButton(onClick = { save(false) }, enabled = vm.loaded) { Text(stringResource(R.string.action_save)) }
            }
        },
    ) { padding ->
        if (!vm.loaded) return@Scaffold
        val err = vm.errors
        val unit = stringResource(vm.fuel.unit.short)
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (vm.fuels.size > 1) {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    vm.fuels.forEachIndexed { i, f ->
                        SegmentedButton(
                            selected = vm.fuel == f,
                            onClick = { vm.selectFuel(f) },
                            shape = SegmentedButtonDefaults.itemShape(i, vm.fuels.size),
                        ) { Text(stringResource(f.label), maxLines = 1) }
                    }
                }
            } else {
                Text(stringResource(R.string.fuel_type) + ": " + stringResource(vm.fuel.label), style = MaterialTheme.typography.titleSmall)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DateField(
                    stringResource(R.string.field_date), vm.date,
                    { it?.let { d -> vm.date = d; vm.updatePrevKm() } }, Modifier.weight(1f),
                    max = LocalDate.now(), error = err["date"]?.let { stringResource(it) },
                )
                TimeField(stringResource(R.string.field_time), vm.time, { vm.time = it; vm.updatePrevKm() }, Modifier.weight(1f))
            }
            IntField(
                vm.mileage, { vm.mileage = it; vm.errors = vm.errors - "mileage" }, stringResource(R.string.field_mileage),
                error = err["mileage"]?.let { stringResource(it) },
                supporting = vm.prevKm?.let { stringResource(R.string.fuel_km_last, kmText(it)) },
            )
            DecimalField(
                vm.quantity, vm::onQuantity, stringResource(R.string.fuel_quantity),
                suffix = unit, error = err["qty"]?.let { stringResource(it) },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DecimalField(
                    vm.price, vm::onPrice, stringResource(R.string.fuel_price_per, unit), Modifier.weight(1f),
                    suffix = stringResource(R.string.currency),
                )
                MoneyField(vm.total, vm::onTotal, stringResource(R.string.fuel_total), Modifier.weight(1f), error = err["total"]?.let { stringResource(it) })
            }
            Text(stringResource(R.string.fuel_calc_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(checked = vm.full, onCheckedChange = { vm.full = it })
                Text(stringResource(R.string.fuel_full), Modifier.weight(1f).padding(start = 12.dp).clickable { vm.full = !vm.full })
                IconButton(onClick = { help = true }) { Icon(Icons.AutoMirrored.Filled.HelpOutline, stringResource(R.string.fuel_full_help_title)) }
            }
            Row(verticalAlignment = Alignment.Top, modifier = Modifier.clickable { vm.missed = !vm.missed }) {
                Checkbox(checked = vm.missed, onCheckedChange = { vm.missed = it })
                Column(Modifier.padding(top = 12.dp)) {
                    Text(stringResource(R.string.fuel_missed))
                    Text(stringResource(R.string.fuel_missed_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            SuggestField(vm.station, { vm.station = it }, stringResource(R.string.fuel_station), vm.stations)
            TextInput(vm.notes, { vm.notes = it }, stringResource(R.string.field_notes), singleLine = false, maxLength = 500)
            Spacer(Modifier.height(8.dp))
            Button(onClick = { save(false) }, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text(stringResource(R.string.action_save)) }
        }
    }

    if (help) {
        AlertDialog(
            onDismissRequest = { help = false },
            icon = { Icon(Icons.AutoMirrored.Filled.HelpOutline, null, Modifier.size(24.dp)) },
            title = { Text(stringResource(R.string.fuel_full_help_title)) },
            text = { Text(stringResource(R.string.fuel_full_help)) },
            confirmButton = { TextButton(onClick = { help = false }) { Text(stringResource(R.string.action_ok)) } },
        )
    }
    vm.lowerWarning?.let { prev ->
        AlertDialog(
            onDismissRequest = { vm.lowerWarning = null },
            title = { Text(stringResource(R.string.field_mileage)) },
            text = { Text(stringResource(R.string.fuel_km_lower, kmText(prev))) },
            confirmButton = {
                TextButton(onClick = { vm.lowerWarning = null; save(true) }) { Text(stringResource(R.string.km_save_anyway)) }
            },
            dismissButton = { TextButton(onClick = { vm.lowerWarning = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
    if (confirmDelete) {
        ConfirmDialog(stringResource(R.string.fuel_delete), onConfirm = { scope.launch { vm.delete(); onBack() } }, onDismiss = { confirmDelete = false })
    }
}
