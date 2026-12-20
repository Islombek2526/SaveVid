package uz.ustahisob.calc

/**
 * Qum, shag'al, tuproq kabi sochma materiallar: maydon × qatlam → hajm → tonna.
 * Zichlashtirish koeffitsiyenti hisobga olinadi (shibbalanganda hajm kamayadi).
 */
object BulkCalculator {

    enum class Material(val title: String, val densityKgM3: Double, val compaction: Double) {
        SAND("Qum (quruq)", 1500.0, 1.15),
        SAND_WET("Qum (nam)", 1700.0, 1.15),
        GRAVEL("Shag'al 5–20 mm", 1450.0, 1.10),
        GRAVEL_BIG("Shag'al 20–40 mm", 1400.0, 1.10),
        CRUSHED("Qum-shag'al aralashmasi (PGS)", 1650.0, 1.20),
        CLAY("Tuproq / gil", 1600.0, 1.25),
    }

    data class Input(
        val area: Double,           // m²
        val layerMm: Double,        // mm
        val material: Material = Material.SAND,
        val compacted: Boolean = true,
        val reservePercent: Double = 5.0,
        val pricePerM3: Double = 0.0,
        val truckM3: Double = 0.0,  // mashina sig'imi, m³ (0 — hisoblanmaydi)
    )

    fun calculate(i: Input): CalcResult {
        requirePositive(i.area, "Maydon")
        requirePositive(i.layerMm, "Qatlam qalinligi")
        requireNonNegative(i.truckM3, "Mashina sig'imi")
        val geometric = i.area * i.layerMm / 1000.0
        val needed = if (i.compacted) geometric * i.material.compaction else geometric
        val line = MaterialLine(i.material.title, needed, "m³", i.reservePercent, i.pricePerM3)
        val info = buildList {
            add(InfoLine("Geometrik hajm", geometric, "m³"))
            if (i.compacted) add(InfoLine("Zichlashtirish koeffitsiyenti", i.material.compaction, "×"))
            add(InfoLine("Og'irligi (zaxira bilan)", line.withReserve * i.material.densityKgM3 / 1000.0, "t"))
            if (i.truckM3 > 0) add(InfoLine("Mashinalar soni", kotlin.math.ceil(line.purchase / i.truckM3), "reys"))
        }
        return CalcResult("Sochma material — ${i.material.title}", info, listOf(line))
    }
}
