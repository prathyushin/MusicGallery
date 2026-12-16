package com.prathyushin.musicgallery.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.prathyushin.musicgallery.ui.typography.LocalMusicGalleryType
import com.prathyushin.musicgallery.ui.typography.TypographyConfig
import com.prathyushin.musicgallery.ui.typography.buildMaterialTypography
import com.prathyushin.musicgallery.ui.typography.buildMusicGalleryTypeTokens

object LiquidColors {
    /** Reactive theme flag driving every screen, card, dialog, and text token seamlessly. */
    var isLightMode by mutableStateOf(false)

    // Dynamic surfaces — Black Pearl/Slate in Dark Mode, Pearl Ice/Frosted White in White Mode
    val Background: Color get() = if (isLightMode) Color(0xFFF4F7FB) else Color(0xFF04141E)
    val Surface: Color get() = if (isLightMode) Color(0xFFFFFFFF) else Color(0xFF0B1924)
    val SurfaceElevated: Color get() = if (isLightMode) Color(0xFFEDF2F8) else Color(0xFF132433)
    val DialogSurface: Color get() = if (isLightMode) Color(0xFFFAFCFF) else Color(0xFF101820)
    val GlassFill: Color get() = if (isLightMode) Color(0xCCFFFFFF) else Color(0x1ACBE9FD)
    val GlassDarkFill: Color get() = if (isLightMode) Color(0xE0FFFFFF) else Color(0xD9101820)
    val GlassHighlightTop: Color get() = if (isLightMode) Color(0xD9FFFFFF) else Color(0x38B8D0DE)
    val GlassHighlightBottom: Color get() = if (isLightMode) Color(0x1F0F172A) else Color(0x127394AC)
    val GlassBorder: Color get() = if (isLightMode) Color(0x1F0F172A) else Color(0x28B8D0DE)

    // Guaranteed high-contrast typography tokens in both Dark and White modes
    val TextPrimary: Color get() = if (isLightMode) Color(0xFF0F172A) else Color(0xFFF0F5F7)
    val TextSecondary: Color get() = if (isLightMode) Color(0xFF4B5E73) else Color(0xFFB8D0DE)
    val TextMuted: Color get() = if (isLightMode) Color(0xFF7C8EA3) else Color(0xFF7394AC)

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

    /** Ensures accent labels remain readable on light backgrounds as well as dark ones. */
    fun readableAccent(accent: Color): Color {
        return if (isLightMode && accent.luminance() > 0.58f) {
            Color(
                red = (accent.red * 0.55f).coerceIn(0f, 1f),
                green = (accent.green * 0.55f).coerceIn(0f, 1f),
                blue = (accent.blue * 0.55f).coerceIn(0f, 1f),
                alpha = 1f
            )
        } else {
            accent
        }
    }
}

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
    onPrimary = Color(0xFFF0F5F7),
    primaryContainer = Color(0xFF0A2454),
    onPrimaryContainer = LiquidColors.CobaltIce,
    secondary = LiquidColors.TurquoiseSea,
    onSecondary = Color(0xFF04141E),
    tertiary = LiquidColors.FlushOrange,
    onTertiary = Color(0xFF04141E),
    background = Color(0xFF04141E),
    onBackground = Color(0xFFF0F5F7),
    surface = Color(0xFF0B1924),
    onSurface = Color(0xFFF0F5F7),
    surfaceVariant = Color(0xFF132433),
    onSurfaceVariant = Color(0xFFB8D0DE),
    surfaceContainerLow = Color(0xFF08141E),
    surfaceContainer = Color(0xFF0E1B26),
    surfaceContainerHigh = Color(0xFF101820),
    surfaceContainerHighest = Color(0xFF182735),
    outline = Color(0x387394AC),
    outlineVariant = Color(0x1E7394AC)
)

private val MusicGalleryLightColors = lightColorScheme(
    primary = LiquidColors.Accent,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0EDFF),
    onPrimaryContainer = Color(0xFF0B2CB1),
    secondary = Color(0xFF0284C7),
    onSecondary = Color.White,
    tertiary = LiquidColors.FlushOrange,
    onTertiary = Color.White,
    background = Color(0xFFF4F7FB),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFEDF2F8),
    onSurfaceVariant = Color(0xFF4B5E73),
    surfaceContainerLow = Color(0xFFF8FAFD),
    surfaceContainer = Color(0xFFF1F5FA),
    surfaceContainerHigh = Color(0xFFFAFCFF),
    surfaceContainerHighest = Color(0xFFE7EEF6),
    outline = Color(0x2E0F172A),
    outlineVariant = Color(0x180F172A)
)

@Composable
fun MusicGalleryTheme(
    isLightMode: Boolean = false,
    typographyConfig: TypographyConfig = TypographyConfig(),
    content: @Composable () -> Unit
) {
    LiquidColors.isLightMode = isLightMode
    val dynamicTypography = remember(typographyConfig) { buildMaterialTypography(typographyConfig) }
    val typeTokens = remember(typographyConfig) { buildMusicGalleryTypeTokens(typographyConfig) }
    CompositionLocalProvider(LocalMusicGalleryType provides typeTokens) {
        MaterialTheme(
            colorScheme = if (isLightMode) MusicGalleryLightColors else MusicGalleryDarkColors,
            typography = dynamicTypography,
            content = content
        )
    }
}
