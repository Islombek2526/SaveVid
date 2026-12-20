package uz.avtodiag.obd.care.ui.reminders

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import uz.avtodiag.obd.R
import uz.avtodiag.obd.care.logic.Dates
import uz.avtodiag.obd.care.logic.ReminderItem
import uz.avtodiag.obd.care.logic.ReminderSource
import uz.avtodiag.obd.care.logic.ReminderState
import uz.avtodiag.obd.care.model.ExpenseCategory
import uz.avtodiag.obd.care.ui.IconBadge
import uz.avtodiag.obd.care.ui.UsageBar
import uz.avtodiag.obd.care.ui.dateText
import uz.avtodiag.obd.care.ui.daysText
import uz.avtodiag.obd.care.ui.icon
import uz.avtodiag.obd.care.ui.leftText
import uz.avtodiag.obd.ui.theme.StatusColors
import java.time.ZoneId

/** Eslatma nomi: foydalanuvchi nomi, xizmat turi, xarajat nomi yoki turi. */
@Composable
fun reminderTitle(i: ReminderItem): String = when (i.source) {
    ReminderSource.REMINDER -> i.title?.takeIf { it.isNotBlank() } ?: stringResource(i.type.label)
    ReminderSource.SERVICE -> i.serviceType?.let { stringResource(it.label) } ?: stringResource(i.type.label)
    ReminderSource.EXPENSE -> i.title?.takeIf { it.isNotBlank() }
        ?: i.expense?.let { stringResource(ExpenseCategory.of(it.category).label) } ?: stringResource(i.type.label)
    ReminderSource.MILEAGE -> stringResource(R.string.rem_mileage_title)
}

/** Holat matni: "7 kun qoldi", "300 km qoldi", "5 kun o'tib ketgan"; probeg eslatmasida — necha kundan beri. */
@Composable
fun reminderLeft(i: ReminderItem): String? = when (i.source) {
    ReminderSource.MILEAGE -> i.daysLeft?.let { stringResource(R.string.rem_mileage_stale, daysText(-it)) }
        ?: stringResource(R.string.rem_mileage_never)
    else -> leftText(i.kmLeft, i.daysLeft)
}

@Composable
@ReadOnlyComposable
fun reminderColor(i: ReminderItem): Color = when {
    !i.enabled || i.snoozed -> StatusColors.none
    i.state == ReminderState.OVERDUE -> StatusColors.bad
    i.state == ReminderState.SOON -> StatusColors.soon
    else -> StatusColors.good
}

@Composable
fun reminderStateText(i: ReminderItem): String = stringResource(
    when {
        !i.enabled -> R.string.rem_group_disabled
        i.snoozed -> R.string.state_snoozed
        i.state == ReminderState.OVERDUE -> R.string.state_overdue
        i.state == ReminderState.SOON -> R.string.state_soon
        else -> R.string.state_ok
    },
)

/** Qoldirilgan eslatma qaytadigan kun. */
fun snoozeDate(i: ReminderItem) = i.snoozedUntil?.let { Dates.ofMillis(it, ZoneId.systemDefault()) }

/** Ro'yxatdagi eslatma: belgi, nom, avtomobil, qolgan muddat va progress. */
@Composable
fun ReminderRow(item: ReminderItem, carName: String?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val color = reminderColor(item)
    Row(
        modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBadge(item.serviceType?.icon ?: item.type.icon, color)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(reminderTitle(item), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val sub = listOfNotNull(carName, item.dueDate?.let(::dateText)).joinToString(" · ")
            if (sub.isNotEmpty()) {
                Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
            reminderLeft(item)?.let {
                // Holat rangi belgida; matn — o'qiladigan rangda (rang yolg'iz ma'no tashimaydi)
                Text(it, style = MaterialTheme.typography.bodyMedium, color = if (item.state == ReminderState.OK) MaterialTheme.colorScheme.onSurface else color)
            }
            snoozeDate(item)?.let {
                Text(stringResource(R.string.rem_snoozed_until, dateText(it)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            item.progress?.let { p -> if (item.source != ReminderSource.MILEAGE && item.enabled) UsageBar(p, color, Modifier.padding(top = 4.dp)) }
        }
    }
}

/** "Keyinga qoldirish": ertaga, 3 kun, 1 hafta (+ bekor qilish). */
@Composable
fun SnoozeDialog(onPick: (Int) -> Unit, onUnsnooze: (() -> Unit)?, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.rem_snooze)) },
        text = {
            Column {
                listOf(1 to R.string.rem_snooze_1, 3 to R.string.rem_snooze_3, 7 to R.string.rem_snooze_7).forEach { (d, label) ->
                    TextButton(onClick = { onPick(d) }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(label), Modifier.fillMaxWidth())
                    }
                }
                if (onUnsnooze != null) {
                    TextButton(onClick = onUnsnooze, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.rem_unsnooze), Modifier.fillMaxWidth())
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** Eslatish kunlari yorlig'i: "30 kun", "Shu kuni". */
@Composable
fun remindDayLabel(d: Int): String = if (d == 0) stringResource(R.string.rem_day_same) else daysText(d)

/** Takrorlash davri: "3 oy", "1 yil". */
@Composable
fun repeatMonthsLabel(m: Int): String =
    if (m % 12 == 0) pluralStringResource(R.plurals.n_years, m / 12, m / 12) else pluralStringResource(R.plurals.n_months, m, m)

fun notificationsPermissionNeeded(context: Context): Boolean =
    Build.VERSION.SDK_INT >= 33 &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

/** Ilovaning bildirishnoma sozlamalari (tizimda). */
fun openNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
    runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        .recoverCatching { context.startActivity(fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

/**
 * Android 13+: birinchi eslatma saqlanganda — izoh bilan ruxsat so'rash. Qaytaradi — "saqlandi, davom et"
 * funksiyasi: ruxsat kerak bo'lmasa darhol [onFinished], aks holda izoh → tizim so'rovi → [onFinished].
 */
@Composable
fun rememberNotificationGate(asked: Boolean, onAsked: () -> Unit, onFinished: () -> Unit): () -> Unit {
    val context = LocalContext.current
    var rationale by rememberSaveable { mutableStateOf(false) }
    val finish by rememberUpdatedState(onFinished)
    val markAsked by rememberUpdatedState(onAsked)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        markAsked()
        finish()
    }
    if (rationale) {
        AlertDialog(
            onDismissRequest = {},
            icon = { Icon(Icons.Default.Notifications, null) },
            title = { Text(stringResource(R.string.notif_perm_title)) },
            text = { Text(stringResource(R.string.notif_perm_text)) },
            confirmButton = {
                TextButton(onClick = {
                    rationale = false
                    if (Build.VERSION.SDK_INT >= 33) launcher.launch(Manifest.permission.POST_NOTIFICATIONS) else finish()
                }) { Text(stringResource(R.string.notif_perm_allow)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    rationale = false
                    markAsked()
                    finish()
                }) { Text(stringResource(R.string.notif_perm_later)) }
            },
        )
    }
    return {
        if (!asked && notificationsPermissionNeeded(context)) rationale = true else finish()
    }
}
