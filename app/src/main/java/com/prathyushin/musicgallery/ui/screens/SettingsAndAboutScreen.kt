package com.prathyushin.musicgallery.ui.screens

import android.content.Intent
import android.widget.Toast
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import com.prathyushin.musicgallery.ui.components.MusicGalleryIcons
import android.provider.Settings
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Notifications
import com.prathyushin.musicgallery.data.MusicGalleryNotificationCenter
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prathyushin.musicgallery.AppVersion
import com.prathyushin.musicgallery.R
import com.prathyushin.musicgallery.data.AccentPreset
import com.prathyushin.musicgallery.data.AppCustomization
import com.prathyushin.musicgallery.data.GlassShaderPreset
import com.prathyushin.musicgallery.data.UiDesignStyle
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.data.FeedbackCategory
import com.prathyushin.musicgallery.data.FeedbackReportHelper
import com.prathyushin.musicgallery.data.CornerStyle
import com.prathyushin.musicgallery.data.DuplicateGroup
import com.prathyushin.musicgallery.data.PlayerCoverStyle
import com.prathyushin.musicgallery.data.ScrubberStyle
import com.prathyushin.musicgallery.data.UserRegion
import com.prathyushin.musicgallery.data.WeatherCity
import com.prathyushin.musicgallery.radio.AlgorithmConfig
import com.prathyushin.musicgallery.radio.RadioEngineMode
import com.prathyushin.musicgallery.playback.AudioEffectsState
import com.prathyushin.musicgallery.ui.LiquidColors
import com.prathyushin.musicgallery.ui.typography.TypographyStudioSection
import com.prathyushin.musicgallery.ui.components.ActiveSeason
import com.prathyushin.musicgallery.ui.components.LiquidGlassContainer
import com.prathyushin.musicgallery.ui.components.SeasonPreference
import kotlin.math.cos
import kotlin.math.sin

private enum class SettingsPage {
    HOME,
    APPEARANCE,
    PLAYBACK,
    LIBRARY,
    ALGORITHMS,
    ATMOSPHERE,
    BACKUP,
    NETWORK_AUDIO,
    COMMERCIAL_REMOTES,
    NOTIFICATIONS,
    UPDATES,
    FEEDBACK
}

@Composable
fun SettingsScreen(
    userName: String,
    userRegion: UserRegion,
    activeSeason: ActiveSeason,
    seasonPref: SeasonPreference,
    customization: AppCustomization,
    audioEffects: AudioEffectsState,
    trackCount: Int,
    indexedTrackCount: Int,
    albumCount: Int,
    artistCount: Int,
    algorithmConfig: AlgorithmConfig,
    volumeNormalizationEnabled: Boolean,
    headsetAutoResumeEnabled: Boolean,
    skipSilenceEnabled: Boolean,
    shakeToSkipEnabled: Boolean,
    musicHapticsEnabled: Boolean = false,
    musicHapticsSupported: Boolean = false,
    allFolders: List<String>,
    excludedFolders: Set<String>,
    duplicateGroups: List<DuplicateGroup>,
    tagCleanupStatus: String?,
    accentColor: Color,
    liveWeatherEnabled: Boolean,
    weatherCity: WeatherCity,
    weatherStatusText: String?,
    backupStatusText: String?,
    updateStatusText: String?,
    onBack: () -> Unit,
    onUpdateCustomization: (AppCustomization) -> Unit,
    onSelectSeasonPref: (SeasonPreference) -> Unit,
    onToggleLiveWeather: (Boolean) -> Unit,
    onSelectWeatherCity: (WeatherCity) -> Unit,
    onRefreshLiveWeather: () -> Unit,
    onToggleEqEnabled: (Boolean) -> Unit,
    onBassBoostChange: (Int) -> Unit,
    onVirtualizerChange: (Int) -> Unit,
    onCrossfadeChange: (Int) -> Unit,
    onToggleVolumeNormalization: (Boolean) -> Unit,
    onToggleHeadsetAutoResume: (Boolean) -> Unit,
    onToggleSkipSilence: (Boolean) -> Unit,
    onToggleShakeToSkip: (Boolean) -> Unit,
    onToggleMusicHaptics: (Boolean) -> Unit = {},
    onToggleFolderExcluded: (String) -> Unit,
    onCleanUnknownMetadata: () -> Unit,
    onUpdateAlgorithmConfig: (AlgorithmConfig) -> Unit,
    onRebuildSmartMixes: () -> Unit,
    onRescanLibrary: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onOpenProfile: () -> Unit,
    onCheckUpdates: () -> Unit,
    onPreviewUpdateBubble: () -> Unit,
    onPlayNetworkTracks: (List<Track>, Int) -> Unit = { _, _ -> },
    onOpenAbout: () -> Unit
) {
    var activePage by remember { mutableStateOf(SettingsPage.HOME) }

    AnimatedContent(
        targetState = activePage,
        transitionSpec = { fadeIn(tween(220)).togetherWith(fadeOut(tween(180))) },
        label = "settingsCategoryTransition"
    ) { page ->
        when (page) {
            SettingsPage.HOME -> SettingsHomeList(
                userName = userName,
                userRegion = userRegion,
                activeSeason = activeSeason,
                customization = customization,
                audioEffects = audioEffects,
                algorithmConfig = algorithmConfig,
                trackCount = trackCount,
                accentColor = accentColor,
                updateStatusText = updateStatusText,
                onBack = onBack,
                onNavigate = { activePage = it },
                onOpenProfile = onOpenProfile,
                onOpenAbout = onOpenAbout
            )

            SettingsPage.APPEARANCE -> AppearanceSettingsPage(
                customization = customization,
                accentColor = accentColor,
                onUpdateCustomization = onUpdateCustomization,
                onBack = { activePage = SettingsPage.HOME }
            )

            SettingsPage.PLAYBACK -> PlaybackSettingsPage(
                audioEffects = audioEffects,
                volumeNormalizationEnabled = volumeNormalizationEnabled,
                headsetAutoResumeEnabled = headsetAutoResumeEnabled,
                skipSilenceEnabled = skipSilenceEnabled,
                shakeToSkipEnabled = shakeToSkipEnabled,
                musicHapticsEnabled = musicHapticsEnabled,
                musicHapticsSupported = musicHapticsSupported,
                accentColor = accentColor,
                onToggleEqEnabled = onToggleEqEnabled,
                onBassBoostChange = onBassBoostChange,
                onVirtualizerChange = onVirtualizerChange,
                onCrossfadeChange = onCrossfadeChange,
                onToggleVolumeNormalization = onToggleVolumeNormalization,
                onToggleHeadsetAutoResume = onToggleHeadsetAutoResume,
                onToggleSkipSilence = onToggleSkipSilence,
                onToggleShakeToSkip = onToggleShakeToSkip,
                onToggleMusicHaptics = onToggleMusicHaptics,
                onBack = { activePage = SettingsPage.HOME }
            )

            SettingsPage.LIBRARY -> LibrarySettingsPage(
                trackCount = trackCount,
                albumCount = albumCount,
                artistCount = artistCount,
                allFolders = allFolders,
                excludedFolders = excludedFolders,
                duplicateGroups = duplicateGroups,
                tagCleanupStatus = tagCleanupStatus,
                accentColor = accentColor,
                onToggleFolderExcluded = onToggleFolderExcluded,
                onCleanUnknownMetadata = onCleanUnknownMetadata,
                onRescanLibrary = onRescanLibrary,
                onBack = { activePage = SettingsPage.HOME }
            )

            SettingsPage.ALGORITHMS -> AlgorithmsSettingsPage(
                config = algorithmConfig,
                trackCount = trackCount,
                indexedTrackCount = indexedTrackCount,
                accentColor = accentColor,
                onUpdateConfig = onUpdateAlgorithmConfig,
                onRebuildMixes = onRebuildSmartMixes,
                onBack = { activePage = SettingsPage.HOME }
            )

            SettingsPage.ATMOSPHERE -> AtmosphereSettingsPage(
                seasonPref = seasonPref,
                activeSeason = activeSeason,
                userRegion = userRegion,
                liveWeatherEnabled = liveWeatherEnabled,
                weatherCity = weatherCity,
                weatherStatusText = weatherStatusText,
                accentColor = accentColor,
                onSelectSeasonPref = onSelectSeasonPref,
                onToggleLiveWeather = onToggleLiveWeather,
                onSelectWeatherCity = onSelectWeatherCity,
                onRefreshLiveWeather = onRefreshLiveWeather,
                onOpenProfile = onOpenProfile,
                onBack = { activePage = SettingsPage.HOME }
            )

            SettingsPage.BACKUP -> BackupSettingsPage(
                backupStatusText = backupStatusText,
                accentColor = accentColor,
                onExportBackup = onExportBackup,
                onImportBackup = onImportBackup,
                onBack = { activePage = SettingsPage.HOME }
            )

            SettingsPage.NETWORK_AUDIO -> NetworkAudioSettingsPage(
                accentColor = accentColor,
                onPlayTracks = onPlayNetworkTracks,
                onBack = { activePage = SettingsPage.HOME }
            )

            SettingsPage.COMMERCIAL_REMOTES -> CommercialRemotesSettingsPage(
                accentColor = accentColor,
                onBack = { activePage = SettingsPage.HOME }
            )

            SettingsPage.NOTIFICATIONS -> NotificationsSettingsPage(
                accentColor = accentColor,
                onBack = { activePage = SettingsPage.HOME }
            )

            SettingsPage.UPDATES -> UpdatesSettingsPage(
                updateStatusText = updateStatusText,
                accentColor = accentColor,
                onCheckUpdates = onCheckUpdates,
                onPreviewUpdateBubble = onPreviewUpdateBubble,
                onBack = { activePage = SettingsPage.HOME }
            )

            SettingsPage.FEEDBACK -> FeedbackSettingsPage(
                customization = customization,
                accentColor = accentColor,
                onBack = { activePage = SettingsPage.HOME }
            )
        }
    }
}

@Composable
private fun SettingsHomeList(
    userName: String,
    userRegion: UserRegion,
    activeSeason: ActiveSeason,
    customization: AppCustomization,
    audioEffects: AudioEffectsState,
    algorithmConfig: AlgorithmConfig,
    trackCount: Int,
    accentColor: Color,
    updateStatusText: String?,
    onBack: () -> Unit,
    onNavigate: (SettingsPage) -> Unit,
    onOpenProfile: () -> Unit,
    onOpenAbout: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(LiquidColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 44.dp)
    ) {
        item {
            SettingsPageTopBar(
                title = "Settings",
                subtitle = "Crafted for speed, sound & Liquid Glass",
                onBack = onBack
            )
        }

        item {
            SettingsSectionLabel("DESIGN & PLAYER")
            Spacer(Modifier.height(6.dp))
            SettingsCategoryCard(
                icon = Icons.Rounded.Palette,
                title = "Appearance & Player",
                subtitle = "${customization.accentPreset.label} · ${customization.playerCoverStyle.label}",
                accentColor = accentColor,
                onClick = { onNavigate(SettingsPage.APPEARANCE) }
            )
        }

        item {
            SettingsCategoryCard(
                icon = Icons.Rounded.GraphicEq,
                title = "Audio & Playback",
                subtitle = "EQ ${if (audioEffects.enabled) "On" else "Off"} · Crossfade ${audioEffects.crossfadeSeconds}s",
                accentColor = accentColor,
                onClick = { onNavigate(SettingsPage.PLAYBACK) }
            )
        }

        item {
            Spacer(Modifier.height(4.dp))
            SettingsSectionLabel("LIBRARY & ATMOSPHERE")
            Spacer(Modifier.height(6.dp))
            SettingsCategoryCard(
                icon = Icons.Rounded.LibraryMusic,
                title = "Library & Scanning",
                subtitle = "$trackCount local tracks · Smart-Queue audio indexing",
                accentColor = accentColor,
                onClick = { onNavigate(SettingsPage.LIBRARY) }
            )
        }

        item {
            SettingsCategoryCard(
                icon = Icons.Rounded.Hub,
                title = "Smart Algorithms & Radio",
                subtitle = "${algorithmConfig.radioMode.label} · ${if (algorithmConfig.autoQueueSimilar) "Auto-queue on" else "Manual queue"}",
                accentColor = accentColor,
                onClick = { onNavigate(SettingsPage.ALGORITHMS) }
            )
        }

        item {
            SettingsCategoryCard(
                icon = MusicGalleryIcons.ThemePalette,
                title = "Seasonal & Weather Atmosphere",
                subtitle = if (activeSeason != ActiveSeason.NONE) "Active: ${activeSeason.badge} (${userRegion.label})" else "Ambient effects off",
                accentColor = accentColor,
                onClick = { onNavigate(SettingsPage.ATMOSPHERE) }
            )
        }

        item {
            SettingsCategoryCard(
                icon = Icons.Rounded.Person,
                title = if (userName.isNotBlank()) "Profile · $userName" else "Profile & Region",
                subtitle = userRegion.label,
                accentColor = accentColor,
                onClick = onOpenProfile
            )
        }

        item {
            Spacer(Modifier.height(4.dp))
            SettingsSectionLabel("OPTIONAL NETWORK & SERVERS")
            Spacer(Modifier.height(6.dp))
            SettingsCategoryCard(
                icon = Icons.Rounded.Radio,
                title = "Network Audio & Radio",
                subtitle = "Optional · Navidrome, Jellyfin, Subsonic & Live Radio",
                accentColor = accentColor,
                onClick = { onNavigate(SettingsPage.NETWORK_AUDIO) }
            )
            Spacer(Modifier.height(8.dp))
            SettingsCategoryCard(
                icon = Icons.Rounded.Hub,
                title = "Desktop & Web Companion",
                subtitle = "Optional · LAN Desktop Remote & Foreground Web Video",
                accentColor = accentColor,
                onClick = { onNavigate(SettingsPage.COMMERCIAL_REMOTES) }
            )
        }

        item {
            Spacer(Modifier.height(4.dp))
            SettingsSectionLabel("BACKUP, SYSTEM & ABOUT")
            Spacer(Modifier.height(6.dp))
            SettingsCategoryCard(
                icon = Icons.Rounded.Notifications,
                title = "Notifications",
                subtitle = "Categories, frequency caps & quiet hours",
                accentColor = accentColor,
                onClick = { onNavigate(SettingsPage.NOTIFICATIONS) }
            )
            Spacer(Modifier.height(8.dp))
            SettingsCategoryCard(
                icon = Icons.Rounded.Backup,
                title = "Backup & Restore",
                subtitle = "Export or import favorites, playlists & stats",
                accentColor = accentColor,
                onClick = { onNavigate(SettingsPage.BACKUP) }
            )
        }

        item {
            SettingsCategoryCard(
                icon = Icons.Rounded.SystemUpdate,
                title = "Updates",
                subtitle = updateStatusText ?: "v${AppVersion.NAME} · Check for new releases",
                accentColor = accentColor,
                onClick = { onNavigate(SettingsPage.UPDATES) }
            )
        }

        item {
            SettingsCategoryCard(
                icon = Icons.Rounded.Info,
                title = "About Music Gallery",
                subtitle = "Built by Prathyush & Pranav · v${AppVersion.NAME}",
                accentColor = accentColor,
                onClick = onOpenAbout
            )
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.End
            ) {
                Text(
                    text = "Report a bug or send feedback →",
                    style = MaterialTheme.typography.labelMedium,
                    color = LiquidColors.TextMuted,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onNavigate(SettingsPage.FEEDBACK) }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun AppearanceSettingsPage(
    customization: AppCustomization,
    accentColor: Color,
    onUpdateCustomization: (AppCustomization) -> Unit,
    onBack: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(LiquidColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 44.dp)
    ) {
        item {
            SettingsPageTopBar("Appearance & Player", "Theme, Now Playing style & Home layout", onBack)
        }

        item {
            SettingsGroupCard("UI / UX DESIGN STYLE", accentColor) {
                UiDesignStyle.entries.forEach { design ->
                    Column(modifier = Modifier.fillMaxWidth()) {
                        RadioRow(
                            label = design.label,
                            selected = customization.uiDesignStyle == design,
                            onClick = { onUpdateCustomization(customization.copy(uiDesignStyle = design)) }
                        )
                        Text(
                            text = design.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = LiquidColors.TextSecondary,
                            modifier = Modifier.padding(start = 48.dp, bottom = 6.dp)
                        )
                    }
                }
            }
        }

        item {
            SettingsGroupCard("GLASS INTENSITY", accentColor) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Controls translucency & legibility on floating chrome",
                        style = MaterialTheme.typography.bodySmall,
                        color = LiquidColors.TextSecondary,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "${(customization.glassIntensity * 100).toInt()}%",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = accentColor
                    )
                }
                Slider(
                    value = customization.glassIntensity,
                    onValueChange = { v ->
                        onUpdateCustomization(customization.copy(glassIntensity = v.coerceIn(0.25f, 1.0f)))
                    },
                    valueRange = 0.25f..1.0f,
                    colors = SliderDefaults.colors(
                        thumbColor = accentColor,
                        activeTrackColor = accentColor
                    )
                )
            }
        }

        item {
            SettingsGroupCard("ANIMATED LIQUID GLASS SHADER", accentColor) {
                Text(
                    text = "Live GPU-accelerated AGSL backdrop shaders tuned to your album art & audio.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LiquidColors.TextSecondary,
                    modifier = Modifier.padding(bottom = 10.dp)
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(GlassShaderPreset.entries) { shader ->
                        val selected = customization.glassShaderPreset == shader
                        Column(
                            modifier = Modifier
                                .width(136.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(
                                    if (selected) accentColor.copy(alpha = 0.18f)
                                    else Color.White.copy(alpha = 0.05f)
                                )
                                .border(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) accentColor else Color.White.copy(alpha = 0.12f),
                                    shape = RoundedCornerShape(18.dp)
                                )
                                .clickable {
                                    onUpdateCustomization(customization.copy(glassShaderPreset = shader))
                                }
                                .padding(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Brush.linearGradient(shader.previewColors))
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = shader.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) accentColor else LiquidColors.TextPrimary,
                                maxLines = 1
                            )
                            Text(
                                text = shader.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = LiquidColors.TextSecondary,
                                maxLines = 2
                            )
                        }
                    }
                }
            }
        }

        item {
            SettingsGroupCard("TYPOGRAPHY STUDIO", accentColor) {
                TypographyStudioSection(
                    config = customization.typographyConfig,
                    accentColor = accentColor,
                    onConfigChange = { onUpdateCustomization(customization.copy(typographyConfig = it)) }
                )
            }
        }

        item {
            SettingsGroupCard("NOW PLAYING STYLE", accentColor) {
                PlayerCoverStyle.entries.forEach { style ->
                    RadioRow(
                        label = style.label,
                        selected = customization.playerCoverStyle == style,
                        onClick = { onUpdateCustomization(customization.copy(playerCoverStyle = style)) }
                    )
                }
            }
        }

        item {
            SettingsGroupCard("ACCENT COLOR", accentColor) {
                AccentPreset.entries.forEach { preset ->
                    RadioRow(
                        label = preset.label,
                        selected = customization.accentPreset == preset,
                        onClick = { onUpdateCustomization(customization.copy(accentPreset = preset)) }
                    )
                }
            }
        }

        item {
            SettingsGroupCard("CARD CORNERS & SCRUBBER", accentColor) {
                CornerStyle.entries.forEach { corner ->
                    RadioRow(
                        label = "Corners · ${corner.label}",
                        selected = customization.cornerStyle == corner,
                        onClick = { onUpdateCustomization(customization.copy(cornerStyle = corner)) }
                    )
                }
                Spacer(Modifier.height(6.dp))
                ScrubberStyle.entries.forEach { scrub ->
                    RadioRow(
                        label = "Scrubber · ${scrub.label}",
                        selected = customization.scrubberStyle == scrub,
                        onClick = { onUpdateCustomization(customization.copy(scrubberStyle = scrub)) }
                    )
                }
            }
        }

        item {
            SettingsGroupCard("HOME SCREEN SECTIONS", accentColor) {
                ToggleRow("Smart Mixes", customization.showSmartMixes) {
                    onUpdateCustomization(customization.copy(showSmartMixes = it))
                }
                ToggleRow("Quick Picks", customization.showQuickPicks) {
                    onUpdateCustomization(customization.copy(showQuickPicks = it))
                }
                ToggleRow("Albums Rail", customization.showAlbumsRail) {
                    onUpdateCustomization(customization.copy(showAlbumsRail = it))
                }
                ToggleRow("Recently Added", customization.showRecentlyAdded) {
                    onUpdateCustomization(customization.copy(showRecentlyAdded = it))
                }
            }
        }
    }
}

@Composable
private fun PlaybackSettingsPage(
    audioEffects: AudioEffectsState,
    volumeNormalizationEnabled: Boolean,
    headsetAutoResumeEnabled: Boolean,
    skipSilenceEnabled: Boolean,
    shakeToSkipEnabled: Boolean,
    musicHapticsEnabled: Boolean = false,
    musicHapticsSupported: Boolean = false,
    accentColor: Color,
    onToggleEqEnabled: (Boolean) -> Unit,
    onBassBoostChange: (Int) -> Unit,
    onVirtualizerChange: (Int) -> Unit,
    onCrossfadeChange: (Int) -> Unit,
    onToggleVolumeNormalization: (Boolean) -> Unit,
    onToggleHeadsetAutoResume: (Boolean) -> Unit,
    onToggleSkipSilence: (Boolean) -> Unit,
    onToggleShakeToSkip: (Boolean) -> Unit,
    onToggleMusicHaptics: (Boolean) -> Unit = {},
    onBack: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(LiquidColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 44.dp)
    ) {
        item {
            SettingsPageTopBar("Audio & Playback", "Crossfade, Equalizer & spatial depth", onBack)
        }

        item {
            SettingsGroupCard("EQUALIZER & EFFECTS", accentColor) {
                ToggleRow("Enable Built-in Equalizer", audioEffects.enabled, onToggleEqEnabled)
                Spacer(Modifier.height(10.dp))
                SliderRow(
                    label = "Bass Boost",
                    valueText = "${audioEffects.bassBoostStrength / 10}%",
                    value = audioEffects.bassBoostStrength.toFloat(),
                    range = 0f..1000f,
                    accentColor = accentColor,
                    onValueChange = { onBassBoostChange(it.toInt()) }
                )
                SliderRow(
                    label = "3D Virtualizer",
                    valueText = "${audioEffects.virtualizerStrength / 10}%",
                    value = audioEffects.virtualizerStrength.toFloat(),
                    range = 0f..1000f,
                    accentColor = accentColor,
                    onValueChange = { onVirtualizerChange(it.toInt()) }
                )
            }
        }

        item {
            SettingsGroupCard("TRANSITIONS & COMFORT", accentColor) {
                SliderRow(
                    label = "Audio Crossfade",
                    valueText = if (audioEffects.crossfadeSeconds == 0) "Off" else "${audioEffects.crossfadeSeconds}s",
                    value = audioEffects.crossfadeSeconds.toFloat(),
                    range = 0f..12f,
                    accentColor = accentColor,
                    onValueChange = { onCrossfadeChange(it.toInt()) }
                )
                Spacer(Modifier.height(6.dp))
                ToggleRow(
                    label = "Auto Volume Leveling (RMS)",
                    checked = volumeNormalizationEnabled,
                    onCheckedChange = onToggleVolumeNormalization
                )
                ToggleRow(
                    label = "Bluetooth / Headset Auto-Resume",
                    checked = headsetAutoResumeEnabled,
                    onCheckedChange = onToggleHeadsetAutoResume
                )
                ToggleRow(
                    label = "Skip Silence (Podcasts & Talks)",
                    checked = skipSilenceEnabled,
                    onCheckedChange = onToggleSkipSilence
                )
                ToggleRow(
                    label = "Shake Phone to Skip Track",
                    checked = shakeToSkipEnabled,
                    onCheckedChange = onToggleShakeToSkip
                )
                ToggleRow(
                    label = "Music Haptics (Tactile Audio)",
                    checked = musicHapticsEnabled && musicHapticsSupported,
                    onCheckedChange = { enabled -> if (musicHapticsSupported) onToggleMusicHaptics(enabled) }
                )
                AboutMetaRow(
                    "Haptic Actuator Status",
                    if (musicHapticsSupported) "Android 12+ HapticGenerator Ready" else "Not supported on this handset"
                )
                AboutMetaRow("Sleep Timer Fade", "Smooth 15s fade-out + song-count mode")
            }
        }
    }
}

@Composable
private fun LibrarySettingsPage(
    trackCount: Int,
    albumCount: Int,
    artistCount: Int,
    allFolders: List<String>,
    excludedFolders: Set<String>,
    duplicateGroups: List<DuplicateGroup>,
    tagCleanupStatus: String?,
    accentColor: Color,
    onToggleFolderExcluded: (String) -> Unit,
    onCleanUnknownMetadata: () -> Unit,
    onRescanLibrary: () -> Unit,
    onBack: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(LiquidColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 44.dp)
    ) {
        item {
            SettingsPageTopBar("Library & Scanning", "Local MediaStore & Smart-Queue index", onBack)
        }

        item {
            SettingsGroupCard("OFFLINE LIBRARY OVERVIEW", accentColor) {
                AboutMetaRow("Local Songs", "$trackCount tracks")
                AboutMetaRow("Albums", "$albumCount albums")
                AboutMetaRow("Artists", "$artistCount artists")
                AboutMetaRow("Smart-Queue Filter", "45s – 20m · Excludes voice notes & ringtones")
            }
        }

        if (allFolders.isNotEmpty()) {
            item {
                SettingsGroupCard("INCLUDED FOLDERS (UNCHECK TO HIDE)", accentColor) {
                    allFolders.take(25).forEach { folder ->
                        val shortName = folder.trimEnd('/').substringAfterLast('/').ifBlank { folder }
                        val isIncluded = folder !in excludedFolders
                        ToggleRow(
                            label = shortName,
                            checked = isIncluded,
                            onCheckedChange = { onToggleFolderExcluded(folder) }
                        )
                    }
                }
            }
        }

        item {
            SettingsGroupCard("METADATA HYGIENE", accentColor) {
                AboutMetaRow(
                    "Auto-Fix Unknown Artists",
                    tagCleanupStatus ?: "Parses 'Artist - Title' filenames"
                )
                Spacer(Modifier.height(8.dp))
                LiquidGlassContainer(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .clickable(onClick = onCleanUnknownMetadata),
                    shape = CircleShape
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "Clean Missing Artist Tags",
                            color = accentColor,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }
        }

        item {
            SettingsGroupCard("DUPLICATE TRACK FINDER", accentColor) {
                if (duplicateGroups.isEmpty()) {
                    AboutMetaRow("Library Hygiene", "No duplicate tracks detected")
                } else {
                    val totalReclaimMb = duplicateGroups.sumOf { it.reclaimableBytes } / (1024.0 * 1024.0)
                    AboutMetaRow(
                        "Potential Duplicates",
                        "${duplicateGroups.size} groups · %.1f MB reclaimable".format(totalReclaimMb)
                    )
                    Spacer(Modifier.height(6.dp))
                    duplicateGroups.take(5).forEach { grp ->
                        AboutMetaRow(
                            "${grp.title} (${grp.tracks.size} copies)",
                            grp.artist
                        )
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .clip(CircleShape)
                    .background(accentColor)
                    .clickable(onClick = onRescanLibrary),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Refresh, null, tint = Color.Black, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Rescan Device Audio & Index", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        }
    }
}


@Composable
private fun AlgorithmsSettingsPage(
    config: AlgorithmConfig,
    trackCount: Int,
    indexedTrackCount: Int,
    accentColor: Color,
    onUpdateConfig: (AlgorithmConfig) -> Unit,
    onRebuildMixes: () -> Unit,
    onBack: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(LiquidColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 44.dp)
    ) {
        item {
            SettingsPageTopBar(
                "Smart Algorithms",
                "Similar music ranking, auto-queue & discovery",
                onBack
            )
        }

        item {
            SettingsGroupCard("SIMILAR MUSIC & RADIO ENGINE", accentColor) {
                RadioEngineMode.entries.forEach { mode ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onUpdateConfig(config.copy(radioMode = mode)) }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = config.radioMode == mode,
                            onClick = { onUpdateConfig(config.copy(radioMode = mode)) }
                        )
                        Column(Modifier.weight(1f).padding(start = 6.dp)) {
                            Text(
                                text = mode.label,
                                color = LiquidColors.TextPrimary,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                            )
                            Text(
                                text = mode.subtitle,
                                color = LiquidColors.TextSecondary,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
            }
        }

        item {
            SettingsGroupCard("DIVERSITY & QUEUE BEHAVIOR", accentColor) {
                SliderRow(
                    label = "Artist Spacing Window",
                    valueText = "${config.artistDiversityWindow} tracks",
                    value = config.artistDiversityWindow.toFloat(),
                    range = 2f..8f,
                    accentColor = accentColor,
                    onValueChange = { onUpdateConfig(config.copy(artistDiversityWindow = it.toInt())) }
                )
                Spacer(Modifier.height(6.dp))
                ToggleRow(
                    label = "Auto-Queue Similar Tracks",
                    checked = config.autoQueueSimilar,
                    onCheckedChange = { onUpdateConfig(config.copy(autoQueueSimilar = it)) }
                )
                ToggleRow(
                    label = "Adaptive Skip Learning",
                    checked = config.skipLearningEnabled,
                    onCheckedChange = { onUpdateConfig(config.copy(skipLearningEnabled = it)) }
                )
                ToggleRow(
                    label = "Smooth Energy Transitions",
                    checked = config.smoothEnergyTransitions,
                    onCheckedChange = { onUpdateConfig(config.copy(smoothEnergyTransitions = it)) }
                )
            }
        }

        item {
            SettingsGroupCard("ACOUSTIC INDEX & MIXES", accentColor) {
                AboutMetaRow("Fingerprinted Tracks", "$indexedTrackCount / $trackCount")
                AboutMetaRow("Active Engines", "Sonic Twin · Deep Cuts · Constellation · Energy Arc")
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .clip(CircleShape)
                    .background(accentColor)
                    .clickable(onClick = onRebuildMixes),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Refresh, null, tint = Color.Black, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Rebuild Smart Mixes Now", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun AtmosphereSettingsPage(
    seasonPref: SeasonPreference,
    activeSeason: ActiveSeason,
    userRegion: UserRegion,
    liveWeatherEnabled: Boolean,
    weatherCity: WeatherCity,
    weatherStatusText: String?,
    accentColor: Color,
    onSelectSeasonPref: (SeasonPreference) -> Unit,
    onToggleLiveWeather: (Boolean) -> Unit,
    onSelectWeatherCity: (WeatherCity) -> Unit,
    onRefreshLiveWeather: () -> Unit,
    onOpenProfile: () -> Unit,
    onBack: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(LiquidColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 44.dp)
    ) {
        item {
            SettingsPageTopBar(
                "Seasonal Atmosphere",
                "Active: ${activeSeason.badge.ifBlank { "Off" }} · ${userRegion.label}",
                onBack
            )
        }

        item {
            SettingsGroupCard("LIVE WEATHER SYNC (OPEN-METEO)", accentColor) {
                ToggleRow(
                    label = "Sync Auto Mode with Live Weather",
                    checked = liveWeatherEnabled,
                    onCheckedChange = onToggleLiveWeather
                )
                if (liveWeatherEnabled) {
                    Spacer(Modifier.height(6.dp))
                    AboutMetaRow(
                        label = "Forecast",
                        value = weatherStatusText ?: "Fetching ${weatherCity.label}…"
                    )
                    Spacer(Modifier.height(6.dp))
                    WeatherCity.entries.forEach { city ->
                        RadioRow(
                            label = city.label,
                            selected = weatherCity == city,
                            onClick = { onSelectWeatherCity(city) }
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .clip(CircleShape)
                            .background(accentColor.copy(alpha = 0.22f))
                            .border(1.dp, accentColor.copy(alpha = 0.55f), CircleShape)
                            .clickable(onClick = onRefreshLiveWeather),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Refresh, null, tint = accentColor, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Refresh Weather Now", color = accentColor, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        item {
            SettingsGroupCard("WEATHER & FESTIVAL EFFECTS", accentColor) {
                SeasonPreference.entries.forEach { pref ->
                    RadioRow(
                        label = pref.label,
                        selected = seasonPref == pref,
                        onClick = { onSelectSeasonPref(pref) }
                    )
                }
            }
        }

        item {
            SettingsCategoryCard(
                icon = Icons.Rounded.Person,
                title = "Change Region (Global / India Kerala)",
                subtitle = "Current: ${userRegion.label}",
                accentColor = accentColor,
                onClick = onOpenProfile
            )
        }
    }
}


@Composable
private fun BackupSettingsPage(
    backupStatusText: String?,
    accentColor: Color,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onBack: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(LiquidColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 44.dp)
    ) {
        item {
            SettingsPageTopBar(
                "Backup & Restore",
                "Local JSON snapshot of your library & preferences",
                onBack
            )
        }

        item {
            SettingsGroupCard("WHAT IS INCLUDED", accentColor) {
                AboutMetaRow("Favorites & Playlists", "Included")
                AboutMetaRow("Listening History & Recap", "Included")
                AboutMetaRow("Track Tag Overrides", "Included")
                AboutMetaRow("Theme, Weather & Podcasts", "Included")
                if (!backupStatusText.isNullOrBlank()) {
                    AboutMetaRow("Status", backupStatusText)
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .clip(CircleShape)
                    .background(accentColor)
                    .clickable(onClick = onExportBackup),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.CloudUpload, null, tint = Color.Black, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Export Backup (.json)", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        }

        item {
            LiquidGlassContainer(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clickable(onClick = onImportBackup),
                shape = CircleShape
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.CloudDownload, null, tint = LiquidColors.TextPrimary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Restore from Backup File",
                        color = LiquidColors.TextPrimary,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@Composable
private fun UpdatesSettingsPage(
    updateStatusText: String?,
    accentColor: Color,
    onCheckUpdates: () -> Unit,
    onPreviewUpdateBubble: () -> Unit,
    onBack: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(LiquidColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 44.dp)
    ) {
        item {
            SettingsPageTopBar("Updates", "Remote version.json check", onBack)
        }

        item {
            SettingsGroupCard("CURRENT BUILD", accentColor) {
                AboutMetaRow("Version", "v${AppVersion.NAME}")
                AboutMetaRow("Build Code", "${AppVersion.VERSION_CODE}")
                AboutMetaRow("Status", updateStatusText ?: "Ready to check")
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .clip(CircleShape)
                    .background(accentColor)
                    .clickable(onClick = onCheckUpdates),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.SystemUpdate, null, tint = Color.Black, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Check for Updates Now", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        }

        item {
            LiquidGlassContainer(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clickable(onClick = onPreviewUpdateBubble),
                shape = CircleShape
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "Preview Liquid Glass Update Popup",
                        color = LiquidColors.TextPrimary,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@Composable
fun AboutScreen(
    accentColor: Color,
    onBack: () -> Unit,
    onCheckUpdates: () -> Unit
) {
    val context = LocalContext.current
    var showMoreInfo by remember { mutableStateOf(true) }

    val infinite = rememberInfiniteTransition(label = "aboutGlow")
    val drift by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2).toFloat(),
        animationSpec = infiniteRepeatable(tween(12000, easing = LinearEasing), RepeatMode.Restart),
        label = "aboutOrbit"
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(LiquidColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 44.dp)
    ) {
        item {
            SettingsPageTopBar("About", "Music Gallery · v${AppVersion.NAME}", onBack)
        }

        // Editorial Hero Card inspired by the floating glass poster
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(440.dp)
                    .clip(RoundedCornerShape(36.dp))
                    .background(Color(0xFF12141E))
                    .border(1.2.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(36.dp))
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                accentColor.copy(alpha = 0.42f),
                                Color(0xFF1F2438),
                                Color(0xFF12131B)
                            )
                        )
                    )
                    val cx = size.width * (0.5f + 0.16f * cos(drift))
                    val cy = size.height * (0.42f + 0.08f * sin(drift))
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color.White.copy(alpha = 0.24f), Color.Transparent),
                            center = Offset(cx, cy),
                            radius = size.maxDimension * 0.55f
                        ),
                        center = Offset(cx, cy),
                        radius = size.maxDimension * 0.55f
                    )
                }

                Image(
                    painter = painterResource(id = R.drawable.music_gallery_logo),
                    contentDescription = "Music Gallery Logo",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .fillMaxWidth(0.76f)
                        .padding(bottom = 18.dp)
                )

                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(148.dp)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color(0xCC0D0E14),
                                    Color(0xEE0B0C11)
                                )
                            )
                        )
                )

                Column(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 26.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Music Gallery",
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.5).sp
                        ),
                        color = Color.White
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "v${AppVersion.NAME} · ${AppVersion.RELEASE_TITLE}",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.80f)
                    )
                }

                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 20.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(accentColor.copy(alpha = 0.28f))
                                .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "P&P",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = Color.White
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Built by Prathyush & Pranav",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = Color.White
                            )
                            Text(
                                text = "Offline-first · Crafted with care",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.72f)
                            )
                        }
                    }

                    Spacer(Modifier.width(8.dp))

                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.White)
                            .clickable { showMoreInfo = !showMoreInfo }
                            .padding(horizontal = 15.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            tint = Color.Black,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (showMoreInfo) "Less Info" else "More Info",
                            color = Color.Black,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }
        }

        item {
            AnimatedVisibility(
                visible = showMoreInfo,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    LiquidGlassContainer(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(26.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "ABOUT THIS APP",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    letterSpacing = 0.2.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = accentColor
                            )
                            Text(
                                text = "Music Gallery is an offline-first Android music player and dedicated Podcast Studio crafted by Prathyush and Pranav. Designed around a tactile Liquid Glass interface, it pairs Media3 playback, a 5-band Equalizer, and seasonal atmosphere with an on-device Smart Radio, Mood & Weather mixes, and a full Yearly Wrap-Up—all running locally without ads or cloud lock-in.",
                                style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
                                color = LiquidColors.TextPrimary.copy(alpha = 0.90f)
                            )
                        }
                    }

                    LiquidGlassContainer(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AboutMetaRow("Creators", "Prathyush & Pranav")
                            AboutMetaRow("Version", "v${AppVersion.NAME} (Build ${AppVersion.VERSION_CODE})")
                            AboutMetaRow("Audio Engine", "AndroidX Media3 · ExoPlayer")
                            AboutMetaRow("Storage", "100% Offline SQLite")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        LiquidGlassContainer(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clickable {
                                    val intent = Intent(
                                        Intent.ACTION_VIEW,
                                        Uri.parse("https://github.com/prathyushin/MusicGallery")
                                    )
                                    runCatching { context.startActivity(intent) }
                                },
                            shape = CircleShape
                        ) {
                            Row(
                                Modifier.fillMaxSize(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Code, null, tint = LiquidColors.TextPrimary, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("GitHub", color = LiquidColors.TextPrimary, fontWeight = FontWeight.SemiBold)
                            }
                        }

                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(CircleShape)
                                .background(accentColor)
                                .clickable(onClick = onCheckUpdates),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.SystemUpdate, null, tint = Color.Black, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Check Update", color = Color.Black, fontWeight = FontWeight.Bold)
                        }
                    }

                    Text(
                        text = "Built by Prathyush & Pranav",
                        style = MaterialTheme.typography.labelSmall,
                        color = LiquidColors.TextSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsPageTopBar(
    title: String,
    subtitle: String,
    onBack: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = LiquidColors.TextPrimary)
        }
        Spacer(Modifier.width(4.dp))
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = LiquidColors.TextPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = LiquidColors.TextSecondary
            )
        }
    }
}

@Composable
private fun SettingsSectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.2.sp, fontWeight = FontWeight.Bold),
        color = LiquidColors.TextSecondary,
        modifier = Modifier.padding(start = 4.dp)
    )
}

@Composable
private fun SettingsCategoryCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accentColor: Color,
    onClick: () -> Unit
) {
    LiquidGlassContainer(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(24.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(24.dp)
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = LiquidColors.TextPrimary
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = LiquidColors.TextSecondary
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = LiquidColors.TextSecondary
            )
        }
    }
}

@Composable
private fun SettingsGroupCard(
    title: String,
    accentColor: Color,
    content: @Composable () -> Unit
) {
    LiquidGlassContainer(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.2.sp, fontWeight = FontWeight.Bold),
                color = accentColor
            )
            content()
        }
    }
}

@Composable
private fun RadioRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Text(label, color = LiquidColors.TextPrimary, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = LiquidColors.TextPrimary, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accentColor: Color,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = LiquidColors.TextPrimary, style = MaterialTheme.typography.bodyMedium)
            Text(valueText, color = accentColor, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = accentColor,
                activeTrackColor = accentColor,
                inactiveTrackColor = Color.White.copy(alpha = 0.16f)
            )
        )
    }
}

@Composable
private fun AboutMetaRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = LiquidColors.TextSecondary)
        Text(value, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = LiquidColors.TextPrimary)
    }
}


@Composable
private fun FeedbackSettingsPage(
    customization: AppCustomization,
    accentColor: Color,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var category by remember { mutableStateOf(FeedbackCategory.BUG_CRASH) }
    var message by remember { mutableStateOf("") }
    var contact by remember { mutableStateOf("") }
    var includeDiagnostics by remember { mutableStateOf(true) }
    var lastCrash by remember { mutableStateOf(FeedbackReportHelper.getLastCrashReport(context)) }
    var isSubmitting by remember { mutableStateOf(false) }
    var submitError by remember { mutableStateOf<String?>(null) }
    var submittedReportId by remember { mutableStateOf<String?>(null) }
    val onAccent = LiquidColors.contentOnAccent(accentColor)
    val serviceConfigured = FeedbackReportHelper.isSubmissionConfigured()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(LiquidColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 48.dp)
    ) {
        item {
            SettingsPageTopBar("Feedback & Bug Report", "Private Music Gallery support", onBack)
        }

        item {
            SettingsGroupCard("REPORT TYPE", accentColor) {
                FeedbackCategory.entries.forEach { option ->
                    RadioRow(
                        label = option.label,
                        selected = category == option,
                        onClick = { category = option }
                    )
                }
            }
        }

        item {
            SettingsGroupCard("YOUR MESSAGE", accentColor) {
                OutlinedTextField(
                    value = message,
                    onValueChange = {
                        message = it.take(4_000)
                        submitError = null
                        submittedReportId = null
                    },
                    placeholder = {
                        Text(
                            "Describe what happened and what you expected…",
                            color = LiquidColors.TextMuted
                        )
                    },
                    minLines = 4,
                    maxLines = 8,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = LiquidColors.TextPrimary,
                        unfocusedTextColor = LiquidColors.TextPrimary,
                        focusedBorderColor = accentColor,
                        unfocusedBorderColor = Color(0x337394AC),
                        cursorColor = accentColor
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "${message.length}/4000",
                    style = MaterialTheme.typography.labelSmall,
                    color = LiquidColors.TextMuted,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.End
                )
            }
        }

        item {
            SettingsGroupCard("OPTIONAL REPLY CONTACT", accentColor) {
                OutlinedTextField(
                    value = contact,
                    onValueChange = { contact = it.take(254); submitError = null },
                    placeholder = { Text("Email address (optional)", color = LiquidColors.TextMuted) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = LiquidColors.TextPrimary,
                        unfocusedTextColor = LiquidColors.TextPrimary,
                        focusedBorderColor = accentColor,
                        unfocusedBorderColor = Color(0x337394AC),
                        cursorColor = accentColor
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    "Only provide this if you would like the developer to be able to reply. No account is needed.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LiquidColors.TextSecondary
                )
            }
        }

        item {
            SettingsGroupCard("DIAGNOSTICS (OPTIONAL)", accentColor) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(
                            text = "Include device info & saved crash log",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = LiquidColors.TextPrimary
                        )
                        Text(
                            text = if (lastCrash != null) {
                                "A local crash summary is available to attach"
                            } else {
                                "App version, Android version, device model and theme"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = LiquidColors.TextSecondary
                        )
                    }
                    Switch(
                        checked = includeDiagnostics,
                        onCheckedChange = { includeDiagnostics = it }
                    )
                }
                if (lastCrash != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Clear saved crash log",
                        style = MaterialTheme.typography.labelSmall,
                        color = LiquidColors.TextMuted,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                FeedbackReportHelper.clearLastCrashReport(context)
                                lastCrash = null
                            }
                            .padding(vertical = 4.dp)
                    )
                }
                Text(
                    "Nothing is sent until you tap Send report. Your music library and audio files are never attached.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LiquidColors.TextSecondary
                )
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (serviceConfigured && !isSubmitting && message.trim().length >= 8) accentColor else Color(0xFF344554))
                        .clickable(enabled = serviceConfigured && !isSubmitting && message.trim().length >= 8) {
                            submitError = null
                            scope.launch {
                                isSubmitting = true
                                try {
                                    val reportId = FeedbackReportHelper.submitReport(
                                        category = category,
                                        userMessage = message,
                                        contact = contact,
                                        includeDiagnostics = includeDiagnostics,
                                        customization = customization,
                                        lastCrash = if (includeDiagnostics) lastCrash else null
                                    )
                                    submittedReportId = reportId
                                    message = ""
                                    if (includeDiagnostics && lastCrash != null) {
                                        FeedbackReportHelper.clearLastCrashReport(context)
                                        lastCrash = null
                                    }
                                } catch (error: Exception) {
                                    submitError = error.message ?: "Could not send your report. Please try again."
                                } finally {
                                    isSubmitting = false
                                }
                            }
                        }
                        .padding(vertical = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = when {
                            isSubmitting -> "Sending report…"
                            !serviceConfigured -> "Reporting service not configured"
                            else -> "Send report"
                        },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = onAccent
                    )
                }
                if (!serviceConfigured) {
                    Text(
                        "Online reporting will be enabled when the Music Gallery support server is deployed.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LiquidColors.TextSecondary
                    )
                }
                submitError?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = Color(0xFFFF9B9B))
                }
                submittedReportId?.let {
                    SettingsGroupCard("REPORT RECEIVED", accentColor) {
                        Text("Thank you. Your report reached Music Gallery support.", color = LiquidColors.TextPrimary)
                        Text("Reference: $it", color = accentColor, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun NotificationsSettingsPage(
    accentColor: Color,
    onBack: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var prefs by remember { mutableStateOf(MusicGalleryNotificationCenter.loadPreferences(context)) }
    val hasSystemPermission = remember(context) {
        MusicGalleryNotificationCenter.hasNotificationPermission(context)
    }

    fun updatePrefs(updated: com.prathyushin.musicgallery.data.NotificationPreferences) {
        prefs = updated
        MusicGalleryNotificationCenter.savePreferences(context, updated)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 165.dp)
    ) {
        item {
            SettingsPageTopBar(
                title = "Notifications",
                subtitle = "Choose what Music Gallery can notify you about",
                onBack = onBack
            )
        }

        item {
            SettingsGroupCard("System permission & channels", accentColor) {
                Text(
                    text = if (hasSystemPermission) {
                        "Android notifications are enabled. Each category uses its own Android channel."
                    } else {
                        "Notifications are currently blocked in Android settings."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = LiquidColors.TextSecondary
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Open Android notification settings",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = accentColor,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                            }
                            runCatching { context.startActivity(intent) }
                        }
                        .padding(vertical = 6.dp)
                )
            }
        }

        item {
            SettingsGroupCard("Categories", accentColor) {
                NotificationToggleRow(
                    title = "New music and releases",
                    subtitle = "New additions and artist releases · Max 2 per week",
                    checked = prefs.newMusicEnabled,
                    onCheckedChange = { updatePrefs(prefs.copy(newMusicEnabled = it)) }
                )
                NotificationToggleRow(
                    title = "Music recommendations",
                    subtitle = "Optional playlist and discovery suggestions · Max 1 per week",
                    checked = prefs.recommendationsEnabled,
                    onCheckedChange = { updatePrefs(prefs.copy(recommendationsEnabled = it)) }
                )
                NotificationToggleRow(
                    title = "App updates",
                    subtitle = "New features and security updates · Only when relevant",
                    checked = prefs.appUpdatesEnabled,
                    onCheckedChange = { updatePrefs(prefs.copy(appUpdatesEnabled = it)) }
                )
                NotificationToggleRow(
                    title = "Download notifications",
                    subtitle = "Download completion, errors, and library updates · Immediate",
                    checked = prefs.downloadsEnabled,
                    onCheckedChange = { updatePrefs(prefs.copy(downloadsEnabled = it)) }
                )
                NotificationToggleRow(
                    title = "Listening insights",
                    subtitle = "Monthly on-device listening summaries · Once per month",
                    checked = prefs.listeningInsightsEnabled,
                    onCheckedChange = { updatePrefs(prefs.copy(listeningInsightsEnabled = it)) }
                )
                NotificationToggleRow(
                    title = "Announcements",
                    subtitle = "Occasional important news from Music Gallery",
                    checked = prefs.announcementsEnabled,
                    onCheckedChange = { updatePrefs(prefs.copy(announcementsEnabled = it)) }
                )
            }
        }

        item {
            SettingsGroupCard("Quiet hours", accentColor) {
                NotificationToggleRow(
                    title = "Quiet hours (10:00 PM – 8:00 AM)",
                    subtitle = "Pauses non-urgent alerts overnight. Active downloads still notify immediately.",
                    checked = prefs.quietHoursEnabled,
                    onCheckedChange = { updatePrefs(prefs.copy(quietHoursEnabled = it)) }
                )
            }
        }

        item {
            SettingsGroupCard("Playback controls", accentColor) {
                Text(
                    text = "Lock-screen and shade playback controls stay active through Android's media notification system even if you turn off all categories above.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LiquidColors.TextSecondary
                )
            }
        }
    }
}

@Composable
private fun NotificationToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        ) {
            Text(
                text = title,
                color = LiquidColors.TextPrimary,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
            )
            Text(
                text = subtitle,
                color = LiquidColors.TextSecondary,
                style = MaterialTheme.typography.bodySmall
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
