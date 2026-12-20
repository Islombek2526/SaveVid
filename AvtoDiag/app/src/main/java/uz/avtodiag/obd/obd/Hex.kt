package uz.avtodiag.obd.obd

fun String.hexToBytes(): ByteArray {
    val s = replace(" ", "")
    require(s.length % 2 == 0) { "Odd hex length: $this" }
    return ByteArray(s.length / 2) { i -> s.substring(i * 2, i * 2 + 2).toInt(16).toByte() }
}

fun ByteArray.toHex(separator: String = " "): String =
    joinToString(separator) { "%02X".format(it.toInt() and 0xFF) }

fun ByteArray.u(i: Int): Int = this[i].toInt() and 0xFF
