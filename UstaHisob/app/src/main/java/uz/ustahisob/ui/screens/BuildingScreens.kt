package uz.ustahisob.ui.screens

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import uz.ustahisob.calc.*
import uz.ustahisob.ui.FormViewModel
import uz.ustahisob.ui.components.*

internal fun FormViewModel.num(key: String): Double? = Fmt.parse(get(key))
internal fun FormViewModel.numOr0(key: String): Double = num(key) ?: 0.0

/**
 * Natija qismi: kerakli maydonlar to'ldirilmagan bo'lsa — maslahat,
 * xato kiritilgan bo'lsa — xato kartasi, aks holda natija.
 */
@Composable
internal fun ResultSection(vm: FormViewModel, type: String, compute: () -> CalcResult?) {
    val context = LocalContext.current
    val outcome = runCatching { compute() }
    val result = outcome.getOrNull()
    when {
        outcome.exceptionOrNull() is CalcInputException -> ErrorCard(outcome.exceptionOrNull()!!.message ?: "Xato")
        outcome.isFailure -> ErrorCard("Kiritilgan qiymatlarni tekshiring")
        result == null -> Text("Natijani ko'rish uchun o'lchamlarni kiriting.",
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        else -> ResultView(result) {
            vm.save(type, result) { Toast.makeText(context, "Tarixga saqlandi", Toast.LENGTH_SHORT).show() }
        }
    }
}

@Composable
internal fun Field(vm: FormViewModel, key: String, label: String, unit: String = "", modifier: Modifier = Modifier.fillMaxWidth(), default: String = "") =
    NumberField(label, vm.get(key, default), { vm.set(key, it) }, unit, modifier)

// ---------------------------------------------------------------- G'isht

@Composable
fun BrickScreen(vm: FormViewModel, onBack: () -> Unit) {
    AppScaffold("G'isht hisobi", onBack) { p ->
        FormColumn(p) {
            SectionTitle("Devor o'lchamlari")
            FieldRow {
                Field(vm, "L", "Uzunligi", "m", Modifier.weight(1f))
                Field(vm, "H", "Balandligi", "m", Modifier.weight(1f))
            }
            Field(vm, "open", "Eshik va derazalar maydoni", "m²")
            val brick = BrickCalculator.BrickType.valueOf(vm.get("brick", BrickCalculator.BrickType.SINGLE.name))
            Dropdown("G'isht turi", BrickCalculator.BrickType.entries, brick, { it.title }) { vm.set("brick", it.name) }
            val th = BrickCalculator.WallThickness.valueOf(vm.get("th", BrickCalculator.WallThickness.ONE.name))
            Dropdown("Devor qalinligi", BrickCalculator.WallThickness.entries, th, { it.title }) { vm.set("th", it.name) }
            Field(vm, "joint", "Chok qalinligi", "mm", default = "10")
            ReservePicker(vm.get("res", "5")) { vm.set("res", it) }
            SectionTitle("Narxlar (ixtiyoriy)")
            FieldRow {
                Field(vm, "pBrick", "G'isht", "so'm/dona", Modifier.weight(1f))
                Field(vm, "pMortar", "Qorishma", "so'm/m³", Modifier.weight(1f))
            }
            ResultSection(vm, "brick") {
                val l = vm.num("L") ?: return@ResultSection null
                val h = vm.num("H") ?: return@ResultSection null
                BrickCalculator.calculate(BrickCalculator.Input(
                    l, h, vm.numOr0("open"), brick, th, Fmt.parse(vm.get("joint", "10")) ?: 10.0,
                    vm.reserve(), vm.numOr0("pBrick"), vm.numOr0("pMortar"),
                ))
            }
        }
    }
}

internal fun FormViewModel.reserve(): Double = Fmt.parse(get("res", "5")) ?: 5.0

// ---------------------------------------------------------------- Blok

@Composable
fun BlockScreen(vm: FormViewModel, onBack: () -> Unit) {
    AppScaffold("Blok hisobi", onBack) { p ->
        FormColumn(p) {
            SectionTitle("Devor o'lchamlari")
            FieldRow {
                Field(vm, "L", "Uzunligi", "m", Modifier.weight(1f))
                Field(vm, "H", "Balandligi", "m", Modifier.weight(1f))
            }
            Field(vm, "open", "Eshik va derazalar maydoni", "m²")
            SectionTitle("Blok o'lchami")
            FieldRow {
                Field(vm, "bl", "Uzunligi", "mm", Modifier.weight(1f), "600")
                Field(vm, "bh", "Balandligi", "mm", Modifier.weight(1f), "300")
                Field(vm, "bw", "Eni", "mm", Modifier.weight(1f), "200")
            }
            val joint = BlockCalculator.JointType.valueOf(vm.get("joint", BlockCalculator.JointType.GLUE.name))
            Dropdown("Terish usuli", BlockCalculator.JointType.entries, joint, { it.title }) { vm.set("joint", it.name) }
            ReservePicker(vm.get("res", "5")) { vm.set("res", it) }
            SectionTitle("Narxlar (ixtiyoriy)")
            FieldRow {
                Field(vm, "pBlock", "Blok", "so'm/dona", Modifier.weight(1f))
                Field(vm, "pBind",
                    if (joint == BlockCalculator.JointType.GLUE) "Yelim" else "Qorishma",
                    if (joint == BlockCalculator.JointType.GLUE) "so'm/qop" else "so'm/m³", Modifier.weight(1f))
            }
            ResultSection(vm, "block") {
                val l = vm.num("L") ?: return@ResultSection null
                val h = vm.num("H") ?: return@ResultSection null
                BlockCalculator.calculate(BlockCalculator.Input(
                    l, h, vm.numOr0("open"),
                    Fmt.parse(vm.get("bl", "600")) ?: 0.0, Fmt.parse(vm.get("bh", "300")) ?: 0.0, Fmt.parse(vm.get("bw", "200")) ?: 0.0,
                    joint, vm.reserve(), vm.numOr0("pBlock"), vm.numOr0("pBind"),
                ))
            }
        }
    }
}

// ---------------------------------------------------------------- Beton

private enum class ConcreteShape(val title: String) { SLAB("Plita / pol / maydoncha"), STRIP("Lentali poydevor"), COLUMN("Dumaloq ustunlar") }

@Composable
fun ConcreteScreen(vm: FormViewModel, onBack: () -> Unit) {
    AppScaffold("Beton hisobi", onBack) { p ->
        FormColumn(p) {
            val shape = ConcreteShape.valueOf(vm.get("shape", ConcreteShape.SLAB.name))
            Dropdown("Konstruksiya turi", ConcreteShape.entries, shape, { it.title }) { vm.set("shape", it.name) }
            when (shape) {
                ConcreteShape.SLAB -> {
                    FieldRow {
                        Field(vm, "a", "Uzunligi", "m", Modifier.weight(1f))
                        Field(vm, "b", "Eni", "m", Modifier.weight(1f))
                    }
                    Field(vm, "t", "Qalinligi", "sm")
                }
                ConcreteShape.STRIP -> {
                    Field(vm, "per", "Poydevor uzunligi (perimetr + ichki devorlar)", "m")
                    FieldRow {
                        Field(vm, "w", "Eni", "sm", Modifier.weight(1f))
                        Field(vm, "d", "Chuqurligi", "sm", Modifier.weight(1f))
                    }
                }
                ConcreteShape.COLUMN -> {
                    FieldRow {
                        Field(vm, "dia", "Diametri", "sm", Modifier.weight(1f))
                        Field(vm, "ch", "Balandligi", "m", Modifier.weight(1f))
                    }
                    Field(vm, "cnt", "Soni", "dona", default = "1")
                }
            }
            val grade = ConcreteCalculator.Grade.valueOf(vm.get("grade", ConcreteCalculator.Grade.M200.name))
            Dropdown("Beton markasi", ConcreteCalculator.Grade.entries, grade, { it.title }) { vm.set("grade", it.name) }
            ReservePicker(vm.get("res", "5")) { vm.set("res", it) }
            SectionTitle("Narxlar (ixtiyoriy)")
            Field(vm, "pReady", "Tayyor beton", "so'm/m³")
            FieldRow {
                Field(vm, "pCem", "Sement", "so'm/qop", Modifier.weight(1f))
                Field(vm, "pSand", "Qum", "so'm/m³", Modifier.weight(1f))
            }
            Field(vm, "pGravel", "Shag'al", "so'm/m³")
            ResultSection(vm, "concrete") {
                val s: ConcreteCalculator.Shape = when (shape) {
                    ConcreteShape.SLAB -> ConcreteCalculator.Shape.Slab(
                        vm.num("a") ?: return@ResultSection null, vm.num("b") ?: return@ResultSection null,
                        (vm.num("t") ?: return@ResultSection null) / 100.0)
                    ConcreteShape.STRIP -> ConcreteCalculator.Shape.Strip(
                        vm.num("per") ?: return@ResultSection null, (vm.num("w") ?: return@ResultSection null) / 100.0,
                        (vm.num("d") ?: return@ResultSection null) / 100.0)
                    ConcreteShape.COLUMN -> ConcreteCalculator.Shape.Column(
                        (vm.num("dia") ?: return@ResultSection null) / 100.0, vm.num("ch") ?: return@ResultSection null,
                        (Fmt.parse(vm.get("cnt", "1")) ?: 1.0).toInt())
                }
                ConcreteCalculator.calculate(ConcreteCalculator.Input(
                    s, grade, vm.reserve(), vm.numOr0("pReady"), vm.numOr0("pCem"), vm.numOr0("pSand"), vm.numOr0("pGravel"),
                ))
            }
        }
    }
}

// ---------------------------------------------------------------- Sement qorishmasi

@Composable
fun MortarScreen(vm: FormViewModel, onBack: () -> Unit) {
    AppScaffold("Sement qorishmasi", onBack) { p ->
        FormColumn(p) {
            val byArea = vm.get("mode", "area") == "area"
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(byArea, { vm.set("mode", "area") }, { Text("Maydon × qalinlik") })
                FilterChip(!byArea, { vm.set("mode", "vol") }, { Text("Hajm bo'yicha") })
            }
            if (byArea) FieldRow {
                Field(vm, "area", "Maydon", "m²", Modifier.weight(1f))
                Field(vm, "thick", "Qatlam", "mm", Modifier.weight(1f))
            } else Field(vm, "vol", "Tayyor qorishma hajmi", "m³")
            val ratio = MortarCalculator.Ratio.valueOf(vm.get("ratio", MortarCalculator.Ratio.R1_4.name))
            Dropdown("Sement : qum nisbati", MortarCalculator.Ratio.entries, ratio, { "${it.title} — ${it.usage}" }) { vm.set("ratio", it.name) }
            ReservePicker(vm.get("res", "5")) { vm.set("res", it) }
            SectionTitle("Narxlar (ixtiyoriy)")
            FieldRow {
                Field(vm, "pCem", "Sement", "so'm/qop", Modifier.weight(1f))
                Field(vm, "pSand", "Qum", "so'm/m³", Modifier.weight(1f))
            }
            ResultSection(vm, "mortar") {
                val v = if (byArea) MortarCalculator.volumeFromArea(
                    vm.num("area") ?: return@ResultSection null, vm.num("thick") ?: return@ResultSection null)
                else vm.num("vol") ?: return@ResultSection null
                MortarCalculator.calculate(MortarCalculator.Input(v, ratio, vm.reserve(), vm.numOr0("pCem"), vm.numOr0("pSand")))
            }
        }
    }
}

// ---------------------------------------------------------------- Qum va shag'al

@Composable
fun BulkScreen(vm: FormViewModel, onBack: () -> Unit) {
    AppScaffold("Qum va shag'al", onBack) { p ->
        FormColumn(p) {
            val mat = BulkCalculator.Material.valueOf(vm.get("mat", BulkCalculator.Material.SAND.name))
            Dropdown("Material", BulkCalculator.Material.entries, mat, { it.title }) { vm.set("mat", it.name) }
            FieldRow {
                Field(vm, "area", "Maydon", "m²", Modifier.weight(1f))
                Field(vm, "layer", "Qatlam", "mm", Modifier.weight(1f))
            }
            val compacted = vm.get("comp", "1") == "1"
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(compacted, { vm.set("comp", if (it) "1" else "0") })
                Text("  Shibbalanadi (zichlashtirish hisobga olinsin)")
            }
            Field(vm, "truck", "Mashina sig'imi (ixtiyoriy)", "m³")
            ReservePicker(vm.get("res", "5")) { vm.set("res", it) }
            Field(vm, "price", "Narxi (ixtiyoriy)", "so'm/m³")
            ResultSection(vm, "bulk") {
                BulkCalculator.calculate(BulkCalculator.Input(
                    vm.num("area") ?: return@ResultSection null, vm.num("layer") ?: return@ResultSection null,
                    mat, compacted, vm.reserve(), vm.numOr0("price"), vm.numOr0("truck"),
                ))
            }
        }
    }
}
