package uz.avtodiag.obd.care.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uz.avtodiag.obd.R
import uz.avtodiag.obd.care.logic.Dates
import uz.avtodiag.obd.care.logic.Money
import uz.avtodiag.obd.care.logic.Num
import uz.avtodiag.obd.care.model.CarFuel
import uz.avtodiag.obd.care.model.title
import uz.avtodiag.obd.data.db.VehicleEntity
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale

private const val DAY_MS = 86_400_000L

// ---------------- Formatlash ----------------

@Composable
fun appLocale(): Locale = LocalConfiguration.current.locales[0]

@Composable
fun money(amount: Long): String = Money.format(amount, stringResource(R.string.currency))

@Composable
fun money(amount: Double): String = Money.format(amount, stringResource(R.string.currency))

@Composable
fun kmText(km: Int): String = stringResource(R.string.fmt_km, Money.group(km.toLong()))

@Composable
fun num(value: Double, decimals: Int): String = Num.fmt(value, decimals, appLocale())

@Composable
fun daysText(days: Int): String = pluralStringResource(R.plurals.n_days, days, days)

@Composable
fun per100Text(value: Double, fuel: CarFuel): String = stringResource(fuel.unit.per100, num(value, 1))

@Composable
fun quantityText(q: Double, fuel: CarFuel): String = num(q, 2) + "\u00A0" + stringResource(fuel.unit.short)

fun dateText(d: LocalDate): String = Dates.format(d)

@Composable
fun monthTitle(ym: java.time.YearMonth): String = Dates.monthTitle(ym, appLocale())

@Composable
fun monthShort(ym: java.time.YearMonth): String = Dates.monthShort(ym, appLocale())

/** DrawScope ichida ishlatiladigan summa formatlovchisi ("1 250 000 so'm"). */
@Composable
fun rememberMoneyFormat(): (Double) -> String {
    val cur = stringResource(R.string.currency)
    return remember(cur) { { v: Double -> Money.format(v, cur) } }
}

/** DrawScope ichida ishlatiladigan sarf formatlovchisi ("8,4 l/100 km"). */
@Composable
fun rememberPer100Format(fuel: CarFuel): (Double) -> String {
    val pattern = stringResource(fuel.unit.per100)
    val loc = appLocale()
    return remember(pattern, loc) { { v: Double -> String.format(loc, pattern, Num.fmt(v, 1, loc)) } }
}

/** Grafik o'qlari uchun qisqa son ("1,5 mln"). */
@Composable
fun rememberCompact(): (Double) -> String {
    val k = stringResource(R.string.num_thousand)
    val m = stringResource(R.string.num_million)
    val b = stringResource(R.string.num_billion)
    val loc = appLocale()
    return remember(k, m, b, loc) { { v: Double -> Num.compact(v, k, m, b, loc) } }
}

/**
 * "2 350 km yoki 45 kun qoldi" / "1 200 km o'tib ketgan" / "Muddati — bugun".
 * Ikkalasi bo'lsa va biri o'tib ketgan bo'lsa — o'tib ketgani ko'rsatiladi.
 */
@Composable
fun leftText(kmLeft: Int?, daysLeft: Int?): String? {
    val kmOver = kmLeft != null && kmLeft < 0
    val daysOver = daysLeft != null && daysLeft < 0
    return when {
        kmOver -> stringResource(R.string.over_one, kmText(-kmLeft!!))
        daysOver -> stringResource(R.string.over_one, daysText(-daysLeft!!))
        daysLeft == 0 -> stringResource(R.string.due_today)
        kmLeft != null && daysLeft != null -> stringResource(R.string.left_km_or_days, kmText(kmLeft), daysText(daysLeft))
        kmLeft != null -> stringResource(R.string.left_one, kmText(kmLeft))
        daysLeft != null -> stringResource(R.string.left_one, daysText(daysLeft))
        else -> null
    }
}

// ---------------- Raqam maydonlari ----------------

/** Raqamlarni uchtalab guruhlab ko'rsatadi ("1 250 000"); ichki qiymat — faqat raqamlar. */
object DigitGrouping : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val out = StringBuilder()
        val toOut = IntArray(raw.length + 1)
        raw.forEachIndexed { i, c ->
            if (i > 0 && (raw.length - i) % 3 == 0) out.append(' ')
            toOut[i] = out.length
            out.append(c)
        }
        toOut[raw.length] = out.length
        val toRaw = IntArray(out.length + 1)
        var digits = 0
        for (t in 0..out.length) {
            toRaw[t] = digits
            if (t < out.length && out[t] != ' ') digits++
        }
        return TransformedText(
            AnnotatedString(out.toString()),
            object : OffsetMapping {
                override fun originalToTransformed(offset: Int) = toOut[offset.coerceIn(0, raw.length)]
                override fun transformedToOriginal(offset: Int) = toRaw[offset.coerceIn(0, out.length)]
            },
        )
    }
}

/** Summa (so'm): faqat raqamlar, yozilayotganda bo'sh joy bilan guruhlanadi. */
@Composable
fun MoneyField(
    digits: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    error: String? = null,
    supporting: String? = null,
    imeAction: ImeAction = ImeAction.Next,
) {
    OutlinedTextField(
        value = digits,
        onValueChange = { s -> onChange(s.filter(Char::isDigit).trimStart('0').take(12)) },
        label = { Text(label) },
        suffix = { Text(stringResource(R.string.currency)) },
        singleLine = true,
        isError = error != null,
        supportingText = (error ?: supporting)?.let { { Text(it) } },
        visualTransformation = DigitGrouping,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = imeAction),
        modifier = modifier.fillMaxWidth(),
    )
}

/** Butun son (masalan, probeg) — guruhlangan. */
@Composable
fun IntField(
    digits: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    error: String? = null,
    supporting: String? = null,
    suffix: String? = null,
    maxLength: Int = 9,
    grouping: Boolean = true,
) {
    OutlinedTextField(
        value = digits,
        onValueChange = { s -> onChange(s.filter(Char::isDigit).take(maxLength)) },
        label = { Text(label) },
        suffix = suffix?.let { { Text(it) } },
        singleLine = true,
        isError = error != null,
        supportingText = (error ?: supporting)?.let { { Text(it) } },
        visualTransformation = if (grouping) DigitGrouping else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
        modifier = modifier.fillMaxWidth(),
    )
}

/** O'nli son: vergul ham, nuqta ham qabul qilinadi. */
@Composable
fun DecimalField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    error: String? = null,
    supporting: String? = null,
    suffix: String? = null,
    decimals: Int = 2,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { s ->
            var sep = false
            var frac = 0
            val clean = buildString {
                s.forEach { c ->
                    when {
                        c.isDigit() && (!sep || frac < decimals) -> { append(c); if (sep) frac++ }
                        (c == ',' || c == '.') && !sep -> { append(c); sep = true }
                    }
                }
            }
            onChange(clean.take(12))
        },
        label = { Text(label) },
        suffix = suffix?.let { { Text(it) } },
        singleLine = true,
        isError = error != null,
        supportingText = (error ?: supporting)?.let { { Text(it) } },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
        modifier = modifier.fillMaxWidth(),
    )
}

/** Oddiy matn maydoni. */
@Composable
fun TextInput(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    error: String? = null,
    singleLine: Boolean = true,
    maxLength: Int = 60,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.Sentences,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.take(maxLength)) },
        label = { Text(label) },
        singleLine = singleLine,
        minLines = if (singleLine) 1 else 2,
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        keyboardOptions = KeyboardOptions(capitalization = capitalization, imeAction = if (singleLine) ImeAction.Next else ImeAction.Default),
        modifier = modifier.fillMaxWidth(),
    )
}

/** Avvalgi yozuvlardan taklif qiluvchi maydon (servis markazi, zapravka, brend...). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SuggestField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    suggestions: List<String>,
    modifier: Modifier = Modifier,
    error: String? = null,
    maxLength: Int = 60,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.Sentences,
) {
    var expanded by remember { mutableStateOf(false) }
    val q = value.trim()
    val filtered = remember(q, suggestions) {
        suggestions.filter { it.contains(q, ignoreCase = true) && !it.equals(q, ignoreCase = true) }.take(6)
    }
    val show = expanded && filtered.isNotEmpty()
    ExposedDropdownMenuBox(expanded = show, onExpandedChange = { expanded = it }, modifier = modifier) {
        OutlinedTextField(
            value = value,
            onValueChange = { onChange(it.take(maxLength)); expanded = true },
            label = { Text(label) },
            singleLine = true,
            isError = error != null,
            supportingText = error?.let { { Text(it) } },
            keyboardOptions = KeyboardOptions(capitalization = capitalization, imeAction = ImeAction.Next),
            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryEditable).fillMaxWidth(),
        )
        ExposedDropdownMenu(expanded = show, onDismissRequest = { expanded = false }) {
            filtered.forEach { s ->
                DropdownMenuItem(text = { Text(s) }, onClick = { onChange(s); expanded = false })
            }
        }
    }
}

/** Ro'yxatdan tanlash maydoni. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> DropdownField(
    label: String,
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    optionLabel: @Composable (T) -> String,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }, modifier = modifier) {
        OutlinedTextField(
            value = optionLabel(selected),
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { o ->
                DropdownMenuItem(
                    text = { Text(optionLabel(o)) },
                    onClick = { onSelect(o); expanded = false },
                    trailingIcon = if (o == selected) ({ Icon(Icons.Default.Check, null) }) else null,
                )
            }
        }
    }
}

// ---------------- Sana va vaqt ----------------

/** Sana maydoni: bosilganda kalendar ochiladi. [max]/[min] dan tashqari kunlar tanlanmaydi. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateField(
    label: String,
    date: LocalDate?,
    onChange: (LocalDate?) -> Unit,
    modifier: Modifier = Modifier,
    max: LocalDate? = null,
    min: LocalDate? = null,
    clearable: Boolean = false,
    error: String? = null,
    supporting: String? = null,
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedTextField(
            value = date?.let(Dates::format).orEmpty(),
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text(label) },
            trailingIcon = { Icon(Icons.Default.CalendarMonth, null) },
            isError = error != null,
            supportingText = (error ?: supporting)?.let { { Text(it) } },
            modifier = Modifier.fillMaxWidth(),
        )
        Box(Modifier.matchParentSize().clickable { open = true })
    }
    if (open) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = (date ?: LocalDate.now()).let { d ->
                listOfNotNull(d, max).min().let { c -> listOfNotNull(c, min).max() }
            }.toEpochDay() * DAY_MS,
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                    val d = LocalDate.ofEpochDay(Math.floorDiv(utcTimeMillis, DAY_MS))
                    return (max == null || !d.isAfter(max)) && (min == null || !d.isBefore(min))
                }

                override fun isSelectableYear(year: Int): Boolean =
                    (max == null || year <= max.year) && (min == null || year >= min.year)
            },
        )
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { onChange(LocalDate.ofEpochDay(Math.floorDiv(it, DAY_MS))) }
                    open = false
                }) { Text(stringResource(R.string.action_ok)) }
            },
            dismissButton = {
                Row {
                    if (clearable && date != null) {
                        TextButton(onClick = { onChange(null); open = false }) { Text(stringResource(R.string.action_clear)) }
                    }
                    TextButton(onClick = { open = false }) { Text(stringResource(R.string.action_cancel)) }
                }
            },
        ) { DatePicker(state) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeField(label: String, time: LocalTime, onChange: (LocalTime) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedTextField(
            value = "%02d:%02d".format(time.hour, time.minute),
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text(label) },
            trailingIcon = { Icon(Icons.Default.Schedule, null) },
            modifier = Modifier.fillMaxWidth(),
        )
        Box(Modifier.matchParentSize().clickable { open = true })
    }
    if (open) TimePickDialog(label, time, onPick = { onChange(it); open = false }, onDismiss = { open = false })
}

/** Soat tanlash oynasi (24 soatlik). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimePickDialog(title: String, initial: LocalTime, onPick: (LocalTime) -> Unit, onDismiss: () -> Unit) {
    val state = rememberTimePickerState(initial.hour, initial.minute, is24Hour = true)
    TimePickerDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        confirmButton = {
            TextButton(onClick = { onPick(LocalTime.of(state.hour, state.minute)) }) { Text(stringResource(R.string.action_ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    ) { TimePicker(state) }
}

// ---------------- Umumiy bloklar ----------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CareTopBar(
    title: String,
    onBack: (() -> Unit)? = null,
    actions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {},
) {
    TopAppBar(
        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = {
            if (onBack != null) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) }
            }
        },
        actions = actions,
    )
}

/**
 * Sarlavhadagi avtomobil tanlagichi: bosilganda garajdagi avtomobillar ro'yxati.
 * [allowAll] — "Barcha avtomobillar" bandi (null tanlanadi).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CarSwitcherBar(
    cars: List<VehicleEntity>,
    selectedId: Long?,
    onSelect: (Long?) -> Unit,
    fallbackTitle: String,
    allowAll: Boolean = false,
    onBack: (() -> Unit)? = null,
    actions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {},
) {
    var open by remember { mutableStateOf(false) }
    val selected = cars.firstOrNull { it.id == selectedId }
    val title = when {
        selected != null -> selected.title
        allowAll && selectedId == null && cars.isNotEmpty() -> stringResource(R.string.all_cars)
        else -> fallbackTitle
    }
    TopAppBar(
        title = {
            Box {
                Row(
                    Modifier.clip(RoundedCornerShape(8.dp)).clickable(enabled = cars.size > 1 || allowAll && cars.isNotEmpty()) { open = true }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f, fill = false)) {
                        Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleLarge)
                        selected?.plate?.takeIf { it.isNotBlank() }?.let {
                            Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (cars.size > 1 || allowAll && cars.isNotEmpty()) Icon(Icons.Default.ArrowDropDown, stringResource(R.string.choose_car))
                }
                DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                    if (allowAll) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.all_cars)) },
                            onClick = { onSelect(null); open = false },
                            trailingIcon = if (selectedId == null) ({ Icon(Icons.Default.Check, null) }) else null,
                        )
                    }
                    cars.forEach { c ->
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(c.title)
                                    c.plate?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                                }
                            },
                            leadingIcon = { Icon(Icons.Default.DirectionsCar, null) },
                            onClick = { onSelect(c.id); open = false },
                            trailingIcon = if (c.id == selectedId) ({ Icon(Icons.Default.Check, null) }) else null,
                        )
                    }
                }
            }
        },
        navigationIcon = {
            if (onBack != null) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) }
            }
        },
        actions = actions,
    )
}

/** Bo'sh holat: belgi, sarlavha, izoh va (bo'lsa) asosiy tugma. */
@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    text: String? = null,
    action: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
            Icon(icon, null, Modifier.padding(20.dp).size(40.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
        }
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        text?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
        if (action != null && onAction != null) {
            androidx.compose.material3.Button(onClick = onAction) { Text(action) }
        }
    }
}

/** Bo'lim sarlavhasi (o'ngda ixtiyoriy havola). */
@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        if (action != null && onAction != null) TextButton(onClick = onAction) { Text(action) }
    }
}

/** Rangli doiradagi belgi (xizmat turi, turkum...). */
@Composable
fun IconBadge(icon: ImageVector, tint: Color, modifier: Modifier = Modifier, size: Dp = 40.dp) {
    Box(
        modifier.size(size).clip(CircleShape).background(tint.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(size * 0.55f))
    }
}

/** Holat yorlig'i ("Faol", "Muddati o'tgan"...). */
@Composable
fun StatusPill(text: String, color: Color, modifier: Modifier = Modifier) {
    Surface(shape = RoundedCornerShape(50), color = color.copy(alpha = 0.16f), modifier = modifier) {
        Text(
            text,
            Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
            style = MaterialTheme.typography.labelMedium,
            color = color,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

/** Oraliq qancha o'tgani (0..1+): rang holatga mos. */
@Composable
fun UsageBar(progress: Double, color: Color, modifier: Modifier = Modifier) {
    LinearProgressIndicator(
        progress = { progress.toFloat().coerceIn(0f, 1f) },
        modifier = modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
        color = color,
        trackColor = MaterialTheme.colorScheme.surfaceVariant,
        drawStopIndicator = {},
        gapSize = 0.dp,
    )
}

/** Kichik ko'rsatkich kartasi: sarlavha va qiymat. */
@Composable
fun StatTile(label: String, value: String, modifier: Modifier = Modifier, sub: String? = null, valueColor: Color = Color.Unspecified) {
    androidx.compose.material3.Card(modifier) {
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
            Spacer(Modifier.height(4.dp))
            Text(value, style = MaterialTheme.typography.titleMedium, color = valueColor, maxLines = 2)
            sub?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

@Composable
fun ConfirmDialog(
    text: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    title: String? = null,
    confirm: String = stringResource(R.string.action_delete),
    destructive: Boolean = true,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = title?.let { { Text(it) } },
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = { onConfirm(); onDismiss() }) {
                Text(confirm, color = if (destructive) MaterialTheme.colorScheme.error else Color.Unspecified)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** Matn maydonidagi qiymatni avtomobil probegiga qarab tekshiruvchi dialog (kam bo'lsa — ogohlantirish). */
@Composable
fun MileageDialog(current: Int?, onSave: (Int) -> Unit, onDismiss: () -> Unit) {
    var digits by remember { mutableStateOf(current?.toString().orEmpty()) }
    var warned by remember { mutableStateOf(false) }
    val value = digits.toIntOrNull()
    val lower = value != null && current != null && value < current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.km_update_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                current?.let { Text(stringResource(R.string.km_current, kmText(it)), style = MaterialTheme.typography.bodyMedium) }
                IntField(digits, { digits = it; warned = false }, stringResource(R.string.field_mileage))
                if (lower && warned) {
                    Text(
                        stringResource(R.string.km_lower_warn, kmText(current!!)),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = value != null && value <= uz.avtodiag.obd.care.logic.CareLimits.MAX_KM,
                onClick = {
                    if (lower && !warned) warned = true else {
                        onSave(value!!)
                        onDismiss()
                    }
                },
            ) { Text(stringResource(if (lower && warned) R.string.km_save_anyway else R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

// ---------------- Rasm ----------------

private object PhotoCache : LruCache<String, Bitmap>(16 * 1024 * 1024) {
    override fun sizeOf(key: String, value: Bitmap) = value.byteCount
}

/** Ichki xotiradagi rasm (asinxron yuklanadi, kichraytirilgan nusxa keshlanadi). */
@Composable
fun PhotoImage(file: File?, modifier: Modifier = Modifier, maxSide: Int = 900, placeholder: @Composable () -> Unit = {}) {
    val key = file?.let { "${it.absolutePath}:${it.lastModified()}:$maxSide" }
    val bmp by produceState(key?.let { PhotoCache.get(it) }, key) {
        if (file == null || key == null || value != null) return@produceState
        value = withContext(Dispatchers.IO) {
            runCatching {
                val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.absolutePath, b)
                var s = 1
                while (maxOf(b.outWidth, b.outHeight) / (s * 2) >= maxSide) s *= 2
                BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = s })
            }.getOrNull()?.also { PhotoCache.put(key, it) }
        }
    }
    val b = bmp
    if (b != null) {
        Image(b.asImageBitmap(), null, modifier, contentScale = ContentScale.Crop)
    } else {
        Box(modifier, contentAlignment = Alignment.Center) { placeholder() }
    }
}

/** Avtomobil rasmi yoki belgisi. */
@Composable
fun CarAvatar(photo: File?, modifier: Modifier = Modifier, size: Dp = 56.dp) {
    Box(
        modifier.size(size).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        PhotoImage(photo, Modifier.size(size), maxSide = 400) {
            Icon(Icons.Default.DirectionsCar, null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(size * 0.55f))
        }
    }
}

/** Ikki ustunli "nom — qiymat" qatori. */
@Composable
fun LabelValue(label: String, value: String, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.End, modifier = Modifier.weight(1.3f))
    }
}
