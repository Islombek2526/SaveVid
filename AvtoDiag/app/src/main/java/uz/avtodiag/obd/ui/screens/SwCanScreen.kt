package uz.avtodiag.obd.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import uz.avtodiag.obd.R
import uz.avtodiag.obd.connection.ConnectionManager
import uz.avtodiag.obd.connection.ConnectionState
import uz.avtodiag.obd.modules.EcuModule
import uz.avtodiag.obd.modules.ModuleResult
import uz.avtodiag.obd.modules.SwCanUnsupportedException
import uz.avtodiag.obd.obd.EcuIdentity
import uz.avtodiag.obd.ui.ObdViewModel
import uz.avtodiag.obd.ui.components.rejectedText
import uz.avtodiag.obd.ui.components.DtcCard
import uz.avtodiag.obd.ui.components.InfoRow
import uz.avtodiag.obd.ui.components.NotConnectedPlaceholder
import uz.avtodiag.obd.ui.components.SectionTitle
import uz.avtodiag.obd.ui.theme.WarningColor
import javax.inject.Inject

data class SwNode(
    val module: EcuModule,
    val identity: EcuIdentity? = null,
    val result: ModuleResult? = null,
    val busy: Boolean = false,
)

data class SwCanUi(
    val checking: Boolean = false,
    val adapterChecked: Boolean = false,
    /** STN adapter nomi; null — oddiy ELM327. */
    val stn: String? = null,
    val scanning: Boolean = false,
    val scanAddress: Int? = null,
    val scanned: Boolean = false,
    val unsupported: Boolean = false,
    val nodes: List<SwNode> = emptyList(),
    /** Qidiruv paytida aloqa uzildi — "blok topilmadi" deb ko'rsatilmaydi. */
    val lost: Boolean = false,
)

@HiltViewModel
class SwCanViewModel @Inject constructor(connection: ConnectionManager) : ObdViewModel(connection) {

    private val _ui = MutableStateFlow(SwCanUi())
    val ui = _ui.asStateFlow()

    fun checkAdapter() = viewModelScope.launch {
        _ui.update { it.copy(checking = true) }
        val stn = withModules { it.stnInfo() }
        _ui.update { it.copy(checking = false, adapterChecked = true, stn = stn) }
    }

    fun scan() = viewModelScope.launch {
        _ui.update { it.copy(scanning = true, unsupported = false, nodes = emptyList(), lost = false) }
        try {
            val found = withModules { s -> s.scanSwCan { addr -> _ui.update { it.copy(scanAddress = addr) } } }
            _ui.update { it.copy(nodes = found.orEmpty().map { m -> SwNode(m) }, lost = found == null) }
        } catch (e: SwCanUnsupportedException) {
            _ui.update { it.copy(unsupported = true) }
        } finally {
            _ui.update { it.copy(scanning = false, scanned = true, scanAddress = null) }
        }
    }

    fun readAll() = viewModelScope.launch {
        for (n in _ui.value.nodes) readNode(n.module)
    }

    private suspend fun readNode(m: EcuModule) {
        setNode(m) { it.copy(busy = true) }
        val id = withModules { it.readIdentity(m) }
        val result = withModules { it.readDtcs(m) }
        setNode(m) { it.copy(identity = id, result = result, busy = false) }
    }

    fun clear(m: EcuModule, r: ModuleResult.Ok) = viewModelScope.launch {
        setNode(m) { it.copy(busy = true) }
        withModules { it.clearDtcs(m, r.protocol) }
        readNode(m)
    }

    private fun setNode(m: EcuModule, f: (SwNode) -> SwNode) =
        _ui.update { u -> u.copy(nodes = u.nodes.map { if (it.module.key == m.key) f(it) else it }) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwCanScreen(onBack: () -> Unit, onConnect: () -> Unit, vm: SwCanViewModel = hiltViewModel()) {
    val state by vm.connectionState.collectAsStateWithLifecycle()
    val ui by vm.ui.collectAsStateWithLifecycle()
    var clearTarget by remember { mutableStateOf<Pair<EcuModule, ModuleResult.Ok>?>(null) }
    val busy = ui.scanning || ui.checking || ui.nodes.any { it.busy }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.sw_title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) } },
            )
        },
    ) { padding ->
        if (state !is ConnectionState.Connected) {
            Column(Modifier.padding(padding)) { NotConnectedPlaceholder(onConnect) }
            return@Scaffold
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item { Text(stringResource(R.string.sw_intro), style = MaterialTheme.typography.bodySmall) }
            item { Text(stringResource(R.string.sw_experimental), style = MaterialTheme.typography.bodySmall, color = WarningColor) }
            item {
                OutlinedButton(onClick = { vm.checkAdapter() }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.sw_check_adapter))
                }
                if (ui.adapterChecked) {
                    val ok = ui.stn != null
                    Text(
                        if (ok) stringResource(R.string.sw_adapter_ok, ui.stn!!) else stringResource(R.string.sw_adapter_no),
                        color = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
            item {
                Button(onClick = { vm.scan() }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.sw_scan)) }
                if (ui.scanning) {
                    ui.scanAddress?.let { Text(stringResource(R.string.sw_scanning, "%03X".format(it)), style = MaterialTheme.typography.bodySmall) }
                    LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 4.dp))
                }
            }
            if (ui.unsupported) item { Text(stringResource(R.string.sw_unsupported), color = MaterialTheme.colorScheme.error) }
            if (ui.scanned && !ui.unsupported && !ui.scanning) {
                item {
                    if (ui.lost) {
                        Text(stringResource(R.string.err_connection_lost), color = MaterialTheme.colorScheme.error)
                    } else {
                        Text(
                            if (ui.nodes.isEmpty()) stringResource(R.string.sw_found_none) else stringResource(R.string.sw_found, ui.nodes.size),
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
            if (ui.nodes.isNotEmpty()) {
                item {
                    OutlinedButton(onClick = { vm.readAll() }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.sw_read_all))
                    }
                }
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(stringResource(R.string.sw_which_radio), style = MaterialTheme.typography.bodySmall)
                            Text(stringResource(R.string.sw_radio_hint), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                items(ui.nodes, key = { it.module.key }) { n -> NodeCard(n, enabled = !busy) { r -> clearTarget = n.module to r } }
            }
        }
    }

    clearTarget?.let { (m, r) ->
        AlertDialog(
            onDismissRequest = { clearTarget = null },
            title = { Text(stringResource(R.string.action_clear_dtc)) },
            text = { Text(stringResource(R.string.sw_clear_confirm, m.rxHex)) },
            confirmButton = { TextButton(onClick = { clearTarget = null; vm.clear(m, r) }) { Text(stringResource(R.string.action_clear_dtc)) } },
            dismissButton = { TextButton(onClick = { clearTarget = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@Composable
private fun NodeCard(n: SwNode, enabled: Boolean, onClear: (ModuleResult.Ok) -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            SectionTitle(stringResource(R.string.module_ids, n.module.txHex, n.module.rxHex))
            if (n.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            n.identity?.takeIf { it.responded }?.let { id ->
                id.vin?.let { InfoRow(stringResource(R.string.id_vin), it.ifEmpty { "—" }) }
                id.details.forEach { (field, value) -> InfoRow(stringResource(field.labelRes), value) }
            }
            when (val r = n.result) {
                is ModuleResult.Ok -> {
                    Text(
                        if (r.dtcs.isEmpty()) stringResource(R.string.no_dtcs) else stringResource(R.string.dtc_count, r.dtcs.size),
                        fontFamily = FontFamily.Default,
                    )
                    r.dtcs.forEach { DtcCard(it) }
                    if (r.dtcs.isNotEmpty()) OutlinedButton(onClick = { onClear(r) }, enabled = enabled) { Text(stringResource(R.string.action_clear_dtc)) }
                }
                is ModuleResult.NoResponse -> Text(stringResource(R.string.module_no_response), style = MaterialTheme.typography.bodySmall)
                is ModuleResult.Rejected -> Text(rejectedText(r.nrc), style = MaterialTheme.typography.bodySmall)
                is ModuleResult.Failed -> Text(r.message, style = MaterialTheme.typography.bodySmall)
                null -> Unit
            }
        }
    }
}
