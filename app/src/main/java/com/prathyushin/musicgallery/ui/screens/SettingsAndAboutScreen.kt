package com.prathyushin.musicgallery.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.CameraAlt
import com.prathyushin.musicgallery.data.MusicGalleryNotificationCenter
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.PlaylistAdd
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.graphics.graphicsLayer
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
import com.prathyushin.musicgallery.explorer.ExplorerPluginRegistry
import com.prathyushin.musicgallery.explorer.api.ExplorerFeatureFlags
import com.prathyushin.musicgallery.explorer.api.NuclearSwitch
import com.prathyushin.musicgallery.R
import com.prathyushin.musicgallery.data.AccentPreset
import com.prathyushin.musicgallery.data.AppCustomization
import com.prathyushin.musicgallery.playback.MusicHapticsController
import com.prathyushin.musicgallery.data.HomeSection
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.ui.zIndex
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectDragGestures
import com.prathyushin.musicgallery.data.GlassShaderPreset
import com.prathyushin.musicgallery.data.UiDesignStyle
import com.prathyushin.musicgallery.model.AlbumGroup
import com.prathyushin.musicgallery.model.Playlist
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
import com.prathyushin.musicgallery.ui.components.CalmSurfaceCard
import com.prathyushin.musicgallery.ui.components.LiquidEclipseThemeToggle
import com.prathyushin.musicgallery.ui.components.SeasonPreference
import kotlin.math.cos
import kotlin.math.sin

private enum class SettingsPage {
    HOME,
    APPEARANCE,
    PLAYBACK,
    LIBRARY,
    ARTWORK_STUDIO,
    ANDROID_AUTO,
    ALGORITHMS,
    ATMOSPHERE,
    BACKUP,
    NETWORK_AUDIO,
    COMMERCIAL_REMOTES,
    UPDATES,
    FEEDBACK,
    PRIVACY_AND_TERMS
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
    tracks: List<Track> = emptyList(),
    albums: List<AlbumGroup> = emptyList(),
    playlists: List<Playlist> = emptyList(),
    indexedTrackCount: Int,
    albumCount: Int,
    artistCount: Int,
    algorithmConfig: AlgorithmConfig,
    volumeNormalizationEnabled: Boolean,
    headsetAutoResumeEnabled: Boolean,
    bluetoothAutoResumeEnabled: Boolean = true,
    showAudioInfoEnabled: Boolean = true,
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
    onOpenStreamingSelfHeal: () -> Unit = {},
    onOpenYtZeroLoginImport: () -> Unit = {},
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
    onToggleBluetoothAutoResume: (Boolean) -> Unit = {},
    onToggleShowAudioInfo: (Boolean) -> Unit = {},
    onToggleSkipSilence: (Boolean) -> Unit,
    onToggleShakeToSkip: (Boolean) -> Unit,
    onToggleLockScreenPlayer: (Boolean) -> Unit = {},
    onToggleMusicHaptics: (Boolean) -> Unit = {},
    onToggleFolderExcluded: (String) -> Unit,
    onCleanUnknownMetadata: () -> Unit,
    onUpdateAlgorithmConfig: (AlgorithmConfig) -> Unit,
    onRebuildSmartMixes: () -> Unit,
    onRescanLibrary: () -> Unit,
    onUpdateTrackMetadata: (Long, String, String, String, Int) -> Unit = { _, _, _, _, _ -> },
    onRenameAlbum: (Long, String, String) -> Unit = { _, _, _ -> },
    onRenamePlaylist: (Long, String) -> Unit = { _, _ -> },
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

    BackHandler(enabled = activePage != SettingsPage.HOME) {
        activePage = SettingsPage.HOME
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(LiquidColors.Background)
    ) {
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
                onOpenAbout = onOpenAbout,
                onOpenStreamingSelfHeal = onOpenStreamingSelfHeal,
                onOpenYtZeroLoginImport = onOpenYtZeroLoginImport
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
                bluetoothAutoResumeEnabled = bluetoothAutoResumeEnabled,
                showAudioInfoEnabled = showAudioInfoEnabled,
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
                onToggleBluetoothAutoResume = onToggleBluetoothAutoResume,
                onToggleShowAudioInfo = onToggleShowAudioInfo,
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

            SettingsPage.ARTWORK_STUDIO -> ArtworkStudioSettingsPage(
                tracks = tracks,
                albums = albums,
                playlists = playlists,
                accentColor = accentColor,
                onUpdateTrackMetadata = onUpdateTrackMetadata,
                onRenameAlbum = onRenameAlbum,
                onRenamePlaylist = onRenamePlaylist,
                onBack = { activePage = SettingsPage.HOME }
            )

            SettingsPage.ANDROID_AUTO -> AndroidAutoSettingsPage(
                accentColor = accentColor,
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

            SettingsPage.PRIVACY_AND_TERMS -> PrivacyPolicyAndTermsPage(
                accentColor = accentColor,
                onBack = { activePage = SettingsPage.HOME }
            )
        }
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
    onOpenAbout: () -> Unit,
    onOpenStreamingSelfHeal: () -> Unit = {},
    onOpenYtZeroLoginImport: () -> Unit = {}
) {
    val listState = rememberLazyListState()
    val headerFade by remember {
        derivedStateOf {
            when {
                listState.firstVisibleItemIndex > 0 -> 1f
                else -> (listState.firstVisibleItemScrollOffset / 220f).coerceIn(0f, 1f)
            }
        }
    }
    val isLight = LiquidColors.isLightMode
    val chromeFill = if (isLight) {
        LiquidColors.SurfaceElevated.copy(alpha = 0.90f)
    } else {
        Color(0xFF1A1D24).copy(alpha = 0.86f)
    }
    val chromeBorder = if (isLight) {
        LiquidColors.GlassBorder
    } else {
        Color.White.copy(alpha = 0.14f)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(LiquidColors.Background)
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(top = 62.dp, bottom = 36.dp)
        ) {
            item {
                SettingsProfileHeroHeader(
                    userName = userName,
                    userRegion = userRegion,
                    trackCount = trackCount,
                    accentColor = accentColor,
                    onOpenProfile = onOpenProfile
                )
            }

            // Card 1: Core Account, Design, Audio & Library (Telegram-style grouped card)
            item {
                TelegramSettingsGroupCard {
                    TelegramSettingsRow(
                        icon = Icons.Rounded.Person,
                        badgeColor = Color(0xFF2AABEE),
                        title = "Profile & Bio",
                        subtitle = if (userName.isNotBlank()) "$userName · ${userRegion.label}" else "Photo, Name, Bio, Region",
                        onClick = onOpenProfile
                    )
                    TelegramSettingsDivider()
                    TelegramSettingsRow(
                        icon = Icons.Rounded.Palette,
                        badgeColor = Color(0xFFF59E0B),
                        title = "Appearance & Player",
                        subtitle = "${customization.accentPreset.label} · ${customization.playerCoverStyle.label}",
                        onClick = { onNavigate(SettingsPage.APPEARANCE) }
                    )
                    TelegramSettingsDivider()
                    TelegramSettingsRow(
                        icon = Icons.Rounded.GraphicEq,
                        badgeColor = Color(0xFF22C55E),
                        title = "Audio & Playback",
                        subtitle = "EQ ${if (audioEffects.enabled) "On" else "Off"} · Crossfade ${audioEffects.crossfadeSeconds}s",
                        onClick = { onNavigate(SettingsPage.PLAYBACK) }
                    )
                    TelegramSettingsDivider()
                    TelegramSettingsRow(
                        icon = Icons.Rounded.SpatialAudio,
                        badgeColor = Color(0xFFEF4444),
                        title = "Liquid Studio",
                        subtitle = "Stems, Auracast, Spatial Audio & Multi-Device Sync",
                        onClick = onOpenStudioHub
                    )
                    TelegramSettingsDivider()
                    TelegramSettingsRow(
                        icon = Icons.Rounded.LibraryMusic,
                        badgeColor = Color(0xFF2563EB),
                        title = "Library & Scanning",
                        subtitle = "$trackCount songs on this device",
                        onClick = { onNavigate(SettingsPage.LIBRARY) }
                    )
                    TelegramSettingsDivider()
                    TelegramSettingsRow(
                        icon = Icons.Rounded.Image,
                        badgeColor = Color(0xFFEC4899),
                        title = "Artwork & Cover Studio",
                        subtitle = "Auto-fix missing album art & custom song or playlist covers",
                        onClick = { onNavigate(SettingsPage.ARTWORK_STUDIO) }
                    )
                    TelegramSettingsDivider()
                    val autoContext = LocalContext.current
                    val isPlayAutoInstall = remember(autoContext) { isPlayStoreInstall(autoContext) }
                    TelegramSettingsRow(
                        icon = Icons.Rounded.DirectionsCar,
                        badgeColor = Color(0xFFEAB308),
                        title = "Android Auto (Car)",
                        subtitle = if (isPlayAutoInstall) {
                            "USB & Wireless ready · Car setup & system disclosures"
                        } else {
                            "APK install · Tap for 1-time car setup & disclosures"
                        },
                        onClick = { onNavigate(SettingsPage.ANDROID_AUTO) }
                    )
                    TelegramSettingsDivider()
                    TelegramSettingsRow(
                        icon = Icons.Rounded.Hub,
                        badgeColor = Color(0xFF0EA5E9),
                        title = "Smart Algorithms & Radio",
                        subtitle = "${algorithmConfig.radioMode.label} · ${if (algorithmConfig.autoQueueSimilar) "Auto-queue on" else "Manual queue"}",
                        onClick = { onNavigate(SettingsPage.ALGORITHMS) }
                    )
                    TelegramSettingsDivider()
                    TelegramSettingsRow(
                        icon = MusicGalleryIcons.ThemePalette,
                        badgeColor = Color(0xFF06B6D4),
                        title = "Seasonal & Weather",
                        subtitle = if (activeSeason != ActiveSeason.NONE) "Active: ${activeSeason.badge} (${userRegion.label})" else "Ambient effects off",
                        onClick = { onNavigate(SettingsPage.ATMOSPHERE) }
                    )
                }
            }

            // Card 2: Network, Companion & Backup
            item {
                TelegramSettingsGroupCard {
                    TelegramSettingsRow(
                        icon = Icons.Rounded.Radio,
                        badgeColor = Color(0xFF8B5CF6),
                        title = "Network Audio & Radio",
                        subtitle = "Navidrome, Jellyfin, Subsonic & Live Radio",
                        onClick = { onNavigate(SettingsPage.NETWORK_AUDIO) }
                    )
                    TelegramSettingsDivider()
                    TelegramSettingsRow(
                        icon = Icons.Rounded.Devices,
                        badgeColor = Color(0xFFF97316),
                        title = "Desktop & Web Companion",
                        subtitle = "Desktop, Web & Connected Devices",
                        onClick = { onNavigate(SettingsPage.COMMERCIAL_REMOTES) }
                    )
                    val settingsContext = LocalContext.current
                    if (!NuclearSwitch.isArmed(settingsContext) && ExplorerPluginRegistry.youtubePlugin != null) {
                        TelegramSettingsDivider()
                        val ytFlagEnabled by ExplorerFeatureFlags.youtubeEnabled.collectAsState()
                        LaunchedEffect(Unit) { ExplorerFeatureFlags.syncFromPrefs(settingsContext, defaultEnabled = true) }
                        TelegramSettingsRow(
                            icon = Icons.Rounded.Explore,
                            badgeColor = Color(0xFFEF4444),
                            title = "Streaming World Catalog",
                            subtitle = if (ytFlagEnabled) {
                                "On · Unified streaming hits & search enabled"
                            } else {
                                "Off · Local library & open catalogs only"
                            },
                            checked = ytFlagEnabled,
                            onClick = {
                                ExplorerFeatureFlags.setYoutubeExplorerEnabled(settingsContext, !ytFlagEnabled)
                            }
                        )
                        TelegramSettingsDivider()
                        val jioSaavnFlagEnabled by ExplorerFeatureFlags.jioSaavnEnabled.collectAsState()
                        TelegramSettingsRow(
                            icon = Icons.Rounded.Explore,
                            badgeColor = Color(0xFF2BC5B4),
                            title = "JioSaavn Brave-Shielded Sandbox",
                            subtitle = if (jioSaavnFlagEnabled) {
                                "On · Top Charts, Top Hits & Playlists pipelined into Explore"
                            } else {
                                "Off · JioSaavn sandbox paused"
                            },
                            checked = jioSaavnFlagEnabled,
                            onClick = {
                                ExplorerFeatureFlags.setJioSaavnExplorerEnabled(settingsContext, !jioSaavnFlagEnabled)
                            }
                        )
                        if (ytFlagEnabled) {
                            TelegramSettingsDivider()
                            var syncSandboxStats by remember {
                                mutableStateOf(
                                    com.prathyushin.musicgallery.data.YoutubeSandboxBridge.isStatsSyncEnabled(settingsContext)
                                )
                            }
                            TelegramSettingsRow(
                                icon = Icons.Rounded.Tune,
                                badgeColor = Color(0xFF8B5CF6),
                                title = "Sync Streaming to Stats & Taste",
                                subtitle = if (syncSandboxStats) {
                                    "On · Updates streak, listened time, taste & Home"
                                } else {
                                    "Off · Streaming listening stays private"
                                },
                                checked = syncSandboxStats,
                                onClick = {
                                    val next = !syncSandboxStats
                                    syncSandboxStats = next
                                    com.prathyushin.musicgallery.data.YoutubeSandboxBridge.setStatsSyncEnabled(settingsContext, next)
                                }
                            )
                            TelegramSettingsDivider()
                            TelegramSettingsRow(
                                icon = Icons.Rounded.PlaylistAdd,
                                badgeColor = Color(0xFF10B981),
                                title = "YouTube Playlist Import (Zero-Login)",
                                subtitle = "Paste unlisted/public YT Music links · 100% private & local",
                                onClick = onOpenYtZeroLoginImport
                            )
                            TelegramSettingsDivider()
                            TelegramSettingsRow(
                                icon = Icons.Rounded.AutoFixHigh,
                                badgeColor = Color(0xFFF59E0B),
                                title = "Report & Auto-Fix Streaming Issue",
                                subtitle = "On-device engine diagnoses & repairs playback automatically",
                                onClick = onOpenStreamingSelfHeal
                            )
                        }
                    }
                    TelegramSettingsDivider()
                    TelegramSettingsRow(
                        icon = Icons.Rounded.Backup,
                        badgeColor = Color(0xFF10B981),
                        title = "Backup & Restore",
                        subtitle = "Export or import favorites, playlists & stats",
                        onClick = { onNavigate(SettingsPage.BACKUP) }
                    )
                }
            }

            // Card 3: System & Help (Telegram-style accented inner group title)
            item {
                TelegramSettingsGroupCard(
                    headerTitle = "System & Help",
                    headerColor = accentColor
                ) {
                    TelegramSettingsRow(
                        icon = Icons.Rounded.SystemUpdate,
                        badgeColor = Color(0xFF3B82F6),
                        title = "Updates",
                        subtitle = updateStatusText ?: "v${AppVersion.NAME} · Check for new releases",
                        onClick = { onNavigate(SettingsPage.UPDATES) }
                    )
                    TelegramSettingsDivider()
                    TelegramSettingsRow(
                        icon = Icons.Rounded.ChatBubbleOutline,
                        badgeColor = Color(0xFFF59E0B),
                        title = "Report a Bug or Send Feedback",
                        subtitle = "Share issues or ideas",
                        onClick = { onNavigate(SettingsPage.FEEDBACK) }
                    )
                    TelegramSettingsDivider()
                    TelegramSettingsRow(
                        icon = Icons.Rounded.Lock,
                        badgeColor = Color(0xFF10B981),
                        title = "Privacy Policy & Terms",
                        subtitle = "Offline-first privacy policy, EULA & Terms of Service",
                        onClick = { onNavigate(SettingsPage.PRIVACY_AND_TERMS) }
                    )
                    TelegramSettingsDivider()
                    TelegramSettingsRow(
                        icon = Icons.Rounded.Info,
                        badgeColor = Color(0xFFA855F7),
                        title = "About Music Gallery",
                        subtitle = "Built by Prathyush & Pranav",
                        onClick = onOpenAbout
                    )
                }
            }

            // Centered Telegram-style Version Footer
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp, bottom = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Music Gallery for Android v${AppVersion.NAME}",
                        style = MaterialTheme.typography.bodySmall,
                        color = LiquidColors.TextMuted,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "Offline-first · Liquid Glass",
                        style = MaterialTheme.typography.labelSmall,
                        color = LiquidColors.TextMuted.copy(alpha = 0.78f),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        // Smooth top fade scrim when scrolling so cards never clash with the floating top controls
        if (headerFade > 0.01f) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .height(74.dp)
                    .graphicsLayer { alpha = headerFade }
                    .background(
                        Brush.verticalGradient(
                            0.0f to LiquidColors.Background.copy(alpha = 0.96f),
                            0.7f to LiquidColors.Background.copy(alpha = 0.84f),
                            1.0f to Color.Transparent
                        )
                    )
            )
        }

        // Floating Telegram-style top bar: Back circle + scrolling "Settings" title + right action pill
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .heightIn(min = 48.dp)
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(chromeFill)
                    .border(0.85.dp, chromeBorder, CircleShape)
                    .tactilePress(pressedScale = 0.92f, onClick = onBack),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = LiquidColors.TextPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }

            Text(
                text = "Settings",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                color = LiquidColors.TextPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.Center)
                    .graphicsLayer { alpha = headerFade }
            )

            Row(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .height(44.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(chromeFill)
                    .border(0.85.dp, chromeBorder, RoundedCornerShape(999.dp))
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .tactilePress(pressedScale = 0.90f, onClick = onOpenProfile),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "Edit profile",
                        tint = LiquidColors.TextPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .tactilePress(pressedScale = 0.90f, onClick = onOpenAbout),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "About",
                        tint = LiquidColors.TextPrimary,
                        modifier = Modifier.size(20.dp)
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
                if (customization.uiDesignStyle == UiDesignStyle.MUSIC_UI) {
                    Spacer(Modifier.height(6.dp))
                    ToggleRow(
                        label = "Barcode Metadata Footer",
                        checked = customization.showNeroBarcodeFooter,
                        onCheckedChange = { enabled ->
                            onUpdateCustomization(customization.copy(showNeroBarcodeFooter = enabled))
                        }
                    )
                    Text(
                        text = "Show release year, runtime, quality badge & barcode below tracklists",
                        style = MaterialTheme.typography.bodySmall,
                        color = LiquidColors.TextSecondary,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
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
                    text = "Live animated glass backdrops tuned to your album art and music.",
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
                HomeSectionReorderEditor(
                    customization = customization,
                    accentColor = accentColor,
                    onUpdateCustomization = onUpdateCustomization
                )
            }
        }

    }
}

@Composable
private fun PlaybackSettingsPage(
    audioEffects: AudioEffectsState,
    volumeNormalizationEnabled: Boolean,
    headsetAutoResumeEnabled: Boolean,
    bluetoothAutoResumeEnabled: Boolean = true,
    showAudioInfoEnabled: Boolean = true,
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
    onToggleBluetoothAutoResume: (Boolean) -> Unit = {},
    onToggleShowAudioInfo: (Boolean) -> Unit = {},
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
                    label = "Auto-resume on Bluetooth",
                    checked = bluetoothAutoResumeEnabled,
                    onCheckedChange = onToggleBluetoothAutoResume
                )
                ToggleRow(
                    label = "Wired / USB Headset Auto-Resume",
                    checked = headsetAutoResumeEnabled,
                    onCheckedChange = onToggleHeadsetAutoResume
                )
                ToggleRow(
                    label = "Show Audio Info in Now Playing",
                    checked = showAudioInfoEnabled,
                    onCheckedChange = onToggleShowAudioInfo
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
            SettingsPageTopBar("Library & Scanning", "Manage music folders and library scanning", onBack)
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
                CalmSurfaceCard(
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
                Text("Rescan Music Library", color = Color.Black, fontWeight = FontWeight.Bold)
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
                "Save or restore your playlists, favorites & settings",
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
                Text("Export Backup", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        }

        item {
            CalmSurfaceCard(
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
                CalmSurfaceCard(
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
                    CalmSurfaceCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(26.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "About Music Gallery",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    letterSpacing = 0.2.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = accentColor
                            )
                            Text(
                                text = "Music Gallery is an offline-first Android music player and dedicated Podcast Studio crafted by Prathyush and Pranav. Designed around a tactile Liquid Glass interface, it pairs hi-res playback, a 5-band Equalizer, and seasonal atmosphere with an on-device Smart Radio, Mood & Weather mixes, and a full Yearly Wrap-Up—all running locally without ads or cloud lock-in.",
                                style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
                                color = LiquidColors.TextPrimary.copy(alpha = 0.90f)
                            )
                        }
                    }

                    CalmSurfaceCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AboutMetaRow("Creators", "Prathyush & Pranav")
                            AboutMetaRow("Version", "v${AppVersion.NAME} (Build ${AppVersion.VERSION_CODE})")
                            AboutMetaRow("Audio Engine", "Hi-Res Lossless")
                            AboutMetaRow("Storage", "100% On-Device")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CalmSurfaceCard(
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

    val displayName = userName.trim().ifBlank { "Music Gallery" }
    val initialChar = userName.trim().firstOrNull()?.uppercaseChar()?.toString()

    // Open Telegram-style centered profile directly on the canvas (no outer card box, no Dynamic Island melt)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(108.dp)
                .tactilePress(pressedScale = 0.96f) {
                    onOpenProfile()
                    refreshTick++
                },
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(102.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFFF3B267),
                                Color(0xFFE08C45)
                            )
                        )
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
                        style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Person,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(46.dp)
                    )
                }
            }

            // Crisp Telegram-style circular camera badge at bottom-right with canvas cutout ring
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(LiquidColors.Background)
                    .padding(3.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF4C8BF5)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.CameraAlt,
                    contentDescription = "Change profile photo",
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        Text(
            text = displayName,
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            color = LiquidColors.TextPrimary,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .clickable {
                    onOpenProfile()
                    refreshTick++
                }
                .padding(horizontal = 12.dp, vertical = 2.dp)
        )

        val subtitleLine = if (userBio.isNotBlank()) {
            userBio
        } else {
            "${userRegion.label} · $trackCount local tracks"
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = subtitleLine,
            style = MaterialTheme.typography.bodySmall,
            color = LiquidColors.TextSecondary,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 24.dp)
        )
    }
}

@Composable
private fun TelegramSettingsGroupCard(
    headerTitle: String? = null,
    headerColor: Color = LiquidColors.TextSecondary,
    content: @Composable () -> Unit
) {
    val cardFill = if (LiquidColors.isLightMode) {
        LiquidColors.SurfaceElevated
    } else {
        Color(0xFF15181F)
    }
    val cardBorder = if (LiquidColors.isLightMode) {
        LiquidColors.GlassBorder.copy(alpha = 0.65f)
    } else {
        Color.White.copy(alpha = 0.06f)
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(cardFill)
            .border(0.75.dp, cardBorder, RoundedCornerShape(24.dp))
            .padding(vertical = 6.dp)
    ) {
        if (!headerTitle.isNullOrBlank()) {
            Text(
                text = headerTitle,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = headerColor,
                modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 6.dp)
            )
        }
        content()
    }
}

@Composable
private fun TelegramSettingsRow(
    icon: ImageVector,
    badgeColor: Color,
    title: String,
    subtitle: String,
    checked: Boolean? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .semantics(mergeDescendants = true) {}
            .tactilePress(pressedScale = 0.985f, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(badgeColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.Medium,
                    fontSize = 15.5.sp
                ),
                color = LiquidColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Spacer(Modifier.height(1.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = LiquidColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (checked != null) {
            Spacer(Modifier.width(12.dp))
            Switch(
                checked = checked,
                onCheckedChange = { onClick() }
            )
        }
    }
}

@Composable
private fun TelegramSettingsDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 68.dp, end = 16.dp)
            .height(0.5.dp)
            .background(LiquidColors.GlassBorder.copy(alpha = 0.22f))
    )
}

@Composable
internal fun SettingsPageTopBar(
    title: String,
    subtitle: String,
    onBack: () -> Unit
) {
    val isLight = LiquidColors.isLightMode
    val chromeFill = if (isLight) {
        LiquidColors.SurfaceElevated.copy(alpha = 0.90f)
    } else {
        Color(0xFF1A1D24).copy(alpha = 0.86f)
    }
    val chromeBorder = if (isLight) {
        LiquidColors.GlassBorder
    } else {
        Color.White.copy(alpha = 0.14f)
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(top = 4.dp, bottom = 8.dp)
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .size(44.dp)
                .clip(CircleShape)
                .background(chromeFill)
                .border(0.75.dp, chromeBorder, CircleShape)
                .tactilePress(pressedScale = 0.92f, onClick = onBack),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Back",
                tint = LiquidColors.TextPrimary,
                modifier = Modifier.size(20.dp)
            )
        }
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 56.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = LiquidColors.TextPrimary,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = LiquidColors.TextSecondary,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SettingsSectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge.copy(
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.15.sp
        ),
        color = LiquidColors.TextSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 6.dp, top = 8.dp, bottom = 4.dp)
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
    val cardFill = if (LiquidColors.isLightMode) LiquidColors.SurfaceElevated else Color(0xFF15181F)
    val cardBorder = if (LiquidColors.isLightMode) LiquidColors.GlassBorder.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.06f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(cardFill)
            .border(0.75.dp, cardBorder, RoundedCornerShape(24.dp))
            .heightIn(min = 64.dp)
            .semantics(mergeDescendants = true) {}
            .tactilePress(pressedScale = 0.98f, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(accentColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.Medium,
                    fontSize = 15.5.sp
                ),
                color = LiquidColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Spacer(Modifier.height(1.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = LiquidColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = LiquidColors.TextSecondary.copy(alpha = 0.7f)
        )
    }
}

@Composable
internal fun SettingsGroupCard(
    title: String,
    accentColor: Color,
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
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.1.sp
            ),
            color = accentColor,
            modifier = Modifier.padding(start = 2.dp, bottom = 2.dp)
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
private fun RadioRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Text(
            text = label,
            color = LiquidColors.TextPrimary,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                fontSize = 15.sp
            )
        )
    }
}

@Composable
internal fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = LiquidColors.TextPrimary,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = FontWeight.Medium,
                fontSize = 15.sp
            ),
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
internal fun AboutMetaRow(label: String, value: String) {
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

                CalmSurfaceCard(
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

                CalmSurfaceCard(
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

@Composable
private fun HomeSectionReorderEditor(
    customization: AppCustomization,
    accentColor: Color,
    onUpdateCustomization: (AppCustomization) -> Unit
) {
    val context = LocalContext.current
    val sections = customization.normalizedHomeSectionOrder()
    var draggedSection by remember { mutableStateOf<HomeSection?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    val rowSwapThresholdPx = 110f

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Drag handles or tap arrows to reorder",
                style = MaterialTheme.typography.bodySmall,
                color = LiquidColors.TextSecondary,
                modifier = Modifier.weight(1f)
            )
            if (sections != HomeSection.entries) {
                TextButton(
                    onClick = {
                        onUpdateCustomization(customization.copy(homeSectionOrder = HomeSection.entries))
                    }
                ) {
                    Text(
                        text = "Reset",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = accentColor
                    )
                }
            }
        }

        sections.forEachIndexed { index, section ->
            val isDragging = draggedSection == section
            val enabled = customization.isSectionEnabled(section)
            val rowFill = if (isDragging) {
                accentColor.copy(alpha = 0.16f)
            } else if (LiquidColors.isLightMode) {
                Color.Black.copy(alpha = 0.03f)
            } else {
                Color.White.copy(alpha = 0.04f)
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .zIndex(if (isDragging) 2f else 0f)
                    .graphicsLayer {
                        translationY = if (isDragging) dragOffsetY else 0f
                        scaleX = if (isDragging) 1.02f else 1f
                        scaleY = if (isDragging) 1.02f else 1f
                    }
                    .clip(RoundedCornerShape(16.dp))
                    .background(rowFill)
                    .border(
                        width = if (isDragging) 1.dp else 0.5.dp,
                        color = if (isDragging) accentColor.copy(alpha = 0.55f) else LiquidColors.GlassBorder.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(16.dp)
                    )
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .pointerInput(section, sections) {
                            detectDragGestures(
                                onDragStart = {
                                    draggedSection = section
                                    dragOffsetY = 0f
                                    MusicHapticsController.scrubDetent(context, 0.35f)
                                },
                                onDragEnd = {
                                    draggedSection = null
                                    dragOffsetY = 0f
                                },
                                onDragCancel = {
                                    draggedSection = null
                                    dragOffsetY = 0f
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    dragOffsetY += dragAmount.y
                                    val currentIdx = customization.normalizedHomeSectionOrder().indexOf(section)
                                    if (dragOffsetY > rowSwapThresholdPx && currentIdx in 0 until HomeSection.entries.lastIndex) {
                                        onUpdateCustomization(customization.moveHomeSection(currentIdx, currentIdx + 1))
                                        dragOffsetY -= rowSwapThresholdPx
                                        MusicHapticsController.scrubDetent(context, 0.4f)
                                    } else if (dragOffsetY < -rowSwapThresholdPx && currentIdx > 0) {
                                        onUpdateCustomization(customization.moveHomeSection(currentIdx, currentIdx - 1))
                                        dragOffsetY += rowSwapThresholdPx
                                        MusicHapticsController.scrubDetent(context, 0.4f)
                                    }
                                }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DragHandle,
                        contentDescription = "Drag ${section.label}",
                        tint = if (isDragging) accentColor else LiquidColors.TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(Modifier.width(6.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${index + 1}. ${section.label}",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.5.sp
                        ),
                        color = if (enabled) LiquidColors.TextPrimary else LiquidColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = section.subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = LiquidColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = {
                        if (index > 0) {
                            onUpdateCustomization(customization.moveHomeSection(index, index - 1))
                            MusicHapticsController.scrubDetent(context, 0.35f)
                        }
                    },
                    enabled = index > 0,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowUp,
                        contentDescription = "Move ${section.label} up",
                        tint = if (index > 0) LiquidColors.TextPrimary else LiquidColors.TextSecondary.copy(alpha = 0.28f),
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = {
                        if (index < sections.lastIndex) {
                            onUpdateCustomization(customization.moveHomeSection(index, index + 1))
                            MusicHapticsController.scrubDetent(context, 0.35f)
                        }
                    },
                    enabled = index < sections.lastIndex,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Move ${section.label} down",
                        tint = if (index < sections.lastIndex) LiquidColors.TextPrimary else LiquidColors.TextSecondary.copy(alpha = 0.28f),
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(Modifier.width(4.dp))

                Switch(
                    checked = enabled,
                    onCheckedChange = { checked ->
                        onUpdateCustomization(customization.withSectionEnabled(section, checked))
                    }
                )
            }
        }
    }
}


@Composable
private fun PrivacyPolicyAndTermsPage(
    accentColor: Color,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var selectedPart by remember { mutableStateOf(com.prathyushin.musicgallery.data.LegalPart.ALL) }
    val sections = remember(selectedPart) {
        when (selectedPart) {
            com.prathyushin.musicgallery.data.LegalPart.ALL ->
                com.prathyushin.musicgallery.data.LegalAgreementContent.allSections
            com.prathyushin.musicgallery.data.LegalPart.PRIVACY_POLICY ->
                com.prathyushin.musicgallery.data.LegalAgreementContent.privacySections
            com.prathyushin.musicgallery.data.LegalPart.TERMS_OF_SERVICE ->
                com.prathyushin.musicgallery.data.LegalAgreementContent.termsSections
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(LiquidColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Pinned inset-safe Liquid Glass top header so scrolled legal text never collides with the status bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(LiquidColors.Background)
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SettingsPageTopBar(
                title = "Privacy & Terms",
                subtitle = "Effective ${com.prathyushin.musicgallery.data.LegalAgreementContent.EFFECTIVE_DATE}",
                onBack = onBack
            )

            // Clean, non-truncating Liquid Glass segmented filter capsule
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(LiquidColors.Surface)
                    .border(0.75.dp, LiquidColors.GlassBorder, RoundedCornerShape(18.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                com.prathyushin.musicgallery.data.LegalPart.entries.forEach { part ->
                    val active = selectedPart == part
                    val shortLabel = when (part) {
                        com.prathyushin.musicgallery.data.LegalPart.ALL -> "All"
                        com.prathyushin.musicgallery.data.LegalPart.PRIVACY_POLICY -> "Privacy"
                        com.prathyushin.musicgallery.data.LegalPart.TERMS_OF_SERVICE -> "Terms"
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (active) accentColor else Color.Transparent)
                            .clickable { selectedPart = part }
                            .padding(vertical = 9.dp, horizontal = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = shortLabel,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (active) LiquidColors.contentOnAccent(accentColor) else LiquidColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            contentPadding = PaddingValues(top = 6.dp, bottom = 48.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SettingsGroupCard(
                    title = com.prathyushin.musicgallery.data.LegalAgreementContent.DOCUMENT_TITLE,
                    accentColor = accentColor
                ) {
                    Text(
                        text = com.prathyushin.musicgallery.data.LegalAgreementContent.DOCUMENT_SUBTITLE,
                        style = MaterialTheme.typography.bodySmall,
                        color = LiquidColors.TextSecondary
                    )
                    Spacer(Modifier.height(4.dp))
                    AboutMetaRow("Effective Date", com.prathyushin.musicgallery.data.LegalAgreementContent.EFFECTIVE_DATE)
                    AboutMetaRow("Developer & Controller", com.prathyushin.musicgallery.data.LegalAgreementContent.DEVELOPER)
                    AboutMetaRow("Architecture", "100% Offline-First · Zero Trackers")
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(accentColor.copy(alpha = 0.14f))
                            .border(0.75.dp, accentColor.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                            .clickable {
                                runCatching {
                                    val intent = Intent(
                                        Intent.ACTION_VIEW,
                                        Uri.parse(com.prathyushin.musicgallery.data.LegalAgreementContent.REPOSITORY_URL)
                                    )
                                    context.startActivity(intent)
                                }
                            }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "Official GitHub Repository",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = LiquidColors.TextPrimary
                            )
                            Text(
                                text = com.prathyushin.musicgallery.data.LegalAgreementContent.REPOSITORY_URL,
                                style = MaterialTheme.typography.bodySmall,
                                color = accentColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            if (selectedPart != com.prathyushin.musicgallery.data.LegalPart.TERMS_OF_SERVICE) {
                item {
                    SettingsSectionLabel("PART I: COMPREHENSIVE PRIVACY POLICY")
                }
            }

            val privacyList = sections.filter { it.part == com.prathyushin.musicgallery.data.LegalPart.PRIVACY_POLICY }
            items(privacyList, key = { "priv_${it.title}" }) { sec ->
                LegalSectionCard(section = sec, accentColor = accentColor)
            }

            if (selectedPart != com.prathyushin.musicgallery.data.LegalPart.PRIVACY_POLICY) {
                item {
                    SettingsSectionLabel("PART II: TERMS OF SERVICE AGREEMENT")
                }
            }

            val termsList = sections.filter { it.part == com.prathyushin.musicgallery.data.LegalPart.TERMS_OF_SERVICE }
            items(termsList, key = { "tos_${it.title}" }) { sec ->
                LegalSectionCard(section = sec, accentColor = accentColor)
            }
        }
    }
}

@Composable
private fun LegalSectionCard(
    section: com.prathyushin.musicgallery.data.LegalSection,
    accentColor: Color
) {
    SettingsGroupCard(
        title = section.title,
        accentColor = accentColor
    ) {
        if (section.body.isNotBlank()) {
            Text(
                text = section.body,
                style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
                color = LiquidColors.TextSecondary
            )
        }
        section.bullets.forEach { (lead, detail) ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "• $lead",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = accentColor.copy(alpha = 0.92f)
                )
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                    color = LiquidColors.TextSecondary,
                    modifier = Modifier.padding(start = 10.dp)
                )
            }
        }
    }
}
