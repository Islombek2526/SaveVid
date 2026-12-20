package uz.ustahisob.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import uz.ustahisob.calc.*
import uz.ustahisob.ui.FormViewModel
import uz.ustahisob.ui.components.*

// ---------------------------------------------------------------- Yuza kiritish

enum class SurfaceMode(val title: String) { AREA("Maydon"), FLOOR("Pol / shift"), WALLS("Devorlar") }

/** Ishlanadigan yuzani kiritish: tayyor maydon, pol (L×B) yoki xona devorlari. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SurfaceInput(vm: FormViewModel, modes: List<SurfaceMode>, default: SurfaceMode = modes.first()) {
    val mode = surfaceMode(vm, modes, default)
    SectionTitle("Ishlanadigan yuza")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        modes.forEach { m -> FilterChip(mode == m, { vm.set("smode", m.name) }, { Text(m.title) }) }
    }
    when (mode) {
        SurfaceMode.AREA -> Field(vm, "area", "Maydon", "m²")
        SurfaceMode.FLOOR -> FieldRow {
            Field(vm, "rl", "Uzunligi", "m", Modifier.weight(1f))
            Field(vm, "rw", "Eni", "m", Modifier.weight(1f))
        }
        SurfaceMode.WALLS -> {
            FieldRow {
                Field(vm, "rl", "Xona uzunligi", "m", Modifier.weight(1f))
                Field(vm, "rw", "Xona eni", "m", Modifier.weight(1f))
            }
            FieldRow {
                Field(vm, "rh", "Balandligi", "m", Modifier.weight(1f))
                Field(vm, "ropen", "Eshik+deraza", "m²", Modifier.weight(1f))
            }
        }
    }
    runCatching { surfaceArea(vm, modes, default) }.getOrNull()?.let {
        if (mode != SurfaceMode.AREA) Text("Hisoblangan yuza: ${Fmt.num(it)} m²", color = MaterialTheme.colorScheme.primary)
    }
}

private fun surfaceMode(vm: FormViewModel, modes: List<SurfaceMode>, default: SurfaceMode) =
    SurfaceMode.valueOf(vm.get("smode", default.name)).takeIf { it in modes } ?: default

/** null — maydonlar to'ldirilmagan. Xato qiymatda CalcInputException otiladi. */
fun surfaceArea(vm: FormViewModel, modes: List<SurfaceMode>, default: SurfaceMode = modes.first()): Double? =
    runCatching {
        when (surfaceMode(vm, modes, default)) {
            SurfaceMode.AREA -> vm.num("area")
            SurfaceMode.FLOOR -> Surface.floor(vm.num("rl") ?: return null, vm.num("rw") ?: return null)
            SurfaceMode.WALLS -> Surface.walls(vm.num("rl") ?: return null, vm.num("rw") ?: return null,
                vm.num("rh") ?: return null, vm.numOr0("ropen"))
        }
    }.getOrElse { if (it is CalcInputException) throw it else null }

private fun requireArea(vm: FormViewModel, modes: List<SurfaceMode>, default: SurfaceMode = modes.first()) =
    surfaceArea(vm, modes, default)

@Composable
private fun Toggle(vm: FormViewModel, key: String, label: String, default: Boolean): Boolean {
    val on = vm.get(key, if (default) "1" else "0") == "1"
    Row(verticalAlignment = Alignment.CenterVertically) {
        Switch(on, { vm.set(key, if (it) "1" else "0") })
        Text("  $label")
    }
    return on
}

// ---------------------------------------------------------------- Kafel

@Composable
fun TileScreen(vm: FormViewModel, onBack: () -> Unit) {
    val modes = listOf(SurfaceMode.FLOOR, SurfaceMode.WALLS, SurfaceMode.AREA)
    AppScaffold("Kafel va metlax", onBack) { p ->
        FormColumn(p) {
            SurfaceInput(vm, modes)
            SectionTitle("Plitka")
            FieldRow {
                Field(vm, "ta", "Uzunligi", "sm", Modifier.weight(1f), "30")
                Field(vm, "tb", "Eni", "sm", Modifier.weight(1f), "30")
            }
            FieldRow {
                Field(vm, "joint", "Chok eni", "mm", Modifier.weight(1f), "2")
                Field(vm, "tth", "Qalinligi", "mm", Modifier.weight(1f), "8")
            }
            val layout = TileCalculator.Layout.valueOf(vm.get("layout", TileCalculator.Layout.STRAIGHT.name))
            Dropdown("Terish usuli", TileCalculator.Layout.entries, layout, { "${it.title} (zaxira ${Fmt.num(it.suggestedReserve)}%)" }) {
                vm.set("layout", it.name); vm.set("res", Fmt.num(it.suggestedReserve, 0))
            }
            ReservePicker(vm.get("res", "7")) { vm.set("res", it) }
            Field(vm, "box", "Qutidagi maydon (ixtiyoriy)", "m²")
            SectionTitle("Narxlar (ixtiyoriy)")
            Field(vm, "pTile", "Plitka", "so'm/m²")
            FieldRow {
                Field(vm, "pGlue", "Yelim", "so'm/qop", Modifier.weight(1f))
                Field(vm, "pGrout", "Fuga", "so'm/kg", Modifier.weight(1f))
            }
            ResultSection(vm, "tile") {
                val area = requireArea(vm, modes) ?: return@ResultSection null
                TileCalculator.calculate(TileCalculator.Input(
                    area, Fmt.parse(vm.get("ta", "30")) ?: 0.0, Fmt.parse(vm.get("tb", "30")) ?: 0.0,
                    Fmt.parse(vm.get("joint", "2")) ?: 0.0, Fmt.parse(vm.get("tth", "8")) ?: 8.0, layout,
                    Fmt.parse(vm.get("res", "7")) ?: 7.0, vm.numOr0("box"), vm.numOr0("pTile"), vm.numOr0("pGlue"), vm.numOr0("pGrout"),
                ))
            }
        }
    }
}

// ---------------------------------------------------------------- Laminat / parket

@Composable
fun LaminateScreen(vm: FormViewModel, onBack: () -> Unit) {
    AppScaffold("Laminat va parket", onBack) { p ->
        FormColumn(p) {
            val type = LaminateCalculator.FloorType.valueOf(vm.get("type", LaminateCalculator.FloorType.LAMINATE.name))
            Dropdown("Pol qoplamasi", LaminateCalculator.FloorType.entries, type, { it.title }) { vm.set("type", it.name) }
            SectionTitle("Xona o'lchamlari")
            FieldRow {
                Field(vm, "rl", "Uzunligi", "m", Modifier.weight(1f))
                Field(vm, "rw", "Eni", "m", Modifier.weight(1f))
            }
            Field(vm, "doors", "Eshiklar eni yig'indisi (plintus uchun)", "m", default = "0,8")
            val layout = LaminateCalculator.Layout.valueOf(vm.get("layout", LaminateCalculator.Layout.STRAIGHT.name))
            Dropdown("Terish usuli", LaminateCalculator.Layout.entries, layout, { "${it.title} (zaxira ${Fmt.num(it.suggestedReserve)}%)" }) {
                vm.set("layout", it.name); vm.set("res", Fmt.num(it.suggestedReserve, 0))
            }
            ReservePicker(vm.get("res", "5")) { vm.set("res", it) }
            SectionTitle("Qadoqlash")
            FieldRow {
                Field(vm, "pack", "Qadoqda", "m²", Modifier.weight(1f), "2,131")
                Field(vm, "roll", "Podlojka rulon", "m²", Modifier.weight(1f), "10")
            }
            Field(vm, "plinth", "Plintus uzunligi", "m", default = "2,5")
            SectionTitle("Narxlar (ixtiyoriy)")
            Field(vm, "pM2", type.title, "so'm/m²")
            FieldRow {
                Field(vm, "pRoll", "Podlojka", "so'm/rulon", Modifier.weight(1f))
                Field(vm, "pPlinth", "Plintus", "so'm/dona", Modifier.weight(1f))
            }
            ResultSection(vm, "laminate") {
                val l = vm.num("rl") ?: return@ResultSection null
                val w = vm.num("rw") ?: return@ResultSection null
                LaminateCalculator.calculate(LaminateCalculator.Input(
                    Surface.floor(l, w), Surface.perimeter(l, w), Fmt.parse(vm.get("doors", "0,8")) ?: 0.0, type, layout,
                    Fmt.parse(vm.get("res", "5")) ?: 5.0, Fmt.parse(vm.get("pack", "2,131")) ?: 0.0,
                    Fmt.parse(vm.get("roll", "10")) ?: 0.0, Fmt.parse(vm.get("plinth", "2,5")) ?: 0.0,
                    vm.numOr0("pM2"), vm.numOr0("pRoll"), vm.numOr0("pPlinth"),
                ))
            }
        }
    }
}

// ---------------------------------------------------------------- Bo'yoq

@Composable
fun PaintScreen(vm: FormViewModel, onBack: () -> Unit) {
    val modes = listOf(SurfaceMode.WALLS, SurfaceMode.FLOOR, SurfaceMode.AREA)
    AppScaffold("Bo'yoq hisobi", onBack) { p ->
        FormColumn(p) {
            SurfaceInput(vm, modes)
            val type = PaintCalculator.PaintType.valueOf(vm.get("ptype", PaintCalculator.PaintType.WATER.name))
            Dropdown("Bo'yoq turi", PaintCalculator.PaintType.entries, type, { "${it.title} — ${Fmt.num(it.litersPerM2)} l/m²" }) {
                vm.set("ptype", it.name); vm.set("rate", Fmt.num(it.litersPerM2))
            }
            FieldRow {
                Field(vm, "rate", "Sarf (1 qatlam)", "l/m²", Modifier.weight(1f), Fmt.num(type.litersPerM2))
                Field(vm, "layers", "Qatlamlar", "", Modifier.weight(1f), "2")
            }
            Field(vm, "can", "Banka hajmi", "l", default = "10")
            val primer = Toggle(vm, "primer", "Grunt (astar) ham hisoblansin", true)
            ReservePicker(vm.get("res", "10")) { vm.set("res", it) }
            SectionTitle("Narxlar (ixtiyoriy)")
            FieldRow {
                Field(vm, "pCan", "Bo'yoq", "so'm/banka", Modifier.weight(1f))
                if (primer) Field(vm, "pPrimer", "Grunt (10 l)", "so'm", Modifier.weight(1f))
            }
            ResultSection(vm, "paint") {
                val area = requireArea(vm, modes) ?: return@ResultSection null
                PaintCalculator.calculate(PaintCalculator.Input(
                    area, type, Fmt.parse(vm.get("rate", Fmt.num(type.litersPerM2))) ?: 0.0,
                    (Fmt.parse(vm.get("layers", "2")) ?: 0.0).toInt(), Fmt.parse(vm.get("can", "10")) ?: 0.0,
                    primer, reservePercent = Fmt.parse(vm.get("res", "10")) ?: 10.0,
                    canPrice = vm.numOr0("pCan"), primerCanPrice = vm.numOr0("pPrimer"),
                ))
            }
        }
    }
}

// ---------------------------------------------------------------- Suvoq

@Composable
fun PlasterScreen(vm: FormViewModel, onBack: () -> Unit) {
    val modes = listOf(SurfaceMode.WALLS, SurfaceMode.FLOOR, SurfaceMode.AREA)
    AppScaffold("Suvoq hisobi", onBack) { p ->
        FormColumn(p) {
            SurfaceInput(vm, modes)
            val type = PlasterCalculator.PlasterType.valueOf(vm.get("ptype", PlasterCalculator.PlasterType.GYPSUM.name))
            Dropdown("Suvoq turi", PlasterCalculator.PlasterType.entries, type, { it.title }) { vm.set("ptype", it.name) }
            Field(vm, "thick", "O'rtacha qalinlik", "mm", default = "15")
            val ready = type != PlasterCalculator.PlasterType.CEMENT_SAND
            val beacons = ready && Toggle(vm, "beac", "Mayak profillar hisoblansin (devorlar rejimida)", true)
            ReservePicker(vm.get("res", "10")) { vm.set("res", it) }
            if (ready) {
                SectionTitle("Narxlar (ixtiyoriy)")
                FieldRow {
                    Field(vm, "pBag", "Aralashma", "so'm/qop", Modifier.weight(1f))
                    Field(vm, "pPrimer", "Grunt (10 l)", "so'm", Modifier.weight(1f))
                }
                if (beacons) Field(vm, "pBeacon", "Mayak", "so'm/dona")
            }
            ResultSection(vm, "plaster") {
                val area = requireArea(vm, modes) ?: return@ResultSection null
                val walls = vm.get("smode", SurfaceMode.WALLS.name) == SurfaceMode.WALLS.name
                val l = vm.num("rl"); val w = vm.num("rw")
                PlasterCalculator.plaster(PlasterCalculator.PlasterInput(
                    area, Fmt.parse(vm.get("thick", "15")) ?: 0.0, type, Fmt.parse(vm.get("res", "10")) ?: 10.0,
                    bagPrice = vm.numOr0("pBag"), primerCanPrice = vm.numOr0("pPrimer"),
                    withBeacons = beacons && walls,
                    wallLength = if (walls && l != null && w != null) Surface.perimeter(l, w) else 0.0,
                    wallHeight = vm.numOr0("rh"), beaconPrice = vm.numOr0("pBeacon"),
                ))
            }
        }
    }
}

// ---------------------------------------------------------------- Shpaklyovka

@Composable
fun PuttyScreen(vm: FormViewModel, onBack: () -> Unit) {
    val modes = listOf(SurfaceMode.WALLS, SurfaceMode.FLOOR, SurfaceMode.AREA)
    AppScaffold("Shpaklyovka hisobi", onBack) { p ->
        FormColumn(p) {
            SurfaceInput(vm, modes)
            SectionTitle("Qatlamlar")
            FieldRow {
                Field(vm, "start", "Start qatlam", "mm", Modifier.weight(1f), "2")
                Field(vm, "finish", "Finish qatlam", "mm", Modifier.weight(1f), "0,5")
            }
            Field(vm, "bag", "Qop og'irligi", "kg", default = "25")
            val mesh = Toggle(vm, "mesh", "Armaturlovchi to'r (stekloxolst)", false)
            ReservePicker(vm.get("res", "10")) { vm.set("res", it) }
            SectionTitle("Narxlar (ixtiyoriy)")
            FieldRow {
                Field(vm, "pStart", "Start", "so'm/qop", Modifier.weight(1f))
                Field(vm, "pFinish", "Finish", "so'm/qop", Modifier.weight(1f))
            }
            if (mesh) Field(vm, "pMesh", "To'r (50 m² rulon)", "so'm")
            ResultSection(vm, "putty") {
                val area = requireArea(vm, modes) ?: return@ResultSection null
                PlasterCalculator.putty(PlasterCalculator.PuttyInput(
                    area, Fmt.parse(vm.get("start", "2")) ?: 0.0, Fmt.parse(vm.get("finish", "0,5")) ?: 0.0,
                    Fmt.parse(vm.get("bag", "25")) ?: 0.0, Fmt.parse(vm.get("res", "10")) ?: 10.0,
                    vm.numOr0("pStart"), vm.numOr0("pFinish"), mesh, meshRollPrice = vm.numOr0("pMesh"),
                ))
            }
        }
    }
}
