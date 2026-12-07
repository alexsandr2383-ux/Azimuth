package ru.azimut.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Named palettes; stored as a string in settings so old configs keep the sage default. */
enum class ThemePalette(
    val id: String,
) {
    SAGE("sage"),
    SLATE("slate"),
    SAND("sand"),
    ;

    companion object {
        fun from(id: String): ThemePalette = entries.firstOrNull { it.id == id } ?: SAGE
    }
}

private val SageDark =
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

private val SageLight =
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
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = Color(0xFFF7F9F3),
        surfaceContainer = Color(0xFFF2F2F7),
        surfaceContainerHigh = Color.White,
        surfaceContainerHighest = Color(0xFFE2E7DA),
    )

private val SlateDark =
    darkColorScheme(
        primary = Color(0xFF8FB8C9),
        onPrimary = Color(0xFF081418),
        primaryContainer = Color(0xFF1E3440),
        onPrimaryContainer = Color(0xFFD6EAF4),
        secondary = Color(0xFFC7B48A),
        onSecondary = Color(0xFF1A150A),
        background = Color(0xFF0A0F12),
        onBackground = Color(0xFFE2EBF0),
        surface = Color(0xFF0F171C),
        onSurface = Color(0xFFE2EBF0),
        surfaceVariant = Color(0xFF26343C),
        onSurfaceVariant = Color(0xFFB8C7D0),
        error = Color(0xFFE0A39D),
        onError = Color(0xFF1A0B0A),
        outline = Color(0xFF6C8290),
        surfaceTint = Color.Transparent,
        surfaceContainer = Color(0xFF131D23),
        surfaceContainerLow = Color(0xFF0D1418),
        surfaceContainerLowest = Color(0xFF070A0C),
        surfaceContainerHigh = Color(0xFF1A262D),
        surfaceContainerHighest = Color(0xFF22313A),
    )

private val SlateLight =
    lightColorScheme(
        primary = Color(0xFF2F6076),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFD2E6F0),
        onPrimaryContainer = Color(0xFF0E2631),
        secondary = Color(0xFF75572C),
        background = Color(0xFFF2F6F8),
        onBackground = Color(0xFF172127),
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF172127),
        surfaceVariant = Color(0xFFDCE7ED),
        onSurfaceVariant = Color(0xFF3D4D56),
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = Color(0xFFF6F9FB),
        surfaceContainer = Color(0xFFF0F4F7),
        surfaceContainerHigh = Color.White,
        surfaceContainerHighest = Color(0xFFDCE7ED),
    )

private val SandDark =
    darkColorScheme(
        primary = Color(0xFFD2B27A),
        onPrimary = Color(0xFF1A1206),
        primaryContainer = Color(0xFF3A2D18),
        onPrimaryContainer = Color(0xFFF4E4C8),
        secondary = Color(0xFF9FC4AE),
        onSecondary = Color(0xFF0C1A12),
        background = Color(0xFF120F0A),
        onBackground = Color(0xFFF0E8DA),
        surface = Color(0xFF1A1610),
        onSurface = Color(0xFFF0E8DA),
        surfaceVariant = Color(0xFF3A3327),
        onSurfaceVariant = Color(0xFFD3C7B4),
        error = Color(0xFFE0A39D),
        onError = Color(0xFF1A0B0A),
        outline = Color(0xFF8A7C64),
        surfaceTint = Color.Transparent,
        surfaceContainer = Color(0xFF211C14),
        surfaceContainerLow = Color(0xFF16120C),
        surfaceContainerLowest = Color(0xFF0C0906),
        surfaceContainerHigh = Color(0xFF2A241A),
        surfaceContainerHighest = Color(0xFF342C20),
    )

private val SandLight =
    lightColorScheme(
        primary = Color(0xFF7A5A2E),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFF0E2C8),
        onPrimaryContainer = Color(0xFF2A1F0E),
        secondary = Color(0xFF3F6B55),
        background = Color(0xFFFAF6EE),
        onBackground = Color(0xFF221D14),
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF221D14),
        surfaceVariant = Color(0xFFE8E0D2),
        onSurfaceVariant = Color(0xFF4E4638),
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = Color(0xFFFCF9F3),
        surfaceContainer = Color(0xFFF7F2E9),
        surfaceContainerHigh = Color.White,
        surfaceContainerHighest = Color(0xFFE8E0D2),
    )

@Composable
fun AzimutTheme(
    darkTheme: Boolean = true,
    palette: String = "sage",
    content: @Composable () -> Unit,
) {
    val scheme =
        when (ThemePalette.from(palette)) {
            ThemePalette.SAGE -> if (darkTheme) SageDark else SageLight
            ThemePalette.SLATE -> if (darkTheme) SlateDark else SlateLight
            ThemePalette.SAND -> if (darkTheme) SandDark else SandLight
        }
    MaterialTheme(
        colorScheme = scheme,
        typography = Typography(),
        content = content,
    )
}
