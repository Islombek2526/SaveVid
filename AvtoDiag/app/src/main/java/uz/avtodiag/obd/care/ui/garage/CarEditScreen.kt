package uz.avtodiag.obd.care.ui.garage

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import uz.avtodiag.obd.R
import uz.avtodiag.obd.care.data.GarageRepository
import uz.avtodiag.obd.care.data.PhotoStore
import uz.avtodiag.obd.care.logic.CareLimits
import uz.avtodiag.obd.care.logic.Money
import uz.avtodiag.obd.care.model.CarFuel
import uz.avtodiag.obd.care.model.CarNames
import uz.avtodiag.obd.care.model.carFuel
import uz.avtodiag.obd.care.model.carFuel2
import uz.avtodiag.obd.care.ui.CareTopBar
import uz.avtodiag.obd.care.ui.DateField
import uz.avtodiag.obd.care.ui.DropdownField
import uz.avtodiag.obd.care.ui.IntField
import uz.avtodiag.obd.care.ui.PhotoImage
import uz.avtodiag.obd.care.ui.SuggestField
import uz.avtodiag.obd.care.ui.TextInput
import uz.avtodiag.obd.data.db.VehicleEntity
import uz.avtodiag.obd.obd.VinDecoder
import java.time.LocalDate
import javax.inject.Inject

@HiltViewModel
class CarEditViewModel @Inject constructor(
    state: SavedStateHandle,
    private val garage: GarageRepository,
    val photos: PhotoStore,
) : ViewModel() {
    val id: Long = state.get<Long>("id") ?: 0L

    var brand by mutableStateOf("")
    var model by mutableStateOf("")
    var year by mutableStateOf("")
    var plate by mutableStateOf("")
    var color by mutableStateOf("")
    var fuel by mutableStateOf(CarFuel.PETROL)
    var fuel2 by mutableStateOf<CarFuel?>(null)
    var mileage by mutableStateOf("")
    var vin by mutableStateOf("")
    var purchase by mutableStateOf<LocalDate?>(null)
    var photo by mutableStateOf<String?>(null)
    var notes by mutableStateOf("")
    var loaded by mutableStateOf(id == 0L)
    var photoFailed by mutableStateOf(false)

    /** Xato matnlari (string resurs id) maydon bo'yicha. */
    var errors by mutableStateOf<Map<String, Int>>(emptyMap())

    private var original: VehicleEntity? = null
    private val imported = mutableListOf<String>()
    private var saved = false

    init {
        if (id != 0L) viewModelScope.launch {
            garage.byId(id)?.let { v ->
                original = v
                brand = v.brand.orEmpty()
                model = v.model.orEmpty()
                year = v.year?.toString().orEmpty()
                plate = v.plate.orEmpty()
                color = v.color.orEmpty()
                fuel = v.carFuel
                fuel2 = v.carFuel2
                mileage = v.lastKm?.toInt()?.toString().orEmpty()
                vin = v.vin.orEmpty()
                purchase = v.purchaseDate?.let(LocalDate::ofEpochDay)
                photo = v.photo
                notes = v.notes.orEmpty()
            }
            loaded = true
        }
    }

    fun importPhoto(uri: Uri) = viewModelScope.launch {
        val name = photos.import(uri)
        if (name == null) photoFailed = true else {
            imported += name
            photo = name
        }
    }

    val maxYear: Int get() = LocalDate.now().year + 1

    /** Tekshirib saqlaydi; muvaffaqiyatli bo'lsa avtomobil id'sini qaytaradi. */
    suspend fun save(): Long? {
        val e = mutableMapOf<String, Int>()
        if (brand.isBlank()) e["brand"] = R.string.field_required
        if (model.isBlank()) e["model"] = R.string.field_required
        val km = mileage.toIntOrNull()
        if (mileage.isBlank()) e["mileage"] = R.string.field_required
        else if (km == null || km > CareLimits.MAX_KM) e["mileage"] = R.string.car_mileage_invalid
        val y = year.toIntOrNull()
        if (year.isNotBlank() && (y == null || y < 1950 || y > maxYear)) e["year"] = R.string.car_year_invalid
        val v = vin.trim().uppercase()
        if (v.isNotEmpty()) {
            if (!VinDecoder.isValidFormat(v)) e["vin"] = R.string.car_vin_invalid
            else if (garage.vinTaken(v, id)) e["vin"] = R.string.car_vin_taken
        }
        errors = e
        if (e.isNotEmpty()) return null
        val base = original ?: VehicleEntity(name = "", vin = null, profileId = null, createdAt = 0, lastSeen = 0)
        val edit = base.copy(
            brand = brand.trim(), model = model.trim(), year = y, plate = plate.trim().uppercase().ifEmpty { null },
            color = color.trim().ifEmpty { null }, fuel = fuel.name, fuel2 = fuel2?.takeIf { it != fuel }?.name,
            vin = v.ifEmpty { null }, purchaseDate = purchase?.toEpochDay(), photo = photo, notes = notes.trim().ifEmpty { null },
        )
        val newId = garage.save(edit, km)
        saved = true
        imported.filter { it != photo }.forEach(photos::delete)
        return newId
    }

    override fun onCleared() {
        // Saqlanmay chiqilsa — shu safar tanlangan rasmlar o'chiriladi
        if (!saved) imported.forEach(photos::delete)
    }
}

private val BRANDS = listOf(
    "Chevrolet", "Ravon", "Daewoo", "BYD", "Kia", "Hyundai", "Toyota", "Chery", "Haval", "Changan", "Geely",
    "Jac", "Lada", "Nissan", "Volkswagen", "Mercedes-Benz", "BMW", "Lexus", "Honda", "Mitsubishi", "Tesla", "Zeekr",
)

private fun modelSuggestions(brand: String): List<String> = when (brand.trim().lowercase()) {
    "chevrolet", "ravon" -> CarNames.PROFILE_MODELS.values.toList() + listOf("Lacetti", "Nexia 2", "Matiz")
    "daewoo" -> listOf("Nexia", "Matiz", "Damas", "Labo", "Lacetti", "Tico")
    else -> emptyList()
}

@Composable
fun CarEditScreen(onBack: () -> Unit, onSaved: (Long) -> Unit, vm: CarEditViewModel = hiltViewModel()) {
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let(vm::importPhoto) }
    val photoFailedText = stringResource(R.string.photo_failed)
    LaunchedEffect(vm.photoFailed) {
        if (vm.photoFailed) {
            snackbar.showSnackbar(photoFailedText)
            vm.photoFailed = false
        }
    }
    val save: () -> Unit = { scope.launch { vm.save()?.let(onSaved) } }

    Scaffold(
        topBar = {
            CareTopBar(stringResource(if (vm.id == 0L) R.string.car_new_title else R.string.car_edit_title), onBack) {
                TextButton(onClick = save, enabled = vm.loaded) { Text(stringResource(R.string.action_save)) }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        if (!vm.loaded) return@Scaffold
        val err = vm.errors
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Rasm
            Box(
                Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center,
            ) {
                val file = vm.photo?.let { vm.photos.file(it) }
                PhotoImage(file, Modifier.fillMaxSize()) {
                    androidx.compose.material3.Surface(color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxSize()) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.AddAPhoto, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                    Text(stringResource(R.string.photo_pick))
                }
                if (vm.photo != null) TextButton(onClick = { vm.photo = null }) { Text(stringResource(R.string.photo_remove)) }
            }

            SuggestField(
                vm.brand, { vm.brand = it }, stringResource(R.string.car_brand), BRANDS,
                error = err["brand"]?.let { stringResource(it) }, capitalization = KeyboardCapitalization.Words,
            )
            SuggestField(
                vm.model, { vm.model = it }, stringResource(R.string.car_model), modelSuggestions(vm.brand),
                error = err["model"]?.let { stringResource(it) }, capitalization = KeyboardCapitalization.Words,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IntField(
                    vm.year, { vm.year = it }, stringResource(R.string.car_year), Modifier.weight(1f),
                    error = err["year"]?.let { stringResource(it, 1950, vm.maxYear) }, maxLength = 4, grouping = false,
                )
                TextInput(vm.plate, { vm.plate = it }, stringResource(R.string.car_plate), Modifier.weight(1f), maxLength = 12, capitalization = KeyboardCapitalization.Characters)
            }
            TextInput(vm.color, { vm.color = it }, stringResource(R.string.car_color), maxLength = 30)
            DropdownField(stringResource(R.string.car_fuel), CarFuel.entries, vm.fuel, { vm.fuel = it; if (vm.fuel2 == it) vm.fuel2 = null }, { stringResource(it.label) })
            DropdownField(
                stringResource(R.string.car_fuel2), listOf<CarFuel?>(null) + CarFuel.entries.filter { it != vm.fuel && it.isGas },
                vm.fuel2, { vm.fuel2 = it }, { it?.let { f -> stringResource(f.label) } ?: stringResource(R.string.none_option) },
            )
            IntField(
                vm.mileage, { vm.mileage = it }, stringResource(R.string.car_mileage),
                error = err["mileage"]?.let { if (it == R.string.car_mileage_invalid) stringResource(it, Money.group(CareLimits.MAX_KM.toLong())) else stringResource(it) },
            )
            TextInput(
                vm.vin, { vm.vin = it.uppercase().filter { c -> c.isLetterOrDigit() } }, stringResource(R.string.car_vin),
                error = err["vin"]?.let { stringResource(it) }, maxLength = 17, capitalization = KeyboardCapitalization.Characters,
            )
            DateField(stringResource(R.string.car_purchase), vm.purchase, { vm.purchase = it }, max = LocalDate.now(), clearable = true)
            TextInput(vm.notes, { vm.notes = it }, stringResource(R.string.field_notes), singleLine = false, maxLength = 500)
            Spacer(Modifier.height(8.dp))
            Button(onClick = save, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text(stringResource(R.string.action_save)) }
            Spacer(Modifier.width(1.dp))
        }
    }
}
