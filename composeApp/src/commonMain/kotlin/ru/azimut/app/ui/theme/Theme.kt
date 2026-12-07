package ru.azimut.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColors =
    darkColorScheme(
        primary = Color(0xFF8FBFA6),
        onPrimary = Color(0xFF0B1510),
        primaryContainer = Color(0xFF223A30),
        onPrimaryContainer = Color(0xFFD8EEE1),
        secondary = Color(0xFFD3B98A),
        onSecondary = Color(0xFF1B150A),
        background = Color(0xFF0B100E),
        onBackground = Color(0xFFE4EDE7),
        surface = Color(0xFF101815),
        onSurface = Color(0xFFE4EDE7),
        surfaceVariant = Color(0xFF2A3731),
        onSurfaceVariant = Color(0xFFB7C7BE),
        error = Color(0xFFE0A39D),
        onError = Color(0xFF1A0B0A),
        outline = Color(0xFF6C7F75),
        surfaceTint = Color.Transparent,
        surfaceContainer = Color(0xFF141D19),
        surfaceContainerLow = Color(0xFF0E1512),
        surfaceContainerLowest = Color(0xFF080C0A),
        surfaceContainerHigh = Color(0xFF1B2520),
        surfaceContainerHighest = Color(0xFF22302A),
    )

private val LightColors =
    lightColorScheme(
        primary = Color(0xFF2E6B52),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFCFE8DA),
        onPrimaryContainer = Color(0xFF10251B),
        secondary = Color(0xFF74552B),
        background = Color(0xFFF3F7F4),
        onBackground = Color(0xFF18211C),
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF18211C),
        surfaceVariant = Color(0xFFDDE8E0),
        onSurfaceVariant = Color(0xFF3F4E45),
        // Grouped map sheets: the sheet is the light grey page, cards are white — exactly
        // the Guru palette the map menus used to hardcode, but now dark-theme aware.
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = Color(0xFFF7F9F3),
        surfaceContainer = Color(0xFFF2F2F7),
        surfaceContainerHigh = Color.White,
        surfaceContainerHighest = Color(0xFFE2E7DA),
    )

@Composable
fun AzimutTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = Typography(),
        content = content,
    )
}
