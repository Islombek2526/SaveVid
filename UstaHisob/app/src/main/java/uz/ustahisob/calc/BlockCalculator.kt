package uz.ustahisob.calc

/**
 * Gazoblok / penoblok hisobi.
 * Blok soni = sof devor maydoni / ((l+c)(h+c)); devor qalinligi = blok eni.
 * Yelim: yupqa chokda ~25 kg / 1 m³ terim. Qorishmada: hajmning ~ chok ulushi.
 */
object BlockCalculator {

    enum class JointType(val title: String, val defaultMm: Double) {
        GLUE("Maxsus yelim (2–3 mm)", 3.0),
        MORTAR("Sement qorishma (10 mm)", 10.0),
    }

    const val GLUE_KG_PER_M3 = 25.0
    const val GLUE_BAG_KG = 25.0

    data class Input(
        val wallLength: Double,
        val wallHeight: Double,
        val openingsArea: Double = 0.0,
        val blockLengthMm: Double = 600.0,
        val blockHeightMm: Double = 300.0,
        val blockWidthMm: Double = 200.0,   // = devor qalinligi
        val joint: JointType = JointType.GLUE,
        val reservePercent: Double = 5.0,
        val blockPrice: Double = 0.0,       // so'm / dona
        val bindPrice: Double = 0.0,        // yelim: so'm / qop, qorishma: so'm / m³
    )

    fun calculate(i: Input): CalcResult {
        requirePositive(i.wallLength, "Devor uzunligi")
        requirePositive(i.wallHeight, "Devor balandligi")
        requirePositive(i.blockLengthMm, "Blok uzunligi")
        requirePositive(i.blockHeightMm, "Blok balandligi")
        requirePositive(i.blockWidthMm, "Blok eni")
        requireNonNegative(i.openingsArea, "Teshiklar maydoni")
        val netArea = i.wallLength * i.wallHeight - i.openingsArea
        if (netArea <= 0) throw CalcInputException("Teshiklar maydoni devor maydonidan katta")

        val c = i.joint.defaultMm / 1000.0
        val l = i.blockLengthMm / 1000.0
        val h = i.blockHeightMm / 1000.0
        val w = i.blockWidthMm / 1000.0
        val blocks = netArea / ((l + c) * (h + c))
        val volume = netArea * w

        val bind = when (i.joint) {
            JointType.GLUE -> MaterialLine(
                "Blok yelimi (25 kg qop)", volume * GLUE_KG_PER_M3 / GLUE_BAG_KG, "qop",
                i.reservePercent, i.bindPrice, wholeUnits = true,
            )
            JointType.MORTAR -> MaterialLine(
                "Qorishma", (volume - blocks * l * h * w).coerceAtLeast(0.0), "m³",
                i.reservePercent, i.bindPrice,
            )
        }

        return CalcResult(
            title = "Blok hisobi",
            info = listOf(
                InfoLine("Devor maydoni (teshiklarsiz)", netArea, "m²"),
                InfoLine("Terim hajmi", volume, "m³"),
                InfoLine("1 m² dagi blok", 1.0 / ((l + c) * (h + c)), "dona"),
            ),
            materials = listOf(
                MaterialLine("Blok", blocks, "dona", i.reservePercent, i.blockPrice, wholeUnits = true),
                bind,
            ),
            warnings = listOf("Yuk ko'taruvchi blok devorlar mutaxassis tomonidan tekshirilishi kerak."),
        )
    }
}
