package uz.avtodiag.obd.obd

/**
 * Sarlavhasiz (ATH0) rejimdagi ELM qatorlaridan to'liq OBD xabarlarini yig'adi.
 *
 * Qo'llab-quvvatlanadigan formatlar (ATS0):
 *  - bitta kadr:          "4100BE3FA813"
 *  - CAN ko'p kadr:       "014", "0:490201314731", "1:4A433534343452", ...
 *  - K-line/J1850 ko'p qator: har bir qator alohida xabar ("490201000000 31" ...)
 */
object ObdMessageAssembler {

    private val LENGTH_LINE = Regex("^[0-9A-F]{3}$")
    private val FRAME_LINE = Regex("^([0-9A-F]):([0-9A-F]+)$")

    fun assemble(lines: List<String>): List<ByteArray> {
        val result = mutableListOf<ByteArray>()
        var expected = -1
        var buffer: MutableList<Byte>? = null

        fun flush() {
            buffer?.let { b ->
                val bytes = b.toByteArray()
                result += if (expected in 1..bytes.size) bytes.copyOf(expected) else bytes
            }
            buffer = null
            expected = -1
        }

        for (raw in lines) {
            val line = raw.replace(" ", "").uppercase()
            when {
                line.matches(LENGTH_LINE) -> {
                    flush()
                    expected = line.toInt(16)
                    buffer = mutableListOf()
                }
                FRAME_LINE.matches(line) -> {
                    val m = FRAME_LINE.find(line)!!
                    val data = m.groupValues[2]
                    if (buffer == null) buffer = mutableListOf()
                    if (data.length % 2 == 0) buffer!!.addAll(data.hexToBytes().toList())
                    if (expected > 0 && buffer!!.size >= expected) flush()
                }
                line.isNotEmpty() && line.length % 2 == 0 && line.all { it.isDigit() || it in 'A'..'F' } -> {
                    flush()
                    result += line.hexToBytes()
                }
            }
        }
        flush()
        return result
    }
}

/**
 * Sarlavhali (ATH1, ATCAF1) CAN javoblaridan ISO-TP xabarlarini yig'adi.
 * Qator formati (ATS0, 11-bit): "7E8064100BE3FA813" -> sarlavha "7E8", PCI "06", ma'lumot.
 * Bloklarni (ABS, SRS...) o'qishda ishlatiladi.
 */
object IsoTpAssembler {

    data class Message(val header: String, val data: ByteArray)

    fun assemble(lines: List<String>, headerLength: Int = 3): List<Message> {
        val out = mutableListOf<Message>()
        val pending = mutableMapOf<String, Pair<Int, MutableList<Byte>>>()
        for (raw in lines) {
            val line = raw.replace(" ", "").uppercase()
            if (line.length < headerLength + 2 || (line.length - headerLength) % 2 != 0) continue
            if (!line.all { it.isDigit() || it in 'A'..'F' }) continue
            val header = line.substring(0, headerLength)
            val bytes = line.substring(headerLength).hexToBytes()
            val pci = bytes.u(0)
            when (pci shr 4) {
                0x0 -> { // single frame
                    val len = pci and 0x0F
                    if (len in 1..bytes.size - 1) out += Message(header, bytes.copyOfRange(1, 1 + len))
                }
                0x1 -> { // first frame
                    if (bytes.size < 2) continue
                    val len = ((pci and 0x0F) shl 8) or bytes.u(1)
                    pending[header] = len to bytes.copyOfRange(2, bytes.size).toMutableList()
                }
                0x2 -> { // consecutive frame
                    val p = pending[header] ?: continue
                    p.second.addAll(bytes.copyOfRange(1, bytes.size).toList())
                    if (p.second.size >= p.first) {
                        out += Message(header, p.second.take(p.first).toByteArray())
                        pending.remove(header)
                    }
                }
                // 0x3 = flow control — e'tiborsiz
            }
        }
        // to'liq kelmagan xabarlar ham qaytariladi (qisman ma'lumot ham foydali)
        pending.forEach { (h, p) -> out += Message(h, p.second.toByteArray()) }
        return out
    }

    /** CAF0 rejimidagi xom kadrlar (masalan GMLAN UUDT): sarlavha + 8 bayt. */
    fun rawFrames(lines: List<String>, headerLength: Int = 3): List<Message> =
        lines.mapNotNull { raw ->
            val line = raw.replace(" ", "").uppercase()
            if (line.length <= headerLength || (line.length - headerLength) % 2 != 0) return@mapNotNull null
            if (!line.all { it.isDigit() || it in 'A'..'F' }) return@mapNotNull null
            Message(line.substring(0, headerLength), line.substring(headerLength).hexToBytes())
        }
}
