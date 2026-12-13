package com.prathyushin.musicgallery.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

object LiquidColors {
    val Background = Color(0xFF09090B)
    val Surface = Color(0xFF121217)
    val SurfaceElevated = Color(0xFF1A1A22)
    val DialogSurface = Color(0xFF16161E)
    val GlassFill = Color(0x16FFFFFF)
    val GlassDarkFill = Color(0xE014141B)
    val GlassHighlightTop = Color(0x26FFFFFF)
    val GlassHighlightBottom = Color(0x0AFFFFFF)
    val TextPrimary = Color(0xFFF5F5F7)
    val TextSecondary = Color(0xFFA1A1AA)
    val TextMuted = Color(0xFF71717A)
    val Accent = Color(0xFFFA2D48)
    val CrimsonGlow = Color(0xFFFA2D48)
    val AuraViolet = Color(0xFFA855F7)

    /** Returns high-contrast foreground color (black or white) for any dynamic accent fill. */
    fun contentOnAccent(accent: Color): Color {
        return if (accent.luminance() > 0.42f) Color(0xFF09090B) else Color(0xFFF9FAFB)
    }
}

private val MusicGalleryDarkColors = darkColorScheme(
    primary = LiquidColors.Accent,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF2B1218),
    onPrimaryContainer = Color(0xFFFFD9DE),
    secondary = LiquidColors.AuraViolet,
    onSecondary = Color.White,
    background = LiquidColors.Background,
    onBackground = LiquidColors.TextPrimary,
    surface = LiquidColors.Surface,
    onSurface = LiquidColors.TextPrimary,
    surfaceVariant = LiquidColors.SurfaceElevated,
    onSurfaceVariant = LiquidColors.TextSecondary,
    surfaceContainerLow = Color(0xFF111116),
    surfaceContainer = Color(0xFF14141B),
    surfaceContainerHigh = LiquidColors.DialogSurface,
    surfaceContainerHighest = Color(0xFF1E1E28),
    outline = Color(0x29FFFFFF),
    outlineVariant = Color(0x14FFFFFF)
)

@Composable
fun MusicGalleryTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MusicGalleryDarkColors,
        content = content
    )
}
