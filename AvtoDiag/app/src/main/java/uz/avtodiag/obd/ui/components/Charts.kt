package uz.avtodiag.obd.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * Grafik ranglari. Seriya rangi — bitta ko'k (yorug'/qorong'i fon uchun alohida qadam, kontrast ≥ 3:1 tekshirilgan);
 * matnlar seriya rangida emas, oddiy matn rangida yoziladi.
 */
object ChartColors {
    private val SeriesLight = Color(0xFF257DE0)
    private val SeriesDark = Color(0xFF338CED)

    @Composable
    fun isDark(): Boolean = MaterialTheme.colorScheme.surface.luminance() < 0.5f

    @Composable
    fun series(): Color = if (isDark()) SeriesDark else SeriesLight

    /** Ikkinchi darajali (urg'u berilmagan) ustunlar. */
    @Composable
    fun muted(): Color = MaterialTheme.colorScheme.outline

    /** To'r chiziqlari — fondan bir qadam farqli, ingichka. */
    @Composable
    fun grid(): Color = MaterialTheme.colorScheme.outlineVariant
}

/** Gorizontal ustunlar ro'yxatining qatori: nom, qiymat (son) va urg'u. */
data class BarRow(val label: String, val value: Int, val emphasized: Boolean = true)

/**
 * Gorizontal ustunlar: har qatorda nom, ustun (chap tomondan bitta boshlang'ich chiziq) va uchida son.
 * Ustun ≤ 12dp qalin, ma'lumot uchi 4dp yumaloq, asosi to'g'ri burchak; nol qiymat ustun chizmaydi.
 * Urg'u berilmagan qatorlar kulrang (bitta silindr ajralib turganda boshqalari fon bo'ladi).
 */
@Composable
fun BarRows(rows: List<BarRow>, modifier: Modifier = Modifier, labelWidth: Int = 92) {
    val max = rows.maxOfOrNull { it.value }?.takeIf { it > 0 } ?: 1
    val accent = ChartColors.series()
    val muted = ChartColors.muted()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        rows.forEach { row ->
            Row(
                Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    row.label,
                    Modifier.width(labelWidth.dp),
                    style = MaterialTheme.typography.bodyMedium,
                )
                BoxWithConstraints(Modifier.weight(1f)) {
                    // Son uchun joy qoldiriladi — yozuv hech qachon kesilmaydi
                    val barMax = (maxWidth - 44.dp).coerceAtLeast(0.dp)
                    val barWidth = barMax * (row.value.toFloat() / max)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (row.value > 0) {
                            val color = if (row.emphasized) accent else muted
                            Canvas(Modifier.width(barWidth.coerceAtLeast(2.dp)).height(12.dp)) {
                                val r = minOf(4.dp.toPx(), size.width / 2)
                                val path = Path().apply {
                                    addRoundRect(
                                        RoundRect(
                                            left = 0f, top = 0f, right = size.width, bottom = size.height,
                                            topLeftCornerRadius = CornerRadius.Zero,
                                            topRightCornerRadius = CornerRadius(r, r),
                                            bottomRightCornerRadius = CornerRadius(r, r),
                                            bottomLeftCornerRadius = CornerRadius.Zero,
                                        ),
                                    )
                                }
                                drawPath(path, color)
                            }
                        }
                        Text(
                            row.value.toString(),
                            Modifier.padding(start = 6.dp),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }
    }
}
