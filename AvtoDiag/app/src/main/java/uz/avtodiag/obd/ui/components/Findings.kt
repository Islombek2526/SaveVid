package uz.avtodiag.obd.ui.components

import android.content.Context
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import uz.avtodiag.obd.obd.Finding
import uz.avtodiag.obd.obd.ResArg
import uz.avtodiag.obd.obd.Severity
import uz.avtodiag.obd.ui.theme.OkColor
import uz.avtodiag.obd.ui.theme.WarningColor

/** Xulosa matni: argumentlar ichidagi [ResArg] tanlangan tilga tarjima qilinadi. */
fun Context.findingText(f: Finding): String =
    getString(f.textRes, *f.args.map { if (it is ResArg) getString(it.id) else it }.toTypedArray())

@Composable
fun FindingRow(f: Finding) {
    val (icon, color) = when (f.severity) {
        Severity.OK -> Icons.Default.CheckCircle to OkColor
        Severity.INFO -> Icons.Default.Info to MaterialTheme.colorScheme.primary
        Severity.WARNING -> Icons.Default.Warning to WarningColor
        Severity.HIGH -> Icons.Default.Error to MaterialTheme.colorScheme.error
    }
    Row(verticalAlignment = Alignment.Top) {
        Icon(icon, null, tint = color, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Text(LocalContext.current.findingText(f), style = MaterialTheme.typography.bodyMedium)
    }
}
