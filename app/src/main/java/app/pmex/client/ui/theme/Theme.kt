package app.pmex.client.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val PmexLightColors = lightColorScheme(
    primary = PmexBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE4F0FF),
    onPrimaryContainer = Color(0xFF123D69),
    secondary = Color(0xFF526477),
    background = Color(0xFFF4F5F7),
    surface = Color.White,
    surfaceVariant = Color(0xFFEAEDF1),
    onSurface = Color(0xFF171A1F),
    onSurfaceVariant = Color(0xFF68717D),
    outline = Color(0xFFD8DDE4),
    error = Color(0xFFBA1A1A)
)

private val PmexDarkColors = darkColorScheme(
    primary = PmexDarkBlue,
    onPrimary = Color(0xFF06294D),
    primaryContainer = Color(0xFF1B3C60),
    onPrimaryContainer = Color(0xFFDCEBFF),
    secondary = Color(0xFFB7C7DA),
    background = Color(0xFF111318),
    surface = Color(0xFF191C22),
    surfaceVariant = Color(0xFF292E37),
    onSurface = Color(0xFFE9ECF2),
    onSurfaceVariant = Color(0xFFB4BBC6),
    outline = Color(0xFF3A414C),
    error = Color(0xFFFFB4AB)
)

@Composable
fun PMEXTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) PmexDarkColors else PmexLightColors,
        content = content
    )
}
