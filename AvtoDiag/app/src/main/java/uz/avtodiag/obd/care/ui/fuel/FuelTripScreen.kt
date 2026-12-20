package uz.avtodiag.obd.care.ui.fuel

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import uz.avtodiag.obd.R
import uz.avtodiag.obd.care.data.FuelLogRepository
import uz.avtodiag.obd.care.data.GarageRepository
import uz.avtodiag.obd.care.logic.FuelConsumptionCalculator
import uz.avtodiag.obd.care.logic.Num
import uz.avtodiag.obd.care.model.CarFuel
import uz.avtodiag.obd.care.model.fuels
import uz.avtodiag.obd.care.ui.CareTopBar
import uz.avtodiag.obd.care.ui.DecimalField
import uz.avtodiag.obd.care.ui.IntField
import uz.avtodiag.obd.care.ui.LabelValue
import uz.avtodiag.obd.care.ui.kmText
import uz.avtodiag.obd.care.ui.money
import uz.avtodiag.obd.care.ui.per100Text
import uz.avtodiag.obd.care.ui.quantityText
import uz.avtodiag.obd.data.db.FuelRecordEntity
import java.time.ZoneId
import javax.inject.Inject

@HiltViewModel
class FuelTripViewModel @Inject constructor(
    state: SavedStateHandle,
    private val repo: FuelLogRepository,
    private val garage: GarageRepository,
) : ViewModel() {
    private val vehicleId: Long = state.get<Long>("vehicleId") ?: 0L
    var fuels by mutableStateOf(listOf(CarFuel.PETROL))
    var fuel by mutableStateOf(CarFuel.PETROL)
        private set
    var distance by mutableStateOf("")
    var roundTrip by mutableStateOf(false)
    var consumption by mutableStateOf("")
    var price by mutableStateOf("")
    var people by mutableIntStateOf(1)
    var fromAverage by mutableStateOf(false)
    private var records: List<FuelRecordEntity> = emptyList()

    init {
        viewModelScope.launch {
            val car = garage.byId(vehicleId)
            records = repo.list(vehicleId)
            fuels = ((car?.fuels ?: listOf(CarFuel.PETROL)) + records.map { CarFuel.of(it.fuel) }).distinct()
            fuel = records.firstOrNull()?.let { CarFuel.of(it.fuel) }?.takeIf { it in fuels } ?: fuels.first()
            prefill()
        }
    }

    private suspend fun prefill() {
        val avg = FuelConsumptionCalculator.stats(records, fuel, ZoneId.systemDefault()).average
        consumption = avg?.let { FuelEditViewModel.plain(Math.round(it * 10) / 10.0) }.orEmpty()
        fromAverage = avg != null
        price = repo.lastPrice(vehicleId, fuel)?.let(FuelEditViewModel::plain).orEmpty()
    }

    fun selectFuel(f: CarFuel) {
        if (f == fuel) return
        fuel = f
        viewModelScope.launch { prefill() }
    }

    val km: Int? get() = distance.toIntOrNull()?.takeIf { it > 0 }?.let { if (roundTrip) it * 2 else it }
    val fuelNeeded: Double? get() {
        val c = Num.parse(consumption)?.takeIf { it > 0 } ?: return null
        return km?.let { it * c / 100.0 }
    }
    val cost: Double? get() {
        val p = Num.parse(price)?.takeIf { it > 0 } ?: return null
        return fuelNeeded?.let { it * p }
    }
}

@Composable
fun FuelTripScreen(onBack: () -> Unit, vm: FuelTripViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val km = vm.km
    val need = vm.fuelNeeded
    val cost = vm.cost
    val shareTitle = stringResource(R.string.trip_share_title)
    val shareText = if (km != null && need != null && cost != null) {
        val c = Num.parse(vm.consumption) ?: 0.0
        buildString {
            append(stringResource(R.string.trip_share, kmText(km), per100Text(c, vm.fuel), quantityText(need, vm.fuel), money(cost)))
            if (vm.people > 1) append("\n").append(stringResource(R.string.trip_share_person, vm.people, money(cost / vm.people)))
        }
    } else null

    Scaffold(
        topBar = {
            CareTopBar(stringResource(R.string.trip_title), onBack) {
                IconButton(
                    enabled = shareText != null,
                    onClick = {
                        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "$shareTitle\n$shareText")
                        context.startActivity(Intent.createChooser(send, shareTitle))
                    },
                ) { Icon(Icons.Default.Share, stringResource(R.string.action_share)) }
            }
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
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
            }
            IntField(vm.distance, { vm.distance = it }, stringResource(R.string.trip_distance), suffix = "km", maxLength = 6)
            Row(Modifier.fillMaxWidth().clickable { vm.roundTrip = !vm.roundTrip }, verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.trip_round), Modifier.weight(1f))
                Switch(checked = vm.roundTrip, onCheckedChange = { vm.roundTrip = it })
            }
            val unitPer100 = stringResource(vm.fuel.unit.per100, "").trim()
            DecimalField(
                vm.consumption, { vm.consumption = it; vm.fromAverage = false }, stringResource(R.string.trip_consumption),
                suffix = unitPer100, decimals = 1,
                supporting = stringResource(if (vm.fromAverage) R.string.trip_consumption_avg else R.string.trip_consumption_manual),
            )
            DecimalField(
                vm.price, { vm.price = it }, stringResource(R.string.trip_price) + " (1 " + stringResource(vm.fuel.unit.short) + ")",
                suffix = stringResource(R.string.currency),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.trip_people), Modifier.weight(1f))
                FilledTonalIconButton(onClick = { if (vm.people > 1) vm.people-- }, enabled = vm.people > 1) { Icon(Icons.Default.Remove, null) }
                Text(vm.people.toString(), Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.titleMedium)
                FilledTonalIconButton(onClick = { if (vm.people < 9) vm.people++ }, enabled = vm.people < 9) { Icon(Icons.Default.Add, null) }
            }

            ElevatedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.trip_cost), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(cost?.let { money(it) } ?: "—", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.SemiBold)
                    km?.let { LabelValue(stringResource(R.string.trip_distance), kmText(it)) }
                    LabelValue(stringResource(R.string.trip_fuel_needed), need?.let { quantityText(it, vm.fuel) } ?: "—")
                    if (vm.people > 1) LabelValue(stringResource(R.string.trip_per_person), cost?.let { money(it / vm.people) } ?: "—")
                }
            }
            Text(stringResource(R.string.trip_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
