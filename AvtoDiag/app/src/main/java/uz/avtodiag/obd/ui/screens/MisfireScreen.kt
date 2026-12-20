package uz.avtodiag.obd.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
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
import uz.avtodiag.obd.obd.CylinderMisfire
import uz.avtodiag.obd.obd.MisfireAnalyzer
import uz.avtodiag.obd.obd.MisfireResult
import uz.avtodiag.obd.ui.ObdViewModel
import uz.avtodiag.obd.ui.components.BarRow
import uz.avtodiag.obd.ui.components.BarRows
import uz.avtodiag.obd.ui.components.FindingRow
import uz.avtodiag.obd.ui.components.NotConnectedPlaceholder
import javax.inject.Inject

data class MisfireUi(
    val loading: Boolean = false,
    val result: MisfireResult? = null,
    /** O'qish paytida aloqa uzildi — chala natija ko'rsatilmaydi. */
    val lost: Boolean = false,
)

@HiltViewModel
class MisfireViewModel @Inject constructor(connection: ConnectionManager) : ObdViewModel(connection) {
    private val _ui = MutableStateFlow(MisfireUi())
    val ui = _ui.asStateFlow()

    fun check() = viewModelScope.launch {
        if (_ui.value.loading) return@launch
        _ui.update { it.copy(loading = true, lost = false) }
        val session = connection.obd
        val r = withObd { it.readMisfire() }
        _ui.value = if (r == null || !stillConnected(session)) MisfireUi(lost = true) else MisfireUi(result = r)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MisfireScreen(onBack: () -> Unit, onConnect: () -> Unit, vm: MisfireViewModel = hiltViewModel()) {
    val state by vm.connectionState.collectAsStateWithLifecycle()
    val ui by vm.ui.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.mf_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) }
                },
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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { Text(stringResource(R.string.mf_intro), style = MaterialTheme.typography.bodySmall) }
            item {
                if (ui.loading) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                } else {
                    Button(onClick = vm::check) { Text(stringResource(R.string.mf_check)) }
                }
            }
            if (ui.lost) {
                item { Text(stringResource(R.string.err_connection_lost), color = MaterialTheme.colorScheme.error) }
            }
            ui.result?.let { r -> item { MisfireSection(r) } }
        }
    }
}

/** Natija: xulosa, so'ng ikki blok — joriy safar va 10 safar o'rtachasi (har biri o'z o'lchovida). */
@Composable
fun MisfireSection(r: MisfireResult) {
    val report = MisfireAnalyzer.analyze(r)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        MisfireAnalyzer.findings(r).forEach { FindingRow(it) }
        if (r.status != MisfireResult.Status.OK) return@Column
        // Bitta silindr ajralib tursa — faqat u rangli, qolganlari kulrang
        val highlight = report?.worstCylinder.takeIf { report?.verdict == MisfireAnalyzer.Verdict.ONE_CYLINDER }
        MisfireCard(R.string.mf_last_title, r.cylinders, highlight) { it.lastCycle }
        MisfireCard(R.string.mf_avg_title, r.cylinders, highlight) { it.average }
        r.total?.let { t ->
            Text(
                stringResource(R.string.mf_total, t.lastCycle?.toString() ?: "—", t.average?.toString() ?: "—"),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Text(stringResource(R.string.mf_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
    }
}

@Composable
private fun MisfireCard(title: Int, cylinders: List<CylinderMisfire>, highlight: Int?, value: (CylinderMisfire) -> Int?) {
    val rows = cylinders.mapNotNull { c ->
        value(c)?.let { v -> BarRow(stringResource(R.string.mf_cylinder, c.cylinder), v, emphasized = highlight == null || highlight == c.cylinder) }
    }
    if (rows.isEmpty()) return
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleSmall)
            BarRows(rows)
        }
    }
}
