package uz.ustahisob.ui

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import uz.ustahisob.ui.screens.*

object Routes {
    const val HOME = "home"
    const val TOOLS = "tools"
    const val BUILDING = "building"
    const val BRICK = "brick"
    const val BLOCK = "block"
    const val CONCRETE = "concrete"
    const val MORTAR = "mortar"
    const val BULK = "bulk"
    const val TILE = "tile"
    const val LAMINATE = "laminate"
    const val PAINT = "paint"
    const val PLASTER = "plaster"
    const val PUTTY = "putty"
    const val ROOM = "room"
    const val HISTORY = "history"
    const val SETTINGS = "settings"
    const val SOON = "soon/{title}/{stage}"
    fun soon(title: String, stage: Int) = "soon/${android.net.Uri.encode(title)}/$stage"
}

@Composable
fun AppNavigation() {
    val nav = rememberNavController()
    val back: () -> Unit = { nav.popBackStack() }
    val go: (String) -> Unit = { nav.navigate(it) { launchSingleTop = true } }

    NavHost(nav, startDestination = Routes.HOME) {
        composable(Routes.HOME) { HomeScreen(go) }
        composable(Routes.TOOLS) { ToolsScreen(viewModel(), back) }
        composable(Routes.BUILDING) { EntryListScreen("Qurilish hisoblagichlari", buildingEntries, back, go) }
        composable(Routes.BRICK) { BrickScreen(viewModel(), back) }
        composable(Routes.BLOCK) { BlockScreen(viewModel(), back) }
        composable(Routes.CONCRETE) { ConcreteScreen(viewModel(), back) }
        composable(Routes.MORTAR) { MortarScreen(viewModel(), back) }
        composable(Routes.BULK) { BulkScreen(viewModel(), back) }
        composable(Routes.TILE) { TileScreen(viewModel(), back) }
        composable(Routes.LAMINATE) { LaminateScreen(viewModel(), back) }
        composable(Routes.PAINT) { PaintScreen(viewModel(), back) }
        composable(Routes.PLASTER) { PlasterScreen(viewModel(), back) }
        composable(Routes.PUTTY) { PuttyScreen(viewModel(), back) }
        composable(Routes.ROOM) { RoomScreen(viewModel(), back) }
        composable(Routes.HISTORY) { HistoryScreen(viewModel(), back) }
        composable(Routes.SETTINGS) { SettingsScreen(back) }
        composable(
            Routes.SOON,
            arguments = listOf(navArgument("title") { type = NavType.StringType }, navArgument("stage") { type = NavType.IntType }),
        ) { entry ->
            ComingSoonScreen(entry.arguments?.getString("title").orEmpty(), entry.arguments?.getInt("stage") ?: 0, back)
        }
    }
}
