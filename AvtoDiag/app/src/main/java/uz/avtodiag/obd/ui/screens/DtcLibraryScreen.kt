package uz.avtodiag.obd.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import uz.avtodiag.obd.R
import uz.avtodiag.obd.care.data.CarePrefs
import uz.avtodiag.obd.obd.DtcAdvice
import uz.avtodiag.obd.obd.DtcDescriptions
import uz.avtodiag.obd.obd.DtcFilter
import uz.avtodiag.obd.obd.DtcLibrary
import uz.avtodiag.obd.ui.components.SafetyBanner
import uz.avtodiag.obd.ui.components.currentLanguage
import javax.inject.Inject

@HiltViewModel
class DtcLibraryViewModel @Inject constructor(private val prefs: CarePrefs) : ViewModel() {
    val favorites = prefs.settings.map { it.dtcFavorites }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    fun toggle(code: String) {
        viewModelScope.launch { prefs.toggleFavorite(code) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DtcLibraryScreen(onBack: () -> Unit, vm: DtcLibraryViewModel = hiltViewModel()) {
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(DtcFilter.ALL) }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val lang = currentLanguage()
    val results = remember(query, filter, favorites, lang) {
        DtcLibrary.search(query, filter, favorites) { DtcDescriptions.describe(it, lang) }
    }
    val exact = DtcLibrary.parseCode(query)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.dtcl_title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) } },
            )
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it.take(60) },
                    label = { Text(stringResource(R.string.dtcl_search)) },
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Default.Clear, stringResource(R.string.action_clear)) }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, imeAction = ImeAction.Search),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            item {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DtcFilter.entries.forEach { f ->
                        FilterChip(
                            selected = filter == f,
                            onClick = { filter = f },
                            label = { Text(stringResource(f.labelRes)) },
                            leadingIcon = if (f == DtcFilter.FAVORITES) ({ Icon(Icons.Default.Star, null) }) else null,
                        )
                    }
                }
            }
            if (exact != null && exact !in results) {
                item {
                    Card(
                        onClick = { open = exact },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    ) {
                        Text(stringResource(R.string.dtcl_unlisted, exact), modifier = Modifier.padding(16.dp))
                    }
                }
            }
            item {
                Text(
                    stringResource(R.string.dtcl_found, results.size),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            if (results.isEmpty()) {
                item {
                    Text(
                        stringResource(if (filter == DtcFilter.FAVORITES && query.isBlank()) R.string.dtcl_fav_empty else R.string.dtcl_empty),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }
            items(results, key = { it }) { code ->
                val fav = code in favorites
                ListItem(
                    headlineContent = { Text(code, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold) },
                    supportingContent = {
                        Text(
                            DtcDescriptions.describe(code, lang) ?: stringResource(DtcDescriptions.categoryRes(code)),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    trailingContent = { StarButton(fav) { vm.toggle(code) } },
                    modifier = Modifier.clickable { open = code },
                )
                HorizontalDivider()
            }
            item {
                Text(
                    stringResource(R.string.dtcl_footer, DtcDescriptions.codes.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }
    }

    open?.let { code ->
        DtcInfoDialog(code, lang, code in favorites, onStar = { vm.toggle(code) }, onDismiss = { open = null })
    }
}

@Composable
private fun StarButton(fav: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        if (fav) Icon(Icons.Default.Star, stringResource(R.string.dtcl_remove_fav), tint = MaterialTheme.colorScheme.primary)
        else Icon(Icons.Default.StarBorder, stringResource(R.string.dtcl_add_fav))
    }
}

/** Kod haqida batafsil: ma'no, manba va ishonch, xavfsizlik, maslahat. */
@Composable
fun DtcInfoDialog(code: String, lang: String, favorite: Boolean, onStar: () -> Unit, onDismiss: () -> Unit) {
    val description = DtcDescriptions.describe(code, lang)
    val source = DtcLibrary.source(code)
    val safety = DtcLibrary.safety(code)
    val advice = DtcAdvice.res(code)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(code, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                StarButton(favorite, onStar)
            }
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(description ?: stringResource(R.string.dtcl_no_desc), style = MaterialTheme.typography.bodyLarge)
                Text(stringResource(R.string.dtcl_category, stringResource(DtcDescriptions.categoryRes(code))), style = MaterialTheme.typography.bodySmall)
                Column {
                    Text(stringResource(R.string.dtcl_source, stringResource(source.labelRes)), style = MaterialTheme.typography.labelLarge)
                    Text(stringResource(source.noteRes), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                }
                safety?.let { SafetyBanner(it.textRes, it.stop) }
                if (advice != null) {
                    Column {
                        Text(stringResource(R.string.adv_title), style = MaterialTheme.typography.labelLarge)
                        Text(stringResource(advice), style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.dtcl_advice_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                    }
                } else {
                    Text(stringResource(R.string.dtcl_no_advice), style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) } },
    )
}
