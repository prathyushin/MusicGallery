package com.prathyushin.musicgallery.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.prathyushin.musicgallery.playback.AutoEqEngine
import com.prathyushin.musicgallery.playback.BitPerfectUsbDacEngine
import kotlinx.coroutines.launch
import com.prathyushin.musicgallery.playback.AmbientSoundMode
import com.prathyushin.musicgallery.playback.AmbientSoundscapeEngine
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prathyushin.musicgallery.playback.AudioEffectsState
import com.prathyushin.musicgallery.ui.LiquidColors
import kotlin.math.roundToInt

@Composable
fun EqualizerSheetContent(
    state: AudioEffectsState,
    accentColor: Color,
    isDirectWebAudioActive: Boolean = false,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectPreset: (Int) -> Unit,
    onBandLevelChange: (Int, Int) -> Unit,
    onBassBoostChange: (Int) -> Unit,
    onVirtualizerChange: (Int) -> Unit,
    onCrossfadeChange: (Int) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 22.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Audio Engine & EQ",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = LiquidColors.TextPrimary
                )
                Text(
                    text = "5-band Equalizer, Bass Boost & Crossfade",
                    style = MaterialTheme.typography.bodySmall,
                    color = LiquidColors.TextSecondary
                )
            }
            Switch(
                checked = state.enabled,
                onCheckedChange = onToggleEnabled
            )
        }

        if (isDirectWebAudioActive) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(accentColor.copy(alpha = 0.12f))
                    .border(0.75.dp, accentColor.copy(alpha = 0.28f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 9.dp)
            ) {
                Text(
                    text = "Direct web stream active · Equalizer & Bass Boost apply to local and open-catalog tracks.",
                    style = MaterialTheme.typography.labelSmall,
                    color = LiquidColors.TextSecondary
                )
            }
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(state.presetNames) { idx, name ->
                GlassChoicePill(
                    label = name,
                    selected = state.presetIndex == idx,
                    accentColor = accentColor,
                    enabled = state.enabled,
                    onClick = { onSelectPreset(idx) }
                )
            }
        }

        val bandLabels = if (state.bands.isNotEmpty()) {
            state.bands
        } else {
            listOf(60, 230, 910, 3600, 14000).mapIndexed { i, hz ->
                com.prathyushin.musicgallery.playback.EqBandState(i, hz, 0)
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            bandLabels.forEach { band ->
                val freqLabel = if (band.centerFreqHz >= 1000) {
                    "${band.centerFreqHz / 1000}kHz"
                } else {
                    "${band.centerFreqHz}Hz"
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = freqLabel,
                        color = LiquidColors.TextSecondary,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.weight(0.20f)
                    )
                    Slider(
                        value = band.levelMb.toFloat(),
                        onValueChange = { onBandLevelChange(band.index, it.roundToInt()) },
                        valueRange = state.minBandLevelMb.toFloat()..state.maxBandLevelMb.toFloat(),
                        enabled = state.enabled,
                        colors = SliderDefaults.colors(
                            thumbColor = accentColor,
                            activeTrackColor = accentColor
                        ),
                        modifier = Modifier.weight(0.62f)
                    )
                    Text(
                        text = "${band.levelMb / 100}dB",
                        color = LiquidColors.TextPrimary,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.weight(0.18f)
                    )
                }
            }
        }

        Column {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Bass Boost", color = LiquidColors.TextPrimary, style = MaterialTheme.typography.labelLarge)
                Text("${state.bassBoostStrength / 10}%", color = accentColor, style = MaterialTheme.typography.labelMedium)
            }
            Slider(
                value = state.bassBoostStrength.toFloat(),
                onValueChange = { onBassBoostChange(it.roundToInt()) },
                valueRange = 0f..1000f,
                enabled = state.enabled,
                colors = SliderDefaults.colors(thumbColor = accentColor, activeTrackColor = accentColor)
            )
        }

        Column {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("3D Virtualizer", color = LiquidColors.TextPrimary, style = MaterialTheme.typography.labelLarge)
                Text("${state.virtualizerStrength / 10}%", color = accentColor, style = MaterialTheme.typography.labelMedium)
            }
            Slider(
                value = state.virtualizerStrength.toFloat(),
                onValueChange = { onVirtualizerChange(it.roundToInt()) },
                valueRange = 0f..1000f,
                enabled = state.enabled,
                colors = SliderDefaults.colors(thumbColor = accentColor, activeTrackColor = accentColor)
            )
        }

        Column {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Crossfade", color = LiquidColors.TextPrimary, style = MaterialTheme.typography.labelLarge)
                Text(
                    if (state.crossfadeSeconds == 0) "Off" else "${state.crossfadeSeconds}s",
                    color = accentColor,
                    style = MaterialTheme.typography.labelMedium
                )
            }
            Slider(
                value = state.crossfadeSeconds.toFloat(),
                onValueChange = { onCrossfadeChange(it.roundToInt()) },
                valueRange = 0f..12f,
                steps = 11,
                colors = SliderDefaults.colors(thumbColor = accentColor, activeTrackColor = accentColor)
            )
        }


        val ambientMode by AmbientSoundscapeEngine.mode.collectAsState()
        val ambientVolume by AmbientSoundscapeEngine.volume.collectAsState()

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Ambient Soundscape Mixer",
                style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.2.sp),
                color = accentColor
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AmbientSoundMode.entries.forEach { mode ->
                    GlassChoicePill(
                        label = mode.label,
                        selected = ambientMode == mode,
                        accentColor = accentColor,
                        onClick = { AmbientSoundscapeEngine.setMode(mode) }
                    )
                }
            }
            if (ambientMode != AmbientSoundMode.OFF) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(ambientMode.subtitle, color = LiquidColors.TextSecondary, style = MaterialTheme.typography.labelMedium)
                    Text("${(ambientVolume * 100).toInt()}%", color = accentColor, style = MaterialTheme.typography.labelMedium)
                }
                Slider(
                    value = ambientVolume,
                    onValueChange = { AmbientSoundscapeEngine.setVolume(it) },
                    valueRange = 0.05f..1.0f,
                    colors = SliderDefaults.colors(thumbColor = accentColor, activeTrackColor = accentColor)
                )
            }
        }

        val eqContext = LocalContext.current
        val eqScope = rememberCoroutineScope()
        val dacEngine = remember(eqContext) { BitPerfectUsbDacEngine(eqContext) }
        val dacState by dacEngine.state.collectAsState()
        val routeInfo = remember(eqContext) { AutoEqEngine.activeRouteKey(eqContext) }
        var selectedAutoEqId by remember(routeInfo.first) {
            mutableStateOf(AutoEqEngine.getBoundProfileId(eqContext, routeInfo.first) ?: "flat_reference")
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Bit-Perfect USB DAC Bypass",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = LiquidColors.TextPrimary
                    )
                    Text(
                        text = dacState.statusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = LiquidColors.TextSecondary
                    )
                }
                Switch(
                    checked = dacState.bitPerfectEnabled,
                    enabled = dacState.usbDacConnected && dacState.isApiSupported,
                    onCheckedChange = { wantBitPerfect ->
                        val next = dacEngine.setBitPerfectEnabled(wantBitPerfect)
                        if (next.bitPerfectEnabled) {
                            onToggleEnabled(false)
                        }
                    }
                )
            }

            Text(
                text = "AutoEq Headphone Correction · ${routeInfo.second}",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = LiquidColors.TextPrimary
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AutoEqEngine.BUILT_IN_CATALOG.forEach { entry ->
                    GlassChoicePill(
                        label = entry.name,
                        selected = selectedAutoEqId == entry.id,
                        accentColor = accentColor,
                        enabled = !dacState.bitPerfectEnabled,
                        onClick = {
                            selectedAutoEqId = entry.id
                            AutoEqEngine.bindProfileToRoute(eqContext, routeInfo.first, entry.id)
                            eqScope.launch {
                                val profile = AutoEqEngine.fetchRemoteProfile(entry)
                                val freqs = bandLabels.map { it.centerFreqHz }
                                val mbs = AutoEqEngine.projectToHardwareBandsMb(
                                    profile = profile,
                                    centerFreqsHz = freqs,
                                    minMb = state.minBandLevelMb,
                                    maxMb = state.maxBandLevelMb
                                )
                                if (!state.enabled && entry.id != "flat_reference") {
                                    onToggleEnabled(true)
                                }
                                bandLabels.forEachIndexed { idx, band ->
                                    onBandLevelChange(band.index, mbs.getOrElse(idx) { 0 })
                                }
                            }
                        }
                    )
                }
            }
        }

        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun GlassChoicePill(
    label: String,
    selected: Boolean,
    accentColor: Color,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val bg = when {
        selected -> accentColor.copy(alpha = if (enabled) 0.22f else 0.12f)
        LiquidColors.isLightMode -> Color.Black.copy(alpha = 0.04f)
        else -> Color.White.copy(alpha = 0.055f)
    }
    val border = if (selected) accentColor.copy(alpha = if (enabled) 0.65f else 0.30f) else LiquidColors.GlassBorder
    val contentColor = when {
        !enabled -> LiquidColors.TextSecondary.copy(alpha = 0.45f)
        selected -> LiquidColors.TextPrimary
        else -> LiquidColors.TextSecondary
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .border(0.75.dp, border, RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = contentColor,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                fontSize = 13.sp
            ),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}
