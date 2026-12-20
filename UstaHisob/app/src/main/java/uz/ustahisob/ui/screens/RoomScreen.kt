package uz.ustahisob.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import uz.ustahisob.calc.Fmt
import uz.ustahisob.calc.RoomCalculator
import uz.ustahisob.calc.RoomCalculator.CeilingFinish
import uz.ustahisob.calc.RoomCalculator.FloorFinish
import uz.ustahisob.calc.RoomCalculator.Opening
import uz.ustahisob.calc.RoomCalculator.OpeningType
import uz.ustahisob.calc.RoomCalculator.Prices
import uz.ustahisob.calc.RoomCalculator.WallFinish
import androidx.compose.runtime.LaunchedEffect
import uz.ustahisob.ui.FormViewModel
import uz.ustahisob.ui.components.*

/** Eshik/derazalar ro'yxati ViewModel'da indeksli kalitlar bilan saqlanadi: op{i}_t, op{i}_w, op{i}_h, op{i}_n. */
private fun FormViewModel.opCount() = get("opc", "0").toIntOrNull() ?: 0

private fun FormViewModel.addOpening(type: OpeningType) {
    val i = opCount()
    set("op${i}_t", type.name); set("op${i}_w", Fmt.num(type.defaultW)); set("op${i}_h", Fmt.num(type.defaultH)); set("op${i}_n", "1")
    set("opc", (i + 1).toString())
}

private fun FormViewModel.removeOpening(idx: Int) {
    val n = opCount()
    for (j in idx until n - 1) listOf("t", "w", "h", "n").forEach { set("op${j}_$it", get("op${j + 1}_$it")) }
    set("opc", (n - 1).toString())
}

private fun FormViewModel.openings(): List<Opening>? = (0 until opCount()).map { i ->
    Opening(
        OpeningType.valueOf(get("op${i}_t", OpeningType.DOOR.name)),
        Fmt.parse(get("op${i}_w", "0,9")) ?: return null,
        Fmt.parse(get("op${i}_h", "2,1")) ?: return null,
        (Fmt.parse(get("op${i}_n", "1")) ?: return null).toInt(),
    )
}

@Composable
fun RoomScreen(vm: FormViewModel, onBack: () -> Unit) {
    // Birinchi ochilganda bitta standart eshik qo'shiladi
    LaunchedEffect(Unit) {
        if (vm.get("opinit", "0") == "0") { vm.set("opinit", "1"); vm.set("opc", "0"); vm.addOpening(OpeningType.DOOR) }
    }
    AppScaffold("Ta'mirlash hisoblagichi", onBack) { p ->
        FormColumn(p) {
            val names = listOf("Mehmonxona", "Yotoqxona", "Oshxona", "Hammom", "Hojatxona", "Yo'lak", "Bolalar xonasi", "Boshqa xona")
            Dropdown("Xona", names, vm.get("name", names[0]), { it }) { vm.set("name", it) }
            SectionTitle("Xona o'lchamlari")
            FieldRow {
                Field(vm, "rl", "Uzunligi", "m", Modifier.weight(1f))
                Field(vm, "rw", "Eni", "m", Modifier.weight(1f))
                Field(vm, "rh", "Balandligi", "m", Modifier.weight(1f), "2,8")
            }

            SectionTitle("Eshik va derazalar")
            for (i in 0 until vm.opCount()) {
                val type = OpeningType.valueOf(vm.get("op${i}_t", OpeningType.DOOR.name))
                OutlinedCard {
                    Column(Modifier.padding(start = 12.dp, end = 4.dp, bottom = 12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(type.title, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                            IconButton(onClick = { vm.removeOpening(i) }) { Icon(Icons.Filled.Close, "O'chirish") }
                        }
                        Row(Modifier.padding(end = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Field(vm, "op${i}_w", "Eni", "m", Modifier.weight(1f))
                            Field(vm, "op${i}_h", "Bo'yi", "m", Modifier.weight(1f))
                            Field(vm, "op${i}_n", "Soni", "", Modifier.weight(0.8f))
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OpeningType.entries.forEach { t ->
                    AssistChip(onClick = { vm.addOpening(t) }, label = { Text(t.title) },
                        leadingIcon = { Icon(Icons.Filled.Add, null, Modifier.size(18.dp)) })
                }
            }

            SectionTitle("Pardoz turlari")
            val wall = WallFinish.valueOf(vm.get("wall", WallFinish.PAINT.name))
            Dropdown("Devorlar", WallFinish.entries, wall, { it.title }) { vm.set("wall", it.name) }
            val floor = FloorFinish.valueOf(vm.get("floor", FloorFinish.LAMINATE.name))
            Dropdown("Pol", FloorFinish.entries, floor, { it.title }) { vm.set("floor", it.name) }
            val ceiling = CeilingFinish.valueOf(vm.get("ceil", CeilingFinish.PAINT.name))
            Dropdown("Shift", CeilingFinish.entries, ceiling, { it.title }) { vm.set("ceil", it.name) }

            val usesPlaster = wall == WallFinish.PLASTER_PAINT || ceiling == CeilingFinish.PLASTER_PAINT
            val usesScreed = floor in listOf(FloorFinish.SCREED, FloorFinish.SCREED_LAMINATE, FloorFinish.SCREED_TILE)
            val floorTile = floor in listOf(FloorFinish.TILE, FloorFinish.SCREED_TILE)
            val laminate = floor in listOf(FloorFinish.LAMINATE, FloorFinish.SCREED_LAMINATE)
            val putty = wall in listOf(WallFinish.PAINT, WallFinish.PLASTER_PAINT, WallFinish.WALLPAPER) || ceiling != CeilingFinish.NONE
            val paint = wall in listOf(WallFinish.PAINT, WallFinish.PLASTER_PAINT) || ceiling != CeilingFinish.NONE

            if (usesPlaster || usesScreed) FieldRow {
                if (usesPlaster) Field(vm, "plMm", "Suvoq qalinligi", "mm", Modifier.weight(1f), "15")
                if (usesScreed) Field(vm, "scMm", "Styajka qalinligi", "mm", Modifier.weight(1f), "50")
            }
            if (wall == WallFinish.TILE) FieldRow {
                Field(vm, "wta", "Devor plitkasi", "sm", Modifier.weight(1f), "30")
                Field(vm, "wtb", "×", "sm", Modifier.weight(1f), "60")
            }
            if (floorTile) FieldRow {
                Field(vm, "fta", "Pol plitkasi", "sm", Modifier.weight(1f), "60")
                Field(vm, "ftb", "×", "sm", Modifier.weight(1f), "60")
            }
            ReservePicker(vm.get("res", "10")) { vm.set("res", it) }

            SectionTitle("Narxlar (ixtiyoriy)")
            @Composable fun price(key: String, label: String, unit: String) = Field(vm, key, label, unit)
            if (paint) { price("pPaint", "Bo'yoq (10 l banka)", "so'm"); price("pPrimer", "Grunt (10 l banka)", "so'm") }
            if (putty) FieldRow {
                Field(vm, "pPs", "Start shpaklyovka", "so'm/qop", Modifier.weight(1f))
                Field(vm, "pPf", "Finish shpaklyovka", "so'm/qop", Modifier.weight(1f))
            }
            if (usesPlaster) price("pPlaster", "Suvoq aralashmasi (30 kg)", "so'm/qop")
            if (wall == WallFinish.WALLPAPER) FieldRow {
                Field(vm, "pWp", "Oboy", "so'm/rulon", Modifier.weight(1f))
                Field(vm, "pWpG", "Oboy yelimi", "so'm/qadoq", Modifier.weight(1f))
            }
            if (wall == WallFinish.TILE) price("pWt", "Devor plitkasi", "so'm/m²")
            if (floorTile) price("pFt", "Pol plitkasi", "so'm/m²")
            if (wall == WallFinish.TILE || floorTile) FieldRow {
                Field(vm, "pGlue", "Plitka yelimi", "so'm/qop", Modifier.weight(1f))
                Field(vm, "pGrout", "Fuga", "so'm/kg", Modifier.weight(1f))
            }
            if (laminate) {
                price("pLam", "Laminat", "so'm/m²")
                FieldRow {
                    Field(vm, "pUnd", "Podlojka", "so'm/rulon", Modifier.weight(1f))
                    Field(vm, "pPl", "Plintus (2,5 m)", "so'm/dona", Modifier.weight(1f))
                }
            }
            if (usesScreed) FieldRow {
                Field(vm, "pCem", "Sement", "so'm/qop", Modifier.weight(1f))
                Field(vm, "pSand", "Qum", "so'm/m³", Modifier.weight(1f))
            }

            ResultSection(vm, "room") {
                val l = vm.num("rl") ?: return@ResultSection null
                val w = vm.num("rw") ?: return@ResultSection null
                val h = Fmt.parse(vm.get("rh", "2,8")) ?: return@ResultSection null
                val ops = vm.openings() ?: return@ResultSection null
                fun d(key: String, def: String) = Fmt.parse(vm.get(key, def)) ?: 0.0
                RoomCalculator.calculate(RoomCalculator.Input(
                    vm.get("name", names[0]), l, w, h, ops, wall, floor, ceiling,
                    plasterMm = d("plMm", "15"), screedMm = d("scMm", "50"),
                    wallTileACm = d("wta", "30"), wallTileBCm = d("wtb", "60"),
                    floorTileACm = d("fta", "60"), floorTileBCm = d("ftb", "60"),
                    reservePercent = d("res", "10"),
                    prices = Prices(
                        paintCan = vm.numOr0("pPaint"), primerCan = vm.numOr0("pPrimer"),
                        puttyStartBag = vm.numOr0("pPs"), puttyFinishBag = vm.numOr0("pPf"), plasterBag = vm.numOr0("pPlaster"),
                        wallTileM2 = vm.numOr0("pWt"), floorTileM2 = vm.numOr0("pFt"),
                        tileGlueBag = vm.numOr0("pGlue"), groutKg = vm.numOr0("pGrout"),
                        laminateM2 = vm.numOr0("pLam"), underlayRoll = vm.numOr0("pUnd"), plinth = vm.numOr0("pPl"),
                        wallpaperRoll = vm.numOr0("pWp"), wallpaperGlue = vm.numOr0("pWpG"),
                        cementBag = vm.numOr0("pCem"), sandM3 = vm.numOr0("pSand"),
                    ),
                ))
            }
        }
    }
}
