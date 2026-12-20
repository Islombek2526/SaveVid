package uz.ustahisob.calc

import kotlin.math.PI

/**
 * Beton hajmi va tarkibi.
 * Hajm shakl bo'yicha hisoblanadi; tarkib 1 m³ beton uchun taxminiy me'yorlar (sement M400) bilan.
 */
object ConcreteCalculator {

    /** 1 m³ beton uchun taxminiy tarkib (sement M400 bilan). */
    enum class Grade(val title: String, val cementKg: Double, val sandKg: Double, val gravelKg: Double, val waterL: Double) {
        M100("M100 (B7,5)", 200.0, 800.0, 1150.0, 190.0),
        M150("M150 (B12,5)", 240.0, 760.0, 1150.0, 190.0),
        M200("M200 (B15)", 290.0, 700.0, 1150.0, 190.0),
        M250("M250 (B20)", 330.0, 670.0, 1150.0, 190.0),
        M300("M300 (B22,5)", 370.0, 640.0, 1150.0, 190.0),
        M350("M350 (B25)", 410.0, 600.0, 1150.0, 190.0),
        M400("M400 (B30)", 450.0, 560.0, 1150.0, 190.0),
    }

    sealed interface Shape {
        val title: String
        fun volume(): Double

        /** Plita, pol, to'rtburchak qism: L × B × qalinlik. */
        data class Slab(val length: Double, val width: Double, val thickness: Double) : Shape {
            override val title = "Plita / pol"
            override fun volume() = length * width * thickness
        }

        /** Lentali poydevor: perimetr × eni × chuqurligi. */
        data class Strip(val perimeter: Double, val width: Double, val depth: Double) : Shape {
            override val title = "Lentali poydevor"
            override fun volume() = perimeter * width * depth
        }

        /** Dumaloq ustun: π·d²/4 × H × soni. */
        data class Column(val diameter: Double, val height: Double, val count: Int) : Shape {
            override val title = "Dumaloq ustun"
            override fun volume() = PI * diameter * diameter / 4.0 * height * count
        }
    }

    const val CEMENT_BAG_KG = 50.0
    const val SAND_DENSITY = 1500.0    // kg/m³ (quruq, sochma)
    const val GRAVEL_DENSITY = 1450.0  // kg/m³ (sochma)

    data class Input(
        val shape: Shape,
        val grade: Grade = Grade.M200,
        val reservePercent: Double = 5.0,
        val readyMixPrice: Double = 0.0,  // tayyor beton, so'm / m³ (ixtiyoriy)
        val cementBagPrice: Double = 0.0, // so'm / qop
        val sandPrice: Double = 0.0,      // so'm / m³
        val gravelPrice: Double = 0.0,    // so'm / m³
    )

    fun calculate(i: Input): CalcResult {
        when (val s = i.shape) {
            is Shape.Slab -> { requirePositive(s.length, "Uzunlik"); requirePositive(s.width, "En"); requirePositive(s.thickness, "Qalinlik") }
            is Shape.Strip -> { requirePositive(s.perimeter, "Perimetr"); requirePositive(s.width, "En"); requirePositive(s.depth, "Chuqurlik") }
            is Shape.Column -> { requirePositive(s.diameter, "Diametr"); requirePositive(s.height, "Balandlik"); if (s.count <= 0) throw CalcInputException("Ustunlar soni musbat bo'lishi kerak") }
        }
        val v = i.shape.volume()
        val g = i.grade
        val r = i.reservePercent
        val materials = buildList {
            add(MaterialLine("Beton (tayyor aralashma)", v, "m³", r, i.readyMixPrice))
            add(MaterialLine("Sement (50 kg qop)", v * g.cementKg / CEMENT_BAG_KG, "qop", r, i.cementBagPrice, wholeUnits = true))
            add(MaterialLine("Qum", v * g.sandKg / SAND_DENSITY, "m³", r, i.sandPrice))
            add(MaterialLine("Shag'al (5–20 mm)", v * g.gravelKg / GRAVEL_DENSITY, "m³", r, i.gravelPrice))
            add(MaterialLine("Suv", v * g.waterL, "litr", r))
        }
        return CalcResult(
            title = "Beton hisobi — ${i.shape.title}, ${g.name}",
            info = listOf(
                InfoLine("Beton hajmi", v, "m³"),
                InfoLine("Sement", v * g.cementKg, "kg"),
                InfoLine("Qum", v * g.sandKg / 1000.0, "t"),
                InfoLine("Shag'al", v * g.gravelKg / 1000.0, "t"),
            ),
            materials = materials,
            warnings = listOf(
                "Tayyor beton yoki o'zingiz qorish — ikkalasidan birini oling: narxlarni faqat tanlagan usulingiz uchun kiriting.",
                Warnings.MIX_NORM,
                Warnings.STRUCTURAL,
            ),
        )
    }
}
