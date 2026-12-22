package io.github.alessiosiriano.scontrini.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * App theme (look B, chosen by the product owner for the 1.0): neutral greys, so that the colours on screen are those
 * of the categories. Follows the system light/dark setting, not the wallpaper.
 */
@Composable
fun ScontriniTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalStateColors provides if (darkTheme) DarkStateColors else LightStateColors) {
        MaterialTheme(colorScheme = if (darkTheme) DarkColors else LightColors, content = content)
    }
}

/** Colours with a meaning, which Material has no role for. Red stays for deleting and for errors. */
data class StateColors(
    val dark: Boolean,
    /** "Da controllare" and the warning on the space of photos. */
    val warning: Color,
    val onWarning: Color,
    /** A dot over an icon: seen without text, so stronger than [warning]. */
    val warningDot: Color,
    /** "La somma torna". */
    val success: Color,
    val onSuccess: Color,
)

val LocalStateColors = staticCompositionLocalOf<StateColors> { error("Wrap the content in ScontriniTheme") }

private val LightStateColors =
    StateColors(
        dark = false,
        warning = Color(0xFFFCE9C6),
        onWarning = Color(0xFF6B4300),
        warningDot = Color(0xFFD97706),
        success = Color(0xFFE2F2E1),
        onSuccess = Color(0xFF1F5E25),
    )

private val DarkStateColors =
    StateColors(
        dark = true,
        warning = Color(0xFF4A3407),
        onWarning = Color(0xFFFFDC9B),
        warningDot = Color(0xFFF5B041),
        success = Color(0xFF1D3B20),
        onSuccess = Color(0xFFBDEBBB),
    )

private val LightColors =
    lightColorScheme(
        primary = Color(0xFF18181B),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFE9E9EC),
        onPrimaryContainer = Color(0xFF18181B),
        inversePrimary = Color(0xFFE4E4E8),
        secondary = Color(0xFF5B5B64),
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFE9E9EC),
        onSecondaryContainer = Color(0xFF18181B),
        tertiary = Color(0xFF1F6B2C),
        onTertiary = Color.White,
        tertiaryContainer = Color(0xFFE2F2E1),
        onTertiaryContainer = Color(0xFF1F5E25),
        background = Color.White,
        onBackground = Color(0xFF18181B),
        surface = Color.White,
        onSurface = Color(0xFF18181B),
        surfaceVariant = Color(0xFFECECEF),
        onSurfaceVariant = Color(0xFF5B5B64),
        surfaceTint = Color(0xFF18181B),
        inverseSurface = Color(0xFF2E2E33),
        inverseOnSurface = Color(0xFFF4F4F6),
        error = Color(0xFFB3261E),
        onError = Color.White,
        errorContainer = Color(0xFFF9DEDC),
        onErrorContainer = Color(0xFF8C1D18),
        outline = Color(0xFF85858F),
        outlineVariant = Color(0xFFE4E4E8),
        surfaceBright = Color.White,
        surfaceDim = Color(0xFFDEDEE2),
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = Color(0xFFF8F8F9),
        surfaceContainer = Color(0xFFF5F5F6),
        surfaceContainerHigh = Color(0xFFF1F1F3),
        surfaceContainerHighest = Color(0xFFF5F5F6),
    )

private val DarkColors =
    darkColorScheme(
        primary = Color(0xFFF1F1F4),
        onPrimary = Color(0xFF18181B),
        primaryContainer = Color(0xFF303036),
        onPrimaryContainer = Color(0xFFF1F1F4),
        inversePrimary = Color(0xFF3A3A40),
        secondary = Color(0xFFA9A9B3),
        onSecondary = Color(0xFF18181B),
        secondaryContainer = Color(0xFF303036),
        onSecondaryContainer = Color(0xFFF1F1F4),
        tertiary = Color(0xFF8FD596),
        onTertiary = Color(0xFF07370F),
        tertiaryContainer = Color(0xFF1D3B20),
        onTertiaryContainer = Color(0xFFBDEBBB),
        background = Color(0xFF111113),
        onBackground = Color(0xFFEDEDF0),
        surface = Color(0xFF111113),
        onSurface = Color(0xFFEDEDF0),
        surfaceVariant = Color(0xFF2C2C32),
        onSurfaceVariant = Color(0xFFA9A9B3),
        surfaceTint = Color(0xFFF1F1F4),
        inverseSurface = Color(0xFFEDEDF0),
        inverseOnSurface = Color(0xFF2A2A2F),
        error = Color(0xFFF2B8B5),
        onError = Color(0xFF601410),
        errorContainer = Color(0xFF8C1D18),
        onErrorContainer = Color(0xFFF9DEDC),
        outline = Color(0xFF8A8A95),
        outlineVariant = Color(0xFF2F2F35),
        surfaceBright = Color(0xFF37373C),
        surfaceDim = Color(0xFF111113),
        surfaceContainerLowest = Color(0xFF0C0C0E),
        surfaceContainerLow = Color(0xFF17171A),
        surfaceContainer = Color(0xFF1D1D20),
        surfaceContainerHigh = Color(0xFF26262A),
        surfaceContainerHighest = Color(0xFF1D1D20),
    )
