package uz.ustahisob.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import uz.ustahisob.calc.CalcResult
import uz.ustahisob.calc.Fmt

/**
 * Natija: har bir material uchun aniq miqdor, zaxira, tavsiya etilgan xarid miqdori va narx alohida.
 */
@Composable
fun ResultView(result: CalcResult, onSave: (() -> Unit)?) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(2.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Natija", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            result.info.forEach { KeyValue(it.label, "${Fmt.num(it.value)} ${it.unit}") }
        }
    }
    result.materials.forEach { m ->
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(m.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer)
                KeyValue("Aniq miqdor", "${Fmt.num(m.exact)} ${m.unit}")
                if (m.reservePercent > 0)
                    KeyValue("Zaxira (${Fmt.num(m.reservePercent)}%)", "+${Fmt.num(m.reserveAmount)} ${m.unit}")
                KeyValue("Tavsiya etilgan xarid", "${Fmt.num(m.purchase)} ${m.unit}", bold = true)
                if (m.unitPrice > 0) {
                    KeyValue("Birlik narxi", "${Fmt.som(m.unitPrice)} / ${m.unit}")
                    KeyValue("Narxi", Fmt.som(m.totalPrice), bold = true)
                }
            }
        }
    }
    if (result.total > 0) {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary)) {
            Row(Modifier.padding(16.dp).fillMaxWidth()) {
                Text("Jami xarajat", Modifier.weight(1f), color = MaterialTheme.colorScheme.onPrimary,
                    style = MaterialTheme.typography.titleMedium)
                Text(Fmt.som(result.total), color = MaterialTheme.colorScheme.onPrimary,
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
        }
    } else {
        Text("Narxlarni kiritsangiz, xarajat ham hisoblanadi.", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    result.warnings.forEach { WarningCard(it) }
    if (onSave != null) {
        Button(onClick = onSave, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.Save, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Tarixga saqlash")
        }
    }
}
