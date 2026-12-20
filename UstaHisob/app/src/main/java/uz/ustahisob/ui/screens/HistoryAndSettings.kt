package uz.ustahisob.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import uz.ustahisob.BuildConfigInfo
import uz.ustahisob.calc.Fmt
import uz.ustahisob.calc.Warnings
import uz.ustahisob.data.SavedCalculation
import uz.ustahisob.ui.HistoryViewModel
import uz.ustahisob.ui.components.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(vm: HistoryViewModel, onBack: () -> Unit) {
    val items by vm.items.collectAsStateWithLifecycle()
    var toDelete by remember { mutableStateOf<SavedCalculation?>(null) }
    val clipboard = LocalClipboardManager.current
    val df = remember { SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()) }

    AppScaffold("Hisob-kitoblar tarixi", onBack) { p ->
        if (items.isEmpty()) {
            Box(Modifier.padding(p).fillMaxSize().padding(32.dp)) {
                Text("Hali saqlangan hisob yo'q. Hisoblagichlarda \"Tarixga saqlash\" tugmasini bosing.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else LazyColumn(Modifier.padding(p), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(items, key = { it.id }) { item ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Row {
                            Column(Modifier.weight(1f)) {
                                Text(item.title, fontWeight = FontWeight.SemiBold)
                                Text(df.format(Date(item.createdAt)), style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { clipboard.setText(AnnotatedString("${item.title}\n${item.summary}")) }) {
                                Icon(Icons.Filled.ContentCopy, "Nusxa olish")
                            }
                            IconButton(onClick = { toDelete = item }) { Icon(Icons.Filled.Delete, "O'chirish") }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(item.summary, style = MaterialTheme.typography.bodySmall)
                        if (item.total > 0) {
                            Spacer(Modifier.height(4.dp))
                            Text("Jami: ${Fmt.som(item.total)}", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }
    toDelete?.let { item ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("O'chirilsinmi?") },
            text = { Text(item.title) },
            confirmButton = { TextButton(onClick = { vm.delete(item); toDelete = null }) { Text("O'chirish") } },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Bekor qilish") } },
        )
    }
}

@Composable
fun SettingsScreen(onBack: () -> Unit) {
    AppScaffold("Sozlamalar", onBack) { p ->
        FormColumn(p) {
            SectionTitle("Ilova haqida")
            KeyValue("Nomi", "UstaHisob")
            KeyValue("Versiya", BuildConfigInfo.VERSION)
            KeyValue("Valyuta", "O'zbek so'mi (UZS)")
            KeyValue("Internet", "Talab qilinmaydi (offline)")
            SectionTitle("Narxlar")
            Text("Ilova narxlarni internetdan avtomatik yangilamaydi. Barcha narxlarni bozordagi joriy narxlar bo'yicha o'zingiz kiritasiz.")
            SectionTitle("Muhim ogohlantirishlar")
            WarningCard(Warnings.STRUCTURAL)
            WarningCard("Elektr va gaz tizimlari bo'yicha hisob-kitoblar faqat litsenziyali mutaxassis tekshiruvidan keyin qo'llanilishi kerak.")
            WarningCard("Natijalar taxminiy. Material sifati, usta mahorati va obyekt sharoitiga qarab sarf farq qilishi mumkin — zaxira foizini to'g'ri tanlang.")
        }
    }
}
