package uz.avtodiag.obd.ui

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import uz.avtodiag.obd.care.logic.ExpenseSource
import uz.avtodiag.obd.care.logic.UnifiedExpense
import uz.avtodiag.obd.care.ui.CareRoutes
import uz.avtodiag.obd.care.ui.expense.ExpenseAllScreen
import uz.avtodiag.obd.care.ui.expense.ExpenseEditScreen
import uz.avtodiag.obd.care.ui.expense.ExpenseHomeActions
import uz.avtodiag.obd.care.ui.expense.ExpenseReportScreen
import uz.avtodiag.obd.care.ui.fuel.FuelEditScreen
import uz.avtodiag.obd.care.ui.fuel.FuelHistoryScreen
import uz.avtodiag.obd.care.ui.fuel.FuelHomeActions
import uz.avtodiag.obd.care.ui.fuel.FuelStatsScreen
import uz.avtodiag.obd.care.ui.fuel.FuelTripScreen
import uz.avtodiag.obd.care.ui.money.MoneyActions
import uz.avtodiag.obd.care.ui.money.MoneyScreen
import uz.avtodiag.obd.care.ui.reminders.NotifGuideScreen
import uz.avtodiag.obd.care.ui.settings.PrivacyScreen
import uz.avtodiag.obd.care.ui.reminders.QuickSetupScreen
import uz.avtodiag.obd.care.ui.reminders.ReminderDetailsActions
import uz.avtodiag.obd.care.ui.reminders.ReminderDetailsScreen
import uz.avtodiag.obd.care.ui.reminders.ReminderEditScreen
import uz.avtodiag.obd.care.ui.reminders.RemindersActions
import uz.avtodiag.obd.care.ui.reminders.RemindersScreen
import uz.avtodiag.obd.care.ui.service.ServiceEditScreen
import uz.avtodiag.obd.care.ui.service.ServiceHistoryScreen
import uz.avtodiag.obd.care.ui.service.ServiceHomeActions
import uz.avtodiag.obd.care.ui.service.ServiceHomeScreen
import uz.avtodiag.obd.care.ui.service.ServiceIntervalsScreen

/** Xizmat, xarajat/yoqilg'i va eslatmalar bo'limlari. */
fun NavGraphBuilder.careGraph(nav: NavHostController, back: () -> Unit) {
    // ---- Texnik xizmat ----
    composable(CareRoutes.SERVICE) {
        ServiceHomeScreen(
            ServiceHomeActions(
                onAddCar = { nav.navigate(CareRoutes.carEdit()) },
                onAdd = { v, t -> nav.navigate(CareRoutes.serviceEdit(v, types = t)) },
                onHistory = { nav.navigate(CareRoutes.serviceHistory(it)) },
                onIntervals = { nav.navigate(CareRoutes.serviceIntervals(it)) },
            ),
        )
    }
    composable(CareRoutes.SERVICE_HISTORY, listOf(vehicleArg, strArg("group"))) {
        ServiceHistoryScreen(
            onBack = back,
            onAdd = { nav.navigate(CareRoutes.serviceEdit(it)) },
            onEdit = { v, id -> nav.navigate(CareRoutes.serviceEdit(v, id)) },
        )
    }
    composable(CareRoutes.SERVICE_EDIT, listOf(vehicleArg, idArg, strArg("types"))) {
        ServiceEditScreen(onBack = back)
    }
    composable(CareRoutes.SERVICE_INTERVALS, listOf(vehicleArg)) {
        ServiceIntervalsScreen(onBack = back)
    }

    // ---- Xarajatlar va yoqilg'i ----
    val openExpense: (UnifiedExpense) -> Unit = { e ->
        when (e.source) {
            ExpenseSource.FUEL -> nav.navigate(CareRoutes.fuelEdit(e.vehicleId, e.id))
            ExpenseSource.SERVICE -> nav.navigate(CareRoutes.serviceEdit(e.vehicleId, e.id))
            ExpenseSource.OTHER -> nav.navigate(CareRoutes.expenseEdit(e.vehicleId, e.id))
        }
    }
    composable(CareRoutes.MONEY) {
        MoneyScreen(
            MoneyActions(
                onAddCar = { nav.navigate(CareRoutes.carEdit()) },
                fuel = FuelHomeActions(
                    onAddCar = { nav.navigate(CareRoutes.carEdit()) },
                    onAdd = { nav.navigate(CareRoutes.fuelEdit(it)) },
                    onEdit = { v, id -> nav.navigate(CareRoutes.fuelEdit(v, id)) },
                    onHistory = { nav.navigate(CareRoutes.fuelHistory(it)) },
                    onStats = { nav.navigate(CareRoutes.fuelStats(it)) },
                    onTrip = { nav.navigate(CareRoutes.fuelTrip(it)) },
                ),
                expense = ExpenseHomeActions(
                    onAdd = { v, c -> nav.navigate(CareRoutes.expenseEdit(v, category = c)) },
                    onAddService = { nav.navigate(CareRoutes.serviceEdit(it)) },
                    onOpen = openExpense,
                    onAll = { v, c, r -> nav.navigate(CareRoutes.expenseAll(v, c, r)) },
                    onReport = { nav.navigate(CareRoutes.expenseReport(it)) },
                ),
            ),
        )
    }
    composable(CareRoutes.FUEL_EDIT, listOf(vehicleArg, idArg)) { FuelEditScreen(onBack = back) }
    composable(CareRoutes.FUEL_HISTORY, listOf(vehicleArg)) {
        FuelHistoryScreen(
            onBack = back,
            onAdd = { nav.navigate(CareRoutes.fuelEdit(it)) },
            onEdit = { v, id -> nav.navigate(CareRoutes.fuelEdit(v, id)) },
        )
    }
    composable(CareRoutes.FUEL_STATS, listOf(vehicleArg)) { FuelStatsScreen(onBack = back) }
    composable(CareRoutes.FUEL_TRIP, listOf(vehicleArg)) { FuelTripScreen(onBack = back) }
    composable(CareRoutes.EXPENSE_EDIT, listOf(vehicleArg, idArg, strArg("category"), longArg("copyOf", 0L))) {
        ExpenseEditScreen(onBack = back)
    }
    composable(CareRoutes.EXPENSE_ALL, listOf(vehicleArg, strArg("category"), longArg("from", -1L), longArg("to", -1L))) {
        ExpenseAllScreen(onBack = back, onOpen = openExpense)
    }
    composable(CareRoutes.EXPENSE_REPORT, listOf(vehicleArg)) {
        ExpenseReportScreen(onBack = back, onCategory = { v, c, r -> nav.navigate(CareRoutes.expenseAll(v, c, r)) })
    }

    // ---- Eslatmalar ----
    composable(CareRoutes.REMINDERS) {
        RemindersScreen(
            RemindersActions(
                onAddCar = { nav.navigate(CareRoutes.carEdit()) },
                onAdd = { nav.navigate(CareRoutes.reminderEdit(it)) },
                onAddType = { v, t -> nav.navigate(CareRoutes.reminderEdit(v, type = t)) },
                onOpen = { nav.navigate(CareRoutes.reminder(it.key)) },
                onQuickSetup = { nav.navigate(CareRoutes.reminderQuick(it)) },
                onGuide = { nav.navigate(CareRoutes.NOTIF_GUIDE) },
                onServiceRecord = { v, t -> nav.navigate(CareRoutes.serviceEdit(v, types = t)) },
                onPayExpense = { v, id -> nav.navigate(CareRoutes.expenseEdit(v, copyOf = id)) },
            ),
        )
    }
    composable(CareRoutes.REMINDER_EDIT, listOf(vehicleArg, idArg, strArg("type"))) { ReminderEditScreen(onBack = back) }
    composable(CareRoutes.REMINDER, listOf(navArgument("key") { type = NavType.StringType })) {
        ReminderDetailsScreen(
            ReminderDetailsActions(
                onBack = back,
                onEdit = { v, id -> nav.navigate(CareRoutes.reminderEdit(v, id)) },
                onServiceRecord = { v, t -> nav.navigate(CareRoutes.serviceEdit(v, types = t)) },
                onIntervals = { nav.navigate(CareRoutes.serviceIntervals(it)) },
                onPayExpense = { v, id -> nav.navigate(CareRoutes.expenseEdit(v, copyOf = id)) },
                onOpenExpense = { v, id -> nav.navigate(CareRoutes.expenseEdit(v, id)) },
            ),
        )
    }
    composable(CareRoutes.REMINDER_QUICK, listOf(vehicleArg)) { QuickSetupScreen(onBack = back) }
    composable(CareRoutes.NOTIF_GUIDE) { NotifGuideScreen(onBack = back) }
    composable(CareRoutes.PRIVACY) { PrivacyScreen(onBack = back) }
}

private fun longArg(name: String, default: Long) = navArgument(name) { type = NavType.LongType; defaultValue = default }
