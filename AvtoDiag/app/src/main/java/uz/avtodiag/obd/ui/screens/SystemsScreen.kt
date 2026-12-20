package uz.avtodiag.obd.ui.screens

import androidx.annotation.StringRes
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import uz.avtodiag.obd.R
import uz.avtodiag.obd.obd.Symptoms

/** Tizim haqida qo'llanma bo'limi va unga tegishli belgilar (belgi bo'yicha tekshiruvga havola). */
class SystemGuide(
    @param:StringRes val title: Int,
    @param:StringRes val how: Int,
    @param:StringRes val signs: Int,
    @param:StringRes val faults: Int,
    @param:StringRes val checks: Int,
    val symptoms: List<String>,
)

val SYSTEM_GUIDES = listOf(
    SystemGuide(R.string.sys_engine, R.string.sys_engine_how, R.string.sys_engine_signs, R.string.sys_engine_faults, R.string.sys_engine_checks, listOf("noise", "power_loss", "smoke")),
    SystemGuide(R.string.sys_fuel, R.string.sys_fuel_how, R.string.sys_fuel_signs, R.string.sys_fuel_faults, R.string.sys_fuel_checks, listOf("crank_no_start", "hot_start", "power_loss")),
    SystemGuide(R.string.sys_air, R.string.sys_air_how, R.string.sys_air_signs, R.string.sys_air_faults, R.string.sys_air_checks, listOf("rough_idle", "power_loss")),
    SystemGuide(R.string.sys_ignition, R.string.sys_ignition_how, R.string.sys_ignition_signs, R.string.sys_ignition_faults, R.string.sys_ignition_checks, listOf("rough_idle", "check_engine", "cold_start")),
    SystemGuide(R.string.sys_electric, R.string.sys_electric_how, R.string.sys_electric_signs, R.string.sys_electric_faults, R.string.sys_electric_checks, listOf("no_crank", "battery_drain", "no_charge", "starter")),
    SystemGuide(R.string.sys_cooling, R.string.sys_cooling_how, R.string.sys_cooling_signs, R.string.sys_cooling_faults, R.string.sys_cooling_checks, listOf("overheat")),
    SystemGuide(R.string.sys_transmission, R.string.sys_transmission_how, R.string.sys_transmission_signs, R.string.sys_transmission_faults, R.string.sys_transmission_checks, listOf("gearbox")),
    SystemGuide(R.string.sys_brakes, R.string.sys_brakes_how, R.string.sys_brakes_signs, R.string.sys_brakes_faults, R.string.sys_brakes_checks, listOf("brakes")),
    SystemGuide(R.string.sys_exhaust, R.string.sys_exhaust_how, R.string.sys_exhaust_signs, R.string.sys_exhaust_faults, R.string.sys_exhaust_checks, listOf("smoke", "check_engine")),
    SystemGuide(R.string.sys_sensors, R.string.sys_sensors_how, R.string.sys_sensors_signs, R.string.sys_sensors_faults, R.string.sys_sensors_checks, listOf("check_engine", "high_fuel")),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SystemsScreen(onBack: () -> Unit, onSymptom: (String) -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.sys_title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) } },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { Text(stringResource(R.string.sys_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline) }
            items(SYSTEM_GUIDES, key = { it.title }) { g -> SystemCard(g, onSymptom) }
        }
    }
}

@Composable
private fun SystemCard(g: SystemGuide, onSymptom: (String) -> Unit) {
    var open by rememberSaveable(g.title) { mutableStateOf(false) }
    Card(onClick = { open = !open }, modifier = Modifier.fillMaxWidth().animateContentSize()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(g.title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).semantics { heading() })
                Icon(if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null)
            }
            if (open) {
                Section(R.string.sys_how, g.how)
                Section(R.string.sys_signs, g.signs)
                Section(R.string.sys_faults, g.faults)
                Section(R.string.sys_checks, g.checks)
                Text(stringResource(R.string.sys_related), style = MaterialTheme.typography.labelLarge)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    g.symptoms.mapNotNull { Symptoms.byId(it) }.forEach { s ->
                        AssistChip(onClick = { onSymptom(s.id) }, label = { Text(stringResource(s.title), maxLines = 1) })
                    }
                }
            }
        }
    }
}

@Composable
private fun Section(@StringRes title: Int, @StringRes body: Int) {
    Column {
        Text(stringResource(title), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Text(stringResource(body), style = MaterialTheme.typography.bodyMedium)
    }
}
