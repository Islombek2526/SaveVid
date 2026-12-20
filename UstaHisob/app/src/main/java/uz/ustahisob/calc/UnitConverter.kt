package uz.ustahisob.calc

/** O'lchov birliklari konvertori. Har bir birlik asosiy birlikka nisbatan koeffitsiyent bilan berilgan. */
object UnitConverter {

    data class Unit(val symbol: String, val title: String, val toBase: Double)

    enum class Category(val title: String, val units: List<Unit>) {
        LENGTH("Uzunlik", listOf(
            Unit("mm", "millimetr", 0.001), Unit("sm", "santimetr", 0.01), Unit("m", "metr", 1.0),
            Unit("km", "kilometr", 1000.0), Unit("dyuym", "dyuym (inch)", 0.0254), Unit("fut", "fut (ft)", 0.3048),
        )),
        AREA("Maydon", listOf(
            Unit("sm²", "kv. santimetr", 1e-4), Unit("m²", "kv. metr", 1.0), Unit("sotix", "sotix (100 m²)", 100.0),
            Unit("ga", "gektar", 10_000.0), Unit("ft²", "kv. fut", 0.09290304),
        )),
        VOLUME("Hajm", listOf(
            Unit("l", "litr", 0.001), Unit("sm³", "kub santimetr", 1e-6), Unit("m³", "kub metr", 1.0),
            Unit("ft³", "kub fut", 0.028316846592),
        )),
        MASS("Og'irlik", listOf(
            Unit("g", "gramm", 0.001), Unit("kg", "kilogramm", 1.0), Unit("s", "sentner (100 kg)", 100.0), Unit("t", "tonna", 1000.0),
        )),
    }

    fun convert(value: Double, from: Unit, to: Unit): Double = value * from.toBase / to.toBase
}
