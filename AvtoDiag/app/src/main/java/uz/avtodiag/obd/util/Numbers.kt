package uz.avtodiag.obd.util

/**
 * Foydalanuvchi kiritgan o'nli sonni tozalash: "1,25" → "1.25".
 * Vergul nuqtaga aylanadi (ko'p klaviaturalarda o'nli ajratuvchi — vergul), faqat birinchi
 * ajratuvchi qoladi, raqamdan boshqa belgilar tashlanadi.
 */
fun cleanDecimal(input: String, maxLength: Int = 10): String {
    val sb = StringBuilder()
    var separator = false
    for (ch in input) {
        when {
            ch in '0'..'9' -> sb.append(ch)
            (ch == '.' || ch == ',') && !separator -> {
                sb.append('.')
                separator = true
            }
        }
        if (sb.length >= maxLength) break
    }
    return sb.toString()
}
