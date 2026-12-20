package uz.ustahisob.calc

import kotlin.math.ceil

/**
 * Kafel / metlax.
 * Plitka soni = maydon / ((a+c)(b+c)).
 * Yelim: plitka o'lchamiga qarab 3–6 kg/m² (tishli kurakning tish balandligiga bog'liq).
 * Fuga (kg/m²) = (A+B)/(A·B) · C · H · 1,6, bunda A, B — plitka o'lchami, C — chok eni, H — chok chuqurligi (mm).
 */
object TileCalculator {

    enum class Layout(val title: String, val suggestedReserve: Double) {
        STRAIGHT("To'g'ri terish", 7.0),
        OFFSET("Siljitib terish", 10.0),
        DIAGONAL("Diagonal terish", 15.0),
    }

    const val GLUE_BAG_KG = 25.0
    const val GROUT_DENSITY = 1.6

    /** Plitka o'lchamiga qarab taxminiy yelim sarfi, kg/m². */
    fun glueKgPerM2(aCm: Double, bCm: Double): Double {
        val side = maxOf(aCm, bCm)
        return when {
            side <= 10 -> 2.5
            side <= 30 -> 3.5
            side <= 45 -> 4.5
            side <= 60 -> 5.5
            else -> 6.5
        }
    }

    data class Input(
        val area: Double,               // m²
        val tileACm: Double,
        val tileBCm: Double,
        val jointMm: Double = 2.0,
        val thicknessMm: Double = 8.0,  // plitka qalinligi = fuga chuqurligi
        val layout: Layout = Layout.STRAIGHT,
        val reservePercent: Double = 7.0,
        val m2PerBox: Double = 0.0,     // 0 — quti hisoblanmaydi
        val pricePerM2: Double = 0.0,
        val glueBagPrice: Double = 0.0,
        val groutKgPrice: Double = 0.0,
    )

    fun calculate(i: Input): CalcResult {
        requirePositive(i.area, "Maydon")
        requirePositive(i.tileACm, "Plitka uzunligi")
        requirePositive(i.tileBCm, "Plitka eni")
        requireNonNegative(i.jointMm, "Chok eni")
        requireNonNegative(i.m2PerBox, "Qutidagi m²")
        val a = i.tileACm / 100.0
        val b = i.tileBCm / 100.0
        val c = i.jointMm / 1000.0
        val tileArea = a * b
        val tiles = i.area / ((a + c) * (b + c))

        val tileLine = if (i.m2PerBox > 0) {
            MaterialLine("Plitka (quti, ${Fmt.num(i.m2PerBox)} m²)", tiles * tileArea / i.m2PerBox, "quti",
                i.reservePercent, i.pricePerM2 * i.m2PerBox, wholeUnits = true)
        } else {
            MaterialLine("Plitka", tiles, "dona", i.reservePercent, i.pricePerM2 * tileArea, wholeUnits = true)
        }
        val purchasedM2 = if (i.m2PerBox > 0) tileLine.purchase * i.m2PerBox else tileLine.purchase * tileArea

        val glueKg = i.area * glueKgPerM2(i.tileACm, i.tileBCm)
        val aMm = i.tileACm * 10; val bMm = i.tileBCm * 10
        val groutKg = if (i.jointMm > 0) (aMm + bMm) / (aMm * bMm) * i.jointMm * i.thicknessMm * GROUT_DENSITY * i.area else 0.0

        return CalcResult(
            title = "Kafel hisobi ${Fmt.num(i.tileACm)}×${Fmt.num(i.tileBCm)} sm",
            info = listOf(
                InfoLine("Maydon", i.area, "m²"),
                InfoLine("Plitka soni (zaxirasiz)", ceil(tiles - 1e-9), "dona"),
                InfoLine("Xarid qilinadigan maydon", purchasedM2, "m²"),
                InfoLine("Yelim sarfi", glueKgPerM2(i.tileACm, i.tileBCm), "kg/m²"),
            ),
            materials = buildList {
                add(tileLine)
                add(MaterialLine("Plitka yelimi (25 kg qop)", glueKg / GLUE_BAG_KG, "qop", i.reservePercent, i.glueBagPrice, wholeUnits = true))
                if (groutKg > 0) add(MaterialLine("Fuga (chok to'ldirgich)", groutKg, "kg", i.reservePercent, i.groutKgPrice))
            },
            warnings = listOf(
                "${i.layout.title} uchun tavsiya etilgan zaxira: ${Fmt.num(i.layout.suggestedReserve)}%. " +
                    "Bir partiyadan (bir xil kalibr va rang) oling — keyin qo'shimcha olish qiyin bo'ladi.",
            ),
        )
    }
}
