package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

enum class JarvisThemeVariant(
    val id: String,
    val displayName: String,
    val subtitle: String
) {
    STARK_BLUE("stark_blue", "Stark Blue", "Electric cyan & sapphire telemetry"),
    MARK_85("mark_85", "Mark 85 Gold-Red", "Arc gold & titanium crimson armor"),
    STEALTH_BLACK("stealth_black", "Stealth Black", "Low-glare obsidian & tactical emerald");

    companion object {
        fun fromId(id: String): JarvisThemeVariant =
            entries.firstOrNull { it.id == id } ?: STARK_BLUE
    }
}

data class JarvisHudPalette(
    val voidBg: Color,
    val abyssBg: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val surfaceHighlight: Color,
    val accentPrimary: Color,
    val accentSecondary: Color,
    val accentTertiary: Color,
    val border: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color
)

val StarkBluePalette = JarvisHudPalette(
    voidBg = HudVoid,
    abyssBg = HudAbyss,
    surface = HudSurface,
    surfaceElevated = HudSurfaceElevated,
    surfaceHighlight = HudSurfaceHighlight,
    accentPrimary = HudCyan,
    accentSecondary = HudBlue,
    accentTertiary = HudTeal,
    border = HudBorder,
    textPrimary = HudTextPrimary,
    textSecondary = HudTextSecondary,
    textMuted = HudTextMuted
)

val Mark85Palette = JarvisHudPalette(
    voidBg = Mark85Void,
    abyssBg = Mark85Abyss,
    surface = Mark85Surface,
    surfaceElevated = Mark85SurfaceElevated,
    surfaceHighlight = Mark85SurfaceHighlight,
    accentPrimary = Mark85Gold,
    accentSecondary = Mark85Crimson,
    accentTertiary = HudAmber,
    border = Mark85Border,
    textPrimary = Color(0xFFFFF3E0),
    textSecondary = Color(0xFFD7B2A8),
    textMuted = Color(0xFF946B64)
)

val StealthBlackPalette = JarvisHudPalette(
    voidBg = StealthVoid,
    abyssBg = StealthAbyss,
    surface = StealthSurface,
    surfaceElevated = StealthSurfaceElevated,
    surfaceHighlight = StealthSurfaceHighlight,
    accentPrimary = StealthEmerald,
    accentSecondary = StealthSlate,
    accentTertiary = HudAzure,
    border = StealthBorder,
    textPrimary = Color(0xFFE6EDF3),
    textSecondary = Color(0xFF9BA6B2),
    textMuted = Color(0xFF65707C)
)

val LocalJarvisPalette = staticCompositionLocalOf { StarkBluePalette }

private fun buildColorScheme(p: JarvisHudPalette) = darkColorScheme(
    primary = p.accentPrimary,
    onPrimary = p.voidBg,
    primaryContainer = p.surfaceElevated,
    onPrimaryContainer = p.accentPrimary,
    secondary = p.accentSecondary,
    onSecondary = p.textPrimary,
    secondaryContainer = p.surfaceHighlight,
    onSecondaryContainer = p.accentPrimary,
    tertiary = p.accentTertiary,
    onTertiary = p.voidBg,
    background = p.voidBg,
    onBackground = p.textPrimary,
    surface = p.abyssBg,
    onSurface = p.textPrimary,
    surfaceVariant = p.surface,
    onSurfaceVariant = p.textSecondary,
    surfaceContainerLowest = p.voidBg,
    surfaceContainerLow = p.abyssBg,
    surfaceContainer = p.surface,
    surfaceContainerHigh = p.surfaceElevated,
    surfaceContainerHighest = p.surfaceHighlight,
    outline = p.border,
    outlineVariant = p.border.copy(alpha = 0.55f),
    error = HudRed,
    onError = p.voidBg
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
    variant: JarvisThemeVariant = JarvisThemeVariant.STARK_BLUE,
    content: @Composable () -> Unit
) {
    val palette = when (variant) {
        JarvisThemeVariant.STARK_BLUE -> StarkBluePalette
        JarvisThemeVariant.MARK_85 -> Mark85Palette
        JarvisThemeVariant.STEALTH_BLACK -> StealthBlackPalette
    }
    CompositionLocalProvider(LocalJarvisPalette provides palette) {
        MaterialTheme(
            colorScheme = buildColorScheme(palette),
            typography = JarvisTypography,
            shapes = JarvisShapes,
            content = content
        )
    }
}
