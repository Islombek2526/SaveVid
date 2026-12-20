package uz.avtodiag.obd.report

import uz.avtodiag.obd.ui.components.Units
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.graphics.withTranslation
import uz.avtodiag.obd.R
import uz.avtodiag.obd.obd.MisfireResult
import uz.avtodiag.obd.obd.MisfireAnalyzer
import uz.avtodiag.obd.obd.DtcAdvice
import uz.avtodiag.obd.obd.NormStatus
import uz.avtodiag.obd.obd.rangeText
import uz.avtodiag.obd.obd.ObdPids
import uz.avtodiag.obd.obd.IdentityVerdict
import uz.avtodiag.obd.obd.VinDecoder
import uz.avtodiag.obd.ui.components.findingText
import uz.avtodiag.obd.modules.ModuleType
import uz.avtodiag.obd.obd.DtcDescriptions
import uz.avtodiag.obd.obd.DtcKind
import uz.avtodiag.obd.obd.OdometerVerdict
import uz.avtodiag.obd.obd.Severity
import java.io.File
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Diagnostika hisobotini A4 PDF faylga yozadi.
 * [context] — joriy til bilan (Activity konteksti), matnlar shu tilda bo'ladi.
 */
class PdfReportGenerator(private val context: Context) {

    private val pageW = 595 // A4, 1/72 dyuym
    private val pageH = 842
    private val margin = 40f
    private val contentW get() = (pageW - 2 * margin).toInt()

    private val red = Color.rgb(198, 40, 40)
    private val amber = Color.rgb(230, 140, 0)
    private val green = Color.rgb(46, 125, 50)
    private val blue = Color.rgb(11, 92, 173)
    private val grey = Color.rgb(110, 110, 110)

    private lateinit var doc: PdfDocument
    private lateinit var page: PdfDocument.Page
    private lateinit var canvas: Canvas
    private var y = 0f
    private var pageNo = 0

    private fun s(id: Int, vararg args: Any) = context.getString(id, *args)

    fun generate(data: ReportData): File {
        doc = PdfDocument()
        pageNo = 0
        newPage()
        val lang = context.resources.configuration.locales[0].language

        // Sarlavha
        text(s(R.string.app_name) + " — " + s(R.string.report_title), 20f, bold = true, color = blue)
        text(DateFormat.getDateTimeInstance(DateFormat.LONG, DateFormat.SHORT).format(Date(data.timestamp)), 10f, color = grey)
        space(8f)

        // Avtomobil
        heading(s(R.string.vehicle_info))
        kv(s(R.string.label_vehicle), data.vehicleName)
        kv(s(R.string.label_vin), data.vin)
        kv(s(R.string.label_adapter), data.adapter)
        kv(s(R.string.label_protocol), data.protocol)
        kv(s(R.string.label_voltage), data.voltage)
        data.odometerReport?.referenceKm?.let { kv(s(R.string.tile_odometer), Units.km(context, it)) }
        data.milOn?.let {
            text(
                if (it) s(R.string.report_mil_on) else s(R.string.report_mil_off), 11f, bold = true,
                color = if (it) red else green,
            )
        }

        // Xatolar (VIN/proshivka hisobotida o'qilmagan — bo'lim umuman chiqarilmaydi)
        if (data.dtcsRead) {
            heading(s(R.string.report_dtcs))
            // Dvigatel bloki javob bermagan bo'lsa — "xato yo'q" deb yozib bo'lmaydi
            if (data.engineDtcsUnknown) {
                text(s(R.string.dtc_no_answer), 11f, bold = true, color = red)
            } else if (data.dtcs.isEmpty()) {
                text(s(R.string.no_dtcs), 11f, color = green)
            }
            data.dtcs.groupBy { it.module }.forEach { (module, list) ->
                val groupName = module?.let { m -> runCatching { s(ModuleType.valueOf(m).nameRes) }.getOrDefault(m) }
                    ?: s(R.string.module_engine)
                text("$groupName (${list.size})", 11f, bold = true)
                list.forEach { d ->
                    val kind = when (d.kind) {
                        DtcKind.STORED -> s(R.string.dtc_kind_stored)
                        DtcKind.PENDING -> s(R.string.dtc_kind_pending)
                        DtcKind.PERMANENT -> s(R.string.dtc_kind_permanent)
                        DtcKind.MODULE -> s(R.string.dtc_kind_module)
                    }
                    val desc = DtcDescriptions.describe(d.code, lang) ?: s(DtcDescriptions.categoryRes(d.baseCode))
                    text("${d.code}  [$kind]  $desc", 10f, indent = 12f, color = if (d.kind == DtcKind.PENDING) amber else Color.BLACK)
                    DtcAdvice.res(d.code)?.let { text(s(R.string.adv_title) + ": " + s(it), 9f, indent = 24f, color = grey) }
                }
                space(4f)
            }
        }

        // Freeze frame
        if (data.freezeCause != null && data.freezeFrame.isNotEmpty()) {
            heading(s(R.string.freeze_frame_title, data.freezeCause))
            data.freezeFrame.forEach { v ->
                kv(s(v.def.nameRes), Units.value(context, v.value, v.def.decimals, v.def.unit))
            }
        }

        // Real vaqt ko'rsatkichlari va me'yorlar
        if (data.liveChecks.isNotEmpty()) {
            heading(s(R.string.fc_live_title))
            data.liveChecks.forEach { n ->
                val def = ObdPids.BY_PID[n.pid] ?: return@forEach
                val c = when (n.status) { NormStatus.OK -> green; NormStatus.LOW, NormStatus.HIGH -> red; else -> grey }
                val norm = n.norm.rangeText(def.decimals)
                kv(s(def.nameRes), Units.value(context, n.value, def.decimals, def.unit) + "   (" + s(R.string.norm_label, norm) + ")", valueColor = c)
            }
            text(s(R.string.norm_note), 8f, color = grey)
        }
        if (data.healthFindings.isNotEmpty()) {
            heading(s(R.string.eh_title))
            data.healthFindings.forEach { f ->
                val c = when (f.severity) { Severity.OK -> green; Severity.WARNING -> amber; Severity.HIGH -> red; else -> grey }
                text("• " + context.findingText(f), 10f, indent = 8f, color = c)
            }
            text(s(R.string.eh_disclaimer), 8f, color = grey)
        }

        // Silindrlar bo'yicha troit (Mode 06)
        data.misfire?.let { m ->
            heading(s(R.string.mf_title))
            MisfireAnalyzer.findings(m).forEach { f ->
                val c = when (f.severity) { Severity.OK -> green; Severity.WARNING -> amber; Severity.HIGH -> red; else -> grey }
                text("• " + context.findingText(f), 10f, indent = 8f, color = c)
            }
            m.cylinders.forEach { cyl ->
                kv(s(R.string.mf_cylinder, cyl.cylinder), s(R.string.mf_pdf_value, cyl.lastCycle?.toString() ?: "—", cyl.average?.toString() ?: "—"))
            }
            m.total?.let { t -> kv(s(R.string.mf_total_label), s(R.string.mf_pdf_value, t.lastCycle?.toString() ?: "—", t.average?.toString() ?: "—")) }
            if (m.status == MisfireResult.Status.OK) text(s(R.string.mf_note), 8f, color = grey)
        }

        // Texosmotr tayyorligi
        data.readiness?.let { r ->
            heading(s(R.string.ready_title))
            text(if (r.ready) s(R.string.ready_yes) else s(R.string.ready_no), 12f, bold = true, color = if (r.ready) green else red)
            kv(s(R.string.ready_incomplete), "${r.incompleteCount} / ${r.supportedMonitors.size}")
            r.supportedMonitors.forEach { m ->
                kv(s(m.nameRes), if (m.complete) s(R.string.mon_complete) else s(R.string.mon_incomplete), valueColor = if (m.complete) green else amber)
            }
        }

        // Probeg
        data.odometerReport?.let { rep ->
            heading(s(R.string.odo_title))
            val (title, color) = when (rep.verdict) {
                OdometerVerdict.OK -> s(R.string.odo_verdict_ok) to green
                OdometerVerdict.SUSPICIOUS -> s(R.string.odo_verdict_suspicious) to amber
                OdometerVerdict.LIKELY_ROLLED_BACK -> s(R.string.odo_verdict_rolled) to red
                OdometerVerdict.INSUFFICIENT_DATA -> s(R.string.odo_verdict_insufficient) to grey
            }
            text(title, 12f, bold = true, color = color)
            data.odometerSources?.let { src ->
                src.ecmKm?.let { kv(s(R.string.odo_src_ecm), Units.km(context, it, 1)) }
                src.dashboardKm?.let { kv(s(R.string.odo_src_dashboard), Units.km(context, it)) }
                src.ignitionCycles?.let { kv(s(R.string.odo_src_ignitions), it.toString()) }
                src.engineHours?.let { kv(s(R.string.odo_src_hours), Units.hours(context, it)) }
                src.kmSinceCleared?.let { kv(s(R.string.odo_src_km_cleared), Units.km(context, it)) }
            }
            rep.findings.filter { it.severity != Severity.INFO }.forEach { f ->
                val c = when (f.severity) { Severity.OK -> green; Severity.WARNING -> amber; Severity.HIGH -> red; else -> grey }
                text("• " + context.findingText(f), 10f, indent = 8f, color = c)
            }
            text(s(R.string.odo_disclaimer), 8f, color = grey)
        }

        // VIN va proshivka
        data.identityReport?.let { rep ->
            heading(s(R.string.report_identity))
            val (title, color) = when (rep.verdict) {
                IdentityVerdict.OK -> s(R.string.id_verdict_ok) to green
                IdentityVerdict.ATTENTION -> s(R.string.id_verdict_attention) to amber
                IdentityVerdict.SUSPICIOUS -> s(R.string.id_verdict_suspicious) to red
                IdentityVerdict.INSUFFICIENT_DATA -> s(R.string.id_verdict_insufficient) to grey
            }
            text(title, 12f, bold = true, color = color)
            rep.referenceVin?.let { v ->
                kv(s(R.string.id_manufacturer), VinDecoder.manufacturer(v) ?: s(R.string.id_unknown))
                VinDecoder.modelYear(v, java.util.Calendar.getInstance().get(java.util.Calendar.YEAR))?.let { kv(s(R.string.id_model_year), it.toString()) }
            }
            data.identities.filter { it.responded }.forEach { id ->
                val name = id.type?.let { s(it.nameRes) } ?: s(R.string.id_unknown_module)
                text("$name (${id.address})", 10.5f, bold = true)
                id.vin?.let { kv(s(R.string.id_vin), it.ifEmpty { "—" }) }
                id.ecuName?.let { kv(s(R.string.id_ecu_name), it) }
                if (id.calIds.isNotEmpty()) kv(s(R.string.id_calid), id.calIds.joinToString(", "))
                if (id.cvns.isNotEmpty()) kv(s(R.string.id_cvn), id.cvns.joinToString(", "))
                id.details.forEach { (field, value) -> kv(s(field.labelRes), value) }
            }
            rep.findings.forEach { f ->
                val c = when (f.severity) { Severity.OK -> green; Severity.WARNING -> amber; Severity.HIGH -> red; else -> grey }
                text("• " + context.findingText(f), 10f, indent = 8f, color = c)
            }
        }

        space(12f)
        text(s(R.string.report_footer), 8f, color = grey)

        doc.finishPage(page)
        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() } // eski hisobotlarni tozalash
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date(data.timestamp))
        val name = "AvtoDiag_${data.vin ?: "report"}_$stamp.pdf"
        val file = File(dir, name)
        file.outputStream().use { doc.writeTo(it) }
        doc.close()
        return file
    }

    private fun newPage() {
        if (pageNo > 0) doc.finishPage(page)
        pageNo++
        page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNo).create())
        canvas = page.canvas
        y = margin
        val p = Paint().apply { color = grey; textSize = 8f }
        canvas.drawText("${s(R.string.app_name)} · $pageNo", margin, pageH - 20f, p)
    }

    private fun ensure(h: Float) {
        if (y + h > pageH - margin) newPage()
    }

    private fun layout(t: String, size: Float, bold: Boolean, color: Int, width: Int): StaticLayout {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            this.color = color
            typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }
        return StaticLayout.Builder.obtain(t, 0, t.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(1f, 1.1f)
            .build()
    }

    private fun text(t: String, size: Float, bold: Boolean = false, color: Int = Color.BLACK, indent: Float = 0f) {
        val l = layout(t, size, bold, color, (contentW - indent).toInt())
        ensure(l.height.toFloat())
        canvas.withTranslation(margin + indent, y) { l.draw(this) }
        y += l.height + 3f
    }

    private fun heading(t: String) {
        space(10f)
        ensure(30f)
        text(t, 14f, bold = true, color = blue)
        val p = Paint().apply { color = blue; strokeWidth = 0.8f }
        canvas.drawLine(margin, y, pageW - margin, y, p)
        y += 6f
    }

    private fun kv(key: String, value: String?, valueColor: Int = Color.BLACK) {
        if (value.isNullOrBlank()) return
        val half = contentW / 2
        val k = layout(key, 10f, false, grey, half - 8)
        val v = layout(value, 10f, true, valueColor, half)
        val h = maxOf(k.height, v.height).toFloat()
        ensure(h)
        canvas.withTranslation(margin, y) { k.draw(this) }
        canvas.withTranslation(margin + half, y) { v.draw(this) }
        y += h + 3f
    }

    private fun space(h: Float) { y += h }
}
