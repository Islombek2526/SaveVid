package uz.avtodiag.obd.obd

import androidx.annotation.StringRes
import uz.avtodiag.obd.R
import kotlin.math.sqrt

/** Me'yor qaysi sharoitda tekshiriladi. */
enum class NormCondition(@StringRes val labelRes: Int) {
    /** Har doim. */
    ANY(R.string.norm_cond_any),
    /** Dvigatel ishlab turganda. */
    RUNNING(R.string.norm_cond_running),
    /** Dvigatel qizigan (sovutish suyuqligi ≥ 75 °C). */
    WARM(R.string.norm_cond_warm),
    /** Qizigan dvigatel, salt yurish (joyida turibdi, pedal bosilmagan). */
    WARM_IDLE(R.string.norm_cond_warm_idle),
}

/** Bitta ko'rsatkichning me'yoriy oralig'i. [informative] — bitta qiymatga qarab baho berilmaydi (masalan, O2 datchigi). */
data class Norm(
    val pid: Int,
    val min: Float,
    val max: Float,
    val condition: NormCondition,
    val informative: Boolean = false,
    @StringRes val hintRes: Int? = null,
)

/** Me'yor oralig'i matni, masalan "0.5–1.0". Tor oraliqlarda kamida bitta kasr xonasi ko'rsatiladi. */
fun Norm.rangeText(decimals: Int): String {
    val d = maxOf(decimals, if (max - min < 3f) 1 else 0)
    return "%.${d}f–%.${d}f".format(min, max)
}

enum class NormStatus { OK, LOW, HIGH, NOT_APPLICABLE, INFO }

data class NormResult(val pid: Int, val value: Float, val norm: Norm, val status: NormStatus)

/** Hozirgi ish rejimi — me'yorni qo'llash mumkinmi. */
data class EngineContext(val rpm: Float?, val speed: Float?, val coolant: Float?) {
    val running get() = (rpm ?: 0f) > 400f
    val warm get() = coolant == null || coolant >= 75f
    val idle get() = running && (speed ?: 0f) < 1f && (rpm ?: 0f) < 1_300f

    fun meets(c: NormCondition) = when (c) {
        NormCondition.ANY -> true
        NormCondition.RUNNING -> running
        NormCondition.WARM -> running && warm
        NormCondition.WARM_IDLE -> warm && idle
    }

    companion object {
        fun of(values: Map<Int, Float>) = EngineContext(values[0x0C], values[0x0D], values[0x05])
    }
}

/**
 * Benzinli dvigatellar uchun umumiy me'yorlar. Havo sarfi (MAF) dvigatel hajmiga qarab hisoblanadi,
 * shuning uchun tanlangan avtomobil modeliga moslashadi. Bu zavod hujjatidagi aniq qiymatlar emas —
 * xizmat ko'rsatishda keng qo'llaniladigan oraliqlar.
 */
object EngineNorms {
    fun forEngine(displacementL: Double): List<Norm> {
        val l = displacementL.toFloat().coerceIn(0.6f, 6f)
        return listOf(
            Norm(0x05, 80f, 105f, NormCondition.RUNNING, hintRes = R.string.norm_hint_coolant),
            Norm(0x0C, 650f, 950f, NormCondition.WARM_IDLE, hintRes = R.string.norm_hint_idle_rpm),
            Norm(0x06, -10f, 10f, NormCondition.WARM, hintRes = R.string.norm_hint_trim),
            Norm(0x07, -10f, 10f, NormCondition.WARM, hintRes = R.string.norm_hint_trim),
            Norm(0x0B, 20f, 45f, NormCondition.WARM_IDLE, hintRes = R.string.norm_hint_map),
            Norm(0x10, 1.6f * l, 3.5f * l, NormCondition.WARM_IDLE, hintRes = R.string.norm_hint_maf),
            Norm(0x04, 15f, 40f, NormCondition.WARM_IDLE),
            Norm(0x0E, 0f, 20f, NormCondition.WARM_IDLE),
            Norm(0x42, 13.4f, 14.8f, NormCondition.RUNNING, hintRes = R.string.norm_hint_voltage),
            Norm(0x44, 0.97f, 1.03f, NormCondition.WARM_IDLE),
            Norm(0x14, 0.1f, 0.9f, NormCondition.WARM, informative = true, hintRes = R.string.norm_hint_o2_front),
            Norm(0x15, 0.45f, 0.85f, NormCondition.WARM, informative = true, hintRes = R.string.norm_hint_o2_rear),
            Norm(0x5C, 80f, 120f, NormCondition.WARM),
            Norm(0x33, 85f, 105f, NormCondition.ANY),
        )
    }

    fun evaluate(norm: Norm, value: Float, ctx: EngineContext): NormStatus = when {
        // Sovutish suyuqligi: qizimoqda bo'lsa — nosozlik emas
        norm.pid == 0x05 && value < norm.min -> NormStatus.NOT_APPLICABLE // hali qizimoqda
        !ctx.meets(norm.condition) -> NormStatus.NOT_APPLICABLE
        norm.informative -> NormStatus.INFO
        value < norm.min -> NormStatus.LOW
        value > norm.max -> NormStatus.HIGH
        else -> NormStatus.OK
    }

    /** Ko'p o'lchov o'rtachasi bo'yicha baholash. */
    fun evaluateSamples(norms: List<Norm>, samples: List<Map<Int, Float>>): List<NormResult> {
        if (samples.isEmpty()) return emptyList()
        val ctx = EngineContext.of(average(samples))
        return norms.mapNotNull { n ->
            val v = samples.mapNotNull { it[n.pid] }.takeIf { it.isNotEmpty() }?.average()?.toFloat() ?: return@mapNotNull null
            NormResult(n.pid, v, n, evaluate(n, v, ctx))
        }
    }

    fun average(samples: List<Map<Int, Float>>): Map<Int, Float> =
        samples.flatMap { it.keys }.toSet().associateWith { k -> samples.mapNotNull { it[k] }.average().toFloat() }

    fun stdDev(values: List<Float>): Float {
        if (values.size < 2) return 0f
        val m = values.average()
        return sqrt(values.sumOf { (it - m) * (it - m) } / (values.size - 1)).toFloat()
    }
}
