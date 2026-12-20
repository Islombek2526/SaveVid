package uz.ustahisob.calc

/**
 * Laminat / parket: pol maydoni → qadoqlar soni, podlojka, plintus.
 * Plintus uzunligi = perimetr − eshiklar eni.
 */
object LaminateCalculator {

    enum class FloorType(val title: String) { LAMINATE("Laminat"), PARQUET("Parket"), ENGINEERED("Parket taxta") }

    enum class Layout(val title: String, val suggestedReserve: Double) {
        STRAIGHT("To'g'ri (devor bo'ylab)", 5.0),
        DIAGONAL("Diagonal", 12.0),
        HERRINGBONE("Archa (yolka)", 15.0),
    }

    data class Input(
        val floorArea: Double,              // m²
        val perimeter: Double = 0.0,        // m (0 — plintus hisoblanmaydi)
        val doorsWidth: Double = 0.0,       // m, eshiklar enlari yig'indisi
        val type: FloorType = FloorType.LAMINATE,
        val layout: Layout = Layout.STRAIGHT,
        val reservePercent: Double = 5.0,
        val m2PerPack: Double = 2.0,
        val underlayRollM2: Double = 10.0,  // 0 — podlojkasiz
        val plinthLengthM: Double = 2.5,
        val pricePerM2: Double = 0.0,
        val underlayRollPrice: Double = 0.0,
        val plinthPrice: Double = 0.0,      // so'm / dona
    )

    fun calculate(i: Input): CalcResult {
        requirePositive(i.floorArea, "Pol maydoni")
        requirePositive(i.m2PerPack, "Qadoqdagi m²")
        requireNonNegative(i.perimeter, "Perimetr")
        requireNonNegative(i.doorsWidth, "Eshiklar eni")
        val packs = MaterialLine("${i.type.title} (qadoq, ${Fmt.num(i.m2PerPack, 3)} m²)", i.floorArea / i.m2PerPack, "qadoq",
            i.reservePercent, i.pricePerM2 * i.m2PerPack, wholeUnits = true)
        val plinthM = (i.perimeter - i.doorsWidth).coerceAtLeast(0.0)
        return CalcResult(
            title = "${i.type.title} hisobi",
            info = buildList {
                add(InfoLine("Pol maydoni", i.floorArea, "m²"))
                add(InfoLine("Xarid qilinadigan maydon", packs.purchase * i.m2PerPack, "m²"))
                if (plinthM > 0) add(InfoLine("Plintus uzunligi", plinthM, "m"))
            },
            materials = buildList {
                add(packs)
                if (i.underlayRollM2 > 0) add(MaterialLine("Podlojka (rulon, ${Fmt.num(i.underlayRollM2)} m²)",
                    i.floorArea / i.underlayRollM2, "rulon", 10.0, i.underlayRollPrice, wholeUnits = true))
                if (plinthM > 0 && i.plinthLengthM > 0) add(MaterialLine("Plintus (${Fmt.num(i.plinthLengthM)} m)",
                    plinthM / i.plinthLengthM, "dona", 10.0, i.plinthPrice, wholeUnits = true))
            },
            warnings = listOf(
                "${i.layout.title} terish uchun tavsiya etilgan zaxira: ${Fmt.num(i.layout.suggestedReserve)}%. " +
                    "Podlojka va plintusga 10% zaxira qo'shilgan. Pol tekisligi farqi 2 mm/2 m dan oshmasligi kerak.",
            ),
        )
    }
}
