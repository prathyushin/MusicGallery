package com.prathyushin.musicgallery.ui.glassplayer

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.prathyushin.musicgallery.ui.LiquidColors
import com.prathyushin.musicgallery.ui.components.ArtworkPalette

/**
 * Design tokens and motion specs for Music Gallery's `Glass_player` design style.
 * Pure OLED dark canvas / crisp daylight canvas, concentric radii, hairline borders,
 * and damped spring physics calibrated for tactile glass controls.
 */
object GlassPlayerTokens {
    // Core Surfaces
    val DarkBackground = Color(0xFF000000)
    val DarkSurface = Color(0xFF0D0D0F)
    val DarkSurfaceVariant = Color(0xFF1C1C1E)
    val DarkOnSurfaceVariant = Color(0xFF8E8E93)
    val DarkOutline = Color(0xFF2C2C2E)

    val LightBackground = Color(0xFFFFFFFF)
    val LightSurface = Color(0xFFF7F7F9)
    val LightSurfaceVariant = Color(0xFFF2F2F7)
    val LightOnSurfaceVariant = Color(0xFF6E6E73)
    val LightOutline = Color(0xFFE5E5EA)

    val SignatureAccent = Color(0xFFFA2D48)

    // Geometry & Spacing
    val PageGutter = 20.dp
    val NavBarGutter = 19.dp
    val PillInset = 4.dp
    val TabVerticalPadding = 6.5.dp
    val MiniPlayerHeight = 56.dp
    val MiniPlayerHorizontalPadding = 12.dp
    val MiniPlayerVerticalPadding = 8.dp
    val MiniPlayerArtSize = 40.dp
    val ThumbnailRadius = 8.dp
    val SpeedDialTileRadius = 10.dp
    val SpeedDialTileGap = 8.dp
    val SpeedDialTileMax = 132.dp
    val TopPickCardRadius = 18.dp
    val PlayerArtworkRadius = 16.dp
    val ThinSliderIdleHeight = 7.dp
    val ThinSliderActiveHeight = 12.dp

    // Motion
    fun pillTravelSpring() = spring<Float>(
        dampingRatio = 0.72f,
        stiffness = 380f
    )

    fun artworkScaleSpring() = spring<Float>(
        dampingRatio = 0.76f,
        stiffness = Spring.StiffnessMediumLow
    )

    fun backgroundColor(): Color = if (LiquidColors.isLightMode) LightBackground else DarkBackground
    fun surfaceColor(): Color = if (LiquidColors.isLightMode) LightSurface else DarkSurface
    fun surfaceVariantColor(): Color = if (LiquidColors.isLightMode) LightSurfaceVariant else DarkSurfaceVariant
    fun secondaryTextColor(): Color = if (LiquidColors.isLightMode) LightOnSurfaceVariant else DarkOnSurfaceVariant
    fun outlineColor(): Color = if (LiquidColors.isLightMode) LightOutline else DarkOutline

    /**
     * Derives four rich, balanced mesh gradient blobs from the track's [ArtworkPalette]
     * so the full-screen player backdrop remains luminous without washing out white controls.
     */
    fun meshColorsFor(palette: ArtworkPalette): List<Color> {
        val c0 = lerp(palette.primaryGlow, Color(0xFF1A1038), 0.22f)
        val c1 = lerp(palette.accent, Color(0xFF0E1B2B), 0.18f)
        val c2 = lerp(palette.secondaryGlow, Color(0xFF101824), 0.25f)
        val c3 = lerp(palette.primaryGlow, palette.accent, 0.55f).copy(alpha = 0.88f)
        return listOf(c0, c1, c2, c3)
    }
}
