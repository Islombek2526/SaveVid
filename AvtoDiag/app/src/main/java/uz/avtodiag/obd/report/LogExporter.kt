package uz.avtodiag.obd.report

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Adapter jurnalini faylga yozadi — real mashinadagi muammoni ishlab chiquvchiga yuborish uchun.
 * Fayl matni texnik (inglizcha sarlavhalar), tildan qat'i nazar bir xil.
 */
object LogExporter {
    private const val DIR = "logs"
    private const val KEEP_FILES = 5

    /** Sof funksiya: sarlavha (kalit: qiymat) + bo'sh qator + jurnal qatorlari. */
    fun buildText(header: List<Pair<String, String>>, lines: List<String>): String = buildString {
        header.forEach { (k, v) -> append(k).append(": ").append(v).append('\n') }
        append("Lines: ").append(lines.size).append('\n')
        append('\n')
        lines.forEach { append(it).append('\n') }
    }

    fun fileName(now: Long): String =
        "avtodiag-log-" + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date(now)) + ".txt"

    /** cache/logs ichiga yozadi; eski fayllardan oxirgi [KEEP_FILES] tasi qoladi. */
    fun write(context: Context, text: String, now: Long = System.currentTimeMillis()): File {
        val dir = File(context.cacheDir, DIR).apply { mkdirs() }
        dir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(KEEP_FILES - 1)?.forEach { it.delete() }
        return File(dir, fileName(now)).apply { writeText(text, Charsets.UTF_8) }
    }
}
