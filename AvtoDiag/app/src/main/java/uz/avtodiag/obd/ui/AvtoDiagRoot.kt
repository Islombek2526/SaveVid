package uz.avtodiag.obd.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import uz.avtodiag.obd.R
import uz.avtodiag.obd.care.data.CarePrefs
import uz.avtodiag.obd.care.data.GarageRepository
import uz.avtodiag.obd.care.data.ReminderRepository
import uz.avtodiag.obd.care.data.ServiceRepository
import uz.avtodiag.obd.care.logic.ReminderItem
import uz.avtodiag.obd.care.logic.ReminderSource
import uz.avtodiag.obd.care.logic.ServiceState
import uz.avtodiag.obd.care.ui.CareRoutes
import uz.avtodiag.obd.care.ui.onboarding.OnboardingScreen
import uz.avtodiag.obd.care.ui.Snack
import uz.avtodiag.obd.care.ui.garage.CarDetailsScreen
import uz.avtodiag.obd.care.ui.garage.CarEditScreen
import uz.avtodiag.obd.care.ui.garage.GarageActions
import uz.avtodiag.obd.care.ui.garage.GarageScreen
import uz.avtodiag.obd.ui.components.VehicleQuestionDialog
import uz.avtodiag.obd.ui.screens.ConnectScreen
import uz.avtodiag.obd.ui.screens.DtcScreen
import uz.avtodiag.obd.ui.screens.DtcLibraryScreen
import uz.avtodiag.obd.ui.screens.BatteryScreen
import uz.avtodiag.obd.ui.screens.SymptomListScreen
import uz.avtodiag.obd.ui.screens.SymptomScreen
import uz.avtodiag.obd.ui.screens.SystemsScreen
import uz.avtodiag.obd.ui.screens.FuelScreen
import uz.avtodiag.obd.ui.screens.FullCheckScreen
import uz.avtodiag.obd.ui.screens.HistoryScreen
import uz.avtodiag.obd.ui.screens.HomeScreen
import uz.avtodiag.obd.ui.screens.IdentityScreen
import uz.avtodiag.obd.ui.screens.LightingScreen
import uz.avtodiag.obd.ui.screens.LiveDataScreen
import uz.avtodiag.obd.ui.screens.MisfireScreen
import uz.avtodiag.obd.ui.screens.ModulesScreen
import uz.avtodiag.obd.ui.screens.OdometerScreen
import uz.avtodiag.obd.ui.screens.ReadinessScreen
import uz.avtodiag.obd.ui.screens.SettingsActions
import uz.avtodiag.obd.ui.screens.SettingsScreen
import uz.avtodiag.obd.ui.screens.SwCanScreen
import uz.avtodiag.obd.ui.screens.TerminalScreen
import javax.inject.Inject

object Routes {
    /** Diagnostika bo'limi (avvalgi bosh sahifa). */
    const val HOME = "diag"
    const val DTC = "dtc"
    const val LIVE = "live"
    const val MODULES = "modules"
    const val HISTORY = "history"
    const val CONNECT = "connect"
    const val SETTINGS = "settings"
    const val TERMINAL = "terminal"
    const val ODOMETER = "odometer"
    const val READINESS = "readiness"
    const val FUEL = "fuel"
    const val IDENTITY = "identity"
    const val LIGHTING = "lighting"
    const val SWCAN = "swcan"
    const val FULL_CHECK = "full_check"
    const val MISFIRE = "misfire"
    const val DTC_LIBRARY = "dtc_library"
    const val BATTERY = "battery"
    const val SYMPTOMS = "symptoms"
    const val SYMPTOM = "symptom/{id}?answers={answers}"
    const val SYSTEMS = "systems"

    fun symptom(id: String, answers: String = "") = "symptom/$id?answers=" + android.net.Uri.encode(answers)
}

/** Bildirishnomadan ochilganda boriladigan ekran (MainActivity yozadi, ildiz o'qiydi). */
object NavRequests {
    val pending = MutableStateFlow<String?>(null)
}

private data class Tab(val route: String, @StringRes val label: Int, val icon: ImageVector)

private val TABS = listOf(
    Tab(CareRoutes.GARAGE, R.string.tab_garage, Icons.Default.DirectionsCar),
    Tab(Routes.HOME, R.string.tab_diag, Icons.Default.MonitorHeart),
    Tab(CareRoutes.SERVICE, R.string.tab_service, Icons.Default.Build),
    Tab(CareRoutes.MONEY, R.string.tab_money, Icons.Default.Payments),
    Tab(CareRoutes.REMINDERS, R.string.tab_reminders, Icons.Default.Notifications),
)

@HiltViewModel
class RootViewModel @Inject constructor(
    reminders: ReminderRepository,
    services: ServiceRepository,
    garage: GarageRepository,
    private val prefs: CarePrefs,
) : ViewModel() {
    val reminderBadge: StateFlow<Int> = reminders.badge.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    /** Faol avtomobilning muddati o'tgan xizmatlari soni. */
    val serviceBadge: StateFlow<Int> = combine(services.allStatuses, garage.active) { m, car ->
        car?.let { c -> m[c.id]?.count { it.state == ServiceState.OVERDUE } } ?: 0
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    /**
     * null — hali o'qilmoqda (splash ekrani turadi). Garajida mashinasi bor eski foydalanuvchiga
     * tanishuv sahifalari ko'rsatilmaydi.
     */
    val onboardingDone: StateFlow<Boolean?> = combine(prefs.settings, garage.garage) { s, cars -> s.onboardingDone || cars.isNotEmpty() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun finishOnboarding() {
        viewModelScope.launch { prefs.setOnboardingDone() }
    }
}

private fun NavHostController.openTab(route: String) = navigate(route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}

/** Eslatma bosilganda: o'z ekraniga (xizmat — yangi yozuv, xarajat — keyingi to'lov). */
fun NavHostController.openReminder(item: ReminderItem) {
    when (item.source) {
        ReminderSource.REMINDER, ReminderSource.MILEAGE -> navigate(CareRoutes.reminder(item.key))
        ReminderSource.SERVICE, ReminderSource.EXPENSE -> navigate(CareRoutes.reminder(item.key))
    }
}

internal val idArg = navArgument("id") { type = NavType.LongType; defaultValue = 0L }
internal val vehicleArg = navArgument("vehicleId") { type = NavType.LongType; defaultValue = 0L }
internal fun strArg(name: String) = navArgument(name) { type = NavType.StringType; defaultValue = "" }

@Composable
fun AvtoDiagRoot(vm: RootViewModel = hiltViewModel()) {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val current = backStack?.destination?.route
    val showBar = TABS.any { it.route == current }
    val reminderBadge by vm.reminderBadge.collectAsStateWithLifecycle()
    val serviceBadge by vm.serviceBadge.collectAsStateWithLifecycle()
    val pending by NavRequests.pending.collectAsStateWithLifecycle()
    val onboardingDone by vm.onboardingDone.collectAsStateWithLifecycle()

    // Asosiy ekranlar chizilgandan keyingina o'tiladi (tanishuv sahifalari paytida navigatsiya grafigi yo'q)
    LaunchedEffect(pending, onboardingDone) {
        if (onboardingDone != true) return@LaunchedEffect
        pending?.let { route ->
            NavRequests.pending.value = null
            runCatching { nav.navigate(route) }
        }
    }

    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        Snack.messages.collect { m ->
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(m.text, withDismissAction = true, duration = if (m.long) SnackbarDuration.Long else SnackbarDuration.Short)
        }
    }

    VehicleQuestionDialog()
    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (showBar && onboardingDone == true) {
                NavigationBar {
                    TABS.forEach { tab ->
                        val badge = when (tab.route) {
                            CareRoutes.SERVICE -> serviceBadge
                            CareRoutes.REMINDERS -> reminderBadge
                            else -> 0
                        }
                        NavigationBarItem(
                            selected = current == tab.route,
                            onClick = { nav.openTab(tab.route) },
                            icon = {
                                BadgedBox(badge = { if (badge > 0) Badge { Text(if (badge > 99) "99+" else badge.toString()) } }) {
                                    Icon(tab.icon, null)
                                }
                            },
                            label = { Text(stringResource(tab.label), maxLines = 1) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        when (onboardingDone) {
            // Sozlamalar o'qilmoqda: splash ekrani shu payt ko'rinib turadi
            null -> return@Scaffold
            false -> {
                OnboardingScreen(
                    onAddCar = {
                        NavRequests.pending.value = CareRoutes.carEdit()
                        vm.finishOnboarding()
                    },
                    onSkip = vm::finishOnboarding,
                )
                return@Scaffold
            }
            true -> Unit
        }
        val back: () -> Unit = { nav.popBackStack() }
        val goConnect = { nav.navigate(Routes.CONNECT) }
        val goSettings = { nav.navigate(Routes.SETTINGS) }
        NavHost(nav, startDestination = CareRoutes.GARAGE, modifier = Modifier.padding(bottom = padding.calculateBottomPadding())) {
            // ---- Garaj ----
            composable(CareRoutes.GARAGE) {
                GarageScreen(
                    GarageActions(
                        onAddCar = { nav.navigate(CareRoutes.carEdit()) },
                        onOpenCar = { nav.navigate(CareRoutes.car(it)) },
                        onAddFuel = { nav.navigate(CareRoutes.fuelEdit(it)) },
                        onAddService = { nav.navigate(CareRoutes.serviceEdit(it)) },
                        onAddExpense = { nav.navigate(CareRoutes.expenseEdit(it)) },
                        onOpenReminder = { nav.openReminder(it) },
                        onAllReminders = { nav.openTab(CareRoutes.REMINDERS) },
                        onSettings = goSettings,
                    ),
                )
            }
            composable(CareRoutes.CAR_EDIT, listOf(idArg)) {
                CarEditScreen(onBack = back, onSaved = { back() })
            }
            composable(CareRoutes.CAR, listOf(navArgument("id") { type = NavType.LongType })) {
                CarDetailsScreen(
                    onBack = back,
                    onEdit = { nav.navigate(CareRoutes.carEdit(it)) },
                    onServiceHistory = { nav.navigate(CareRoutes.serviceHistory(it)) },
                    onOpenReminder = { nav.openReminder(it) },
                )
            }

            // ---- Diagnostika ----
            composable(Routes.HOME) {
                HomeScreen(onConnect = goConnect, onSettings = goSettings, onOpenScreen = { route -> nav.navigate(route) })
            }
            composable(Routes.DTC) { DtcScreen(onBack = back, onConnect = goConnect) }
            composable(Routes.LIVE) { LiveDataScreen(onBack = back, onConnect = goConnect) }
            composable(Routes.HISTORY) { HistoryScreen(onBack = back) }
            composable(Routes.MODULES) { ModulesScreen(onBack = back, onConnect = goConnect, onSettings = goSettings) }
            composable(Routes.CONNECT) { ConnectScreen(onBack = back) }
            composable(Routes.SETTINGS) {
                SettingsScreen(
                    SettingsActions(
                        onBack = back,
                        onGuide = { nav.navigate(CareRoutes.NOTIF_GUIDE) },
                        onPrivacy = { nav.navigate(CareRoutes.PRIVACY) },
                    ),
                )
            }
            composable(Routes.TERMINAL) { TerminalScreen(onBack = back) }
            composable(Routes.ODOMETER) { OdometerScreen(onBack = back, onConnect = goConnect) }
            composable(Routes.READINESS) { ReadinessScreen(onBack = back, onConnect = goConnect) }
            composable(Routes.FULL_CHECK) { FullCheckScreen(onBack = back, onConnect = goConnect) }
            composable(Routes.SWCAN) { SwCanScreen(onBack = back, onConnect = goConnect) }
            composable(Routes.LIGHTING) { LightingScreen(onBack = back, onConnect = goConnect, onSettings = goSettings) }
            composable(Routes.IDENTITY) { IdentityScreen(onBack = back, onConnect = goConnect, onSettings = goSettings) }
            composable(Routes.FUEL) { FuelScreen(onBack = back, onConnect = goConnect) }
            composable(Routes.MISFIRE) { MisfireScreen(onBack = back, onConnect = goConnect) }
            composable(Routes.DTC_LIBRARY) { DtcLibraryScreen(onBack = back) }
            composable(Routes.BATTERY) { BatteryScreen(onBack = back, onConnect = goConnect) }
            composable(Routes.SYMPTOMS) {
                SymptomListScreen(onBack = back, onOpen = { id, answers -> nav.navigate(Routes.symptom(id, answers)) })
            }
            composable(Routes.SYMPTOM, listOf(strArg("id"), strArg("answers"))) {
                SymptomScreen(onBack = back, onOpenRoute = { nav.navigate(it) })
            }
            composable(Routes.SYSTEMS) { SystemsScreen(onBack = back, onSymptom = { nav.navigate(Routes.symptom(it)) }) }

            careGraph(nav, back)
        }
    }
}
