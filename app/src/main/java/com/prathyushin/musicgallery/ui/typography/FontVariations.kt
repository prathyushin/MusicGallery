package com.prathyushin.musicgallery.ui.typography

import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.unit.sp

enum class TypographyFamilyChoice(
    val label: String,
    val badge: String,
    val subtitle: String,
    val supportsWidthAndGrade: Boolean
) {
    ROBOTO_FLEX(
        label = "Roboto Flex",
        badge = "Variable · All Axes",
        subtitle = "Weight, width, optical size & grade — complete multi-role system",
        supportsWidthAndGrade = true
    ),
    MANROPE(
        label = "Manrope",
        badge = "Variable · Weight",
        subtitle = "Contemporary geometric polish with warm, friendly headings",
        supportsWidthAndGrade = false
    ),
    PLUS_JAKARTA_SANS(
        label = "Plus Jakarta Sans",
        badge = "Variable · Brand",
        subtitle = "Expressive geometric character with open counters & tall lowercase",
        supportsWidthAndGrade = false
    ),
    SYSTEM_DEFAULT(
        label = "System Sans",
        badge = "Platform Native",
        subtitle = "Standard Android platform typography",
        supportsWidthAndGrade = false
    )
}

data class TypographyConfig(
    val primaryFamily: TypographyFamilyChoice = TypographyFamilyChoice.ROBOTO_FLEX,
    val editorialSerifEnabled: Boolean = true,
    val displayWeight: Int = 620,
    val displayWidth: Float = 104f,
    val displayGrade: Float = 0f,
    val tabularNumerals: Boolean = true
) {
    val safeDisplayWeight: Int get() = displayWeight.coerceIn(300, 800)
    val safeDisplayWidth: Float get() = displayWidth.coerceIn(75f, 125f)
    val safeDisplayGrade: Float get() = displayGrade.coerceIn(-100f, 100f)
}

/**
 * Builds Compose Variable Font axis configurations (`wght`, `wdth`, `opsz`, `GRAD`)
 * for each semantic typographic role in Music Gallery.
 */
@OptIn(ExperimentalTextApi::class)
object FontVariationPresets {

    fun displaySettings(config: TypographyConfig): FontVariation.Settings {
        return if (config.primaryFamily.supportsWidthAndGrade) {
            FontVariation.Settings(
                FontVariation.weight(config.safeDisplayWeight),
                FontVariation.width(config.safeDisplayWidth),
                FontVariation.grade(config.safeDisplayGrade.toInt()),
                FontVariation.opticalSizing(36.sp)
            )
        } else {
            FontVariation.Settings(
                FontVariation.weight(config.safeDisplayWeight)
            )
        }
    }

    fun interfaceSettings(config: TypographyConfig, weight: Int = 500): FontVariation.Settings {
        val safeW = weight.coerceIn(300, 800)
        return if (config.primaryFamily.supportsWidthAndGrade) {
            FontVariation.Settings(
                FontVariation.weight(safeW),
                FontVariation.width(100f),
                FontVariation.grade(config.safeDisplayGrade.toInt().coerceIn(-50, 50)),
                FontVariation.opticalSizing(15.sp)
            )
        } else {
            FontVariation.Settings(FontVariation.weight(safeW))
        }
    }

    fun musicTitleSettings(config: TypographyConfig, weight: Int = 600): FontVariation.Settings {
        val safeW = weight.coerceIn(400, 800)
        return if (config.primaryFamily.supportsWidthAndGrade) {
            FontVariation.Settings(
                FontVariation.weight(safeW),
                FontVariation.width(102f),
                FontVariation.opticalSizing(20.sp)
            )
        } else {
            FontVariation.Settings(FontVariation.weight(safeW))
        }
    }

    fun numericalSettings(config: TypographyConfig, weight: Int = 600): FontVariation.Settings {
        val safeW = weight.coerceIn(400, 800)
        return if (config.primaryFamily.supportsWidthAndGrade) {
            FontVariation.Settings(
                FontVariation.weight(safeW),
                FontVariation.width(96f),
                FontVariation.opticalSizing(14.sp)
            )
        } else {
            FontVariation.Settings(FontVariation.weight(safeW))
        }
    }
}
