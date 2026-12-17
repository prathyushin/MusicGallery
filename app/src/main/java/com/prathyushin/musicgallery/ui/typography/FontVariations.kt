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
        subtitle = "Weight, width, optical size and grade for a complete multi-role system",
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
        subtitle = "Expressive geometric character with open counters and tall lowercase",
        supportsWidthAndGrade = false
    ),
    SYSTEM_DEFAULT(
        label = "System Sans",
        badge = "Platform Native",
        subtitle = "Standard Android platform typography",
        supportsWidthAndGrade = false
    )
}

enum class InterfaceWeightPreset(val label: String, val weightOffset: Int) {
    REGULAR("Regular", -60),
    BALANCED("Balanced", 0),
    STRONG("Strong", 70)
}

data class TypographyConfig(
    val primaryFamily: TypographyFamilyChoice = TypographyFamilyChoice.ROBOTO_FLEX,
    val editorialSerifEnabled: Boolean = true,
    val displayWeight: Int = 620,
    val displayWidth: Float = 104f,
    val displayGrade: Float = 0f,
    val interfaceWeightOffset: Int = 0,
    val tabularNumerals: Boolean = true
) {
    val safeDisplayWeight: Int get() = displayWeight.coerceIn(350, 800)
    val safeDisplayWidth: Float get() = displayWidth.coerceIn(75f, 125f)
    val safeDisplayGrade: Float get() = displayGrade.coerceIn(-100f, 100f)
    val safeInterfaceWeightOffset: Int get() = interfaceWeightOffset.coerceIn(-100, 120)
}

/**
 * Builds Compose Variable Font axis configurations (`wght`, `wdth`, `opsz`, `GRAD`)
 * for each semantic typographic role in Music Gallery, preserving weight hierarchy
 * and matching optical size to actual rendered text size.
 */
@OptIn(ExperimentalTextApi::class)
object FontVariationPresets {

    /**
     * Resolves a hierarchy-preserving display weight for a given step offset
     * (e.g., Normal=-160, Medium=-80, SemiBold=0, Bold=+80) relative to user's displayWeight.
     */
    fun resolvedDisplayWeight(config: TypographyConfig, stepOffset: Int = 0): Int {
        return (config.safeDisplayWeight + stepOffset).coerceIn(300, 900)
    }

    fun displaySettings(
        config: TypographyConfig,
        stepOffset: Int = 0,
        opticalSizeSp: Float = 36f
    ): FontVariation.Settings {
        val w = resolvedDisplayWeight(config, stepOffset)
        return if (config.primaryFamily.supportsWidthAndGrade) {
            FontVariation.Settings(
                FontVariation.weight(w),
                FontVariation.width(config.safeDisplayWidth),
                FontVariation.grade(config.safeDisplayGrade.toInt()),
                FontVariation.opticalSizing(opticalSizeSp.coerceIn(12f, 72f).sp)
            )
        } else {
            FontVariation.Settings(FontVariation.weight(w))
        }
    }

    fun interfaceSettings(
        config: TypographyConfig,
        baseWeight: Int = 500,
        opticalSizeSp: Float = 15f
    ): FontVariation.Settings {
        val safeW = (baseWeight + config.safeInterfaceWeightOffset).coerceIn(300, 800)
        return if (config.primaryFamily.supportsWidthAndGrade) {
            FontVariation.Settings(
                FontVariation.weight(safeW),
                FontVariation.width(100f),
                FontVariation.grade(config.safeDisplayGrade.toInt().coerceIn(-50, 50)),
                FontVariation.opticalSizing(opticalSizeSp.coerceIn(11f, 32f).sp)
            )
        } else {
            FontVariation.Settings(FontVariation.weight(safeW))
        }
    }

    fun musicTitleSettings(
        config: TypographyConfig,
        baseWeight: Int = 600,
        opticalSizeSp: Float = 20f
    ): FontVariation.Settings {
        val safeW = (baseWeight + config.safeInterfaceWeightOffset / 2).coerceIn(400, 800)
        return if (config.primaryFamily.supportsWidthAndGrade) {
            FontVariation.Settings(
                FontVariation.weight(safeW),
                FontVariation.width(102f),
                FontVariation.opticalSizing(opticalSizeSp.coerceIn(14f, 36f).sp)
            )
        } else {
            FontVariation.Settings(FontVariation.weight(safeW))
        }
    }

    fun numericalSettings(
        config: TypographyConfig,
        baseWeight: Int = 600,
        opticalSizeSp: Float = 14f
    ): FontVariation.Settings {
        val safeW = (baseWeight + config.safeInterfaceWeightOffset / 2).coerceIn(400, 800)
        return if (config.primaryFamily.supportsWidthAndGrade) {
            FontVariation.Settings(
                FontVariation.weight(safeW),
                FontVariation.width(96f),
                FontVariation.opticalSizing(opticalSizeSp.coerceIn(11f, 28f).sp)
            )
        } else {
            FontVariation.Settings(FontVariation.weight(safeW))
        }
    }
}
