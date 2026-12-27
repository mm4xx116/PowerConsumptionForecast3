package ua.kpi.powerforecast.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColors = darkColorScheme(
    primary = Blue80,
    secondary = BlueGrey80,
    tertiary = Amber80
)

private val LightColors = lightColorScheme(
    primary = Blue40,
    secondary = BlueGrey40,
    tertiary = Amber40,
    primaryContainer = Color(0xFFD6E4FA),
    onPrimaryContainer = Color(0xFF0B2E5C),
    secondaryContainer = Color(0xFFDDE6EE),
    background = Color(0xFFF8FAFD),
    surface = Color(0xFFF8FAFD),
    surfaceVariant = Color(0xFFDFE6EE),
    onSurfaceVariant = Color(0xFF44505C),
    surfaceContainer = Color(0xFFEEF2F7),
    surfaceContainerHighest = Color(0xFFE8EDF4)
)

/** Тема застосунку: кольорова схема перемикається разом із темою системи. */
@Composable
fun PowerForecastTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content
    )
}
