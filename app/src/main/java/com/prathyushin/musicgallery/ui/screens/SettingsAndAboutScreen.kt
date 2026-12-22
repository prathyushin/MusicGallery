package com.prathyushin.musicgallery.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import java.util.Locale
import com.prathyushin.musicgallery.data.SessionStore
import com.prathyushin.musicgallery.data.ProfileAvatarStore
import android.os.Build
import android.os.FileObserver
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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import com.prathyushin.musicgallery.ui.components.MusicGalleryIcons
import android.provider.Settings
import com.prathyushin.musicgallery.aod.AodPlayerActivity
import com.prathyushin.musicgallery.playback.SleepTimerLiveUpdate
import androidx.compose.material.icons.rounded.Backup
import com.prathyushin.musicgallery.data.MusicGalleryNotificationCenter
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SpatialAudio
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import com.prathyushin.musicgallery.data.UpdatePromptState
import com.prathyushin.musicgallery.radio.AlgorithmConfig
import com.prathyushin.musicgallery.radio.RadioEngineMode
import com.prathyushin.musicgallery.playback.AudioEffectsState
import com.prathyushin.musicgallery.ui.LiquidColors
import com.prathyushin.musicgallery.ui.motion.tactilePress
import com.prathyushin.musicgallery.ui.components.ActiveSeason
import com.prathyushin.musicgallery.ui.components.LiquidGlassContainer
import com.prathyushin.musicgallery.ui.components.LiquidEclipseThemeToggle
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
    lockScreenPlayerEnabled: Boolean = true,
    musicHapticsEnabled: Boolean = false,
    musicHapticsSupported: Boolean = false,
    allFolders: List<String>,
    excludedFolders: Set<String>,
    duplicateGroups: List<DuplicateGroup>,
    tagCleanupStatus: String?,
    accentColor: Color,
    liveWeatherEnabled: Boolean,
    hasLocationPermission: Boolean = false,
    weatherStatusText: String?,
    backupStatusText: String?,
    updateStatusText: String?,
    availableUpdate: UpdatePromptState? = null,
    onBack: () -> Unit,
    onUpdateCustomization: (AppCustomization) -> Unit,
    onSelectSeasonPref: (SeasonPreference) -> Unit,
    onToggleLiveWeather: (Boolean) -> Unit,
    onRequestLocationPermission: () -> Unit = {},
    onRefreshLiveWeather: () -> Unit,
    onToggleEqEnabled: (Boolean) -> Unit,
    onBassBoostChange: (Int) -> Unit,
    onVirtualizerChange: (Int) -> Unit,
    onCrossfadeChange: (Int) -> Unit,
    onToggleVolumeNormalization: (Boolean) -> Unit,
    onToggleHeadsetAutoResume: (Boolean) -> Unit,
    onToggleSkipSilence: (Boolean) -> Unit,
    onToggleShakeToSkip: (Boolean) -> Unit,
    onToggleLockScreenPlayer: (Boolean) -> Unit = {},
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
    onDownloadUpdate: (String) -> Unit = {},
    onPlayNetworkTracks: (List<Track>, Int) -> Unit = { _, _ -> },
    onOpenStudioHub: () -> Unit = {},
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
                onOpenStudioHub = onOpenStudioHub,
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
                lockScreenPlayerEnabled = lockScreenPlayerEnabled,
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
                onToggleLockScreenPlayer = onToggleLockScreenPlayer,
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
                hasLocationPermission = hasLocationPermission,
                weatherStatusText = weatherStatusText,
                accentColor = accentColor,
                onSelectSeasonPref = onSelectSeasonPref,
                onToggleLiveWeather = onToggleLiveWeather,
                onRequestLocationPermission = onRequestLocationPermission,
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

            SettingsPage.UPDATES -> UpdatesSettingsPage(
                updateStatusText = updateStatusText,
                availableUpdate = availableUpdate,
                accentColor = accentColor,
                onCheckUpdates = onCheckUpdates,
                onDownloadUpdate = onDownloadUpdate,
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
    onOpenStudioHub: () -> Unit,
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
                subtitle = "",
                onBack = onBack
            )
        }

        item {
            SettingsProfileHeroHeader(
                userName = userName,
                userRegion = userRegion,
                trackCount = trackCount,
                accentColor = accentColor,
                onOpenProfile = onOpenProfile
            )
        }

        item {
            SettingsSectionLabel("Design & Player")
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
            SettingsCategoryCard(
                icon = Icons.Rounded.SpatialAudio,
                title = "Liquid Studio",
                subtitle = "4-Stem remix, Auracast, Spatial Audio & LAN sync",
                accentColor = accentColor,
                onClick = onOpenStudioHub
            )
        }

        item {
            SettingsSectionLabel("Library & Atmosphere")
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
            SettingsSectionLabel("Optional Network & Servers")
            SettingsCategoryCard(
                icon = Icons.Rounded.Radio,
                title = "Network Audio & Radio",
                subtitle = "Optional · Navidrome, Jellyfin, Subsonic & Live Radio",
                accentColor = accentColor,
                onClick = { onNavigate(SettingsPage.NETWORK_AUDIO) }
            )
        }

        item {
            SettingsCategoryCard(
                icon = Icons.Rounded.Hub,
                title = "Desktop & Web Companion",
                subtitle = "Optional · LAN Desktop Remote & Foreground Web Video",
                accentColor = accentColor,
                onClick = { onNavigate(SettingsPage.COMMERCIAL_REMOTES) }
            )
        }

        item {
            SettingsSectionLabel("Backup, System & About")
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
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .tactilePress(pressedScale = 0.97f) { onNavigate(SettingsPage.FEEDBACK) }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Report a bug or send feedback",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                        color = LiquidColors.TextMuted,
                        textAlign = TextAlign.Center
                    )
                }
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
            SettingsGroupCard("Theme Mode", accentColor) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (customization.isLightMode) "White Mode" else "Dark Mode",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = LiquidColors.TextPrimary
                        )
                        Text(
                            text = "Tap or slide the Liquid Glass eclipse switch",
                            style = MaterialTheme.typography.bodySmall,
                            color = LiquidColors.TextSecondary
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    LiquidEclipseThemeToggle(
                        isDarkMode = !customization.isLightMode,
                        onToggle = { dark ->
                            onUpdateCustomization(customization.copy(isLightMode = !dark))
                        }
                    )
                }
            }
        }

        item {
            SettingsGroupCard("UI & Design Style", accentColor) {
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
            SettingsGroupCard("Glass Intensity", accentColor) {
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
            SettingsGroupCard("Animated Liquid Glass Shader", accentColor) {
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
            SettingsGroupCard("Now Playing Style", accentColor) {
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
            SettingsGroupCard("Accent Color", accentColor) {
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
            SettingsGroupCard("Card Corners & Scrubber", accentColor) {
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
            SettingsGroupCard("Home Screen Sections", accentColor) {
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
    lockScreenPlayerEnabled: Boolean = true,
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
    onToggleLockScreenPlayer: (Boolean) -> Unit = {},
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
            SettingsGroupCard("Equalizer & Effects", accentColor) {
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
            SettingsGroupCard("Transitions & Comfort", accentColor) {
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
                    label = "Full-Screen Lock Screen Player",
                    checked = lockScreenPlayerEnabled,
                    onCheckedChange = onToggleLockScreenPlayer
                )
                LockScreenAndAodWizardSection()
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
            SettingsGroupCard("Offline Library Overview", accentColor) {
                AboutMetaRow("Local Songs", "$trackCount tracks")
                AboutMetaRow("Albums", "$albumCount albums")
                AboutMetaRow("Artists", "$artistCount artists")
                AboutMetaRow("Smart-Queue Filter", "45s – 20m · Excludes voice notes & ringtones")
            }
        }

        if (allFolders.isNotEmpty()) {
            item {
                SettingsGroupCard("Included Folders (Uncheck to Hide)", accentColor) {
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
            SettingsGroupCard("Metadata Hygiene", accentColor) {
                AboutMetaRow(
                    "Auto-Fix Unknown Artists",
                    tagCleanupStatus ?: "Parses filenames & searches online by song title"
                )
                Spacer(Modifier.height(8.dp))
                LiquidGlassContainer(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clickable(onClick = onCleanUnknownMetadata),
                    shape = CircleShape
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "Find & Fix Missing Artists Online",
                            color = accentColor,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        item {
            SettingsGroupCard("Duplicate Track Finder", accentColor) {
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
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = grp.title,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = LiquidColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${grp.artist} · ${grp.tracks.size} copies",
                                style = MaterialTheme.typography.labelSmall,
                                color = LiquidColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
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
            SettingsGroupCard("Similar Music & Radio Engine", accentColor) {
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
            SettingsGroupCard("Diversity & Queue Behavior", accentColor) {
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
            SettingsGroupCard("Acoustic Index & Mixes", accentColor) {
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
    hasLocationPermission: Boolean,
    weatherStatusText: String?,
    accentColor: Color,
    onSelectSeasonPref: (SeasonPreference) -> Unit,
    onToggleLiveWeather: (Boolean) -> Unit,
    onRequestLocationPermission: () -> Unit,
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
            SettingsGroupCard("Live Weather Sync (Automatic Location)", accentColor) {
                ToggleRow(
                    label = "Sync Auto Mode with Live Weather",
                    checked = liveWeatherEnabled,
                    onCheckedChange = onToggleLiveWeather
                )
                if (liveWeatherEnabled) {
                    Spacer(Modifier.height(6.dp))
                    AboutMetaRow(
                        label = "Location",
                        value = if (hasLocationPermission) "Accurate Device Location" else "Automatic (IP Address)"
                    )
                    Spacer(Modifier.height(4.dp))
                    AboutMetaRow(
                        label = "Forecast",
                        value = weatherStatusText ?: "Detecting your location…"
                    )
                    if (!hasLocationPermission) {
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(42.dp)
                                .clip(CircleShape)
                                .background(LiquidColors.SurfaceElevated)
                                .border(1.dp, LiquidColors.GlassBorder, CircleShape)
                                .clickable(onClick = onRequestLocationPermission),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Allow Accurate Location",
                                color = LiquidColors.TextPrimary,
                                fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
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
            SettingsGroupCard("Current Season & Weather Effect", accentColor) {
                val isEffectOn = seasonPref != SeasonPreference.OFF
                val currentLabel = activeSeason.badge.ifBlank { "Auto" }
                ToggleRow(
                    label = if (isEffectOn) "$currentLabel Atmosphere (On)" else "Seasonal & Weather Atmosphere (Off)",
                    checked = isEffectOn,
                    onCheckedChange = { enabled ->
                        onSelectSeasonPref(if (enabled) SeasonPreference.AUTO else SeasonPreference.OFF)
                    }
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Automatically matches today's real season and live local weather. You can only turn the current atmosphere on or off.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LiquidColors.TextSecondary
                )
            }
        }

        item {
            SettingsCategoryCard(
                icon = Icons.Rounded.Person,
                title = "Change Region (Global / India)",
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
            SettingsGroupCard("What Is Included", accentColor) {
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
    availableUpdate: UpdatePromptState?,
    accentColor: Color,
    onCheckUpdates: () -> Unit,
    onDownloadUpdate: (String) -> Unit,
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
            SettingsPageTopBar("Updates", "Background checks & notifications", onBack)
        }

        item {
            SettingsGroupCard("Current Build", accentColor) {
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

        if (availableUpdate != null) {
            item {
                LiquidGlassContainer(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clickable { onDownloadUpdate(availableUpdate.downloadUrl) },
                    shape = CircleShape
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "Download v${availableUpdate.latestVersionName}",
                            color = accentColor,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AboutScreen(
    accentColor: Color,
    updateStatusText: String? = null,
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
                        .fillMaxWidth()
                        .padding(top = 26.dp, start = 24.dp, end = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Music Gallery",
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.5).sp
                        ),
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "v${AppVersion.NAME} · Liquid Glass",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.80f),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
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
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Prathyush & Pranav",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Offline-first · Crafted with care",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.72f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.White)
                            .clickable { showMoreInfo = !showMoreInfo }
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (showMoreInfo) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = Color.Black,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (showMoreInfo) "Less Info" else "More Info",
                            color = Color.Black,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            softWrap = false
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

                    if (!updateStatusText.isNullOrBlank()) {
                        Text(
                            text = updateStatusText,
                            style = MaterialTheme.typography.labelMedium,
                            color = accentColor
                        )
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
private fun SettingsProfileHeroHeader(
    userName: String,
    userRegion: UserRegion,
    trackCount: Int,
    accentColor: Color,
    onOpenProfile: () -> Unit
) {
    val context = LocalContext.current
    var avatarBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var userBio by remember { mutableStateOf(SessionStore(context).getUserBio()) }
    var refreshTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(refreshTick, userName, userRegion) {
        avatarBitmap = ProfileAvatarStore.loadAvatarBitmap(context)
        userBio = SessionStore(context).getUserBio()
    }

    DisposableEffect(context) {
        val dir = context.filesDir
        val mask = FileObserver.CLOSE_WRITE or FileObserver.MOVED_TO or FileObserver.DELETE
        @Suppress("DEPRECATION")
        val observer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            object : FileObserver(dir, mask) {
                override fun onEvent(event: Int, path: String?) {
                    if (path == null || path.contains("private_profile_avatar")) {
                        refreshTick++
                    }
                }
            }
        } else {
            object : FileObserver(dir.absolutePath, mask) {
                override fun onEvent(event: Int, path: String?) {
                    if (path == null || path.contains("private_profile_avatar")) {
                        refreshTick++
                    }
                }
            }
        }
        runCatching { observer.startWatching() }
        onDispose { runCatching { observer.stopWatching() } }
    }

    val displayName = userName.trim().ifBlank { "Set up your profile" }
    val initialChar = userName.trim().firstOrNull()?.uppercaseChar()?.toString()
    val hasProfileDetails = avatarBitmap != null || userName.isNotBlank()

    LiquidGlassContainer(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {}
            .tactilePress(pressedScale = 0.985f) {
                onOpenProfile()
                refreshTick++
            },
        shape = RoundedCornerShape(28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(92.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                accentColor.copy(alpha = 0.28f),
                                accentColor.copy(alpha = 0.08f)
                            )
                        )
                    )
                    .border(
                        width = 1.5.dp,
                        brush = Brush.linearGradient(
                            colors = listOf(
                                accentColor.copy(alpha = 0.80f),
                                Color.White.copy(alpha = 0.45f),
                                accentColor.copy(alpha = 0.35f)
                            )
                        ),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                val bmp = avatarBitmap
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                    )
                } else if (initialChar != null) {
                    Text(
                        text = initialChar,
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        color = accentColor,
                        textAlign = TextAlign.Center
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Person,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(40.dp)
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            Text(
                text = displayName,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = LiquidColors.TextPrimary,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            if (userBio.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = userBio,
                    style = MaterialTheme.typography.bodySmall,
                    color = LiquidColors.TextSecondary,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.height(4.dp))

            Text(
                text = "${userRegion.label} · $trackCount local tracks",
                style = MaterialTheme.typography.labelMedium,
                color = LiquidColors.TextMuted,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(Modifier.height(14.dp))

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(accentColor.copy(alpha = 0.14f))
                    .border(
                        width = 1.dp,
                        color = accentColor.copy(alpha = 0.34f),
                        shape = RoundedCornerShape(999.dp)
                    )
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = if (hasProfileDetails) "Edit Profile" else "Add Photo & Profile",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = accentColor
                )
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
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(top = 2.dp, bottom = 6.dp)
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier.align(Alignment.CenterStart)
        ) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = LiquidColors.TextPrimary)
        }
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 52.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = LiquidColors.TextPrimary,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = LiquidColors.TextSecondary,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SettingsSectionLabel(text: String) {
    val railColor = LiquidColors.GlassBorder.copy(alpha = 0.65f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .height(1.dp)
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(Color.Transparent, railColor)
                    )
                )
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.15.sp
            ),
            color = LiquidColors.TextSecondary,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 14.dp)
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(1.dp)
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(railColor, Color.Transparent)
                    )
                )
        )
    }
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
            .semantics(mergeDescendants = true) {}
            .tactilePress(pressedScale = 0.98f, onClick = onClick),
        shape = RoundedCornerShape(24.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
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
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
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
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.1.sp
                ),
                color = accentColor,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 2.dp)
                    .height(1.dp)
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                LiquidColors.GlassBorder.copy(alpha = 0.45f),
                                Color.Transparent
                            )
                        )
                    )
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
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = LiquidColors.TextPrimary,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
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
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                color = LiquidColors.TextPrimary,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = valueText,
                color = accentColor,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum"
                ),
                maxLines = 1,
                softWrap = false
            )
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
    val stacked = value.length > 24 || (label.length + value.length) > 36
    if (stacked) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = LiquidColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                color = LiquidColors.TextPrimary,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
    } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = LiquidColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum"
                ),
                color = LiquidColors.TextPrimary,
                textAlign = TextAlign.End,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}


@Composable
private fun FeedbackSettingsPage(
    customization: AppCustomization,
    accentColor: Color,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var category by remember { mutableStateOf(FeedbackCategory.BUG_CRASH) }
    var message by remember { mutableStateOf("") }
    var includeDiagnostics by remember { mutableStateOf(true) }
    var lastCrash by remember { mutableStateOf(FeedbackReportHelper.getLastCrashReport(context)) }
    val onAccent = LiquidColors.contentOnAccent(accentColor)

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
            SettingsPageTopBar("Feedback & Bug Report", "Send directly to the developer", onBack)
        }

        item {
            SettingsGroupCard("Report Type", accentColor) {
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
            SettingsGroupCard("Your Message", accentColor) {
                OutlinedTextField(
                    value = message,
                    onValueChange = { message = it },
                    placeholder = {
                        Text(
                            "Describe the bug, crash, or feature you'd love to see…",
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
            }
        }

        item {
            SettingsGroupCard("Diagnostics (Optional)", accentColor) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(
                            text = "Include device info & crash log",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = LiquidColors.TextPrimary
                        )
                        Text(
                            text = if (lastCrash != null) {
                                "Recent crash log captured on ${lastCrash!!.first}"
                            } else {
                                "App version, Android version & theme mode only"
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
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(accentColor)
                        .clickable {
                            val uri = FeedbackReportHelper.buildGitHubIssueUri(
                                category = category,
                                userMessage = message,
                                includeDiagnostics = includeDiagnostics,
                                customization = customization,
                                lastCrash = lastCrash
                            )
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                        }
                        .padding(vertical = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Submit on GitHub Issues",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = onAccent
                    )
                }

                LiquidGlassContainer(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            val intent = FeedbackReportHelper.buildShareReportIntent(
                                category = category,
                                userMessage = message,
                                includeDiagnostics = includeDiagnostics,
                                customization = customization,
                                lastCrash = lastCrash
                            )
                            runCatching { context.startActivity(intent) }
                        },
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Share Diagnostic Report",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = LiquidColors.TextPrimary
                        )
                    }
                }

                LiquidGlassContainer(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            val body = FeedbackReportHelper.buildReportBody(
                                category = category,
                                userMessage = message,
                                includeDiagnostics = includeDiagnostics,
                                customization = customization,
                                lastCrash = lastCrash
                            )
                            val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                            cm?.setPrimaryClip(android.content.ClipData.newPlainText("Music Gallery Report", body))
                            Toast.makeText(context, "Report copied to clipboard", Toast.LENGTH_SHORT).show()
                        },
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Copy Report Text",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = LiquidColors.TextPrimary
                        )
                    }
                }
            }
        }
    }
}


@Composable
private fun LockScreenAndAodWizardSection() {
    val context = LocalContext.current
    val store = remember(context) { SessionStore(context.applicationContext) }
    var autoLaunchEnabled by remember { mutableStateOf(store.isLockScreenAutoLaunchEnabled()) }
    var ghostArtEnabled by remember { mutableStateOf(store.isAodGhostArtEnabled()) }
    val hasOverlayPerm = remember(autoLaunchEnabled) { Settings.canDrawOverlays(context) }
    val manufacturer = remember { Build.MANUFACTURER.orEmpty().lowercase(Locale.US) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ToggleRow(
            label = "Auto-Launch Lock Screen on Wake (Opt-In)",
            checked = autoLaunchEnabled,
            onCheckedChange = { enabled ->
                autoLaunchEnabled = enabled
                store.setLockScreenAutoLaunchEnabled(enabled)
            }
        )
        if (autoLaunchEnabled && !hasOverlayPerm) {
            val oemHint = when {
                manufacturer.contains("xiaomi") || manufacturer.contains("redmi") || manufacturer.contains("poco") ->
                    "Xiaomi HyperOS/MIUI: Enable 'Display over other apps' AND 'Display pop-up windows while running in background' under App Info -> Other permissions."
                manufacturer.contains("samsung") ->
                    "Samsung One UI: Grant 'Appear on top' and set Battery -> Unrestricted so Now Bar & lock controls stay pinned."
                else ->
                    "Android 15-17 sideloaded APKs: Open App Info -> 3-dot menu -> Allow restricted settings, then enable 'Display over other apps'."
            }
            Text(
                text = oemHint,
                color = Color(0xFFFFB74D),
                fontSize = 11.sp,
                lineHeight = 16.sp
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Grant Overlay",
                    color = Color(0xFF64DBE8),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .clickable {
                            val i = Intent(
                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:${context.packageName}")
                            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            runCatching { context.startActivity(i) }
                        }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                )
                Text(
                    text = "Open App Info",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .clickable {
                            val i = Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.parse("package:${context.packageName}")
                            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            runCatching { context.startActivity(i) }
                        }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                )
            }
        }
        ToggleRow(
            label = "OLED Ambient Ghost Art (72dp @ 30% Glow)",
            checked = ghostArtEnabled,
            onCheckedChange = {
                ghostArtEnabled = it
                store.setAodGhostArtEnabled(it)
            }
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "StandBy Screen Saver",
                color = Color(0xFF64DBE8),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = 0.08f))
                    .clickable {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_DREAM_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    }
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            )
            Text(
                text = "Live Updates Settings",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = 0.08f))
                    .clickable { SleepTimerLiveUpdate.openPromotionSettings(context) }
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            )
        }
    }
}
