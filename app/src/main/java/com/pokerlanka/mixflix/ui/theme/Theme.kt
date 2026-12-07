package com.pokerlanka.mixflix.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** The brand red. It reads well on both the light and the dark background. */
val MoviepireRed = Color(0xFFE50914)

/**
 * Colours that change with the light or dark theme. Screens read them through the
 * names below ([AppBackground], [TextPrimary] and so on), never as fixed colours, so a
 * screen follows the theme the viewer chose. Text on a poster or a red button stays white.
 */
@Immutable
data class AppColors(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceVariant: Color,
    /** Titles and body text. */
    val textPrimary: Color,
    /** Descriptions, overviews and labels under a title. */
    val textSecondary: Color,
    /** Hints, captions and icons that must not stand out. */
    val textMuted: Color,
    /** Lines round chips, boxes and outlined buttons. */
    val border: Color,
    /** Star ratings and the pairing code. */
    val gold: Color,
    val success: Color,
    /** The paired TV and casting. */
    val info: Color,
    /** The warning strip on Home when some rows did not load. */
    val warningContainer: Color,
    val onWarningContainer: Color
)

private val DarkAppColors = AppColors(
    isDark = true,
    background = Color(0xFF0B0B0F),
    surface = Color(0xFF16161E),
    surfaceVariant = Color(0xFF22222E),
    textPrimary = Color.White,
    textSecondary = Color(0xFFD0D0DC),
    textMuted = Color(0xFF9A9AA8),
    border = Color(0xFF3A3A46),
    gold = Color(0xFFFFD54F),
    success = Color(0xFF4CAF50),
    info = Color(0xFF58A6FF),
    warningContainer = Color(0xFF2A1E1E),
    onWarningContainer = Color(0xFFE0C0C0)
)

private val LightAppColors = AppColors(
    isDark = false,
    background = Color(0xFFF5F5F7),
    surface = Color.White,
    surfaceVariant = Color(0xFFE9E9EE),
    textPrimary = Color(0xFF141418),
    textSecondary = Color(0xFF3C3C46),
    textMuted = Color(0xFF6B6B78),
    border = Color(0xFFCFCFD8),
    gold = Color(0xFFB26A00),
    success = Color(0xFF2E7D32),
    info = Color(0xFF1F6FEB),
    warningContainer = Color(0xFFFDECEC),
    onWarningContainer = Color(0xFF7A1E1E)
)

private val LocalAppColors = staticCompositionLocalOf { DarkAppColors }

val AppBackground: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.background
val AppSurface: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.surface
val AppSurfaceVariant: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.surfaceVariant
val TextPrimary: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.textPrimary
val TextSecondary: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.textSecondary
val TextMuted: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.textMuted
val AppBorder: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.border
val AppGold: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.gold
val AppSuccess: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.success
val AppInfo: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.info
val AppWarningContainer: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.warningContainer
val OnAppWarningContainer: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.onWarningContainer
val IsAppThemeDark: Boolean @Composable @ReadOnlyComposable get() = LocalAppColors.current.isDark

private val DarkColors = darkColorScheme(
    primary = MoviepireRed,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF4A0A0E),
    onPrimaryContainer = Color(0xFFFFDAD7),
    secondary = Color(0xFFB81D24),
    background = DarkAppColors.background,
    onBackground = DarkAppColors.textPrimary,
    surface = DarkAppColors.surface,
    onSurface = DarkAppColors.textPrimary,
    surfaceVariant = DarkAppColors.surfaceVariant,
    onSurfaceVariant = Color(0xFFB3B3C0),
    surfaceContainerLow = DarkAppColors.surface,
    surfaceContainer = DarkAppColors.surface,
    surfaceContainerHigh = DarkAppColors.surfaceVariant,
    outline = DarkAppColors.border
)

private val LightColors = lightColorScheme(
    primary = MoviepireRed,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDAD7),
    onPrimaryContainer = Color(0xFF410003),
    secondary = Color(0xFFB81D24),
    background = LightAppColors.background,
    onBackground = LightAppColors.textPrimary,
    surface = LightAppColors.surface,
    onSurface = LightAppColors.textPrimary,
    surfaceVariant = LightAppColors.surfaceVariant,
    onSurfaceVariant = Color(0xFF4A4A55),
    surfaceContainerLow = LightAppColors.surface,
    surfaceContainer = LightAppColors.surface,
    surfaceContainerHigh = LightAppColors.surfaceVariant,
    outline = LightAppColors.border
)

@Composable
fun MoviepireTheme(darkTheme: Boolean = true, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalAppColors provides if (darkTheme) DarkAppColors else LightAppColors) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            content = content
        )
    }
}
