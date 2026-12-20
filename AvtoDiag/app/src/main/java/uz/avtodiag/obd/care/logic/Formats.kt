package uz.avtodiag.obd.care.logic

import java.text.DecimalFormatSymbols
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

/** Summalar: "1 250 000 so'm" — guruhlar bo'linmas bo'sh joy bilan (qator o'rtasida uzilmaydi). */
object Money {
    const val NBSP = '\u00A0'

    fun group(amount: Long): String {
        val digits = abs(amount).toString()
        val sb = StringBuilder()
        digits.forEachIndexed { i, c ->
            if (i > 0 && (digits.length - i) % 3 == 0) sb.append(NBSP)
            sb.append(c)
        }
        return (if (amount < 0) "−" else "") + sb
    }

    fun format(amount: Long, currency: String): String = group(amount) + NBSP + currency

    fun format(amount: Double, currency: String): String = format(amount.roundToLong(), currency)

    /** Kiritilgan matndan summa: faqat raqamlar olinadi ("1 250 000" → 1250000). */
    fun parse(input: String): Long? {
        val d = input.filter { it.isDigit() }.trimStart('0')
        if (d.isEmpty()) return if (input.any { it.isDigit() }) 0 else null
        if (d.length > 12) return null
        return d.toLong()
    }
}

/** O'nli sonlar tanlangan til ajratuvchisi bilan (o'zbek va rus — vergul: "8,4"). */
object Num {
    fun fmt(value: Double, decimals: Int, locale: Locale): String {
        val sep = DecimalFormatSymbols.getInstance(locale).decimalSeparator
        val s = String.format(Locale.ROOT, "%.${decimals}f", value)
        val (int, frac) = if ('.' in s) s.substringBefore('.') to s.substringAfter('.') else s to ""
        val neg = int.startsWith("-")
        val grouped = Money.group(int.removePrefix("-").toLong())
        return (if (neg) "−" else "") + grouped + if (frac.isNotEmpty()) "$sep$frac" else ""
    }

    /** Grafik o'qi uchun qisqa son: "1,5 mln", "250 ming" ([k]/[m]/[b] — "%1${'$'}s ming" kabi andozalar). */
    fun compact(value: Double, k: String, m: String, b: String, locale: Locale): String {
        val a = abs(value)
        fun t(x: Double) = if (abs(x - Math.round(x)) < 0.05) Money.group(Math.round(x)) else fmt(x, 1, locale)
        return when {
            a >= 1e9 -> String.format(locale, b, t(value / 1e9))
            a >= 1e6 -> String.format(locale, m, t(value / 1e6))
            a >= 1e3 -> String.format(locale, k, t(value / 1e3))
            else -> t(value)
        }
    }

    /** "8,5" va "8.5" ikkalasi ham qabul qilinadi; bo'sh joylar e'tiborsiz. */
    fun parse(input: String): Double? {
        val t = input.replace(Money.NBSP.toString(), "").replace(" ", "").replace(',', '.')
        if (t.isEmpty() || t.count { it == '.' } > 1) return null
        return t.toDoubleOrNull()?.takeIf { !it.isNaN() && !it.isInfinite() }
    }
}

/** Sana yordamchilari: bazada kunlar epochDay ko'rinishida. */
object Dates {
    val DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy")
    val DAY_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")

    fun ofEpochDay(d: Long): LocalDate = LocalDate.ofEpochDay(d)
    fun ofMillis(ms: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
    fun startMillis(d: LocalDate, zone: ZoneId): Long = d.atStartOfDay(zone).toInstant().toEpochMilli()
    fun daysBetween(a: LocalDate, b: LocalDate): Int = ChronoUnit.DAYS.between(a, b).toInt()
    fun format(d: LocalDate): String = d.format(DAY)

    /** "Dekabr 2026" (tanlangan tilda). */
    fun monthTitle(ym: YearMonth, locale: Locale): String =
        ym.format(DateTimeFormatter.ofPattern("LLLL yyyy", locale)).replaceFirstChar { it.titlecase(locale) }

    /** Grafik ostidagi qisqa oy nomi: "dek", "янв". */
    fun monthShort(ym: YearMonth, locale: Locale): String =
        ym.format(DateTimeFormatter.ofPattern("LLL", locale)).trimEnd('.')

    /** Birinchi oydan oxirgisigacha (ikkalasi ham kiradi) necha kalendar oy. */
    fun monthsInclusive(from: LocalDate, to: LocalDate): Int {
        val a = YearMonth.from(from)
        val b = YearMonth.from(to)
        return (ChronoUnit.MONTHS.between(a, b).toInt() + 1).coerceAtLeast(1)
    }
}
