package com.prathyushin.musicgallery.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object LiquidColors {
    val Background = Color(0xFF09090B)
    val Surface = Color(0xFF121216)
    val GlassFill = Color(0x1FFFFFFF)
    val GlassDarkFill = Color(0xCC111116)
    val GlassHighlightTop = Color(0x4DFFFFFF)
    val GlassHighlightBottom = Color(0x12FFFFFF)
    val TextPrimary = Color(0xFFF7F7FA)
    val TextSecondary = Color(0xFFA0A0AD)
    val Accent = Color(0xFFD7FF35)
    val CrimsonGlow = Color(0xFFDF3B4B)
    val AuraViolet = Color(0xFFB44CFF)
}

private val MusicGalleryDarkColors = darkColorScheme(
    primary = LiquidColors.Accent,
    onPrimary = LiquidColors.Background,
    secondary = LiquidColors.AuraViolet,
    onSecondary = Color.White,
    background = LiquidColors.Background,
    onBackground = LiquidColors.TextPrimary,
    surface = LiquidColors.Surface,
    onSurface = LiquidColors.TextPrimary,
    surfaceVariant = Color(0xFF1A1A22),
    onSurfaceVariant = LiquidColors.TextSecondary,
    outline = Color(0x33FFFFFF)
)

@Composable
fun MusicGalleryTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MusicGalleryDarkColors,
        content = content
    )
}
