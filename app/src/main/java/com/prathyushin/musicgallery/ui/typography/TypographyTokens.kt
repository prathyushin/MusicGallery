package com.prathyushin.musicgallery.ui.typography

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Four-role semantic typography tokens for Music Gallery:
 * 01 Display (personality) · 02 Interface (clarity) · 03 Music (emotion) · 04 Numerical (precision).
 */
@Immutable
data class MusicGalleryTypeTokens(
    // 01 · DISPLAY TYPOGRAPHY
    val displayHero: TextStyle,
    val editorialAccent: TextStyle,

    // 02 · INTERFACE TYPOGRAPHY
    val screenTitle: TextStyle,
    val sectionHeading: TextStyle,
    val buttonLabel: TextStyle,
    val navLabel: TextStyle,

    // 03 · MUSIC TYPOGRAPHY
    val trackTitleHero: TextStyle,
    val trackTitleRow: TextStyle,
    val artistSubtitle: TextStyle,
    val albumMeta: TextStyle,
    val lyricsActive: TextStyle,
    val lyricsInactive: TextStyle,

    // 04 · NUMERICAL TYPOGRAPHY (tabular figures for zero-jump timers & audio specs)
    val timerDisplay: TextStyle,
    val timerCompact: TextStyle,
    val audioSpecLabel: TextStyle,
    val audioSpecValue: TextStyle
)

fun buildMusicGalleryTypeTokens(config: TypographyConfig = TypographyConfig()): MusicGalleryTypeTokens {
    val displayFam = MusicGalleryFontFamilies.displayFamily(config)
    val uiFam = MusicGalleryFontFamilies.interfaceFamily(config)
    val musicFam = MusicGalleryFontFamilies.musicFamily(config)
    val numFam = MusicGalleryFontFamilies.numericalFamily(config)
    val editorialFam = if (config.editorialSerifEnabled) {
        MusicGalleryFontFamilies.editorialSerif()
    } else {
        displayFam
    }
    val numFeatures = if (config.tabularNumerals) "tnum" else null

    return MusicGalleryTypeTokens(
        displayHero = TextStyle(
            fontFamily = displayFam,
            fontWeight = FontWeight.Bold,
            fontSize = 36.sp,
            lineHeight = 40.sp,
            letterSpacing = (-0.9).sp
        ),
        editorialAccent = TextStyle(
            fontFamily = editorialFam,
            fontWeight = FontWeight.Normal,
            fontSize = 32.sp,
            lineHeight = 36.sp,
            letterSpacing = (-0.4).sp
        ),
        screenTitle = TextStyle(
            fontFamily = displayFam,
            fontWeight = FontWeight.Bold,
            fontSize = 28.sp,
            lineHeight = 34.sp,
            letterSpacing = (-0.5).sp
        ),
        sectionHeading = TextStyle(
            fontFamily = uiFam,
            fontWeight = FontWeight.SemiBold,
            fontSize = 20.sp,
            lineHeight = 26.sp,
            letterSpacing = (-0.25).sp
        ),
        buttonLabel = TextStyle(
            fontFamily = uiFam,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            lineHeight = 18.sp,
            letterSpacing = 0.1.sp
        ),
        navLabel = TextStyle(
            fontFamily = uiFam,
            fontWeight = FontWeight.Medium,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            letterSpacing = 0.2.sp
        ),
        trackTitleHero = TextStyle(
            fontFamily = musicFam,
            fontWeight = FontWeight.Bold,
            fontSize = 23.sp,
            lineHeight = 28.sp,
            letterSpacing = (-0.35).sp
        ),
        trackTitleRow = TextStyle(
            fontFamily = musicFam,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp,
            lineHeight = 20.sp,
            letterSpacing = (-0.1).sp
        ),
        artistSubtitle = TextStyle(
            fontFamily = uiFam,
            fontWeight = FontWeight.Normal,
            fontSize = 14.sp,
            lineHeight = 19.sp,
            letterSpacing = 0.05.sp
        ),
        albumMeta = TextStyle(
            fontFamily = uiFam,
            fontWeight = FontWeight.Normal,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            letterSpacing = 0.15.sp
        ),
        lyricsActive = TextStyle(
            fontFamily = musicFam,
            fontWeight = FontWeight.Bold,
            fontSize = 24.sp,
            lineHeight = 32.sp,
            letterSpacing = (-0.3).sp
        ),
        lyricsInactive = TextStyle(
            fontFamily = musicFam,
            fontWeight = FontWeight.SemiBold,
            fontSize = 20.sp,
            lineHeight = 28.sp,
            letterSpacing = (-0.15).sp
        ),
        timerDisplay = TextStyle(
            fontFamily = numFam,
            fontWeight = FontWeight.SemiBold,
            fontSize = 22.sp,
            lineHeight = 26.sp,
            letterSpacing = 0.2.sp,
            fontFeatureSettings = numFeatures
        ),
        timerCompact = TextStyle(
            fontFamily = numFam,
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            letterSpacing = 0.2.sp,
            fontFeatureSettings = numFeatures
        ),
        audioSpecLabel = TextStyle(
            fontFamily = uiFam,
            fontWeight = FontWeight.SemiBold,
            fontSize = 10.sp,
            lineHeight = 14.sp,
            letterSpacing = 1.1.sp
        ),
        audioSpecValue = TextStyle(
            fontFamily = numFam,
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
            lineHeight = 20.sp,
            letterSpacing = 0.1.sp,
            fontFeatureSettings = numFeatures
        )
    )
}

val LocalMusicGalleryType = compositionLocalOf {
    MusicGalleryTypeTokens(
        displayHero = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 36.sp),
        editorialAccent = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Normal, fontSize = 32.sp),
        screenTitle = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 28.sp),
        sectionHeading = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 20.sp),
        buttonLabel = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 14.sp),
        navLabel = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 11.sp),
        trackTitleHero = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 23.sp),
        trackTitleRow = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 15.sp),
        artistSubtitle = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 14.sp),
        albumMeta = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 12.sp),
        lyricsActive = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 24.sp),
        lyricsInactive = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 20.sp),
        timerDisplay = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, fontFeatureSettings = "tnum"),
        timerCompact = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 12.sp, fontFeatureSettings = "tnum"),
        audioSpecLabel = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 10.sp),
        audioSpecValue = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 16.sp, fontFeatureSettings = "tnum")
    )
}
