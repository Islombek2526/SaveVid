package uz.avtodiag.obd.elm

/**
 * Xom ELM327 matnini (">" gacha) tasniflaydi.
 * Sof funksiyalar — unit testlar bilan tekshiriladi.
 */
object ElmResponseParser {

    private val HEX_LINE = Regex("^[0-9A-F]+$")
    // ISO-TP ko'p kadrli javob: "0:4902..." yoki "0: 49 02 ..."
    private val FRAME_LINE = Regex("^[0-9A-F]:[0-9A-F]+$")

    private val ERROR_PATTERNS = listOf(
        "CAN ERROR", "BUS ERROR", "BUS BUSY", "BUS INIT: ...ERROR", "FB ERROR", "DATA ERROR",
        "BUFFER FULL", "<RX ERROR", "<DATA ERROR", "LV RESET", "ACT ALERT", "FC RX TIMEOUT",
    )

    /**
     * @param raw adapterdan kelgan matn (">" belgisi olib tashlangan yoki yo'q)
     * @param command yuborilgan buyruq — exo (ATE1 holatida) qatorini olib tashlash uchun
     */
    fun parse(raw: String, command: String): ElmResponse {
        val cmdNorm = command.replace(" ", "").uppercase()
        val lines = raw
            .replace("\u0000", "")
            .replace(">", "")
            .split('\r', '\n')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .filterNot { it.replace(" ", "").uppercase() == cmdNorm } // exo
            .map { it.uppercase() }
            .filterNot { it.startsWith("SEARCHING") || it == "BUS INIT: ...OK" || it == "BUS INIT: ..." }

        if (lines.isEmpty()) return ElmResponse.Text("", raw)

        val compact = lines.map { it.replace(" ", "") }
        val dataLines = compact.filter { isDataLine(it) }

        lines.firstOrNull { l -> ERROR_PATTERNS.any { l.contains(it) } || l.matches(Regex("^ERR\\d{2}$")) }
            ?.let { if (dataLines.isEmpty()) return ElmResponse.BusError(it, raw) }

        if (dataLines.isNotEmpty() && !cmdNorm.startsWith("AT") && !cmdNorm.startsWith("ST")) {
            return ElmResponse.Data(dataLines, raw)
        }
        return when {
            lines.any { it == "?" } -> ElmResponse.Unknown(raw)
            lines.any { it.contains("NO DATA") } -> ElmResponse.NoData(raw)
            lines.any { it.contains("UNABLE TO CONNECT") } -> ElmResponse.UnableToConnect(raw)
            lines.any { it.contains("STOPPED") } -> ElmResponse.Stopped(raw)
            else -> ElmResponse.Text(lines.joinToString("\n"), raw)
        }
    }

    fun isDataLine(line: String): Boolean =
        line.matches(HEX_LINE) || line.matches(FRAME_LINE)
}
