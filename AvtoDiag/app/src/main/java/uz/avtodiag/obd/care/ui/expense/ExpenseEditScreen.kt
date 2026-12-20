package uz.avtodiag.obd.care.ui.expense

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import uz.avtodiag.obd.R
import uz.avtodiag.obd.care.data.ExpenseRepository
import uz.avtodiag.obd.care.data.GarageRepository
import uz.avtodiag.obd.care.data.BudgetChecker
import uz.avtodiag.obd.care.data.PhotoStore
import uz.avtodiag.obd.care.logic.CareLimits
import uz.avtodiag.obd.care.model.ExpenseCategory
import uz.avtodiag.obd.care.model.PaymentMethod
import uz.avtodiag.obd.care.model.enumOrNull
import uz.avtodiag.obd.care.model.km
import uz.avtodiag.obd.care.ui.CareTopBar
import uz.avtodiag.obd.care.ui.ConfirmDialog
import uz.avtodiag.obd.care.ui.DateField
import uz.avtodiag.obd.care.ui.IntField
import uz.avtodiag.obd.care.ui.MoneyField
import uz.avtodiag.obd.care.ui.PhotoImage
import uz.avtodiag.obd.care.ui.Snack
import uz.avtodiag.obd.care.ui.SuggestField
import uz.avtodiag.obd.care.ui.TextInput
import uz.avtodiag.obd.care.ui.icon
import uz.avtodiag.obd.care.ui.kmText
import uz.avtodiag.obd.data.db.ExpenseEntity
import java.io.File
import java.time.LocalDate
import javax.inject.Inject

@HiltViewModel
class ExpenseEditViewModel @Inject constructor(
    state: SavedStateHandle,
    private val repo: ExpenseRepository,
    private val garage: GarageRepository,
    val photos: PhotoStore,
    private val budgets: BudgetChecker,
) : ViewModel() {
    val vehicleId: Long = state.get<Long>("vehicleId") ?: 0L
    val id: Long = state.get<Long>("id") ?: 0L
    private val copyOf: Long = state.get<Long>("copyOf") ?: 0L
    val isEdit get() = id != 0L

    var category by mutableStateOf(enumOrNull<ExpenseCategory>(state.get<String>("category")))
    var title by mutableStateOf("")
    var amount by mutableStateOf("")
    var date by mutableStateOf(LocalDate.now())
    var mileage by mutableStateOf("")
    var payment by mutableStateOf<PaymentMethod?>(null)
    var receipt by mutableStateOf<String?>(null)
    var recurring by mutableStateOf(false)
    var months by mutableIntStateOf(1)
    var notes by mutableStateOf("")
    var titles by mutableStateOf(emptyList<String>())
    var carKm by mutableStateOf<Int?>(null)
    var loaded by mutableStateOf(false)
    var errors by mutableStateOf<Map<String, Int>>(emptyMap())
    var photoFailed by mutableStateOf(false)
    private var original: ExpenseEntity? = null
    private val imported = mutableListOf<String>()
    private var saved = false
    var cameraFile: File? = null

    init {
        viewModelScope.launch {
            carKm = garage.byId(vehicleId)?.km
            titles = repo.titles()
            val src = when {
                id != 0L -> repo.byId(id)
                copyOf != 0L -> repo.byId(copyOf)
                else -> null
            }
            src?.let { e ->
                if (id != 0L) original = e
                category = ExpenseCategory.of(e.category)
                title = e.title.orEmpty()
                amount = e.amount.toString()
                payment = PaymentMethod.of(e.payment)
                recurring = e.recurring
                months = e.recurrenceMonths ?: 1
                notes = if (id != 0L) e.notes.orEmpty() else ""
                if (id != 0L) {
                    date = LocalDate.ofEpochDay(e.date)
                    mileage = e.mileage?.toString().orEmpty()
                    receipt = e.receipt
                }
            }
            loaded = true
        }
    }

    fun importReceipt(uri: Uri) = viewModelScope.launch {
        val name = photos.import(uri)
        if (name == null) photoFailed = true else {
            imported += name
            receipt = name
        }
    }

    /** Saqlaydi; muvaffaqiyatli bo'lsa — byudjet ogohlantirishi (bo'lsa) matni uchun holat. */
    suspend fun save(): BudgetChecker.Status? {
        val e = mutableMapOf<String, Int>()
        val cat = category
        if (cat == null) e["category"] = R.string.exp_select_category
        val a = amount.toLongOrNull()
        if (a == null || a <= 0 || a > CareLimits.MAX_AMOUNT) e["amount"] = if (amount.isBlank()) R.string.field_required else R.string.field_positive
        val km = mileage.toIntOrNull()
        if (mileage.isNotBlank() && (km == null || km > CareLimits.MAX_KM)) e["mileage"] = R.string.field_invalid
        if (date.isAfter(LocalDate.now())) e["date"] = R.string.date_future
        errors = e
        if (e.isNotEmpty() || cat == null || a == null) return null
        val base = original ?: ExpenseEntity(vehicleId = vehicleId, category = cat.name, amount = a, date = date.toEpochDay(), createdAt = 0)
        repo.save(
            base.copy(
                category = cat.name, title = title, amount = a, date = date.toEpochDay(), mileage = km,
                payment = payment?.name, receipt = receipt, recurring = recurring,
                recurrenceMonths = if (recurring) months else null, notes = notes,
            ),
        )
        saved = true
        imported.filter { it != receipt }.forEach(photos::delete)
        return budgets.check(vehicleId, date)
    }

    suspend fun delete() {
        repo.delete(id)
        saved = true
    }

    override fun onCleared() {
        if (!saved) imported.forEach(photos::delete)
        cameraFile?.delete()
    }
}

private val RECUR = listOf(1 to R.string.exp_every_1, 3 to R.string.exp_every_3, 6 to R.string.exp_every_6, 12 to R.string.exp_every_12)

@Composable
fun ExpenseEditScreen(onBack: () -> Unit, vm: ExpenseEditViewModel = hiltViewModel()) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val res = LocalResources.current
    var confirmDelete by remember { mutableStateOf(false) }
    val budgetText = rememberBudgetText()

    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let(vm::importReceipt) }
    var pendingCamera by remember { mutableStateOf<Uri?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = pendingCamera
        if (ok && uri != null) vm.importReceipt(uri)
        pendingCamera = null
    }

    val save: () -> Unit = {
        scope.launch {
            vm.save()?.let { st ->
                Snack.show(budgetText(st) ?: res.getString(R.string.saved), long = st.level != uz.avtodiag.obd.care.logic.BudgetLevel.OK)
                onBack()
            }
        }
    }

    Scaffold(
        topBar = {
            CareTopBar(stringResource(if (vm.isEdit) R.string.exp_edit_title else R.string.exp_new_title), onBack) {
                if (vm.isEdit) IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Default.Delete, stringResource(R.string.action_delete)) }
                TextButton(onClick = save, enabled = vm.loaded) { Text(stringResource(R.string.action_save)) }
            }
        },
    ) { padding ->
        if (!vm.loaded) return@Scaffold
        val err = vm.errors
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(R.string.exp_category), style = MaterialTheme.typography.titleMedium)
            err["category"]?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            CategoryGrid(vm.category) { vm.category = it; vm.errors = vm.errors - "category" }

            SuggestField(vm.title, { vm.title = it }, stringResource(R.string.exp_title_field), vm.titles)
            MoneyField(vm.amount, { vm.amount = it; vm.errors = vm.errors - "amount" }, stringResource(R.string.field_amount), error = err["amount"]?.let { stringResource(it) })
            DateField(stringResource(R.string.field_date), vm.date, { it?.let { d -> vm.date = d } }, max = LocalDate.now(), error = err["date"]?.let { stringResource(it) })
            IntField(
                vm.mileage, { vm.mileage = it }, stringResource(R.string.exp_mileage_optional),
                error = err["mileage"]?.let { stringResource(it) },
                supporting = vm.carKm?.let { stringResource(R.string.km_current, kmText(it)) },
            )

            Text(stringResource(R.string.exp_payment), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 4.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PaymentMethod.entries.forEach { p ->
                    FilterChip(
                        selected = vm.payment == p,
                        onClick = { vm.payment = if (vm.payment == p) null else p },
                        label = { Text(stringResource(p.label)) },
                        leadingIcon = { Icon(p.icon, null, Modifier.size(18.dp)) },
                    )
                }
            }

            Text(stringResource(R.string.exp_receipt), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 4.dp))
            val r = vm.receipt
            if (r != null) {
                Box {
                    PhotoImage(vm.photos.file(r), Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(12.dp)), maxSide = 1200)
                    FilledTonalIconButton(onClick = { vm.receipt = null }, modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)) {
                        Icon(Icons.Default.Close, stringResource(R.string.photo_remove))
                    }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            val f = vm.photos.newCameraFile()
                            vm.cameraFile = f
                            val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", f)
                            pendingCamera = uri
                            runCatching { camera.launch(uri) }.onFailure { vm.photoFailed = true }
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Default.PhotoCamera, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.exp_receipt_camera), maxLines = 1)
                    }
                    OutlinedButton(onClick = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.PhotoLibrary, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.exp_receipt_gallery), maxLines = 1)
                    }
                }
            }
            if (vm.photoFailed) Text(stringResource(R.string.photo_failed), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)

            Row(Modifier.fillMaxWidth().clickable { vm.recurring = !vm.recurring }.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.exp_recurring))
                    Text(stringResource(R.string.exp_recurring_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = vm.recurring, onCheckedChange = { vm.recurring = it })
            }
            if (vm.recurring) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RECUR.forEach { (m, label) ->
                        FilterChip(selected = vm.months == m, onClick = { vm.months = m }, label = { Text(stringResource(label)) })
                    }
                }
            }
            TextInput(vm.notes, { vm.notes = it }, stringResource(R.string.field_notes), singleLine = false, maxLength = 500)
            Spacer(Modifier.height(8.dp))
            Button(onClick = save, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text(stringResource(R.string.action_save)) }
        }
    }
    if (confirmDelete) {
        ConfirmDialog(stringResource(R.string.exp_delete), onConfirm = { scope.launch { vm.delete(); onBack() } }, onDismiss = { confirmDelete = false })
    }
}

@Composable
private fun CategoryGrid(selected: ExpenseCategory?, onSelect: (ExpenseCategory) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ExpenseCategory.entries.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { c ->
                    val on = c == selected
                    OutlinedCard(
                        onClick = { onSelect(c) },
                        modifier = Modifier.weight(1f).heightIn(min = 80.dp),
                        colors = CardDefaults.outlinedCardColors(
                            containerColor = if (on) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                        ),
                        border = BorderStroke(if (on) 2.dp else 1.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Column(Modifier.fillMaxWidth().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(c.icon, null, Modifier.size(26.dp), tint = if (on) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary)
                            Text(
                                stringResource(c.label),
                                style = MaterialTheme.typography.labelMedium,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                color = if (on) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}
