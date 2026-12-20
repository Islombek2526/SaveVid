package uz.ustahisob.calc

/** Bo'yoq va grunt: maydon × qatlamlar × sarf (l/m²) → banka soni. */
object PaintCalculator {

    enum class PaintType(val title: String, val litersPerM2: Double) {
        WATER("Suv-emulsiya (ichki)", 0.12),
        ACRYLIC("Akril (yuviladigan)", 0.15),
        FACADE("Fasad bo'yog'i", 0.20),
        ENAMEL("Emal (metall, yog'och)", 0.10),
    }

    data class Input(
        val area: Double,
        val paint: PaintType = PaintType.WATER,
        val litersPerM2: Double = paint.litersPerM2,  // ishlab chiqaruvchi ko'rsatgani bilan almashtirish mumkin
        val layers: Int = 2,
        val canLiters: Double = 10.0,
        val withPrimer: Boolean = true,
        val primerLitersPerM2: Double = 0.1,
        val primerCanLiters: Double = 10.0,
        val reservePercent: Double = 10.0,
        val canPrice: Double = 0.0,
        val primerCanPrice: Double = 0.0,
    )

    fun calculate(i: Input): CalcResult {
        requirePositive(i.area, "Maydon")
        requirePositive(i.litersPerM2, "Sarf")
        requirePositive(i.canLiters, "Banka hajmi")
        if (i.layers <= 0) throw CalcInputException("Qatlamlar soni musbat bo'lishi kerak")
        val liters = i.area * i.litersPerM2 * i.layers
        val primerL = i.area * i.primerLitersPerM2
        return CalcResult(
            title = "Bo'yoq hisobi — ${i.paint.title}",
            info = buildList {
                add(InfoLine("Maydon", i.area, "m²"))
                add(InfoLine("Bo'yoq (zaxirasiz)", liters, "litr"))
                if (i.withPrimer) add(InfoLine("Grunt (zaxirasiz)", primerL, "litr"))
            },
            materials = buildList {
                add(MaterialLine("Bo'yoq (${Fmt.num(i.canLiters)} l banka)", liters / i.canLiters, "banka", i.reservePercent, i.canPrice, wholeUnits = true))
                if (i.withPrimer) {
                    requirePositive(i.primerCanLiters, "Grunt banka hajmi")
                    add(MaterialLine("Grunt (${Fmt.num(i.primerCanLiters)} l)", primerL / i.primerCanLiters, "banka", i.reservePercent, i.primerCanPrice, wholeUnits = true))
                }
            },
            warnings = listOf("Sarf taxminiy: banka yorlig'idagi sarfni kiriting. G'adir-budur yuza va to'q rangdan och rangga o'tishda sarf oshadi."),
        )
    }
}
