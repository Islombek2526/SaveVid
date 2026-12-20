package uz.ustahisob.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Brand = Color(0xFFE8590C)       // g'isht-to'q sariq
val BrandDark = Color(0xFFFF8A4C)
val Slate = Color(0xFF263238)

private val Light = lightColorScheme(
    primary = Brand, onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE3D3), onPrimaryContainer = Color(0xFF3B1300),
    secondary = Color(0xFF455A64), onSecondary = Color.White,
    secondaryContainer = Color(0xFFDCE6EA), onSecondaryContainer = Slate,
    tertiaryContainer = Color(0xFFFFF4CC), onTertiaryContainer = Color(0xFF4A3B00),
    background = Color(0xFFF7F5F3), surface = Color.White,
    surfaceVariant = Color(0xFFF0ECE8),
)

private val Dark = darkColorScheme(
    primary = BrandDark, onPrimary = Color(0xFF3B1300),
    primaryContainer = Color(0xFF6B2A05), onPrimaryContainer = Color(0xFFFFDBC8),
    secondary = Color(0xFFB0BEC5),
    tertiaryContainer = Color(0xFF4A3B00), onTertiaryContainer = Color(0xFFFFF4CC),
)

@Composable
fun UstaHisobTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}
