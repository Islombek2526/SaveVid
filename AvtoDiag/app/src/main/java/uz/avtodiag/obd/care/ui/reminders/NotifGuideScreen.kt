package uz.avtodiag.obd.care.ui.reminders

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import uz.avtodiag.obd.R
import uz.avtodiag.obd.care.data.CarePrefs
import uz.avtodiag.obd.care.data.CareSettings
import uz.avtodiag.obd.care.notify.ReminderNotifier
import uz.avtodiag.obd.care.ui.CareTopBar
import uz.avtodiag.obd.care.ui.Snack
import uz.avtodiag.obd.ui.theme.StatusColors
import javax.inject.Inject

@HiltViewModel
class NotifGuideViewModel @Inject constructor(
    prefs: CarePrefs,
    private val notifier: ReminderNotifier,
) : ViewModel() {
    val settings: StateFlow<CareSettings> = prefs.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CareSettings())

    fun systemAllowed() = notifier.systemAllowed()

    fun test(context: Context) = viewModelScope.launch {
        if (!notifier.sendTest()) Snack.show(context.getString(R.string.ng_test_blocked))
    }
}

private enum class Maker(val title: Int, val text: Int) {
    XIAOMI(R.string.ng_xiaomi_title, R.string.ng_xiaomi),
    SAMSUNG(R.string.ng_samsung_title, R.string.ng_samsung),
    HUAWEI(R.string.ng_huawei_title, R.string.ng_huawei),
    OTHER(R.string.ng_other_title, R.string.ng_other),
}

private fun currentMaker(): Maker {
    val m = (Build.MANUFACTURER + " " + Build.BRAND).lowercase()
    return when {
        listOf("xiaomi", "redmi", "poco").any { it in m } -> Maker.XIAOMI
        "samsung" in m -> Maker.SAMSUNG
        listOf("huawei", "honor").any { it in m } -> Maker.HUAWEI
        else -> Maker.OTHER
    }
}

/** Batareya optimallashtirish ro'yxati (ruxsat so'ralmaydi — foydalanuvchi o'zi tanlaydi). */
private fun openBatterySettings(context: Context) {
    val list = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
    val details = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
    runCatching { context.startActivity(list.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        .recoverCatching { context.startActivity(details.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

@Composable
fun NotifGuideScreen(onBack: () -> Unit, vm: NotifGuideViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val s by vm.settings.collectAsStateWithLifecycle()
    var allowed by remember { mutableStateOf(true) }
    LifecycleResumeEffect(Unit) {
        allowed = vm.systemAllowed()
        onPauseOrDispose { }
    }
    val time = "%02d:%02d".format(s.notifyHour, s.notifyMinute)
    val mine = currentMaker()

    Scaffold(topBar = { CareTopBar(stringResource(R.string.ng_title), onBack) }) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.ng_intro, time), style = MaterialTheme.typography.bodyLarge)

            val ok = allowed && s.notificationsOn
            Card(
                Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = if (ok) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.errorContainer,
                ),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (ok) Icons.Default.CheckCircle else Icons.Default.NotificationsOff,
                            null,
                            tint = if (ok) StatusColors.good else MaterialTheme.colorScheme.onErrorContainer,
                        )
                        Text(
                            stringResource(
                                when {
                                    !allowed -> R.string.notif_off_title
                                    !s.notificationsOn -> R.string.notif_off_app_text
                                    else -> R.string.ng_status_on
                                },
                            ),
                            Modifier.padding(start = 8.dp),
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { openNotificationSettings(context) }) { Text(stringResource(R.string.ng_open_notif)) }
                        OutlinedButton(onClick = { vm.test(context) }) { Text(stringResource(R.string.ng_test)) }
                    }
                }
            }

            Step(1, stringResource(R.string.ng_step_perm))
            Step(2, stringResource(R.string.ng_step_battery))
            OutlinedButton(onClick = { openBatterySettings(context) }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.ng_open_battery))
            }

            // Telefoningiz ishlab chiqaruvchisi birinchi
            (listOf(mine) + Maker.entries.filter { it != mine }).forEach { m ->
                OutlinedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            stringResource(m.title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = if (m == mine) FontWeight.Bold else FontWeight.Medium,
                            color = if (m == mine) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        )
                        Text(stringResource(m.text), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun Step(n: Int, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("$n.", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}
