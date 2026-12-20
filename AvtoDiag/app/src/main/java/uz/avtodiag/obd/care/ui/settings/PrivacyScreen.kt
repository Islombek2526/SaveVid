package uz.avtodiag.obd.care.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import uz.avtodiag.obd.R
import uz.avtodiag.obd.care.ui.CareTopBar

/** Maxfiylik siyosati (ilova ichida; Play Market uchun matn README da). */
@Composable
fun PrivacyScreen(onBack: () -> Unit) {
    Scaffold(topBar = { CareTopBar(stringResource(R.string.set_privacy), onBack = onBack) }) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            listOf(R.string.pp_data, R.string.pp_no_server, R.string.pp_permissions, R.string.pp_files, R.string.pp_delete).forEach {
                Text(stringResource(it), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
