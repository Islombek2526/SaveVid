package uz.ustahisob.calc

import kotlin.math.ceil
import kotlin.math.floor

/**
 * Oboy: polosalar soni = ⌈yopishtiriladigan uzunlik / rulon eni⌉;
 * bir rulondan chiqadigan polosa = ⌊rulon uzunligi / (balandlik + rapport + 0,1 m)⌋.
 */
object WallpaperCalculator {

    data class Input(
        val wallLength: Double,          // m, perimetr (ixtiyoriy ravishda eshik/deraza enlari ayirilgan)
        val height: Double,
        val rollWidth: Double = 1.06,
        val rollLength: Double = 10.05,
        val rapportM: Double = 0.0,      // naqsh takrorlanish qadami
        val reservePercent: Double = 0.0,
        val rollPrice: Double = 0.0,
        val gluePackPrice: Double = 0.0,
        val rollsPerGluePack: Double = 5.0,
    )

    fun calculate(i: Input): CalcResult {
        requirePositive(i.wallLength, "Devorlar uzunligi")
        requirePositive(i.height, "Balandlik")
        requirePositive(i.rollWidth, "Rulon eni")
        requirePositive(i.rollLength, "Rulon uzunligi")
        requireNonNegative(i.rapportM, "Rapport")
        val stripLen = i.height + i.rapportM + 0.1
        val perRoll = floor(i.rollLength / stripLen)
        if (perRoll < 1) throw CalcInputException("Rulon uzunligi devor balandligidan kichik")
        val strips = ceil(i.wallLength / i.rollWidth - 1e-9)
        val rolls = ceil(strips / perRoll - 1e-9)
        return CalcResult(
            title = "Oboy hisobi",
            info = listOf(
                InfoLine("Polosalar soni", strips, "dona"),
                InfoLine("Bir rulondan polosa", perRoll, "dona"),
            ),
            materials = listOf(
                MaterialLine("Oboy (${Fmt.num(i.rollWidth)}×${Fmt.num(i.rollLength)} m rulon)", rolls, "rulon", i.reservePercent, i.rollPrice, wholeUnits = true),
                MaterialLine("Oboy yelimi", rolls / i.rollsPerGluePack, "qadoq", 0.0, i.gluePackPrice, wholeUnits = true),
            ),
            warnings = listOf("Bir partiyadan (partiya raqami bir xil) oling. Rapportli oboyda qoldiq ko'proq bo'ladi."),
        )
    }
}
