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
 * Preserves distinct relative weight steps and size-matched optical sizing per role.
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
                weight = FontWeight.Normal,
                variationSettings = FontVariationPresets.displaySettings(config, stepOffset = -160, opticalSizeSp = 24f)
            ),
            Font(
                resId = resId,
                weight = FontWeight.Medium,
                variationSettings = FontVariationPresets.displaySettings(config, stepOffset = -80, opticalSizeSp = 28f)
            ),
            Font(
                resId = resId,
                weight = FontWeight.SemiBold,
                variationSettings = FontVariationPresets.displaySettings(config, stepOffset = 0, opticalSizeSp = 32f)
            ),
            Font(
                resId = resId,
                weight = FontWeight.Bold,
                variationSettings = FontVariationPresets.displaySettings(config, stepOffset = 80, opticalSizeSp = 36f)
            )
        )
    }

    fun interfaceFamily(config: TypographyConfig): FontFamily {
        val resId = fontResFor(config.primaryFamily) ?: return FontFamily.SansSerif
        return FontFamily(
            Font(
                resId = resId,
                weight = FontWeight.Normal,
                variationSettings = FontVariationPresets.interfaceSettings(config, baseWeight = 400, opticalSizeSp = 14f)
            ),
            Font(
                resId = resId,
                weight = FontWeight.Medium,
                variationSettings = FontVariationPresets.interfaceSettings(config, baseWeight = 500, opticalSizeSp = 14f)
            ),
            Font(
                resId = resId,
                weight = FontWeight.SemiBold,
                variationSettings = FontVariationPresets.interfaceSettings(config, baseWeight = 600, opticalSizeSp = 18f)
            ),
            Font(
                resId = resId,
                weight = FontWeight.Bold,
                variationSettings = FontVariationPresets.interfaceSettings(config, baseWeight = 700, opticalSizeSp = 20f)
            )
        )
    }

    fun musicFamily(config: TypographyConfig): FontFamily {
        val resId = fontResFor(config.primaryFamily) ?: return FontFamily.SansSerif
        return FontFamily(
            Font(
                resId = resId,
                weight = FontWeight.Normal,
                variationSettings = FontVariationPresets.musicTitleSettings(config, baseWeight = 450, opticalSizeSp = 15f)
            ),
            Font(
                resId = resId,
                weight = FontWeight.Medium,
                variationSettings = FontVariationPresets.musicTitleSettings(config, baseWeight = 520, opticalSizeSp = 16f)
            ),
            Font(
                resId = resId,
                weight = FontWeight.SemiBold,
                variationSettings = FontVariationPresets.musicTitleSettings(config, baseWeight = 620, opticalSizeSp = 20f)
            ),
            Font(
                resId = resId,
                weight = FontWeight.Bold,
                variationSettings = FontVariationPresets.musicTitleSettings(config, baseWeight = 700, opticalSizeSp = 24f)
            )
        )
    }

    fun numericalFamily(config: TypographyConfig): FontFamily {
        val resId = fontResFor(config.primaryFamily) ?: return FontFamily.SansSerif
        return FontFamily(
            Font(
                resId = resId,
                weight = FontWeight.Medium,
                variationSettings = FontVariationPresets.numericalSettings(config, baseWeight = 520, opticalSizeSp = 12f)
            ),
            Font(
                resId = resId,
                weight = FontWeight.SemiBold,
                variationSettings = FontVariationPresets.numericalSettings(config, baseWeight = 620, opticalSizeSp = 16f)
            ),
            Font(
                resId = resId,
                weight = FontWeight.Bold,
                variationSettings = FontVariationPresets.numericalSettings(config, baseWeight = 700, opticalSizeSp = 22f)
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
