@file:Suppress("MagicNumber")

package dev.mnote.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFF3D5A50),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFC1D8CE),
    onPrimaryContainer = Color(0xFF10231C),
    secondary = Color(0xFF6B5E3E),
    background = Color(0xFFF8F5EF),
    onBackground = Color(0xFF1C1B18),
    surface = Color(0xFFFFFBF4),
    onSurface = Color(0xFF1C1B18),
    surfaceVariant = Color(0xFFE5E0D6),
    onSurfaceVariant = Color(0xFF48463F),
    error = Color(0xFFBA1A1A)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFA5CDBD),
    onPrimary = Color(0xFF0B372B),
    primaryContainer = Color(0xFF254E42),
    onPrimaryContainer = Color(0xFFC1ECD9),
    secondary = Color(0xFFD7C59C),
    background = Color(0xFF14130F),
    onBackground = Color(0xFFE8E2D8),
    surface = Color(0xFF1B1A16),
    onSurface = Color(0xFFE8E2D8),
    surfaceVariant = Color(0xFF48463F),
    onSurfaceVariant = Color(0xFFCAC5BA),
    error = Color(0xFFFFB4AB)
)

@Composable
fun MnoteTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        content = content
    )
}
