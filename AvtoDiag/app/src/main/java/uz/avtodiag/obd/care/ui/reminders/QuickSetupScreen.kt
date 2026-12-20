package uz.avtodiag.obd.care.ui.reminders

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import uz.avtodiag.obd.R
import uz.avtodiag.obd.care.data.CarePrefs
import uz.avtodiag.obd.care.data.GarageRepository
import uz.avtodiag.obd.care.data.ReminderRepository
import uz.avtodiag.obd.care.logic.ReminderSource
import uz.avtodiag.obd.care.model.ReminderType
import uz.avtodiag.obd.care.model.title
import uz.avtodiag.obd.care.model.usesGas
import uz.avtodiag.obd.care.ui.CareTopBar
import uz.avtodiag.obd.care.ui.DateField
import uz.avtodiag.obd.care.ui.IconBadge
import uz.avtodiag.obd.care.ui.Snack
import uz.avtodiag.obd.care.ui.icon
import java.time.LocalDate
import javax.inject.Inject

@HiltViewModel
class QuickSetupViewModel @Inject constructor(
    state: SavedStateHandle,
    private val repo: ReminderRepository,
    private val garage: GarageRepository,
    private val prefs: CarePrefs,
) : ViewModel() {
    val vehicleId: Long = state.get<Long>("vehicleId") ?: 0L
    var carTitle by mutableStateOf("")
        private set
    var types by mutableStateOf<List<ReminderType>>(emptyList())
        private set
    var existing by mutableStateOf<List<ReminderType>>(emptyList())
        private set
    val dates = mutableStateMapOf<ReminderType, LocalDate>()
    var loaded by mutableStateOf(false)
        private set
    var permissionAsked by mutableStateOf(true)
        private set
    var error by mutableStateOf(false)

    init {
        viewModelScope.launch {
            val car = garage.byId(vehicleId)
            carTitle = car?.title.orEmpty()
            val all = ReminderType.QUICK_SETUP + listOfNotNull(ReminderType.GAS_CYLINDER.takeIf { car?.usesGas == true })
            val have = repo.items.first().filter { it.source == ReminderSource.REMINDER && it.vehicleId == vehicleId }.map { it.type }.toSet()
            existing = all.filter { it in have }
            types = all.filter { it !in have }
            permissionAsked = prefs.current().notifPermissionAsked
            loaded = true
        }
    }

    suspend fun save(): Int {
        val picked = dates.filterKeys { it in types }
        if (picked.isEmpty()) {
            error = true
            return 0
        }
        repo.quickSetup(vehicleId, picked)
        prefs.setQuickSetupDismissed()
        return picked.size
    }

    fun markAsked() = viewModelScope.launch {
        prefs.setPermissionAsked()
        permissionAsked = true
    }
}

@Composable
fun QuickSetupScreen(onBack: () -> Unit, vm: QuickSetupViewModel = hiltViewModel()) {
    val scope = rememberCoroutineScope()
    val res = LocalResources.current
    val gate = rememberNotificationGate(asked = vm.permissionAsked, onAsked = { vm.markAsked() }, onFinished = onBack)
    Scaffold(
        topBar = { CareTopBar(listOf(stringResource(R.string.rem_quick_title), vm.carTitle).filter { it.isNotEmpty() }.joinToString(" · "), onBack) },
    ) { pad ->
        if (!vm.loaded) return@Scaffold
        Column(
            Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.rem_quick_hint), style = MaterialTheme.typography.bodyMedium)
            if (vm.existing.isNotEmpty()) {
                val names = vm.existing.map { stringResource(it.label) }.joinToString(", ")
                Text(stringResource(R.string.rem_quick_existing, names), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            vm.types.forEach { t ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    IconBadge(t.icon, MaterialTheme.colorScheme.primary)
                    DateField(
                        stringResource(t.label),
                        vm.dates[t],
                        { d -> if (d == null) vm.dates.remove(t) else vm.dates[t] = d; vm.error = false },
                        Modifier.weight(1f),
                        clearable = true,
                    )
                }
            }
            if (vm.error) Text(stringResource(R.string.rem_quick_none), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            Button(
                onClick = {
                    scope.launch {
                        val n = vm.save()
                        if (n > 0) {
                            Snack.show(res.getString(R.string.rem_quick_saved, res.getQuantityString(R.plurals.n_reminders, n, n)))
                            gate()
                        }
                    }
                },
                enabled = vm.types.isNotEmpty(),
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.action_save)) }
        }
    }
}
