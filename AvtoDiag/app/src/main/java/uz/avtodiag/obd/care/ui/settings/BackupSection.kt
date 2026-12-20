package uz.avtodiag.obd.care.ui.settings

import android.content.Context
import android.net.Uri
import android.os.Build
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import uz.avtodiag.obd.R
import uz.avtodiag.obd.care.data.BackupException
import uz.avtodiag.obd.care.data.BackupInfo
import uz.avtodiag.obd.care.data.BackupProblem
import uz.avtodiag.obd.care.data.BackupService
import uz.avtodiag.obd.care.data.CarePrefs
import uz.avtodiag.obd.care.data.ExportService
import uz.avtodiag.obd.care.data.GarageRepository
import uz.avtodiag.obd.care.logic.Dates
import uz.avtodiag.obd.care.ui.Snack
import uz.avtodiag.obd.report.ReportSharer
import java.io.File
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject

enum class BackupBusy { CREATING, READING, RESTORING }

sealed interface RestoreSource {
    data class FromUri(val uri: Uri) : RestoreSource
    data class FromFile(val file: File) : RestoreSource
}

data class RestorePrompt(val source: RestoreSource, val info: BackupInfo)

/** Oxirgi zaxira nusxadan 30 kun o'tgan bo'lsa (yoki umuman olinmagan bo'lsa) — tavsiya ko'rsatiladi. */
object BackupAdvice {
    const val DAYS = 30
    private const val DAY_MS = 24 * 3600_000L

    /** [firstCarAt] — garajdagi eng eski avtomobil qo'shilgan vaqt (nusxa hali olinmagan bo'lsa, shundan hisoblanadi). */
    fun needed(lastBackupAt: Long?, firstCarAt: Long?, now: Long = System.currentTimeMillis()): Boolean {
        val since = lastBackupAt ?: firstCarAt ?: return false
        return now - since > DAYS * DAY_MS
    }
}

@HiltViewModel
class BackupViewModel @Inject constructor(
    private val backup: BackupService,
    private val export: ExportService,
    prefs: CarePrefs,
    garage: GarageRepository,
) : ViewModel() {
    val lastBackupAt: StateFlow<Long?> = prefs.settings.map { it.lastBackupAt }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Ma'lumot bor va nusxa olinmaganiga 30 kundan oshgan. */
    val adviceNeeded: StateFlow<Boolean> = combine(prefs.settings, garage.garage) { s, cars ->
        cars.isNotEmpty() && BackupAdvice.needed(s.lastBackupAt, cars.minOfOrNull { it.createdAt })
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _busy = MutableStateFlow<BackupBusy?>(null)
    val busy: StateFlow<BackupBusy?> = _busy.asStateFlow()
    private val _ready = MutableStateFlow<File?>(null)
    val ready: StateFlow<File?> = _ready.asStateFlow()
    private val _prompt = MutableStateFlow<RestorePrompt?>(null)
    val prompt: StateFlow<RestorePrompt?> = _prompt.asStateFlow()
    private val _autoCopies = MutableStateFlow(backup.autoCopies())
    val autoCopies: StateFlow<List<File>> = _autoCopies.asStateFlow()

    /** Android 9 va undan eski: foydalanuvchi joy tanlaguncha fayl shu yerda turadi. */
    private var pendingSave: File? = null

    fun create(context: Context) = viewModelScope.launch {
        if (_busy.value != null) return@launch
        _busy.value = BackupBusy.CREATING
        try {
            _ready.value = backup.create()
        } catch (e: BackupException) {
            Snack.show(context.getString(problemText(e.problem)), long = true)
        } finally {
            _busy.value = null
        }
    }

    fun dismissReady() {
        _ready.value = null
    }

    fun share(context: Context, file: File) {
        ReportSharer.shareFile(context, file, BackupService.MIME, context.getString(R.string.rep_share))
        _ready.value = null
        viewModelScope.launch { backup.markDone() }
    }

    fun saveToDownloads(context: Context, file: File) = viewModelScope.launch {
        _ready.value = null
        val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) export.saveToDownloads(file, BackupService.MIME) else null
        if (uri != null) {
            backup.markDone()
            Snack.show(context.getString(R.string.rep_saved_to, "AvtoDiag/" + file.name), long = true)
        } else {
            Snack.show(context.getString(R.string.bk_err_write), long = true)
        }
    }

    fun beginSave(file: File) {
        pendingSave = file
        _ready.value = null
    }

    fun finishSave(context: Context, uri: Uri?) = viewModelScope.launch {
        val file = pendingSave ?: return@launch
        pendingSave = null
        if (uri == null) return@launch
        if (export.copyTo(file, uri)) {
            backup.markDone()
            Snack.show(context.getString(R.string.rep_saved, file.name))
        } else {
            Snack.show(context.getString(R.string.bk_err_write), long = true)
        }
    }

    fun pick(context: Context, source: RestoreSource) = viewModelScope.launch {
        if (_busy.value != null) return@launch
        _busy.value = BackupBusy.READING
        try {
            val info = when (source) {
                is RestoreSource.FromUri -> backup.inspect(source.uri)
                is RestoreSource.FromFile -> backup.inspect(source.file)
            }
            _prompt.value = RestorePrompt(source, info)
        } catch (e: BackupException) {
            Snack.show(context.getString(problemText(e.problem)), long = true)
        } finally {
            _busy.value = null
        }
    }

    fun cancelRestore() {
        _prompt.value = null
    }

    fun confirmRestore(context: Context) = viewModelScope.launch {
        val p = _prompt.value ?: return@launch
        _prompt.value = null
        if (_busy.value != null) return@launch
        _busy.value = BackupBusy.RESTORING
        try {
            when (val src = p.source) {
                is RestoreSource.FromUri -> backup.restore(src.uri)
                is RestoreSource.FromFile -> backup.restore(src.file)
            }
            Snack.show(context.getString(R.string.bk_restored))
        } catch (e: BackupException) {
            Snack.show(context.getString(problemText(e.problem)), long = true)
        } finally {
            _busy.value = null
            _autoCopies.value = backup.autoCopies()
        }
    }

    companion object {
        fun problemText(p: BackupProblem): Int = when (p) {
            BackupProblem.NOT_BACKUP -> R.string.bk_err_not_backup
            BackupProblem.CORRUPT -> R.string.bk_err_corrupt
            BackupProblem.TOO_NEW -> R.string.bk_err_too_new
            BackupProblem.TOO_LARGE -> R.string.bk_err_too_large
            BackupProblem.READ_FAILED -> R.string.bk_err_read
            BackupProblem.WRITE_FAILED -> R.string.bk_err_write
        }

        /** Tanlash oynasida ko'rinadigan turlar: ba'zi fayl menejerlari ZIP ni "octet-stream" deb ko'rsatadi. */
        val PICK_TYPES = arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream", "multipart/x-zip")
    }
}

private fun dateTime(millis: Long): String = Dates.DAY_TIME.format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))

/** Sozlamalardagi "Zaxira nusxa" bo'limi (o'z dialoglari bilan). */
@Composable
fun BackupSection(vm: BackupViewModel, row: @Composable (icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, value: String?, onClick: () -> Unit) -> Unit) {
    val context = LocalContext.current
    val last by vm.lastBackupAt.collectAsStateWithLifecycle()
    val advice by vm.adviceNeeded.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val ready by vm.ready.collectAsStateWithLifecycle()
    val prompt by vm.prompt.collectAsStateWithLifecycle()
    val autoCopies by vm.autoCopies.collectAsStateWithLifecycle()

    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { vm.pick(context, RestoreSource.FromUri(it)) }
    }
    val createDoc = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(BackupService.MIME)) { uri ->
        vm.finishSave(context, uri)
    }

    Column {
        if (advice) {
            AdviceCard(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) { vm.create(context) }
        }
        row(
            Icons.Default.Backup,
            stringResource(R.string.bk_create),
            last?.let { stringResource(R.string.bk_last, dateTime(it)) } ?: stringResource(R.string.bk_never),
        ) { vm.create(context) }
        row(Icons.Default.Restore, stringResource(R.string.bk_restore), stringResource(R.string.bk_restore_hint)) {
            open.launch(BackupViewModel.PICK_TYPES)
        }
        Text(
            stringResource(R.string.bk_contents),
            Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (autoCopies.isNotEmpty()) {
            Text(
                stringResource(R.string.bk_auto_title),
                Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp),
                style = MaterialTheme.typography.labelLarge,
            )
            Text(
                stringResource(R.string.bk_auto_hint, BackupService.KEEP_AUTO),
                Modifier.padding(horizontal = 16.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            autoCopies.forEach { f ->
                row(Icons.Default.History, dateTime(f.lastModified()), stringResource(R.string.bk_auto_restore)) {
                    vm.pick(context, RestoreSource.FromFile(f))
                }
            }
        }
    }

    busy?.let { BusyDialog(it) }

    ready?.let { file ->
        AlertDialog(
            onDismissRequest = vm::dismissReady,
            icon = { Icon(Icons.Default.Backup, null) },
            title = { Text(stringResource(R.string.bk_ready_title)) },
            text = { Text(stringResource(R.string.bk_ready_text, file.name, Formatter.formatShortFileSize(context, file.length()))) },
            confirmButton = { TextButton(onClick = { vm.share(context, file) }) { Text(stringResource(R.string.rep_share)) } },
            dismissButton = {
                TextButton(onClick = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        vm.saveToDownloads(context, file)
                    } else {
                        vm.beginSave(file)
                        createDoc.launch(file.name)
                    }
                }) { Text(stringResource(R.string.rep_save)) }
            },
        )
    }

    prompt?.let { p -> RestoreDialog(p, onConfirm = { vm.confirmRestore(context) }, onDismiss = vm::cancelRestore) }
}

/** Tanishuv sahifasidagi "Zaxiradan tiklash": fayl tanlash, ogohlantirish va jarayon oynasi. */
@Composable
fun RestoreButton(vm: BackupViewModel, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val busy by vm.busy.collectAsStateWithLifecycle()
    val prompt by vm.prompt.collectAsStateWithLifecycle()
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { vm.pick(context, RestoreSource.FromUri(it)) }
    }
    TextButton(onClick = { open.launch(BackupViewModel.PICK_TYPES) }, modifier) {
        Icon(Icons.Default.Restore, null, Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.bk_restore))
    }
    busy?.let { BusyDialog(it) }
    prompt?.let { p -> RestoreDialog(p, onConfirm = { vm.confirmRestore(context) }, onDismiss = vm::cancelRestore) }
}

@Composable
private fun BusyDialog(b: BackupBusy) {
    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        confirmButton = {},
        text = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(28.dp))
                Spacer(Modifier.width(16.dp))
                Text(
                    stringResource(
                        when (b) {
                            BackupBusy.CREATING -> R.string.bk_creating
                            BackupBusy.READING -> R.string.bk_reading
                            BackupBusy.RESTORING -> R.string.bk_restoring
                        },
                    ),
                )
            }
        },
    )
}

@Composable
private fun AdviceCard(modifier: Modifier = Modifier, onCreate: () -> Unit) {
    Card(
        modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
    ) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp)) {
            Text(
                stringResource(R.string.bk_recommend),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
            Text(
                stringResource(R.string.bk_recommend_text),
                Modifier.padding(top = 4.dp, end = 8.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
            TextButton(onClick = onCreate, modifier = Modifier.align(Alignment.End)) { Text(stringResource(R.string.bk_create)) }
        }
    }
}

@Composable
private fun RestoreDialog(p: RestorePrompt, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val m = p.info.manifest
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Warning, null, tint = MaterialTheme.colorScheme.error) },
        title = { Text(stringResource(R.string.bk_confirm_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.bk_confirm_text), fontWeight = FontWeight.SemiBold)
                if (m.createdAt > 0) Text(stringResource(R.string.bk_confirm_date, dateTime(m.createdAt)))
                val names = p.info.carNames
                Text(
                    if (names.isEmpty()) {
                        stringResource(R.string.bk_confirm_no_cars)
                    } else {
                        stringResource(R.string.bk_confirm_cars, names.take(5).joinToString(", ") + if (names.size > 5) " …" else "")
                    },
                )
                Text(stringResource(R.string.bk_confirm_counts, p.info.records, p.info.photos))
                Text(
                    stringResource(R.string.bk_confirm_auto),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
                Text(stringResource(R.string.bk_confirm_action))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
