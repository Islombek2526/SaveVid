package uz.ustahisob.calc

import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols

/** O'zbekcha raqam formati: minglar bo'sh joy bilan, kasr vergul bilan. */
object Fmt {
    private val symbols = DecimalFormatSymbols().apply { groupingSeparator = ' '; decimalSeparator = ',' }

    fun num(v: Double, maxDecimals: Int = 2): String {
        val pattern = if (maxDecimals > 0) "#,##0." + "#".repeat(maxDecimals) else "#,##0"
        return DecimalFormat(pattern, symbols).apply { roundingMode = RoundingMode.HALF_UP }.format(v)
    }

    fun som(v: Double): String = num(v, 0) + " so'm"

    /** "1 250,5" yoki "1250.5" → 1250.5; bo'sh yoki xato bo'lsa null. */
    fun parse(text: String): Double? =
        text.replace(" ", "").replace('\u00A0'.toString(), "").replace(',', '.').toDoubleOrNull()
}
