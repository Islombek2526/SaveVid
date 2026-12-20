package uz.avtodiag.obd.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import kotlinx.coroutines.launch
import uz.avtodiag.obd.R
import uz.avtodiag.obd.data.VehicleSession
import javax.inject.Inject

@HiltViewModel
class VehicleQuestionViewModel @Inject constructor(private val session: VehicleSession) : ViewModel() {
    val question = session.question
    fun chooseExisting(id: Long) = viewModelScope.launch { session.chooseExisting(id) }
    fun createNew(name: String?, profileId: String?, inGarage: Boolean?) = viewModelScope.launch { session.createNew(name, profileId, inGarage) }
}

/**
 * "Bu qaysi mashina?" — ulanishda mashina avval tekshirilmagan (yoki VIN berilmagan) bo'lsa chiqadi.
 * Yopib yuborilsa — yangi guruh yaratiladi.
 */
@Composable
fun VehicleQuestionDialog(vm: VehicleQuestionViewModel = hiltViewModel()) {
    val q by vm.question.collectAsStateWithLifecycle()
    val question = q ?: return
    var selected by remember(question) { mutableLongStateOf(NEW) }
    var name by remember(question) { mutableStateOf(question.suggestedName) }
    var model by remember(question) { mutableStateOf(question.profileId) }
    var garage by remember(question) { mutableStateOf(question.garageEmpty) }

    AlertDialog(
        onDismissRequest = { vm.createNew(null, model, null) },
        title = { Text(stringResource(R.string.veh_q_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    question.knownVin?.let { stringResource(R.string.veh_q_text_vin, it) } ?: stringResource(R.string.veh_q_text_novin),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Row(Modifier.selectable(selected == NEW) { selected = NEW }, verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected == NEW, onClick = null)
                    Text(stringResource(R.string.veh_new))
                }
                if (selected == NEW) {
                    OutlinedTextField(name, { name = it.take(40) }, label = { Text(stringResource(R.string.veh_name)) }, singleLine = true)
                    // Model shu yerda bir marta tanlanadi — keyin bu mashinaga ulanganda avtomatik qo'llanadi
                    ProfilePicker(model, { model = it })
                    // Boshqa odamning mashinasi tekshirilayotgan bo'lsa — garajga qo'shilmaydi (faqat tarixda qoladi)
                    Row(Modifier.toggleable(garage, onValueChange = { garage = it }), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(garage, onCheckedChange = null)
                        Text(stringResource(R.string.veh_add_garage), style = MaterialTheme.typography.bodyMedium)
                    }
                }
                question.candidates.forEach { v ->
                    Row(Modifier.selectable(selected == v.id) { selected = v.id }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected == v.id, onClick = null)
                        Column {
                            Text(v.name)
                            v.vin?.let { Text("VIN: $it", style = MaterialTheme.typography.bodySmall) }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { if (selected == NEW) vm.createNew(name, model, garage) else vm.chooseExisting(selected) }) {
                Text(stringResource(R.string.veh_save))
            }
        },
    )
}

private const val NEW = -1L
