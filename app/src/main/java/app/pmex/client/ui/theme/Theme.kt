package app.pmex.client.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val PmexDarkColors = darkColorScheme(
    primary = PmexDarkPurple,
    onPrimary = Color(0xFF27134D),
    primaryContainer = Color(0xFF4B3476),
    onPrimaryContainer = Color(0xFFEADDFF),
    secondary = Color(0xFFCBC2DB),
    background = Color(0xFF111016),
    surface = Color(0xFF19171F),
    surfaceVariant = Color(0xFF292631),
    onSurface = Color(0xFFE8E1EA),
    onSurfaceVariant = Color(0xFFCAC3D1),
    error = Color(0xFFFFB4AB)
)

@Composable
fun PMEXTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = PmexDarkColors,
        content = content
    )
}
