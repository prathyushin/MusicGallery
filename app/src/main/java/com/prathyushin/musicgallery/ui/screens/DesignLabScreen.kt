package com.prathyushin.musicgallery.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prathyushin.musicgallery.data.BottomNavConfig
import com.prathyushin.musicgallery.data.LiquidNavStyle
import com.prathyushin.musicgallery.data.DesignerPlaygroundEngine
import com.prathyushin.musicgallery.data.DynamicLauncherIcon
import com.prathyushin.musicgallery.data.ExtendedScrubberStyle
import com.prathyushin.musicgallery.data.GestureAction
import com.prathyushin.musicgallery.data.GlassLabConfig
import com.prathyushin.musicgallery.data.HandDominance
import com.prathyushin.musicgallery.data.HomeOrderEngine
import com.prathyushin.musicgallery.data.LauncherIconSwitcher
import com.prathyushin.musicgallery.data.LyricStageMode
import com.prathyushin.musicgallery.data.ModularNowPlayingConfig
import com.prathyushin.musicgallery.data.SurfaceThemeMode
import com.prathyushin.musicgallery.data.TactileDeckSkin
import com.prathyushin.musicgallery.data.TypographyAndLyricConfig
import com.prathyushin.musicgallery.data.TypographyTheme
import com.prathyushin.musicgallery.data.UiProfilePreset
import com.prathyushin.musicgallery.ui.LiquidColors
import com.prathyushin.musicgallery.ui.components.AnalogVuAndCrtOscilloscope
import com.prathyushin.musicgallery.ui.components.AppDestination
import com.prathyushin.musicgallery.ui.components.CircadianPhase
import com.prathyushin.musicgallery.ui.components.ExtendedScrubberBar
import com.prathyushin.musicgallery.ui.components.FestivalAtmosphere
import com.prathyushin.musicgallery.ui.components.IridescentCdJewelCase
import com.prathyushin.musicgallery.ui.components.KineticLyricsStage
import com.prathyushin.musicgallery.ui.components.LivingAtmosphereConfig
import com.prathyushin.musicgallery.ui.components.LivingAtmosphereEngine
import com.prathyushin.musicgallery.ui.components.TactileClickWheel
import com.prathyushin.musicgallery.ui.components.TransparentCassetteDeck
import com.prathyushin.musicgallery.ui.components.WeatherPhysicsMode
import java.util.Calendar

private enum class DesignLabTab(val label: String) {
    ATMOSPHERE("Living Atmosphere"),
    DECKS("Tactile Decks"),
    LAYOUT("Layout & Gestures"),
    GLASS_LAB("Glass Lab & Profiles")
}

@Composable
fun DesignLabScreen(
    accentColor: Color,
    currentTrackTitle: String,
    isPlaying: Boolean,
    atmosphereConfig: LivingAtmosphereConfig,
    onUpdateAtmosphere: (LivingAtmosphereConfig) -> Unit,
    glassLabConfig: GlassLabConfig,
    onUpdateGlassLab: (GlassLabConfig) -> Unit,
    activeProfile: UiProfilePreset,
    onApplyProfile: (UiProfilePreset) -> Unit,
    bottomNavConfig: BottomNavConfig = BottomNavConfig(),
    onUpdateBottomNavConfig: (BottomNavConfig) -> Unit = {},
    savedProfiles: List<UiProfilePreset> = DesignerPlaygroundEngine.BUILT_IN_PROFILES,
    onSaveCustomProfile: (UiProfilePreset) -> Unit = {},
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var activeTab by remember { mutableStateOf(DesignLabTab.ATMOSPHERE) }

    var deckSkin by remember(activeProfile) { mutableStateOf(activeProfile.deckSkin) }
    var scrubberStyle by remember(activeProfile) { mutableStateOf(activeProfile.scrubber) }
    var surfaceMode by remember(activeProfile) { mutableStateOf(activeProfile.surfaceMode) }
    var typographyConfig by remember(activeProfile) { mutableStateOf(activeProfile.typography) }
    var nowPlayingConfig by remember(activeProfile) { mutableStateOf(activeProfile.nowPlaying) }
    var homeOrderLocked by remember { mutableStateOf(false) }
    var selectedIcon by remember { mutableStateOf(DynamicLauncherIcon.LIQUID_GLASS) }

    var previewProgress by remember { mutableFloatStateOf(0.42f) }
    var cdTiltPreview by remember { mutableFloatStateOf(0.25f) }
    var wheelTicks by remember { mutableIntStateOf(0) }

    val lunar = remember { LivingAtmosphereEngine.computeLunarPhase(System.currentTimeMillis()) }
    val currentHour = remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(surfaceMode.resolveBaseColor(currentHour))
            .statusBarsPadding()
    ) {
        val isLightLab = LiquidColors.isLightMode
        val labChromeFill = if (isLightLab) LiquidColors.SurfaceElevated.copy(alpha = 0.90f) else Color(0xFF1A1D24).copy(alpha = 0.86f)
        val labChromeBorder = if (isLightLab) LiquidColors.GlassBorder else Color.White.copy(alpha = 0.14f)
        val labPillFill = if (isLightLab) LiquidColors.SurfaceElevated else Color(0xFF15181F)
        val labPillBorder = if (isLightLab) LiquidColors.GlassBorder.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.06f)

        // Unified Settings-style Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(labChromeFill)
                    .border(0.75.dp, labChromeBorder, CircleShape)
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = LiquidColors.TextPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = "Designer Playground",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = LiquidColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Living Atmosphere & Glass Lab",
                    style = MaterialTheme.typography.bodySmall,
                    color = LiquidColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF8B5CF6)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Palette,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Sleek Pill Tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DesignLabTab.entries.forEach { tab ->
                val selected = activeTab == tab
                Box(
                    modifier = Modifier
                        .heightIn(min = 36.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (selected) accentColor else labPillFill)
                        .border(
                            width = 0.75.dp,
                            color = if (selected) Color.Transparent else labPillBorder,
                            shape = RoundedCornerShape(14.dp)
                        )
                        .clickable { activeTab = tab }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (selected) LiquidColors.contentOnAccent(accentColor) else LiquidColors.TextPrimary,
                        maxLines = 1
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            when (activeTab) {
                DesignLabTab.ATMOSPHERE -> {
                    item {
                        LabCard(title = "Living Atmosphere Engine", accent = accentColor) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Enable Live Glass Artifacts", color = LiquidColors.TextPrimary)
                                Switch(
                                    checked = atmosphereConfig.enabled,
                                    onCheckedChange = { onUpdateAtmosphere(atmosphereConfig.copy(enabled = it)) }
                                )
                            }
                            Text(
                                text = "Lunar Astronomy: ${lunar.label} · ${(lunar.illumination * 100).toInt()}% lit",
                                style = MaterialTheme.typography.bodySmall,
                                color = accentColor
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Lunar Halo & Eclipse Corona Preview", color = LiquidColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
                                Switch(
                                    checked = atmosphereConfig.eclipseCoronaPreview,
                                    onCheckedChange = { onUpdateAtmosphere(atmosphereConfig.copy(eclipseCoronaPreview = it)) }
                                )
                            }
                        }
                    }

                    item {
                        LabCard(title = "1. Circadian Light Artifacts", accent = accentColor) {
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = atmosphereConfig.circadianOverride == null,
                                    onClick = { onUpdateAtmosphere(atmosphereConfig.copy(circadianOverride = null)) },
                                    label = { Text("Auto Sun Angle") }
                                )
                                CircadianPhase.entries.forEach { phase ->
                                    FilterChip(
                                        selected = atmosphereConfig.circadianOverride == phase,
                                        onClick = { onUpdateAtmosphere(atmosphereConfig.copy(circadianOverride = phase)) },
                                        label = { Text(phase.label) }
                                    )
                                }
                            }
                            Text(
                                text = (atmosphereConfig.circadianOverride ?: CircadianPhase.GOLDEN_HOUR).subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = LiquidColors.TextSecondary
                            )
                        }
                    }

                    item {
                        LabCard(title = "2. Hyper-Tactile Weather Physics", accent = accentColor) {
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                WeatherPhysicsMode.entries.forEach { mode ->
                                    FilterChip(
                                        selected = (atmosphereConfig.weatherOverride ?: WeatherPhysicsMode.CALM) == mode,
                                        onClick = { onUpdateAtmosphere(atmosphereConfig.copy(weatherOverride = mode)) },
                                        label = { Text(mode.label) }
                                    )
                                }
                            }
                            Text(
                                text = (atmosphereConfig.weatherOverride ?: WeatherPhysicsMode.CALM).subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = LiquidColors.TextSecondary
                            )
                        }
                    }

                    item {
                        LabCard(title = "3 & 4. Celestial & Regional Micro-Atmospheres", accent = accentColor) {
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FestivalAtmosphere.entries.forEach { fest ->
                                    FilterChip(
                                        selected = atmosphereConfig.festivalOverride == fest,
                                        onClick = { onUpdateAtmosphere(atmosphereConfig.copy(festivalOverride = fest)) },
                                        label = { Text(fest.label) }
                                    )
                                }
                            }
                            Text(
                                text = atmosphereConfig.festivalOverride.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = LiquidColors.TextSecondary
                            )
                        }
                    }
                }

                DesignLabTab.DECKS -> {
                    item {
                        LabCard(title = "Tactile Hardware & Retro-Futuristic Skins", accent = accentColor) {
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TactileDeckSkin.entries.forEach { skin ->
                                    FilterChip(
                                        selected = deckSkin == skin,
                                        onClick = { deckSkin = skin },
                                        label = { Text(skin.label) }
                                    )
                                }
                            }
                            Text(deckSkin.subtitle, style = MaterialTheme.typography.bodySmall, color = LiquidColors.TextSecondary)
                            Spacer(Modifier.height(8.dp))

                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                when (deckSkin) {
                                    TactileDeckSkin.TRANSPARENT_CASSETTE -> TransparentCassetteDeck(
                                        title = currentTrackTitle.ifBlank { "Monsoon Tapes" },
                                        progress = previewProgress,
                                        isPlaying = isPlaying,
                                        accentColor = accentColor
                                    )
                                    TactileDeckSkin.IRIDESCENT_CD_MINIDISC -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        IridescentCdJewelCase(
                                            tiltX = cdTiltPreview,
                                            isPlaying = isPlaying,
                                            accentColor = accentColor
                                        )
                                        Slider(
                                            value = cdTiltPreview,
                                            onValueChange = { cdTiltPreview = it },
                                            valueRange = -1f..1f,
                                            colors = SliderDefaults.colors(thumbColor = accentColor, activeTrackColor = accentColor)
                                        )
                                        Text("Gyro Diffraction Tilt Preview", style = MaterialTheme.typography.labelSmall, color = LiquidColors.TextSecondary)
                                    }
                                    TactileDeckSkin.CLICK_WHEEL_DAP -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        TactileClickWheel(
                                            accentColor = accentColor,
                                            onTickDelta = { delta ->
                                                wheelTicks += delta
                                                previewProgress = (previewProgress + delta * 0.02f).coerceIn(0f, 1f)
                                            }
                                        )
                                        Text("Rotary Haptic Ticks: $wheelTicks", style = MaterialTheme.typography.labelSmall, color = accentColor)
                                    }
                                    TactileDeckSkin.ANALOG_VU_CRT -> AnalogVuAndCrtOscilloscope(
                                        isPlaying = isPlaying,
                                        accentColor = accentColor
                                    )
                                    TactileDeckSkin.LIQUID_GLASS -> Text(
                                        "Optical Liquid Glass Artwork active in Now Playing",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = LiquidColors.TextPrimary
                                    )
                                }
                            }

                            Slider(
                                value = previewProgress,
                                onValueChange = { previewProgress = it },
                                colors = SliderDefaults.colors(thumbColor = accentColor, activeTrackColor = accentColor)
                            )
                        }
                    }

                    item {
                        LabCard(title = "Scrubber & Playhead Studio", accent = accentColor) {
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ExtendedScrubberStyle.entries.forEach { st ->
                                    FilterChip(
                                        selected = scrubberStyle == st,
                                        onClick = { scrubberStyle = st },
                                        label = { Text(st.label) }
                                    )
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            ExtendedScrubberBar(
                                style = scrubberStyle,
                                progress = previewProgress,
                                accentColor = accentColor
                            )
                        }
                    }
                }

                DesignLabTab.LAYOUT -> {
                    item {
                        LabCard(title = "Modular Now Playing Stack", accent = accentColor) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("One-Tap Zen / Gallery Mode (2dp Hairline)", color = LiquidColors.TextPrimary, style = MaterialTheme.typography.bodyMedium)
                                Switch(
                                    checked = nowPlayingConfig.zenGalleryMode,
                                    onCheckedChange = { nowPlayingConfig = nowPlayingConfig.copy(zenGalleryMode = it) }
                                )
                            }
                            nowPlayingConfig.blockOrder.forEachIndexed { idx, block ->
                                val hidden = block in nowPlayingConfig.hiddenBlocks
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0x16FFFFFF))
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${idx + 1}. ${block.label}",
                                        color = if (hidden) LiquidColors.TextSecondary else LiquidColors.TextPrimary,
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(onClick = { nowPlayingConfig = nowPlayingConfig.moveBlock(idx, -1) }) {
                                        Icon(Icons.Rounded.ArrowUpward, "Move up", tint = accentColor, modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(onClick = { nowPlayingConfig = nowPlayingConfig.moveBlock(idx, +1) }) {
                                        Icon(Icons.Rounded.ArrowDownward, "Move down", tint = accentColor, modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(onClick = { nowPlayingConfig = nowPlayingConfig.toggleVisibility(block) }) {
                                        Icon(
                                            if (hidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                            "Toggle visibility",
                                            tint = if (hidden) LiquidColors.TextSecondary else LiquidColors.TextPrimary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item {
                        LabCard(title = "Hand-Dominance & Gesture Remapping", accent = accentColor) {
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                HandDominance.entries.forEach { hand ->
                                    FilterChip(
                                        selected = nowPlayingConfig.handDominance == hand,
                                        onClick = { nowPlayingConfig = nowPlayingConfig.copy(handDominance = hand) },
                                        label = { Text(hand.label) }
                                    )
                                }
                            }
                            Text("Double-Tap Artwork: ${nowPlayingConfig.gestures.doubleTapArtwork.label}", style = MaterialTheme.typography.bodySmall, color = accentColor)
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(GestureAction.TOGGLE_LIKE, GestureAction.PLAY_PAUSE, GestureAction.OPEN_LYRICS, GestureAction.ZEN_MODE).forEach { act ->
                                    FilterChip(
                                        selected = nowPlayingConfig.gestures.doubleTapArtwork == act,
                                        onClick = { nowPlayingConfig = nowPlayingConfig.copy(gestures = nowPlayingConfig.gestures.copy(doubleTapArtwork = act)) },
                                        label = { Text(act.label) }
                                    )
                                }
                            }
                            Text("Swipe Up: ${nowPlayingConfig.gestures.swipeUp.label}", style = MaterialTheme.typography.bodySmall, color = accentColor)
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(GestureAction.OPEN_LYRICS, GestureAction.OPEN_QUEUE, GestureAction.OPEN_AUDIO_INFO).forEach { act ->
                                    FilterChip(
                                        selected = nowPlayingConfig.gestures.swipeUp == act,
                                        onClick = { nowPlayingConfig = nowPlayingConfig.copy(gestures = nowPlayingConfig.gestures.copy(swipeUp = act)) },
                                        label = { Text(act.label) }
                                    )
                                }
                            }
                        }
                    }

                    item {
                        LabCard(title = "Adaptive Home & Custom Bottom Nav", accent = accentColor) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Lock Home Shelf Order (disable auto-reorder)", color = LiquidColors.TextPrimary, style = MaterialTheme.typography.bodySmall)
                                Switch(checked = homeOrderLocked, onCheckedChange = { homeOrderLocked = it })
                            }
                            val activeOrder = HomeOrderEngine.resolveShelfOrder(currentHour, homeOrderLocked)
                            Text(
                                text = "Top shelves now: ${activeOrder.take(3).joinToString(" → ") { it.label }}",
                                style = MaterialTheme.typography.labelSmall,
                                color = accentColor
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Icon-Only Bottom Nav Pills", color = LiquidColors.TextPrimary, style = MaterialTheme.typography.bodySmall)
                                Switch(
                                    checked = bottomNavConfig.iconOnly,
                                    onCheckedChange = { onUpdateBottomNavConfig(bottomNavConfig.copy(iconOnly = it)) }
                                )
                            }
                            Text(
                                text = "Liquid Glass Navigation Style",
                                style = MaterialTheme.typography.labelSmall,
                                color = LiquidColors.TextSecondary
                            )
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                LiquidNavStyle.entries.forEach { styleOpt ->
                                    FilterChip(
                                        selected = bottomNavConfig.navStyle == styleOpt,
                                        onClick = { onUpdateBottomNavConfig(bottomNavConfig.copy(navStyle = styleOpt)) },
                                        label = { Text(styleOpt.label) }
                                    )
                                }
                            }
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                AppDestination.entries.forEach { dest ->
                                    FilterChip(
                                        selected = dest in bottomNavConfig.destinations,
                                        onClick = { onUpdateBottomNavConfig(bottomNavConfig.toggleDestination(dest)) },
                                        label = { Text(dest.name.lowercase().replaceFirstChar { it.uppercase() }) }
                                    )
                                }
                            }
                        }
                    }
                }

                DesignLabTab.GLASS_LAB -> {
                    item {
                        LabCard(title = "Live Glass Lab Tuning Sliders", accent = accentColor) {
                            // Live Preview Card
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(
                                        Brush.linearGradient(
                                            listOf(
                                                Color.White.copy(alpha = 0.08f + glassLabConfig.specularSheen * 0.18f),
                                                accentColor.copy(alpha = 0.06f + glassLabConfig.refractionStrength * 0.16f)
                                            )
                                        )
                                    )
                                    .border(
                                        width = 1.4.dp,
                                        color = Color.White.copy(alpha = 0.12f + glassLabConfig.borderLuminance * 0.45f),
                                        shape = RoundedCornerShape(18.dp)
                                    )
                                    .padding(14.dp)
                            ) {
                                Text(
                                    text = "Live Liquid Glass Preview · Blur ${glassLabConfig.backdropBlurDp.toInt()}dp · Speed ${"%.2f".format(glassLabConfig.motionSpeed)}x",
                                    color = LiquidColors.TextPrimary,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }

                            LabSlider("Refraction Strength", glassLabConfig.refractionStrength, 0f..1f, accentColor) {
                                onUpdateGlassLab(glassLabConfig.copy(refractionStrength = it))
                            }
                            LabSlider("Backdrop Blur (${glassLabConfig.backdropBlurDp.toInt()}dp)", glassLabConfig.backdropBlurDp, 4f..40f, accentColor) {
                                onUpdateGlassLab(glassLabConfig.copy(backdropBlurDp = it))
                            }
                            LabSlider("Specular Sheen", glassLabConfig.specularSheen, 0f..1f, accentColor) {
                                onUpdateGlassLab(glassLabConfig.copy(specularSheen = it))
                            }
                            LabSlider("Border Luminance", glassLabConfig.borderLuminance, 0f..1f, accentColor) {
                                onUpdateGlassLab(glassLabConfig.copy(borderLuminance = it))
                            }
                            LabSlider("Motion Speed (${"%.2f".format(glassLabConfig.motionSpeed)}x)", glassLabConfig.motionSpeed, 0.5f..1.5f, accentColor) {
                                onUpdateGlassLab(glassLabConfig.copy(motionSpeed = it))
                            }
                        }
                    }

                    item {
                        LabCard(title = "Multi-Tier Dark, OLED & Daylight Surfaces", accent = accentColor) {
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SurfaceThemeMode.entries.forEach { mode ->
                                    FilterChip(
                                        selected = surfaceMode == mode,
                                        onClick = { surfaceMode = mode },
                                        label = { Text(mode.label) }
                                    )
                                }
                            }
                        }
                    }

                    item {
                        LabCard(title = "Typography & Kinetic Lyrics Studio", accent = accentColor) {
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TypographyTheme.entries.forEach { t ->
                                    FilterChip(
                                        selected = typographyConfig.theme == t,
                                        onClick = { typographyConfig = typographyConfig.copy(theme = t) },
                                        label = { Text(t.label) }
                                    )
                                }
                            }
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                LyricStageMode.entries.forEach { m ->
                                    FilterChip(
                                        selected = typographyConfig.lyricStageMode == m,
                                        onClick = { typographyConfig = typographyConfig.copy(lyricStageMode = m) },
                                        label = { Text(m.label) }
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Kinetic Audio-Reactive Lyrics", color = LiquidColors.TextPrimary, style = MaterialTheme.typography.bodySmall)
                                Switch(
                                    checked = typographyConfig.kineticLyricsEnabled,
                                    onCheckedChange = { typographyConfig = typographyConfig.copy(kineticLyricsEnabled = it) }
                                )
                            }
                            KineticLyricsStage(config = typographyConfig, accentColor = accentColor)
                        }
                    }

                    item {
                        LabCard(title = "Dynamic Launcher Icons (8 Selectable)", accent = accentColor) {
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                DynamicLauncherIcon.entries.forEach { icon ->
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(14.dp))
                                            .clickable {
                                                selectedIcon = icon
                                                val ok = LauncherIconSwitcher.applyIcon(context, icon)
                                                Toast.makeText(
                                                    context,
                                                    if (ok) "Launcher icon set to ${icon.label}" else "Saved ${icon.label} icon preference",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                            .padding(6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(CircleShape)
                                                .background(Color(icon.swatchHex))
                                                .border(
                                                    width = if (selectedIcon == icon) 2.5.dp else 1.dp,
                                                    color = if (selectedIcon == icon) Color.White else Color.White.copy(alpha = 0.25f),
                                                    shape = CircleShape
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (selectedIcon == icon) {
                                                Icon(Icons.Rounded.Check, null, tint = Color.Black, modifier = Modifier.size(18.dp))
                                            }
                                        }
                                        Spacer(Modifier.height(4.dp))
                                        Text(icon.label, style = MaterialTheme.typography.labelSmall, color = LiquidColors.TextSecondary)
                                    }
                                }
                            }
                        }
                    }

                    item {
                        LabCard(title = "One-Tap UI Profiles", accent = accentColor) {
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                savedProfiles.forEach { preset ->
                                    FilterChip(
                                        selected = activeProfile.id == preset.id,
                                        onClick = {
                                            onApplyProfile(preset)
                                            onUpdateGlassLab(preset.glassLab)
                                            Toast.makeText(context, "Applied '${preset.name}'", Toast.LENGTH_SHORT).show()
                                        },
                                        label = { Text(preset.name) }
                                    )
                                }
                            }
                            Button(
                                onClick = {
                                    val custom = UiProfilePreset(
                                        id = "custom_${System.currentTimeMillis()}",
                                        name = "My Custom Glass #${savedProfiles.size + 1}",
                                        deckSkin = deckSkin,
                                        surfaceMode = surfaceMode,
                                        typography = typographyConfig,
                                        glassLab = glassLabConfig,
                                        scrubber = scrubberStyle,
                                        nowPlaying = nowPlayingConfig
                                    )
                                    onSaveCustomProfile(custom)
                                    onApplyProfile(custom)
                                    Toast.makeText(context, "Saved '${custom.name}' preset", Toast.LENGTH_SHORT).show()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = accentColor, contentColor = Color.Black)
                            ) {
                                Icon(Icons.Rounded.Save, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Save Current Setup as Preset")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LabCard(
    title: String,
    accent: Color,
    content: @Composable () -> Unit
) {
    val cardFill = if (LiquidColors.isLightMode) LiquidColors.SurfaceElevated else Color(0xFF15181F)
    val cardBorder = if (LiquidColors.isLightMode) LiquidColors.GlassBorder.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.06f)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(cardFill)
            .border(0.75.dp, cardBorder, RoundedCornerShape(24.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.1.sp
            ),
            color = accent,
            modifier = Modifier.padding(start = 2.dp)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .background(LiquidColors.GlassBorder.copy(alpha = 0.22f))
        )
        content()
    }
}

@Composable
private fun LabSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accent: Color,
    onChange: (Float) -> Unit
) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = LiquidColors.TextSecondary)
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
        )
    }
}
