package com.prathyushin.musicgallery.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object LiquidColors {
    // Black Pearl & Slate Blue dark architecture
    val Background = Color(0xFF04141E)
    val Surface = Color(0xFF0B1924)
    val SurfaceElevated = Color(0xFF132433)
    val DialogSurface = Color(0xFF101820)
    val GlassFill = Color(0x1ACBE9FD)
    val GlassDarkFill = Color(0xD9101820)
    val GlassHighlightTop = Color(0x38B8D0DE)
    val GlassHighlightBottom = Color(0x127394AC)

    // Crisp Glacier White & Mist Slate typography tokens
    val TextPrimary = Color(0xFFF0F5F7)
    val TextSecondary = Color(0xFFB8D0DE)
    val TextMuted = Color(0xFF7394AC)

    // Signature Cobalt, Turquoise & Flush Orange accents
    val Accent = Color(0xFF3781FC)
    val CobaltDeep = Color(0xFF0B2CB1)
    val CobaltBright = Color(0xFF1951FC)
    val CobaltIce = Color(0xFFCBE9FD)
    val SlateSteel = Color(0xFF354B60)
    val TurquoiseSea = Color(0xFF64DBE8)
    val FlushOrange = Color(0xFFFF6D04)
    val CrimsonGlow = Color(0xFFFA2D48)
    val AuraViolet = Color(0xFFA855F7)

    /** Returns high-contrast foreground color (Black Pearl or Glacier White) for any accent fill. */
    fun contentOnAccent(accent: Color): Color {
        return if (accent.luminance() > 0.44f) Color(0xFF04141E) else Color(0xFFF0F5F7)
    }
}

/**
 * Clean Swiss neo-grotesque typography hierarchy inspired by Helvetica Neue:
 * tight editorial display tracking, balanced medium/semibold weights, and crisp legibility.
 */
private val MusicGalleryTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 36.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.8).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.4).sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 21.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.25).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.1).sp
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.15.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.1.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.8.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.6.sp
    )
)

private val MusicGalleryDarkColors = darkColorScheme(
    primary = LiquidColors.Accent,
    onPrimary = LiquidColors.TextPrimary,
    primaryContainer = Color(0xFF0A2454),
    onPrimaryContainer = LiquidColors.CobaltIce,
    secondary = LiquidColors.TurquoiseSea,
    onSecondary = LiquidColors.Background,
    tertiary = LiquidColors.FlushOrange,
    onTertiary = LiquidColors.Background,
    background = LiquidColors.Background,
    onBackground = LiquidColors.TextPrimary,
    surface = LiquidColors.Surface,
    onSurface = LiquidColors.TextPrimary,
    surfaceVariant = LiquidColors.SurfaceElevated,
    onSurfaceVariant = LiquidColors.TextSecondary,
    surfaceContainerLow = Color(0xFF08141E),
    surfaceContainer = Color(0xFF0E1B26),
    surfaceContainerHigh = LiquidColors.DialogSurface,
    surfaceContainerHighest = Color(0xFF182735),
    outline = Color(0x387394AC),
    outlineVariant = Color(0x1E7394AC)
)

@Composable
fun MusicGalleryTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MusicGalleryDarkColors,
        typography = MusicGalleryTypography,
        content = content
    )
}
