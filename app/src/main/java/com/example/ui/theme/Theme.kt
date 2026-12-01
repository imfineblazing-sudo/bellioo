package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

val LocalBellioPalette = staticCompositionLocalOf { OrangePalette }

@Composable
fun BellioTheme(
    themeId: String = "orange",
    content: @Composable () -> Unit
) {
    val palette = if (themeId == "forest") ForestPalette else OrangePalette

    val colorScheme = darkColorScheme(
        primary = palette.accent,
        onPrimary = Color(0xFF0D0C0B),
        primaryContainer = palette.accent.copy(alpha = 0.22f),
        onPrimaryContainer = palette.amber,
        secondary = palette.amber,
        onSecondary = palette.bg,
        secondaryContainer = palette.panel,
        onSecondaryContainer = palette.peach,
        tertiary = palette.peach,
        background = palette.bg,
        onBackground = Color.White,
        surface = palette.panel,
        onSurface = Color.White,
        surfaceVariant = palette.cardStart,
        onSurfaceVariant = palette.muted,
        outline = Color.White.copy(alpha = 0.14f),
        error = DangerColor,
        onError = Color.Black
    )

    CompositionLocalProvider(LocalBellioPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = BellioTypography,
            content = content
        )
    }
}
