package uz.avtodiag.obd.obd

/** VIN tuzilishini tekshirish va asosiy ma'lumotlarni ajratish. */
object VinDecoder {

    /** Eng ko'p uchraydigan ishlab chiqaruvchi kodlari (WMI — VIN'ning dastlabki 3 belgisi). */
    private val WMI = mapOf(
        "XWB" to "GM Uzbekistan / UzAuto Motors",
        "KL1" to "GM Korea (Daewoo)",
        "KL7" to "GM Korea (Daewoo)",
        "KL8" to "GM Korea (Daewoo)",
        "KLA" to "Daewoo (Korea)",
        "1G1" to "Chevrolet (USA)",
        "1GN" to "Chevrolet (USA)",
        "2G1" to "Chevrolet (Canada)",
        "3G1" to "Chevrolet (Mexico)",
        "3GN" to "Chevrolet (Mexico)",
        "9BG" to "Chevrolet (Brazil)",
        "LSG" to "SAIC-GM (China)",
    )

    private const val YEAR_CODES = "ABCDEFGHJKLMNPRSTVWXY123456789"

    /** 17 belgi, faqat lotin harflari va raqamlar, I/O/Q yo'q. */
    fun isValidFormat(vin: String?): Boolean =
        vin != null && vin.length == 17 && vin.all { it.isDigit() || it in 'A'..'Z' } && vin.none { it in "IOQ" }

    /** Blokka VIN yozilmagan (yangi yoki o'rgatilmagan blok): bo'sh, nol yoki FF. */
    fun isBlank(vin: String?): Boolean =
        vin == null || vin.isBlank() || vin.all { it == '0' || it == 'F' || it == ' ' || it == '*' }

    fun manufacturer(vin: String?): String? = vin?.takeIf { it.length >= 3 }?.let { WMI[it.substring(0, 3)] }

    /** Model yili (10-belgi). 30 yillik sikl — joriy yildan oshmaydigan eng so'nggi yil olinadi. */
    fun modelYear(vin: String?, currentYear: Int): Int? {
        if (vin == null || vin.length < 10) return null
        val i = YEAR_CODES.indexOf(vin[9])
        if (i < 0) return null
        var year = 1980 + i
        while (year + 30 <= currentYear + 1) year += 30
        return year
    }

    /**
     * Ikki VIN bir avtomobilga tegishlimi. Ba'zi bloklar VIN'ning faqat oxirgi qismini
     * (masalan, 8 belgisini) saqlaydi — bunday holda oxirgi belgilar solishtiriladi.
     */
    fun sameVehicle(reference: String, other: String): Boolean {
        val a = reference.trim().uppercase()
        val b = other.trim().uppercase()
        if (b.length >= 17) return a == b
        return b.length >= 6 && a.endsWith(b)
    }
}
