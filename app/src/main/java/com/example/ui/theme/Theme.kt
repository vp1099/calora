package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ColorSurfaceLow = androidx.compose.ui.graphics.Color(0xFFFAF9F5)

private val LightColorScheme = lightColorScheme(
    primary = ForestDeep,
    onPrimary = SurfaceWhite,
    primaryContainer = ForestTint,
    onPrimaryContainer = ForestDeep,
    secondary = CoralEnergy,
    onSecondary = SurfaceWhite,
    secondaryContainer = CoralSoft,
    onSecondaryContainer = CoralDeep,
    tertiary = AmberBurn,
    onTertiary = SurfaceWhite,
    tertiaryContainer = AmberSoft,
    onTertiaryContainer = InkCharcoal,
    background = AlabasterBg,
    onBackground = InkCharcoal,
    surface = SurfaceWhite,
    onSurface = InkCharcoal,
    surfaceVariant = SurfaceSubtle,
    onSurfaceVariant = InkMuted,
    surfaceContainerLowest = SurfaceWhite,
    surfaceContainerLow = ColorSurfaceLow,
    surfaceContainer = SurfaceSubtle,
    surfaceContainerHigh = SurfaceRaised,
    surfaceContainerHighest = ForestTint,
    outline = InkOutline,
    outlineVariant = InkOutlineVariant,
    error = StatusError,
    errorContainer = StatusErrorContainer,
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkForestPrimary,
    onPrimary = DarkOnForest,
    primaryContainer = ForestDarkContainer,
    onPrimaryContainer = DarkInk,
    secondary = DarkCoralSecondary,
    onSecondary = DarkCoralContainer,
    secondaryContainer = DarkCoralContainer,
    onSecondaryContainer = DarkInk,
    tertiary = AmberBurn,
    onTertiary = DarkBg,
    background = DarkBg,
    onBackground = DarkInk,
    surface = DarkSurface,
    onSurface = DarkInk,
    surfaceVariant = DarkSurfaceHigh,
    onSurfaceVariant = DarkInkMuted,
    surfaceContainerLowest = DarkBg,
    surfaceContainerLow = DarkSurface,
    surfaceContainer = DarkSurfaceHigh,
    surfaceContainerHigh = DarkSurfaceHighest,
    surfaceContainerHighest = ForestDarkContainer,
    outline = DarkOutline,
    outlineVariant = DarkSurfaceHighest,
    error = StatusErrorContainer,
    errorContainer = StatusError,
)

val CaloraShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun CaloraTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = CaloraTypography,
        shapes = CaloraShapes,
        content = content,
    )
}
