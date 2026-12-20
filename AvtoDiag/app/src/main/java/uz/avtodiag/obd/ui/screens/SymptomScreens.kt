package uz.avtodiag.obd.ui.screens

import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import uz.avtodiag.obd.R
import uz.avtodiag.obd.care.data.GarageRepository
import uz.avtodiag.obd.data.db.SymptomCheckDao
import uz.avtodiag.obd.data.db.SymptomCheckEntity
import uz.avtodiag.obd.obd.Answer
import uz.avtodiag.obd.obd.Likelihood
import uz.avtodiag.obd.obd.RankedCause
import uz.avtodiag.obd.obd.Symptoms
import uz.avtodiag.obd.ui.components.SafetyBanner
import uz.avtodiag.obd.ui.theme.OkColor
import uz.avtodiag.obd.ui.theme.WarningColor
import java.text.DateFormat
import java.util.Date
import javax.inject.Inject

// ---------------- Belgilar ro'yxati va oldingi tekshiruvlar ----------------

@HiltViewModel
class SymptomListViewModel @Inject constructor(private val dao: SymptomCheckDao) : ViewModel() {
    val history = dao.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun delete(id: Long) {
        viewModelScope.launch { dao.delete(id) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SymptomListScreen(onBack: () -> Unit, onOpen: (id: String, answers: String) -> Unit, vm: SymptomListViewModel = hiltViewModel()) {
    val history by vm.history.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.sym_title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) } },
            )
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                Text(
                    stringResource(R.string.sym_pick),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(16.dp).semantics { heading() },
                )
            }
            items(Symptoms.ALL, key = { it.id }) { s ->
                ListItem(
                    headlineContent = { Text(stringResource(s.title)) },
                    trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) },
                    modifier = Modifier.clickable { onOpen(s.id, "") },
                )
                HorizontalDivider()
            }
            item {
                Text(
                    stringResource(R.string.sym_history),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 8.dp).semantics { heading() },
                )
            }
            if (history.isEmpty()) {
                item { Text(stringResource(R.string.sym_history_empty), modifier = Modifier.padding(horizontal = 16.dp)) }
            }
            items(history, key = { "h" + it.id }) { h -> HistoryItem(h, onOpen = { onOpen(h.symptomId, h.answers) }, onDelete = { vm.delete(h.id) }) }
        }
    }
}

@Composable
private fun HistoryItem(h: SymptomCheckEntity, onOpen: () -> Unit, onDelete: () -> Unit) {
    val s = Symptoms.byId(h.symptomId)
    val top = h.causes.split(',').firstOrNull()?.let { Symptoms.CAUSES[it] }
    val date = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(h.createdAt))
    ListItem(
        overlineContent = { Text(date) },
        headlineContent = { Text(s?.let { stringResource(it.title) } ?: stringResource(R.string.sym_unknown_symptom)) },
        supportingContent = top?.let { c -> { Text(stringResource(R.string.sym_top_cause, stringResource(c.name))) } },
        trailingContent = { IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, stringResource(R.string.sym_delete)) } },
        modifier = if (s != null) Modifier.clickable(onClick = onOpen) else Modifier,
    )
}

// ---------------- Bitta belgi: savollar va natija ----------------

@HiltViewModel
class SymptomViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val dao: SymptomCheckDao,
    private val garage: GarageRepository,
) : ViewModel() {
    val symptom = Symptoms.byId(savedState.get<String>("id").orEmpty())
    private val _answers = MutableStateFlow(symptom?.let { Symptoms.decodeAnswers(it, savedState.get<String>("answers")) }.orEmpty())
    val answers = _answers.asStateFlow()
    private val _saved = MutableStateFlow(false)
    val saved = _saved.asStateFlow()

    fun answer(questionId: String, a: Answer) {
        _answers.update { it + (questionId to a) }
        _saved.value = false
    }

    fun save() {
        val s = symptom ?: return
        val current = _answers.value
        viewModelScope.launch {
            val ranked = Symptoms.rank(s, current)
            dao.insert(
                SymptomCheckEntity(
                    vehicleId = garage.active.first()?.id,
                    symptomId = s.id,
                    answers = Symptoms.encodeAnswers(current),
                    causes = ranked.take(TOP_SAVED).joinToString(",") { it.cause.id },
                    createdAt = System.currentTimeMillis(),
                ),
            )
            _saved.value = true
        }
    }

    private companion object {
        const val TOP_SAVED = 5
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SymptomScreen(onBack: () -> Unit, onOpenRoute: (String) -> Unit, vm: SymptomViewModel = hiltViewModel()) {
    val s = vm.symptom
    val answers by vm.answers.collectAsStateWithLifecycle()
    val saved by vm.saved.collectAsStateWithLifecycle()
    var showResult by rememberSaveable { mutableStateOf(s != null && answers.size >= s.questions.size) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(s?.let { stringResource(it.title) } ?: stringResource(R.string.sym_title), maxLines = 2) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) } },
            )
        },
    ) { padding ->
        if (s == null) {
            Text(stringResource(R.string.sym_unknown_symptom), modifier = Modifier.padding(padding).padding(16.dp))
            return@Scaffold
        }
        val dangers = Symptoms.dangers(s, answers)
        // Savollar ketma-ket: javob berilganlari va birinchi javobsizi ko'rinadi
        val firstOpen = s.questions.indexOfFirst { it.id !in answers }.let { if (it < 0) s.questions.size else it }
        val visible = s.questions.take((firstOpen + 1).coerceAtMost(s.questions.size))
        val allAnswered = firstOpen >= s.questions.size
        val ranked = Symptoms.rank(s, answers)

        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(dangers.distinctBy { it.text }) { d -> SafetyBanner(d.text, d.stop) }
            item { Text(stringResource(R.string.sym_intro), style = MaterialTheme.typography.bodyMedium) }
            itemsIndexed(visible, key = { _, q -> q.id }) { i, q ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("${i + 1}. " + stringResource(q.text), style = MaterialTheme.typography.titleSmall)
                        AnswerRow(answers[q.id]) { vm.answer(q.id, it) }
                    }
                }
            }
            item {
                Text(
                    stringResource(R.string.sym_answered, answers.size.coerceAtMost(s.questions.size), s.questions.size),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.outline,
                )
            }
            if (!showResult && !allAnswered) {
                item {
                    OutlinedButton(onClick = { showResult = true }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.sym_show_result)) }
                }
            }
            if (showResult || allAnswered) {
                item {
                    Text(stringResource(R.string.sym_results), style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
                    Text(stringResource(R.string.sym_disclaimer), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                }
                itemsIndexed(ranked, key = { _, r -> "c" + r.cause.id }) { i, r -> CauseCard(r, initiallyOpen = i == 0) }
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(stringResource(R.string.sym_next), style = MaterialTheme.typography.titleMedium)
                            Text(stringResource(R.string.sym_next_text), style = MaterialTheme.typography.bodyMedium)
                            Text(stringResource(s.hint), style = MaterialTheme.typography.bodyMedium)
                            s.route?.let { r -> OutlinedButton(onClick = { onOpenRoute(r) }) { Text(stringResource(R.string.sym_open_tool)) } }
                        }
                    }
                }
                item {
                    Button(onClick = vm::save, enabled = !saved && answers.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(if (saved) R.string.sym_saved else R.string.sym_save))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AnswerRow(current: Answer?, onPick: (Answer) -> Unit) {
    val options = listOf(Answer.YES to R.string.sym_yes, Answer.NO to R.string.sym_no, Answer.UNKNOWN to R.string.sym_unknown)
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        options.forEachIndexed { i, (a, label) ->
            SegmentedButton(
                selected = current == a,
                onClick = { onPick(a) },
                shape = SegmentedButtonDefaults.itemShape(index = i, count = options.size),
            ) { Text(stringResource(label), maxLines = 1) }
        }
    }
}

@Composable
private fun CauseCard(r: RankedCause, initiallyOpen: Boolean) {
    var open by rememberSaveable(r.cause.id) { mutableStateOf(initiallyOpen) }
    val color = when (r.likelihood) {
        Likelihood.HIGH -> MaterialTheme.colorScheme.error
        Likelihood.MEDIUM -> WarningColor
        Likelihood.LOW -> OkColor
    }
    Card(onClick = { open = !open }, modifier = Modifier.fillMaxWidth().animateContentSize()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(r.cause.name), style = MaterialTheme.typography.titleSmall)
                    // Ehtimollik matn bilan ham yoziladi — faqat rangga tayanilmaydi
                    Text(stringResource(r.likelihood.res), style = MaterialTheme.typography.labelMedium, color = color, fontWeight = FontWeight.Bold)
                }
                Icon(if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null)
            }
            if (open) {
                Text(stringResource(R.string.sym_how_check), style = MaterialTheme.typography.labelLarge)
                Text(stringResource(r.cause.check), style = MaterialTheme.typography.bodyMedium)
                val tools = r.cause.tools.map { stringResource(it.res) }
                if (tools.isNotEmpty()) Text(stringResource(R.string.sym_tools, tools.joinToString(", ")), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
            }
        }
    }
}
