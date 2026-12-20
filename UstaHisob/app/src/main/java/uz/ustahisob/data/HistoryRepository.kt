package uz.ustahisob.data

import uz.ustahisob.calc.CalcResult
import uz.ustahisob.calc.Fmt

class HistoryRepository(private val dao: SavedCalculationDao) {
    val all = dao.observeAll()

    suspend fun save(type: String, result: CalcResult) {
        dao.insert(SavedCalculation(type = type, title = result.title, summary = summaryOf(result), total = result.total))
    }

    suspend fun delete(item: SavedCalculation) = dao.delete(item)

    companion object {
        fun summaryOf(r: CalcResult): String = buildString {
            r.info.forEach { appendLine("${it.label}: ${Fmt.num(it.value)} ${it.unit}") }
            r.materials.forEach { m ->
                append("${m.name}: ${Fmt.num(m.purchase)} ${m.unit}")
                if (m.unitPrice > 0) append(" — ${Fmt.som(m.totalPrice)}")
                appendLine()
            }
            if (r.total > 0) append("Jami: ${Fmt.som(r.total)}")
        }.trim()
    }
}
