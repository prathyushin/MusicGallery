package com.prathyushin.musicgallery.ui.typography

import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.prathyushin.musicgallery.R

/**
 * Central font registry for Music Gallery Typography Vision 1.0.
 * Bundles SIL OFL variable fonts (`Roboto Flex`, `Manrope`, `Plus Jakarta Sans`)
 * plus `Instrument Serif` as an optional editorial display accent.
 * Android's native script fallback automatically renders Malayalam, Hindi, Tamil,
 * and Telugu cleanly via system Noto Sans Indic fonts without breaking glyphs.
 */
@OptIn(ExperimentalTextApi::class)
object MusicGalleryFontFamilies {

    fun editorialSerif(): FontFamily = FontFamily(
        Font(resId = R.font.instrument_serif_regular, weight = FontWeight.Normal)
    )

    fun displayFamily(config: TypographyConfig): FontFamily {
        val resId = fontResFor(config.primaryFamily) ?: return FontFamily.SansSerif
        return FontFamily(
            Font(
                resId = resId,
                weight = FontWeight.Bold,
                variationSettings = FontVariationPresets.displaySettings(config)
            ),
            Font(
                resId = resId,
                weight = FontWeight.SemiBold,
                variationSettings = FontVariationPresets.displaySettings(config)
            ),
            Font(
                resId = resId,
                weight = FontWeight.Normal,
                variationSettings = FontVariationPresets.interfaceSettings(config, weight = 400)
            )
        )
    }

    fun interfaceFamily(config: TypographyConfig): FontFamily {
        val resId = fontResFor(config.primaryFamily) ?: return FontFamily.SansSerif
        return FontFamily(
            Font(
                resId = resId,
                weight = FontWeight.Normal,
                variationSettings = FontVariationPresets.interfaceSettings(config, weight = 400)
            ),
            Font(
                resId = resId,
                weight = FontWeight.Medium,
                variationSettings = FontVariationPresets.interfaceSettings(config, weight = 500)
            ),
            Font(
                resId = resId,
                weight = FontWeight.SemiBold,
                variationSettings = FontVariationPresets.interfaceSettings(config, weight = 600)
            ),
            Font(
                resId = resId,
                weight = FontWeight.Bold,
                variationSettings = FontVariationPresets.interfaceSettings(config, weight = 700)
            )
        )
    }

    fun musicFamily(config: TypographyConfig): FontFamily {
        val resId = fontResFor(config.primaryFamily) ?: return FontFamily.SansSerif
        return FontFamily(
            Font(
                resId = resId,
                weight = FontWeight.Normal,
                variationSettings = FontVariationPresets.musicTitleSettings(config, weight = 450)
            ),
            Font(
                resId = resId,
                weight = FontWeight.Medium,
                variationSettings = FontVariationPresets.musicTitleSettings(config, weight = 520)
            ),
            Font(
                resId = resId,
                weight = FontWeight.SemiBold,
                variationSettings = FontVariationPresets.musicTitleSettings(config, weight = 620)
            ),
            Font(
                resId = resId,
                weight = FontWeight.Bold,
                variationSettings = FontVariationPresets.musicTitleSettings(config, weight = 700)
            )
        )
    }

    fun numericalFamily(config: TypographyConfig): FontFamily {
        val resId = fontResFor(config.primaryFamily) ?: return FontFamily.SansSerif
        return FontFamily(
            Font(
                resId = resId,
                weight = FontWeight.Medium,
                variationSettings = FontVariationPresets.numericalSettings(config, weight = 520)
            ),
            Font(
                resId = resId,
                weight = FontWeight.SemiBold,
                variationSettings = FontVariationPresets.numericalSettings(config, weight = 620)
            ),
            Font(
                resId = resId,
                weight = FontWeight.Bold,
                variationSettings = FontVariationPresets.numericalSettings(config, weight = 700)
            )
        )
    }

    private fun fontResFor(choice: TypographyFamilyChoice): Int? = when (choice) {
        TypographyFamilyChoice.ROBOTO_FLEX -> R.font.roboto_flex_variable
        TypographyFamilyChoice.MANROPE -> R.font.manrope_variable
        TypographyFamilyChoice.PLUS_JAKARTA_SANS -> R.font.plus_jakarta_sans_variable
        TypographyFamilyChoice.SYSTEM_DEFAULT -> null
    }
}
