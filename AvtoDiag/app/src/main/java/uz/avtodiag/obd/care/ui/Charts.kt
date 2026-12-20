package uz.avtodiag.obd.care.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import uz.avtodiag.obd.R
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/*
 * Grafiklar (Compose Canvas). Qoidalar: ustun ≤24dp, uchi 4dp yumaloq, asosi to'g'ri; chiziq 2dp;
 * nuqta ≥8dp va atrofida 2dp fon halqasi; to'r chiziqlari 1dp, sokin; o'rtacha chizig'i 1.5dp uzuq-uzuq,
 * ikkinchi darajali matn rangida, nomi va qiymati bilan. Matnlar ma'lumot rangida emas — matn rangida.
 * Bosilganda (sichqoncha "hover"i o'rniga) qiymat ko'rinadi; har bir grafik ostida jadval ko'rinishi bor.
 */

/** Grafik kartasi: fon — sirt rangi (palitra shu fonga nisbatan tekshirilgan). */
@Composable
fun ChartCard(title: String, modifier: Modifier = Modifier, subtitle: String? = null, content: @Composable ColumnScope.() -> Unit) {
    OutlinedCard(modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            content()
        }
    }
}

/** "Jadval ko'rinishi": grafikdagi barcha qiymatlar matn ko'rinishida (grafikni ko'rmay ham o'qish uchun). */
@Composable
fun ChartTable(rows: List<Pair<String, String>>, modifier: Modifier = Modifier) {
    if (rows.isEmpty()) return
    var open by rememberSaveable { mutableStateOf(false) }
    Column(modifier) {
        TextButton(onClick = { open = !open }) {
            Text(stringResource(if (open) R.string.chart_table_hide else R.string.chart_table_show))
        }
        if (open) rows.forEach { (k, v) -> LabelValue(k, v) }
    }
}

/** Ranglar izohi (2 va undan ko'p qator uchun). */
@Composable
fun ChartLegend(items: List<Pair<String, Color>>, modifier: Modifier = Modifier) {
    androidx.compose.foundation.layout.FlowRow(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        items.forEach { (name, color) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(RoundedCornerShape(2.dp)).background(color))
                Spacer(Modifier.width(6.dp))
                Text(name, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

// ---------------- O'qlar ----------------

/** Chizish paytida hisoblangan chizma maydoni chegaralari (bosishni aniqlash uchun). */
private class Geo {
    var left = 0f
    var right = 0f
}

/** "Chiroyli" bo'linmalar: 0 / 2 / 4 / 6 kabi. */
internal fun niceTicks(lo: Double, hi: Double, count: Int = 4): List<Double> {
    var a = lo
    var b = hi
    if (b - a < 1e-9) { a -= 1.0; b += 1.0 }
    val step = niceNum((b - a) / (count - 1).coerceAtLeast(1), round = true)
    val start = floor(a / step) * step
    val end = ceil(b / step) * step
    val out = ArrayList<Double>()
    var v = start
    var guard = 0
    while (v <= end + step * 1e-6 && guard++ < 20) {
        out += if (abs(v) < step * 1e-9) 0.0 else v
        v += step
    }
    return out
}

private fun niceNum(x: Double, round: Boolean): Double {
    if (x <= 0) return 1.0
    val exp = floor(log10(x))
    val f = x / 10.0.pow(exp)
    val nf = if (round) {
        when { f < 1.5 -> 1.0; f < 3 -> 2.0; f < 7 -> 5.0; else -> 10.0 }
    } else {
        when { f <= 1 -> 1.0; f <= 2 -> 2.0; f <= 5 -> 5.0; else -> 10.0 }
    }
    return nf * 10.0.pow(exp)
}

/** Grafikda ishlatiladigan ranglar va matn uslublari (DrawScope ichida stringResource yo'q — oldindan olinadi). */
@Immutable
private class ChartInk(
    val text: Color,
    val muted: Color,
    val grid: Color,
    val surface: Color,
    val tipBg: Color,
    val small: TextStyle,
    val strong: TextStyle,
)

@Composable
private fun chartInk(): ChartInk {
    val cs = MaterialTheme.colorScheme
    val t = MaterialTheme.typography
    return ChartInk(
        text = cs.onSurface,
        muted = cs.onSurfaceVariant,
        grid = ChartColors.grid,
        surface = cs.surface,
        tipBg = cs.surfaceContainerHighest,
        small = t.labelSmall.copy(color = cs.onSurfaceVariant),
        strong = t.labelLarge.copy(color = cs.onSurface, fontWeight = FontWeight.SemiBold),
    )
}

/** Qiymat va izohdan iborat kichik oyna (bosilgan nuqta/ustun uchun): qiymat — asosiy, izoh — ikkinchi darajali. */
private fun DrawScope.tooltip(measurer: TextMeasurer, ink: ChartInk, value: String, label: String, anchor: Offset) {
    val v = measurer.measure(value, ink.strong)
    val l = measurer.measure(label, ink.small)
    val pad = 8.dp.toPx()
    val w = max(v.size.width, l.size.width) + pad * 2
    val h = v.size.height + l.size.height + pad * 2
    var x = anchor.x - w / 2
    x = x.coerceIn(0f, size.width - w)
    var y = anchor.y - h - 10.dp.toPx()
    if (y < 0) y = anchor.y + 10.dp.toPx()
    y = y.coerceIn(0f, max(0f, size.height - h))
    drawRoundRect(ink.tipBg, Offset(x, y), Size(w, h), CornerRadius(8.dp.toPx()))
    drawText(v, topLeft = Offset(x + pad, y + pad))
    drawText(l, topLeft = Offset(x + pad, y + pad + v.size.height))
}

private fun DrawScope.textAt(layout: TextLayoutResult, x: Float, y: Float) = drawText(layout, topLeft = Offset(x, y))

// ---------------- Chiziqli grafik ----------------

@Immutable
data class LinePoint(val x: Double, val y: Double, val label: String)

/**
 * Vaqt bo'yicha qiymatlar (masalan, har bir oraliq sarfi). [reference] — o'rtacha chizig'i (nomi, qiymati).
 * Y o'qi noldan boshlanmaydi (chiziqda ruxsat), shuning uchun ostiga maydon bo'yalmaydi.
 */
@Composable
fun LineChart(
    points: List<LinePoint>,
    valueText: (Double) -> String,
    modifier: Modifier = Modifier,
    color: Color = ChartColors.series,
    reference: Pair<String, Double>? = null,
    height: Dp = 200.dp,
    description: String = "",
) {
    if (points.isEmpty()) return
    val ink = chartInk()
    val measurer = rememberTextMeasurer()
    var selected by remember(points) { mutableStateOf<Int?>(null) }
    val sorted = remember(points) { points.sortedBy { it.x } }
    val geo = remember { Geo() }

    Canvas(
        modifier.fillMaxWidth().height(height)
            .semantics { if (description.isNotEmpty()) contentDescription = description }
            .pointerInput(sorted) {
                detectTapGestures { o -> selected = nearestIndex(sorted, o.x, geo) }
            }
            .pointerInput(sorted) {
                detectHorizontalDragGestures(onDragEnd = {}) { change, _ ->
                    selected = nearestIndex(sorted, change.position.x, geo)
                }
            },
    ) {
        val ys = sorted.map { it.y } + listOfNotNull(reference?.second)
        val ticks = niceTicks(ys.min(), ys.max())
        val yLo = ticks.first()
        val yHi = ticks.last()
        val tickLayouts = ticks.map { measurer.measure(valueText(it), ink.small) }
        val left = (tickLayouts.maxOf { it.size.width } + 8.dp.toPx())
        val xLabelH = measurer.measure("0", ink.small).size.height + 6.dp.toPx()
        val top = 8.dp.toPx()
        val right = size.width - 12.dp.toPx()
        val bottom = size.height - xLabelH
        geo.left = left
        geo.right = right
        val xs = sorted.map { it.x }
        val xLo = xs.min()
        val xHi = xs.max()
        fun px(x: Double) = if (xHi - xLo < 1e-9) (left + right) / 2 else (left + (x - xLo) / (xHi - xLo) * (right - left)).toFloat()
        fun py(y: Double) = (bottom - (y - yLo) / (yHi - yLo) * (bottom - top)).toFloat()

        // To'r chiziqlari va Y qiymatlari
        ticks.forEachIndexed { i, t ->
            val y = py(t)
            drawLine(ink.grid, Offset(left, y), Offset(right, y), strokeWidth = 1.dp.toPx())
            val l = tickLayouts[i]
            textAt(l, left - 8.dp.toPx() - l.size.width, y - l.size.height / 2)
        }
        // X belgilari: birinchi va oxirgi
        val firstL = measurer.measure(sorted.first().label, ink.small)
        textAt(firstL, px(xLo).coerceAtLeast(left) - if (sorted.size == 1) firstL.size.width / 2f else 0f, bottom + 4.dp.toPx())
        if (sorted.size > 1) {
            val lastL = measurer.measure(sorted.last().label, ink.small)
            if (lastL.size.width + firstL.size.width + 16.dp.toPx() < right - left) {
                textAt(lastL, right - lastL.size.width, bottom + 4.dp.toPx())
            }
        }

        // O'rtacha chizig'i (uzuq-uzuq, ikkinchi darajali matn rangida)
        var refLabelRect: Rect? = null
        reference?.let { (name, v) ->
            val y = py(v)
            drawLine(
                ink.muted, Offset(left, y), Offset(right, y), strokeWidth = 1.5.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())),
            )
            val l = measurer.measure("$name ${valueText(v)}", ink.small)
            val lx = left + 4.dp.toPx()
            val ly = y - l.size.height - 2.dp.toPx()
            refLabelRect = Rect(lx, ly, lx + l.size.width, ly + l.size.height)
            textAt(l, lx, ly)
        }

        // Chiziq
        if (sorted.size > 1) {
            val path = Path()
            sorted.forEachIndexed { i, p -> if (i == 0) path.moveTo(px(p.x), py(p.y)) else path.lineTo(px(p.x), py(p.y)) }
            drawPath(path, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }

        // Oxirgi nuqta va uning qiymati
        val last = sorted.last()
        val lp = Offset(px(last.x), py(last.y))
        drawCircle(ink.surface, radius = 6.dp.toPx(), center = lp)
        drawCircle(color, radius = 4.dp.toPx(), center = lp)
        if (selected == null) {
            val l = measurer.measure(valueText(last.y), ink.strong)
            var lx = lp.x - l.size.width / 2
            lx = lx.coerceIn(left, right - l.size.width)
            var ly = lp.y - l.size.height - 8.dp.toPx()
            if (ly < 0) ly = lp.y + 8.dp.toPx()
            val r = Rect(lx, ly, lx + l.size.width, ly + l.size.height)
            if (refLabelRect?.overlaps(r) != true) textAt(l, lx, ly)
        }

        // Tanlangan nuqta: vertikal chiziq + qiymat oynasi
        selected?.let { i ->
            val p = sorted[i]
            val o = Offset(px(p.x), py(p.y))
            drawLine(ink.muted, Offset(o.x, top), Offset(o.x, bottom), strokeWidth = 1.dp.toPx())
            drawCircle(ink.surface, radius = 6.dp.toPx(), center = o)
            drawCircle(color, radius = 4.dp.toPx(), center = o)
            tooltip(measurer, ink, valueText(p.y), p.label, o)
        }
    }
}

private fun nearestIndex(points: List<LinePoint>, x: Float, geo: Geo): Int? {
    if (points.isEmpty()) return null
    if (points.size == 1 || geo.right <= geo.left) return points.lastIndex
    val lo = points.first().x
    val hi = points.last().x
    val t = ((x - geo.left) / (geo.right - geo.left)).coerceIn(0f, 1f)
    val target = lo + t * (hi - lo)
    return points.indices.minBy { abs(points[it].x - target) }
}

// ---------------- Ustunli grafik ----------------

@Immutable
data class BarItem(val label: String, val value: Double, val detail: String = label)

/**
 * Noldan o'suvchi ustunlar (oylik xarajat). Doimiy yorliq — faqat eng kattasi va oxirgisi tepasida;
 * qolganlari bosilganda ko'rinadi va jadvalda bor.
 */
@Composable
fun BarChart(
    bars: List<BarItem>,
    valueText: (Double) -> String,
    axisText: (Double) -> String,
    modifier: Modifier = Modifier,
    color: Color = ChartColors.series,
    height: Dp = 200.dp,
    description: String = "",
) {
    if (bars.isEmpty()) return
    val ink = chartInk()
    val measurer = rememberTextMeasurer()
    var selected by remember(bars) { mutableStateOf<Int?>(null) }
    val geo = remember { Geo() }
    Canvas(
        modifier.fillMaxWidth().height(height)
            .semantics { if (description.isNotEmpty()) contentDescription = description }
            .pointerInput(bars) {
                detectTapGestures { o ->
                    val i = barIndexAt(o.x, geo, bars.size)
                    selected = if (selected == i) null else i
                }
            },
    ) {
        val maxV = bars.maxOf { it.value }.coerceAtLeast(0.0)
        val ticks = niceTicks(0.0, if (maxV > 0) maxV else 1.0)
        val yHi = ticks.last()
        val tickLayouts = ticks.map { measurer.measure(axisText(it), ink.small) }
        val left = tickLayouts.maxOf { it.size.width } + 8.dp.toPx()
        val xLabelH = measurer.measure("0", ink.small).size.height + 6.dp.toPx()
        val top = measurer.measure("0", ink.strong).size.height + 6.dp.toPx()
        val right = size.width
        val bottom = size.height - xLabelH
        geo.left = left
        geo.right = right
        fun py(v: Double) = (bottom - v / yHi * (bottom - top)).toFloat()

        ticks.forEachIndexed { i, t ->
            val y = py(t)
            drawLine(ink.grid, Offset(left, y), Offset(right, y), strokeWidth = 1.dp.toPx())
            val l = tickLayouts[i]
            textAt(l, left - 8.dp.toPx() - l.size.width, y - l.size.height / 2)
        }
        val slot = (right - left) / bars.size
        val bw = min(24.dp.toPx(), slot - 2.dp.toPx()).coerceAtLeast(2.dp.toPx())
        val r = min(4.dp.toPx(), bw / 2)
        // X belgilari sig'adiganicha (har nechtadan biri)
        val labelW = bars.maxOf { measurer.measure(it.label, ink.small).size.width }.toFloat()
        val every = max(1, ceil((labelW + 6.dp.toPx()) / slot).toInt())
        val maxI = bars.indices.maxBy { bars[it].value }
        bars.forEachIndexed { i, b ->
            val cx = left + slot * i + slot / 2
            val y = py(b.value.coerceAtLeast(0.0))
            val c = if (selected != null && selected != i) color.copy(alpha = 0.45f) else color
            if (b.value > 0) {
                val path = Path().apply {
                    addRoundRect(
                        RoundRect(
                            Rect(cx - bw / 2, y, cx + bw / 2, bottom),
                            topLeft = CornerRadius(r), topRight = CornerRadius(r),
                            bottomLeft = CornerRadius.Zero, bottomRight = CornerRadius.Zero,
                        ),
                    )
                }
                drawPath(path, c)
            }
            if ((bars.size - 1 - i) % every == 0) {
                val l = measurer.measure(b.label, ink.small)
                textAt(l, (cx - l.size.width / 2).coerceIn(left, right - l.size.width), bottom + 4.dp.toPx())
            }
            if (selected == null && b.value > 0 && (i == maxI || i == bars.lastIndex)) {
                val l = measurer.measure(valueText(b.value), ink.small.copy(color = ink.text))
                val lx = (cx - l.size.width / 2).coerceIn(0f, right - l.size.width)
                val ly = y - l.size.height - 2.dp.toPx()
                val clash = i == bars.lastIndex && i != maxI && abs(cx - (left + slot * maxI + slot / 2)) < l.size.width + 4.dp.toPx() &&
                    abs(y - py(bars[maxI].value)) < l.size.height
                if (ly >= 0 && !clash) textAt(l, lx, ly)
            }
        }
        drawLine(ink.muted.copy(alpha = 0.5f), Offset(left, bottom), Offset(right, bottom), strokeWidth = 1.dp.toPx())
        selected?.let { i ->
            val b = bars[i]
            val cx = left + slot * i + slot / 2
            tooltip(measurer, ink, valueText(b.value), b.detail, Offset(cx, py(b.value.coerceAtLeast(0.0))))
        }
    }
}

private fun barIndexAt(x: Float, geo: Geo, n: Int): Int? {
    if (n == 0 || geo.right <= geo.left || x < geo.left) return null
    val slot = (geo.right - geo.left) / n
    return ((x - geo.left) / slot).toInt().coerceIn(0, n - 1)
}

// ---------------- Ustma-ust ustunlar ----------------

@Immutable
data class StackItem(val label: String, val parts: List<Double>, val detail: String = label) {
    val total: Double get() = parts.sum()
}

/** Har oy bo'yicha turkumlar ulushi. Bo'laklar orasida 2dp fon oralig'i; rang — [colors] (turkumga bog'liq). */
@Composable
fun StackedBarChart(
    stacks: List<StackItem>,
    colors: List<Color>,
    names: List<String>,
    valueText: (Double) -> String,
    axisText: (Double) -> String,
    modifier: Modifier = Modifier,
    height: Dp = 220.dp,
    description: String = "",
) {
    if (stacks.isEmpty()) return
    val ink = chartInk()
    val measurer = rememberTextMeasurer()
    var selected by remember(stacks) { mutableStateOf<Int?>(null) }
    val geo = remember { Geo() }
    Canvas(
        modifier.fillMaxWidth().height(height)
            .semantics { if (description.isNotEmpty()) contentDescription = description }
            .pointerInput(stacks) {
                detectTapGestures { o ->
                    val i = barIndexAt(o.x, geo, stacks.size)
                    selected = if (selected == i) null else i
                }
            },
    ) {
        val maxV = stacks.maxOf { it.total }
        val ticks = niceTicks(0.0, if (maxV > 0) maxV else 1.0)
        val yHi = ticks.last()
        val tickLayouts = ticks.map { measurer.measure(axisText(it), ink.small) }
        val left = tickLayouts.maxOf { it.size.width } + 8.dp.toPx()
        val xLabelH = measurer.measure("0", ink.small).size.height + 6.dp.toPx()
        val top = 8.dp.toPx()
        val right = size.width
        val bottom = size.height - xLabelH
        geo.left = left
        geo.right = right
        fun h(v: Double) = (v / yHi * (bottom - top)).toFloat()

        ticks.forEachIndexed { i, t ->
            val y = bottom - h(t)
            drawLine(ink.grid, Offset(left, y), Offset(right, y), strokeWidth = 1.dp.toPx())
            val l = tickLayouts[i]
            textAt(l, left - 8.dp.toPx() - l.size.width, y - l.size.height / 2)
        }
        val slot = (right - left) / stacks.size
        val bw = min(24.dp.toPx(), slot - 2.dp.toPx()).coerceAtLeast(2.dp.toPx())
        val gap = 2.dp.toPx()
        val labelW = stacks.maxOf { measurer.measure(it.label, ink.small).size.width }.toFloat()
        val every = max(1, ceil((labelW + 6.dp.toPx()) / slot).toInt())
        stacks.forEachIndexed { i, s ->
            val cx = left + slot * i + slot / 2
            var y = bottom
            val visible = s.parts.withIndex().filter { it.value > 0 }
            visible.forEachIndexed { k, (ci, v) ->
                val segH = h(v)
                val isTop = k == visible.lastIndex
                val segTop = y - segH
                val drawBottom = if (k == 0) y else y - gap / 2
                val drawTop = if (isTop) segTop else segTop + gap / 2
                if (drawBottom - drawTop > 0.5f) {
                    val r = if (isTop) min(4.dp.toPx(), bw / 2) else 0f
                    val c = colors[ci % colors.size].let { if (selected != null && selected != i) it.copy(alpha = 0.45f) else it }
                    drawPath(
                        Path().apply {
                            addRoundRect(
                                RoundRect(
                                    Rect(cx - bw / 2, drawTop, cx + bw / 2, drawBottom),
                                    topLeft = CornerRadius(r), topRight = CornerRadius(r),
                                    bottomLeft = CornerRadius.Zero, bottomRight = CornerRadius.Zero,
                                ),
                            )
                        },
                        c,
                    )
                }
                y = segTop
            }
            if ((stacks.size - 1 - i) % every == 0) {
                val l = measurer.measure(s.label, ink.small)
                textAt(l, (cx - l.size.width / 2).coerceIn(left, right - l.size.width), bottom + 4.dp.toPx())
            }
        }
        selected?.let { i ->
            val s = stacks[i]
            val cx = left + slot * i + slot / 2
            // Eng katta 3 bo'lak qiymati oynada; to'liq ro'yxat — jadvalda
            val topParts = s.parts.withIndex().filter { it.value > 0 }.sortedByDescending { it.value }.take(3)
                .joinToString("\n") { "${names.getOrElse(it.index) { "" }}: ${valueText(it.value)}" }
            tooltip(measurer, ink, valueText(s.total), s.detail + if (topParts.isNotEmpty()) "\n" + topParts else "", Offset(cx, bottom - h(s.total)))
        }
    }
}

// ---------------- Halqa (donut) ----------------

@Immutable
data class Slice(val name: String, val value: Double, val color: Color)

/**
 * Turkumlar ulushi. Bo'laklar orasida fon rangidagi oraliq. Markazda — jami yoki tanlangan bo'lak.
 * Aniq solishtirish uchun yonida tartiblangan ro'yxat bo'lishi shart (u izoh ham).
 */
@Composable
fun DonutChart(
    slices: List<Slice>,
    centerValue: String,
    centerLabel: String,
    valueText: (Double) -> String,
    modifier: Modifier = Modifier,
    size: Dp = 180.dp,
    selected: Int? = null,
    onSelect: (Int?) -> Unit = {},
    description: String = "",
) {
    val ink = chartInk()
    val measurer = rememberTextMeasurer()
    val total = slices.sumOf { it.value }
    Canvas(
        modifier.size(size)
            .semantics { if (description.isNotEmpty()) contentDescription = description }
            .pointerInput(slices) {
                detectTapGestures { o ->
                    val c = Offset(this.size.width / 2f, this.size.height / 2f)
                    val d = hypot(o.x - c.x, o.y - c.y)
                    val outer = min(this.size.width, this.size.height) / 2f
                    if (d < outer * 0.45f || d > outer + 8.dp.toPx() || total <= 0) {
                        onSelect(null)
                        return@detectTapGestures
                    }
                    var ang = Math.toDegrees(atan2((o.y - c.y).toDouble(), (o.x - c.x).toDouble())) + 90.0
                    if (ang < 0) ang += 360.0
                    var acc = 0.0
                    for ((i, s) in slices.withIndex()) {
                        acc += s.value / total * 360.0
                        if (ang <= acc) {
                            onSelect(if (selected == i) null else i)
                            break
                        }
                    }
                }
            },
    ) {
        val stroke = 22.dp.toPx()
        val d = min(this.size.width, this.size.height) - stroke - 8.dp.toPx()
        val tl = Offset((this.size.width - d) / 2, (this.size.height - d) / 2)
        if (total <= 0) {
            drawArc(ink.grid, 0f, 360f, false, tl, Size(d, d), style = Stroke(stroke))
        } else {
            val gapDeg = if (slices.count { it.value > 0 } > 1) Math.toDegrees((2.dp.toPx() / (d / 2)).toDouble()).toFloat() else 0f
            var start = -90f
            slices.forEachIndexed { i, s ->
                val sweep = (s.value / total * 360.0).toFloat()
                if (sweep > 0) {
                    val w = if (selected == i) stroke + 6.dp.toPx() else stroke
                    val c = if (selected != null && selected != i) s.color.copy(alpha = 0.45f) else s.color
                    drawArc(c, start + gapDeg / 2, (sweep - gapDeg).coerceAtLeast(0.5f), false, tl, Size(d, d), style = Stroke(w))
                }
                start += sweep
            }
        }
        val sel = selected?.let { slices.getOrNull(it) }
        val v = measurer.measure(sel?.let { valueText(it.value) } ?: centerValue, ink.strong)
        val l = measurer.measure(sel?.name ?: centerLabel, ink.small)
        val cy = this.size.height / 2
        textAt(v, (this.size.width - v.size.width) / 2, cy - v.size.height + 2.dp.toPx())
        textAt(l, (this.size.width - l.size.width) / 2, cy + 2.dp.toPx())
    }
}

/**
 * Turkumlarga rang biriktirish: [rankingTotals] (butun davr bo'yicha) kattaligiga qarab birinchi 7 ta
 * o'z rangini oladi, qolganlari "Boshqa" (8-rang). Davr filtri o'zgarsa ranglar ko'chmaydi.
 */
fun <K> slotMap(rankingTotals: Map<K, Double>): Map<K, Int> {
    val ranked = rankingTotals.entries.filter { it.value > 0 }.sortedByDescending { it.value }.map { it.key }
    val fit = ranked.size <= ChartColors.MAX_SLICES
    return ranked.mapIndexed { i, k -> k to if (fit || i < ChartColors.MAX_SLICES - 1) i else ChartColors.MAX_SLICES - 1 }.toMap()
}
