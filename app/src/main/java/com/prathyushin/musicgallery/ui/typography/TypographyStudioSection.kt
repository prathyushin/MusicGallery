package com.prathyushin.musicgallery.ui.typography

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.prathyushin.musicgallery.ui.LiquidColors
import kotlinx.coroutines.delay

/**
 * Interactive Typography Studio inside Music Gallery.
 * Compare Roboto Flex, Manrope, Plus Jakarta Sans, and Instrument Serif live against real
 * Music Gallery specimens: Display, Music Track metadata, ticking tabular timers, audio specs,
 * and Malayalam/Hindi/Tamil Indic script fallback.
 */
@Composable
fun TypographyStudioSection(
    config: TypographyConfig,
    accentColor: Color,
    onConfigChange: (TypographyConfig) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = remember(config) { buildMusicGalleryTypeTokens(config) }
    val dividerColor = if (LiquidColors.isLightMode) Color(0x160F172A) else Color(0x18FFFFFF)

    // Live ticking clock crossing 09:59 -> 10:00 so tabular numerals (tnum) stability is visible immediately
    var tickSec by remember { mutableIntStateOf(597) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            tickSec = if (tickSec >= 605) 597 else tickSec + 1
        }
    }
    val liveTimerText = "%02d:%02d".format(tickSec / 60, tickSec % 60)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Live Specimen Preview Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(if (LiquidColors.isLightMode) Color(0xFFF1F5FA) else Color(0xFF07131D))
                .border(1.dp, dividerColor, RoundedCornerShape(18.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 01 Display & Editorial
            Column {
                Text(
                    text = "01 · DISPLAY & EDITORIAL",
                    style = tokens.audioSpecLabel,
                    color = accentColor
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Music Gallery",
                    style = tokens.displayHero,
                    color = LiquidColors.TextPrimary
                )
                if (config.editorialSerifEnabled) {
                    Text(
                        text = "Evening Discovery · Curated Sound",
                        style = tokens.editorialAccent,
                        color = LiquidColors.TextSecondary
                    )
                }
            }

            HorizontalDivider(thickness = 0.5.dp, color = dividerColor)

            // 02 Music Track Specimen
            Column {
                Text(
                    text = "02 · MUSIC METADATA",
                    style = tokens.audioSpecLabel,
                    color = accentColor
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Midnight City",
                    style = tokens.trackTitleHero,
                    color = LiquidColors.TextPrimary
                )
                Text(
                    text = "M83 · Hurry Up, We're Dreaming · 2011",
                    style = tokens.artistSubtitle,
                    color = LiquidColors.TextSecondary
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "മഴപ്പാട്ട് · चाँदनी रात · மழைக்காலம்",
                    style = tokens.albumMeta,
                    color = LiquidColors.TextSecondary.copy(alpha = 0.85f)
                )
            }

            HorizontalDivider(thickness = 0.5.dp, color = dividerColor)

            // 03 Numerical Precision Specimen (ticking timer + audio specs)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("TIMER (LIVE)", style = tokens.audioSpecLabel, color = LiquidColors.TextSecondary)
                    Text("$liveTimerText / 12:04", style = tokens.timerDisplay, color = LiquidColors.TextPrimary)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("AUDIO QUALITY", style = tokens.audioSpecLabel, color = LiquidColors.TextSecondary)
                    Text("FLAC · 96 kHz · 24-bit", style = tokens.audioSpecValue, color = accentColor)
                }
            }
        }

        // 2. Primary Font Family Selector
        TypographyFamilyChoice.entries.forEach { family ->
            val selected = config.primaryFamily == family
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (selected) accentColor.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.04f))
                    .border(
                        width = if (selected) 1.5.dp else 1.dp,
                        color = if (selected) accentColor else dividerColor,
                        shape = RoundedCornerShape(14.dp)
                    )
                    .clickable { onConfigChange(config.copy(primaryFamily = family)) }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = family.label,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (selected) accentColor else LiquidColors.TextPrimary
                        )
                        Text(
                            text = family.badge,
                            style = MaterialTheme.typography.labelSmall,
                            color = LiquidColors.TextSecondary
                        )
                    }
                    Text(
                        text = family.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = LiquidColors.TextSecondary
                    )
                }
            }
        }

        // 3. Variable Font Axis Sliders & Interface Weight Presets
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Display Weight (wght)", style = MaterialTheme.typography.labelLarge, color = LiquidColors.TextPrimary)
                Text("${config.safeDisplayWeight}", style = tokens.timerCompact, color = accentColor)
            }
            Slider(
                value = config.safeDisplayWeight.toFloat(),
                onValueChange = { onConfigChange(config.copy(displayWeight = it.toInt())) },
                valueRange = 350f..800f,
                colors = SliderDefaults.colors(thumbColor = accentColor, activeTrackColor = accentColor)
            )

            Text("Interface Weight", style = MaterialTheme.typography.labelLarge, color = LiquidColors.TextPrimary)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                InterfaceWeightPreset.entries.forEach { preset ->
                    FilterChip(
                        selected = config.safeInterfaceWeightOffset == preset.weightOffset,
                        onClick = { onConfigChange(config.copy(interfaceWeightOffset = preset.weightOffset)) },
                        label = { Text(preset.label) }
                    )
                }
            }

            if (config.primaryFamily.supportsWidthAndGrade) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Display Width (wdth)", style = MaterialTheme.typography.labelLarge, color = LiquidColors.TextPrimary)
                    Text("${config.safeDisplayWidth.toInt()}%", style = tokens.timerCompact, color = accentColor)
                }
                Slider(
                    value = config.safeDisplayWidth,
                    onValueChange = { onConfigChange(config.copy(displayWidth = it)) },
                    valueRange = 75f..125f,
                    colors = SliderDefaults.colors(thumbColor = accentColor, activeTrackColor = accentColor)
                )

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Optical Grade (GRAD)", style = MaterialTheme.typography.labelLarge, color = LiquidColors.TextPrimary)
                    Text("${config.safeDisplayGrade.toInt()}", style = tokens.timerCompact, color = accentColor)
                }
                Slider(
                    value = config.safeDisplayGrade,
                    onValueChange = { onConfigChange(config.copy(displayGrade = it)) },
                    valueRange = -100f..100f,
                    colors = SliderDefaults.colors(thumbColor = accentColor, activeTrackColor = accentColor)
                )
            }
        }

        // 4. Editorial Serif & Tabular Numerals Toggles
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("Instrument Serif Editorial Accent", style = MaterialTheme.typography.bodyMedium, color = LiquidColors.TextPrimary)
                Text("Expressive serif for curated discovery headlines", style = MaterialTheme.typography.bodySmall, color = LiquidColors.TextSecondary)
            }
            Switch(
                checked = config.editorialSerifEnabled,
                onCheckedChange = { onConfigChange(config.copy(editorialSerifEnabled = it)) }
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("Tabular Numerals (tnum)", style = MaterialTheme.typography.bodyMedium, color = LiquidColors.TextPrimary)
                Text("Zero-jump playback timers & bitrate readouts", style = MaterialTheme.typography.bodySmall, color = LiquidColors.TextSecondary)
            }
            Switch(
                checked = config.tabularNumerals,
                onCheckedChange = { onConfigChange(config.copy(tabularNumerals = it)) }
            )
        }
    }
}
