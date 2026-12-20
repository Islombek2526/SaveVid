package uz.ustahisob.calc

/**
 * G'isht terish hisobi.
 * Formula: devor hajmi = (L·H − teshiklar) · qalinlik;
 * 1 m³ teriladigan devordagi g'isht soni = 1 / ((l+c)(b+c)(h+c)), c — chok qalinligi.
 * Qorishma hajmi = devor hajmi − g'ishtlarning sof hajmi.
 */
object BrickCalculator {

    enum class BrickType(val title: String, val lengthMm: Double, val widthMm: Double, val heightMm: Double) {
        SINGLE("Oddiy (250×120×65)", 250.0, 120.0, 65.0),
        THICK("Qalinlashgan (250×120×88)", 250.0, 120.0, 88.0),
        DOUBLE("Ikkilangan (250×120×138)", 250.0, 120.0, 138.0),
    }

    enum class WallThickness(val title: String, val meters: Double) {
        HALF("0,5 g'isht (120 mm)", 0.12),
        ONE("1 g'isht (250 mm)", 0.25),
        ONE_HALF("1,5 g'isht (380 mm)", 0.38),
        TWO("2 g'isht (510 mm)", 0.51),
    }

    data class Input(
        val wallLength: Double,          // m (barcha devorlar uzunligi yig'indisi)
        val wallHeight: Double,          // m
        val openingsArea: Double = 0.0,  // m² (eshik, deraza)
        val brick: BrickType = BrickType.SINGLE,
        val thickness: WallThickness = WallThickness.ONE,
        val jointMm: Double = 10.0,
        val reservePercent: Double = 5.0,
        val brickPrice: Double = 0.0,    // so'm / dona
        val mortarPrice: Double = 0.0,   // so'm / m³
    )

    fun calculate(i: Input): CalcResult {
        requirePositive(i.wallLength, "Devor uzunligi")
        requirePositive(i.wallHeight, "Devor balandligi")
        requireNonNegative(i.openingsArea, "Teshiklar maydoni")
        requireNonNegative(i.jointMm, "Chok qalinligi")
        val grossArea = i.wallLength * i.wallHeight
        val netArea = grossArea - i.openingsArea
        if (netArea <= 0) throw CalcInputException("Teshiklar maydoni devor maydonidan katta")

        val volume = netArea * i.thickness.meters
        val c = i.jointMm / 1000.0
        val l = i.brick.lengthMm / 1000.0
        val b = i.brick.widthMm / 1000.0
        val h = i.brick.heightMm / 1000.0
        val perM3 = 1.0 / ((l + c) * (b + c) * (h + c))
        val bricks = volume * perM3
        val mortar = (volume - bricks * l * b * h).coerceAtLeast(0.0)

        return CalcResult(
            title = "G'isht hisobi",
            info = listOf(
                InfoLine("Devor maydoni (teshiklarsiz)", netArea, "m²"),
                InfoLine("Terim hajmi", volume, "m³"),
                InfoLine("1 m³ dagi g'isht", perM3, "dona"),
                InfoLine("1 m² dagi g'isht", perM3 * i.thickness.meters, "dona"),
            ),
            materials = listOf(
                MaterialLine("G'isht", bricks, "dona", i.reservePercent, i.brickPrice, wholeUnits = true),
                MaterialLine("Qorishma", mortar, "m³", i.reservePercent, i.mortarPrice),
            ),
            warnings = listOf(
                "Yuk ko'taruvchi devorlar qalinligi va mustahkamligini mutaxassis tasdiqlashi kerak.",
            ),
        )
    }
}
