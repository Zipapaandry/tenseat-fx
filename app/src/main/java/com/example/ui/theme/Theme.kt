package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val TenSeatDarkColorScheme = darkColorScheme(
    primary = SignalEmerald,
    onPrimary = ObsidianBg,
    primaryContainer = SignalEmeraldDim,
    onPrimaryContainer = SignalEmeraldBright,
    secondary = DeskCyan,
    onSecondary = ObsidianBg,
    secondaryContainer = DeskCyanDim,
    onSecondaryContainer = DeskCyan,
    tertiary = TapeAmber,
    onTertiary = ObsidianBg,
    tertiaryContainer = TapeAmberDim,
    onTertiaryContainer = TapeAmber,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = SlateSurface,
    onSurface = TextPrimary,
    surfaceVariant = SlateSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = SlateSurface,
    surfaceContainer = SlateSurfaceElevated,
    surfaceContainerHigh = SlateSurfaceHigh,
    surfaceContainerHighest = DeskBorder,
    outline = DeskBorder,
    outlineVariant = DeskBorderSubtle,
    error = KillCrimson,
    onError = TextPrimary,
    errorContainer = KillCrimsonDim,
    onErrorContainer = KillCrimsonBright
)

val TenSeatShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun TenSeatTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = TenSeatDarkColorScheme,
        typography = TenSeatTypography,
        shapes = TenSeatShapes,
        content = content
    )
}
