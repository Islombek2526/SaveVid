package uz.avtodiag.obd.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.DateFormat
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Feedback
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.core.os.LocaleListCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import uz.avtodiag.obd.BuildConfig
import uz.avtodiag.obd.R
import uz.avtodiag.obd.care.data.CarePrefs
import uz.avtodiag.obd.care.data.CareSettings
import uz.avtodiag.obd.care.data.ReminderRepository
import uz.avtodiag.obd.care.data.SampleData
import uz.avtodiag.obd.care.data.ThemeMode
import uz.avtodiag.obd.care.logic.TireSeason
import uz.avtodiag.obd.care.notify.ReminderNotifier
import uz.avtodiag.obd.care.notify.ReminderScheduler
import uz.avtodiag.obd.care.ui.CareTopBar
import uz.avtodiag.obd.care.ui.DropdownField
import uz.avtodiag.obd.care.ui.Snack
import uz.avtodiag.obd.care.ui.TimePickDialog
import uz.avtodiag.obd.care.ui.appLocale
import uz.avtodiag.obd.care.ui.reminders.notificationsPermissionNeeded
import uz.avtodiag.obd.care.ui.reminders.openNotificationSettings
import uz.avtodiag.obd.care.ui.reminders.rememberNotificationGate
import uz.avtodiag.obd.care.ui.settings.BackupSection
import uz.avtodiag.obd.care.ui.settings.BackupViewModel
import uz.avtodiag.obd.data.VehicleSession
import uz.avtodiag.obd.data.settings.AppSettings
import uz.avtodiag.obd.data.settings.SettingsRepository
import uz.avtodiag.obd.ui.components.ProfilePicker
import uz.avtodiag.obd.util.cleanDecimal
import java.time.LocalTime
import java.time.Month
import java.time.MonthDay
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repo: SettingsRepository,
    private val vehicles: VehicleSession,
    private val care: CarePrefs,
    private val reminders: ReminderRepository,
    private val notifier: ReminderNotifier,
    private val sample: SampleData,
    @param:ApplicationContext private val app: Context,
) : ViewModel() {
    val settings = repo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())
    val careSettings: StateFlow<CareSettings?> = care.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Model shu mashina guruhiga yoziladi (ulangan bo'lsa — joriy, aks holda oxirgi ko'rilgan). */
    val activeVehicle = vehicles.active.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    fun setProfile(id: String) = viewModelScope.launch { vehicles.setProfile(id) }
    fun setKeepScreenOn(v: Boolean) = viewModelScope.launch { repo.setKeepScreenOn(v) }
    fun setAutoConnect(v: Boolean) = viewModelScope.launch { repo.setAutoConnect(v) }
    fun setTank(v: Double) = viewModelScope.launch { repo.setTank(v) }
    fun setGasCapacity(v: Double) = viewModelScope.launch { repo.setGasCapacity(v) }
    fun setFuelPrice(v: Double) = viewModelScope.launch { repo.setFuelPrice(v) }
    fun setDisplacement(v: Double) = viewModelScope.launch { repo.setDisplacement(v) }

    /**
     * Ilova tili; bo'sh — telefon tili (rus yoki ingliz bo'lsa o'sha matnlar, boshqa tillarda — o'zbekcha).
     * AppCompat tanlovni o'zi saqlaydi; nusxasi fon bildirishnomalari uchun CarePrefs ga ham yoziladi.
     */
    fun setLanguage(tag: String) = viewModelScope.launch {
        care.setLanguage(tag)
        AppCompatDelegate.setApplicationLocales(
            if (tag.isEmpty()) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(tag),
        )
        // Bildirishnoma kanallari nomi ham yangi tilda bo'lsin
        runCatching { notifier.ensureChannels() }
    }

    fun languageTag(): String {
        val list = AppCompatDelegate.getApplicationLocales()
        return if (list.isEmpty) "" else list[0]?.language.orEmpty()
    }

    fun setTheme(t: ThemeMode) = viewModelScope.launch { care.setTheme(t) }

    fun setNotifications(on: Boolean) = viewModelScope.launch {
        care.setNotifications(on)
        if (on) {
            val s = care.current()
            ReminderScheduler.schedule(app, s.notifyHour, s.notifyMinute, replace = false)
        } else {
            notifier.cancelAll()
        }
    }

    fun setNotifyTime(t: LocalTime) = viewModelScope.launch {
        care.setNotifyTime(t.hour, t.minute)
        ReminderScheduler.schedule(app, t.hour, t.minute, replace = true)
    }

    fun setSeason(new: TireSeason) = viewModelScope.launch {
        val old = care.current().season
        if (old == new) return@launch
        care.setSeason(new)
        reminders.applySeason(old, new)
    }

    fun markPermissionAsked() = viewModelScope.launch { care.setPermissionAsked() }

    /** Faqat debug yig'ilmasida: sinov uchun namuna ma'lumotlar. */
    fun addSampleData(done: String) = viewModelScope.launch {
        if (!BuildConfig.DEBUG) return@launch
        sample.add()
        Snack.show(done)
    }
    fun systemAllowed(): Boolean = notifier.systemAllowed()
}

/** Sozlamalardan ochiladigan ekranlar. */
class SettingsActions(val onBack: () -> Unit, val onGuide: () -> Unit, val onPrivacy: () -> Unit)

private enum class SettingsDialog { LANGUAGE, THEME, TIME, WINTER, SUMMER }

private val LANGUAGES = listOf("uz" to "Oʻzbekcha", "ru" to "Русский", "en" to "English")

@Composable
fun SettingsScreen(actions: SettingsActions, vm: SettingsViewModel = hiltViewModel(), backup: BackupViewModel = hiltViewModel()) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val careState by vm.careSettings.collectAsStateWithLifecycle()
    val vehicle by vm.activeVehicle.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var dialog by rememberSaveable { mutableStateOf<SettingsDialog?>(null) }
    var allowed by remember { mutableStateOf(vm.systemAllowed()) }
    LifecycleResumeEffect(Unit) {
        allowed = vm.systemAllowed()
        onPauseOrDispose {}
    }
    val gate = rememberNotificationGate(
        asked = careState?.notifPermissionAsked ?: true,
        onAsked = { vm.markPermissionAsked() },
        onFinished = { allowed = vm.systemAllowed() },
    )

    Scaffold(topBar = { CareTopBar(stringResource(R.string.settings_title), onBack = actions.onBack) }) { padding ->
        val c = careState ?: return@Scaffold
        val time = LocalTime.of(c.notifyHour, c.notifyMinute)
        val timeText = "%02d:%02d".format(time.hour, time.minute)
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            // ---- Umumiy ----
            Group(stringResource(R.string.set_general))
            val lang = vm.languageTag()
            SettingRow(Icons.Default.Language, stringResource(R.string.settings_language), languageName(lang)) { dialog = SettingsDialog.LANGUAGE }
            SettingRow(Icons.Default.DarkMode, stringResource(R.string.set_theme), themeName(c.theme)) { dialog = SettingsDialog.THEME }
            SettingRow(
                Icons.Default.Straighten,
                stringResource(R.string.set_units),
                stringResource(R.string.set_units_value, stringResource(R.string.currency)) + "\n" + stringResource(R.string.set_units_hint),
            )
            HorizontalDivider()

            // ---- Bildirishnomalar ----
            Group(stringResource(R.string.set_notifications))
            ListItem(
                leadingContent = { Icon(Icons.Default.Notifications, null) },
                headlineContent = { Text(stringResource(R.string.set_notify_switch)) },
                supportingContent = {
                    Text(if (c.notificationsOn) stringResource(R.string.set_notify_daily, timeText) else stringResource(R.string.set_notify_off))
                },
                trailingContent = { Switch(checked = c.notificationsOn, onCheckedChange = null) },
                modifier = Modifier.toggleable(value = c.notificationsOn, role = Role.Switch) { on ->
                    vm.setNotifications(on)
                    if (on) gate()
                },
            )
            if (c.notificationsOn && !allowed) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 56.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.set_notify_blocked),
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    TextButton(onClick = {
                        if (!c.notifPermissionAsked && notificationsPermissionNeeded(context)) gate() else openNotificationSettings(context)
                    }) { Text(stringResource(R.string.set_notify_enable)) }
                }
            }
            SettingRow(Icons.Default.Schedule, stringResource(R.string.set_notify_time), timeText, enabled = c.notificationsOn) {
                dialog = SettingsDialog.TIME
            }
            SettingRow(Icons.Default.Tune, stringResource(R.string.set_channels), stringResource(R.string.set_channels_hint)) {
                openNotificationSettings(context)
            }
            SettingRow(Icons.AutoMirrored.Filled.HelpOutline, stringResource(R.string.ng_title), null, onClick = actions.onGuide)
            HorizontalDivider()

            // ---- Shina mavsumi ----
            Group(stringResource(R.string.set_tires))
            SettingRow(Icons.Default.AcUnit, stringResource(R.string.set_tires_winter), monthDayText(c.season.winter)) { dialog = SettingsDialog.WINTER }
            SettingRow(Icons.Default.WbSunny, stringResource(R.string.set_tires_summer), monthDayText(c.season.summer)) { dialog = SettingsDialog.SUMMER }
            Note(stringResource(R.string.set_tires_hint))
            HorizontalDivider()

            // ---- Zaxira nusxa ----
            Group(stringResource(R.string.bk_title))
            BackupSection(backup) { icon, title, value, onClick -> SettingRow(icon, title, value, onClick = onClick) }
            HorizontalDivider()

            // ---- Diagnostika ----
            Group(stringResource(R.string.tab_diag))
            Text(
                stringResource(R.string.settings_vehicle),
                Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                style = MaterialTheme.typography.bodyMedium,
            )
            // Model faqat shu yerda tanlanadi — Bloklar, VIN, Lampalar ekranlari shuni ishlatadi
            ProfilePicker(s.vehicleProfileId, vm::setProfile, Modifier.padding(horizontal = 16.dp))
            Note(vehicle?.let { stringResource(R.string.settings_vehicle_for, it.name) } ?: stringResource(R.string.settings_vehicle_none))
            ListItem(
                leadingContent = { Icon(Icons.Default.Smartphone, null) },
                headlineContent = { Text(stringResource(R.string.settings_keep_screen_on)) },
                trailingContent = { Switch(checked = s.keepScreenOn, onCheckedChange = null) },
                modifier = Modifier.toggleable(value = s.keepScreenOn, role = Role.Switch) { vm.setKeepScreenOn(it) },
            )
            ListItem(
                leadingContent = { Icon(Icons.Default.BluetoothConnected, null) },
                headlineContent = { Text(stringResource(R.string.settings_auto_connect)) },
                supportingContent = { Text(stringResource(R.string.settings_auto_connect_hint)) },
                trailingContent = { Switch(checked = s.autoConnect, onCheckedChange = null) },
                modifier = Modifier.toggleable(value = s.autoConnect, role = Role.Switch) { vm.setAutoConnect(it) },
            )
            Text(
                stringResource(R.string.settings_fuel),
                Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
                style = MaterialTheme.typography.labelLarge,
            )
            NumberField(
                label = stringResource(R.string.settings_fuel_price, stringResource(fuelName(s.fuelType))),
                initial = s.fuelPrice, suffix = stringResource(R.string.currency),
                onChange = vm::setFuelPrice,
            )
            NumberField(
                label = stringResource(R.string.settings_displacement),
                initial = s.displacementL, suffix = "L",
                supporting = stringResource(R.string.settings_displacement_hint),
                onChange = vm::setDisplacement,
            )
            NumberField(
                label = stringResource(R.string.settings_tank),
                initial = s.tankL, suffix = "L",
                supporting = stringResource(R.string.settings_tank_hint),
                onChange = vm::setTank,
            )
            NumberField(
                label = stringResource(R.string.settings_gas),
                initial = s.gasCapacity, suffix = "L / m³",
                supporting = stringResource(R.string.settings_gas_hint),
                onChange = vm::setGasCapacity,
            )
            HorizontalDivider(Modifier.padding(top = 8.dp))

            // ---- Ilova haqida ----
            Group(stringResource(R.string.settings_about))
            SettingRow(Icons.Default.Info, stringResource(R.string.app_name), stringResource(R.string.set_version, BuildConfig.VERSION_NAME))
            Note(stringResource(R.string.about_text))
            SettingRow(Icons.Default.PrivacyTip, stringResource(R.string.set_privacy), null, onClick = actions.onPrivacy)
            val email = stringResource(R.string.feedback_email)
            if (email.isNotBlank()) {
                SettingRow(Icons.Default.Feedback, stringResource(R.string.set_feedback), email) { sendFeedback(context, email) }
            }
            if (BuildConfig.DEBUG) {
                val added = stringResource(R.string.sample_added)
                SettingRow(Icons.Default.Science, stringResource(R.string.sample_data), null) { vm.addSampleData(added) }
            }
        }

        when (dialog) {
            SettingsDialog.LANGUAGE -> ChoiceDialog(
                title = stringResource(R.string.settings_language),
                options = listOf("" to stringResource(R.string.set_lang_system)) + LANGUAGES,
                selected = vm.languageTag(),
                onPick = { tag -> dialog = null; vm.setLanguage(tag) },
                onDismiss = { dialog = null },
            )
            SettingsDialog.THEME -> ChoiceDialog(
                title = stringResource(R.string.set_theme),
                options = ThemeMode.entries.map { it to themeName(it) },
                selected = c.theme,
                onPick = { t -> dialog = null; vm.setTheme(t) },
                onDismiss = { dialog = null },
            )
            SettingsDialog.TIME -> TimePickDialog(stringResource(R.string.set_notify_time), time, onPick = {
                dialog = null
                vm.setNotifyTime(it)
            }, onDismiss = { dialog = null })
            SettingsDialog.WINTER -> MonthDayDialog(stringResource(R.string.set_tires_winter), c.season.winter, other = c.season.summer, onPick = {
                dialog = null
                vm.setSeason(c.season.copy(winter = it))
            }, onDismiss = { dialog = null })
            SettingsDialog.SUMMER -> MonthDayDialog(stringResource(R.string.set_tires_summer), c.season.summer, other = c.season.winter, onPick = {
                dialog = null
                vm.setSeason(c.season.copy(summer = it))
            }, onDismiss = { dialog = null })
            null -> Unit
        }
    }
}

@Composable
private fun languageName(tag: String): String =
    LANGUAGES.firstOrNull { it.first == tag }?.second ?: stringResource(R.string.set_lang_system)

@Composable
private fun themeName(t: ThemeMode): String = stringResource(
    when (t) {
        ThemeMode.SYSTEM -> R.string.set_theme_system
        ThemeMode.LIGHT -> R.string.set_theme_light
        ThemeMode.DARK -> R.string.set_theme_dark
    },
)

/** "15-noyabr", "15 ноября", "November 15" — tilning o'z tartibida. */
@Composable
private fun monthDayText(m: MonthDay): String {
    val locale = appLocale()
    val pattern = remember(locale) { DateFormat.getBestDateTimePattern(locale, "dMMMM") }
    return m.atYear(2000).format(DateTimeFormatter.ofPattern(pattern, locale))
}

private fun sendFeedback(context: Context, email: String) {
    val intent = Intent(Intent.ACTION_SENDTO, ("mailto:" + Uri.encode(email)).toUri())
        .putExtra(Intent.EXTRA_EMAIL, arrayOf(email))
        .putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.set_feedback_subject, BuildConfig.VERSION_NAME))
    runCatching { context.startActivity(intent) }.onFailure { Snack.show(context.getString(R.string.set_no_app)) }
}

@Composable
private fun Group(title: String) {
    Text(
        title,
        Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 4.dp),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun Note(text: String) {
    Text(
        text,
        Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Bitta sozlama qatori: [onClick] yo'q bo'lsa — faqat ma'lumot. */
@Composable
private fun SettingRow(icon: ImageVector, title: String, value: String?, enabled: Boolean = true, onClick: (() -> Unit)? = null) {
    val alpha = if (enabled) 1f else 0.38f
    val colors = ListItemDefaults.colors(
        headlineColor = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha),
        supportingColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha),
        leadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha),
    )
    ListItem(
        leadingContent = { Icon(icon, null) },
        headlineContent = { Text(title) },
        supportingContent = value?.let { { Text(it) } },
        colors = colors,
        modifier = if (onClick != null) Modifier.clickable(enabled = enabled, onClick = onClick) else Modifier,
    )
}

@Composable
private fun <T> ChoiceDialog(title: String, options: List<Pair<T, String>>, selected: T, onPick: (T) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                options.forEach { (value, label) ->
                    Row(
                        Modifier.fillMaxWidth().selectable(selected = value == selected, role = Role.RadioButton) { onPick(value) }
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = value == selected, onClick = null)
                        Text(label, Modifier.padding(start = 16.dp), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** Oy va kun tanlash (yil kerak emas). [other] — ikkinchi mavsum sanasi: bir xil bo'lmasligi kerak. */
@Composable
private fun MonthDayDialog(title: String, initial: MonthDay, other: MonthDay, onPick: (MonthDay) -> Unit, onDismiss: () -> Unit) {
    var month by rememberSaveable { mutableStateOf(initial.month) }
    var day by rememberSaveable { mutableIntStateOf(initial.dayOfMonth) }
    val locale = appLocale()
    val value = MonthDay.of(month, day.coerceAtMost(month.maxLength()))
    val same = value == other
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DropdownField(
                        stringResource(R.string.set_day), (1..month.maxLength()).toList(), value.dayOfMonth, { day = it },
                        { it.toString() }, Modifier.weight(0.4f),
                    )
                    DropdownField(
                        stringResource(R.string.set_month), Month.entries, month, { month = it },
                        { monthName(it, locale) }, Modifier.weight(0.6f),
                    )
                }
                if (same) {
                    Text(stringResource(R.string.set_tires_same), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = { TextButton(onClick = { onPick(value) }, enabled = !same) { Text(stringResource(R.string.action_ok)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

private fun monthName(m: Month, locale: Locale): String =
    m.getDisplayName(TextStyle.FULL_STANDALONE, locale).replaceFirstChar { it.titlecase(locale) }

@Composable
private fun NumberField(label: String, initial: Double, suffix: String, supporting: String? = null, onChange: (Double) -> Unit) {
    fun format(v: Double) = if (v > 0) v.toBigDecimal().stripTrailingZeros().toPlainString() else ""
    var text by rememberSaveable { mutableStateOf(format(initial)) }
    var focused by remember { mutableStateOf(false) }
    // Qiymat tashqaridan o'zgarsa — faqat foydalanuvchi yozmayotganda yangilaymiz
    // (aks holda "1." yozilayotganda saqlangan 1.0 matnni "1" ga qaytarib, nuqta qo'yib bo'lmasdi)
    LaunchedEffect(initial) {
        if (!focused && (text.toDoubleOrNull() ?: 0.0) != initial) text = format(initial)
    }
    OutlinedTextField(
        value = text,
        onValueChange = { v ->
            text = cleanDecimal(v)
            onChange(text.toDoubleOrNull() ?: 0.0)
        },
        label = { Text(label) },
        suffix = { Text(suffix) },
        supportingText = supporting?.let { { Text(it) } },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).onFocusChanged { focused = it.isFocused },
    )
}
