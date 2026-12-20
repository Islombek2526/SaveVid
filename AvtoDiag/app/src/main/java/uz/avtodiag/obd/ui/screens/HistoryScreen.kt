package uz.avtodiag.obd.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Share
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uz.avtodiag.obd.report.PdfReportGenerator
import uz.avtodiag.obd.report.ReportData
import uz.avtodiag.obd.report.ReportSharer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.text.font.FontWeight
import uz.avtodiag.obd.data.VehicleSession
import uz.avtodiag.obd.data.db.VehicleEntity
import uz.avtodiag.obd.R
import uz.avtodiag.obd.data.HistoryRepository
import uz.avtodiag.obd.data.db.SessionWithDtcs
import uz.avtodiag.obd.modules.VehicleProfiles
import uz.avtodiag.obd.obd.Dtc
import uz.avtodiag.obd.obd.DtcKind
import uz.avtodiag.obd.ui.components.DtcCard
import java.text.DateFormat
import java.util.Date
import javax.inject.Inject

@HiltViewModel
class HistoryViewModel @Inject constructor(
    private val repo: HistoryRepository,
    private val vehicles: VehicleSession,
) : ViewModel() {
    val sessions = repo.sessions.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val vehicleList = vehicles.all.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val current = vehicles.current
    fun delete(id: Long) = viewModelScope.launch { repo.delete(id) }
    fun deleteAll() = viewModelScope.launch { repo.deleteAll() }
    fun rename(id: Long, name: String) = viewModelScope.launch { vehicles.rename(id, name) }
    fun deleteGroup(id: Long) = viewModelScope.launch { vehicles.delete(id) }
    fun move(sessionId: Long, vehicleId: Long?) = viewModelScope.launch { vehicles.moveSession(sessionId, vehicleId) }
}

/** Tarixdagi bitta guruh: mashina (yoki guruhsiz yozuvlar). */
private data class HistoryGroup(val vehicle: VehicleEntity?, val sessions: List<SessionWithDtcs>)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(onBack: () -> Unit, vm: HistoryViewModel = hiltViewModel()) {
    val sessions by vm.sessions.collectAsStateWithLifecycle()
    val vehicles by vm.vehicleList.collectAsStateWithLifecycle()
    val current by vm.current.collectAsStateWithLifecycle()
    var confirmAll by remember { mutableStateOf(false) }
    var expandedGroup by remember { mutableStateOf<Long?>(current?.id) }
    var expanded by remember { mutableStateOf<Long?>(null) }
    var renameTarget by remember { mutableStateOf<VehicleEntity?>(null) }
    var deleteTarget by remember { mutableStateOf<VehicleEntity?>(null) }
    var moveTarget by remember { mutableStateOf<SessionWithDtcs?>(null) }

    val groups = remember(sessions, vehicles) {
        val bySession = sessions.groupBy { it.session.vehicleId }
        vehicles.map { v -> HistoryGroup(v, bySession[v.id].orEmpty()) } +
            listOfNotNull(bySession.filterKeys { k -> k == null || vehicles.none { it.id == k } }.values.flatten()
                .takeIf { it.isNotEmpty() }?.let { HistoryGroup(null, it) })
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.history_title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) } },
                actions = {
                    if (sessions.isNotEmpty()) IconButton(onClick = { confirmAll = true }) {
                        Icon(Icons.Default.DeleteSweep, stringResource(R.string.action_delete_all))
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            current?.let { c -> item { Text(stringResource(R.string.veh_current, c.name), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold) } }
            if (groups.isEmpty()) item { Text(stringResource(R.string.history_empty)) }
            groups.forEach { g ->
                val gid = g.vehicle?.id ?: -1L
                item(key = "g_$gid") {
                    GroupHeader(
                        g, isCurrent = g.vehicle != null && g.vehicle.id == current?.id, expanded = expandedGroup == gid,
                        onToggle = { expandedGroup = if (expandedGroup == gid) null else gid },
                        onRename = { renameTarget = g.vehicle },
                        onDelete = { deleteTarget = g.vehicle },
                    )
                }
                if (expandedGroup == gid) {
                    items(g.sessions, key = { it.session.id }) { s ->
                        SessionCard(
                            s, expanded == s.session.id, { expanded = if (expanded == s.session.id) null else s.session.id },
                            onMove = { moveTarget = s },
                        ) { vm.delete(s.session.id) }
                    }
                }
            }
        }
    }
    if (confirmAll) {
        AlertDialog(
            onDismissRequest = { confirmAll = false },
            title = { Text(stringResource(R.string.action_delete_all)) },
            text = { Text(stringResource(R.string.history_delete_confirm)) },
            confirmButton = { TextButton(onClick = { vm.deleteAll(); confirmAll = false }) { Text(stringResource(R.string.action_delete)) } },
            dismissButton = { TextButton(onClick = { confirmAll = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
    renameTarget?.let { v ->
        var name by remember(v.id) { mutableStateOf(v.name) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text(stringResource(R.string.hist_rename)) },
            text = { OutlinedTextField(name, { name = it.take(40) }, label = { Text(stringResource(R.string.veh_name)) }, singleLine = true) },
            confirmButton = { TextButton(onClick = { if (name.isNotBlank()) vm.rename(v.id, name); renameTarget = null }) { Text(stringResource(R.string.veh_save)) } },
            dismissButton = { TextButton(onClick = { renameTarget = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
    deleteTarget?.let { v ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(stringResource(R.string.hist_delete_group)) },
            text = { Text(stringResource(R.string.hist_delete_group_confirm, v.name)) },
            confirmButton = { TextButton(onClick = { vm.deleteGroup(v.id); deleteTarget = null }) { Text(stringResource(R.string.action_delete)) } },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
    moveTarget?.let { s ->
        AlertDialog(
            onDismissRequest = { moveTarget = null },
            title = { Text(stringResource(R.string.hist_move)) },
            text = {
                Column {
                    vehicles.filter { it.id != s.session.vehicleId }.forEach { v ->
                        TextButton(onClick = { vm.move(s.session.id, v.id); moveTarget = null }) { Text(v.name + (v.vin?.let { " · …" + it.takeLast(6) } ?: "")) }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { moveTarget = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@Composable
private fun GroupHeader(g: HistoryGroup, isCurrent: Boolean, expanded: Boolean, onToggle: () -> Unit, onRename: () -> Unit, onDelete: () -> Unit) {
    val last = g.sessions.maxOfOrNull { it.session.timestamp }
    val lastText = last?.let { DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(it)) } ?: "—"
    Card(
        Modifier.fillMaxWidth().clickable(onClick = onToggle),
        colors = CardDefaults.cardColors(
            containerColor = if (isCurrent) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
        ),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (g.vehicle != null) Icons.Default.DirectionsCar else Icons.Default.FolderOpen, null)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(g.vehicle?.name ?: stringResource(R.string.hist_ungrouped), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                g.vehicle?.vin?.let { Text("VIN: $it", style = MaterialTheme.typography.bodySmall) }
                g.vehicle?.profileId?.let { Text(VehicleProfiles.byId(it).name, style = MaterialTheme.typography.bodySmall) }
                Text(stringResource(R.string.hist_group_count, g.sessions.size, lastText), style = MaterialTheme.typography.bodySmall)
            }
            if (g.vehicle != null) {
                IconButton(onClick = onRename) { Icon(Icons.Default.Edit, stringResource(R.string.hist_rename)) }
                IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, stringResource(R.string.hist_delete_group)) }
            }
            Icon(if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null)
        }
    }
}

@Composable
private fun SessionCard(s: SessionWithDtcs, expanded: Boolean, onToggle: () -> Unit, onMove: () -> Unit, onDelete: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val date = remember(s.session.timestamp) {
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(s.session.timestamp))
    }
    Card(Modifier.fillMaxWidth().clickable(onClick = onToggle)) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(date, style = MaterialTheme.typography.titleMedium)
                    val type = when (s.session.scanType) {
                        "MODULES" -> stringResource(R.string.history_modules_scan) + " · " + VehicleProfiles.byId(s.session.vehicleProfile).name
                        "FULL" -> stringResource(R.string.history_full_scan)
                        else -> stringResource(R.string.history_engine_scan)
                    }
                    Text(type, style = MaterialTheme.typography.bodySmall)
                    s.session.vin?.let { Text("VIN: $it", style = MaterialTheme.typography.bodySmall) }
                    Text(
                        if (s.dtcs.isEmpty()) stringResource(R.string.no_dtcs) else stringResource(R.string.dtc_count, s.dtcs.size),
                        color = if (s.dtcs.isEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    )
                }
                IconButton(onClick = {
                    scope.launch {
                        val file = runCatching {
                            withContext(Dispatchers.IO) { PdfReportGenerator(context).generate(s.toReportData()) }
                        }.getOrNull()
                        file?.let { ReportSharer.share(context, it) }
                    }
                }) { Icon(Icons.Default.Share, stringResource(R.string.report_share)) }
                IconButton(onClick = onMove) { Icon(Icons.AutoMirrored.Filled.DriveFileMove, stringResource(R.string.hist_move)) }
                IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, stringResource(R.string.action_delete)) }
            }
            if (expanded) {
                s.dtcs.forEach { r ->
                    val kind = runCatching { DtcKind.valueOf(r.kind) }.getOrDefault(DtcKind.STORED)
                    DtcCard(Dtc(r.code, kind, r.module, r.status), Modifier.padding(top = 8.dp))
                }
            }
        }
    }
}

/** Saqlangan skanerlashdan hisobot ma'lumoti. */
private fun SessionWithDtcs.toReportData(): ReportData {
    val profile = session.vehicleProfile?.let { VehicleProfiles.byId(it) }
    return ReportData(
        timestamp = session.timestamp,
        vehicleName = profile?.let { "${it.name} (${it.years})" },
        vin = session.vin,
        adapter = null,
        protocol = session.protocol,
        voltage = null,
        milOn = if (session.scanType == "ENGINE") session.milOn else null,
        dtcs = dtcs.map { r -> Dtc(r.code, runCatching { DtcKind.valueOf(r.kind) }.getOrDefault(DtcKind.STORED), r.module, r.status) },
        scanType = session.scanType,
    )
}
