package uz.avtodiag.obd.care.ui.fuel

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material3.Card
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import uz.avtodiag.obd.R
import uz.avtodiag.obd.care.data.FuelLogRepository
import uz.avtodiag.obd.care.data.GarageRepository
import uz.avtodiag.obd.care.logic.FuelConsumptionCalculator
import uz.avtodiag.obd.care.logic.FuelStats
import uz.avtodiag.obd.care.model.CarFuel
import uz.avtodiag.obd.care.model.carFuel
import uz.avtodiag.obd.care.model.fuels
import uz.avtodiag.obd.care.ui.EmptyState
import uz.avtodiag.obd.care.ui.IconBadge
import uz.avtodiag.obd.care.ui.SectionHeader
import uz.avtodiag.obd.care.ui.StatTile
import uz.avtodiag.obd.care.ui.StatusPill
import uz.avtodiag.obd.care.ui.icon
import uz.avtodiag.obd.care.ui.money
import uz.avtodiag.obd.care.ui.num
import uz.avtodiag.obd.care.ui.per100Text
import uz.avtodiag.obd.care.ui.quantityText
import uz.avtodiag.obd.data.db.FuelRecordEntity
import uz.avtodiag.obd.data.db.VehicleEntity
import uz.avtodiag.obd.ui.theme.StatusColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import kotlin.math.abs
import kotlin.math.roundToInt

data class FuelHomeState(
    val car: VehicleEntity,
    val fuels: List<CarFuel>,
    val fuel: CarFuel,
    val stats: FuelStats,
    val recent: List<FuelRecordEntity>,
    val perRecord: Map<Long, Double>,
    val hasAny: Boolean,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class FuelHomeViewModel @Inject constructor(
    garage: GarageRepository,
    repo: FuelLogRepository,
) : ViewModel() {
    val fuelChoice = MutableStateFlow<CarFuel?>(null)

    val state: StateFlow<FuelHomeState?> = garage.active.flatMapLatest { car ->
        if (car == null) flowOf(null) else combine(repo.records(car.id), fuelChoice) { recs, choice ->
            val fuels = (car.fuels + recs.map { CarFuel.of(it.fuel) }).distinct()
            val fuel = choice?.takeIf { it in fuels }
                ?: recs.firstOrNull()?.let { CarFuel.of(it.fuel) }?.takeIf { it in car.fuels }
                ?: car.carFuel
            FuelHomeState(
                car = car,
                fuels = fuels,
                fuel = fuel,
                stats = FuelConsumptionCalculator.stats(recs, fuel, ZoneId.systemDefault()),
                recent = recs.filter { CarFuel.of(it.fuel) == fuel }.take(5),
                perRecord = FuelConsumptionCalculator.perRecord(recs),
                hasAny = recs.isNotEmpty(),
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

private val TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")

fun fuelTime(ms: Long): String = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(TIME)

/** Narx: butun so'm bo'lsa — kasrsiz. */
@Composable
fun priceText(price: Double): String = if (abs(price - Math.round(price)) < 0.005) money(price) else num(price, 2) + "\u00A0" + stringResource(R.string.currency)

/** O'rtachaga nisbatan o'zgarish: yuqori — qizil ↑, past — yashil ↓ (belgi va matn bilan, faqat rang emas). */
@Composable
fun ChangeLine(last: Double, average: Double, modifier: Modifier = Modifier) {
    val pct = ((last - average) / average * 100).roundToInt()
    val (icon, color, text) = when {
        pct >= 1 -> Triple(Icons.Default.ArrowUpward, StatusColors.bad, stringResource(R.string.fuel_above_avg, pct))
        pct <= -1 -> Triple(Icons.Default.ArrowDownward, StatusColors.good, stringResource(R.string.fuel_below_avg, -pct))
        else -> Triple(null, MaterialTheme.colorScheme.onSurfaceVariant, stringResource(R.string.fuel_at_avg))
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        icon?.let { Icon(it, null, Modifier.size(18.dp), tint = color) }
        Spacer(Modifier.width(4.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = color)
    }
}

/** Quyish qatori (bosh sahifa va tarix). */
@Composable
fun FuelRecordRow(r: FuelRecordEntity, per100: Double?, onClick: () -> Unit) {
    val fuel = CarFuel.of(r.fuel)
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconBadge(fuel.icon, MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(fuelTime(r.time), style = MaterialTheme.typography.titleSmall)
                Text(
                    stringResource(R.string.fuel_price_line, quantityText(r.quantity, fuel), priceText(r.price) + "/" + stringResource(fuel.unit.short)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                per100?.let {
                    Text(stringResource(R.string.fuel_per_record, per100Text(it, fuel)), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                }
                r.station?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(money(r.total), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                if (r.fullTank) StatusPill(stringResource(R.string.fuel_full_short), MaterialTheme.colorScheme.primary)
                if (r.missedPrevious) Text(stringResource(R.string.fuel_missed_short), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

class FuelHomeActions(
    val onAddCar: () -> Unit,
    val onAdd: (Long) -> Unit,
    val onEdit: (vehicleId: Long, id: Long) -> Unit,
    val onHistory: (Long) -> Unit,
    val onStats: (Long) -> Unit,
    val onTrip: (Long) -> Unit,
)

/** "Xarajatlar" bo'limidagi "Yoqilg'i" yorlig'i mazmuni. */
@Composable
fun FuelHomeContent(state: FuelHomeState?, onFuel: (CarFuel) -> Unit, actions: FuelHomeActions, modifier: Modifier = Modifier) {
    if (state == null) {
        EmptyState(
            uz.avtodiag.obd.care.ui.CarIcon, stringResource(R.string.need_car_first), modifier,
            action = stringResource(R.string.car_add), onAction = actions.onAddCar,
        )
        return
    }
    val car = state.car
    if (!state.hasAny) {
        EmptyState(
            CarFuel.PETROL.icon, stringResource(R.string.fuel_empty), modifier,
            text = stringResource(R.string.fuel_empty_text),
            action = stringResource(R.string.fuel_add), onAction = { actions.onAdd(car.id) },
        )
        return
    }
    val s = state.stats
    val f = state.fuel
    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (state.fuels.size > 1) {
            item(key = "fuels") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.fuels.forEach { x ->
                        FilterChip(
                            selected = x == f,
                            onClick = { onFuel(x) },
                            label = { Text(stringResource(x.label)) },
                            leadingIcon = { Icon(x.icon, null, Modifier.size(18.dp)) },
                        )
                    }
                }
            }
        }
        item(key = "avg") {
            ElevatedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.fuel_avg_title), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (s.enough && s.average != null) {
                        Text(per100Text(s.average, f), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.SemiBold)
                        s.last?.let { last ->
                            Text(stringResource(R.string.fuel_last_interval, per100Text(last, f)), style = MaterialTheme.typography.bodyMedium)
                            if (s.intervals.size > 1) ChangeLine(last, s.average)
                        }
                    } else {
                        Text(stringResource(R.string.not_enough_data), style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.fuel_need_two), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        if (s.enough) {
            item(key = "tiles1") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatTile(stringResource(R.string.fuel_best), s.best?.let { per100Text(it, f) } ?: "—", Modifier.weight(1f))
                    StatTile(stringResource(R.string.fuel_worst), s.worst?.let { per100Text(it, f) } ?: "—", Modifier.weight(1f))
                }
            }
            item(key = "tiles2") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatTile(stringResource(R.string.fuel_cost_km), s.costPerKm?.let { money(it) } ?: "—", Modifier.weight(1f))
                    StatTile(stringResource(R.string.fuel_cost_100), s.costPer100?.let { money(it) } ?: "—", Modifier.weight(1f))
                }
            }
        }
        item(key = "tiles3") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile(stringResource(R.string.fuel_month_avg), s.monthlyCost?.let { money(it) } ?: "—", Modifier.weight(1f))
                StatTile(stringResource(R.string.fuel_total_cost), money(s.totalCost), Modifier.weight(1f))
            }
        }
        item(key = "buttons") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { actions.onStats(car.id) }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.BarChart, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.fuel_stats), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(onClick = { actions.onTrip(car.id) }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Calculate, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.fuel_trip_calc), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        item(key = "recentHeader") {
            SectionHeader(stringResource(R.string.fuel_recent), action = stringResource(R.string.all_items), onAction = { actions.onHistory(car.id) })
        }
        items(state.recent, key = { it.id }) { r ->
            FuelRecordRow(r, state.perRecord[r.id]) { actions.onEdit(car.id, r.id) }
        }
    }
}
