package uz.avtodiag.obd.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uz.avtodiag.obd.BuildConfig
import uz.avtodiag.obd.R
import uz.avtodiag.obd.connection.ConnectionManager
import uz.avtodiag.obd.connection.ConnectionState
import uz.avtodiag.obd.data.settings.SettingsRepository
import uz.avtodiag.obd.modules.VehicleProfiles
import uz.avtodiag.obd.report.LogExporter
import uz.avtodiag.obd.report.ReportSharer
import uz.avtodiag.obd.ui.ObdViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

@HiltViewModel
class TerminalViewModel @Inject constructor(
    connection: ConnectionManager,
    private val settings: SettingsRepository,
) : ObdViewModel(connection) {
    val log = connection.log
    fun send(cmd: String) = viewModelScope.launch { withObd { it.elm.send(cmd.trim().uppercase(), 10_000) } }
    fun clear() = connection.clearLog()

    /** Ulashiladigan jurnal matni (sarlavha bilan); null — jurnal bo'sh. */
    suspend fun logText(): String? {
        val lines = log.value
        if (lines.isEmpty()) return null
        val info = connection.obd?.info
        val profile = VehicleProfiles.byId(settings.current().vehicleProfileId)
        val header = listOf(
            "App" to "${BuildConfig.APPLICATION_ID} ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
            "Android" to "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            "Device" to "${Build.MANUFACTURER} ${Build.MODEL}",
            "Adapter" to (info?.elmVersion?.ifBlank { null } ?: "-"),
            "Protocol" to (info?.let { "${it.protocolName} [${it.protocolNumber}]" } ?: "-"),
            "Vehicle profile" to "${profile.name} (${profile.years})",
            "Exported" to SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date()),
        )
        return LogExporter.buildText(header, lines)
    }
}

/** Xom AT/OBD buyruqlar terminali va aloqa jurnali (nosozliklarni aniqlash uchun). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TerminalScreen(onBack: () -> Unit, vm: TerminalViewModel = hiltViewModel()) {
    val log by vm.log.collectAsStateWithLifecycle()
    val state by vm.connectionState.collectAsStateWithLifecycle()
    var input by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val emptyText = stringResource(R.string.log_empty)
    val shareTitle = stringResource(R.string.log_share)
    // Jurnal faylga yoziladi va Telegram/WhatsApp/email orqali yuboriladi
    val share: () -> Unit = {
        scope.launch {
            val text = vm.logText()
            if (text == null) {
                snackbar.showSnackbar(emptyText, withDismissAction = true, duration = SnackbarDuration.Long)
            } else {
                val f = runCatching { withContext(Dispatchers.IO) { LogExporter.write(context, text) } }.getOrNull()
                f?.let { ReportSharer.shareFile(context, it, "text/plain", shareTitle) }
            }
        }
    }
    LaunchedEffect(log.size) { if (log.isNotEmpty()) listState.animateScrollToItem(log.lastIndex) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.terminal_title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) } },
                actions = {
                    IconButton(onClick = share) { Icon(Icons.Default.Share, shareTitle) }
                    IconButton(onClick = vm::clear) { Icon(Icons.Default.ClearAll, stringResource(R.string.log_clear)) }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).imePadding()) {
            Text(
                stringResource(R.string.log_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
            LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 8.dp), state = listState) {
                items(log) { line ->
                    Text(line, fontFamily = FontFamily.Monospace, fontSize = 12.sp, style = MaterialTheme.typography.bodySmall)
                }
            }
            val connected = state is ConnectionState.Connected
            val submit = { if (input.isNotBlank()) { vm.send(input); input = "" } }
            Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    input, { input = it }, Modifier.weight(1f), singleLine = true, enabled = connected,
                    placeholder = { Text(if (connected) "ATRV, 0100, 03…" else stringResource(R.string.state_disconnected)) },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { submit() }),
                )
                IconButton(onClick = submit, enabled = connected) { Icon(Icons.AutoMirrored.Filled.Send, null) }
            }
        }
    }
}
