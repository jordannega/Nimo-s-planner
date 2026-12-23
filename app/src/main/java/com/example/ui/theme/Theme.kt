package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val CalculusDarkColorScheme = darkColorScheme(
    primary = AccentBlue,
    onPrimary = BgPrimary,
    primaryContainer = BgElevated,
    onPrimaryContainer = AccentBlue,
    secondary = AccentPurple,
    onSecondary = BgPrimary,
    secondaryContainer = BgCard,
    onSecondaryContainer = AccentPurple,
    tertiary = AccentGreen,
    onTertiary = BgPrimary,
    background = BgPrimary,
    onBackground = TextMain,
    surface = BgCard,
    onSurface = TextMain,
    surfaceVariant = BgElevated,
    onSurfaceVariant = TextMuted,
    surfaceContainerLowest = BgSecondary,
    surfaceContainerLow = BgPrimary,
    surfaceContainer = BgCard,
    surfaceContainerHigh = BgElevated,
    surfaceContainerHighest = BorderSlate,
    outline = BorderSlate,
    outlineVariant = BorderSubtle,
    error = AccentRed,
    onError = BgPrimary,
    errorContainer = BgElevated,
    onErrorContainer = AccentRed
)

val CalculusShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(22.dp)
)

@Composable
fun CalculusPlanTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = CalculusDarkColorScheme,
        typography = CalculusTypography,
        shapes = CalculusShapes,
        content = content
    )
}
