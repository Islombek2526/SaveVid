package uz.avtodiag.obd.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Report
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import uz.avtodiag.obd.R

/**
 * Xavfsizlik ogohlantirishi: [stop] bo'lsa "Haydashni to'xtating", aks holda "Ehtiyot bo'ling".
 * Rang bilan birga belgi va sarlavha matni ham bor — faqat rangga tayanmaydi.
 */
@Composable
fun SafetyBanner(@StringRes text: Int, stop: Boolean, modifier: Modifier = Modifier) {
    val container = if (stop) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.tertiaryContainer
    val content = if (stop) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onTertiaryContainer
    Card(modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = container, contentColor = content)) {
        Row(Modifier.padding(12.dp)) {
            Icon(if (stop) Icons.Default.Report else Icons.Default.Warning, null)
            Spacer(Modifier.width(10.dp))
            Column {
                Text(
                    stringResource(if (stop) R.string.safety_stop_title else R.string.safety_caution_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { heading() },
                )
                Text(stringResource(text), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 2.dp))
            }
        }
    }
}
