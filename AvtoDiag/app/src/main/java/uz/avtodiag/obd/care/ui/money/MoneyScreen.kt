package uz.avtodiag.obd.care.ui.money

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import uz.avtodiag.obd.R
import uz.avtodiag.obd.care.data.GarageRepository
import uz.avtodiag.obd.care.ui.CarSwitcherBar
import uz.avtodiag.obd.care.ui.expense.ExpenseAddSheet
import uz.avtodiag.obd.care.ui.expense.ExpenseHomeActions
import uz.avtodiag.obd.care.ui.expense.ExpenseHomeContent
import uz.avtodiag.obd.care.ui.expense.ExpenseHomeViewModel
import uz.avtodiag.obd.care.ui.fuel.FuelHomeActions
import uz.avtodiag.obd.care.ui.fuel.FuelHomeContent
import uz.avtodiag.obd.care.ui.fuel.FuelHomeViewModel
import uz.avtodiag.obd.data.db.VehicleEntity
import javax.inject.Inject

@HiltViewModel
class MoneyViewModel @Inject constructor(
    private val state: SavedStateHandle,
    private val garage: GarageRepository,
) : ViewModel() {
    val cars: StateFlow<List<VehicleEntity>?> = garage.garage.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val active: StateFlow<VehicleEntity?> = garage.active.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val tab: StateFlow<Int> = state.getStateFlow("tab", 0)

    fun setTab(i: Int) {
        state["tab"] = i
    }

    /** Aniq avtomobil tanlansa — u faol bo'ladi ("Barcha avtomobillar"ni xarajatlar ko'rinishi o'zi saqlaydi). */
    fun select(id: Long?) {
        id?.let { viewModelScope.launch { garage.setActive(it) } }
    }
}

class MoneyActions(
    val onAddCar: () -> Unit,
    val fuel: FuelHomeActions,
    val expense: ExpenseHomeActions,
)

/** "Xarajatlar" bo'limi: ichida ikki yorliq — Xarajatlar va Yoqilg'i. */
@Composable
fun MoneyScreen(
    actions: MoneyActions,
    vm: MoneyViewModel = hiltViewModel(),
    fuelVm: FuelHomeViewModel = hiltViewModel(),
    expenseVm: ExpenseHomeViewModel = hiltViewModel(),
) {
    val cars by vm.cars.collectAsStateWithLifecycle()
    val car by vm.active.collectAsStateWithLifecycle()
    val all by expenseVm.all.collectAsStateWithLifecycle()
    val tab by vm.tab.collectAsStateWithLifecycle()
    val fuelState by fuelVm.state.collectAsStateWithLifecycle()
    var chooser by remember { mutableStateOf(false) }
    val scopeAll = tab == 0 && all
    val c = car

    Scaffold(
        topBar = {
            Column {
                CarSwitcherBar(
                    cars = cars.orEmpty(),
                    selectedId = if (scopeAll) null else c?.id,
                    onSelect = { id -> vm.select(id); expenseVm.setCar(id ?: 0L) },
                    fallbackTitle = stringResource(R.string.tab_money),
                    allowAll = tab == 0,
                ) {
                    if (c != null) {
                        if (tab == 0) {
                            IconButton(onClick = { actions.expense.onAll(if (scopeAll) null else c.id, "", null) }) {
                                Icon(Icons.AutoMirrored.Filled.ReceiptLong, stringResource(R.string.exp_all_title))
                            }
                            IconButton(onClick = { actions.expense.onReport(if (scopeAll) null else c.id) }) {
                                Icon(Icons.Default.QueryStats, stringResource(R.string.exp_report_title))
                            }
                        } else {
                            IconButton(onClick = { actions.fuel.onHistory(c.id) }) { Icon(Icons.Default.History, stringResource(R.string.fuel_history)) }
                            IconButton(onClick = { actions.fuel.onStats(c.id) }) { Icon(Icons.Default.BarChart, stringResource(R.string.fuel_stats)) }
                        }
                    }
                }
                PrimaryTabRow(selectedTabIndex = tab) {
                    Tab(selected = tab == 0, onClick = { vm.setTab(0) }, text = { Text(stringResource(R.string.money_tab_expenses)) })
                    Tab(selected = tab == 1, onClick = { vm.setTab(1) }, text = { Text(stringResource(R.string.money_tab_fuel)) })
                }
            }
        },
        floatingActionButton = {
            if (c != null) {
                if (tab == 0) {
                    ExtendedFloatingActionButton(
                        onClick = { chooser = true },
                        icon = { Icon(Icons.Default.Add, null) },
                        text = { Text(stringResource(R.string.action_add)) },
                    )
                } else if (fuelState?.hasAny == true) {
                    ExtendedFloatingActionButton(
                        onClick = { actions.fuel.onAdd(c.id) },
                        icon = { Icon(Icons.Default.LocalGasStation, null) },
                        text = { Text(stringResource(R.string.fuel_add)) },
                    )
                }
            }
        },
    ) { padding ->
        val list = cars ?: return@Scaffold
        val m = Modifier.fillMaxSize().padding(padding)
        if (tab == 0) {
            ExpenseHomeContent(
                vm = expenseVm,
                hasCars = list.isNotEmpty(),
                actions = actions.expense,
                onAddCar = actions.onAddCar,
                modifier = m,
            )
        } else {
            FuelHomeContent(fuelState, onFuel = { fuelVm.fuelChoice.value = it }, actions = actions.fuel, modifier = m)
        }
    }

    if (chooser && c != null) {
        ExpenseAddSheet(
            onDismiss = { chooser = false },
            onFuel = { chooser = false; actions.fuel.onAdd(c.id) },
            onService = { chooser = false; actions.expense.onAddService(c.id) },
            onOther = { chooser = false; actions.expense.onAdd(c.id, "") },
        )
    }
}
