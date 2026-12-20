package uz.avtodiag.obd

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.avtodiag.obd.report.LogExporter

class LogExporterTest {
    @Test fun textHasHeaderThenLines() {
        val text = LogExporter.buildText(
            listOf("App" to "uz.avtodiag.obd 1.1.0 (2)", "Adapter" to "ELM327 v1.5"),
            listOf("10:00:00.000 > ATZ", "10:00:01.000 < ELM327 v1.5"),
        )
        assertEquals(
            "App: uz.avtodiag.obd 1.1.0 (2)\nAdapter: ELM327 v1.5\nLines: 2\n\n10:00:00.000 > ATZ\n10:00:01.000 < ELM327 v1.5\n",
            text,
        )
    }

    @Test fun fileNameIsSortableAndSafe() {
        val name = LogExporter.fileName(0L)
        assertTrue(name, name.matches(Regex("avtodiag-log-\\d{8}-\\d{6}\\.txt")))
    }
}
