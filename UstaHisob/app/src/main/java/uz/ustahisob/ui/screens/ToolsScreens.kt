package uz.ustahisob.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uz.ustahisob.calc.ExpressionEvaluator
import uz.ustahisob.calc.Fmt
import uz.ustahisob.calc.UnitConverter
import uz.ustahisob.ui.FormViewModel
import uz.ustahisob.ui.components.*

@Composable
fun ToolsScreen(vm: FormViewModel, onBack: () -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    AppScaffold("Kalkulyator va birliklar", onBack) { p ->
        Column(Modifier.padding(p)) {
            TabRow(selectedTabIndex = tab) {
                listOf("Kalkulyator", "Birliklar", "Foiz").forEachIndexed { i, t ->
                    Tab(selected = tab == i, onClick = { tab = i }, text = { Text(t) })
                }
            }
            when (tab) {
                0 -> CalculatorTab(vm)
                1 -> UnitsTab(vm)
                else -> PercentTab(vm)
            }
        }
    }
}

@Composable
private fun CalculatorTab(vm: FormViewModel) {
    val expr = vm.get("expr")
    val preview = runCatching { if (expr.isBlank()) null else ExpressionEvaluator.evaluate(expr) }
    fun press(k: String) {
        when (k) {
            "C" -> vm.set("expr", "")
            "⌫" -> vm.set("expr", expr.dropLast(1))
            "=" -> preview.getOrNull()?.let { it -> vm.set("expr", Fmt.num(it, 6).replace(" ", "")) }
            else -> vm.set("expr", expr + k)
        }
    }
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Card(Modifier.fillMaxWidth().weight(1f)) {
            Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.Bottom, horizontalAlignment = Alignment.End) {
                Text(expr.ifEmpty { "0" }, fontSize = 32.sp, textAlign = TextAlign.End, maxLines = 3)
                Text(
                    when {
                        expr.isBlank() -> ""
                        preview.isSuccess -> "= " + Fmt.num(preview.getOrThrow() ?: 0.0, 6)
                        else -> "…"
                    },
                    fontSize = 22.sp, color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        val rows = listOf(
            listOf("C", "(", ")", "÷"),
            listOf("7", "8", "9", "×"),
            listOf("4", "5", "6", "−"),
            listOf("1", "2", "3", "+"),
            listOf("%", "0", ",", "⌫"),
        )
        rows.forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { k ->
                    val op = k in listOf("÷", "×", "−", "+", "C", "⌫", "%", "(", ")")
                    FilledTonalButton(
                        onClick = { press(k) }, modifier = Modifier.weight(1f).height(56.dp),
                        colors = if (op) ButtonDefaults.filledTonalButtonColors() else
                            ButtonDefaults.filledTonalButtonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    ) { Text(k, fontSize = 20.sp) }
                }
            }
        }
        Button(onClick = { press("=") }, modifier = Modifier.fillMaxWidth().height(56.dp)) { Text("=", fontSize = 22.sp) }
    }
}

@Composable
private fun UnitsTab(vm: FormViewModel) {
    val cat = UnitConverter.Category.valueOf(vm.get("cat", UnitConverter.Category.LENGTH.name))
    val fromIdx = vm.get("from", "0").toInt().coerceIn(0, cat.units.lastIndex)
    val toIdx = vm.get("to", "1").toInt().coerceIn(0, cat.units.lastIndex)
    FormColumn(PaddingValues(0.dp)) {
        Dropdown("Kattalik", UnitConverter.Category.entries, cat, { it.title }) {
            vm.set("cat", it.name); vm.set("from", "0"); vm.set("to", "1")
        }
        NumberField("Qiymat", vm.get("uval", "1"), { vm.set("uval", it) })
        Dropdown("Qaysi birlikdan", cat.units, cat.units[fromIdx], { "${it.symbol} — ${it.title}" }) {
            vm.set("from", cat.units.indexOf(it).toString())
        }
        IconButton(onClick = { vm.set("from", toIdx.toString()); vm.set("to", fromIdx.toString()) },
            modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Icon(Icons.Filled.SwapVert, contentDescription = "Almashtirish")
        }
        Dropdown("Qaysi birlikka", cat.units, cat.units[toIdx], { "${it.symbol} — ${it.title}" }) {
            vm.set("to", cat.units.indexOf(it).toString())
        }
        val v = Fmt.parse(vm.get("uval", "1"))
        if (v != null) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Text(
                    "${Fmt.num(v, 6)} ${cat.units[fromIdx].symbol} = ${Fmt.num(UnitConverter.convert(v, cat.units[fromIdx], cat.units[toIdx]), 6)} ${cat.units[toIdx].symbol}",
                    Modifier.padding(16.dp).fillMaxWidth(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                )
            }
            SectionTitle("Barcha birliklarda")
            cat.units.forEach { u -> KeyValue(u.title, "${Fmt.num(UnitConverter.convert(v, cat.units[fromIdx], u), 6)} ${u.symbol}") }
        }
    }
}

@Composable
private fun PercentTab(vm: FormViewModel) {
    FormColumn(PaddingValues(0.dp)) {
        SectionTitle("Summaning foizi")
        FieldRow {
            NumberField("Summa", vm.get("ps"), { vm.set("ps", it) }, modifier = Modifier.weight(1f))
            NumberField("Foiz", vm.get("pp"), { vm.set("pp", it) }, "%", Modifier.weight(1f))
        }
        val s = Fmt.parse(vm.get("ps")); val pc = Fmt.parse(vm.get("pp"))
        if (s != null && pc != null) {
            val part = s * pc / 100
            KeyValue("${Fmt.num(pc)}% =", Fmt.num(part))
            KeyValue("Summa + ${Fmt.num(pc)}%", Fmt.num(s + part), bold = true)
            KeyValue("Summa − ${Fmt.num(pc)}%", Fmt.num(s - part), bold = true)
        }
        SectionTitle("A soni B ning necha foizi")
        FieldRow {
            NumberField("A", vm.get("pa"), { vm.set("pa", it) }, modifier = Modifier.weight(1f))
            NumberField("B", vm.get("pb"), { vm.set("pb", it) }, modifier = Modifier.weight(1f))
        }
        val a = Fmt.parse(vm.get("pa")); val b = Fmt.parse(vm.get("pb"))
        if (a != null && b != null && b != 0.0) {
            KeyValue("Natija", "${Fmt.num(a / b * 100)}%", bold = true)
            KeyValue("O'zgarish (A → B)", "${Fmt.num((b - a) / a * 100)}%".takeIf { a != 0.0 } ?: "—")
        }
    }
}
