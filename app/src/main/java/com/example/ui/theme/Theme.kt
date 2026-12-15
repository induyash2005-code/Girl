package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val AetherOledColorScheme = darkColorScheme(
    primary = CrimsonRed,
    onPrimary = TextPrimary,
    primaryContainer = CrimsonDeep,
    onPrimaryContainer = TextPrimary,
    secondary = GoldAccent,
    onSecondary = OledBlack,
    secondaryContainer = GoldAmber,
    onSecondaryContainer = OledBlack,
    tertiary = ActiveEmerald,
    background = OledBlack,
    onBackground = TextPrimary,
    surface = SurfaceObsidian,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceCard,
    onSurfaceVariant = TextSecondary,
    outline = BorderSubtle,
    error = CrimsonRed,
    onError = TextPrimary
)

@Composable
fun AetherVoxTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = AetherOledColorScheme,
        typography = AetherTypography,
        content = content
    )
}
