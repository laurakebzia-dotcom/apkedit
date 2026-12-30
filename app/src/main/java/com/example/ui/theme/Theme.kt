package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ZeroFrameColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = OnCyan,
    primaryContainer = CyanContainer,
    onPrimaryContainer = ElectricCyan,
    secondary = SafetyAmber,
    onSecondary = OnAmber,
    secondaryContainer = AmberContainer,
    onSecondaryContainer = SafetyAmber,
    tertiary = SignalEmerald,
    onTertiary = StudioObsidian,
    tertiaryContainer = EmeraldContainer,
    onTertiaryContainer = SignalEmerald,
    background = StudioObsidian,
    onBackground = TextPrimary,
    surface = StudioGraphite,
    onSurface = TextPrimary,
    surfaceVariant = StudioSlate,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = StudioObsidian,
    surfaceContainerLow = StudioGraphite,
    surfaceContainer = StudioSlate,
    surfaceContainerHigh = StudioSurfaceHigh,
    surfaceContainerHighest = StudioBorder,
    outline = StudioBorder,
    outlineVariant = ColorBorderMuted,
    error = AlertCrimson,
    onError = StudioObsidian,
    errorContainer = CrimsonContainer,
    onErrorContainer = AlertCrimson
)

private val ColorBorderMuted get() = StudioBorder.copy(alpha = 0.55f)

val StudioShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp)
)

@Composable
fun ZeroFrameTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ZeroFrameColorScheme,
        typography = StudioTypography,
        shapes = StudioShapes,
        content = content
    )
}
