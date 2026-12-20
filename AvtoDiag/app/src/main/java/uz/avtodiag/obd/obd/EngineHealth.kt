package uz.avtodiag.obd.obd

import uz.avtodiag.obd.R
import kotlin.math.abs

/**
 * Forsunka, drossel zaslonkasi, havo so'rilishi va O2 datchigi holatini bilvosita baholash.
 * OBD forsunkaning tiqilganini to'g'ridan-to'g'ri o'lchay olmaydi — xulosa yoqilg'i korreksiyasi,
 * havo sarfi va salt yurish barqarorligidan chiqariladi.
 *
 * @param idle salt yurishdagi o'lchovlar (PID → qiymat)
 * @param high ~2500 ayl/min dagi o'lchovlar (ixtiyoriy)
 */
object EngineHealth {
    private const val LEAN = 10.0
    private const val RICH = -10.0

    private fun trim(samples: List<Map<Int, Float>>): Double? {
        val s = samples.mapNotNull { it[0x06] }
        val l = samples.mapNotNull { it[0x07] }
        if (s.isEmpty() && l.isEmpty()) return null
        return (s.average().takeIf { !it.isNaN() } ?: 0.0) + (l.average().takeIf { !it.isNaN() } ?: 0.0)
    }

    fun analyze(idle: List<Map<Int, Float>>, high: List<Map<Int, Float>>?, displacementL: Double, dtcs: List<Dtc>): List<Finding> {
        val f = mutableListOf<Finding>()
        val avg = EngineNorms.average(idle)
        val running = (avg[0x0C] ?: 0f) > 400f
        if (!running) return listOf(Finding(Severity.INFO, R.string.eh_not_running))
        val coolant = avg[0x05]
        if (coolant != null && coolant < 75f) f += Finding(Severity.INFO, R.string.eh_not_warm, listOf("%.0f".format(coolant)))

        // 1) Yoqilg'i korreksiyasi (STFT + LTFT)
        val ti = trim(idle)
        val th = high?.let { trim(it) }
        fun p(v: Double) = "%+.1f".format(v)
        when {
            ti == null -> f += Finding(Severity.INFO, R.string.eh_no_trims)
            ti > LEAN && th != null && th > LEAN -> f += Finding(Severity.WARNING, R.string.eh_lean_both, listOf(p(ti), p(th)))
            ti > LEAN && th != null && th < ti - 7 -> f += Finding(Severity.WARNING, R.string.eh_vacuum_leak, listOf(p(ti), p(th)))
            ti > LEAN -> f += Finding(Severity.WARNING, R.string.eh_lean_idle, listOf(p(ti)))
            th != null && th > LEAN -> f += Finding(Severity.WARNING, R.string.eh_lean_load, listOf(p(th)))
            ti < RICH || (th != null && th < RICH) -> f += Finding(Severity.WARNING, R.string.eh_rich, listOf(p(minOf(ti, th ?: ti))))
            else -> f += Finding(Severity.OK, R.string.eh_trims_ok, listOf(p(ti)))
        }

        // 2) Havo sarfi datchigi (MAF) salt yurishda
        avg[0x10]?.let { maf ->
            val l = displacementL.coerceIn(0.6, 6.0)
            when {
                maf < 1.6 * l -> f += Finding(Severity.WARNING, R.string.eh_maf_low, listOf("%.2f".format(maf), "%.1f".format(1.6 * l)))
                maf > 3.5 * l -> f += Finding(Severity.INFO, R.string.eh_maf_high, listOf("%.2f".format(maf)))
                else -> Unit
            }
        }

        // 3) Salt yurish barqarorligi va drossel zaslonkasi
        val rpms = idle.mapNotNull { it[0x0C] }
        if (rpms.size >= 4) {
            val sd = EngineNorms.stdDev(rpms)
            val mean = rpms.average()
            when {
                sd > 40f -> f += Finding(Severity.WARNING, R.string.eh_idle_unstable, listOf("%.0f".format(mean), "%.0f".format(sd)))
                (coolant ?: 90f) >= 75f && mean < 650 -> f += Finding(Severity.WARNING, R.string.eh_idle_low, listOf("%.0f".format(mean)))
                (coolant ?: 90f) >= 75f && mean > 1000 -> f += Finding(Severity.WARNING, R.string.eh_idle_high, listOf("%.0f".format(mean)))
                else -> f += Finding(Severity.OK, R.string.eh_idle_ok, listOf("%.0f".format(mean), "%.0f".format(sd)))
            }
        }

        // 4) Old kislorod datchigi (O2) — kamida 0.45 V atrofida o'zgarib turishi kerak
        val o2 = idle.mapNotNull { it[0x14] } + (high?.mapNotNull { it[0x14] } ?: emptyList())
        if (o2.size >= 6 && (coolant ?: 90f) >= 75f) {
            val crossings = o2.zipWithNext().count { (a, b) -> (a - 0.45f) * (b - 0.45f) < 0 }
            if (o2.max() < 0.6f || o2.min() > 0.3f || crossings == 0) {
                f += Finding(Severity.WARNING, R.string.eh_o2_lazy, listOf("%.2f".format(o2.min()), "%.2f".format(o2.max())))
            } else {
                f += Finding(Severity.OK, R.string.eh_o2_ok)
            }
        }

        // 5) Xato kodlari: alanga uzilishi va forsunka zanjiri
        val codes = dtcs.map { it.baseCode }.toSet()
        val misfire = codes.filter { it.matches(Regex("P030[0-8]")) }
        if (misfire.isNotEmpty()) f += Finding(Severity.HIGH, R.string.eh_misfire, listOf(misfire.joinToString()))
        val injector = codes.filter { it.matches(Regex("P020[1-8]")) }
        if (injector.isNotEmpty()) f += Finding(Severity.HIGH, R.string.eh_injector_circuit, listOf(injector.joinToString()))

        if (high == null) f += Finding(Severity.INFO, R.string.eh_do_2500)
        return f.sortedByDescending { it.severity.ordinal }
    }

    /** 2500 ayl/min sinovi uchun o'lchov to'g'ri rejimdami. */
    fun isHighRpmSample(s: Map<Int, Float>): Boolean = (s[0x0C] ?: 0f) in 2_100f..2_900f && abs(s[0x0D] ?: 0f) < 1f
}
