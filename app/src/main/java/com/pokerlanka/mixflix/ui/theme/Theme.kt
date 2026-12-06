package com.pokerlanka.mixflix.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val MoviepireRed = Color(0xFFE50914)
val DarkBackground = Color(0xFF0B0B0F)
val DarkSurface = Color(0xFF16161E)
val DarkSurfaceVariant = Color(0xFF22222E)

private val DarkColors = darkColorScheme(
    primary = MoviepireRed,
    onPrimary = Color.White,
    secondary = Color(0xFFB81D24),
    background = DarkBackground,
    onBackground = Color.White,
    surface = DarkSurface,
    onSurface = Color.White,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = Color(0xFFB3B3C0)
)

@Composable
fun MoviepireTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColors,
        content = content
    )
}
