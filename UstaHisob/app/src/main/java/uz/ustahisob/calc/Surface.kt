package uz.ustahisob.calc

/** Ishlanadigan yuza: to'g'ridan-to'g'ri maydon, pol (L×B) yoki devorlar (perimetr × H − teshiklar). */
object Surface {
    fun floor(length: Double, width: Double): Double {
        requirePositive(length, "Uzunlik"); requirePositive(width, "En")
        return length * width
    }

    fun walls(length: Double, width: Double, height: Double, openings: Double = 0.0): Double {
        requirePositive(length, "Xona uzunligi"); requirePositive(width, "Xona eni"); requirePositive(height, "Balandlik")
        requireNonNegative(openings, "Teshiklar maydoni")
        val net = 2 * (length + width) * height - openings
        if (net <= 0) throw CalcInputException("Teshiklar maydoni devorlar maydonidan katta")
        return net
    }

    fun perimeter(length: Double, width: Double) = 2 * (length + width)
}
