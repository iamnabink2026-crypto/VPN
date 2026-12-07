package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val AegisDarkColorScheme = darkColorScheme(
    primary = TacticalEmerald,
    onPrimary = OnEmerald,
    primaryContainer = TacticalEmeraldDim,
    onPrimaryContainer = TacticalEmerald,
    secondary = SignalCyan,
    onSecondary = OnCyan,
    secondaryContainer = SignalCyanDim,
    onSecondaryContainer = SignalCyan,
    tertiary = RadarAmber,
    onTertiary = OnAmber,
    tertiaryContainer = RadarAmberDim,
    onTertiaryContainer = RadarAmber,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = SlateSurface,
    onSurface = TextPrimary,
    surfaceVariant = SlateElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = SlateSurface,
    surfaceContainer = SlateElevated,
    surfaceContainerHigh = SlateHigh,
    surfaceContainerHighest = SlateHigh,
    outline = TacticalBorder,
    outlineVariant = TacticalBorderStrong,
    error = CrimsonAlert,
    onError = OnCrimson,
    errorContainer = CrimsonDim,
    onErrorContainer = CrimsonAlert
)

private val AegisShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun AegisTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = AegisDarkColorScheme,
        typography = AegisTypography,
        shapes = AegisShapes,
        content = content
    )
}
