package uz.avtodiag.obd.obd

import uz.avtodiag.obd.R

/**
 * Mode 06 (SAE J1979, CAN) — bortdagi monitor sinovlari natijalari.
 * Javob: 46, keyin har bir sinov uchun 9 bayt: [OBDMID, TID, UASID, qiymat(2), min(2), max(2)].
 */
data class Mode06Record(val mid: Int, val tid: Int, val uasid: Int, val value: Int, val min: Int, val max: Int)

object Mode06 {
    /** Troit: A1 — umumiy, A2 — 1-silindr ... AD — 12-silindr. */
    const val MISFIRE_GENERAL = 0xA1
    const val MISFIRE_CYL1 = 0xA2
    const val MISFIRE_LAST = 0xAD

    /** Standart TID'lar: so'nggi 10 safar bo'yicha o'rtacha (EWMA) va oxirgi/joriy safar. */
    const val TID_AVERAGE = 0x0B
    const val TID_LAST_CYCLE = 0x0C

    /** "46 A0 AA BB CC DD" — [base]+1 ... [base]+32 oralig'ida qo'llab-quvvatlanadigan OBDMID'lar. */
    fun parseSupported(base: Int, messages: List<ByteArray>): Set<Int> =
        messages.filter { it.size >= 6 && it.u(0) == 0x46 && it.u(1) == base }
            .flatMap { m ->
                (0 until 32).filter { bit -> (m.u(2 + bit / 8) shr (7 - bit % 8)) and 1 == 1 }.map { base + 1 + it }
            }
            .toSet()

    /** Sinov yozuvlari (qo'llab-quvvatlash bitmaskalari bundan mustasno). */
    fun parseRecords(messages: List<ByteArray>): List<Mode06Record> =
        messages.filter { it.isNotEmpty() && it.u(0) == 0x46 }.flatMap { m ->
            val out = mutableListOf<Mode06Record>()
            var i = 1
            while (i + 9 <= m.size) {
                val mid = m.u(i)
                if (mid % 0x20 != 0) { // 00, 20, 40 ... — bitmaska, sinov emas
                    out += Mode06Record(
                        mid = mid,
                        tid = m.u(i + 1),
                        uasid = m.u(i + 2),
                        value = (m.u(i + 3) shl 8) or m.u(i + 4),
                        min = (m.u(i + 5) shl 8) or m.u(i + 6),
                        max = (m.u(i + 7) shl 8) or m.u(i + 8),
                    )
                }
                i += 9
            }
            out
        }

    /** Yozuvlardan troit hisoblagichlari: A1 — jami, A2... — silindrlar. */
    fun misfire(records: List<Mode06Record>): MisfireResult {
        fun counts(mid: Int, label: Int): CylinderMisfire? {
            val rs = records.filter { it.mid == mid }
            if (rs.isEmpty()) return null
            return CylinderMisfire(
                cylinder = label,
                lastCycle = rs.firstOrNull { it.tid == TID_LAST_CYCLE }?.value,
                average = rs.firstOrNull { it.tid == TID_AVERAGE }?.value,
            ).takeIf { it.lastCycle != null || it.average != null }
        }
        val cylinders = (MISFIRE_CYL1..MISFIRE_LAST).mapNotNull { counts(it, it - MISFIRE_CYL1 + 1) }
        val total = counts(MISFIRE_GENERAL, 0)
        val status = if (cylinders.isEmpty()) MisfireResult.Status.NOT_SUPPORTED else MisfireResult.Status.OK
        return MisfireResult(status, cylinders, total)
    }
}

/** Bitta silindr (0 — jami): oxirgi/joriy safardagi va so'nggi 10 safar o'rtachasidagi troitlar soni. */
data class CylinderMisfire(val cylinder: Int, val lastCycle: Int?, val average: Int?) {
    val worst: Int get() = maxOf(lastCycle ?: 0, average ?: 0)
}

data class MisfireResult(
    val status: Status,
    val cylinders: List<CylinderMisfire> = emptyList(),
    val total: CylinderMisfire? = null,
) {
    enum class Status {
        OK,

        /** Mode 06 bu yerda faqat CAN uchun o'qiladi (K-line'da format ishlab chiqaruvchiga bog'liq). */
        NOT_CAN,

        /** Blok silindrlar bo'yicha troit hisoblagichini bermaydi. */
        NOT_SUPPORTED,

        /** Javob kelmadi (aloqa, vaqt tugashi). */
        NO_ANSWER,
    }
}

/**
 * Xulosa: ilova chegara raqamlarini o'ylab topmaydi — faqat silindrlarni bir-biri bilan solishtiradi.
 */
object MisfireAnalyzer {
    enum class Verdict { CLEAN, ONE_CYLINDER, SEVERAL }

    data class Report(val verdict: Verdict, val worstCylinder: Int?)

    fun analyze(r: MisfireResult): Report? {
        if (r.status != MisfireResult.Status.OK) return null
        val active = r.cylinders.filter { it.worst > 0 }.sortedByDescending { it.worst }
        if (active.isEmpty()) return Report(Verdict.CLEAN, null)
        val top = active[0]
        val second = active.getOrNull(1)?.worst ?: 0
        // Bitta silindr boshqalaridan kamida 2 baravar ko'p — sabab shu silindrning o'zida bo'lishi ehtimoli katta
        return if (second == 0 || top.worst >= 2 * second) Report(Verdict.ONE_CYLINDER, top.cylinder)
        else Report(Verdict.SEVERAL, null)
    }

    /** Ekran va PDF uchun xulosa qatorlari. */
    fun findings(r: MisfireResult): List<Finding> = when (r.status) {
        MisfireResult.Status.NOT_CAN -> listOf(Finding(Severity.INFO, R.string.mf_not_can))
        MisfireResult.Status.NOT_SUPPORTED -> listOf(Finding(Severity.INFO, R.string.mf_not_supported))
        MisfireResult.Status.NO_ANSWER -> listOf(Finding(Severity.INFO, R.string.mf_no_answer))
        MisfireResult.Status.OK -> {
            val rep = analyze(r)
            listOfNotNull(
                when (rep?.verdict) {
                    Verdict.CLEAN -> Finding(Severity.OK, R.string.mf_clean)
                    Verdict.ONE_CYLINDER -> Finding(Severity.WARNING, R.string.mf_one, listOf(rep.worstCylinder ?: 0))
                    Verdict.SEVERAL -> Finding(Severity.WARNING, R.string.mf_several)
                    null -> null
                },
            )
        }
    }
}
