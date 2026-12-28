package com.prathyushin.musicgallery.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.model.TrackSource
import com.prathyushin.musicgallery.ui.LiquidColors
import com.prathyushin.musicgallery.ui.components.ArtworkPalette
import kotlin.math.abs

/**
 * Nero-inspired soft adaptive color & surface tokens for the "Music User Interface" style.
 * Keeps background coloring calm and desaturated from [ArtworkPalette] while reserving
 * Liquid Glass strictly for floating chrome and circular action controls.
 */
data class MusicUiPaletteTokens(
    val topGradientColor: Color,
    val midGradientColor: Color,
    val canvasColor: Color,
    val quietRowHighlight: Color,
    val primaryText: Color,
    val secondaryText: Color,
    val tertiaryText: Color,
    val dividerColor: Color,
    val accentColor: Color,
    val onAccentColor: Color,
    val floatingGlassFill: Color,
    val floatingGlassBorder: Color,
    val badgeFill: Color,
    val badgeBorder: Color,
    val barcodeInk: Color
)

object MusicUserInterfaceTheme {

    /**
     * Derives calm, low-saturation Nero-inspired tokens from [palette] that adapt cleanly
     * to both Dark and Light modes without visual noise.
     */
    fun resolveTokens(
        palette: ArtworkPalette,
        fallbackAccent: Color,
        isLightMode: Boolean = LiquidColors.isLightMode
    ): MusicUiPaletteTokens {
        val rawAccent = if (palette.accent != ArtworkPalette.Default.accent) palette.accent else fallbackAccent
        val softArtworkTone = lerp(palette.secondaryGlow, palette.primaryGlow, 0.35f)

        return if (isLightMode) {
            val canvas = Color(0xFFF6F7F9)
            val topTint = lerp(canvas, softArtworkTone, 0.22f)
            val midTint = lerp(canvas, softArtworkTone, 0.08f)
            val accent = if (rawAccent.luminance() > 0.62f) lerp(rawAccent, Color(0xFF141820), 0.35f) else rawAccent
            val onAccent = if (accent.luminance() > 0.50f) Color(0xFF101216) else Color.White
            MusicUiPaletteTokens(
                topGradientColor = topTint,
                midGradientColor = midTint,
                canvasColor = canvas,
                quietRowHighlight = accent.copy(alpha = 0.09f),
                primaryText = Color(0xFF111318),
                secondaryText = Color(0xFF4B5563),
                tertiaryText = Color(0xFF7B8392),
                dividerColor = Color(0x14111318),
                accentColor = accent,
                onAccentColor = onAccent,
                floatingGlassFill = Color(0xCCFFFFFF),
                floatingGlassBorder = Color(0x1E111318),
                badgeFill = Color(0x10111318),
                badgeBorder = Color(0x22111318),
                barcodeInk = Color(0xFF1F2430).copy(alpha = 0.72f)
            )
        } else {
            val canvas = Color(0xFF0C0E12)
            // Lower saturation soft tint derived from artwork, dissolving quietly into solid canvas
            val topTint = lerp(canvas, softArtworkTone, 0.34f)
            val midTint = lerp(canvas, softArtworkTone, 0.14f)
            val accent = if (rawAccent.luminance() < 0.18f) lerp(rawAccent, Color.White, 0.32f) else rawAccent
            val onAccent = if (accent.luminance() > 0.52f) Color(0xFF0D0F14) else Color.White
            MusicUiPaletteTokens(
                topGradientColor = topTint,
                midGradientColor = midTint,
                canvasColor = canvas,
                quietRowHighlight = accent.copy(alpha = 0.12f),
                primaryText = Color(0xFFF5F7FA),
                secondaryText = Color(0xFFB4BAC6),
                tertiaryText = Color(0xFF7E8594),
                dividerColor = Color(0x14FFFFFF),
                accentColor = accent,
                onAccentColor = onAccent,
                floatingGlassFill = Color(0x26FFFFFF),
                floatingGlassBorder = Color(0x34FFFFFF),
                badgeFill = Color(0x16FFFFFF),
                badgeBorder = Color(0x26FFFFFF),
                barcodeInk = Color(0xFFDCE1EC).copy(alpha = 0.62f)
            )
        }
    }

    /**
     * Infers a clean, honest audio quality badge from track file extensions or source type.
     */
    fun resolveCollectionQualityBadge(tracks: List<Track>): String {
        if (tracks.isEmpty()) return "STEREO"
        val paths = tracks.map { it.filePath.lowercase() }
        val hasHiRes = paths.any { it.endsWith(".dsf") || it.endsWith(".dff") || it.endsWith(".wav") || it.endsWith(".aiff") }
        if (hasHiRes) return "HI-RES LOSSLESS"
        val hasLossless = paths.any { it.endsWith(".flac") || it.endsWith(".alac") || it.endsWith(".ape") || it.endsWith(".wv") }
        if (hasLossless) return "LOSSLESS"
        val hasHighQuality = paths.any { it.endsWith(".m4a") || it.endsWith(".opus") || it.endsWith(".ogg") || it.endsWith(".aac") }
        if (hasHighQuality) return "HIGH QUALITY"
        val allRemote = tracks.all { it.resolvedSource() !is TrackSource.LocalFile }
        if (allRemote) return "STREAMING AUDIO"
        return "STEREO"
    }

    /**
     * Extracts the most representative release year from a collection's tracks, if present.
     */
    fun resolveReleaseYear(tracks: List<Track>): Int? {
        return tracks
            .map { it.year }
            .filter { it in 1920..2100 }
            .groupingBy { it }
            .eachCount()
            .maxByOrNull { it.value }
            ?.key
    }

    /**
     * Generates deterministic bar widths (1..4 units) for the Nero-inspired metadata barcode footer.
     */
    fun generateBarcodeWeights(seed: String, barCount: Int = 44): List<Int> {
        val safeCount = barCount.coerceIn(16, 72)
        var state = abs(seed.ifBlank { "MusicGallery" }.hashCode().toLong()) + 0x1E3779B97F4A7C15L
        return List(safeCount) { idx ->
            // Guard bars at start, center, and end for authentic physical-release barcode rhythm
            if (idx == 0 || idx == 2 || idx == safeCount - 1 || idx == safeCount - 3 || idx == safeCount / 2) {
                2
            } else {
                state = (state * 6364136223846793005L + 1442695040888963407L)
                val bucket = ((state shr 32) and 7L).toInt()
                when (bucket) {
                    0, 1, 2 -> 1
                    3, 4, 5 -> 2
                    6 -> 3
                    else -> 4
                }
            }
        }
    }
}

@Composable
fun rememberAnimatedMusicUiTheme(
    palette: ArtworkPalette,
    fallbackAccent: Color
): MusicUiPaletteTokens {
    val isLight = LiquidColors.isLightMode
    val raw = remember(palette, fallbackAccent, isLight) {
        MusicUserInterfaceTheme.resolveTokens(palette, fallbackAccent, isLight)
    }
    val topGradient by animateColorAsState(raw.topGradientColor, tween(520), label = "muiTopGrad")
    val midGradient by animateColorAsState(raw.midGradientColor, tween(520), label = "muiMidGrad")
    val canvas by animateColorAsState(raw.canvasColor, tween(420), label = "muiCanvas")
    val accent by animateColorAsState(raw.accentColor, tween(420), label = "muiAccent")
    return raw.copy(
        topGradientColor = topGradient,
        midGradientColor = midGradient,
        canvasColor = canvas,
        accentColor = accent
    )
}
