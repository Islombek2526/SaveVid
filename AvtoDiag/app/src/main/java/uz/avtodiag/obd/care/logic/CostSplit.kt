package uz.avtodiag.obd.care.logic

/**
 * Bir nechta xizmat bitta chek bilan kiritilganda summa turlarga teng bo'linadi;
 * qoldiq (bo'linmagan so'mlar) birinchi turga qo'shiladi — jami o'zgarmaydi.
 */
object CostSplit {
    fun split(total: Long?, parts: Int): List<Long?> {
        require(parts > 0)
        if (total == null) return List(parts) { null }
        val base = total / parts
        val rest = total - base * parts
        return List(parts) { i -> if (i == 0) base + rest else base }
    }
}
