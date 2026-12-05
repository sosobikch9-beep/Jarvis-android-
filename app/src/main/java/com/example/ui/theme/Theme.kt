package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val JarvisColorScheme = darkColorScheme(
    primary = HudCyan,
    onPrimary = HudVoid,
    primaryContainer = HudSurfaceElevated,
    onPrimaryContainer = HudCyan,
    secondary = HudBlue,
    onSecondary = HudTextPrimary,
    secondaryContainer = HudSurfaceHighlight,
    onSecondaryContainer = HudAzure,
    tertiary = HudTeal,
    onTertiary = HudVoid,
    background = HudVoid,
    onBackground = HudTextPrimary,
    surface = HudAbyss,
    onSurface = HudTextPrimary,
    surfaceVariant = HudSurface,
    onSurfaceVariant = HudTextSecondary,
    surfaceContainerLowest = HudVoid,
    surfaceContainerLow = HudAbyss,
    surfaceContainer = HudSurface,
    surfaceContainerHigh = HudSurfaceElevated,
    surfaceContainerHighest = HudSurfaceHighlight,
    outline = HudBorder,
    outlineVariant = HudBorder.copy(alpha = 0.55f),
    error = HudRed,
    onError = HudVoid
)

val JarvisShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun JarvisTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = JarvisColorScheme,
        typography = JarvisTypography,
        shapes = JarvisShapes,
        content = content
    )
}
