package app.pmex.client.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val PmexLightColors = lightColorScheme(
    primary = PmexPurple,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCEBFF),
    onPrimaryContainer = Color(0xFF052C59),
    secondary = Color(0xFF50627A),
    background = Color(0xFFF0F1F4),
    surface = Color.White,
    surfaceVariant = Color(0xFFE6E8ED),
    onSurface = Color(0xFF17191D),
    onSurfaceVariant = Color(0xFF656B75),
    error = Color(0xFFBA1A1A)
)

private val PmexDarkColors = darkColorScheme(
    primary = PmexDarkPurple,
    onPrimary = Color(0xFF06294D),
    primaryContainer = Color(0xFF173B66),
    onPrimaryContainer = Color(0xFFDCEBFF),
    secondary = Color(0xFFB7C7DA),
    background = Color(0xFF111318),
    surface = Color(0xFF1B1E24),
    surfaceVariant = Color(0xFF292E37),
    onSurface = Color(0xFFE6E8EE),
    onSurfaceVariant = Color(0xFFB8BEC9),
    error = Color(0xFFFFB4AB)
)

@Composable
fun PMEXTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) PmexDarkColors else PmexLightColors,
        content = content
    )
}
