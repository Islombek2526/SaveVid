package uz.avtodiag.obd.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import uz.avtodiag.obd.R
import uz.avtodiag.obd.modules.VehicleProfile
import uz.avtodiag.obd.modules.VehicleProfiles

/** Model tanlash ro'yxati — faqat Sozlamalarda va "Bu qaysi mashina?" oynasida ishlatiladi. */
@Composable
fun ProfilePicker(selectedId: String, onSelect: (String) -> Unit, modifier: Modifier = Modifier) {
    var expanded by remember { mutableStateOf(false) }
    val selected = VehicleProfiles.byId(selectedId)
    Box(modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = "${selected.name} (${selected.years})",
            onValueChange = {},
            readOnly = true,
            label = { Text(stringResource(R.string.label_vehicle)) },
            trailingIcon = { Icon(Icons.Default.ArrowDropDown, null) },
            modifier = Modifier.fillMaxWidth(),
        )
        // Matn maydoni ustidagi shaffof qatlam — bosilganda menyu ochiladi
        Box(Modifier.matchParentSize().clickable { expanded = true })
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            VehicleProfiles.ALL.forEach { p ->
                DropdownMenuItem(
                    text = { Text("${p.name} (${p.years})") },
                    onClick = { onSelect(p.id); expanded = false },
                )
            }
        }
    }
}

/** Ekranlarda: tanlangan model (o'zgartirish — Sozlamalarda, bir marta). */
@Composable
fun ModelInfoRow(profile: VehicleProfile, onChange: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Default.DirectionsCar, null, tint = MaterialTheme.colorScheme.primary)
        Text(
            stringResource(R.string.model_line, "${profile.name} (${profile.years})"),
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
        )
        TextButton(onClick = onChange) { Text(stringResource(R.string.model_change)) }
    }
}
