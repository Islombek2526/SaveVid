package uz.avtodiag.obd.care.data

import android.content.ContentValues
import android.content.Context
import android.content.res.Resources
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.TextPaint
import android.text.TextUtils
import androidx.annotation.RequiresApi
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import uz.avtodiag.obd.R
import uz.avtodiag.obd.care.logic.DateRange
import uz.avtodiag.obd.care.logic.Dates
import uz.avtodiag.obd.care.logic.ExpenseKpis
import uz.avtodiag.obd.care.logic.ExpenseSource
import uz.avtodiag.obd.care.logic.Money
import uz.avtodiag.obd.care.logic.Num
import uz.avtodiag.obd.care.logic.UnifiedExpense
import uz.avtodiag.obd.care.model.CarFuel
import uz.avtodiag.obd.care.model.ExpenseCategory
import uz.avtodiag.obd.care.model.PaymentMethod
import uz.avtodiag.obd.care.model.ServiceType
import uz.avtodiag.obd.care.model.UnifiedCategory
import uz.avtodiag.obd.data.db.ExpenseDao
import uz.avtodiag.obd.data.db.FuelDao
import uz.avtodiag.obd.data.db.ServiceDao
import java.io.File
import java.io.OutputStream
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** Hisobot uchun tayyor ma'lumot (ekrandagi filtrlar bo'yicha). */
data class ReportData(
    val scopeTitle: String,
    val range: DateRange,
    val periodText: String,
    val items: List<UnifiedExpense>,
    val kpis: ExpenseKpis,
    val categories: List<Pair<UnifiedCategory, Long>>,
    /** Grafik ustunlari: yorliq (oy yoki yil) → summa; bo'sh oylar ham bor (0). */
    val chart: List<Pair<String, Long>>,
    val chartYearly: Boolean,
    val carNames: Map<Long, String>,
    val multiCar: Boolean,
)

/**
 * PDF (A4) va Excel (.xlsx, 4 varaq) eksporti. Matnlar ilova tilida ([res] — tanlangan til resurslari).
 * Fayllar cache/exports/ ichida yaratiladi: ulashish FileProvider orqali, saqlash — "Yuklanmalar"ga.
 */
@Singleton
class ExportService @Inject constructor(
    @ApplicationContext private val context: Context,
    private val fuelDao: FuelDao,
    private val serviceDao: ServiceDao,
    private val expenseDao: ExpenseDao,
) {
    /** cache/exports/ — bir kundan eski fayllar o'chiriladi (ulashilgan nusxalar keraksiz yig'ilmasin). */
    /** Ulashish uchun vaqtinchalik papka; 24 soatdan eski fayllar o'chiriladi. */
    fun exportDir() = File(context.cacheDir, "exports").apply {
        mkdirs()
        val old = System.currentTimeMillis() - 24 * 3600_000L
        listFiles()?.filter { it.lastModified() < old }?.forEach { it.delete() }
    }

    // ---------------------------------------------------------------- PDF

    suspend fun pdf(data: ReportData, res: Resources, locale: Locale): File = withContext(Dispatchers.Default) {
        val file = File(exportDir(), baseName(data.scopeTitle, data.range) + ".pdf")
        PdfWriter(res, locale, data).write(file)
        file
    }

    private class PdfWriter(private val res: Resources, private val locale: Locale, private val d: ReportData) {
        val pageW = 595
        val pageH = 842
        val margin = 36f
        val rowH = 16f
        val cur: String = res.getString(R.string.currency)

        val title = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 18f; typeface = Typeface.DEFAULT_BOLD; color = 0xFF191C20.toInt() }
        val h2 = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 12.5f; typeface = Typeface.DEFAULT_BOLD; color = 0xFF191C20.toInt() }
        val body = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 10f; color = 0xFF191C20.toInt() }
        val small = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 9f; color = 0xFF191C20.toInt() }
        val muted = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 8f; color = 0xFF5C5F66.toInt() }
        val bold9 = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 9f; typeface = Typeface.DEFAULT_BOLD; color = 0xFF191C20.toInt() }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 0.6f; color = 0xFFD6D6D6.toInt() }

        private fun money(v: Long) = Money.format(v, cur)
        private fun money(v: Double) = Money.format(v, cur)

        private data class Col(val title: String, val width: Float, val right: Boolean = false)

        private val cols: List<Col> = buildList {
            val w = pageW - margin * 2
            add(Col(res.getString(R.string.col_date), 60f))
            if (d.multiCar) add(Col(res.getString(R.string.col_car), 78f))
            add(Col(res.getString(R.string.col_category), if (d.multiCar) 92f else 104f))
            val fixed = 60f + (if (d.multiCar) 78f + 92f else 104f) + 66f + 92f
            add(Col(res.getString(R.string.col_title), w - fixed))
            add(Col(res.getString(R.string.col_mileage), 66f, right = true))
            add(Col(res.getString(R.string.col_amount), 92f, right = true))
        }

        private val rowsPerPage: Int get() = floor((pageH - margin * 2 - 28f - rowH - 24f) / rowH).toInt()

        fun write(file: File) {
            val doc = PdfDocument()
            val detailPages = if (d.items.isEmpty()) 0 else ceil(d.items.size / rowsPerPage.toDouble()).toInt()
            val total = 1 + detailPages
            try {
                var page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, 1).create())
                summaryPage(page.canvas)
                footer(page.canvas, 1, total, note = true)
                doc.finishPage(page)
                d.items.chunked(rowsPerPage).forEachIndexed { i, chunk ->
                    page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, i + 2).create())
                    detailPage(page.canvas, chunk)
                    footer(page.canvas, i + 2, total, note = false)
                    doc.finishPage(page)
                }
                file.outputStream().use { doc.writeTo(it) }
            } finally {
                doc.close()
            }
        }

        private fun text(c: Canvas, s: String, x: Float, y: Float, p: TextPaint, width: Float? = null, right: Boolean = false) {
            val t = if (width != null) TextUtils.ellipsize(s, p, width, TextUtils.TruncateAt.END).toString() else s
            val dx = if (right && width != null) width - p.measureText(t) else 0f
            c.drawText(t, x + dx, y, p)
        }

        private fun summaryPage(c: Canvas) {
            var y = margin + 18f
            text(c, res.getString(R.string.pdf_title), margin, y, title)
            y += 22f
            text(c, res.getString(R.string.pdf_car) + ": " + d.scopeTitle, margin, y, body)
            y += 14f
            text(c, res.getString(R.string.pdf_period) + ": " + d.periodText, margin, y, body)
            y += 14f
            val now = LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm"))
            text(c, res.getString(R.string.pdf_generated, now), margin, y, muted)
            y += 22f

            // Xulosa
            text(c, res.getString(R.string.pdf_summary), margin, y, h2)
            y += 8f
            val k = d.kpis
            val rows = buildList {
                add(res.getString(R.string.rep_total) to money(k.total))
                k.monthlyAverage?.let { add(res.getString(R.string.rep_month_avg) to money(it)) }
                k.dailyAverage?.let { add(res.getString(R.string.rep_day_avg) to money(it)) }
                k.kmDriven?.let { add(res.getString(R.string.rep_km_driven) to res.getString(R.string.fmt_km, Money.group(it.toLong()))) }
                k.perKm?.let { add(res.getString(R.string.rep_per_km) to money(it)) }
                k.biggest?.let { add(res.getString(R.string.rep_biggest) to (Dates.format(it.date) + " · " + money(it.amount))) }
                k.topCategory?.let { add(res.getString(R.string.rep_top_category) to (res.getString(it.first.label) + " · " + money(it.second))) }
            }
            rows.forEachIndexed { i, (a, b) ->
                y += rowH
                if (i % 2 == 0) { fill.color = 0xFFF3F4F8.toInt(); c.drawRect(margin, y - 11.5f, pageW - margin, y + 4.5f, fill) }
                text(c, a, margin + 6f, y, small, width = 250f)
                text(c, b, margin + 260f, y, bold9, width = pageW - margin * 2 - 266f, right = true)
            }
            y += 26f

            // Turkumlar jadvali
            text(c, res.getString(R.string.pdf_categories), margin, y, h2)
            y += 8f
            val tot = d.categories.sumOf { it.second }.coerceAtLeast(1)
            y += rowH
            text(c, res.getString(R.string.col_category), margin + 6f, y, bold9, width = 260f)
            text(c, res.getString(R.string.col_amount), margin + 270f, y, bold9, width = 150f, right = true)
            text(c, res.getString(R.string.col_share), margin + 430f, y, bold9, width = pageW - margin * 2 - 436f, right = true)
            c.drawLine(margin, y + 4.5f, pageW - margin, y + 4.5f, line)
            d.categories.forEachIndexed { i, (cat, v) ->
                y += rowH
                if (i % 2 == 1) { fill.color = 0xFFF3F4F8.toInt(); c.drawRect(margin, y - 11.5f, pageW - margin, y + 4.5f, fill) }
                text(c, res.getString(cat.label), margin + 6f, y, small, width = 260f)
                text(c, money(v), margin + 270f, y, small, width = 150f, right = true)
                text(c, Num.fmt(v * 100.0 / tot, 1, locale), margin + 430f, y, small, width = pageW - margin * 2 - 436f, right = true)
            }
            y += 28f

            // Oylik ustunli grafik (statik rasm: o'q yozuvlari va eng katta qiymat yozilgan, batafsili — jadvalda)
            val bars = d.chart.takeLast(36)
            if (bars.any { it.second > 0 } && y < pageH - margin - 150f) {
                text(c, res.getString(if (d.chartYearly) R.string.rep_yearly else R.string.rep_monthly), margin, y, h2)
                barChart(c, bars, RectF(margin, y + 10f, pageW - margin, min(y + 190f, pageH - margin - 30f)))
            }
        }

        private fun nice(v: Double): Double {
            if (v <= 0) return 1.0
            val e = floor(log10(v))
            val f = v / 10.0.pow(e)
            val n = when { f <= 1 -> 1.0; f <= 2 -> 2.0; f <= 5 -> 5.0; else -> 10.0 }
            return n * 10.0.pow(e)
        }

        private fun compact(v: Double): String = Num.compact(
            v, res.getString(R.string.num_thousand), res.getString(R.string.num_million), res.getString(R.string.num_billion), locale,
        )

        private fun barChart(c: Canvas, months: List<Pair<String, Long>>, box: RectF) {
            val maxV = months.maxOf { it.second }.toDouble()
            val top = nice(maxV / 4) * 4
            val labelW = (0..4).maxOf { muted.measureText(compact(top / 4 * it)) } + 6f
            val left = box.left + labelW
            val bottom = box.bottom - 14f
            val plotTop = box.top + 12f
            for (i in 0..4) {
                val v = top / 4 * i
                val yy = (bottom - (v / top) * (bottom - plotTop)).toFloat()
                c.drawLine(left, yy, box.right, yy, line)
                val s = compact(v)
                c.drawText(s, left - 6f - muted.measureText(s), yy + 3f, muted)
            }
            val slot = (box.right - left) / months.size
            val bw = min(24f, slot * 0.7f)
            val every = max(1, ceil(26f / slot).toInt())
            fill.color = 0xFF257DE0.toInt()
            months.forEachIndexed { i, (label, v) ->
                val cx = left + slot * i + slot / 2
                val yy = (bottom - (v / top) * (bottom - plotTop)).toFloat()
                if (v > 0) {
                    val r = min(3f, bw / 2)
                    c.drawRoundRect(RectF(cx - bw / 2, yy, cx + bw / 2, bottom), r, r, fill)
                    c.drawRect(cx - bw / 2, max(yy, bottom - r), cx + bw / 2, bottom, fill)
                }
                if ((months.size - 1 - i) % every == 0) {
                    c.drawText(label, cx - muted.measureText(label) / 2, bottom + 11f, muted)
                }
            }
            // Eng katta oy qiymati — ustun tepasida (qolganlari jadvalda)
            val mi = months.indices.maxBy { months[it].second }
            if (months[mi].second > 0) {
                val s = compact(months[mi].second.toDouble())
                val cx = left + slot * mi + slot / 2
                val yy = (bottom - (months[mi].second / top) * (bottom - plotTop)).toFloat()
                c.drawText(s, (cx - muted.measureText(s) / 2).coerceIn(left, box.right - muted.measureText(s)), yy - 3f, muted)
            }
        }

        private fun detailPage(c: Canvas, rows: List<UnifiedExpense>) {
            var y = margin + 14f
            text(c, res.getString(R.string.pdf_details), margin, y, h2)
            y += 14f + rowH
            // Sarlavha qatori har sahifada takrorlanadi
            var x = margin
            fill.color = 0xFFE2E2E9.toInt()
            c.drawRect(margin, y - 11.5f, pageW - margin, y + 4.5f, fill)
            cols.forEach { col ->
                text(c, col.title, x + 3f, y, bold9, width = col.width - 6f, right = col.right)
                x += col.width
            }
            rows.forEachIndexed { i, e ->
                y += rowH
                if (i % 2 == 1) { fill.color = 0xFFF3F4F8.toInt(); c.drawRect(margin, y - 11.5f, pageW - margin, y + 4.5f, fill) }
                val values = buildList {
                    add(Dates.format(e.date))
                    if (d.multiCar) add(d.carNames[e.vehicleId].orEmpty())
                    add(res.getString(e.category.label))
                    add(titleOf(e))
                    add(e.mileage?.let { Money.group(it.toLong()) } ?: "")
                    add(money(e.amount))
                }
                x = margin
                cols.forEachIndexed { ci, col ->
                    text(c, values[ci], x + 3f, y, small, width = col.width - 6f, right = col.right)
                    x += col.width
                }
            }
        }

        private fun titleOf(e: UnifiedExpense): String = when (e.source) {
            ExpenseSource.SERVICE -> e.title ?: e.serviceType?.let { res.getString(it.label) }.orEmpty()
            ExpenseSource.FUEL -> listOfNotNull(
                e.fuel?.let { res.getString(it.label) },
                e.quantity?.let { q -> Num.fmt(q, 2, locale) + " " + (e.fuel?.let { res.getString(it.unit.short) } ?: "") },
                e.title,
            ).joinToString(" · ")
            ExpenseSource.OTHER -> e.title.orEmpty()
        }

        private fun footer(c: Canvas, n: Int, total: Int, note: Boolean) {
            val s = res.getString(R.string.pdf_page, n, total)
            c.drawText(s, (pageW - muted.measureText(s)) / 2, pageH - margin + 14f, muted)
            if (note) text(c, res.getString(R.string.pdf_note), margin, pageH - margin + 2f, muted, width = pageW - margin * 2)
        }
    }

    // ---------------------------------------------------------------- XLSX

    suspend fun xlsx(data: ReportData, res: Resources, locale: Locale): File = withContext(Dispatchers.IO) {
        val ids = data.items.groupBy({ it.source }, { it.id }).mapValues { it.value.toHashSet() }
        val fuels = fuelDao.observeAll().first().filter { it.id in ids[ExpenseSource.FUEL].orEmpty() }.sortedBy { it.time }
        val services = serviceDao.observeAllRecords().first().filter { it.id in ids[ExpenseSource.SERVICE].orEmpty() }.sortedBy { it.date }
        val others = expenseDao.observeAll().first().filter { it.id in ids[ExpenseSource.OTHER].orEmpty() }.sortedBy { it.date }
        val car = { id: Long -> data.carNames[id].orEmpty() }
        val zone = ZoneId.systemDefault()
        val cur = res.getString(R.string.currency)

        val summary = Sheet(res.getString(R.string.sheet_summary)).apply {
            widths(34.0, 22.0, 12.0)
            row(XCell.Bold(res.getString(R.string.pdf_title)))
            row(XCell.Text(res.getString(R.string.pdf_car)), XCell.Text(data.scopeTitle))
            row(XCell.Text(res.getString(R.string.pdf_period)), XCell.Text(data.periodText))
            row()
            val k = data.kpis
            row(XCell.Bold(res.getString(R.string.pdf_summary)), XCell.Bold(res.getString(R.string.col_amount_cur, cur)))
            row(XCell.Text(res.getString(R.string.rep_total)), XCell.Num(k.total.toDouble()))
            k.monthlyAverage?.let { row(XCell.Text(res.getString(R.string.rep_month_avg)), XCell.Num(Math.round(it).toDouble())) }
            k.dailyAverage?.let { row(XCell.Text(res.getString(R.string.rep_day_avg)), XCell.Num(Math.round(it).toDouble())) }
            k.perKm?.let { row(XCell.Text(res.getString(R.string.rep_per_km)), XCell.Dec(it)) }
            k.kmDriven?.let { row(XCell.Text(res.getString(R.string.rep_km_driven)), XCell.Num(it.toDouble())) }
            row()
            row(XCell.Bold(res.getString(R.string.col_category)), XCell.Bold(res.getString(R.string.col_amount_cur, cur)), XCell.Bold(res.getString(R.string.col_share)))
            val tot = data.categories.sumOf { it.second }.coerceAtLeast(1)
            data.categories.forEach { (c, v) ->
                row(XCell.Text(res.getString(c.label)), XCell.Num(v.toDouble()), XCell.Dec(Math.round(v * 1000.0 / tot) / 10.0))
            }
        }
        val fuelSheet = Sheet(res.getString(R.string.sheet_fuel)).apply {
            widths(12.0, 16.0, 12.0, 10.0, 8.0, 12.0, 14.0, 12.0, 10.0, 18.0, 24.0)
            freeze = true
            row(
                *listOf(
                    R.string.col_date, R.string.col_car, R.string.col_fuel, R.string.col_quantity, R.string.col_unit, R.string.col_price,
                    R.string.col_amount, R.string.col_mileage, R.string.col_full, R.string.col_station, R.string.col_notes,
                ).map { XCell.Bold(res.getString(it)) }.toTypedArray(),
            )
            fuels.forEach { r ->
                val f = CarFuel.of(r.fuel)
                row(
                    XCell.Date(Dates.ofMillis(r.time, zone)), XCell.Text(car(r.vehicleId)), XCell.Text(res.getString(f.label)),
                    XCell.Dec(r.quantity), XCell.Text(res.getString(f.unit.short)), XCell.Dec(r.price), XCell.Num(r.total.toDouble()),
                    XCell.Num(r.mileage.toDouble()), XCell.Text(res.getString(if (r.fullTank) R.string.yes else R.string.no)),
                    XCell.Text(r.station.orEmpty()), XCell.Text(r.notes.orEmpty()),
                )
            }
        }
        val serviceSheet = Sheet(res.getString(R.string.sheet_service)).apply {
            widths(12.0, 16.0, 22.0, 20.0, 12.0, 14.0, 14.0, 14.0, 20.0, 24.0)
            freeze = true
            row(
                *listOf(
                    R.string.col_date, R.string.col_car, R.string.col_type, R.string.col_title, R.string.col_mileage, R.string.col_parts,
                    R.string.col_labor, R.string.col_amount, R.string.col_center, R.string.col_notes,
                ).map { XCell.Bold(res.getString(it)) }.toTypedArray(),
            )
            services.forEach { r ->
                row(
                    XCell.Date(LocalDate.ofEpochDay(r.date)), XCell.Text(car(r.vehicleId)), XCell.Text(res.getString(ServiceType.of(r.type).label)),
                    XCell.Text(listOfNotNull(r.customTitle, r.partBrand).joinToString(" · ")), XCell.Num(r.mileage.toDouble()),
                    r.partsCost?.let { XCell.Num(it.toDouble()) } ?: XCell.Empty, r.laborCost?.let { XCell.Num(it.toDouble()) } ?: XCell.Empty,
                    XCell.Num(r.totalCost.toDouble()), XCell.Text(r.serviceCenter.orEmpty()), XCell.Text(r.notes.orEmpty()),
                )
            }
        }
        val otherSheet = Sheet(res.getString(R.string.sheet_other)).apply {
            widths(12.0, 16.0, 18.0, 24.0, 14.0, 12.0, 12.0, 24.0)
            freeze = true
            row(
                *listOf(
                    R.string.col_date, R.string.col_car, R.string.col_category, R.string.col_title, R.string.col_amount,
                    R.string.col_mileage, R.string.col_payment, R.string.col_notes,
                ).map { XCell.Bold(res.getString(it)) }.toTypedArray(),
            )
            others.forEach { r ->
                row(
                    XCell.Date(LocalDate.ofEpochDay(r.date)), XCell.Text(car(r.vehicleId)), XCell.Text(res.getString(ExpenseCategory.of(r.category).label)),
                    XCell.Text(r.title.orEmpty()), XCell.Num(r.amount.toDouble()), r.mileage?.let { XCell.Num(it.toDouble()) } ?: XCell.Empty,
                    XCell.Text(PaymentMethod.of(r.payment)?.let { res.getString(it.label) }.orEmpty()), XCell.Text(r.notes.orEmpty()),
                )
            }
        }
        val file = File(exportDir(), baseName(data.scopeTitle, data.range) + ".xlsx")
        file.outputStream().use { XlsxWriter.write(it, listOf(summary, fuelSheet, serviceSheet, otherSheet)) }
        file
    }

    // ---------------------------------------------------------------- Saqlash

    /** Android 10+ : "Yuklanmalar/AvtoDiag" papkasiga (ruxsat so'ralmaydi). */
    @RequiresApi(Build.VERSION_CODES.Q)
    suspend fun saveToDownloads(file: File, mime: String): Uri? = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/AvtoDiag")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return@withContext null
        runCatching {
            resolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } } ?: error("no stream")
            resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            uri
        }.getOrElse {
            resolver.delete(uri, null, null)
            null
        }
    }

    /** Eski Android: foydalanuvchi tanlagan joyga (SAF) nusxalash. */
    suspend fun copyTo(file: File, target: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openOutputStream(target)?.use { out -> file.inputStream().use { it.copyTo(out) } } ?: error("no stream")
            true
        }.getOrDefault(false)
    }

    companion object {
        /** "AvtoDiag_Spark_2026-12" kabi nom (fayl tizimi uchun xavfsiz). */
        fun baseName(scope: String, range: DateRange): String {
            val s = scope.replace(Regex("[^\\p{L}\\p{N}]+"), "_").trim('_').take(40).ifEmpty { "all" }
            val f = range.from
            val t = range.to
            val period = when {
                f == null && t == null -> "all"
                f != null && t != null && f.dayOfMonth == 1 && t == YearMonth.from(f).atEndOfMonth() -> YearMonth.from(f).toString()
                f != null && t != null && f.dayOfYear == 1 && t.year == f.year && t.monthValue == 12 && t.dayOfMonth == 31 -> f.year.toString()
                else -> listOfNotNull(f, t).joinToString("_") { it.format(DateTimeFormatter.BASIC_ISO_DATE) }
            }
            return "AvtoDiag_${s}_$period"
        }

        const val MIME_PDF = "application/pdf"
        const val MIME_XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    }
}

/** Excel katakchasi: matn, butun son, kasr son, sana (raqam sifatida — Excel'da hisoblash mumkin). */
sealed interface XCell {
    data class Text(val v: String) : XCell
    data class Bold(val v: String) : XCell
    data class Num(val v: Double) : XCell
    data class Dec(val v: Double) : XCell
    data class Date(val v: LocalDate) : XCell
    data object Empty : XCell
}

class Sheet(val name: String) {
    val rows = mutableListOf<List<XCell>>()
    var colWidths: List<Double> = emptyList()
    var freeze = false
    fun row(vararg cells: XCell) { rows += cells.toList() }
    fun widths(vararg w: Double) { colWidths = w.toList() }
}

/** Minimal .xlsx yozuvchi (Office Open XML): inline matnlar, raqamlar raqam sifatida, sana formati dd.mm.yyyy. */
object XlsxWriter {
    private const val NS = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
    private const val REL = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
    private val EXCEL_EPOCH: Long = LocalDate.of(1899, 12, 30).toEpochDay()

    fun write(out: OutputStream, sheets: List<Sheet>) {
        ZipOutputStream(out).use { z ->
            fun put(name: String, text: String) {
                z.putNextEntry(ZipEntry(name))
                z.write(text.toByteArray(Charsets.UTF_8))
                z.closeEntry()
            }
            put(
                "[Content_Types].xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""" +
                    """<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/>""" +
                    """<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>""" +
                    """<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>""" +
                    sheets.indices.joinToString("") { """<Override PartName="/xl/worksheets/sheet${it + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""" } +
                    "</Types>",
            )
            put(
                "_rels/.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
                    """<Relationship Id="rId1" Type="$REL/officeDocument" Target="xl/workbook.xml"/></Relationships>""",
            )
            put(
                "xl/workbook.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><workbook xmlns="$NS" xmlns:r="$REL"><sheets>""" +
                    sheets.mapIndexed { i, s -> """<sheet name="${esc(sheetName(s.name))}" sheetId="${i + 1}" r:id="rId${i + 1}"/>""" }.joinToString("") +
                    "</sheets></workbook>",
            )
            put(
                "xl/_rels/workbook.xml.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
                    sheets.indices.joinToString("") { """<Relationship Id="rId${it + 1}" Type="$REL/worksheet" Target="worksheets/sheet${it + 1}.xml"/>""" } +
                    """<Relationship Id="rId${sheets.size + 1}" Type="$REL/styles" Target="styles.xml"/></Relationships>""",
            )
            put(
                "xl/styles.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><styleSheet xmlns="$NS">""" +
                    """<numFmts count="1"><numFmt numFmtId="164" formatCode="dd.mm.yyyy"/></numFmts>""" +
                    """<fonts count="2"><font><sz val="11"/><name val="Calibri"/></font><font><b/><sz val="11"/><name val="Calibri"/></font></fonts>""" +
                    """<fills count="2"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill></fills>""" +
                    """<borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>""" +
                    """<cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>""" +
                    """<cellXfs count="5"><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>""" +
                    """<xf numFmtId="164" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/>""" +
                    """<xf numFmtId="0" fontId="1" fillId="0" borderId="0" xfId="0" applyFont="1"/>""" +
                    """<xf numFmtId="3" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/>""" +
                    """<xf numFmtId="4" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/></cellXfs>""" +
                    """<cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles></styleSheet>""",
            )
            sheets.forEachIndexed { i, s -> put("xl/worksheets/sheet${i + 1}.xml", sheetXml(s)) }
        }
    }

    private fun sheetName(n: String) = n.replace(Regex("[\\[\\]:*?/\\\\]"), " ").take(31).ifBlank { "Sheet" }

    private fun col(i: Int): String {
        var n = i + 1
        val sb = StringBuilder()
        while (n > 0) {
            val r = (n - 1) % 26
            sb.insert(0, ('A' + r))
            n = (n - 1) / 26
        }
        return sb.toString()
    }

    private fun esc(s: String): String = buildString {
        s.forEach { c ->
            when {
                c == '&' -> append("&amp;")
                c == '<' -> append("&lt;")
                c == '>' -> append("&gt;")
                c == '"' -> append("&quot;")
                c.code < 0x20 && c != '\t' && c != '\n' && c != '\r' -> append(' ')
                else -> append(c)
            }
        }
    }

    private fun num(v: Double): String = if (v == Math.floor(v) && kotlin.math.abs(v) < 1e15) v.toLong().toString() else v.toString()

    private fun sheetXml(s: Sheet): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?><worksheet xmlns="$NS">""")
        if (s.freeze) append("""<sheetViews><sheetView workbookViewId="0"><pane ySplit="1" topLeftCell="A2" activePane="bottomLeft" state="frozen"/></sheetView></sheetViews>""")
        if (s.colWidths.isNotEmpty()) {
            append("<cols>")
            s.colWidths.forEachIndexed { i, w -> append("""<col min="${i + 1}" max="${i + 1}" width="$w" customWidth="1"/>""") }
            append("</cols>")
        }
        append("<sheetData>")
        s.rows.forEachIndexed { ri, cells ->
            append("""<row r="${ri + 1}">""")
            cells.forEachIndexed { ci, c ->
                val ref = col(ci) + (ri + 1)
                when (c) {
                    is XCell.Text -> if (c.v.isNotEmpty()) append("""<c r="$ref" t="inlineStr"><is><t xml:space="preserve">${esc(c.v)}</t></is></c>""")
                    is XCell.Bold -> append("""<c r="$ref" t="inlineStr" s="2"><is><t xml:space="preserve">${esc(c.v)}</t></is></c>""")
                    is XCell.Num -> append("""<c r="$ref" s="3"><v>${num(c.v)}</v></c>""")
                    is XCell.Dec -> append("""<c r="$ref" s="4"><v>${num(c.v)}</v></c>""")
                    is XCell.Date -> append("""<c r="$ref" s="1"><v>${c.v.toEpochDay() - EXCEL_EPOCH}</v></c>""")
                    XCell.Empty -> Unit
                }
            }
            append("</row>")
        }
        append("</sheetData></worksheet>")
    }
}
