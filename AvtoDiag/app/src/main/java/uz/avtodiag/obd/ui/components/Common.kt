package uz.avtodiag.obd.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import uz.avtodiag.obd.R
import uz.avtodiag.obd.obd.Dtc
import uz.avtodiag.obd.obd.DtcAdvice
import uz.avtodiag.obd.obd.DtcLibrary
import uz.avtodiag.obd.obd.DtcDescriptions
import uz.avtodiag.obd.obd.DtcKind
import uz.avtodiag.obd.obd.FailureType
import uz.avtodiag.obd.obd.Nrc
import uz.avtodiag.obd.ui.theme.WarningColor

@Composable
fun currentLanguage(): String = LocalConfiguration.current.locales[0].language

@Composable
fun NotConnectedPlaceholder(onConnect: () -> Unit) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Default.LinkOff, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.outline)
            Spacer(Modifier.padding(8.dp))
            Text(stringResource(R.string.not_connected_hint), style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.padding(8.dp))
            Button(onClick = onConnect) { Text(stringResource(R.string.action_connect)) }
        }
    }
}

@Composable
fun DtcCard(dtc: Dtc, modifier: Modifier = Modifier, showAdvice: Boolean = true) {
    val lang = currentLanguage()
    val description = DtcDescriptions.describe(dtc.code, lang)
    val category = stringResource(DtcDescriptions.categoryRes(dtc.baseCode))
    val (kindText, kindColor) = when (dtc.kind) {
        DtcKind.STORED -> stringResource(R.string.dtc_kind_stored) to MaterialTheme.colorScheme.error
        DtcKind.PENDING -> stringResource(R.string.dtc_kind_pending) to WarningColor
        DtcKind.PERMANENT -> stringResource(R.string.dtc_kind_permanent) to MaterialTheme.colorScheme.tertiary
        DtcKind.MODULE -> stringResource(R.string.dtc_kind_module) to MaterialTheme.colorScheme.primary
    }
    Card(modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    dtc.code,
                    style = MaterialTheme.typography.titleLarge,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.width(12.dp))
                KindChip(kindText, kindColor)
            }
            Text(description ?: category, style = MaterialTheme.typography.bodyMedium)
            if (description != null) {
                Text(category, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
            }
            // Nosozlik turi (FTB, masalan "qisqa tutashuv massaga") — bloklar xatolarida bo'ladi
            FailureType.nameRes(FailureType.of(dtc))?.let {
                Text(stringResource(R.string.light_ftb, stringResource(it)), style = MaterialTheme.typography.bodySmall)
            }
            dtc.status?.let {
                Text(
                    stringResource(R.string.dtc_status_byte, "%02X".format(it)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline,
                )
            }
            DtcLibrary.safety(dtc.baseCode)?.let { SafetyBanner(it.textRes, it.stop, Modifier.padding(top = 8.dp)) }
            if (showAdvice) {
                DtcAdvice.res(dtc.code)?.let {
                    Text(
                        stringResource(R.string.adv_title) + ": " + stringResource(it),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
        }
    }
}

/** Blok so'rovni rad etdi: rad etish kodi va uning ma'nosi. */
@Composable
fun rejectedText(nrc: Int): String =
    stringResource(R.string.module_rejected, "%02X — %s".format(nrc, stringResource(Nrc.res(nrc))))

@Composable
private fun KindChip(text: String, color: Color) {
    AssistChip(
        onClick = {},
        label = { Text(text) },
        colors = AssistChipDefaults.assistChipColors(labelColor = color),
    )
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier.padding(top = 8.dp, bottom = 4.dp),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.outline)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}
