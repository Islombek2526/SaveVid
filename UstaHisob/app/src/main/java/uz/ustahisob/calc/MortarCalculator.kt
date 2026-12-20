package uz.ustahisob.calc

/**
 * Sement-qum qorishmasi (terim, suvoq, styajka uchun).
 * Quruq aralashma hajmi = tayyor qorishma × 1,3 (suv qo'shilganda hajm kichrayadi).
 * Sement : qum = 1 : n hajm bo'yicha. Sement zichligi ~1300 kg/m³.
 */
object MortarCalculator {

    const val DRY_FACTOR = 1.3
    const val CEMENT_DENSITY = 1300.0
    const val CEMENT_BAG_KG = 50.0

    enum class Ratio(val title: String, val sandParts: Int, val usage: String) {
        R1_2("1 : 2", 2, "mustahkam qorishma, suv o'tkazmaydigan qatlam"),
        R1_3("1 : 3", 3, "styajka, tashqi suvoq, poydevor terimi"),
        R1_4("1 : 4", 4, "g'isht terish, ichki suvoq"),
        R1_5("1 : 5", 5, "g'isht terish (yuk kam devorlar)"),
        R1_6("1 : 6", 6, "to'siq devorlar, kam yuk"),
    }

    /** Hajmni bevosita kiritish yoki maydon × qalinlik orqali. */
    data class Input(
        val mortarVolume: Double,            // m³ tayyor qorishma
        val ratio: Ratio = Ratio.R1_4,
        val reservePercent: Double = 5.0,
        val cementBagPrice: Double = 0.0,
        val sandPrice: Double = 0.0,         // so'm / m³
    )

    fun volumeFromArea(area: Double, thicknessMm: Double): Double {
        requirePositive(area, "Maydon")
        requirePositive(thicknessMm, "Qatlam qalinligi")
        return area * thicknessMm / 1000.0
    }

    fun calculate(i: Input): CalcResult {
        requirePositive(i.mortarVolume, "Qorishma hajmi")
        val dry = i.mortarVolume * DRY_FACTOR
        val parts = 1 + i.ratio.sandParts
        val cementM3 = dry / parts
        val sandM3 = dry * i.ratio.sandParts / parts
        val cementKg = cementM3 * CEMENT_DENSITY
        return CalcResult(
            title = "Sement qorishmasi ${i.ratio.title}",
            info = listOf(
                InfoLine("Tayyor qorishma", i.mortarVolume, "m³"),
                InfoLine("Quruq aralashma", dry, "m³"),
                InfoLine("Sement", cementKg, "kg"),
                InfoLine("Taxminiy suv (S/S ≈ 0,5)", cementKg * 0.5, "litr"),
            ),
            materials = listOf(
                MaterialLine("Sement (50 kg qop)", cementKg / CEMENT_BAG_KG, "qop", i.reservePercent, i.cementBagPrice, wholeUnits = true),
                MaterialLine("Qum", sandM3, "m³", i.reservePercent, i.sandPrice),
            ),
            warnings = listOf("Nisbat hajm bo'yicha. Qo'llanilishi: ${i.ratio.usage}."),
        )
    }
}
