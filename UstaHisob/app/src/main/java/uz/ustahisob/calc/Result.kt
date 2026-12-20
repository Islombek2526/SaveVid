package uz.ustahisob.calc

import kotlin.math.ceil

/** Bitta material bo'yicha natija qatori. */
data class MaterialLine(
    val name: String,
    /** Formula bo'yicha aniq miqdor (zaxirasiz). */
    val exact: Double,
    val unit: String,
    /** Zaxira foizi, masalan 5.0 = 5%. */
    val reservePercent: Double = 0.0,
    /** Bir birlik narxi, so'mda. 0 bo'lsa narx hisoblanmaydi. */
    val unitPrice: Double = 0.0,
    /** Xarid miqdorini butun songa yaxlitlash (dona, qop) yoki 0.01 aniqlikda (m³, t). */
    val wholeUnits: Boolean = false,
) {
    val withReserve: Double get() = exact * (1 + reservePercent / 100.0)
    val reserveAmount: Double get() = withReserve - exact

    /** Tavsiya etiladigan xarid miqdori. */
    val purchase: Double
        get() = if (wholeUnits) ceil(withReserve - 1e-9) else ceil(withReserve * 100 - 1e-9) / 100.0

    val totalPrice: Double get() = purchase * unitPrice
}

/** Qo'shimcha ma'lumot qatori (maydon, hajm va h.k.) — narxsiz. */
data class InfoLine(val label: String, val value: Double, val unit: String)

data class CalcResult(
    val title: String,
    val info: List<InfoLine>,
    val materials: List<MaterialLine>,
    val warnings: List<String> = emptyList(),
) {
    val total: Double get() = materials.sumOf { it.totalPrice }
}

object Warnings {
    const val STRUCTURAL =
        "Yuk ko'taruvchi konstruksiyalar (poydevor, ustun, plita, to'sin) bo'yicha hisob taxminiy. " +
            "Loyihalash va armaturalashni mutaxassis (konstruktor) tasdiqlashi shart."
    const val MIX_NORM =
        "Aralashma me'yorlari taxminiy (sement M400 uchun). Aniq tarkibni materiallar sifati va laboratoriya bo'yicha aniqlashtiring."
}

class CalcInputException(message: String) : IllegalArgumentException(message)

internal fun requirePositive(value: Double, name: String) {
    if (value.isNaN() || value <= 0.0) throw CalcInputException("$name musbat son bo'lishi kerak")
}

internal fun requireNonNegative(value: Double, name: String) {
    if (value.isNaN() || value < 0.0) throw CalcInputException("$name manfiy bo'lishi mumkin emas")
}
