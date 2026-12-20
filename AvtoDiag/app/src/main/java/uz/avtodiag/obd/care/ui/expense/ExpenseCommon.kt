package uz.avtodiag.obd.care.ui.expense

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import uz.avtodiag.obd.R
import uz.avtodiag.obd.care.logic.DateRange
import uz.avtodiag.obd.care.logic.ExpenseSource
import uz.avtodiag.obd.care.logic.UnifiedExpense
import uz.avtodiag.obd.care.model.UnifiedCategory
import uz.avtodiag.obd.care.ui.ChartColors
import uz.avtodiag.obd.care.ui.IconBadge
import uz.avtodiag.obd.care.ui.dateText
import uz.avtodiag.obd.care.ui.icon
import uz.avtodiag.obd.care.ui.kmText
import uz.avtodiag.obd.care.ui.money
import uz.avtodiag.obd.care.ui.quantityText
import java.time.LocalDate
import java.time.YearMonth

/** Ro'yxat va hisobot davrlari. */
enum class PeriodPreset(@StringRes val label: Int) {
    THIS_MONTH(R.string.period_this_month),
    LAST_MONTH(R.string.period_last_month),
    M3(R.string.period_this_month), // yorlig'i plurals bilan (3 oy)
    M6(R.string.period_this_month),
    THIS_YEAR(R.string.period_this_year),
    ALL(R.string.period_all),
    CUSTOM(R.string.period_custom),
    ;

    /** Davr chegaralari. 3/6 oy — joriy oy bilan birga oxirgi 3/6 kalendar oy. */
    fun range(today: LocalDate, custom: DateRange?): DateRange {
        val ym = YearMonth.from(today)
        return when (this) {
            THIS_MONTH -> DateRange.month(ym)
            LAST_MONTH -> DateRange.month(ym.minusMonths(1))
            M3 -> DateRange(ym.minusMonths(2).atDay(1), today)
            M6 -> DateRange(ym.minusMonths(5).atDay(1), today)
            THIS_YEAR -> DateRange.year(today.year)
            ALL -> DateRange.ALL
            CUSTOM -> custom ?: DateRange.ALL
        }
    }
}

@Composable
fun periodLabel(p: PeriodPreset, custom: DateRange?): String = when (p) {
    PeriodPreset.M3 -> androidx.compose.ui.res.pluralStringResource(R.plurals.n_months, 3, 3)
    PeriodPreset.M6 -> androidx.compose.ui.res.pluralStringResource(R.plurals.n_months, 6, 6)
    PeriodPreset.CUSTOM -> custom?.let { rangeText(it) } ?: stringResource(p.label)
    else -> stringResource(p.label)
}

@Composable
fun rangeText(r: DateRange): String = when {
    r.from == null && r.to == null -> stringResource(R.string.period_all)
    else -> stringResource(R.string.period_range, r.from?.let(::dateText) ?: "…", r.to?.let(::dateText) ?: "…")
}

/** Xarajat nomi: o'z nomi bo'lsa — u, aks holda xizmat turi / yoqilg'i turi / turkum. */
@Composable
fun unifiedTitle(e: UnifiedExpense): String = when (e.source) {
    ExpenseSource.SERVICE -> e.title ?: e.serviceType?.let { stringResource(it.label) } ?: stringResource(e.category.label)
    ExpenseSource.FUEL -> e.fuel?.let { stringResource(it.label) } ?: stringResource(e.category.label)
    ExpenseSource.OTHER -> e.title ?: stringResource(e.category.label)
}

/** Yagona ro'yxat qatori. [carName] — "Barcha avtomobillar" ko'rinishida. */
@Composable
fun UnifiedRow(e: UnifiedExpense, carName: String?, onClick: () -> Unit, modifier: Modifier = Modifier, showDate: Boolean = true) {
    Card(modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconBadge(e.category.icon, MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f)) {
                Text(unifiedTitle(e), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val parts = buildList {
                    if (showDate) add(dateText(e.date))
                    if (e.source == ExpenseSource.FUEL && e.quantity != null && e.fuel != null) add(quantityText(e.quantity, e.fuel))
                    e.mileage?.let { add(kmText(it)) }
                    carName?.let { add(it) }
                }
                if (parts.isNotEmpty()) {
                    Text(
                        parts.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (e.source == ExpenseSource.FUEL && e.title != null) {
                    Text(e.title, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Text(money(e.amount), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** Turkum rangi: [slots] — barqaror tartib (butun davr bo'yicha), 8-o'rin "Boshqalar". */
@Composable
fun categoryColor(c: UnifiedCategory, slots: Map<UnifiedCategory, Int>): Color =
    ChartColors.slot(slots[c] ?: (ChartColors.MAX_SLICES - 1))

/** "Qo'shish" tugmasi: yoqilg'i, texnik xizmat yoki boshqa xarajat. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpenseAddSheet(onDismiss: () -> Unit, onFuel: () -> Unit, onService: () -> Unit, onOther: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 16.dp)) {
            Text(stringResource(R.string.exp_choose_title), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
            ListItem(
                headlineContent = { Text(stringResource(R.string.exp_choose_fuel)) },
                supportingContent = { Text(stringResource(R.string.exp_choose_fuel_desc)) },
                leadingContent = { IconBadge(Icons.Default.LocalGasStation, MaterialTheme.colorScheme.primary) },
                modifier = Modifier.clickable(onClick = onFuel),
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.exp_choose_service)) },
                supportingContent = { Text(stringResource(R.string.exp_choose_service_desc)) },
                leadingContent = { IconBadge(Icons.Default.Build, MaterialTheme.colorScheme.primary) },
                modifier = Modifier.clickable(onClick = onService),
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.exp_choose_other)) },
                supportingContent = { Text(stringResource(R.string.exp_choose_other_desc)) },
                leadingContent = { IconBadge(UnifiedCategory.OTHER.icon, MaterialTheme.colorScheme.primary) },
                modifier = Modifier.clickable(onClick = onOther),
            )
        }
    }
}

/** Byudjet holati matni (ogohlantirish bo'lmasa — null). Korutinadan chaqirish uchun oddiy funksiya qaytaradi. */
@Composable
fun rememberBudgetText(): (uz.avtodiag.obd.care.data.BudgetChecker.Status) -> String? {
    val res = androidx.compose.ui.platform.LocalResources.current
    val cur = stringResource(R.string.currency)
    return androidx.compose.runtime.remember(res, cur) {
        { st ->
            val limit = st.limit
            when {
                limit == null -> null
                st.level == uz.avtodiag.obd.care.logic.BudgetLevel.WARN -> res.getString(
                    R.string.exp_budget_warn_msg, st.percent,
                    uz.avtodiag.obd.care.logic.Money.format(st.spent, cur), uz.avtodiag.obd.care.logic.Money.format(limit, cur),
                )
                st.level == uz.avtodiag.obd.care.logic.BudgetLevel.OVER -> res.getString(
                    R.string.exp_budget_over_msg,
                    uz.avtodiag.obd.care.logic.Money.format(st.spent, cur), uz.avtodiag.obd.care.logic.Money.format(limit, cur),
                )
                else -> null
            }
        }
    }
}
