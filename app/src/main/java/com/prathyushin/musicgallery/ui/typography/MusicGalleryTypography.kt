package com.prathyushin.musicgallery.ui.typography

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Builds Material 3 Typography backed by Music Gallery's variable-font system
 * so every MaterialText across Home, Library, Search, Now Playing, and Settings
 * inherits the active typographic identity automatically.
 */
fun buildMaterialTypography(config: TypographyConfig = TypographyConfig()): Typography {
    val displayFam = MusicGalleryFontFamilies.displayFamily(config)
    val uiFam = MusicGalleryFontFamilies.interfaceFamily(config)
    val musicFam = MusicGalleryFontFamilies.musicFamily(config)
    val numFeatures = if (config.tabularNumerals) "tnum" else null

    return Typography(
        displaySmall = TextStyle(
            fontFamily = displayFam,
            fontWeight = FontWeight.Bold,
            fontSize = 36.sp,
            lineHeight = 40.sp,
            letterSpacing = (-0.85).sp
        ),
        headlineLarge = TextStyle(
            fontFamily = displayFam,
            fontWeight = FontWeight.Bold,
            fontSize = 30.sp,
            lineHeight = 36.sp,
            letterSpacing = (-0.6).sp
        ),
        headlineMedium = TextStyle(
            fontFamily = displayFam,
            fontWeight = FontWeight.SemiBold,
            fontSize = 26.sp,
            lineHeight = 32.sp,
            letterSpacing = (-0.4).sp
        ),
        headlineSmall = TextStyle(
            fontFamily = musicFam,
            fontWeight = FontWeight.SemiBold,
            fontSize = 22.sp,
            lineHeight = 28.sp,
            letterSpacing = (-0.3).sp
        ),
        titleLarge = TextStyle(
            fontFamily = musicFam,
            fontWeight = FontWeight.SemiBold,
            fontSize = 21.sp,
            lineHeight = 26.sp,
            letterSpacing = (-0.25).sp
        ),
        titleMedium = TextStyle(
            fontFamily = musicFam,
            fontWeight = FontWeight.SemiBold,
            fontSize = 16.sp,
            lineHeight = 22.sp,
            letterSpacing = (-0.1).sp
        ),
        titleSmall = TextStyle(
            fontFamily = uiFam,
            fontWeight = FontWeight.Medium,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            letterSpacing = 0.sp
        ),
        bodyLarge = TextStyle(
            fontFamily = uiFam,
            fontWeight = FontWeight.Normal,
            fontSize = 16.sp,
            lineHeight = 22.sp,
            letterSpacing = 0.05.sp
        ),
        bodyMedium = TextStyle(
            fontFamily = uiFam,
            fontWeight = FontWeight.Normal,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            letterSpacing = 0.1.sp
        ),
        bodySmall = TextStyle(
            fontFamily = uiFam,
            fontWeight = FontWeight.Normal,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            letterSpacing = 0.15.sp
        ),
        labelLarge = TextStyle(
            fontFamily = uiFam,
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            letterSpacing = 0.1.sp,
            fontFeatureSettings = numFeatures
        ),
        labelMedium = TextStyle(
            fontFamily = uiFam,
            fontWeight = FontWeight.Medium,
            fontSize = 11.sp,
            lineHeight = 16.sp,
            letterSpacing = 0.7.sp,
            fontFeatureSettings = numFeatures
        ),
        labelSmall = TextStyle(
            fontFamily = uiFam,
            fontWeight = FontWeight.Medium,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            letterSpacing = 0.4.sp,
            fontFeatureSettings = numFeatures
        )
    )
}
