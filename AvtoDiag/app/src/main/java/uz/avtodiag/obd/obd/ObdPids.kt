package uz.avtodiag.obd.obd

import androidx.annotation.StringRes
import uz.avtodiag.obd.R

/**
 * SAE J1979 Mode 01 PID ta'rifi.
 * @param bytes javobdagi ma'lumot baytlari soni (A, B, C, D)
 * @param formula A..D baytlaridan qiymat hisoblash
 */
data class PidDef(
    val pid: Int,
    @StringRes val nameRes: Int,
    val unit: String,
    val bytes: Int,
    val min: Float,
    val max: Float,
    val decimals: Int = 0,
    val formula: (IntArray) -> Float,
) {
    val hex: String get() = "%02X".format(pid)
}

object ObdPids {
    val ALL: List<PidDef> = listOf(
        PidDef(0x04, R.string.pid_engine_load, "%", 1, 0f, 100f) { it[0] * 100f / 255f },
        PidDef(0x05, R.string.pid_coolant_temp, "°C", 1, -40f, 215f) { it[0] - 40f },
        PidDef(0x06, R.string.pid_stft_b1, "%", 1, -100f, 99.2f, 1) { (it[0] - 128) * 100f / 128f },
        PidDef(0x07, R.string.pid_ltft_b1, "%", 1, -100f, 99.2f, 1) { (it[0] - 128) * 100f / 128f },
        PidDef(0x0A, R.string.pid_fuel_pressure, "kPa", 1, 0f, 765f) { it[0] * 3f },
        PidDef(0x0B, R.string.pid_map, "kPa", 1, 0f, 255f) { it[0].toFloat() },
        PidDef(0x0C, R.string.pid_rpm, "rpm", 2, 0f, 8000f) { (it[0] * 256 + it[1]) / 4f },
        PidDef(0x0D, R.string.pid_speed, "km/h", 1, 0f, 255f) { it[0].toFloat() },
        PidDef(0x0E, R.string.pid_timing_advance, "°", 1, -64f, 63.5f, 1) { it[0] / 2f - 64f },
        PidDef(0x0F, R.string.pid_intake_temp, "°C", 1, -40f, 215f) { it[0] - 40f },
        PidDef(0x10, R.string.pid_maf, "g/s", 2, 0f, 655f, 2) { (it[0] * 256 + it[1]) / 100f },
        PidDef(0x11, R.string.pid_throttle, "%", 1, 0f, 100f, 1) { it[0] * 100f / 255f },
        PidDef(0x14, R.string.pid_o2_b1s1, "V", 2, 0f, 1.275f, 3) { it[0] / 200f },
        PidDef(0x15, R.string.pid_o2_b1s2, "V", 2, 0f, 1.275f, 3) { it[0] / 200f },
        PidDef(0x1F, R.string.pid_run_time, "s", 2, 0f, 65535f) { (it[0] * 256 + it[1]).toFloat() },
        PidDef(0x21, R.string.pid_distance_mil, "km", 2, 0f, 65535f) { (it[0] * 256 + it[1]).toFloat() },
        PidDef(0x2F, R.string.pid_fuel_level, "%", 1, 0f, 100f) { it[0] * 100f / 255f },
        PidDef(0x31, R.string.pid_distance_cleared, "km", 2, 0f, 65535f) { (it[0] * 256 + it[1]).toFloat() },
        PidDef(0x33, R.string.pid_baro, "kPa", 1, 0f, 255f) { it[0].toFloat() },
        PidDef(0x42, R.string.pid_module_voltage, "V", 2, 0f, 20f, 2) { (it[0] * 256 + it[1]) / 1000f },
        PidDef(0x43, R.string.pid_abs_load, "%", 2, 0f, 400f) { (it[0] * 256 + it[1]) * 100f / 255f },
        PidDef(0x44, R.string.pid_lambda, "λ", 2, 0f, 2f, 3) { (it[0] * 256 + it[1]) * 2f / 65536f },
        PidDef(0x45, R.string.pid_rel_throttle, "%", 1, 0f, 100f, 1) { it[0] * 100f / 255f },
        PidDef(0x46, R.string.pid_ambient_temp, "°C", 1, -40f, 215f) { it[0] - 40f },
        PidDef(0x49, R.string.pid_pedal_d, "%", 1, 0f, 100f, 1) { it[0] * 100f / 255f },
        PidDef(0x5C, R.string.pid_oil_temp, "°C", 1, -40f, 210f) { it[0] - 40f },
        PidDef(0x5E, R.string.pid_fuel_rate, "L/h", 2, 0f, 3277f, 2) { (it[0] * 256 + it[1]) / 20f },
    )

    val BY_PID: Map<Int, PidDef> = ALL.associateBy { it.pid }

    /** Standart ko'rsatiladigan PID'lar (qo'llab-quvvatlansa). */
    val DEFAULT_LIVE = listOf(0x0C, 0x0D, 0x05, 0x04, 0x11, 0x0F, 0x0B, 0x10, 0x42, 0x2F, 0x06, 0x07, 0x0E, 0x5C)

    /** Freeze frame uchun o'qiladigan PID'lar. */
    val FREEZE_FRAME = listOf(0x04, 0x05, 0x06, 0x07, 0x0B, 0x0C, 0x0D, 0x0E, 0x0F, 0x10, 0x11)

    fun decode(def: PidDef, msg: ByteArray, offset: Int): Float? {
        // O2 sensor PID'larida 2-bayt (STFT) ixtiyoriy
        val need = if (def.pid == 0x14 || def.pid == 0x15) 1 else def.bytes
        if (msg.size < offset + need) return null
        val args = IntArray(4) { i -> if (offset + i < msg.size) msg.u(offset + i) else 0 }
        return def.formula(args)
    }

    /**
     * 0100/0120/... javobidan qo'llab-quvvatlanadigan PID'lar.
     * @param base 0x00, 0x20, 0x40...
     */
    fun parseSupported(base: Int, data: ByteArray, offset: Int): Set<Int> {
        val out = mutableSetOf<Int>()
        for (byteIdx in 0 until 4) {
            if (offset + byteIdx >= data.size) break
            val b = data.u(offset + byteIdx)
            for (bit in 0 until 8) {
                if (b and (0x80 shr bit) != 0) out += base + byteIdx * 8 + bit + 1
            }
        }
        return out
    }
}
