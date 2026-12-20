package uz.ustahisob.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import uz.ustahisob.ui.Routes
import uz.ustahisob.ui.components.AppScaffold

data class HomeItem(val title: String, val subtitle: String, val icon: ImageVector, val route: String, val ready: Boolean)

val homeItems = listOf(
    HomeItem("Qurilish hisoblagichlari", "G'isht, beton, kafel, laminat, bo'yoq…", Icons.Filled.Foundation, Routes.BUILDING, true),
    HomeItem("Ta'mirlash hisoblagichi", "Xona maydoni va materiallar", Icons.Filled.FormatPaint, Routes.ROOM, true),
    HomeItem("Usta ish haqi", "Ish turlari va narxlar", Icons.Filled.Engineering, Routes.soon("Usta ish haqi", 6), false),
    HomeItem("Materiallar katalogi", "Nomi, birligi, narxi", Icons.Filled.Inventory2, Routes.soon("Materiallar katalogi", 7), false),
    HomeItem("Smeta yaratish", "Uy / kvartira bo'yicha to'liq smeta", Icons.Filled.RequestQuote, Routes.soon("Smeta yaratish", 8), false),
    HomeItem("Elektr va santexnika", "Kabel, quvur, jihozlar", Icons.Filled.ElectricalServices, Routes.soon("Elektr va santexnika", 9), false),
    HomeItem("Hisob-kitoblar tarixi", "Saqlangan hisoblar", Icons.Filled.History, Routes.HISTORY, true),
    HomeItem("Sozlamalar", "Ilova haqida, ogohlantirishlar", Icons.Filled.Settings, Routes.SETTINGS, true),
)

@Composable
fun HomeScreen(navigate: (String) -> Unit) {
    AppScaffold(title = "UstaHisob", onBack = null) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(160.dp),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(padding),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Card(onClick = { navigate(Routes.TOOLS) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                    Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(Icons.Filled.Calculate, contentDescription = null)
                        Column {
                            Text("Kalkulyator va o'lchov birliklari", fontWeight = FontWeight.SemiBold)
                            Text("Oddiy kalkulyator, foiz, birliklarni o'tkazish", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            items(homeItems) { item -> HomeCard(item) { navigate(item.route) } }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text("Barcha hisoblar internetsiz ishlaydi. Narxlar o'zbek so'mida, ularni o'zingiz kiritasiz.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun HomeCard(item: HomeItem, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp),
        elevation = CardDefaults.cardElevation(2.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.primaryContainer) {
                Icon(item.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(10.dp).size(28.dp))
            }
            Text(item.title, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleSmall)
            Text(item.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (!item.ready) Text("Keyingi bosqichda", style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary)
        }
    }
}

data class ListEntry(val title: String, val subtitle: String, val route: String?)

/** Qurilish materiallari ro'yxati (TZ 2.1). Tayyor bo'lmaganlari bosqichi bilan ko'rsatiladi. */
val buildingEntries = listOf(
    ListEntry("G'isht", "Devor uchun g'isht soni va qorishma", Routes.BRICK),
    ListEntry("Blok (gazoblok, penoblok)", "Blok soni, yelim yoki qorishma", Routes.BLOCK),
    ListEntry("Beton", "Plita, poydevor, ustun hajmi va tarkibi", Routes.CONCRETE),
    ListEntry("Sement qorishmasi", "Sement va qum miqdori (1:2 … 1:6)", Routes.MORTAR),
    ListEntry("Qum va shag'al", "Maydon × qatlam → m³, tonna, mashina", Routes.BULK),
    ListEntry("Suvoq", "Gipsli, sement yoki sement-qum; grunt, mayaklar", Routes.PLASTER),
    ListEntry("Shpaklyovka", "Start va finish qatlamlar, to'r", Routes.PUTTY),
    ListEntry("Bo'yoq", "Banka soni, qatlamlar, grunt", Routes.PAINT),
    ListEntry("Kafel va metlax", "Plitka, quti, yelim, fuga", Routes.TILE),
    ListEntry("Laminat va parket", "Qadoq, podlojka, plintus", Routes.LAMINATE),
    ListEntry("Gipsokarton", "Keyingi bosqichlarda", null),
    ListEntry("Tom yopish materiallari", "Keyingi bosqichlarda", null),
    ListEntry("Armatura", "Keyingi bosqichlarda", null),
    ListEntry("Poydevor materiallari", "Keyingi bosqichlarda", null),
)

@Composable
fun EntryListScreen(title: String, entries: List<ListEntry>, onBack: () -> Unit, navigate: (String) -> Unit) {
    AppScaffold(title = title, onBack = onBack) { padding ->
        androidx.compose.foundation.lazy.LazyColumn(
            Modifier.padding(padding), contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(entries.size) { idx ->
                val e = entries[idx]
                val enabled = e.route != null
                Card(onClick = { e.route?.let(navigate) }, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
                    ListItem(
                        headlineContent = { Text(e.title, fontWeight = FontWeight.SemiBold) },
                        supportingContent = { Text(e.subtitle) },
                        trailingContent = { if (enabled) Icon(Icons.Filled.ChevronRight, null) },
                        colors = ListItemDefaults.colors(
                            containerColor = androidx.compose.ui.graphics.Color.Transparent,
                            headlineColor = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
fun ComingSoonScreen(title: String, stage: Int, onBack: () -> Unit) {
    AppScaffold(title = title, onBack = onBack) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center) {
            Icon(Icons.Filled.Construction, null, Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(16.dp))
            Text("Bu bo'lim $stage-bosqichda qo'shiladi", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(8.dp))
            Text("Ilova texnik topshiriqdagi tartib bo'yicha bosqichma-bosqich ishlab chiqilmoqda.",
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
