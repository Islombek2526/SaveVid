package uz.avtodiag.obd

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.avtodiag.obd.care.data.ExportService
import uz.avtodiag.obd.care.data.Sheet
import uz.avtodiag.obd.care.data.XCell
import uz.avtodiag.obd.care.data.XlsxWriter
import uz.avtodiag.obd.care.logic.DateRange
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import java.util.zip.ZipInputStream

class ExportTest {
    private fun sample(): List<Sheet> {
        val a = Sheet("Xulosa").apply {
            widths(30.0, 15.0)
            row(XCell.Bold("Oʻzbekcha: gʻildirak & <moy> \"test\""))
            row(XCell.Text("Итого"), XCell.Num(1_250_000.0))
            row(XCell.Text("1 km narxi"), XCell.Dec(612.75))
            row()
            row(XCell.Text("Sana"), XCell.Date(LocalDate.of(2026, 12, 19)))
        }
        val b = Sheet("Yoqilg'i [1/2]: juda uzun varaq nomi bu yerda").apply {
            freeze = true
            row(*(0 until 30).map { XCell.Bold("C$it") }.toTypedArray())
            row(XCell.Empty, XCell.Text(""), XCell.Num(3.0), XCell.Text("tab\there\u0001"))
        }
        return listOf(a, b)
    }

    @Test
    fun xlsxHasAllParts() {
        val out = ByteArrayOutputStream()
        XlsxWriter.write(out, sample())
        val names = mutableMapOf<String, String>()
        ZipInputStream(out.toByteArray().inputStream()).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                names[e.name] = z.readBytes().toString(Charsets.UTF_8)
            }
        }
        listOf(
            "[Content_Types].xml", "_rels/.rels", "xl/workbook.xml", "xl/_rels/workbook.xml.rels", "xl/styles.xml",
            "xl/worksheets/sheet1.xml", "xl/worksheets/sheet2.xml",
        ).forEach { assertTrue("missing $it", it in names) }
        val s1 = names.getValue("xl/worksheets/sheet1.xml")
        assertTrue(s1.contains("&amp; &lt;moy&gt; &quot;test&quot;"))
        assertTrue(s1.contains("<v>1250000</v>"))
        assertTrue(s1.contains("<v>612.75</v>"))
        // 2026-12-19 → Excel seriya raqami 46375
        assertTrue(s1.contains("<v>46375</v>"))
        val s2 = names.getValue("xl/worksheets/sheet2.xml")
        assertTrue(s2.contains("r=\"AD1\"")) // 30-ustun
        assertTrue(s2.contains("state=\"frozen\""))
        assertTrue(!s2.contains("\u0001"))
        val wb = names.getValue("xl/workbook.xml")
        // varaq nomida [ ] : / bo'lmasligi va 31 belgidan oshmasligi kerak
        val name2 = Regex("<sheet name=\"([^\"]*)\" sheetId=\"2\"").find(wb)!!.groupValues[1]
        assertTrue(name2.length <= 31)
        assertTrue(name2.none { it in "[]:*?/\\" })

        // Python (openpyxl) bilan tekshirish uchun faylni build papkasiga yozamiz
        File("build/test-exports").mkdirs()
        File("build/test-exports/sample.xlsx").writeBytes(out.toByteArray())
    }

    @Test
    fun fileNames() {
        assertEquals("AvtoDiag_Chevrolet_Spark_2026-12", ExportService.baseName("Chevrolet Spark", DateRange.month(YearMonth.of(2026, 12))))
        assertEquals("AvtoDiag_Spark_2026", ExportService.baseName("Spark", DateRange.year(2026)))
        assertEquals("AvtoDiag_all_all", ExportService.baseName("  /// ", DateRange.ALL))
        assertEquals(
            "AvtoDiag_Cobalt_20260701_20261219",
            ExportService.baseName("Cobalt", DateRange(LocalDate.of(2026, 7, 1), LocalDate.of(2026, 12, 19))),
        )
        assertEquals("AvtoDiag_Barcha_avtomobillar_all", ExportService.baseName("Barcha avtomobillar", DateRange.ALL))
    }
}
