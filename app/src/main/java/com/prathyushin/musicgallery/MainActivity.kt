package com.prathyushin.musicgallery

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import com.prathyushin.musicgallery.ui.motion.MotionCraft
import com.prathyushin.musicgallery.ui.motion.rememberReducedMotion
import com.prathyushin.musicgallery.ui.components.MusicGalleryIcons
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import android.os.SystemClock
import androidx.compose.material.icons.rounded.QueueMusic
import com.prathyushin.musicgallery.data.YoutubeSandboxBridge
import com.prathyushin.musicgallery.playback.ListeningTimeTracker
import android.webkit.WebView
import androidx.compose.ui.draw.alpha
import com.prathyushin.musicgallery.playback.SandboxMediaNotificationBridge
import com.prathyushin.musicgallery.ui.screens.YoutubePlaylistsSandboxPanel
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.SpatialAudio
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.LocalFlorist
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.Park
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import com.prathyushin.musicgallery.data.AccentPreset
import com.prathyushin.musicgallery.data.AppCustomization
import com.prathyushin.musicgallery.data.UiDesignStyle
import com.prathyushin.musicgallery.data.ExperienceMode
import com.prathyushin.musicgallery.data.LiquidNavStyle
import com.prathyushin.musicgallery.data.ListeningFocus
import com.prathyushin.musicgallery.data.ListeningNotificationScheduler
import com.prathyushin.musicgallery.data.ListeningSessionEngine
import com.prathyushin.musicgallery.data.SessionProgressSnapshot
import com.prathyushin.musicgallery.data.FeedbackReportHelper
import com.prathyushin.musicgallery.data.InputSanitizer
import com.prathyushin.musicgallery.data.AppUpdateChecker
import com.prathyushin.musicgallery.data.MusicGalleryNotificationCenter
import com.prathyushin.musicgallery.data.UpdateNotificationManager
import com.prathyushin.musicgallery.data.BackupManager
import com.prathyushin.musicgallery.data.LibraryHygiene
import com.prathyushin.musicgallery.data.OfficialOAuthStore
import com.prathyushin.musicgallery.data.OfflineDownloadManager
import com.prathyushin.musicgallery.data.OfflineDownloadStatus
import com.prathyushin.musicgallery.data.OpenMusicCatalog
import com.prathyushin.musicgallery.data.PlaylistFolderImporter
import com.prathyushin.musicgallery.data.TasteBlendEngine
import com.prathyushin.musicgallery.data.TasteCard
import com.prathyushin.musicgallery.data.LiveWeatherService
import com.prathyushin.musicgallery.data.MusicGalleryDatabase
import com.prathyushin.musicgallery.data.UpdatePromptState
import com.prathyushin.musicgallery.data.CornerStyle
import com.prathyushin.musicgallery.data.PlayerCoverStyle
import com.prathyushin.musicgallery.data.ScrubberStyle
import com.prathyushin.musicgallery.data.ScrobbleQueueEngine
import com.prathyushin.musicgallery.data.SessionStore
import com.prathyushin.musicgallery.data.UserRegion
import com.prathyushin.musicgallery.library.RealLibraryViewModel
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.playback.MusicHapticsEngine
import com.prathyushin.musicgallery.playback.MusicPlaybackService
import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.media.AudioManager
import com.prathyushin.musicgallery.playback.PlaybackController
import com.prathyushin.musicgallery.playback.OfflineResilienceEngine
import com.prathyushin.musicgallery.playback.OfflineResumeBookmark
import com.prathyushin.musicgallery.playback.SmartAudioOutputEngine
import com.prathyushin.musicgallery.playback.ShakeDetector
import com.prathyushin.musicgallery.data.OnlineFeedFreshnessEngine
import com.prathyushin.musicgallery.data.StreamQualityAndPrefetchEngine
import com.prathyushin.musicgallery.radio.HybridEndlessQueueEngine
import com.prathyushin.musicgallery.radio.CuratedMix
import com.prathyushin.musicgallery.radio.RadioEventType
import com.prathyushin.musicgallery.ui.LiquidColors
import com.prathyushin.musicgallery.ui.MusicGalleryTheme
import com.prathyushin.musicgallery.ui.adaptive.rememberIsTelevision
import com.prathyushin.musicgallery.ui.tv.TvAppScaffold
import com.prathyushin.musicgallery.ui.components.ActiveSeason
import com.prathyushin.musicgallery.explorer.api.ExplorerFeatureFlags
import com.prathyushin.musicgallery.explorer.api.NuclearSwitch
import com.prathyushin.musicgallery.explorer.ExplorerPluginRegistry
import com.prathyushin.musicgallery.ui.components.AppDestination
import com.prathyushin.musicgallery.ui.components.ArtworkPalette
import com.prathyushin.musicgallery.ui.components.QuickArtworkPickerDialog
import com.prathyushin.musicgallery.ui.components.QuickArtworkTarget
import com.prathyushin.musicgallery.ui.components.ArtworkRepository
import com.prathyushin.musicgallery.ui.components.LiquidAuraBackground
import com.prathyushin.musicgallery.ui.components.LocalGlassIntensity
import com.prathyushin.musicgallery.ui.motion.LocalElasticOverscrollEnabled
import com.prathyushin.musicgallery.ui.components.ThemeSpreadTransitionOverlay
import com.prathyushin.musicgallery.ui.components.LiquidBottomNav
import com.prathyushin.musicgallery.ui.components.destinationsForMode
import com.prathyushin.musicgallery.ui.components.LiquidGlassContainer
import com.prathyushin.musicgallery.ui.components.LiquidMiniPlayer
import com.prathyushin.musicgallery.ui.components.LiquidEclipseThemeToggle
import com.prathyushin.musicgallery.ui.components.SessionSummarySheet
import com.prathyushin.musicgallery.ui.glassplayer.GlassPlayerFloatingChrome
import com.prathyushin.musicgallery.ui.glassplayer.GlassPlayerMiniPlayer
import com.prathyushin.musicgallery.ui.components.TrackInfoAndEditorSheet
import com.prathyushin.musicgallery.ui.components.SeasonPreference
import com.prathyushin.musicgallery.ui.components.SeasonalAtmosphereOverlay
import com.prathyushin.musicgallery.ui.components.resolveActiveSeason
import com.prathyushin.musicgallery.ui.screens.CollectionDetail
import com.prathyushin.musicgallery.ui.screens.CollectionDetailScreen
import com.prathyushin.musicgallery.ui.screens.CrateRushScreen
import com.prathyushin.musicgallery.ui.screens.HomeScreen
import com.prathyushin.musicgallery.ui.screens.LibraryScreen
import com.prathyushin.musicgallery.ui.screens.LibraryTab
import com.prathyushin.musicgallery.ui.screens.NowPlayingScreen
import com.prathyushin.musicgallery.data.plugins.PluginStore
import com.prathyushin.musicgallery.playback.DualAudioCacheManager
import com.prathyushin.musicgallery.ui.screens.NetworkAudioSettingsPage
import com.prathyushin.musicgallery.ui.screens.OpenMusicScreen
import com.prathyushin.musicgallery.ui.screens.JioSaavnHiddenEngines
import com.prathyushin.musicgallery.ui.screens.rememberJioSaavnController
import com.prathyushin.musicgallery.webshield.JioSaavnDomBridge
import com.prathyushin.musicgallery.ui.screens.YtClientHiddenEngines
import com.prathyushin.musicgallery.ui.screens.rememberYtClientController
import com.prathyushin.musicgallery.webshield.YtClientDomBridge
import com.prathyushin.musicgallery.ui.screens.PodcastStudioScreen
import com.prathyushin.musicgallery.ui.screens.SearchScreen
import com.prathyushin.musicgallery.ui.screens.StatsScreen
import com.prathyushin.musicgallery.ui.screens.AboutScreen
import com.prathyushin.musicgallery.ui.screens.ProfileScreen
import com.prathyushin.musicgallery.ui.screens.SettingsScreen
import com.prathyushin.musicgallery.ui.screens.YearlyWrapScreen
import com.prathyushin.musicgallery.ecosystem.LanSyncAndMeshEngine
import com.prathyushin.musicgallery.platform.AppFunctionCommand
import com.prathyushin.musicgallery.platform.AppFunctionsBridge
import com.prathyushin.musicgallery.platform.SystemHardeningMonitor
import com.prathyushin.musicgallery.playback.AmbientSoundscapeEngine
import com.prathyushin.musicgallery.playback.AmbientSoundMode
import com.prathyushin.musicgallery.playback.AuracastBroadcastManager
import com.prathyushin.musicgallery.playback.SpatialAudioEngine
import com.prathyushin.musicgallery.data.DesignerPlaygroundEngine
import com.prathyushin.musicgallery.data.GlassLabConfig
import com.prathyushin.musicgallery.ui.components.LivingAtmosphereConfig
import com.prathyushin.musicgallery.ui.components.LivingAtmosphereOverlay
import com.prathyushin.musicgallery.ui.components.OpeningLaunchGate
import com.prathyushin.musicgallery.ui.components.OpeningLaunchOverlay
import com.prathyushin.musicgallery.ui.screens.DesignLabScreen
import com.prathyushin.musicgallery.ui.screens.StudioHubScreen
import com.prathyushin.musicgallery.ui.screens.StudioModeToggle

class MainActivity : ComponentActivity() {
    private var openPlayerFromIntent by mutableStateOf(false)
    private var pendingAppFunctionUri by mutableStateOf<String?>(null)

    private val permissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val audioPerm = audioPermission()
        if (results[audioPerm] == true) {
            recreate()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        FeedbackReportHelper.installCrashHandler(applicationContext)
        runCatching { enableEdgeToEdge() }
        openPlayerFromIntent = intent?.getBooleanExtra(MusicPlaybackService.EXTRA_OPEN_NOW_PLAYING, false) == true
        pendingAppFunctionUri = intent?.dataString?.takeIf { it.startsWith("musicgallery://action/") }
        runCatching { requestNeededPermissions() }
        setContent {
            MusicGalleryApp(
                activity = this,
                openPlayerSignal = openPlayerFromIntent,
                onConsumeOpenPlayerSignal = { openPlayerFromIntent = false },
                pendingAppFunctionUri = pendingAppFunctionUri,
                onConsumeAppFunctionUri = { pendingAppFunctionUri = null }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(MusicPlaybackService.EXTRA_OPEN_NOW_PLAYING, false)) {
            openPlayerFromIntent = true
        }
        intent.dataString?.takeIf { it.startsWith("musicgallery://action/") }?.let {
            pendingAppFunctionUri = it
        }
    }

    fun hasAudioPermission(): Boolean {
        return ContextCompat.checkSelfPermission(this, audioPermission()) == PackageManager.PERMISSION_GRANTED
    }

    private fun audioPermission(): String = if (Build.VERSION.SDK_INT >= 33) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    private fun requestNeededPermissions() {
        val needed = mutableListOf<String>()
        if (!hasAudioPermission()) {
            needed += audioPermission()
        }

        if (needed.isNotEmpty()) {
            permissionsLauncher.launch(needed.toTypedArray())
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicGalleryApp(
    activity: ComponentActivity,
    openPlayerSignal: Boolean = false,
    onConsumeOpenPlayerSignal: () -> Unit = {},
    pendingAppFunctionUri: String? = null,
    onConsumeAppFunctionUri: () -> Unit = {}
) {
    val context = LocalContext.current
    val sessionStore = remember(activity) { SessionStore(activity.applicationContext) }
    val libraryViewModel = remember(activity) {
        ViewModelProvider(
            activity,
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                    return RealLibraryViewModel(activity.application) as T
                }
            }
        )[RealLibraryViewModel::class.java]
    }
    val tracks by libraryViewModel.tracks.collectAsState()
    val albums by libraryViewModel.albums.collectAsState()
    val artists by libraryViewModel.artists.collectAsState()
    val folders by libraryViewModel.folders.collectAsState()
    val recentlyAdded by libraryViewModel.recentlyAdded.collectAsState()
    val mostPlayed by libraryViewModel.mostPlayed.collectAsState()
    val recentlyPlayed by libraryViewModel.recentlyPlayed.collectAsState()
    val favorites by libraryViewModel.favorites.collectAsState()
    val playlists by libraryViewModel.playlists.collectAsState()
    val weeklyStats by libraryViewModel.weeklyStats.collectAsState()
    val monthlyRecap by libraryViewModel.monthlyRecap.collectAsState()
    val availableRecapMonths by libraryViewModel.availableRecapMonths.collectAsState()
    val selectedRecapMonth by libraryViewModel.selectedRecapMonth.collectAsState()
    val yearlyWrap by libraryViewModel.yearlyWrap.collectAsState()
    val weatherMix by libraryViewModel.weatherMix.collectAsState()
    val habitMix by libraryViewModel.habitMix.collectAsState()
    val daylistMix by libraryViewModel.daylistMix.collectAsState()
    val weeklyDiscoveryDrop by libraryViewModel.weeklyDiscoveryDrop.collectAsState()
    val rediscoverMix by libraryViewModel.rediscoverMix.collectAsState()
    val deepCutsMix by libraryViewModel.deepCutsMix.collectAsState()
    val constellationMix by libraryViewModel.constellationMix.collectAsState()
    val energyFlowMix by libraryViewModel.energyFlowMix.collectAsState()
    val similarTracks by libraryViewModel.similarTracks.collectAsState()
    val indexedTrackCount by libraryViewModel.indexedTrackCount.collectAsState()
    val streaksAndBadges by libraryViewModel.streaksAndBadges.collectAsState()
    val duplicateGroups by libraryViewModel.duplicateGroups.collectAsState()
    val allDiscoveredFolders by libraryViewModel.allDiscoveredFolders.collectAsState()
    val excludedFolders by libraryViewModel.excludedFolders.collectAsState()
    var algorithmConfig by remember { mutableStateOf(sessionStore.loadAlgorithmConfig()) }
    var volumeNormalizationEnabled by remember { mutableStateOf(sessionStore.isVolumeNormalizationEnabled()) }
    var headsetAutoResumeEnabled by remember { mutableStateOf(sessionStore.isHeadsetAutoResumeEnabled()) }
    var bluetoothAutoResumeEnabled by remember { mutableStateOf(sessionStore.isBluetoothAutoResumeEnabled()) }
    var showAudioInfoEnabled by remember { mutableStateOf(sessionStore.isShowAudioInfoEnabled()) }
    var skipSilenceEnabled by remember { mutableStateOf(sessionStore.isSkipSilenceEnabled()) }
    var shakeToSkipEnabled by remember { mutableStateOf(sessionStore.isShakeToSkipEnabled()) }
    var lockScreenPlayerEnabled by remember { mutableStateOf(sessionStore.isLockScreenPlayerEnabled()) }
    var musicHapticsEnabled by remember { mutableStateOf(sessionStore.isMusicHapticsEnabled()) }
    val musicHapticsSupported = remember { MusicHapticsEngine.isHardwareSupported() }
    var excludedTasteTitles by remember { mutableStateOf(sessionStore.getExcludedTasteTitles()) }
    var lastCollection by remember { mutableStateOf(sessionStore.getLastCollection()) }
    var pinnedMixTitles by remember { mutableStateOf(sessionStore.getPinnedMixTitles()) }
    var tagCleanupStatus by remember { mutableStateOf<String?>(null) }
    var lastAutoQueuedSeedId by remember { mutableStateOf<Long?>(null) }
    var showYearlyWrap by remember { mutableStateOf(false) }
    var showCrateRush by remember { mutableStateOf(false) }
    var blendSummaryText by remember { mutableStateOf<String?>(null) }
    var showSettings by remember { mutableStateOf(false) }
    var showOpeningAnimation by rememberSaveable { mutableStateOf(OpeningLaunchGate.consumeColdLaunch()) }
    var showAbout by remember { mutableStateOf(false) }
    var showStudioHub by remember { mutableStateOf(false) }
    var showStreamingHub by remember { mutableStateOf(false) }
    var streamingHubTab by remember { mutableStateOf(1) }

    LaunchedEffect(Unit) {
        DualAudioCacheManager.warmUpAsync(context.applicationContext)
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { PluginStore(context.applicationContext).syncEnabledPluginsToRegistry() }
        }
    }
    var showDesignLab by remember { mutableStateOf(false) }
    var livingAtmosphereConfig by remember { mutableStateOf(LivingAtmosphereConfig()) }
    var glassLabConfig by remember { mutableStateOf(GlassLabConfig()) }
    var customUiProfiles by remember { mutableStateOf(sessionStore.loadCustomProfiles()) }
    val allUiProfiles = remember(customUiProfiles) {
        DesignerPlaygroundEngine.BUILT_IN_PROFILES + customUiProfiles
    }
    var activeUiProfile by remember {
        val savedId = sessionStore.loadActiveProfileId()
        val initial = (DesignerPlaygroundEngine.BUILT_IN_PROFILES + customUiProfiles)
            .firstOrNull { it.id == savedId }
            ?: DesignerPlaygroundEngine.BUILT_IN_PROFILES.first()
        mutableStateOf(initial)
    }
    var trackChangeNonce by remember { mutableStateOf(0) }
    val spatialAudioEngine = remember(activity) { SpatialAudioEngine(activity.applicationContext) }
    val auracastManager = remember(activity) { AuracastBroadcastManager(activity.applicationContext) }
    val lanEngine = remember(activity) { LanSyncAndMeshEngine(activity.applicationContext) }
    val systemHardeningMonitor = remember(activity) {
        SystemHardeningMonitor(activity.applicationContext) {
            // Release non-essential caches when Android 17 MemoryLimiter trims background memory
        }
    }
    val systemHealth by systemHardeningMonitor.snapshot.collectAsState()
    var availableUpdate by remember { mutableStateOf<UpdatePromptState?>(null) }
    var updateStatusText by remember { mutableStateOf<String?>(null) }
    val appScope = rememberCoroutineScope()

    var streamTracksById by remember { mutableStateOf(sessionStore.loadSavedStreamTracks()) }
    var endlessOnlinePage by remember { mutableStateOf(0) }
    var isRefillingOnlineQueue by remember { mutableStateOf(false) }
    var onlineRefillJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var lastMedia3CompletedKey by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(activity) {
        com.prathyushin.musicgallery.playback.UnifiedQueueRepository.attachContext(activity.applicationContext)
    }
    val unifiedQueueState by com.prathyushin.musicgallery.playback.UnifiedQueueRepository.state.collectAsState()
    val tracksById = remember(tracks, streamTracksById) { tracks.associateBy { it.id } + streamTracksById }
    LaunchedEffect(favorites, playlists, streamTracksById) {
        val referencedIds = favorites + playlists.flatMap { it.trackIds }
        val toPersist = streamTracksById.filterKeys { it in referencedIds }
        sessionStore.saveSavedStreamTracks(toPersist)
    }

    var isPodcastMode by remember { mutableStateOf(sessionStore.getAppMode() == SessionStore.MODE_PODCAST) }
    var userName by remember { mutableStateOf(sessionStore.getUserName()) }
    var userBio by remember { mutableStateOf(sessionStore.getUserBio()) }
    var userRegion by remember { mutableStateOf(sessionStore.getUserRegion()) }
    var showOnboardingDialog by remember { mutableStateOf(!sessionStore.isOnboardingCompleted()) }
    var showProfile by remember { mutableStateOf(false) }
    var customization by remember { mutableStateOf(sessionStore.loadCustomization()) }
    var seasonPref by remember {
        mutableStateOf(
            runCatching { SeasonPreference.valueOf(sessionStore.getSeasonPreference()) }
                .getOrDefault(SeasonPreference.AUTO)
        )
    }
    var liveWeatherEnabled by remember { mutableStateOf(sessionStore.isLiveWeatherEnabled()) }
    var hasLocationPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        )
    }
    var liveWeatherSeason by remember {
        mutableStateOf<ActiveSeason?>(
            sessionStore.getLastWeatherCode()?.let { code ->
                sessionStore.getLastWeatherTempC()?.let { temp ->
                    LiveWeatherService.mapWeatherToSeason(code, temp)
                }
            }
        )
    }
    var liveWeatherTempC by remember { mutableStateOf(sessionStore.getLastWeatherTempC()) }
    var liveWeatherCode by remember { mutableStateOf(sessionStore.getLastWeatherCode()) }
    var weatherStatusText by remember {
        mutableStateOf(sessionStore.getLastWeatherSummary().takeIf { it.isNotBlank() })
    }
    var backupStatusText by remember { mutableStateOf<String?>(null) }

    val activeSeason = remember(seasonPref, userRegion, liveWeatherSeason, liveWeatherEnabled) {
        resolveActiveSeason(
            preference = seasonPref,
            region = userRegion,
            liveWeatherSeason = if (liveWeatherEnabled) liveWeatherSeason else null
        )
    }

    fun refreshLiveWeather() {
        if (!liveWeatherEnabled) {
            liveWeatherSeason = null
            return
        }
        hasLocationPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        weatherStatusText = if (hasLocationPermission) {
            "Syncing accurate local weather…"
        } else {
            "Detecting local weather…"
        }
        appScope.launch {
            LiveWeatherService.fetchCurrentWeatherForLocation(context.applicationContext)
                .onSuccess { snap ->
                    liveWeatherSeason = snap.mappedSeason
                    liveWeatherTempC = snap.temperatureC
                    liveWeatherCode = snap.weatherCode
// Preserve user's explicit Global / India region choice during weather refreshes
                    weatherStatusText = "${snap.formattedSummary} · ${snap.mappedSeason.badge}"
                    sessionStore.saveLastWeatherSnapshot(snap.formattedSummary, snap.temperatureC, snap.weatherCode)
                }
                .onFailure {
                    weatherStatusText = sessionStore.getLastWeatherSummary()
                        .takeIf { s -> s.isNotBlank() }
                        ?: "Offline · using calendar season"
                }
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasLocationPermission = granted
        refreshLiveWeather()
    }

    val backupExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            backupStatusText = "Exporting backup…"
            appScope.launch {
                val res = withContext(Dispatchers.IO) {
                    val db = MusicGalleryDatabase(context.applicationContext)
                    try {
                        BackupManager.exportToUri(context.applicationContext, uri, db, sessionStore)
                    } finally {
                        db.close()
                    }
                }
                backupStatusText = res.fold(
                    onSuccess = { s ->
                        "Exported ${s.favoriteCount} favorites, ${s.playlistCount} playlists, ${s.playEventCount} plays"
                    },
                    onFailure = { err -> "Export failed: ${err.message ?: "Unknown error"}" }
                )
            }
        }
    }

    val backupImportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            backupStatusText = "Restoring backup…"
            appScope.launch {
                val res = withContext(Dispatchers.IO) {
                    val db = MusicGalleryDatabase(context.applicationContext)
                    try {
                        BackupManager.importFromUri(context.applicationContext, uri, db, sessionStore)
                    } finally {
                        db.close()
                    }
                }
                res.onSuccess { s ->
                    userName = sessionStore.getUserName()
                    userRegion = sessionStore.getUserRegion()
                    seasonPref = runCatching { SeasonPreference.valueOf(sessionStore.getSeasonPreference()) }
                        .getOrDefault(SeasonPreference.AUTO)
                    customization = sessionStore.loadCustomization()
                    liveWeatherEnabled = sessionStore.isLiveWeatherEnabled()
                    libraryViewModel.scanLibrary()
                    backupStatusText = "Restored ${s.favoriteCount} favorites, ${s.playlistCount} playlists, ${s.playEventCount} plays"
                }.onFailure { err ->
                    backupStatusText = "Restore failed: ${err.message ?: "Invalid file"}"
                }
            }
        }
    }
    var showSeasonDialog by remember { mutableStateOf(false) }
    var showCustomizeDialog by remember { mutableStateOf(false) }
    var showQuickToolsSheet by remember { mutableStateOf(false) }
    var themeSpreadNonce by remember { mutableStateOf(0) }
    var inspectedTrack by remember { mutableStateOf<Track?>(null) }

    var destination by remember { mutableStateOf(AppDestination.HOME) }
    val youtubePlugin = ExplorerPluginRegistry.youtubePlugin
    val youtubeFlagEnabled by ExplorerFeatureFlags.youtubeEnabled.collectAsState()
    val nuclearArmed = NuclearSwitch.isArmed(context)
    val youtubeExplorerEnabled = !nuclearArmed && youtubePlugin != null && youtubeFlagEnabled
    val jioSaavnFlagEnabled by ExplorerFeatureFlags.jioSaavnEnabled.collectAsState()
    val jioSaavnExplorerEnabled = !nuclearArmed && jioSaavnFlagEnabled
    var explorerSegment by remember { mutableStateOf(0) } // Unified Streaming World
    var youtubeSubMode by remember { mutableStateOf(0) }
    var showStreamingSelfHealSheet by remember { mutableStateOf(false) }
    var showYtZeroLoginImportSheet by remember { mutableStateOf(false) }
    var sandboxTargetUrl by remember { mutableStateOf<String?>(null) }
    var sandboxEverOpened by remember { mutableStateOf(false) }
    var sandboxWebViewRef by remember { mutableStateOf<WebView?>(null) }
    var activeSandboxTrack by remember { mutableStateOf<Track?>(null) }
    var sandboxIsPlaying by remember { mutableStateOf(false) }
    var sandboxPosMs by remember { mutableStateOf(0L) }
    var sandboxDurMs by remember { mutableStateOf(180_000L) }
    val sandboxListeningTracker = remember { ListeningTimeTracker() }
    val likedSandboxTracks = remember(favorites, playlists, streamTracksById) {
        val ytLikedPl = playlists.firstOrNull {
            it.name.equals(YoutubeSandboxBridge.YOUTUBE_LIKED_PLAYLIST_NAME, ignoreCase = true)
        }
        val likedIds = favorites + (ytLikedPl?.trackIds ?: emptyList())
        likedIds.distinct()
            .mapNotNull { streamTracksById[it] }
            .filter { YoutubeSandboxBridge.isSandboxTrack(it) }
    }
    val likedSandboxVideoIds = remember(likedSandboxTracks) {
        likedSandboxTracks.mapNotNull { YoutubeSandboxBridge.extractVideoIdFromUri(it.contentUri) }.toSet()
    }
    LaunchedEffect(Unit) {
        ExplorerFeatureFlags.syncFromPrefs(context, defaultEnabled = youtubePlugin != null)
    }
    LaunchedEffect(youtubeExplorerEnabled) {
        if (!youtubeExplorerEnabled) explorerSegment = 0
    }
    var libraryTab by remember { mutableStateOf(LibraryTab.PLAYLISTS) }
    LaunchedEffect(Unit) {
        OfflineDownloadManager.initialize(context.applicationContext)
        com.prathyushin.musicgallery.podcast.PodcastIntelligenceEngine.hydrateKnownPodcastIds(context.applicationContext)
    }
    var activeDetail by remember { mutableStateOf<CollectionDetail?>(null) }
    var isBottomChromeCollapsed by remember { mutableStateOf(false) }

    val m3u8ExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("audio/x-mpegurl")
    ) { uri ->
        val detailSnapshot = activeDetail
        if (uri != null && detailSnapshot != null) {
            appScope.launch {
                val res = withContext(Dispatchers.IO) {
                    LibraryHygiene.exportM3u8ToUri(
                        context = context.applicationContext,
                        uri = uri,
                        playlistName = detailSnapshot.title,
                        tracks = detailSnapshot.tracks
                    )
                }
                val msg = res.fold(
                    onSuccess = { count -> "Playlist exported ($count songs)" },
                    onFailure = { "Couldn't export playlist" }
                )
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
        }
    }

    val folderPlaylistImportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            Toast.makeText(context, "Importing folder as playlist…", Toast.LENGTH_SHORT).show()
            appScope.launch {
                val res = withContext(Dispatchers.IO) {
                    PlaylistFolderImporter.importFolderUriAsPlaylist(
                        context = context.applicationContext,
                        treeUri = treeUri,
                        libraryTracks = libraryViewModel.tracks.value
                    )
                }
                if (res.matchedTracks.isNotEmpty()) {
                    libraryViewModel.createPlaylistWithTracks(
                        name = res.playlistName,
                        trackIds = res.matchedTracks.map { it.id }
                    )
                    Toast.makeText(
                        context,
                        "Created playlist '${res.playlistName}' (${res.matchedTracks.size} songs)",
                        Toast.LENGTH_LONG
                    ).show()
                } else {
                    Toast.makeText(
                        context,
                        "No local music tracks matched inside '${res.playlistName}'. Try rescanning library first.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    val ghostTracks by libraryViewModel.ghostTracks.collectAsState()
    var showWantedTracksDialog by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        libraryViewModel.refreshGhostTracks()
    }

    val csvImportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            Toast.makeText(context, "Importing CSV playlist locally…", Toast.LENGTH_SHORT).show()
            appScope.launch {
                val summary = withContext(Dispatchers.IO) {
                    com.prathyushin.musicgallery.data.PlaylistImportUriRunner.importCsvUri(
                        context = context.applicationContext,
                        uri = uri,
                        localTracks = libraryViewModel.tracks.value
                    )
                }
                if (summary.catalogMatches.isNotEmpty()) {
                    streamTracksById = streamTracksById + summary.catalogMatches.associate { it.track.id to it.track }
                }
                val matched = summary.allMatchedTracks
                if (matched.isNotEmpty() || summary.orderedCatalogIds.isNotEmpty()) {
                    libraryViewModel.createPlaylistWithTracks(
                        name = summary.playlistName,
                        trackIds = matched.map { it.id },
                        catalogIds = summary.orderedCatalogIds
                    )
                }
                libraryViewModel.refreshGhostTracks()
                val msg = if (summary.totalRows == 0) {
                    "No valid CSV playlist rows found. Expected Track Name & Artist columns."
                } else {
                    "Imported '${summary.playlistName}': ${summary.localMatches.size} local, " +
                        "${summary.catalogMatches.size} open catalog, ${summary.unmatchedRows.size} ghost"
                }
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            }
        }
    }

    val m3u8ImportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            appScope.launch {
                val res = withContext(Dispatchers.IO) {
                    PlaylistFolderImporter.importM3u8UriAsPlaylist(
                        context = context.applicationContext,
                        uri = uri,
                        libraryTracks = libraryViewModel.tracks.value
                    )
                }
                if (res.matchedTracks.isNotEmpty()) {
                    libraryViewModel.createPlaylistWithTracks(
                        name = res.playlistName,
                        trackIds = res.matchedTracks.map { it.id }
                    )
                    Toast.makeText(
                        context,
                        "Imported '${res.playlistName}' (${res.matchedTracks.size} songs)",
                        Toast.LENGTH_LONG
                    ).show()
                } else {
                    Toast.makeText(context, "No matching library tracks found in playlist file.", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val tasteCardExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            appScope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        val card = TasteCard(
                            userName = userName.ifBlank { "Music Gallery Listener" },
                            topArtists = yearlyWrap.topArtists.map { it.artist }.ifEmpty { artists.take(8).map { it.name } },
                            avgEnergy = yearlyWrap.avgEnergyProxy ?: 0.55f,
                            listenerRhythm = yearlyWrap.listenerRhythmLabel
                        )
                        val json = TasteBlendEngine.serializeTasteCard(card)
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(json.toByteArray(Charsets.UTF_8))
                            out.flush()
                        } ?: error("Cannot write file")
                    }.isSuccess
                }
                blendSummaryText = if (ok) "Taste Card saved — ready to share with a friend!" else "Couldn't save your Taste Card."
            }
        }
    }

    val tasteCardImportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            appScope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        val raw = context.contentResolver.openInputStream(uri)?.use { InputSanitizer.readBoundedUtf8(it, maxBytes = 256 * 1024) }.orEmpty()
                        val friendCard = TasteBlendEngine.parseTasteCard(raw) ?: error("Invalid Taste Card file")
                        val myCard = TasteCard(
                            userName = userName.ifBlank { "Me" },
                            topArtists = yearlyWrap.topArtists.map { it.artist }.ifEmpty { artists.take(8).map { it.name } },
                            avgEnergy = yearlyWrap.avgEnergyProxy ?: 0.55f,
                            listenerRhythm = yearlyWrap.listenerRhythmLabel
                        )
                        TasteBlendEngine.computeBlend(myCard, friendCard, libraryViewModel.tracks.value)
                    }
                }
                result.onSuccess { blend ->
                    val sharedText = if (blend.sharedArtists.isNotEmpty()) {
                        " · Shared: ${blend.sharedArtists.take(3).joinToString(", ")}"
                    } else ""
                    blendSummaryText = "${blend.compatibilityPercent}% Taste Match with ${blend.friendName}$sharedText"
                    if (blend.blendTracks.isNotEmpty()) {
                        activeDetail = CollectionDetail(
                            title = "Blend with ${blend.friendName}",
                            subtitle = "${blend.compatibilityPercent}% Taste Match",
                            tracks = blend.blendTracks
                        )
                    }
                }.onFailure {
                    blendSummaryText = "Couldn't read that Taste Card file."
                }
            }
        }
    }


    var showPlayer by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var trackForPlaylistDialog by remember { mutableStateOf<Track?>(null) }
    var trackForArtworkDialog by remember { mutableStateOf<Track?>(null) }
    var activePalette by remember { mutableStateOf(ArtworkPalette.Default) }
    var sessionRestored by remember { mutableStateOf(false) }

    var lastTrackedId by remember { mutableStateOf<Long?>(null) }
    var lastTrackedPosMs by remember { mutableStateOf(0L) }
    var lastTrackedDurMs by remember { mutableStateOf(0L) }

    val controller = remember {
        PlaybackController(
            context = activity.applicationContext,
            onTrackStarted = { startedTrackId ->
                val prevId = lastTrackedId
                if (prevId != null && prevId != startedTrackId) {
                    val playedMs = lastTrackedPosMs
                    val durMs = lastTrackedDurMs
                    val prevTrack = libraryViewModel.tracks.value.firstOrNull { it.id == prevId }
                        ?: streamTracksById[prevId]
                    when {
                        playedMs in 1L..9_999L -> libraryViewModel.recordRadioEvent(prevId, RadioEventType.EARLY_SKIP, playedMs)
                        durMs > 0L && playedMs >= (durMs * 0.80).toLong() -> libraryViewModel.recordRadioEvent(prevId, RadioEventType.COMPLETE, playedMs)
                    }
                    if (prevTrack != null) {
                        val isEarlySkip = playedMs in 1L..20_000L
                        val isCompleted = durMs > 0L && playedMs >= (durMs * 0.75).toLong()
                        libraryViewModel.recordUnifiedListeningEvent(
                            track = prevTrack,
                            playedMs = playedMs,
                            durationMs = durMs,
                            isCompleted = isCompleted,
                            isEarlySkip = isEarlySkip,
                            prevTrackKey = lastMedia3CompletedKey
                        )
                        if (isCompleted) {
                            lastMedia3CompletedKey = prevTrack.resolvedStableKey()
                        }
                        ScrobbleQueueEngine.enqueueIfQualified(prevTrack, playedMs)
                    }
                }
                lastTrackedId = startedTrackId
                lastTrackedPosMs = 0L
                val startedTrack = libraryViewModel.tracks.value.firstOrNull { it.id == startedTrackId }
                    ?: streamTracksById[startedTrackId]
                lastTrackedDurMs = startedTrack?.durationMs ?: 0L
            },
            onListeningFlushed = { flush ->
                val track = libraryViewModel.tracks.value.firstOrNull { it.id == flush.trackId }
                    ?: streamTracksById[flush.trackId]
                if (track != null) {
                    libraryViewModel.recordListeningTime(track, flush.listenedMs)
                }
            }
        )
    }

    val media3Playing by controller.isPlaying.collectAsState()
    val currentMediaId by controller.currentMediaId.collectAsState()
    val media3PositionMs by controller.positionMs.collectAsState()
    val media3DurationMs by controller.durationMs.collectAsState()

    // Global Brave-Shielded YT Client controller lifted to app root so playback survives tab switches
    // and flows into Mini-Player, Now Playing, Notification, Lock Screen, Widgets, Stats & Algorithm
    val ytClientController = rememberYtClientController()
    val jioSaavnController = rememberJioSaavnController()
    var audioOutputProfileVersion by remember { mutableStateOf(0) }
    val rawAudioOutput by remember(context) {
        SmartAudioOutputEngine.observeActiveOutput(context)
    }.collectAsState(initial = remember(context) { SmartAudioOutputEngine.detectCurrentOutput(context) })
    val activeAudioOutput = remember(rawAudioOutput, audioOutputProfileVersion) {
        val saved = SmartAudioOutputEngine.getDeviceProfile(context, rawAudioOutput.deviceKey)
        if (saved.customCategory != null) {
            rawAudioOutput.copy(category = saved.customCategory, isUserTagged = true)
        } else {
            rawAudioOutput
        }
    }
    val activeAudioOutputProfile = remember(activeAudioOutput.deviceKey, audioOutputProfileVersion) {
        SmartAudioOutputEngine.getDeviceProfile(context, activeAudioOutput.deviceKey)
    }
    val isNetworkOnline by remember(context) {
        OfflineResilienceEngine.observeOnlineStatus(context)
    }.collectAsState(initial = remember(context) { OfflineResilienceEngine.isOnlineNow(context) })
    var offlineResumeBookmark by remember { mutableStateOf<OfflineResumeBookmark?>(null) }
    var offlineFailoverActive by remember { mutableStateOf(false) }

    // Feature 3: Becoming-Noisy disconnect guard across BOTH YT Client and Media3
    DisposableEffect(context, ytClientController, jioSaavnController, controller) {
        val noisyReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: android.content.Context?, intent: android.content.Intent?) {
                if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                    ytClientController.pause()
                    jioSaavnController.pause()
                    controller.pause()
                }
            }
        }
        val filter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(noisyReceiver, filter, android.content.Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            context.registerReceiver(noisyReceiver, filter)
        }
        onDispose {
            runCatching { context.unregisterReceiver(noisyReceiver) }
        }
    }


    // Single authoritative audio engine selector: 0 = Media3, 1 = Native YT Client, 2 = Web Sandbox, 3 = Native JioSaavn Client
    var activeAudioEngine by remember { mutableStateOf(0) }
    val activeEngineIsYt = activeAudioEngine == 1
    val activeEngineIsJioSaavn = activeAudioEngine == 3
    var lastYtCompletedKey by remember { mutableStateOf<String?>(null) }

    fun pauseWebSandboxNow() {
        val wv = sandboxWebViewRef
        if (wv != null) {
            wv.post {
                wv.evaluateJavascript(
                    "(function(){ try { var mp = document.getElementById('movie_player'); if (mp && mp.pauseVideo) mp.pauseVideo(); document.querySelectorAll('video, audio').forEach(function(m){ if (!m.paused) m.pause(); }); } catch(e){} })();",
                    null
                )
            }
        }
        sandboxIsPlaying = false
    }

    LaunchedEffect(media3Playing) {
        if (media3Playing && activeAudioEngine != 0) {
            activeAudioEngine = 0
            ytClientController.pause()
            jioSaavnController.pause()
            pauseWebSandboxNow()
        }
    }
    LaunchedEffect(jioSaavnExplorerEnabled) {
        if (!jioSaavnExplorerEnabled) {
            jioSaavnController.pause()
            if (activeAudioEngine == 3) activeAudioEngine = 0
        }
    }
    LaunchedEffect(jioSaavnController, favorites) {
        jioSaavnController.isFavoriteTrackProvider = { id -> id in favorites }
    }

    LaunchedEffect(youtubeExplorerEnabled) {
        if (!youtubeExplorerEnabled) {
            explorerSegment = 0
            ytClientController.pause()
            pauseWebSandboxNow()
            activeSandboxTrack = null
            if (activeAudioEngine != 0) activeAudioEngine = 0
        }
    }
    LaunchedEffect(ytClientController, favorites) {
        ytClientController.isFavoriteTrackProvider = { id -> id in favorites }
    }

    fun triggerOfflineFailover(seedTrack: Track, stalledPositionMs: Long = 0L) {
        offlineResumeBookmark = OfflineResumeBookmark(
            track = seedTrack,
            positionMs = stalledPositionMs.coerceAtLeast(0L)
        )
        val plan = OfflineResilienceEngine.buildOfflineFailoverPlan(
            seed = seedTrack,
            localLibrary = tracks,
            favoriteIds = favorites,
            outputCategory = activeAudioOutput.category,
            limit = 20
        )
        ytClientController.pause()
        jioSaavnController.pause()
        pauseWebSandboxNow()
        if (plan.tracks.isNotEmpty()) {
            offlineFailoverActive = true
            activeAudioEngine = 0
            com.prathyushin.musicgallery.playback.UnifiedQueueRepository.setQueue(
                tracks = plan.tracks,
                activeIndex = 0,
                route = com.prathyushin.musicgallery.playback.PlaybackRoute.MEDIA3_NATIVE,
                seedOrigin = com.prathyushin.musicgallery.playback.QueueOrigin.AUTO_RECOMMENDED,
                upcomingOrigin = com.prathyushin.musicgallery.playback.QueueOrigin.AUTO_RECOMMENDED
            )
            controller.playQueue(plan.tracks, 0)
        } else {
            offlineFailoverActive = true
            controller.pause()
        }
    }

    fun playMasterQueueTrack(target: Track) {
        val onlineNow = OfflineResilienceEngine.isOnlineNow(context)
        if (!onlineNow && OfflineResilienceEngine.requiresNetwork(target)) {
            triggerOfflineFailover(seedTrack = target, stalledPositionMs = 0L)
            return
        }
        val effectiveTarget = if (!onlineNow) {
            OfflineResilienceEngine.resolveOfflinePlayableTrack(target) ?: target
        } else {
            target
        }
        val route = com.prathyushin.musicgallery.playback.VibeLockedMasterConductor.routeForTrack(effectiveTarget)
        com.prathyushin.musicgallery.playback.UnifiedQueueRepository.syncActiveTrackFromEngine(
            trackId = effectiveTarget.id,
            stableKey = effectiveTarget.resolvedStableKey(),
            route = route
        )
        if (com.prathyushin.musicgallery.playback.VibeLockedMasterConductor.isYtTrack(effectiveTarget)) {
            val ytTarget = YtClientDomBridge.fromTrack(effectiveTarget)
            if (ytTarget != null) {
                controller.pause()
                jioSaavnController.pause()
                pauseWebSandboxNow()
                activeAudioEngine = 1
                ytClientController.playTrack(ytTarget)
            }
        } else if (com.prathyushin.musicgallery.playback.VibeLockedMasterConductor.isJioSaavnTrack(effectiveTarget)) {
            val jsTarget = JioSaavnDomBridge.fromTrack(effectiveTarget)
            if (jsTarget != null) {
                controller.pause()
                ytClientController.pause()
                pauseWebSandboxNow()
                activeAudioEngine = 3
                jioSaavnController.playTrack(jsTarget)
            }
        } else {
            ytClientController.pause()
            jioSaavnController.pause()
            pauseWebSandboxNow()
            activeAudioEngine = 0
            if (HybridEndlessQueueEngine.isOnlineTrack(effectiveTarget)) {
                streamTracksById = streamTracksById + (effectiveTarget.id to effectiveTarget)
            }
            controller.playQueue(listOf(effectiveTarget), 0)
        }
    }

    fun advanceMasterQueue(delta: Int): Boolean {
        val uState = com.prathyushin.musicgallery.playback.UnifiedQueueRepository.state.value
        val onlineNow = OfflineResilienceEngine.isOnlineNow(context)
        if (uState.entries.size > 1 && uState.activeIndex >= 0) {
            val nextIdx = OfflineResilienceEngine.findNextPlayableIndex(
                queue = uState.entries.map { it.track },
                startIndex = uState.activeIndex,
                delta = delta,
                isOnline = onlineNow
            )
            if (nextIdx in uState.entries.indices) {
                playMasterQueueTrack(uState.entries[nextIdx].track)
                return true
            }
        }
        if (!onlineNow) {
            val seed = uState.entries.getOrNull(uState.activeIndex)?.track
                ?: ytClientController.currentAsTrack
                ?: jioSaavnController.currentAsTrack
                ?: currentMediaId?.toLongOrNull()?.let { cid -> tracks.firstOrNull { it.id == cid } }
            if (seed != null) {
                triggerOfflineFailover(seedTrack = seed, stalledPositionMs = 0L)
                return true
            }
        }
        return false
    }

    LaunchedEffect(controller, ytClientController, jioSaavnController) {
        controller.onSleepTimerExpired = {
            ytClientController.pause()
            jioSaavnController.pause()
            pauseWebSandboxNow()
        }
    }
    LaunchedEffect(ytClientController) {
        ytClientController.onOfflineBufferStalled = { ytTrack, posMs ->
            triggerOfflineFailover(ytTrack.toTrack(), stalledPositionMs = posMs)
        }
        ytClientController.onRequestNextFromConductor = { _ ->
            if (isPodcastMode) {
                val curMs = (ytClientController.playbackState.currentSec * 1000.0).toLong()
                ytClientController.seekTo(curMs + 30_000L)
                true
            } else {
                advanceMasterQueue(+1)
            }
        }
        ytClientController.onRequestPreviousFromConductor = {
            if (isPodcastMode) {
                val curMs = (ytClientController.playbackState.currentSec * 1000.0).toLong()
                ytClientController.seekTo((curMs - 15_000L).coerceAtLeast(0L))
                true
            } else {
                advanceMasterQueue(-1)
            }
        }
        ytClientController.onTrackActivated = { ytTrack ->
            val isPod = com.prathyushin.musicgallery.podcast.PodcastIntelligenceEngine.isKnownPodcastId(ytTrack.videoId)
            val asTrack = ytTrack.toTrack()
            if (!isPod) {
                streamTracksById = streamTracksById + (asTrack.id to asTrack)
            }
            activeAudioEngine = 1
            controller.pause()
            jioSaavnController.pause()
            pauseWebSandboxNow()
            if (isPod) {
                com.prathyushin.musicgallery.podcast.PodcastIntelligenceEngine.recordEpisodeStarted(
                    context = activity.applicationContext,
                    episodeId = ytTrack.videoId,
                    title = ytTrack.title,
                    creator = ytTrack.artist,
                    artworkUrl = ytTrack.artworkUrl,
                    durationMs = ytTrack.durationSec * 1000L,
                    isYtPodcast = true
                )
            } else {
                runCatching { OnlineFeedFreshnessEngine(activity.applicationContext).recordPlayedTrack(asTrack) }
                val currentMaster = com.prathyushin.musicgallery.playback.UnifiedQueueRepository.state.value
                val alreadyInMaster = currentMaster.entries.any { it.track.id == asTrack.id }
                if (!alreadyInMaster) {
                    val ytPool = ytClientController.tracks.map { it.toTrack() }
                    val openPool = streamTracksById.values.filter {
                        HybridEndlessQueueEngine.isOnlineTrack(it) &&
                            !com.prathyushin.musicgallery.playback.VibeLockedMasterConductor.isYtTrack(it)
                    }
                    val initialMixed = com.prathyushin.musicgallery.playback.VibeLockedMasterConductor.buildVibeLockedMixedQueue(
                        seed = asTrack,
                        localPool = tracks,
                        openPool = openPool,
                        ytPool = ytPool,
                        jioSaavnPool = jioSaavnController.tracks.map { it.toTrack() },
                        favoriteIds = favorites,
                        outputCategory = activeAudioOutput.category,
                        limit = 24
                    )
                    com.prathyushin.musicgallery.playback.UnifiedQueueRepository.setQueue(
                        tracks = initialMixed,
                        activeIndex = 0,
                        route = com.prathyushin.musicgallery.playback.PlaybackRoute.YOUTUBE_VISIBLE_PLAYER,
                        seedOrigin = com.prathyushin.musicgallery.playback.QueueOrigin.SEED,
                        upcomingOrigin = com.prathyushin.musicgallery.playback.QueueOrigin.AUTO_RECOMMENDED
                    )
                }
            }
        }
        ytClientController.onListeningTimeDelta = { ytTrack, deltaMs ->
            if (com.prathyushin.musicgallery.podcast.PodcastIntelligenceEngine.isKnownPodcastId(ytTrack.videoId)) {
                val posMs = (ytClientController.playbackState.currentSec * 1000.0).toLong().coerceAtLeast(0L)
                val durMs = (ytClientController.playbackState.durationSec * 1000.0).toLong()
                    .coerceAtLeast(ytTrack.durationSec * 1000L)
                com.prathyushin.musicgallery.podcast.PodcastIntelligenceEngine.recordListeningEvent(
                    context = activity.applicationContext,
                    event = com.prathyushin.musicgallery.podcast.PodcastListeningEvent(
                        episodeId = ytTrack.videoId,
                        title = ytTrack.title,
                        creator = ytTrack.artist,
                        topicTags = com.prathyushin.musicgallery.podcast.PodcastIntelligenceEngine.inferTopics(ytTrack.title, ytTrack.artist),
                        language = com.prathyushin.musicgallery.podcast.PodcastIntelligenceEngine.inferLanguage(ytTrack.title, ytTrack.artist),
                        durationMs = durMs,
                        playedMs = deltaMs,
                        positionMs = posMs,
                        isCompleted = durMs > 0L && posMs >= (durMs * 0.90).toLong(),
                        isEarlySkip = false,
                        isYtPodcast = true,
                        artworkUrl = ytTrack.artworkUrl
                    )
                )
            } else if (YoutubeSandboxBridge.isStatsSyncEnabled(context)) {
                val asTrack = ytTrack.toTrack(liveDurationSec = ytClientController.playbackState.durationSec)
                streamTracksById = streamTracksById + (asTrack.id to asTrack)
                libraryViewModel.recordListeningTime(asTrack, deltaMs)
            }
        }
        ytClientController.onTrackCompletedOrSwitched = { ytTrack, playedMs, durMs, isCompleted, isEarlySkip ->
            if (com.prathyushin.musicgallery.podcast.PodcastIntelligenceEngine.isKnownPodcastId(ytTrack.videoId)) {
                com.prathyushin.musicgallery.podcast.PodcastIntelligenceEngine.recordListeningEvent(
                    context = activity.applicationContext,
                    event = com.prathyushin.musicgallery.podcast.PodcastListeningEvent(
                        episodeId = ytTrack.videoId,
                        title = ytTrack.title,
                        creator = ytTrack.artist,
                        topicTags = com.prathyushin.musicgallery.podcast.PodcastIntelligenceEngine.inferTopics(ytTrack.title, ytTrack.artist),
                        language = com.prathyushin.musicgallery.podcast.PodcastIntelligenceEngine.inferLanguage(ytTrack.title, ytTrack.artist),
                        durationMs = durMs,
                        playedMs = playedMs,
                        positionMs = playedMs,
                        isCompleted = isCompleted,
                        isEarlySkip = isEarlySkip,
                        isYtPodcast = true,
                        artworkUrl = ytTrack.artworkUrl
                    )
                )
            } else if (YoutubeSandboxBridge.isStatsSyncEnabled(context)) {
                val asTrack = ytTrack.toTrack(liveDurationSec = durMs / 1000.0)
                streamTracksById = streamTracksById + (asTrack.id to asTrack)
                libraryViewModel.recordYtClientAlgorithmSignal(
                    track = asTrack,
                    playedMs = playedMs,
                    durationMs = durMs,
                    isCompleted = isCompleted,
                    isEarlySkip = isEarlySkip,
                    prevTrackKey = lastYtCompletedKey
                )
                when {
                    isEarlySkip -> HybridEndlessQueueEngine.recordEarlySkip(asTrack)
                    isCompleted -> {
                        HybridEndlessQueueEngine.recordCompletedTrack(asTrack)
                        lastYtCompletedKey = asTrack.resolvedStableKey()
                    }
                }
                ScrobbleQueueEngine.enqueueIfQualified(asTrack, playedMs)
            }
        }
        ytClientController.onRelatedTracksFetched = { seedYt, relatedList ->
            if (!com.prathyushin.musicgallery.podcast.PodcastIntelligenceEngine.isKnownPodcastId(seedYt.videoId)) {
                val seedTrack = seedYt.toTrack()
                val relatedTracks = relatedList.map { it.toTrack() }
                streamTracksById = streamTracksById + relatedTracks.associateBy { it.id }
                val expectedGen = com.prathyushin.musicgallery.playback.UnifiedQueueRepository.currentGeneration
                val topArtists = weeklyStats.topArtists.map { it.artist }
                val vibeLocked = com.prathyushin.musicgallery.playback.VibeLockedMasterConductor.buildVibeLockedMixedQueue(
                    seed = seedTrack,
                    localPool = tracks,
                    openPool = emptyList(),
                    ytPool = relatedTracks,
                    jioSaavnPool = jioSaavnController.tracks.map { it.toTrack() },
                    favoriteIds = favorites,
                    topArtistNames = topArtists,
                    outputCategory = activeAudioOutput.category,
                    limit = 20
                ).drop(1)
                if (vibeLocked.isNotEmpty()) {
                    com.prathyushin.musicgallery.playback.UnifiedQueueRepository.replaceAutoTailPreservingManual(
                        upcomingTracks = vibeLocked,
                        expectedGeneration = expectedGen
                    )
                }
            }
        }
        ytClientController.onToggleFavoriteTrack = { favTrack ->
            streamTracksById = streamTracksById + (favTrack.id to favTrack)
            libraryViewModel.toggleFavorite(favTrack.id)
        }
    }

    LaunchedEffect(jioSaavnController) {
        jioSaavnController.onOfflineBufferStalled = { jsTrack, posMs ->
            triggerOfflineFailover(jsTrack.toTrack(), stalledPositionMs = posMs)
        }
        jioSaavnController.onRequestNextFromConductor = { _ -> advanceMasterQueue(+1) }
        jioSaavnController.onRequestPreviousFromConductor = { advanceMasterQueue(-1) }
        jioSaavnController.onTrackActivated = { jsTrack ->
            val asTrack = jsTrack.toTrack()
            streamTracksById = streamTracksById + (asTrack.id to asTrack)
            activeAudioEngine = 3
            controller.pause()
            ytClientController.pause()
            pauseWebSandboxNow()
            runCatching { OnlineFeedFreshnessEngine(activity.applicationContext).recordPlayedTrack(asTrack) }

            val currentMaster = com.prathyushin.musicgallery.playback.UnifiedQueueRepository.state.value
            val alreadyInMaster = currentMaster.entries.any { it.track.id == asTrack.id }
            if (!alreadyInMaster || currentMaster.entries.size <= 1) {
                val ytPool = ytClientController.tracks.map { it.toTrack() }
                val jsPool = jioSaavnController.tracks.map { it.toTrack() }
                val openPool = streamTracksById.values.filter {
                    HybridEndlessQueueEngine.isOnlineTrack(it) &&
                        !com.prathyushin.musicgallery.playback.VibeLockedMasterConductor.isYtTrack(it) &&
                        !com.prathyushin.musicgallery.playback.VibeLockedMasterConductor.isJioSaavnTrack(it)
                }
                val initialMixed = com.prathyushin.musicgallery.playback.VibeLockedMasterConductor.buildVibeLockedMixedQueue(
                    seed = asTrack,
                    localPool = tracks,
                    openPool = openPool,
                    ytPool = ytPool,
                    jioSaavnPool = jsPool,
                    favoriteIds = favorites,
                    outputCategory = activeAudioOutput.category,
                    limit = 24
                )
                com.prathyushin.musicgallery.playback.UnifiedQueueRepository.setQueue(
                    tracks = initialMixed,
                    activeIndex = 0,
                    route = com.prathyushin.musicgallery.playback.PlaybackRoute.YOUTUBE_VISIBLE_PLAYER,
                    seedOrigin = com.prathyushin.musicgallery.playback.QueueOrigin.SEED,
                    upcomingOrigin = com.prathyushin.musicgallery.playback.QueueOrigin.AUTO_RECOMMENDED
                )
            }
        }
        jioSaavnController.onListeningTimeDelta = { jsTrack, deltaMs ->
            val asTrack = jsTrack.toTrack(liveDurationSec = jioSaavnController.playbackState.durationSec)
            streamTracksById = streamTracksById + (asTrack.id to asTrack)
            libraryViewModel.recordListeningTime(asTrack, deltaMs)
        }
        jioSaavnController.onTrackCompletedOrSwitched = { jsTrack, playedMs, durMs, isCompleted, isEarlySkip ->
            val asTrack = jsTrack.toTrack(liveDurationSec = durMs / 1000.0)
            streamTracksById = streamTracksById + (asTrack.id to asTrack)
            libraryViewModel.recordYtClientAlgorithmSignal(
                track = asTrack,
                playedMs = playedMs,
                durationMs = durMs,
                isCompleted = isCompleted,
                isEarlySkip = isEarlySkip,
                prevTrackKey = lastYtCompletedKey
            )
            when {
                isEarlySkip -> HybridEndlessQueueEngine.recordEarlySkip(asTrack)
                isCompleted -> {
                    HybridEndlessQueueEngine.recordCompletedTrack(asTrack)
                    lastYtCompletedKey = asTrack.resolvedStableKey()
                }
            }
            ScrobbleQueueEngine.enqueueIfQualified(asTrack, playedMs)
        }
        jioSaavnController.onRelatedTracksFetched = { seedJs, relatedList ->
            val seedTrack = seedJs.toTrack()
            val relatedTracks = relatedList.map { it.toTrack() }
            streamTracksById = streamTracksById + relatedTracks.associateBy { it.id }
            val expectedGen = com.prathyushin.musicgallery.playback.UnifiedQueueRepository.currentGeneration
            val topArtists = weeklyStats.topArtists.map { it.artist }
            val openPool = streamTracksById.values.filter {
                HybridEndlessQueueEngine.isOnlineTrack(it) &&
                    !com.prathyushin.musicgallery.playback.VibeLockedMasterConductor.isYtTrack(it) &&
                    !com.prathyushin.musicgallery.playback.VibeLockedMasterConductor.isJioSaavnTrack(it)
            }
            val combinedJsPool = (relatedTracks + jioSaavnController.tracks.map { it.toTrack() })
                .distinctBy { it.id }
            val vibeLocked = com.prathyushin.musicgallery.playback.VibeLockedMasterConductor.buildVibeLockedMixedQueue(
                seed = seedTrack,
                localPool = tracks,
                openPool = openPool,
                ytPool = ytClientController.tracks.map { it.toTrack() },
                jioSaavnPool = combinedJsPool,
                favoriteIds = favorites,
                topArtistNames = topArtists,
                outputCategory = activeAudioOutput.category,
                limit = 24
            ).drop(1)
            if (vibeLocked.isNotEmpty()) {
                com.prathyushin.musicgallery.playback.UnifiedQueueRepository.replaceAutoTailPreservingManual(
                    upcomingTracks = vibeLocked,
                    expectedGeneration = expectedGen
                )
            }
        }
        jioSaavnController.onToggleFavoriteTrack = { favTrack ->
            streamTracksById = streamTracksById + (favTrack.id to favTrack)
            libraryViewModel.toggleFavorite(favTrack.id)
        }
    }

    val playing = when {
        activeEngineIsYt -> ytClientController.playbackState.isPlaying
        activeEngineIsJioSaavn -> jioSaavnController.playbackState.isPlaying
        else -> media3Playing
    }
    LaunchedEffect(activeEngineIsYt, activeEngineIsJioSaavn, ytClientController.playbackState.isPlaying, jioSaavnController.playbackState.isPlaying, sandboxIsPlaying, media3Playing) {
        com.prathyushin.musicgallery.data.ActivePlaybackSignal.updateForBackend(
            "yt_client",
            activeEngineIsYt && ytClientController.playbackState.isPlaying
        )
        com.prathyushin.musicgallery.data.ActivePlaybackSignal.updateForBackend(
            "jiosaavn_client",
            activeEngineIsJioSaavn && jioSaavnController.playbackState.isPlaying
        )
        com.prathyushin.musicgallery.data.ActivePlaybackSignal.updateForBackend(
            "yt_sandbox",
            !media3Playing && !activeEngineIsYt && !activeEngineIsJioSaavn && sandboxIsPlaying
        )
    }
    val positionMs = when {
        activeEngineIsYt -> (ytClientController.playbackState.currentSec * 1000.0).toLong()
        activeEngineIsJioSaavn -> (jioSaavnController.playbackState.currentSec * 1000.0).toLong()
        else -> media3PositionMs
    }

    val durationMs = when {
        activeEngineIsYt -> (ytClientController.playbackState.durationSec * 1000.0).toLong()
            .coerceAtLeast(ytClientController.currentAsTrack?.durationMs ?: 0L)
        activeEngineIsJioSaavn -> (jioSaavnController.playbackState.durationSec * 1000.0).toLong()
            .coerceAtLeast(jioSaavnController.currentAsTrack?.durationMs ?: 0L)
        else -> media3DurationMs
    }
    val playbackSpeed by controller.playbackSpeed.collectAsState()
    val abLoop by controller.abLoop.collectAsState()
    val shuffleEnabled by controller.shuffleEnabled.collectAsState()
    val repeatMode by controller.repeatMode.collectAsState()
    val queueMediaIds by controller.queueMediaIds.collectAsState()
    val currentQueueIndex by controller.currentQueueIndex.collectAsState()
    val sleepTimerRemainingMs by controller.sleepTimerRemainingMs.collectAsState()
    val shuffleMode by controller.shuffleMode.collectAsState()
    val sleepSongsRemaining by controller.sleepSongsRemaining.collectAsState()

    // Core listening loop state (100% private on-device)
    var listeningFocus by remember { mutableStateOf(sessionStore.getListeningFocus()) }
    var weeklyGoalMinutes by remember { mutableStateOf(sessionStore.getWeeklyGoalMinutes()) }
    var completedSessionsCount by remember { mutableStateOf(sessionStore.getCompletedSessionsCount()) }
    var dailyReminderHour by remember { mutableStateOf(sessionStore.getDailyReminderHour()) }
    var sessionTracksPlayed by remember { mutableStateOf(0) }
    var sessionStartedAtMs by remember { mutableStateOf(0L) }
    var sessionCreditedThisRun by remember { mutableStateOf(false) }
    var prevSleepTimerMs by remember { mutableStateOf(0L) }
    var activeSessionSummary by remember { mutableStateOf<SessionProgressSnapshot?>(null) }


    LaunchedEffect(skipSilenceEnabled) {
        controller.setSkipSilenceEnabled(skipSilenceEnabled)
    }

    LaunchedEffect(musicHapticsEnabled) {
        if (musicHapticsSupported) {
            controller.setMusicHapticsEnabled(musicHapticsEnabled)
        }
    }

    DisposableEffect(shakeToSkipEnabled) {
        if (!shakeToSkipEnabled) {
            onDispose { }
        } else {
            val detector = ShakeDetector(context) {
                controller.next()
            }
            detector.start()
            onDispose {
                detector.stop()
            }
        }
    }
    val audioEffects by controller.audioEffects.collectAsState()

    val media3QueueTracks = remember(queueMediaIds, tracksById) {
        queueMediaIds.mapNotNull { id -> id.toLongOrNull()?.let { tracksById[it] } }
    }
    val media3CurrentTrack = remember(currentMediaId, tracksById, media3QueueTracks, currentQueueIndex) {
        currentMediaId?.toLongOrNull()?.let { tracksById[it] }
            ?: media3QueueTracks.getOrNull(currentQueueIndex)
    }
    val queueTracks = when {
        activeEngineIsYt -> unifiedQueueState.tracks.takeIf {
            unifiedQueueState.activeRoute == com.prathyushin.musicgallery.playback.PlaybackRoute.YOUTUBE_VISIBLE_PLAYER && it.isNotEmpty()
        } ?: ytClientController.queueAsTracks
        activeEngineIsJioSaavn -> unifiedQueueState.tracks.takeIf {
            unifiedQueueState.activeRoute == com.prathyushin.musicgallery.playback.PlaybackRoute.YOUTUBE_VISIBLE_PLAYER && it.isNotEmpty()
        } ?: jioSaavnController.queueAsTracks
        media3QueueTracks.isNotEmpty() -> media3QueueTracks
        else -> unifiedQueueState.tracks
    }
    val currentTrack = when {
        activeEngineIsYt -> ytClientController.currentAsTrack
        activeEngineIsJioSaavn -> jioSaavnController.currentAsTrack
        else -> media3CurrentTrack
    }
    // Forest / Dead-Zone Recovery: debounced signal restoration without interrupting active local playback
    LaunchedEffect(isNetworkOnline) {
        if (!isNetworkOnline) return@LaunchedEffect
        if (!offlineFailoverActive && offlineResumeBookmark == null) return@LaunchedEffect
        kotlinx.coroutines.delay(OfflineResilienceEngine.SIGNAL_RESTORE_DEBOUNCE_MS)
        if (!OfflineResilienceEngine.isOnlineNow(context)) return@LaunchedEffect
        val bookmark = offlineResumeBookmark
        offlineFailoverActive = false
        val currentlyPlayingLocal = activeAudioEngine == 0 && media3Playing && media3CurrentTrack != null
        if (currentlyPlayingLocal) {
            // Never cut off the currently playing local song — silently re-blend online tracks into Up Next
            val curLocal = media3CurrentTrack ?: return@LaunchedEffect
            val ytPool = ytClientController.tracks.map { it.toTrack() }
            val jsPool = jioSaavnController.tracks.map { it.toTrack() }
            val openPool = streamTracksById.values.filter {
                HybridEndlessQueueEngine.isOnlineTrack(it) &&
                    !com.prathyushin.musicgallery.playback.VibeLockedMasterConductor.isYtTrack(it) &&
                    !com.prathyushin.musicgallery.playback.VibeLockedMasterConductor.isJioSaavnTrack(it)
            }
            val restoredMix = com.prathyushin.musicgallery.playback.VibeLockedMasterConductor.buildVibeLockedMixedQueue(
                seed = curLocal,
                localPool = tracks,
                openPool = openPool,
                ytPool = ytPool,
                jioSaavnPool = jsPool,
                favoriteIds = favorites,
                outputCategory = activeAudioOutput.category,
                limit = 24
            )
            com.prathyushin.musicgallery.playback.UnifiedQueueRepository.setQueue(
                tracks = restoredMix,
                activeIndex = 0,
                route = com.prathyushin.musicgallery.playback.PlaybackRoute.MEDIA3_NATIVE,
                seedOrigin = com.prathyushin.musicgallery.playback.QueueOrigin.SEED,
                upcomingOrigin = com.prathyushin.musicgallery.playback.QueueOrigin.AUTO_RECOMMENDED
            )
            offlineResumeBookmark = null
        } else if (!playing && bookmark != null) {
            // Device had 0 local tracks and paused in the dead zone -> auto-resume bookmarked online song
            offlineResumeBookmark = null
            playMasterQueueTrack(bookmark.track)
            if (bookmark.positionMs > 2_000L) {
                kotlinx.coroutines.delay(1_200L)
                when (activeAudioEngine) {
                    1 -> ytClientController.seekTo(bookmark.positionMs)
                    3 -> jioSaavnController.seekTo(bookmark.positionMs)
                }
            }
        }
    }

    // Feature 2 & 3: Auto-apply per-device EQ & optional Auto-Resume when an external device connects
    var previousAudioOutputKey by remember { mutableStateOf<String?>(null) }
    var previousAudioWasExternal by remember { mutableStateOf(activeAudioOutput.category.isExternal) }
    LaunchedEffect(activeAudioOutput.deviceKey, activeAudioOutput.category) {
        val profile = SmartAudioOutputEngine.getDeviceProfile(context, activeAudioOutput.deviceKey)
        val presetToApply = profile.eqPresetName
        if (!presetToApply.isNullOrBlank()) {
            val presetIdx = audioEffects.presetNames.indexOfFirst { it.equals(presetToApply, ignoreCase = true) }
            if (presetIdx >= 0) controller.applyEqPreset(presetIdx)
        }
        if (profile.bassBoostStrength > 0) {
            controller.setBassBoost(profile.bassBoostStrength)
        }
        val switchedToExternal = previousAudioOutputKey != null &&
            previousAudioOutputKey != activeAudioOutput.deviceKey &&
            activeAudioOutput.category.isExternal &&
            !previousAudioWasExternal
        if (switchedToExternal && profile.autoResumeOnConnect) {
            if (activeAudioEngine == 1 && ytClientController.playbackState.currentTrack != null && !ytClientController.playbackState.isPlaying) {
                ytClientController.resume()
            } else if (activeAudioEngine == 3 && jioSaavnController.playbackState.currentTrack != null && !jioSaavnController.playbackState.isPlaying) {
                jioSaavnController.resume()
            } else if (activeAudioEngine == 0 && !media3Playing && media3CurrentTrack != null) {
                controller.resume()
            }
        }
        previousAudioOutputKey = activeAudioOutput.deviceKey
        previousAudioWasExternal = activeAudioOutput.category.isExternal
    }

    // Auto-handoff from Local/Open (Media3) -> next track in Master Queue (including YT) when a mixed slice finishes
    LaunchedEffect(activeEngineIsYt, activeEngineIsJioSaavn, media3Playing, media3PositionMs, media3DurationMs, media3CurrentTrack?.id) {
        if (!activeEngineIsYt && !activeEngineIsJioSaavn &&
            !media3Playing &&
            media3DurationMs > 10_000L &&
            media3PositionMs >= (media3DurationMs - 1_200L) &&
            media3QueueTracks.size <= 1
        ) {
            val uState = com.prathyushin.musicgallery.playback.UnifiedQueueRepository.state.value
            val nextEntry = uState.entries.getOrNull(uState.activeIndex + 1)
            if (nextEntry != null) {
                advanceMasterQueue(+1)
            }
        }
    }
    LaunchedEffect(currentTrack?.id, activeAudioEngine) {
        currentTrack?.let { ct ->
            val route = when (activeAudioEngine) {
                1, 2 -> com.prathyushin.musicgallery.playback.PlaybackRoute.YOUTUBE_VISIBLE_PLAYER
                else -> com.prathyushin.musicgallery.playback.PlaybackRoute.MEDIA3_NATIVE
            }
            com.prathyushin.musicgallery.playback.UnifiedQueueRepository.syncActiveTrackFromEngine(
                trackId = ct.id,
                stableKey = ct.resolvedStableKey(),
                route = route
            )
        }
    }

    var pendingNotifAction by remember {
        mutableStateOf(
            activity?.intent?.getStringExtra(MusicGalleryNotificationCenter.EXTRA_NOTIF_ACTION)
        )
    }

    val smartNotifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted && sessionStore.isSmartRemindersEnabled()) {
            ListeningNotificationScheduler.scheduleNext(context, dailyReminderHour)
        }
    }

    LaunchedEffect(Unit) {
        sessionStore.ensureNotificationPrefsMigrated()
        if (sessionStore.isSmartRemindersEnabled()) {
            ListeningNotificationScheduler.scheduleNext(context)
        } else {
            ListeningNotificationScheduler.cancel(context)
        }
    }


    LaunchedEffect(currentTrack?.id) {
        if (currentTrack == null) return@LaunchedEffect
        val nowMs = System.currentTimeMillis()
        sessionStore.saveLastActivePlayAtMs(nowMs)
        if (sessionStartedAtMs == 0L) {
            sessionStartedAtMs = nowMs
        }
        sessionTracksPlayed += 1
        val elapsedMin = ((nowMs - sessionStartedAtMs) / 60_000L).toInt().coerceAtLeast(1)
        if (!sessionCreditedThisRun && ListeningSessionEngine.isMeaningfulSession(sessionTracksPlayed, elapsedMin)) {
            sessionCreditedThisRun = true
            completedSessionsCount = sessionStore.incrementCompletedSessionsCount()
        }
    }

    // Trigger "Session Complete" celebration when Sleep Timer finishes naturally
    LaunchedEffect(sleepTimerRemainingMs) {
        val remainingNow = sleepTimerRemainingMs ?: 0L
        if (prevSleepTimerMs > 0L && remainingNow == 0L && sessionTracksPlayed > 0) {
            val elapsedMin = ((System.currentTimeMillis() - sessionStartedAtMs.coerceAtLeast(1L)) / 60_000L)
                .toInt()
                .coerceAtLeast(1)
            activeSessionSummary = SessionProgressSnapshot(
                tracksPlayed = sessionTracksPlayed,
                minutesListened = elapsedMin,
                lastTrackTitle = currentTrack?.title.orEmpty(),
                lastArtist = currentTrack?.artist.orEmpty(),
                isMeaningfulSession = ListeningSessionEngine.isMeaningfulSession(sessionTracksPlayed, elapsedMin)
            )
            sessionTracksPlayed = 0
            sessionStartedAtMs = 0L
            sessionCreditedThisRun = false
        }
        prevSleepTimerMs = remainingNow
    }

    LaunchedEffect(openPlayerSignal, currentTrack) {
        if (openPlayerSignal && currentTrack != null) {
            isPodcastMode = false
            showPlayer = true
            onConsumeOpenPlayerSignal()
        }
    }

    LaunchedEffect(activity) {
        if ((activity as? MainActivity)?.hasAudioPermission() == true) {
            libraryViewModel.scanLibrary()
        }
    }

    LaunchedEffect(Unit) {
        MusicGalleryNotificationCenter.ensureAllChannels(context)
        UpdateNotificationManager.scheduleBackgroundChecks(context)
        val update = runCatching { AppUpdateChecker.checkForUpdate(AppVersion.VERSION_CODE) }.getOrNull()
        availableUpdate = update
        if (update != null) {
            updateStatusText = "Update available: v${update.latestVersionName}"
            UpdateNotificationManager.postIfNew(context, update)
        }
    }

    LaunchedEffect(liveWeatherEnabled, hasLocationPermission) {
        refreshLiveWeather()
    }

    LaunchedEffect(tracks.size, activeSeason) {
        if (tracks.isNotEmpty()) {
            libraryViewModel.refreshWeatherMix(activeSeason)
        }
    }

    LaunchedEffect(currentTrack?.id, tracks.size, algorithmConfig) {
        libraryViewModel.refreshSimilarTracks(currentTrack)
    }

    LaunchedEffect(
        currentTrack?.id,
        currentQueueIndex,
        queueTracks.size,
        similarTracks.size,
        algorithmConfig.autoQueueSimilar,
        algorithmConfig.radioMode
    ) {
        val active = currentTrack ?: return@LaunchedEffect
        if (!algorithmConfig.autoQueueSimilar || queueTracks.isEmpty()) return@LaunchedEffect

        val nearEnd = currentQueueIndex >= (queueTracks.lastIndex - 5).coerceAtLeast(0)
        if (!nearEnd) return@LaunchedEffect

        val upcomingTrack = queueTracks.getOrNull(currentQueueIndex + 1)
        StreamQualityAndPrefetchEngine.prebufferNextTrackAsync(activity.applicationContext, upcomingTrack)
        val isHybridOnlineQueue = HybridEndlessQueueEngine.isOnlineTrack(active) ||
            queueTracks.any { HybridEndlessQueueEngine.isOnlineTrack(it) && !HybridEndlessQueueEngine.isLiveRadioTrack(it) }

        if (isHybridOnlineQueue && !HybridEndlessQueueEngine.isLiveRadioTrack(active)) {
            if (isRefillingOnlineQueue) return@LaunchedEffect
            val expectedGen = com.prathyushin.musicgallery.playback.UnifiedQueueRepository.currentGeneration
            onlineRefillJob?.cancel()
            onlineRefillJob = appScope.launch {
            if (isRefillingOnlineQueue) return@launch
            isRefillingOnlineQueue = true
            try {
                val rollingExcludedIds = queueTracks.takeLast(80).map { it.id }.toSet()
                var addedBatch = emptyList<Track>()
                for (attempt in 0..1) {
                    val nextPage = endlessOnlinePage
                    endlessOnlinePage = nextPage + 1
                    val candidateBatch = HybridEndlessQueueEngine.fetchNextEndlessBatch(
                        seed = active,
                        offlineLibrary = tracks,
                        excludedIds = rollingExcludedIds,
                        topArtistNames = (weeklyStats.topArtists.map { it.artist } + OfficialOAuthStore(context.applicationContext).getSyncedTasteArtists()).distinct(),
                        favoriteIds = favorites,
                        config = algorithmConfig,
                        pageIndex = nextPage,
                        batchSize = 12,
                        recommendationEngine = libraryViewModel.recommendationEngine
                    )
                    if (candidateBatch.isNotEmpty()) {
                        addedBatch = candidateBatch
                        break
                    }
                }
                if (addedBatch.isNotEmpty()) {
                    val committed = com.prathyushin.musicgallery.playback.UnifiedQueueRepository
                        .appendRecommended(addedBatch, expectedGeneration = expectedGen)
                    if (committed.isNotEmpty()) {
                        val onlineEntries = committed
                            .filter { HybridEndlessQueueEngine.isOnlineTrack(it) }
                            .associateBy { it.id }
                        if (onlineEntries.isNotEmpty()) {
                            streamTracksById = streamTracksById + onlineEntries
                        }
                        controller.addAllToQueue(committed)
                    }
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (t: Throwable) {
                android.util.Log.w("MusicGallery", "Online queue auto-refill failed safely", t)
            } finally {
                isRefillingOnlineQueue = false
            }
            }
        } else if (lastAutoQueuedSeedId != active.id) {
            lastAutoQueuedSeedId = active.id
            val existingIds = queueTracks.map { it.id }.toSet()
            val nextOffline = similarTracks
                .filter { it.id !in existingIds }
                .ifEmpty { tracks.filter { it.id !in existingIds }.shuffled() }
                .take(8)
            if (nextOffline.isNotEmpty()) {
                controller.addAllToQueue(nextOffline)
            }
        }
    }

    LaunchedEffect(tracks, sessionRestored) {
        if (!sessionRestored && tracks.isNotEmpty()) {
            sessionRestored = true
            val saved = sessionStore.loadMusicSession()
            val savedId = saved?.currentTrackId
            // Only restore into the dock if the user actually played this exact track previously (never pick a random index-0 song)
            if (saved != null && savedId != null && saved.positionMs > 0L) {
                val unifiedSaved = com.prathyushin.musicgallery.playback.UnifiedQueueRepository
                    .restorePersistedQueue(activity.applicationContext)
                val unifiedIdx = unifiedSaved?.tracks?.indexOfFirst { it.id == savedId } ?: -1
                if (unifiedSaved != null &&
                    unifiedIdx >= 0 &&
                    unifiedSaved.activeRoute == com.prathyushin.musicgallery.playback.PlaybackRoute.MEDIA3_NATIVE
                ) {
                    val onlineRestored = unifiedSaved.tracks
                        .filter { HybridEndlessQueueEngine.isOnlineTrack(it) }
                        .associateBy { it.id }
                    if (onlineRestored.isNotEmpty()) {
                        streamTracksById = streamTracksById + onlineRestored
                    }
                    controller.restoreQueuePaused(
                        tracks = unifiedSaved.tracks,
                        index = unifiedIdx,
                        positionMs = saved.positionMs,
                        shuffleEnabled = saved.shuffleEnabled,
                        repeatMode = saved.repeatMode
                    )
                } else {
                    val restoredQueue = saved.queueIds.mapNotNull { tracksById[it] }
                    val exactIdx = restoredQueue.indexOfFirst { it.id == savedId }
                    if (exactIdx >= 0) {
                        com.prathyushin.musicgallery.playback.UnifiedQueueRepository.setQueue(
                            tracks = restoredQueue,
                            activeIndex = exactIdx,
                            route = com.prathyushin.musicgallery.playback.PlaybackRoute.MEDIA3_NATIVE
                        )
                        controller.restoreQueuePaused(
                            tracks = restoredQueue,
                            index = exactIdx,
                            positionMs = saved.positionMs,
                            shuffleEnabled = saved.shuffleEnabled,
                            repeatMode = saved.repeatMode
                        )
                    }
                }
            }
        }
    }

    LaunchedEffect(currentTrack?.id, positionMs) {
        if (currentTrack != null && currentTrack.id == lastTrackedId) {
            lastTrackedPosMs = positionMs
            if (durationMs > 0L) lastTrackedDurMs = durationMs
        }
    }

    LaunchedEffect(currentTrack?.id, playing, positionMs / 2000L, shuffleEnabled, repeatMode, queueTracks.size) {
        if (queueTracks.isNotEmpty() && currentTrack != null && (playing || positionMs > 0L)) {
            sessionStore.saveMusicSession(
                queueIds = queueTracks.map { it.id },
                currentTrackId = currentTrack.id,
                positionMs = positionMs,
                shuffleEnabled = shuffleEnabled,
                repeatMode = repeatMode
            )
        }
    }

    val paletteTrack = if (activeAudioEngine == 2 && activeSandboxTrack != null) activeSandboxTrack else currentTrack
    LaunchedEffect(paletteTrack?.id, customization.accentPreset) {
        val extracted = if (paletteTrack != null) {
            ArtworkRepository.extractPalette(context, paletteTrack)
        } else {
            ArtworkPalette.Default
        }
        val overrideColor = customization.accentPreset.color
        activePalette = if (overrideColor != null) extracted.copy(accent = overrideColor) else extracted
    }

    DisposableEffect(Unit) {
        runCatching { systemHardeningMonitor.register() }
        onDispose {
            systemHardeningMonitor.unregister()
            spatialAudioEngine.stopOrientationTracking()
            auracastManager.stopBroadcast()
            lanEngine.stopLanSync()
            controller.release()
        }
    }

    fun executeAppFunction(cmd: AppFunctionCommand) {
        when (cmd) {
            is AppFunctionCommand.PlayMoodWithAmbience -> {
                if (cmd.ambience != AmbientSoundMode.OFF) {
                    AmbientSoundscapeEngine.setMode(cmd.ambience)
                }
                libraryViewModel.buildMoodMix(cmd.mood) { mix ->
                    if (mix.tracks.isNotEmpty()) {
                        controller.playQueue(mix.tracks, 0)
                        Toast.makeText(context, "Playing ${mix.title}", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            is AppFunctionCommand.PlayDaylist -> {
                if (cmd.ambience != AmbientSoundMode.OFF) {
                    AmbientSoundscapeEngine.setMode(cmd.ambience)
                }
                val list = daylistMix?.tracks.orEmpty().ifEmpty { tracks.take(20) }
                if (list.isNotEmpty()) {
                    controller.playQueue(list, 0)
                    Toast.makeText(context, "Playing Daylist", Toast.LENGTH_SHORT).show()
                }
            }
            is AppFunctionCommand.StartAuracast -> {
                auracastManager.startBroadcast(cmd.roomName)
                showStudioHub = true
                Toast.makeText(context, "Auracast started: ${cmd.roomName}", Toast.LENGTH_SHORT).show()
            }
            is AppFunctionCommand.SetSleepSongs -> {
                controller.setSleepAfterSongs(cmd.count)
                Toast.makeText(context, "Sleep timer set for ${cmd.count} song(s)", Toast.LENGTH_SHORT).show()
            }
            AppFunctionCommand.SurpriseRadio -> {
                libraryViewModel.surpriseMeRadio { radioQueue ->
                    if (radioQueue.isNotEmpty()) {
                        controller.playQueue(radioQueue, 0)
                    }
                }
            }
        }
    }

    LaunchedEffect(pendingAppFunctionUri, tracks.size) {
        val uri = pendingAppFunctionUri ?: return@LaunchedEffect
        val cmd = AppFunctionsBridge.parseDeepLink(uri)
        if (cmd != null) {
            executeAppFunction(cmd)
        }
        onConsumeAppFunctionUri()
    }

    LaunchedEffect(currentTrack?.id) {
        if (currentTrack != null) {
            trackChangeNonce++
            libraryViewModel.enrichTrackMetadataIfMissing(currentTrack)
        }
    }

    // When YT Client or JioSaavn is actively streaming on the root screen, pressing Back
    // moves the task to background instead of finishing MainActivity and destroying the WebView engines.
    val hasOverlayOpen = showProfile || showDesignLab || showStudioHub || showStreamingHub ||
        showAbout || showSettings || showYearlyWrap || showPlayer || activeDetail != null
    val streamingBackgroundKeepAlive =
        (activeEngineIsYt && ytClientController.playbackState.currentTrack != null &&
            (ytClientController.playbackState.isPlaying || ytClientController.pendingAutoPlay || ytClientController.userPausedAtMs == 0L)) ||
        (activeEngineIsJioSaavn && jioSaavnController.playbackState.currentTrack != null &&
            (jioSaavnController.playbackState.isPlaying || jioSaavnController.pendingAutoPlay || jioSaavnController.userPausedAtMs == 0L))
    BackHandler(enabled = !hasOverlayOpen && streamingBackgroundKeepAlive) {
        (context as? android.app.Activity)?.moveTaskToBack(true)
    }

    BackHandler(enabled = hasOverlayOpen) {
        when {
            showProfile -> showProfile = false
            showDesignLab -> showDesignLab = false
            showStreamingHub -> showStreamingHub = false
            showStudioHub -> showStudioHub = false
            showAbout -> showAbout = false
            showSettings -> showSettings = false
            showYearlyWrap -> showYearlyWrap = false
            showPlayer -> showPlayer = false
            activeDetail != null -> activeDetail = null
        }
    }

    fun switchMode(podcast: Boolean) {
        isPodcastMode = podcast
        sessionStore.saveAppMode(if (podcast) SessionStore.MODE_PODCAST else SessionStore.MODE_MUSIC)
    }

    fun applyExperienceMode(mode: ExperienceMode) {
        val nextSeasonal = if (mode == ExperienceMode.PURE_PLAYER) false else customization.seasonalEffectsEnabled
        customization = customization.copy(
            experienceMode = mode,
            seasonalEffectsEnabled = nextSeasonal
        )
        sessionStore.saveCustomization(customization)
        if (mode == ExperienceMode.PURE_PLAYER) {
            livingAtmosphereConfig = livingAtmosphereConfig.copy(enabled = false)
            if (isPodcastMode) switchMode(false)
        }
        if (destination !in destinationsForMode(mode)) {
            destination = AppDestination.HOME
        }
    }

    fun sandboxEvalJs(js: String, onResult: ((String?) -> Unit)? = null) {
        val wv = sandboxWebViewRef ?: return
        wv.post { wv.evaluateJavascript(js) { res -> onResult?.invoke(res) } }
    }
    fun sandboxSeekTo(posMs: Long) {
        val safeMs = posMs.coerceAtLeast(0L)
        sandboxPosMs = safeMs
        sandboxEvalJs(YtClientDomBridge.buildSandboxSeekJs(safeMs / 1000.0))
    }
    fun sandboxLoadVideoId(videoId: String, title: String? = null, artist: String? = null, artworkUrl: String? = null, durationMs: Long = 180_000L) {
        val cleanVid = videoId.trim()
        if (cleanVid.isBlank()) return
        val watchUrl = YoutubeSandboxBridge.watchUrlForVideoId(cleanVid)
        sandboxTargetUrl = watchUrl
        sandboxEverOpened = true
        if (!title.isNullOrBlank()) {
            activeSandboxTrack = YoutubeSandboxBridge.buildSandboxTrack(
                videoId = cleanVid,
                title = title,
                artist = artist.orEmpty(),
                artworkUrl = artworkUrl.orEmpty(),
                durationMs = durationMs
            )
        }
        sandboxPosMs = 0L
        sandboxIsPlaying = true
        sandboxWebViewRef?.post { sandboxWebViewRef?.loadUrl(watchUrl) }
    }
    fun sandboxStepQueue(delta: Int) {
        val stepped = if (delta >= 0) {
            com.prathyushin.musicgallery.playback.UnifiedQueueRepository.stepNext(wrapAround = true)
        } else {
            com.prathyushin.musicgallery.playback.UnifiedQueueRepository.stepPrevious(wrapAround = true)
        }
        val steppedVid = stepped?.track?.let { YtClientDomBridge.extractVideoId(it) }
        if (stepped != null && steppedVid != null) {
            sandboxLoadVideoId(
                videoId = steppedVid,
                title = stepped.track.title,
                artist = stepped.track.artist,
                artworkUrl = stepped.track.artworkUri,
                durationMs = stepped.track.durationMs.coerceAtLeast(180_000L)
            )
            return
        }
        val curVid = activeSandboxTrack?.let { YoutubeSandboxBridge.extractVideoIdFromUri(it.contentUri) }
        val pool = ytClientController.tracks
        if (pool.isEmpty()) return
        val idx = if (curVid != null) pool.indexOfFirst { it.videoId == curVid } else -1
        val targetIdx = if (idx < 0) 0 else (idx + delta + pool.size) % pool.size
        val target = pool[targetIdx]
        sandboxLoadVideoId(
            videoId = target.videoId,
            title = target.title,
            artist = target.artist,
            artworkUrl = target.artworkUrl,
            durationMs = if (target.durationSec > 0) target.durationSec * 1000L else 180_000L
        )
    }
    fun sandboxTogglePlayPause() {
        val expectedNext = !sandboxIsPlaying
        if (expectedNext) {
            activeAudioEngine = 2
            ytClientController.pause()
            if (media3Playing) controller.pause()
        }
        sandboxIsPlaying = expectedNext
        sandboxEvalJs(YtClientDomBridge.buildSandboxTogglePlayPauseJs()) { raw ->
            val clean = raw?.trim('"').orEmpty()
            when (clean) {
                "playing" -> sandboxIsPlaying = true
                "paused" -> sandboxIsPlaying = false
            }
        }
    }
    fun sandboxNext() {
        sandboxEvalJs(YtClientDomBridge.buildSandboxNextJs()) { raw ->
            val clean = raw?.trim('"').orEmpty()
            if (clean != "handled") {
                sandboxStepQueue(+1)
            }
        }
    }
    fun sandboxPrevious() {
        if (sandboxPosMs > 3_500L) {
            sandboxSeekTo(0L)
            return
        }
        sandboxEvalJs(YtClientDomBridge.buildSandboxPreviousJs()) { raw ->
            val clean = raw?.trim('"').orEmpty()
            if (clean != "handled") {
                sandboxStepQueue(-1)
            }
        }
    }
    val sandboxNotifBridge = remember(context) {
        SandboxMediaNotificationBridge(
            context = context,
            onPlayPause = { sandboxTogglePlayPause() },
            onNext = { sandboxNext() },
            onPrevious = { sandboxPrevious() }
        )
    }
    DisposableEffect(sandboxNotifBridge) {
        onDispose { sandboxNotifBridge.release() }
    }
    LaunchedEffect(activeAudioEngine) {
        if (activeAudioEngine != 2) {
            if (sandboxIsPlaying) {
                pauseWebSandboxNow()
            }
            sandboxNotifBridge.clear()
        }
    }
    LaunchedEffect(activeSandboxTrack?.id, activeSandboxTrack?.title, sandboxIsPlaying, sandboxPosMs / 2000L, sandboxDurMs, activeAudioEngine) {
        val st = activeSandboxTrack
        if (st != null && activeAudioEngine == 2) {
            sandboxNotifBridge.update(st, sandboxIsPlaying, sandboxPosMs, sandboxDurMs)
        } else {
            sandboxNotifBridge.clear()
        }
    }

    fun openSandboxTrack(track: Track) {
        val vid = YoutubeSandboxBridge.extractVideoIdFromUri(track.contentUri) ?: return
        val contextCandidates = ytClientController.queueAsTracks
            .filter { it.id != track.id && it.resolvedStableKey() != track.resolvedStableKey() }
        val rankedUpcoming = if (contextCandidates.isNotEmpty()) {
            val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
            runCatching {
                libraryViewModel.recommendationEngine.rankTracksForQueue(
                    tracks = contextCandidates,
                    ctx = com.prathyushin.musicgallery.recommendation.ondevice.Context(
                        hour = hour,
                        lastTrackId = track.resolvedStableKey(),
                        dayEpoch = System.currentTimeMillis() / 86_400_000L
                    ),
                    size = contextCandidates.size.coerceAtMost(25),
                    onlineMix = 1.0,
                    languageDetector = HybridEndlessQueueEngine::detectLanguageFamily
                )
            }.getOrDefault(contextCandidates)
        } else {
            emptyList()
        }
        val sandboxQueue = listOf(track) + rankedUpcoming
        com.prathyushin.musicgallery.playback.UnifiedQueueRepository.setQueue(
            tracks = sandboxQueue,
            activeIndex = 0,
            route = com.prathyushin.musicgallery.playback.PlaybackRoute.YOUTUBE_VISIBLE_PLAYER,
            seedOrigin = com.prathyushin.musicgallery.playback.QueueOrigin.SEED,
            upcomingOrigin = com.prathyushin.musicgallery.playback.QueueOrigin.AUTO_RECOMMENDED
        )
        streamTracksById = streamTracksById + sandboxQueue.associateBy { it.id }
        controller.pause()
        activeAudioEngine = 1
        val ytTrack = com.prathyushin.musicgallery.webshield.YtClientTrack(
            videoId = vid,
            title = track.title,
            artist = track.artist,
            artworkUrl = YtClientDomBridge.upgradeSquareArtworkUrl(track.artworkUri.orEmpty(), vid),
            durationText = if (track.durationMs > 0L) YtClientDomBridge.formatSeconds(track.durationMs / 1000.0) else "",
            durationSec = (track.durationMs / 1000L).toInt().coerceAtLeast(0)
        )
        ytClientController.playTrack(ytTrack)
    }

    fun openSandboxSearch(query: String) {
        val clean = query.trim()
        ytClientController.loadCatalog(clean, "Trending", force = true)
        destination = AppDestination.DISCOVER
    }

    fun likeAndLinkSandboxTrack(track: Track) {
        streamTracksById = streamTracksById + (track.id to track)
        if (track.id !in favorites) {
            libraryViewModel.toggleFavorite(track.id)
        }
        val existingLikedPl = playlists.firstOrNull {
            it.name.equals(YoutubeSandboxBridge.YOUTUBE_LIKED_PLAYLIST_NAME, ignoreCase = true)
        }
        if (existingLikedPl != null) {
            if (track.id !in existingLikedPl.trackIds) {
                libraryViewModel.addTrackToPlaylist(existingLikedPl.id, track.id)
            }
        } else {
            libraryViewModel.createPlaylistWithTracks(
                YoutubeSandboxBridge.YOUTUBE_LIKED_PLAYLIST_NAME,
                listOf(track.id)
            )
        }
        Toast.makeText(
            context,
            "Liked & linked to ${YoutubeSandboxBridge.YOUTUBE_LIKED_PLAYLIST_NAME}",
            Toast.LENGTH_SHORT
        ).show()
    }

    fun playList(list: List<Track>, index: Int) {
        if (list.isEmpty() || index !in list.indices) return
        val requested = list[index]
        if (YoutubeSandboxBridge.isSandboxTrack(requested)) {
            openSandboxTrack(requested)
            return
        }
        val ytRequested = YtClientDomBridge.fromTrack(requested)
        if (ytRequested != null) {
            val playlistYtTracks = list.mapNotNull { YtClientDomBridge.fromTrack(it) }
            if (playlistYtTracks.isNotEmpty()) {
                ytClientController.mergeTracks(playlistYtTracks, prioritizeIncoming = true)
            }
            openSandboxTrack(
                YoutubeSandboxBridge.buildSandboxTrack(
                    videoId = ytRequested.videoId,
                    title = ytRequested.title,
                    artist = ytRequested.artist,
                    artworkUrl = ytRequested.artworkUrl
                )
            )
            return
        }
        if (activeAudioEngine != 0) {
            activeAudioEngine = 0
            ytClientController.pause()
            pauseWebSandboxNow()
        }
        val filtered = list.filter { t ->
            if (com.prathyushin.musicgallery.data.LibraryAudioFilter.isStreamTrack(t.id, t.contentUri)) {
                com.prathyushin.musicgallery.data.LibraryAudioFilter.isValidOnlineTrack(t.durationMs)
            } else {
                t.durationMs >= com.prathyushin.musicgallery.data.LibraryAudioFilter.MIN_TRACK_DURATION_MS
            }
        }
        if (filtered.isEmpty()) return
        val streamEntries = filtered
            .filter { com.prathyushin.musicgallery.data.LibraryAudioFilter.isStreamTrack(it.id, it.contentUri) }
            .associateBy { it.id }
        if (streamEntries.isNotEmpty()) {
            streamTracksById = streamTracksById + streamEntries
        }
        val (preferredQueue, upgradedCount) = com.prathyushin.musicgallery.data.HybridLibraryManager.resolvePreferredQueue(
            queue = filtered,
            localLibrary = tracks
        )
        val rawIndex = filtered.indexOfFirst { it.id == requested.id }.takeIf { it >= 0 } ?: 0
        val targetIndex = rawIndex.coerceIn(0, preferredQueue.lastIndex)
        if (upgradedCount > 0 && rawIndex in filtered.indices && preferredQueue[targetIndex].id != filtered[rawIndex].id) {
            Toast.makeText(context, "Playing instant local copy", Toast.LENGTH_SHORT).show()
        }
        com.prathyushin.musicgallery.playback.UnifiedQueueRepository.setQueue(
            tracks = preferredQueue,
            activeIndex = targetIndex,
            route = com.prathyushin.musicgallery.playback.PlaybackRoute.MEDIA3_NATIVE
        )
        controller.playQueue(preferredQueue, targetIndex)
    }

    fun playStreamTrackWithAlgorithmQueue(
        streamTrack: Track,
        siblingTracks: List<Track> = emptyList()
    ) {
        val freshness = OnlineFeedFreshnessEngine(activity.applicationContext)
        runCatching { freshness.recordPlayedTrack(streamTrack) }
        val topArtists = (weeklyStats.topArtists.map { it.artist } +
            OfficialOAuthStore(context.applicationContext).getSyncedTasteArtists() +
            freshness.getLikedArtists()).distinct()
        val initialQueue = if (algorithmConfig.autoQueueSimilar && !HybridEndlessQueueEngine.isLiveRadioTrack(streamTrack)) {
            HybridEndlessQueueEngine.buildInstantSeedQueue(
                seed = streamTrack,
                siblingTracks = siblingTracks,
                offlineLibrary = tracks,
                topArtistNames = topArtists,
                favoriteIds = favorites,
                config = algorithmConfig,
                maxUpcoming = 10,
                recommendationEngine = libraryViewModel.recommendationEngine
            )
        } else {
            listOf(streamTrack)
        }
        val onlineMap = initialQueue
            .filter { HybridEndlessQueueEngine.isOnlineTrack(it) }
            .associateBy { it.id }
        streamTracksById = streamTracksById + onlineMap + (streamTrack.id to streamTrack)
        val startPage = runCatching { freshness.nextEndlessStartPage() }.getOrDefault(0)
        endlessOnlinePage = startPage
        lastAutoQueuedSeedId = null
        playList(initialQueue, 0)

        val expectedGen = com.prathyushin.musicgallery.playback.UnifiedQueueRepository.currentGeneration
        if (algorithmConfig.autoQueueSimilar && !HybridEndlessQueueEngine.isLiveRadioTrack(streamTrack)) {
            onlineRefillJob?.cancel()
            onlineRefillJob = appScope.launch {
                isRefillingOnlineQueue = true
                try {
                    val alreadyQueuedIds = initialQueue.map { it.id }.toSet()
                    val batch = HybridEndlessQueueEngine.fetchNextEndlessBatch(
                        seed = streamTrack,
                        offlineLibrary = tracks,
                        excludedIds = alreadyQueuedIds,
                        topArtistNames = topArtists,
                        favoriteIds = favorites,
                        config = algorithmConfig,
                        pageIndex = startPage,
                        batchSize = 10,
                        recommendationEngine = libraryViewModel.recommendationEngine
                    ).filter { it.id !in alreadyQueuedIds }
                    endlessOnlinePage = startPage + 1
                    if (batch.isNotEmpty()) {
                        val committed = com.prathyushin.musicgallery.playback.UnifiedQueueRepository
                            .appendRecommended(batch, expectedGeneration = expectedGen)
                        if (committed.isNotEmpty()) {
                            val onlineEntries = committed
                                .filter { HybridEndlessQueueEngine.isOnlineTrack(it) }
                                .associateBy { it.id }
                            if (onlineEntries.isNotEmpty()) {
                                streamTracksById = streamTracksById + onlineEntries
                            }
                            controller.addAllToQueue(committed)
                        }
                    }
                } catch (ce: kotlinx.coroutines.CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    android.util.Log.w("MusicGallery", "Online endless queue fetch failed safely", t)
                } finally {
                    isRefillingOnlineQueue = false
                }
            }
        }
    }
    LaunchedEffect(pendingNotifAction, tracks.size, daylistMix) {
        val action = pendingNotifAction ?: return@LaunchedEffect
        val openedEventId = activity?.intent?.getLongExtra(MusicGalleryNotificationCenter.EXTRA_NOTIF_EVENT_ID, -1L) ?: -1L
        val openedCandidateKey = activity?.intent?.getStringExtra(MusicGalleryNotificationCenter.EXTRA_NOTIF_CANDIDATE_KEY)
        if (openedEventId > 0L || !openedCandidateKey.isNullOrBlank()) {
            MusicGalleryNotificationCenter.recordNotificationOpened(context, openedEventId, openedCandidateKey)
            activity?.intent?.removeExtra(MusicGalleryNotificationCenter.EXTRA_NOTIF_EVENT_ID)
            activity?.intent?.removeExtra(MusicGalleryNotificationCenter.EXTRA_NOTIF_CANDIDATE_KEY)
        }
        when (action) {
            MusicGalleryNotificationCenter.ACTION_OPEN_STATS -> {
                destination = AppDestination.STATS
                pendingNotifAction = null
                activity?.intent?.removeExtra(MusicGalleryNotificationCenter.EXTRA_NOTIF_ACTION)
            }
            MusicGalleryNotificationCenter.ACTION_OPEN_EXPLORE -> {
                destination = AppDestination.DISCOVER
                pendingNotifAction = null
                activity?.intent?.removeExtra(MusicGalleryNotificationCenter.EXTRA_NOTIF_ACTION)
            }
            MusicGalleryNotificationCenter.ACTION_PLAY_DAYLIST -> {
                val mixTracks = daylistMix?.tracks.orEmpty()
                if (mixTracks.isNotEmpty()) {
                    playList(mixTracks, 0)
                    pendingNotifAction = null
                    activity?.intent?.removeExtra(MusicGalleryNotificationCenter.EXTRA_NOTIF_ACTION)
                } else if (tracks.isNotEmpty()) {
                    libraryViewModel.surpriseMeRadio { q -> playList(q, 0) }
                    pendingNotifAction = null
                    activity?.intent?.removeExtra(MusicGalleryNotificationCenter.EXTRA_NOTIF_ACTION)
                }
            }
            MusicGalleryNotificationCenter.ACTION_RESUME_LAST -> {
                if (tracks.isNotEmpty()) {
                    val saved = lastCollection
                    if (saved != null) {
                        val matchAlbum = albums.firstOrNull { it.name == saved.first }
                        val matchArtist = artists.firstOrNull { it.name == saved.first }
                        val matchPl = playlists.firstOrNull { it.name == saved.first }
                        val toPlay = matchAlbum?.tracks
                            ?: matchArtist?.tracks
                            ?: matchPl?.trackIds?.mapNotNull { tracksById[it] }
                            ?: tracks.take(25)
                        if (toPlay.isNotEmpty()) playList(toPlay, 0)
                    } else {
                        libraryViewModel.surpriseMeRadio { q -> playList(q, 0) }
                    }
                    pendingNotifAction = null
                    activity?.intent?.removeExtra(MusicGalleryNotificationCenter.EXTRA_NOTIF_ACTION)
                }
            }
            MusicGalleryNotificationCenter.ACTION_SURPRISE_ME -> {
                if (tracks.isNotEmpty()) {
                    libraryViewModel.surpriseMeRadio { q -> playList(q, 0) }
                    pendingNotifAction = null
                    activity?.intent?.removeExtra(MusicGalleryNotificationCenter.EXTRA_NOTIF_ACTION)
                }
            }
        }
    }

    fun startRadioFrom(seed: Track) {
        libraryViewModel.startRadio(seed) { radioQueue ->
            playList(radioQueue, 0)
        }
    }

    val isTelevision = rememberIsTelevision()
    MusicGalleryTheme(isLightMode = customization.isLightMode, typographyConfig = customization.typographyConfig) {
        CompositionLocalProvider(
            LocalGlassIntensity provides customization.glassIntensity,
            LocalElasticOverscrollEnabled provides true
        ) {
        if (isTelevision) {
            val favoriteTracks = remember(tracksById, favorites) { favorites.mapNotNull { tracksById[it] } }
            TvAppScaffold(
                tracks = tracks,
                albums = albums,
                recentlyPlayed = recentlyPlayed,
                favorites = favoriteTracks,
                currentTrack = currentTrack,
                isPlaying = playing,
                positionMs = positionMs,
                durationMs = durationMs,
                shuffleEnabled = shuffleEnabled,
                repeatMode = repeatMode,
                activePalette = activePalette,
                onPlayQueue = { q, idx -> playList(q, idx) },
                onPlayPause = { if (playing) controller.pause() else controller.resume() },
                onPlay = controller::resume,
                onPause = controller::pause,
                onNext = controller::next,
                onPrevious = controller::previous,
                onSeekBy = controller::seekBy,
                onToggleShuffle = controller::toggleShuffle,
                onCycleRepeat = controller::cycleRepeatMode,
                onToggleFavorite = { track -> libraryViewModel.toggleFavorite(track.id) },
                isFavorite = { id -> id in favorites }
            )
            return@CompositionLocalProvider
        }
        Box(Modifier.fillMaxSize()) {
            if (youtubeExplorerEnabled) {
                YtClientHiddenEngines(
                    controller = ytClientController,
                    isActiveEngine = activeEngineIsYt
                )
            }
            if (jioSaavnExplorerEnabled) {
                JioSaavnHiddenEngines(
                    controller = jioSaavnController,
                    isActiveEngine = activeEngineIsJioSaavn
                )
            }
            Crossfade(targetState = isPodcastMode, label = "appModeSwitch") { podcastMode ->
                if (podcastMode) {
                    PodcastStudioScreen(
                        sessionStore = sessionStore,
                        playing = playing,
                        currentMediaId = currentMediaId,
                        positionMs = positionMs,
                        durationMs = durationMs,
                        playbackSpeed = playbackSpeed,
                        onSwitchToMusic = { switchMode(false) },
                        onPlayEpisode = { episode, showTitle, startPosMs ->
                            com.prathyushin.musicgallery.podcast.PodcastIntelligenceEngine.recordEpisodeStarted(
                                context = activity.applicationContext,
                                episodeId = episode.id,
                                title = episode.title,
                                creator = showTitle,
                                artworkUrl = episode.artworkUrl.orEmpty(),
                                durationMs = episode.durationMs,
                                isYtPodcast = false
                            )
                            ytClientController.pause()
                            jioSaavnController.pause()
                            pauseWebSandboxNow()
                            activeAudioEngine = 0
                            controller.playPodcastEpisode(episode, showTitle, startPosMs)
                        },
                        onPlayPause = { if (playing) controller.pause() else controller.resume() },
                        onSeekTo = controller::seekTo,
                        onSeekBy = controller::seekBy,
                        onChangeSpeed = controller::setPlaybackSpeed,
                        showYtPodcasts = youtubeExplorerEnabled,
                        ytClientController = ytClientController,
                        onPlayYtPodcast = { ytEp ->
                            com.prathyushin.musicgallery.podcast.PodcastIntelligenceEngine.registerPodcastVideoId(
                                ytEp.videoId,
                                activity.applicationContext
                            )
                            com.prathyushin.musicgallery.podcast.PodcastIntelligenceEngine.recordEpisodeStarted(
                                context = activity.applicationContext,
                                episodeId = ytEp.videoId,
                                title = ytEp.title,
                                creator = ytEp.artist,
                                artworkUrl = ytEp.artworkUrl,
                                durationMs = ytEp.durationSec * 1000L,
                                isYtPodcast = true
                            )
                            controller.pause()
                            jioSaavnController.pause()
                            activeAudioEngine = 1
                            ytClientController.playTrack(ytEp)
                        }
                    )
                } else {
                    Box(Modifier.fillMaxSize()) {
                        LiveAudioAuraHost(palette = activePalette, preset = customization.glassShaderPreset, isPlaying = playing)
                        if (customization.seasonalEffectsEnabled) {
                            SeasonalAtmosphereOverlay(
                                season = activeSeason,
                                isLightSurface = customization.isLightMode
                            )
                        }
                        if (livingAtmosphereConfig.enabled) {
                            LivingAtmosphereOverlay(
                                config = livingAtmosphereConfig,
                                accentColor = activePalette.accent,
                                trackChangeNonce = trackChangeNonce,
                                motionSpeed = glassLabConfig.motionSpeed
                            )
                        }

                        Scaffold(
                            containerColor = Color.Transparent,
                            contentWindowInsets = WindowInsets(0),
                            topBar = {
                                if (!showPlayer && activeDetail == null) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .statusBarsPadding()
                                            .padding(horizontal = 20.dp, vertical = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (customization.experienceMode == ExperienceMode.PURE_PLAYER) {
                                                LiquidGlassContainer(shape = CircleShape) {
                                                    Text(
                                                        text = "Music Gallery",
                                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                                        color = LiquidColors.TextPrimary,
                                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                                    )
                                                }
                                            } else {
                                                StudioModeToggle(
                                                    isPodcastMode = false,
                                                    onSelectMusic = {},
                                                    onSelectPodcast = { switchMode(true) },
                                                    accentColor = activePalette.accent
                                                )
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                                LiquidGlassContainer(
                                                    modifier = Modifier
                                                        .size(40.dp)
                                                        .clickable { showQuickToolsSheet = true },
                                                    shape = CircleShape
                                                ) {
                                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Tune,
                                                            contentDescription = "Appearance & Studio tools",
                                                            tint = activePalette.accent,
                                                            modifier = Modifier.size(20.dp)
                                                        )
                                                    }
                                                }
                                                LiquidGlassContainer(
                                                    modifier = Modifier
                                                        .size(40.dp)
                                                        .clickable { showSettings = true },
                                                    shape = CircleShape
                                                ) {
                                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Settings,
                                                            contentDescription = "Settings",
                                                            tint = LiquidColors.TextPrimary,
                                                            modifier = Modifier.size(20.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                    }
                                }
                            },
                            bottomBar = {
                                if (!showPlayer) {
                                    val bottomFeatherScrim = Brush.verticalGradient(
                                        colorStops = arrayOf(
                                            0.00f to Color.Transparent,
                                            0.28f to LiquidColors.Background.copy(alpha = 0.22f),
                                            0.68f to LiquidColors.Background.copy(alpha = 0.54f),
                                            1.00f to LiquidColors.Background.copy(alpha = 0.76f)
                                        )
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(bottomFeatherScrim)
                                    ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 18.dp)
                                            .navigationBarsPadding()
                                            .padding(horizontal = 12.dp, vertical = 8.dp)
                                    ) {
                                        val sandboxActive = activeAudioEngine == 2 && activeSandboxTrack != null
                                        val displayTrack = if (sandboxActive) activeSandboxTrack else currentTrack
                                        val displayPlaying = if (sandboxActive) sandboxIsPlaying else playing
                                        val displayPosMs = if (sandboxActive) sandboxPosMs else positionMs
                                        val displayDurMs = if (sandboxActive) {
                                            sandboxDurMs.coerceAtLeast(1L)
                                        } else {
                                            currentTrack?.let { t ->
                                                if (durationMs > 0L) durationMs else t.durationMs.coerceAtLeast(1L)
                                            } ?: 1L
                                        }
                                        val displayProgress = (displayPosMs.toFloat() / displayDurMs.toFloat()).coerceIn(0f, 1f)
                                        if (customization.uiDesignStyle == UiDesignStyle.GLASS_PLAYER) {
                                            GlassPlayerFloatingChrome(
                                                destination = destination,
                                                currentTrack = displayTrack,
                                                playing = displayPlaying,
                                                progress = displayProgress,
                                                accentColor = activePalette.accent,
                                                experienceMode = customization.experienceMode,
                                                bottomNavConfig = customization.bottomNavConfig,
                                                isCollapsed = isBottomChromeCollapsed,
                                                onExpandChrome = { isBottomChromeCollapsed = false },
                                                onDestination = { next ->
                                                    activeDetail = null
                                                    isBottomChromeCollapsed = false
                                                    destination = next
                                                },
                                                onOpenPlayer = { showPlayer = true },
                                                onPlayPause = {
                                                    when {
                                                        activeEngineIsYt -> ytClientController.togglePlayPause()
                                                        activeEngineIsJioSaavn -> jioSaavnController.togglePlayPause()
                                                        sandboxActive -> sandboxTogglePlayPause()
                                                        playing -> controller.pause()
                                                        else -> controller.resume()
                                                    }
                                                },
                                                onNext = {
                                                    when {
                                                        activeEngineIsYt -> ytClientController.playNext()
                                                        activeEngineIsJioSaavn -> jioSaavnController.playNext()
                                                        sandboxActive -> sandboxNext()
                                                        media3QueueTracks.size <= 1 && advanceMasterQueue(+1) -> Unit
                                                        else -> controller.next()
                                                    }
                                                },
                                                onPrevious = {
                                                    when {
                                                        activeEngineIsYt -> ytClientController.playPrevious()
                                                        activeEngineIsJioSaavn -> jioSaavnController.playPrevious()
                                                        sandboxActive -> sandboxPrevious()
                                                        media3PositionMs <= 3_500L && media3QueueTracks.size <= 1 && advanceMasterQueue(-1) -> Unit
                                                        else -> controller.previous()
                                                    }
                                                }
                                            )
                                        } else {
                                            AnimatedVisibility(
                                                visible = displayTrack != null,
                                                enter = fadeIn(tween(200)) + slideInVertically(
                                                    initialOffsetY = { it / 2 },
                                                    animationSpec = MotionCraft.Springs.smooth()
                                                ),
                                                exit = fadeOut(tween(140)) + slideOutVertically(
                                                    targetOffsetY = { it / 2 },
                                                    animationSpec = MotionCraft.Springs.snappy()
                                                )
                                            ) {
                                                displayTrack?.let { track ->
                                                    LiquidMiniPlayer(
                                                        track = track,
                                                        playing = displayPlaying,
                                                        progress = displayProgress,
                                                        isFavorite = track.id in favorites,
                                                        accentColor = activePalette.accent,
                                                        onOpen = { showPlayer = true },
                                                        onToggleFavorite = {
                                                            if (sandboxActive && !activeEngineIsYt) {
                                                                likeAndLinkSandboxTrack(track)
                                                            } else {
                                                                libraryViewModel.toggleFavorite(track.id)
                                                            }
                                                        },
                                                        onPlayPause = {
                                                            when {
                                                                activeEngineIsYt -> ytClientController.togglePlayPause()
                                                        activeEngineIsJioSaavn -> jioSaavnController.togglePlayPause()
                                                                sandboxActive -> sandboxTogglePlayPause()
                                                                playing -> controller.pause()
                                                                else -> controller.resume()
                                                            }
                                                        },
                                                        onNext = {
                                                            when {
                                                                activeEngineIsYt -> ytClientController.playNext()
                                                        activeEngineIsJioSaavn -> jioSaavnController.playNext()
                                                                sandboxActive -> sandboxNext()
                                                                media3QueueTracks.size <= 1 && advanceMasterQueue(+1) -> Unit
                                                                else -> controller.next()
                                                            }
                                                        }
                                                    )
                                                }
                                            }
                                            Spacer(Modifier.height(8.dp))
                                            LiquidBottomNav(
                                                destination = destination,
                                                accentColor = activePalette.accent,
                                                experienceMode = customization.experienceMode,
                                                uiDesignStyle = customization.uiDesignStyle,
                                                bottomNavConfig = customization.bottomNavConfig,
                                                onDestination = { next ->
                                                    activeDetail = null
                                                    isBottomChromeCollapsed = false
                                                    destination = next
                                                }
                                            )
                                        }
                                    }
                                    }
                                }
                            }
                        ) { padding ->
                            // Single unified edge-to-edge canvas: content flows behind the floating Liquid Glass dock
                            val screenModifier = Modifier.padding(top = padding.calculateTopPadding())
                            val reducedMotion = rememberReducedMotion()
                            val detail = activeDetail

                            AnimatedContent(
                                targetState = Pair(detail != null, destination),
                                transitionSpec = { MotionCraft.contentSwap(reducedMotion) },
                                label = "mainDestinationTransition"
                            ) { (showingDetail, targetDestination) ->
                            if (showingDetail && detail != null) {
                                CollectionDetailScreen(
                                    detail = detail,
                                    currentTrackId = currentTrack?.id,
                                    favorites = favorites,
                                    accentColor = activePalette.accent,
                                    uiDesignStyle = customization.uiDesignStyle,
                                    showNeroBarcodeFooter = customization.showNeroBarcodeFooter,
                                    isPinned = detail.title in pinnedMixTitles,
                                    onTogglePin = { pinnedMixTitles = sessionStore.togglePinnedMixTitle(detail.title) },
                                    isExcludedFromTaste = detail.title in excludedTasteTitles,
                                    onToggleExcludeFromTaste = {
                                        excludedTasteTitles = sessionStore.toggleExcludedTasteTitle(detail.title)
                                    },
                                    onSmartReorder = {
                                        val reordered = PlaylistFolderImporter.smartReorderByEnergyArc(
                                            tracks = detail.tracks,
                                            energyByTrackId = emptyMap()
                                        )
                                        activeDetail = detail.copy(tracks = reordered)
                                        Toast.makeText(context, "Smart Reordered for smooth flow", Toast.LENGTH_SHORT).show()
                                    },
                                    onExportM3u8 = {
                                        val safeName = detail.title.replace(Regex("[^A-Za-z0-9_ -]"), "_").ifBlank { "playlist" }
                                        m3u8ExportLauncher.launch("${safeName}.m3u8")
                                    },
                                    onBack = {
                                        activeDetail = null
                                        isBottomChromeCollapsed = false
                                    },
                                    onScrollCollapseChange = { isBottomChromeCollapsed = it },
                                    onPlayTracks = ::playList,
                                    onToggleFavorite = libraryViewModel::toggleFavorite,
                                    onStartRadio = ::startRadioFrom,
                                    onPlayNext = { track ->
                                        controller.playNext(track)
                                        libraryViewModel.recordRadioEvent(track.id, RadioEventType.QUEUE_ADD, 0L)
                                    },
                                    onAddToQueue = { track ->
                                        controller.addToQueue(track)
                                        libraryViewModel.recordRadioEvent(track.id, RadioEventType.QUEUE_ADD, 0L)
                                    },
                                    onAddToPlaylist = { trackForPlaylistDialog = it },
                                    onInspectTrack = { inspectedTrack = it },
                                    onChangeTrackArtwork = { trackForArtworkDialog = it },
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                when (targetDestination) {
                                    AppDestination.HOME -> {
                                        LaunchedEffect(youtubeExplorerEnabled, jioSaavnExplorerEnabled, tracks.isEmpty()) {
                                            if (youtubeExplorerEnabled && ytClientController.tracks.isEmpty()) {
                                                ytClientController.catalogActive = true
                                            }
                                            if (jioSaavnExplorerEnabled && jioSaavnController.tracks.isEmpty()) {
                                                jioSaavnController.catalogActive = true
                                            }
                                        }
                                        val sandboxPool = remember(streamTracksById, activeSandboxTrack, youtubeExplorerEnabled) {
                                            if (!youtubeExplorerEnabled) emptyList()
                                            else buildList {
                                                activeSandboxTrack?.let { add(it) }
                                                addAll(streamTracksById.values.filter { YoutubeSandboxBridge.isSandboxTrack(it) })
                                            }.distinctBy { it.id }
                                        }
                                        val effectiveRecentlyPlayed = remember(recentlyPlayed, sandboxPool) {
                                            (sandboxPool.take(6) + recentlyPlayed)
                                                .filterNot { com.prathyushin.musicgallery.podcast.PodcastIntelligenceEngine.isPodcastTrack(it) }
                                                .distinctBy { it.id }
                                        }
                                        val effectiveDaylistMix = remember(daylistMix, sandboxPool) {
                                            val base = daylistMix
                                            if (base != null && sandboxPool.isNotEmpty()) {
                                                base.copy(
                                                    tracks = (sandboxPool.take(3) + base.tracks).distinctBy { it.id }
                                                )
                                            } else base
                                        }
                                        val effectiveWeeklyDiscoveryDrop = remember(weeklyDiscoveryDrop, sandboxPool) {
                                            val base = weeklyDiscoveryDrop
                                            if (base != null && sandboxPool.isNotEmpty()) {
                                                base.copy(
                                                    tracks = (sandboxPool.take(4) + base.tracks).distinctBy { it.id }
                                                )
                                            } else base
                                        }
                                        HomeScreen(
                                        savedStreamTracks = streamTracksById.values.toList(),
                                        ytClientTracks = if (youtubeExplorerEnabled) ytClientController.tracks else emptyList(),
                                        jioSaavnTracks = if (jioSaavnExplorerEnabled) jioSaavnController.tracks else emptyList(),
                                        isStreamingCatalogLoading = ytClientController.loading || jioSaavnController.loading,
                                        onPlayYtClientTrack = { ytTrack ->
                                            controller.pause()
                                            jioSaavnController.pause()
                                            activeAudioEngine = 1
                                            ytClientController.playTrack(ytTrack)
                                        },
                                        onPlayJioSaavnTrack = { jsTrack ->
                                            controller.pause()
                                            ytClientController.pause()
                                            activeAudioEngine = 3
                                            jioSaavnController.playTrack(jsTrack)
                                        },
                                        onPlayStreamTrack = { streamTrack ->
                                            playStreamTrackWithAlgorithmQueue(streamTrack)
                                        },
                                        tracks = tracks,
                                        recentlyAdded = recentlyAdded,
                                        mostPlayed = mostPlayed,
                                        recentlyPlayed = effectiveRecentlyPlayed,
                                        weatherMix = weatherMix,
                                        liveWeatherTempC = if (liveWeatherEnabled) liveWeatherTempC else null,
                                        liveWeatherCode = if (liveWeatherEnabled) liveWeatherCode else null,
                                        habitMix = habitMix,
                                        daylistMix = effectiveDaylistMix,
                                        weeklyDiscoveryDrop = effectiveWeeklyDiscoveryDrop,
                                        lastCollection = lastCollection,
                                        onResumeLastCollection = {
                                            val saved = lastCollection
                                            if (saved != null) {
                                                val matchAlbum = albums.firstOrNull { it.name == saved.first }
                                                val matchArtist = artists.firstOrNull { it.name == saved.first }
                                                val matchPl = playlists.firstOrNull { it.name == saved.first }
                                                when {
                                                    matchAlbum != null -> activeDetail = CollectionDetail(matchAlbum.name, matchAlbum.artist, matchAlbum.tracks, albumId = matchAlbum.id)
                                                    matchArtist != null -> activeDetail = CollectionDetail(matchArtist.name, "${matchArtist.albumCount} albums", matchArtist.tracks)
                                                    matchPl != null -> activeDetail = CollectionDetail(matchPl.name, "Playlist", matchPl.trackIds.mapNotNull { tracksById[it] }, playlistId = matchPl.id)
                                                    else -> activeDetail = CollectionDetail(saved.first, saved.second, tracks.take(25))
                                                }
                                            }
                                        },
                                        rediscoverMix = rediscoverMix,
                                        deepCutsMix = deepCutsMix,
                                        constellationMix = constellationMix,
                                        energyFlowMix = energyFlowMix,
                                        similarMix = currentTrack?.let { seed ->
                                            if (similarTracks.isNotEmpty()) {
                                                CuratedMix(
                                                    title = "Similar to ${seed.title}",
                                                    subtitle = "${algorithmConfig.radioMode.label} · Based on what's playing",
                                                    tracks = similarTracks
                                                )
                                            } else null
                                        },
                                        onSelectMood = { mood ->
                                            libraryViewModel.buildMoodMix(mood) { mix ->
                                                activeDetail = CollectionDetail(mix.title, mix.subtitle, mix.tracks)
                                            }
                                        },
                                        albums = albums,
                                        currentTrackId = currentTrack?.id,
                                        favorites = favorites,
                                        accentColor = activePalette.accent,
                                        activeSeason = activeSeason,
                                        userName = userName,
                                        customization = customization,
                                        onPlayTracks = ::playList,
                                        onToggleFavorite = libraryViewModel::toggleFavorite,
                                        onStartRadio = ::startRadioFrom,
                                        onPlayNext = { track ->
                                            controller.playNext(track)
                                            libraryViewModel.recordRadioEvent(track.id, RadioEventType.QUEUE_ADD, 0L)
                                        },
                                        onAddToQueue = { track ->
                                            controller.addToQueue(track)
                                            libraryViewModel.recordRadioEvent(track.id, RadioEventType.QUEUE_ADD, 0L)
                                        },
                                        onAddToPlaylist = { trackForPlaylistDialog = it },
                                        onInspectTrack = { inspectedTrack = it },
                                    onChangeTrackArtwork = { trackForArtworkDialog = it },
                                        onOpenAlbum = { album ->
                                            sessionStore.saveLastCollection(album.name, album.artist)
                                            lastCollection = album.name to album.artist
                                            activeDetail = CollectionDetail(album.name, album.artist, album.tracks, albumId = album.id)
                                        },
                                        pinnedMixTitles = pinnedMixTitles,
                                        onTogglePinMix = { title -> pinnedMixTitles = sessionStore.togglePinnedMixTitle(title) },
                                        onSurpriseMe = {
                                            libraryViewModel.surpriseMeRadio { radioQueue ->
                                                playList(radioQueue, 0)
                                            }
                                        },
                                        onOpenStudioHub = { showStudioHub = true },
                                        onOpenMix = { title, subtitle, mixTracks ->
                                            sessionStore.saveLastCollection(title, subtitle)
                                            lastCollection = title to subtitle
                                            activeDetail = CollectionDetail(title, subtitle, mixTracks)
                                        },
                                        listeningFocus = listeningFocus,
                                        onOpenExplore = { destination = AppDestination.DISCOVER },
                                        onOpenPodcasts = { switchMode(true) },
                                        modifier = screenModifier
                                        )
                                    }

                                    AppDestination.LIBRARY -> {
                                        val hybridDownloadStatuses by com.prathyushin.musicgallery.data.HybridDownloadCoordinator.statuses.collectAsState()
                                        LibraryScreen(
                                            savedStreamTracks = streamTracksById.values.toList(),
                                            downloadStatuses = hybridDownloadStatuses,
                                            onDownloadTrack = { streamTrack ->
                                                com.prathyushin.musicgallery.data.HybridDownloadCoordinator.markDownloading(streamTrack.id)
                                                Toast.makeText(context, "Saving '${streamTrack.title}' offline…", Toast.LENGTH_SHORT).show()
                                                appScope.launch {
                                                    val res = OpenMusicCatalog.downloadTrackOffline(context.applicationContext, streamTrack)
                                                    res.onSuccess { msg ->
                                                        com.prathyushin.musicgallery.data.HybridDownloadCoordinator.markDownloaded(streamTrack.id)
                                                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                                        MusicGalleryNotificationCenter.notifyDownloadCompleted(
                                                            context.applicationContext,
                                                            streamTrack.title,
                                                            msg
                                                        )
                                                        if ((activity as? MainActivity)?.hasAudioPermission() == true) {
                                                            libraryViewModel.scanLibrary()
                                                        }
                                                    }.onFailure { err ->
                                                        com.prathyushin.musicgallery.data.HybridDownloadCoordinator.markFailed(streamTrack.id)
                                                        val reason = err.message ?: "Error"
                                                        Toast.makeText(context, "Save failed: $reason", Toast.LENGTH_SHORT).show()
                                                        MusicGalleryNotificationCenter.notifyDownloadFailed(
                                                            context.applicationContext,
                                                            streamTrack.title,
                                                            reason
                                                        )
                                                    }
                                                }
                                            },
                                            tracks = tracks,
                                        albums = albums,
                                        artists = artists,
                                        folders = folders,
                                        playlists = playlists,
                                        favorites = favorites,
                                        currentTrackId = currentTrack?.id,
                                        accentColor = activePalette.accent,
                                        selectedTab = libraryTab,
                                        onSelectTab = { libraryTab = it },
                                        onPlayTracks = ::playList,
                                        onToggleFavorite = libraryViewModel::toggleFavorite,
                                        onStartRadio = ::startRadioFrom,
                                        onPlayNext = { track ->
                                            controller.playNext(track)
                                            libraryViewModel.recordRadioEvent(track.id, RadioEventType.QUEUE_ADD, 0L)
                                        },
                                        onAddToQueue = { track ->
                                            controller.addToQueue(track)
                                            libraryViewModel.recordRadioEvent(track.id, RadioEventType.QUEUE_ADD, 0L)
                                        },
                                        onAddToPlaylist = { trackForPlaylistDialog = it },
                                        onInspectTrack = { inspectedTrack = it },
                                    onChangeTrackArtwork = { trackForArtworkDialog = it },
                                        onOpenAlbum = { album ->
                                            sessionStore.saveLastCollection(album.name, album.artist)
                                            lastCollection = album.name to album.artist
                                            activeDetail = CollectionDetail(album.name, album.artist, album.tracks, albumId = album.id)
                                        },
                                        onOpenArtist = { artist ->
                                            activeDetail = CollectionDetail(artist.name, "${artist.albumCount} albums", artist.tracks, isArtist = true)
                                        },
                                        onOpenFolder = { folder ->
                                            activeDetail = CollectionDetail(folder.name, folder.path, folder.tracks)
                                        },
                                        onOpenFavorites = {
                                            val favTracks = favorites.mapNotNull { tracksById[it] }
                                            activeDetail = CollectionDetail("Liked Songs", "Your favorites", favTracks)
                                        },
                                        onOpenPlaylist = { playlist ->
                                            val plTracks = playlist.trackIds.mapNotNull { tracksById[it] }
                                            activeDetail = CollectionDetail(playlist.name, "Playlist", plTracks, playlistId = playlist.id)
                                        },
                                        onCreatePlaylist = libraryViewModel::createPlaylist,
                                        onDeletePlaylist = libraryViewModel::deletePlaylist,
                                        onImportFolderAsPlaylist = { folderPlaylistImportLauncher.launch(null) },
                                        onImportM3u8AsPlaylist = { m3u8ImportLauncher.launch(arrayOf("*/*")) },
                                        onImportCsvAsPlaylist = { csvImportLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "application/csv", "text/plain", "*/*")) },
                                        wantedTracksCount = ghostTracks.size,
                                        onOpenWantedTracks = { showWantedTracksDialog = true },
                                        onSaveFolderAsPlaylist = { folder ->
                                            libraryViewModel.createPlaylistWithTracks(
                                                name = folder.name,
                                                trackIds = folder.tracks.map { it.id }
                                            )
                                            Toast.makeText(
                                                context,
                                                "Saved folder '${folder.name}' as playlist (${folder.tracks.size} songs)",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        },
                                        modifier = screenModifier
                                        )
                                    }

                                    AppDestination.DISCOVER -> Box(modifier = screenModifier.fillMaxSize()) {
                                        OpenMusicScreen(
                                        accentColor = activePalette.accent,
                                        currentTrackId = currentTrack?.id,
                                        localTracks = tracks,
                                        recoDao = libraryViewModel.recoDao,
                                        recommendationEngine = libraryViewModel.recommendationEngine,
                                        externalYtClientController = ytClientController,
                                        showYtClientCatalog = youtubeExplorerEnabled,
                                        externalJioSaavnController = jioSaavnController,
                                        showJioSaavnCatalog = jioSaavnExplorerEnabled,
                                        onOpenYtSandboxTrack = { openSandboxTrack(it) },
                                        onOpenYtSandboxSearch = { openSandboxSearch(it) },
                                        onLikeYtSandboxTrack = { likeAndLinkSandboxTrack(it) },
                                        favoriteIds = favorites,
                                        onToggleFavorite = { favTrack ->
                                            streamTracksById = streamTracksById + (favTrack.id to favTrack)
                                            libraryViewModel.toggleFavorite(favTrack.id)
                                        },
                                        onPlayStreamTrack = { streamTrack ->
                                            playStreamTrackWithAlgorithmQueue(streamTrack)
                                        },
                                        onPlayStreamQueue = { queueList, idx ->
                                            val seed = queueList.getOrNull(idx)
                                            if (seed != null) {
                                                val siblings = queueList.drop(idx + 1) + queueList.take(idx)
                                                playStreamTrackWithAlgorithmQueue(seed, siblingTracks = siblings)
                                            }
                                        },
                                        onOpenStreamingHub = { tabIdx ->
                                            streamingHubTab = tabIdx
                                            showStreamingHub = true
                                        },
                                        onOpenDownloads = {
                                            libraryTab = LibraryTab.DOWNLOADED
                                            destination = AppDestination.LIBRARY
                                        },
                                        onDownloadStreamTrack = { streamTrack ->
                                            com.prathyushin.musicgallery.data.HybridDownloadCoordinator.markDownloading(streamTrack.id)
                                            OfflineDownloadManager.initialize(
                                                context = context.applicationContext,
                                                onCompleted = { done ->
                                                    com.prathyushin.musicgallery.data.HybridDownloadCoordinator.markDownloaded(done.track.id)
                                                    MusicGalleryNotificationCenter.notifyDownloadCompleted(
                                                        context.applicationContext,
                                                        done.track.title,
                                                        "Saved '${done.track.title}' to Downloaded library"
                                                    )
                                                    if ((activity as? MainActivity)?.hasAudioPermission() == true) {
                                                        libraryViewModel.scanLibrary()
                                                    }
                                                },
                                                onFailed = { failed, reason ->
                                                    MusicGalleryNotificationCenter.notifyDownloadFailed(
                                                        context.applicationContext,
                                                        failed.track.title,
                                                        reason
                                                    )
                                                }
                                            )
                                            val queued = OfflineDownloadManager.enqueue(context.applicationContext, streamTrack)
                                            val toastMsg = when (queued.status) {
                                                OfflineDownloadStatus.COMPLETED -> "'${streamTrack.title}' is already downloaded"
                                                OfflineDownloadStatus.WAITING_WIFI -> "Queued '${streamTrack.title}' (waiting for Wi-Fi)"
                                                else -> "Queued '${streamTrack.title}' for offline download"
                                            }
                                            Toast.makeText(context, toastMsg, Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    }

                                    AppDestination.STATS -> StatsScreen(
                                        stats = weeklyStats,
                                        monthlyRecap = monthlyRecap,
                                        availableMonths = availableRecapMonths,
                                        selectedMonth = selectedRecapMonth,
                                        onSelectMonth = libraryViewModel::selectRecapMonth,
                                        yearlyWrap = yearlyWrap,
                                        streaksAndBadges = streaksAndBadges,
                                        onOpenYearlyWrap = { showYearlyWrap = true },
                                        onOpenCrateRush = { showCrateRush = true },
                                        onExportTasteCard = {
                                            tasteCardExportLauncher.launch("music_gallery_taste_card.json")
                                        },
                                        onImportFriendTasteCard = {
                                            tasteCardImportLauncher.launch(arrayOf("application/json", "*/*"))
                                        },
                                        blendSummaryText = blendSummaryText,
                                        allTracks = tracks,
                                        accentColor = activePalette.accent,
                                        onPlayTracks = ::playList,
                                        weeklyGoalMinutes = weeklyGoalMinutes,
                                        completedSessionsCount = completedSessionsCount,
                                        onUpdateWeeklyGoalMinutes = { mins ->
                                            weeklyGoalMinutes = mins
                                            sessionStore.saveWeeklyGoalMinutes(mins)
                                        },
                                        onShowSessionSummary = {
                                            val elapsedMin = if (sessionStartedAtMs > 0L) {
                                                ((System.currentTimeMillis() - sessionStartedAtMs) / 60_000L).toInt().coerceAtLeast(1)
                                            } else {
                                                weeklyStats.minutesPlayed.toInt().coerceAtLeast(1)
                                            }
                                            activeSessionSummary = SessionProgressSnapshot(
                                                tracksPlayed = sessionTracksPlayed.coerceAtLeast(1),
                                                minutesListened = elapsedMin,
                                                lastTrackTitle = currentTrack?.title.orEmpty(),
                                                lastArtist = currentTrack?.artist.orEmpty(),
                                                isMeaningfulSession = true
                                            )
                                        },
                                        modifier = screenModifier
                                    )

                                    AppDestination.SEARCH -> SearchScreen(
                                        query = searchQuery,
                                        playlistNames = playlists.map { it.name },
                                        onQueryChange = { searchQuery = it },
                                        tracks = tracks,
                                        onSearchTracks = libraryViewModel::searchTracksUnified,
                                        currentTrackId = currentTrack?.id,
                                        favorites = favorites,
                                        onPlayTracks = ::playList,
                                        onToggleFavorite = libraryViewModel::toggleFavorite,
                                        onStartRadio = ::startRadioFrom,
                                        onPlayNext = { track ->
                                            controller.playNext(track)
                                            libraryViewModel.recordRadioEvent(track.id, RadioEventType.QUEUE_ADD, 0L)
                                        },
                                        onAddToQueue = { track ->
                                            controller.addToQueue(track)
                                            libraryViewModel.recordRadioEvent(track.id, RadioEventType.QUEUE_ADD, 0L)
                                        },
                                        onAddToPlaylist = { trackForPlaylistDialog = it },
                                        onInspectTrack = { inspectedTrack = it },
                                    onChangeTrackArtwork = { trackForArtworkDialog = it },
                                        onPlayTrackAtTimestamp = { track, tsMs ->
                                            playList(listOf(track), 0)
                                            controller.seekTo(tsMs)
                                        },
                                        onPlayStreamTrack = { streamTrack ->
                                            playStreamTrackWithAlgorithmQueue(streamTrack)
                                        },
                                        onOpenStreamingHub = { tabIdx ->
                                            streamingHubTab = tabIdx
                                            showStreamingHub = true
                                        },
                                        showYtClientCatalog = youtubeExplorerEnabled,
                                        onPlayYtClientTrack = { ytTrack ->
                                            controller.pause()
                                            jioSaavnController.pause()
                                            activeAudioEngine = 1
                                            ytClientController.playTrack(ytTrack)
                                        },
                                        onSeedYtPool = { pool ->
                                            if (pool.isNotEmpty()) {
                                                ytClientController.mergeTracks(pool, prioritizeIncoming = false)
                                            }
                                        },
                                        showJioSaavnCatalog = jioSaavnExplorerEnabled,
                                        onPlayJioSaavnTrack = { jsTrack ->
                                            controller.pause()
                                            ytClientController.pause()
                                            activeAudioEngine = 3
                                            jioSaavnController.playTrack(jsTrack)
                                        },
                                        onSeedJioSaavnPool = { pool ->
                                            if (pool.isNotEmpty()) {
                                                jioSaavnController.mergeTracks(pool, prioritizeIncoming = false)
                                            }
                                        },
                                        modifier = screenModifier
                                    )
                                }
                            }
                            }

                            // Tucked-away Settings escape hatch: only mounts when the user opens
                            // Settings -> Refresh Web Session to sign in or pass a playback check.
                            if (youtubeExplorerEnabled && showYtZeroLoginImportSheet) {
                                com.prathyushin.musicgallery.ui.screens.YtZeroLoginSyncSheet(
                                    accentColor = activePalette.accent,
                                    onDismiss = { showYtZeroLoginImportSheet = false },
                                    onPlaylistImported = { imported ->
                                        val asTracks = imported.tracks.map { it.toTrack() }
                                        streamTracksById = streamTracksById + asTracks.associateBy { it.id }
                                        ytClientController.mergeTracks(imported.tracks, prioritizeIncoming = false)
                                        libraryViewModel.upsertPlaylistWithTracks(
                                            name = imported.title,
                                            trackIds = asTracks.map { it.id }
                                        )
                                    },
                                    onClearSandboxData = {
                                        ytClientController.clearSession()
                                    },
                                    onOpenSelfHealReport = {
                                        showStreamingSelfHealSheet = true
                                    }
                                )
                            }
                            if (youtubeExplorerEnabled && showStreamingSelfHealSheet) {
                                com.prathyushin.musicgallery.ui.screens.StreamingSelfHealSheet(
                                    accentColor = activePalette.accent,
                                    onDismiss = { showStreamingSelfHealSheet = false },
                                    onRunSelfHeal = { issueType ->
                                        val st = ytClientController.playbackState
                                        val snap = com.prathyushin.musicgallery.webshield.EngineHealthSnapshot(
                                            hasWebView = ytClientController.playbackWebView != null,
                                            isEngineWarm = ytClientController.playbackEngineWarm,
                                            activeVideoId = st.currentTrack?.videoId,
                                            isPlaying = st.isPlaying,
                                            isBuffering = st.isBuffering,
                                            pendingAutoPlay = ytClientController.pendingAutoPlay,
                                            queuedTrackCount = ytClientController.tracks.size,
                                            isMedia3Competing = media3Playing && activeAudioEngine == 1
                                        )
                                        com.prathyushin.musicgallery.webshield.StreamingSelfHealingEngine.diagnoseAndAutoFix(
                                            issueType = issueType,
                                            snapshot = snap,
                                            onClearAndRewarmEngine = {
                                                ytClientController.userPausedAtMs = 0L
                                                ytClientController.stallFallbackAttemptedForId = null
                                                ytClientController.clearSession()
                                                ytClientController.playbackWebView?.loadUrl("https://music.youtube.com")
                                            },
                                            onReloadActiveTrack = { vid ->
                                                ytClientController.pendingAutoPlay = true
                                                ytClientController.playbackStartedAtMs = System.currentTimeMillis()
                                                ytClientController.playbackWebView?.loadUrl(
                                                    YtClientDomBridge.buildWatchUrl(vid)
                                                )
                                            },
                                            onResolveCompetingAudio = {
                                                controller.pause()
                                                pauseWebSandboxNow()
                                                ytClientController.userPausedAtMs = 0L
                                            },
                                            onMergeQueueTracks = { fresh ->
                                                ytClientController.mergeTracks(fresh, prioritizeIncoming = false)
                                            }
                                        )
                                    }
                                )
                            }
                        }

                        val playerReducedMotion = remember {
                            runCatching {
                                android.provider.Settings.Global.getFloat(
                                    context.contentResolver,
                                    android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
                                    1f
                                ) == 0f
                            }.getOrDefault(false)
                        }
                        val sandboxActiveForPlayer = activeAudioEngine == 2 && activeSandboxTrack != null
                        val playerTrack = if (sandboxActiveForPlayer) activeSandboxTrack else currentTrack
                        val playerPlaying = if (sandboxActiveForPlayer) sandboxIsPlaying else playing
                        val playerPosMs = if (sandboxActiveForPlayer) sandboxPosMs else positionMs
                        val playerDurMs = if (sandboxActiveForPlayer) sandboxDurMs else durationMs
                        val playerQueue = if (sandboxActiveForPlayer) {
                            unifiedQueueState.tracks.takeIf { it.isNotEmpty() }
                                ?: ytClientController.queueAsTracks.takeIf { it.isNotEmpty() }
                                ?: listOfNotNull(activeSandboxTrack)
                        } else {
                            queueTracks
                        }
                        AnimatedVisibility(
                            visible = showPlayer && playerTrack != null,
                            enter = if (playerReducedMotion) {
                                fadeIn(animationSpec = tween(160))
                            } else {
                                scaleIn(
                                    initialScale = 0.88f,
                                    transformOrigin = TransformOrigin(0.5f, 1f),
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = 380f
                                    )
                                ) + slideInVertically(
                                    initialOffsetY = { it / 6 },
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = 380f
                                    )
                                ) + fadeIn(animationSpec = tween(240))
                            },
                            exit = if (playerReducedMotion) {
                                fadeOut(animationSpec = tween(120))
                            } else {
                                scaleOut(
                                    targetScale = 0.90f,
                                    transformOrigin = TransformOrigin(0.5f, 1f),
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = 520f
                                    )
                                ) + slideOutVertically(
                                    targetOffsetY = { it / 6 },
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = 520f
                                    )
                                ) + fadeOut(animationSpec = tween(150))
                            }
                        ) {
                            playerTrack?.let { track ->
                                val effectiveQueue = if (playerQueue.isNotEmpty()) playerQueue else listOf(track)
                                val effectiveIdx = effectiveQueue.indexOfFirst {
                                    it.id == track.id ||
                                        (it.stableTrackKey.isNotBlank() && it.stableTrackKey == track.stableTrackKey) ||
                                        (!it.contentUri.isNullOrBlank() && it.contentUri == track.contentUri)
                                }.coerceAtLeast(0)
                                NowPlayingScreen(
                                    queueTracks = effectiveQueue,
                                    currentIndex = effectiveIdx,
                                    track = track,
                                    playing = playerPlaying,
                                    positionMs = playerPosMs,
                                    durationMs = playerDurMs,
                                    playbackSpeed = playbackSpeed,
                                    abLoop = abLoop,
                                    shuffleEnabled = shuffleEnabled,
                                    shuffleMode = shuffleMode,
                                    repeatMode = repeatMode,
                                    sleepTimerRemainingMs = sleepTimerRemainingMs,
                                    sleepSongsRemaining = sleepSongsRemaining,
                                    isFavorite = track.id in favorites,
                                    palette = activePalette,
                                    customization = customization,
                                    audioEffects = audioEffects,
                                    onToggleEqEnabled = controller::setEqEnabled,
                                    onSelectEqPreset = controller::applyEqPreset,
                                    onEqBandLevelChange = controller::setEqBandLevel,
                                    onBassBoostChange = controller::setBassBoost,
                                    onVirtualizerChange = controller::setVirtualizer,
                                    onCrossfadeChange = controller::setCrossfadeSeconds,
                                    audioOutput = activeAudioOutput,
                                    audioOutputProfile = activeAudioOutputProfile,
                                    onUpdateAudioOutputProfile = { targetOutput, updatedProfile ->
                                        SmartAudioOutputEngine.saveDeviceProfile(context, targetOutput.deviceKey, updatedProfile)
                                        audioOutputProfileVersion++
                                    },
                                    onClose = { showPlayer = false },
                                    onPlayPause = {
                                        when {
                                            activeEngineIsYt -> ytClientController.togglePlayPause()
                                                        activeEngineIsJioSaavn -> jioSaavnController.togglePlayPause()
                                            sandboxActiveForPlayer -> sandboxTogglePlayPause()
                                            playing -> controller.pause()
                                            else -> controller.resume()
                                        }
                                    },
                                    onNext = {
                                        when {
                                            activeEngineIsYt -> ytClientController.playNext()
                                                        activeEngineIsJioSaavn -> jioSaavnController.playNext()
                                            sandboxActiveForPlayer -> sandboxNext()
                                            media3QueueTracks.size <= 1 && advanceMasterQueue(+1) -> Unit
                                            else -> controller.next()
                                        }
                                    },
                                    onPrevious = {
                                        when {
                                            activeEngineIsYt -> ytClientController.playPrevious()
                                                        activeEngineIsJioSaavn -> jioSaavnController.playPrevious()
                                            sandboxActiveForPlayer -> sandboxPrevious()
                                            media3PositionMs <= 3_500L && media3QueueTracks.size <= 1 && advanceMasterQueue(-1) -> Unit
                                            else -> controller.previous()
                                        }
                                    },
                                    onSeekTo = { pos ->
                                        when {
                                            activeEngineIsYt -> ytClientController.seekTo(pos)
                                            activeEngineIsJioSaavn -> jioSaavnController.seekTo(pos)
                                            sandboxActiveForPlayer -> sandboxSeekTo(pos)
                                            else -> controller.seekTo(pos)
                                        }
                                    },
                                    onToggleShuffle = {
                                        controller.cycleShuffleMode(
                                            onSmartShuffleEnabled = {
                                                val seed = currentTrack
                                                if (seed != null && similarTracks.isNotEmpty()) {
                                                    similarTracks.take(5).forEach { sim -> controller.addToQueue(sim) }
                                                    Toast.makeText(context, "Smart Shuffle: wove similar tracks into queue", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        )
                                    },
                                    onCycleRepeat = controller::cycleRepeatMode,
                                    onToggleFavorite = {
                                        if (sandboxActiveForPlayer) likeAndLinkSandboxTrack(track)
                                        else libraryViewModel.toggleFavorite(track.id)
                                    },
                                    onChangeArtwork = { trackForArtworkDialog = it },
                                    localLibraryTracks = tracks,
                                    onPlayReplacementTrack = { replacement ->
                                        if (replacement.id < 0L) {
                                            streamTracksById = streamTracksById + (replacement.id to replacement)
                                        }
                                        controller.playQueue(listOf(replacement), 0)
                                    },
                                    onPageSelected = { idx ->
                                        val chosen = effectiveQueue.getOrNull(idx)
                                        val isAlreadyActive = chosen != null && (
                                            chosen.id == track.id ||
                                                (chosen.stableTrackKey.isNotBlank() && chosen.stableTrackKey == track.stableTrackKey) ||
                                                (!chosen.contentUri.isNullOrBlank() && chosen.contentUri == track.contentUri)
                                        )
                                        if (isAlreadyActive) return@NowPlayingScreen
                                        when {
                                            activeEngineIsYt -> {
                                                val chosenVid = chosen?.let { YtClientDomBridge.extractVideoId(it) }
                                                val ytIdx = if (chosenVid != null) {
                                                    ytClientController.tracks.indexOfFirst { it.videoId == chosenVid }
                                                } else idx
                                                if (ytIdx >= 0) ytClientController.playQueueAt(ytIdx)
                                            }
                                            activeEngineIsJioSaavn -> {
                                                val chosenJs = chosen?.let { JioSaavnDomBridge.fromTrack(it) }
                                                if (chosenJs != null) {
                                                    jioSaavnController.playTrack(chosenJs)
                                                } else if (chosen != null) {
                                                    playMasterQueueTrack(chosen)
                                                }
                                            }
                                            sandboxActiveForPlayer -> {
                                                val chosen = effectiveQueue.getOrNull(idx)
                                                val vid = chosen?.let { YtClientDomBridge.extractVideoId(it) }
                                                if (vid != null) {
                                                    sandboxLoadVideoId(
                                                        videoId = vid,
                                                        title = chosen.title,
                                                        artist = chosen.artist,
                                                        artworkUrl = chosen.artworkUri,
                                                        durationMs = chosen.durationMs.coerceAtLeast(180_000L)
                                                    )
                                                }
                                            }
                                            else -> controller.skipToQueueIndex(idx)
                                        }
                                    },
                                    similarTracks = similarTracks,
                                    onStartRadio = ::startRadioFrom,
                                    onQueueSimilarTrack = { sim ->
                                        com.prathyushin.musicgallery.playback.UnifiedQueueRepository.addToQueue(sim)
                                        if (activeAudioEngine == 0) {
                                            controller.addToQueue(sim)
                                        }
                                        libraryViewModel.recordRadioEvent(sim.id, RadioEventType.QUEUE_ADD, 0L)
                                    },
                                    onMoveQueueItem = { from, to ->
                                        com.prathyushin.musicgallery.playback.UnifiedQueueRepository.moveItem(from, to)
                                        if (activeAudioEngine == 0) controller.moveQueueItem(from, to)
                                    },
                                    onRemoveQueueItem = { idx ->
                                        com.prathyushin.musicgallery.playback.UnifiedQueueRepository.removeItem(idx)
                                        if (activeAudioEngine == 0) controller.removeQueueItem(idx)
                                    },
                                    onChangeSpeedPitch = controller::setPlaybackSpeedAndPitch,
                                    onToggleAbLoop = controller::toggleAbLoopPoint,
                                    onClearAbLoop = controller::clearAbLoop,
                                    onSetSleepTimer = controller::setSleepTimer,
                                    onSetSleepAfterSongs = controller::setSleepAfterSongs,
                                    onCancelSleepTimer = controller::cancelSleepTimer,
                                    onSaveQueueAsPlaylist = { plName, ids ->
                                        libraryViewModel.createPlaylistWithTracks(plName, ids)
                                        Toast.makeText(context, "Saved '$plName' (${ids.size} tracks)", Toast.LENGTH_SHORT).show()
                                    },
                                    onClearUpcomingQueue = {
                                        com.prathyushin.musicgallery.playback.UnifiedQueueRepository.clearUpcoming()
                                        if (activeAudioEngine == 0) controller.clearUpcomingQueue()
                                        Toast.makeText(context, "Cleared upcoming queue (tap Undo to restore)", Toast.LENGTH_SHORT).show()
                                    },
                                    canUndoQueue = com.prathyushin.musicgallery.playback.UnifiedQueueRepository.canUndoQueue.collectAsState().value,
                                    onUndoQueueChange = {
                                        val restored = com.prathyushin.musicgallery.playback.UnifiedQueueRepository.undoLastChange()
                                        if (restored != null) {
                                            if (activeAudioEngine == 0) {
                                                controller.syncQueuePreservingPlayback(restored.tracks, restored.activeIndex)
                                            }
                                            Toast.makeText(context, "Queue restored (${restored.tracks.size} tracks)", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    onDeduplicateQueue = {
                                        val removed = com.prathyushin.musicgallery.playback.UnifiedQueueRepository.deduplicateQueue()
                                        if (removed > 0) {
                                            val updated = com.prathyushin.musicgallery.playback.UnifiedQueueRepository.state.value
                                            if (activeAudioEngine == 0) {
                                                controller.syncQueuePreservingPlayback(updated.tracks, updated.activeIndex)
                                            }
                                            Toast.makeText(context, "Removed $removed duplicate${if (removed == 1) "" else "s"}", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    onOpenArtist = { artistName ->
                                        val artistGroup = artists.firstOrNull { it.name.equals(artistName, ignoreCase = true) }
                                        if (artistGroup != null) {
                                            showPlayer = false
                                            activeDetail = CollectionDetail(artistGroup.name, "${artistGroup.albumCount} albums", artistGroup.tracks, isArtist = true)
                                        }
                                    },
                                    showAudioInfo = showAudioInfoEnabled,
                    onOpenAlbum = { albumName ->
                                        val albumGroup = albums.firstOrNull { it.name.equals(albumName, ignoreCase = true) }
                                        if (albumGroup != null) {
                                            showPlayer = false
                                            activeDetail = CollectionDetail(albumGroup.name, albumGroup.artist, albumGroup.tracks, albumId = albumGroup.id)
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = showDesignLab,
                enter = fadeIn() + slideInVertically { it / 8 },
                exit = fadeOut() + slideOutVertically { it / 8 }
            ) {
                DesignLabScreen(
                    accentColor = activePalette.accent,
                    currentTrackTitle = currentTrack?.title.orEmpty(),
                    isPlaying = playing,
                    atmosphereConfig = livingAtmosphereConfig,
                    onUpdateAtmosphere = { livingAtmosphereConfig = it },
                    glassLabConfig = glassLabConfig,
                    onUpdateGlassLab = { glassLabConfig = it },
                    activeProfile = activeUiProfile,
                    onApplyProfile = { profile ->
                        activeUiProfile = profile
                        sessionStore.saveActiveProfileId(profile.id)
                        val currentHour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
                        val updated = profile.applyToCustomization(customization, currentHour)
                        customization = updated
                        sessionStore.saveCustomization(updated)
                    },
                    bottomNavConfig = customization.bottomNavConfig,
                    onUpdateBottomNavConfig = { nextNav ->
                        val updated = customization.copy(bottomNavConfig = nextNav)
                        customization = updated
                        sessionStore.saveCustomization(updated)
                    },
                    savedProfiles = allUiProfiles,
                    onSaveCustomProfile = { custom ->
                        val nextCustom = customUiProfiles + custom
                        customUiProfiles = nextCustom
                        sessionStore.saveCustomProfiles(nextCustom)
                    },
                    onBack = { showDesignLab = false }
                )
            }

            AnimatedVisibility(
                visible = showStudioHub,
                enter = fadeIn() + slideInVertically { it / 8 },
                exit = fadeOut() + slideOutVertically { it / 8 }
            ) {
                StudioHubScreen(
                    tracks = tracks,
                    currentTrack = currentTrack,
                    accentColor = activePalette.accent,
                    spatialAudioEngine = spatialAudioEngine,
                    auracastManager = auracastManager,
                    lanEngine = lanEngine,
                    systemHealth = systemHealth,
                    onRunAppFunction = ::executeAppFunction,
                    onPlayTrack = { target ->
                        val idx = tracks.indexOfFirst { it.id == target.id }
                        if (idx >= 0) playList(tracks, idx) else playList(listOf(target), 0)
                    },
                    onBack = { showStudioHub = false }
                )
            }

            AnimatedVisibility(
                visible = showStreamingHub,
                enter = fadeIn() + slideInVertically { it / 8 },
                exit = fadeOut() + slideOutVertically { it / 8 }
            ) {
                NetworkAudioSettingsPage(
                    accentColor = activePalette.accent,
                    initialTabIndex = streamingHubTab,
                    onPlayTracks = { list, idx ->
                        val onlineMap = list.filter { it.isRemoteStream || it.contentUri?.startsWith("http") == true || it.contentUri?.startsWith("mg") == true }
                            .associateBy { it.id }
                        if (onlineMap.isNotEmpty()) {
                            streamTracksById = streamTracksById + onlineMap
                        }
                        playList(list, idx)
                    },
                    onBack = { showStreamingHub = false }
                )
            }

            AnimatedVisibility(
                visible = showCrateRush,
                enter = fadeIn() + slideInVertically { it / 6 },
                exit = fadeOut() + slideOutVertically { it / 6 }
            ) {
                CrateRushScreen(
                    tracks = tracks,
                    accentColor = activePalette.accent,
                    onPlayPreviewTrack = { target, startMs ->
                        playList(listOf(target), 0)
                        controller.seekTo(startMs)
                    },
                    onClose = { showCrateRush = false }
                )
            }

            AnimatedVisibility(
                visible = showYearlyWrap,
                enter = fadeIn() + slideInVertically { it / 6 },
                exit = fadeOut() + slideOutVertically { it / 6 }
            ) {
                YearlyWrapScreen(
                    wrap = yearlyWrap,
                    allTracks = tracks,
                    accentColor = activePalette.accent,
                    onClose = { showYearlyWrap = false },
                    onPlayTracks = { list, idx ->
                        showYearlyWrap = false
                        playList(list, idx)
                    }
                )
            }

            AnimatedVisibility(
                visible = showSettings && !showAbout,
                enter = fadeIn() + slideInVertically { it / 8 },
                exit = fadeOut() + slideOutVertically { it / 8 }
            ) {
                SettingsScreen(
                    userName = userName,
                    userRegion = userRegion,
                    activeSeason = activeSeason,
                    seasonPref = seasonPref,
                    customization = customization,
                    audioEffects = audioEffects,
                    trackCount = tracks.size,
                    tracks = tracks,
                    albums = albums,
                    playlists = playlists,
                    indexedTrackCount = indexedTrackCount,
                    albumCount = albums.size,
                    artistCount = artists.size,
                    algorithmConfig = algorithmConfig,
                    volumeNormalizationEnabled = volumeNormalizationEnabled,
                    headsetAutoResumeEnabled = headsetAutoResumeEnabled,
                    bluetoothAutoResumeEnabled = bluetoothAutoResumeEnabled,
                    showAudioInfoEnabled = showAudioInfoEnabled,
                    skipSilenceEnabled = skipSilenceEnabled,
                    shakeToSkipEnabled = shakeToSkipEnabled,
                    lockScreenPlayerEnabled = lockScreenPlayerEnabled,
                    musicHapticsEnabled = musicHapticsEnabled,
                    musicHapticsSupported = musicHapticsSupported,
                    allFolders = allDiscoveredFolders,
                    excludedFolders = excludedFolders,
                    duplicateGroups = duplicateGroups,
                    tagCleanupStatus = tagCleanupStatus,
                    accentColor = activePalette.accent,
                    liveWeatherEnabled = liveWeatherEnabled,
                    hasLocationPermission = hasLocationPermission,
                    weatherStatusText = weatherStatusText,
                    backupStatusText = backupStatusText,
                    updateStatusText = updateStatusText,
                    availableUpdate = availableUpdate,
                    onBack = { showSettings = false },
                    onOpenStreamingSelfHeal = {
                        showStreamingSelfHealSheet = true
                    },
                    onOpenYtZeroLoginImport = {
                        showYtZeroLoginImportSheet = true
                    },
                    onUpdateCustomization = { updated ->
                        if (updated.isLightMode != customization.isLightMode) {
                            themeSpreadNonce++
                        }
                        customization = updated
                        sessionStore.saveCustomization(updated)
                    },
                    onSelectSeasonPref = { pref ->
                        seasonPref = pref
                        sessionStore.saveSeasonPreference(pref.name)
                    },
                    onToggleLiveWeather = { enabled ->
                        liveWeatherEnabled = enabled
                        sessionStore.saveLiveWeatherEnabled(enabled)
                    },
                    onRequestLocationPermission = {
                        locationPermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                    },
                    onRefreshLiveWeather = { refreshLiveWeather() },
                    onToggleEqEnabled = controller::setEqEnabled,
                    onBassBoostChange = controller::setBassBoost,
                    onVirtualizerChange = controller::setVirtualizer,
                    onCrossfadeChange = controller::setCrossfadeSeconds,
                    onToggleVolumeNormalization = { enabled ->
                        volumeNormalizationEnabled = enabled
                        sessionStore.setVolumeNormalizationEnabled(enabled)
                    },
                    onToggleHeadsetAutoResume = { enabled ->
                        headsetAutoResumeEnabled = enabled
                        sessionStore.setHeadsetAutoResumeEnabled(enabled)
                    },
                    onToggleBluetoothAutoResume = { enabled ->
                        bluetoothAutoResumeEnabled = enabled
                        sessionStore.setBluetoothAutoResumeEnabled(enabled)
                    },
                    onToggleShowAudioInfo = { enabled ->
                        showAudioInfoEnabled = enabled
                        sessionStore.setShowAudioInfoEnabled(enabled)
                    },
                    onToggleSkipSilence = { enabled ->
                        skipSilenceEnabled = enabled
                        sessionStore.setSkipSilenceEnabled(enabled)
                        controller.setSkipSilenceEnabled(enabled)
                    },
                    onToggleShakeToSkip = { enabled ->
                        shakeToSkipEnabled = enabled
                        sessionStore.setShakeToSkipEnabled(enabled)
                    },
                    onToggleLockScreenPlayer = { enabled ->
                        lockScreenPlayerEnabled = enabled
                        sessionStore.setLockScreenPlayerEnabled(enabled)
                    },
                    onToggleMusicHaptics = { enabled ->
                        musicHapticsEnabled = enabled
                        sessionStore.setMusicHapticsEnabled(enabled)
                        controller.setMusicHapticsEnabled(enabled)
                    },
                    onToggleFolderExcluded = libraryViewModel::toggleFolderExcluded,
                    onCleanUnknownMetadata = {
                        tagCleanupStatus = "Scanning unknown tracks…"
                        libraryViewModel.cleanUnknownMetadata { count ->
                            tagCleanupStatus = if (count > 0) "Cleaned $count track(s)" else "All track tags look clean"
                        }
                    },
                    onUpdateAlgorithmConfig = { updated ->
                        algorithmConfig = updated
                        sessionStore.saveAlgorithmConfig(updated)
                        libraryViewModel.refreshSimilarTracks(currentTrack)
                        libraryViewModel.refreshAlgorithmMixes()
                    },
                    onRebuildSmartMixes = {
                        libraryViewModel.refreshSimilarTracks(currentTrack)
                        libraryViewModel.refreshAlgorithmMixes()
                        libraryViewModel.refreshWeatherMix(activeSeason)
                    },
                    onRescanLibrary = { libraryViewModel.scanLibrary() },
                    onUpdateTrackMetadata = libraryViewModel::updateTrackMetadata,
                    onRenameAlbum = libraryViewModel::renameAlbum,
                    onRenamePlaylist = libraryViewModel::renamePlaylist,
                    onExportBackup = {
                        backupExportLauncher.launch("music_gallery_backup_${System.currentTimeMillis()}.json")
                    },
                    onImportBackup = {
                        backupImportLauncher.launch(arrayOf("application/json", "*/*"))
                    },
                    onOpenProfile = { showProfile = true },
                    onCheckUpdates = {
                        updateStatusText = "Checking for updates…"
                        appScope.launch {
                            val result = AppUpdateChecker.checkForUpdate(AppVersion.VERSION_CODE)
                            availableUpdate = result
                            if (result != null) {
                                updateStatusText = "Update available: v${result.latestVersionName}"
                                UpdateNotificationManager.postIfNew(context, result)
                            } else {
                                updateStatusText = "You're up to date (v${AppVersion.NAME})"
                            }
                        }
                    },
                    onDownloadUpdate = { url ->
                        if (InputSanitizer.isAllowedUpdateDownloadUrl(url)) {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                            }
                        }
                    },
                    onPlayNetworkTracks = ::playList,
                    onOpenStudioHub = {
                        showSettings = false
                        showStudioHub = true
                    },
                    onOpenAbout = { showAbout = true }
                )
            }

            AnimatedVisibility(
                visible = showProfile,
                enter = fadeIn() + slideInVertically { it / 8 },
                exit = fadeOut() + slideOutVertically { it / 8 }
            ) {
                ProfileScreen(
                    userName = userName,
                    userBio = userBio,
                    userRegion = userRegion,
                    customization = customization,
                    listeningFocus = listeningFocus,
                    trackCount = tracks.size,
                    albumCount = albums.size,
                    favoriteCount = favorites.size,
                    accentColor = activePalette.accent,
                    onSaveProfile = { nextName, nextRegion ->
                        userName = nextName
                        userRegion = nextRegion
                        sessionStore.saveUserProfile(nextName, nextRegion)
                    },
                    onSaveBio = { nextBio ->
                        userBio = nextBio
                        sessionStore.saveUserBio(nextBio)
                    },
                    onSelectExperienceMode = { modeOpt -> applyExperienceMode(modeOpt) },
                    onToggleLightMode = { lightOpt ->
                        if (customization.isLightMode != lightOpt) {
                            customization = customization.copy(isLightMode = lightOpt)
                            sessionStore.saveCustomization(customization)
                            themeSpreadNonce++
                        }
                    },
                    onSelectListeningFocus = { focusOpt ->
                        listeningFocus = focusOpt
                        sessionStore.saveListeningFocus(focusOpt)
                    },
                    onSelectAccentPreset = { preset ->
                        customization = customization.copy(accentPreset = preset)
                        sessionStore.saveCustomization(customization)
                    },
                    onBack = { showProfile = false }
                )
            }

            AnimatedVisibility(
                visible = showAbout,
                enter = fadeIn() + slideInVertically { it / 8 },
                exit = fadeOut() + slideOutVertically { it / 8 }
            ) {
                AboutScreen(
                    accentColor = activePalette.accent,
                    updateStatusText = updateStatusText,
                    onBack = { showAbout = false },
                    onCheckUpdates = {
                        updateStatusText = "Checking for updates…"
                        appScope.launch {
                            val result = AppUpdateChecker.checkForUpdate(AppVersion.VERSION_CODE)
                            availableUpdate = result
                            if (result != null) {
                                updateStatusText = "Update available: v${result.latestVersionName}"
                                UpdateNotificationManager.postIfNew(context, result)
                                if (InputSanitizer.isAllowedUpdateDownloadUrl(result.downloadUrl)) {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(result.downloadUrl)))
                                    }
                                }
                            } else {
                                updateStatusText = "You're up to date (v${AppVersion.NAME})"
                            }
                        }
                    }
                )
            }

            ThemeSpreadTransitionOverlay(
                isLightMode = customization.isLightMode,
                transitionNonce = themeSpreadNonce
            )

            val dialogRadioColors = RadioButtonDefaults.colors(
                selectedColor = activePalette.accent,
                unselectedColor = LiquidColors.TextSecondary
            )
            val dialogSwitchColors = SwitchDefaults.colors(
                checkedThumbColor = LiquidColors.contentOnAccent(activePalette.accent),
                checkedTrackColor = activePalette.accent,
                uncheckedThumbColor = LiquidColors.TextSecondary,
                uncheckedTrackColor = Color(0xFF282834)
            )
            val dialogTextFieldColors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = LiquidColors.TextPrimary,
                unfocusedTextColor = LiquidColors.TextPrimary,
                focusedBorderColor = activePalette.accent,
                unfocusedBorderColor = Color(0x38FFFFFF),
                focusedLabelColor = activePalette.accent,
                unfocusedLabelColor = LiquidColors.TextSecondary,
                cursorColor = activePalette.accent
            )

            if (showQuickToolsSheet) {
                val isLightSheet = LiquidColors.isLightMode
                val sheetCardFill = if (isLightSheet) LiquidColors.SurfaceElevated else Color(0xFF15181F)
                val sheetCardBorder = if (isLightSheet) LiquidColors.GlassBorder.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.06f)
                val segTrackFill = if (isLightSheet) Color.Black.copy(alpha = 0.05f) else Color.White.copy(alpha = 0.06f)
                val dividerTint = LiquidColors.GlassBorder.copy(alpha = 0.22f)

                ModalBottomSheet(
                    onDismissRequest = { showQuickToolsSheet = false },
                    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                    containerColor = LiquidColors.Background
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 4.dp)) {
                            Text(
                                text = "Appearance & Studio",
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                color = LiquidColors.TextPrimary
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "Switch between Pure Player, Audiophile, or Full Studio anytime.",
                                style = MaterialTheme.typography.bodySmall,
                                color = LiquidColors.TextSecondary
                            )
                        }

                        // Grouped Card 1: Mode, Navigation & Quick Toggles
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(24.dp))
                                .background(sheetCardFill)
                                .border(0.75.dp, sheetCardBorder, RoundedCornerShape(24.dp))
                                .padding(vertical = 10.dp)
                        ) {
                            Text(
                                text = "Experience Mode",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = LiquidColors.TextSecondary,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 4.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(segTrackFill)
                                    .padding(3.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                ExperienceMode.entries.forEach { modeOpt ->
                                    val selected = customization.experienceMode == modeOpt
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(11.dp))
                                            .background(if (selected) activePalette.accent else Color.Transparent)
                                            .clickable { applyExperienceMode(modeOpt) }
                                            .padding(vertical = 9.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = modeOpt.shortLabel,
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                            ),
                                            color = if (selected) LiquidColors.contentOnAccent(activePalette.accent) else LiquidColors.TextPrimary
                                        )
                                    }
                                }
                            }

                            Spacer(Modifier.height(6.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                                    .height(0.5.dp)
                                    .background(dividerTint)
                            )
                            Spacer(Modifier.height(6.dp))

                            Text(
                                text = "Liquid Glass Navigation",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = LiquidColors.TextSecondary,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 4.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(segTrackFill)
                                    .padding(3.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                LiquidNavStyle.entries.forEach { styleOpt ->
                                    val selected = customization.bottomNavConfig.navStyle == styleOpt
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(11.dp))
                                            .background(if (selected) activePalette.accent else Color.Transparent)
                                            .clickable {
                                                customization = customization.copy(
                                                    bottomNavConfig = customization.bottomNavConfig.copy(navStyle = styleOpt)
                                                )
                                                sessionStore.saveCustomization(customization)
                                            }
                                            .padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = styleOpt.shortLabel,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                            ),
                                            color = if (selected) LiquidColors.contentOnAccent(activePalette.accent) else LiquidColors.TextPrimary,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }

                            Spacer(Modifier.height(6.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                                    .height(0.5.dp)
                                    .background(dividerTint)
                            )

                            // Theme Mode Row
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 60.dp)
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(if (customization.isLightMode) Color(0xFFF59E0B) else Color(0xFF4F46E5)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (customization.isLightMode) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(Modifier.width(16.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (customization.isLightMode) "Light Mode" else "Dark Mode",
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 15.5.sp
                                        ),
                                        color = LiquidColors.TextPrimary
                                    )
                                    Text(
                                        text = "Switch between light and dark canvas",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = LiquidColors.TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                LiquidEclipseThemeToggle(
                                    isDarkMode = !customization.isLightMode,
                                    onToggle = { dark ->
                                        val nextLight = !dark
                                        if (customization.isLightMode != nextLight) {
                                            customization = customization.copy(isLightMode = nextLight)
                                            sessionStore.saveCustomization(customization)
                                            themeSpreadNonce++
                                        }
                                    },
                                    width = 76.dp,
                                    height = 42.dp
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 68.dp, end = 16.dp)
                                    .height(0.5.dp)
                                    .background(dividerTint)
                            )

                            // Seasonal Effects Row
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 60.dp)
                                    .clickable {
                                        val nextOn = !customization.seasonalEffectsEnabled
                                        customization = customization.copy(seasonalEffectsEnabled = nextOn)
                                        sessionStore.saveCustomization(customization)
                                    }
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF14B8A6)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = MusicGalleryIcons.AudioEngine,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(Modifier.width(16.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Atmosphere Effects",
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 15.5.sp
                                        ),
                                        color = LiquidColors.TextPrimary
                                    )
                                    Text(
                                        text = if (customization.seasonalEffectsEnabled) "Subtle seasonal motion active" else "Off for a still canvas",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = LiquidColors.TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Switch(
                                    checked = customization.seasonalEffectsEnabled,
                                    onCheckedChange = { nextOn ->
                                        customization = customization.copy(seasonalEffectsEnabled = nextOn)
                                        sessionStore.saveCustomization(customization)
                                    },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = activePalette.accent
                                    )
                                )
                            }
                        }

                        // Grouped Card 2: Unified Studio & Personalization rows matching Settings hub
                        val quickTools = listOf(
                            Triple(Icons.Rounded.Tune, Color(0xFFF59E0B), "Customize Appearance" to "Accent colors, card corners, cover style & home sections") to {
                                showQuickToolsSheet = false
                                showCustomizeDialog = true
                            },
                            Triple(
                                when (activeSeason) {
                                    ActiveSeason.WINTER, ActiveSeason.CHRISTMAS -> Icons.Rounded.AcUnit
                                    ActiveSeason.SUMMER -> Icons.Rounded.WbSunny
                                    else -> MusicGalleryIcons.StudioTune
                                },
                                Color(0xFF06B6D4),
                                "Profile & Atmosphere" to "Greeting name, region & minimal seasonal ambience"
                            ) to {
                                showQuickToolsSheet = false
                                showSeasonDialog = true
                            },
                            Triple(Icons.Rounded.Palette, Color(0xFF8B5CF6), "Designer Playground" to "Liquid Glass lab, typography & living atmosphere") to {
                                showQuickToolsSheet = false
                                showDesignLab = true
                            },
                            Triple(Icons.Rounded.SpatialAudio, Color(0xFFEF4444), "Liquid Studio Hub" to "4-Stem remix, Auracast, Spatial Audio & LAN sync") to {
                                showQuickToolsSheet = false
                                showStudioHub = true
                            }
                        )

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(24.dp))
                                .background(sheetCardFill)
                                .border(0.75.dp, sheetCardBorder, RoundedCornerShape(24.dp))
                                .padding(vertical = 6.dp)
                        ) {
                            quickTools.forEachIndexed { idx, (meta, action) ->
                                val (icon, badgeColor, textPair) = meta
                                val (title, subtitle) = textPair
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 60.dp)
                                        .clickable(onClick = action)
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
                                            contentDescription = title,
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
                                if (idx < quickTools.lastIndex) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 68.dp, end = 16.dp)
                                            .height(0.5.dp)
                                            .background(dividerTint)
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                }
            }

            if (showOnboardingDialog) {
                var draftName by remember { mutableStateOf(userName) }
                var draftRegion by remember { mutableStateOf(userRegion) }
                AlertDialog(
                    onDismissRequest = {},
                    containerColor = LiquidColors.DialogSurface,
                    titleContentColor = LiquidColors.TextPrimary,
                    textContentColor = LiquidColors.TextSecondary,
                    title = {
                        Text(
                            "Welcome to Music Gallery",
                            color = LiquidColors.TextPrimary,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    },
                    text = {
                        Column(
                            modifier = Modifier.verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                "Personalize your greetings and seasonal weather. You can change this anytime.",
                                style = MaterialTheme.typography.bodySmall,
                                color = LiquidColors.TextSecondary
                            )
                            OutlinedTextField(
                                value = draftName,
                                onValueChange = { draftName = it },
                                singleLine = true,
                                label = { Text("Your name") },
                                placeholder = { Text("e.g. Pratyush", color = LiquidColors.TextMuted) },
                                colors = dialogTextFieldColors,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                "Region",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = LiquidColors.TextPrimary
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                UserRegion.entries.forEach { regionOption ->
                                    val selected = draftRegion == regionOption
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(if (selected) activePalette.accent.copy(alpha = 0.18f) else LiquidColors.SurfaceElevated)
                                            .border(
                                                1.dp,
                                                if (selected) activePalette.accent else Color(0x287394AC),
                                                RoundedCornerShape(14.dp)
                                            )
                                            .clickable { draftRegion = regionOption }
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = regionOption.label,
                                            color = LiquidColors.TextPrimary,
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = regionOption.subtitle,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = LiquidColors.TextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            Text(
                                "How do you listen?",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = LiquidColors.TextPrimary
                            )
                            ExperienceMode.entries.forEach { modeOpt ->
                                val selected = customization.experienceMode == modeOpt
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(if (selected) activePalette.accent.copy(alpha = 0.14f) else LiquidColors.SurfaceElevated)
                                        .border(
                                            1.dp,
                                            if (selected) activePalette.accent else Color(0x227394AC),
                                            RoundedCornerShape(14.dp)
                                        )
                                        .clickable { applyExperienceMode(modeOpt) }
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = selected,
                                        onClick = { applyExperienceMode(modeOpt) },
                                        colors = dialogRadioColors
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = modeOpt.label,
                                            color = LiquidColors.TextPrimary,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = modeOpt.subtitle,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = LiquidColors.TextSecondary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            Text(
                                "Theme Mode",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = LiquidColors.TextPrimary
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(false to "Dark", true to "Light").forEach { (lightOpt, label) ->
                                    val selected = customization.isLightMode == lightOpt
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(if (selected) activePalette.accent.copy(alpha = 0.18f) else LiquidColors.SurfaceElevated)
                                            .border(
                                                1.dp,
                                                if (selected) activePalette.accent else Color(0x287394AC),
                                                RoundedCornerShape(14.dp)
                                            )
                                            .clickable {
                                                if (customization.isLightMode != lightOpt) {
                                                    customization = customization.copy(isLightMode = lightOpt)
                                                    sessionStore.saveCustomization(customization)
                                                    themeSpreadNonce++
                                                }
                                            }
                                            .padding(horizontal = 10.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            imageVector = if (lightOpt) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                            contentDescription = label,
                                            tint = if (selected) LiquidColors.readableAccent(activePalette.accent) else LiquidColors.TextSecondary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = LiquidColors.TextPrimary
                                        )
                                    }
                                }
                            }
                            Text(
                                "What do you mostly listen to?",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = LiquidColors.TextPrimary
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ListeningFocus.entries.forEach { focusOpt ->
                                    val sel = listeningFocus == focusOpt
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (sel) activePalette.accent else LiquidColors.SurfaceElevated)
                                            .clickable {
                                                listeningFocus = focusOpt
                                                sessionStore.saveListeningFocus(focusOpt)
                                            }
                                            .padding(vertical = 9.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = focusOpt.shortLabel,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = if (sel) LiquidColors.contentOnAccent(activePalette.accent) else LiquidColors.TextPrimary,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                            Text(
                                "Accent Color",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = LiquidColors.TextPrimary
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                listOf(
                                    AccentPreset.ELECTRIC_COBALT,
                                    AccentPreset.TURQUOISE_SEA,
                                    AccentPreset.FLUSH_ORANGE,
                                    AccentPreset.SLATE_MIST,
                                    AccentPreset.CRIMSON_ROSE,
                                    AccentPreset.DYNAMIC
                                ).forEach { preset ->
                                    val isSel = customization.accentPreset == preset
                                    val swatchColor = preset.color ?: activePalette.accent
                                    Box(
                                        modifier = Modifier
                                            .size(if (isSel) 30.dp else 24.dp)
                                            .clip(CircleShape)
                                            .background(swatchColor)
                                            .border(
                                                width = if (isSel) 2.5.dp else 1.dp,
                                                color = if (isSel) LiquidColors.TextPrimary else Color(0x44FFFFFF),
                                                shape = CircleShape
                                            )
                                            .clickable {
                                                customization = customization.copy(accentPreset = preset)
                                                sessionStore.saveCustomization(customization)
                                            }
                                    )
                                }
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                userName = draftName.trim()
                                userRegion = draftRegion
                                sessionStore.saveUserProfile(userName, userRegion)
                                showOnboardingDialog = false
                            }
                        ) {
                            Text("Continue", color = activePalette.accent, fontWeight = FontWeight.Bold)
                        }
                    }
                )
            }

            activeSessionSummary?.let { summary ->
                val currentHourNow = remember { java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY) }
                SessionSummarySheet(
                    snapshot = summary,
                    weeklyMinutes = maxOf(weeklyStats.minutesPlayed, summary.minutesListened.toLong()),
                    weeklyGoalMinutes = weeklyGoalMinutes,
                    streaks = streaksAndBadges,
                    dailyReminderHour = dailyReminderHour,
                    currentHour = currentHourNow,
                    accentColor = activePalette.accent,
                    onToggleDailyReminder = { enabled ->
                        val nextHour = if (enabled) currentHourNow else null
                        dailyReminderHour = nextHour
                        sessionStore.saveDailyReminderHour(nextHour)
                        sessionStore.setSmartRemindersEnabled(enabled)
                        if (enabled) {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                !MusicGalleryNotificationCenter.hasNotificationPermission(context)
                            ) {
                                smartNotifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                            ListeningNotificationScheduler.scheduleNext(context, nextHour)
                        } else {
                            ListeningNotificationScheduler.cancel(context)
                        }
                        Toast.makeText(
                            context,
                            if (enabled) "Daily listening cue saved for this hour" else "Daily listening cue turned off",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    onContinueListening = {
                        if (listeningFocus == ListeningFocus.DISCOVER_OPEN_MUSIC || tracks.isEmpty()) {
                            destination = AppDestination.DISCOVER
                        } else {
                            libraryViewModel.surpriseMeRadio { radioQueue ->
                                playList(radioQueue, 0)
                            }
                        }
                    },
                    onDismiss = { activeSessionSummary = null }
                )
            }

            inspectedTrack?.let { target ->
                ModalBottomSheet(
                    onDismissRequest = { inspectedTrack = null },
                    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                    containerColor = LiquidColors.DialogSurface
                ) {
                    TrackInfoAndEditorSheet(
                        track = target,
                        accentColor = activePalette.accent,
                        onSaveMetadata = { title, artist, album, year ->
                            libraryViewModel.updateTrackMetadata(target.id, title, artist, album, year)
                        },
                        onDismiss = { inspectedTrack = null }
                    )
                }
            }

            if (showCustomizeDialog) {
                AlertDialog(
                    onDismissRequest = { showCustomizeDialog = false },
                    containerColor = LiquidColors.DialogSurface,
                    titleContentColor = LiquidColors.TextPrimary,
                    textContentColor = LiquidColors.TextSecondary,
                    title = {
                        Text(
                            "Customize Music Gallery",
                            color = LiquidColors.TextPrimary,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    },
                    text = {
                        Column(
                            modifier = Modifier.verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Appearance & Effects", color = LiquidColors.TextPrimary, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column {
                                    Text(
                                        if (customization.isLightMode) "White Mode" else "Dark Mode",
                                        color = LiquidColors.TextPrimary,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    Text(
                                        "Tap or slide to switch theme",
                                        color = LiquidColors.TextSecondary,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                                LiquidEclipseThemeToggle(
                                    isDarkMode = !customization.isLightMode,
                                    onToggle = { dark ->
                                        val nextLight = !dark
                                        if (customization.isLightMode != nextLight) {
                                            customization = customization.copy(isLightMode = nextLight)
                                            sessionStore.saveCustomization(customization)
                                            themeSpreadNonce++
                                        }
                                    }
                                )
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Seasonal Effects", color = LiquidColors.TextPrimary)
                                Switch(
                                    checked = customization.seasonalEffectsEnabled,
                                    onCheckedChange = { enabled ->
                                        customization = customization.copy(seasonalEffectsEnabled = enabled)
                                        sessionStore.saveCustomization(customization)
                                        seasonPref = if (enabled) SeasonPreference.AUTO else SeasonPreference.OFF
                                        sessionStore.saveSeasonPreference(seasonPref.name)
                                    },
                                    colors = dialogSwitchColors
                                )
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Living Atmosphere", color = LiquidColors.TextPrimary)
                                Switch(
                                    checked = livingAtmosphereConfig.enabled,
                                    onCheckedChange = {
                                        livingAtmosphereConfig = livingAtmosphereConfig.copy(enabled = it)
                                    },
                                    colors = dialogSwitchColors
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text("Accent Color", color = LiquidColors.TextPrimary, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                            AccentPreset.entries.forEach { preset ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().clickable {
                                        customization = customization.copy(accentPreset = preset)
                                        sessionStore.saveCustomization(customization)
                                    },
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = customization.accentPreset == preset,
                                        onClick = {
                                            customization = customization.copy(accentPreset = preset)
                                            sessionStore.saveCustomization(customization)
                                        },
                                        colors = dialogRadioColors
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clip(CircleShape)
                                            .background(preset.color ?: activePalette.accent)
                                            .border(1.dp, Color(0x44FFFFFF), CircleShape)
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text(preset.label, color = LiquidColors.TextPrimary)
                                }
                            }

                            Text("Card Corners", color = LiquidColors.TextPrimary, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                            CornerStyle.entries.forEach { style ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().clickable {
                                        customization = customization.copy(cornerStyle = style)
                                        sessionStore.saveCustomization(customization)
                                    },
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = customization.cornerStyle == style,
                                        onClick = {
                                            customization = customization.copy(cornerStyle = style)
                                            sessionStore.saveCustomization(customization)
                                        },
                                        colors = dialogRadioColors
                                    )
                                    Text(style.label, color = LiquidColors.TextPrimary)
                                }
                            }

                            Text("Now Playing Artwork", color = LiquidColors.TextPrimary, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                            PlayerCoverStyle.entries.forEach { cover ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().clickable {
                                        customization = customization.copy(playerCoverStyle = cover)
                                        sessionStore.saveCustomization(customization)
                                    },
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = customization.playerCoverStyle == cover,
                                        onClick = {
                                            customization = customization.copy(playerCoverStyle = cover)
                                            sessionStore.saveCustomization(customization)
                                        },
                                        colors = dialogRadioColors
                                    )
                                    Text(cover.label, color = LiquidColors.TextPrimary)
                                }
                            }

                            Text("Scrubber Style", color = LiquidColors.TextPrimary, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                            ScrubberStyle.entries.forEach { scrub ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().clickable {
                                        customization = customization.copy(scrubberStyle = scrub)
                                        sessionStore.saveCustomization(customization)
                                    },
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = customization.scrubberStyle == scrub,
                                        onClick = {
                                            customization = customization.copy(scrubberStyle = scrub)
                                            sessionStore.saveCustomization(customization)
                                        },
                                        colors = dialogRadioColors
                                    )
                                    Text(scrub.label, color = LiquidColors.TextPrimary)
                                }
                            }

                            Text("Home Sections", color = LiquidColors.TextPrimary, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Smart Mixes", color = LiquidColors.TextPrimary)
                                Switch(
                                    checked = customization.showSmartMixes,
                                    onCheckedChange = {
                                        customization = customization.copy(showSmartMixes = it)
                                        sessionStore.saveCustomization(customization)
                                    },
                                    colors = dialogSwitchColors
                                )
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Quick Picks", color = LiquidColors.TextPrimary)
                                Switch(
                                    checked = customization.showQuickPicks,
                                    onCheckedChange = {
                                        customization = customization.copy(showQuickPicks = it)
                                        sessionStore.saveCustomization(customization)
                                    },
                                    colors = dialogSwitchColors
                                )
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Albums Rail", color = LiquidColors.TextPrimary)
                                Switch(
                                    checked = customization.showAlbumsRail,
                                    onCheckedChange = {
                                        customization = customization.copy(showAlbumsRail = it)
                                        sessionStore.saveCustomization(customization)
                                    },
                                    colors = dialogSwitchColors
                                )
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Recently Added", color = LiquidColors.TextPrimary)
                                Switch(
                                    checked = customization.showRecentlyAdded,
                                    onCheckedChange = {
                                        customization = customization.copy(showRecentlyAdded = it)
                                        sessionStore.saveCustomization(customization)
                                    },
                                    colors = dialogSwitchColors
                                )
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { showCustomizeDialog = false }) {
                            Text("Done", color = activePalette.accent, fontWeight = FontWeight.Bold)
                        }
                    }
                )
            }

            if (showWantedTracksDialog) {
        AlertDialog(
            onDismissRequest = { showWantedTracksDialog = false },
            title = { Text("Ghost & Wanted Tracks (${ghostTracks.size})") },
            text = {
                if (ghostTracks.isEmpty()) {
                    Text("All imported tracks are matched and playable.")
                } else {
                    androidx.compose.foundation.lazy.LazyColumn(
                        modifier = Modifier.heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(ghostTracks.take(100), key = { it.id }) { row ->
                            Column {
                                Text(
                                    text = row.title,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = listOfNotNull(
                                        row.artist.takeIf { it.isNotBlank() },
                                        row.album?.takeIf { it.isNotBlank() },
                                        "Waiting for audio"
                                    ).joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LiquidColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (ghostTracks.isNotEmpty()) {
                        TextButton(
                            onClick = {
                                libraryViewModel.rescanGhostsNow { fulfilled ->
                                    val msg = if (fulfilled > 0) {
                                        "Matched $fulfilled ghost track${if (fulfilled == 1) "" else "s"} from your library"
                                    } else {
                                        "No new local matches found yet"
                                    }
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                }
                            }
                        ) { Text("Re-match") }
                    }
                    TextButton(onClick = { showWantedTracksDialog = false }) { Text("Close") }
                }
            },
            dismissButton = {
                if (ghostTracks.isNotEmpty()) {
                    TextButton(
                        onClick = {
                            libraryViewModel.clearGhostTracks()
                            showWantedTracksDialog = false
                        }
                    ) { Text("Clear Ghosts") }
                }
            }
        )
    }

    if (showSeasonDialog) {
                var editName by remember(showSeasonDialog) { mutableStateOf(userName) }
                AlertDialog(
                    onDismissRequest = { showSeasonDialog = false },
                    containerColor = LiquidColors.DialogSurface,
                    titleContentColor = LiquidColors.TextPrimary,
                    textContentColor = LiquidColors.TextSecondary,
                    title = {
                        Text(
                            "Profile & Seasonal Atmosphere",
                            color = LiquidColors.TextPrimary,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    },
                    text = {
                        Column(
                            modifier = Modifier.verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedTextField(
                                value = editName,
                                onValueChange = { editName = it },
                                singleLine = true,
                                label = { Text("Your name") },
                                colors = dialogTextFieldColors,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(4.dp))
                            Text("Region", color = LiquidColors.TextPrimary, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                            UserRegion.entries.forEach { regionOption ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            userRegion = regionOption
                                            sessionStore.saveUserProfile(editName, regionOption)
                                        },
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = userRegion == regionOption,
                                        onClick = {
                                            userRegion = regionOption
                                            sessionStore.saveUserProfile(editName, regionOption)
                                        },
                                        colors = dialogRadioColors
                                    )
                                    Text(regionOption.label, color = LiquidColors.TextPrimary)
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Seasonal Effects", color = LiquidColors.TextPrimary, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                                Switch(
                                    checked = customization.seasonalEffectsEnabled,
                                    onCheckedChange = {
                                        customization = customization.copy(seasonalEffectsEnabled = it)
                                        sessionStore.saveCustomization(customization)
                                    },
                                    colors = dialogSwitchColors
                                )
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("Live Weather Sync", color = LiquidColors.TextPrimary, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                                    weatherStatusText?.let { status ->
                                        Text(status, color = LiquidColors.TextSecondary, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                Switch(
                                    checked = liveWeatherEnabled,
                                    onCheckedChange = { enabled ->
                                        liveWeatherEnabled = enabled
                                        sessionStore.saveLiveWeatherEnabled(enabled)
                                    },
                                    colors = dialogSwitchColors
                                )
                            }
                            if (liveWeatherEnabled) {
                                Text(
                                    text = if (hasLocationPermission) {
                                        "Location: Accurate device location"
                                    } else {
                                        "Location: Automatic via IP address"
                                    },
                                    color = LiquidColors.TextSecondary,
                                    style = MaterialTheme.typography.bodySmall
                                )
                                if (!hasLocationPermission) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(activePalette.accent.copy(alpha = 0.16f))
                                            .border(1.dp, activePalette.accent.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                                            .clickable {
                                                locationPermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                                            }
                                            .padding(horizontal = 12.dp, vertical = 7.dp)
                                    ) {
                                        Text(
                                            text = "Allow Accurate Location",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = activePalette.accent
                                        )
                                    }
                                }
                            }
                            val detectedSeasonName = resolveActiveSeason(
                                preference = SeasonPreference.AUTO,
                                region = userRegion,
                                liveWeatherSeason = if (liveWeatherEnabled) liveWeatherSeason else null
                            ).badge.ifBlank { "Auto" }
                            Text(
                                text = if (customization.seasonalEffectsEnabled && seasonPref != SeasonPreference.OFF) {
                                    "Active Atmosphere: $detectedSeasonName (automatic for today)"
                                } else {
                                    "Atmosphere: Off (automatic $detectedSeasonName when enabled)"
                                },
                                color = LiquidColors.TextSecondary,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                userName = editName.trim()
                                sessionStore.saveUserProfile(userName, userRegion)
                                showSeasonDialog = false
                            }
                        ) {
                            Text("Done", color = activePalette.accent, fontWeight = FontWeight.Bold)
                        }
                    }
                )
            }

            trackForArtworkDialog?.let { artworkTargetTrack ->
                QuickArtworkPickerDialog(
                    target = QuickArtworkTarget.TrackTarget(artworkTargetTrack),
                    accentColor = activePalette.accent,
                    onDismiss = { trackForArtworkDialog = null }
                )
            }

            trackForPlaylistDialog?.let { targetTrack ->
                AlertDialog(
                    onDismissRequest = { trackForPlaylistDialog = null },
                    containerColor = LiquidColors.DialogSurface,
                    titleContentColor = LiquidColors.TextPrimary,
                    textContentColor = LiquidColors.TextSecondary,
                    title = {
                        Text(
                            "Add to Playlist",
                            color = LiquidColors.TextPrimary,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    },
                    text = {
                        if (playlists.isEmpty()) {
                            Text("Create a playlist in Library > Playlists first.", color = LiquidColors.TextSecondary)
                        } else {
                            Column {
                                playlists.forEach { playlist ->
                                    TextButton(
                                        onClick = {
                                            libraryViewModel.addTrackToPlaylist(playlist.id, targetTrack.id)
                                            trackForPlaylistDialog = null
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(playlist.name, color = LiquidColors.TextPrimary, modifier = Modifier.fillMaxWidth())
                                    }
                                }
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { trackForPlaylistDialog = null }) {
                            Text("Close", color = activePalette.accent, fontWeight = FontWeight.Bold)
                        }
                    }
                )
            }

            LaunchedEffect(showOpeningAnimation) {
                if (showOpeningAnimation) {
                    kotlinx.coroutines.delay(1_800L)
                    showOpeningAnimation = false
                }
            }
            if (showOpeningAnimation) {
                OpeningLaunchOverlay(
                    reducedMotion = rememberReducedMotion(),
                    onFinished = { showOpeningAnimation = false }
                )
            }
        }
    
        }
    }
}


/**
 * Isolated composable that collects live audio amplitude inside its own narrow scope so
 * audio-reactive shader updates NEVER trigger full-tree recompositions in [MusicGalleryApp].
 */
@Composable
private fun LiveAudioAuraHost(
    palette: com.prathyushin.musicgallery.ui.components.ArtworkPalette,
    preset: com.prathyushin.musicgallery.data.GlassShaderPreset,
    isPlaying: Boolean
) {
    val rawEnergy by com.prathyushin.musicgallery.playback.PlaybackTelemetryBus.livePeakAmplitude.collectAsState()
    val effectiveEnergy = if (isPlaying) rawEnergy else 0f
    LiquidAuraBackground(
        palette = palette,
        preset = preset,
        audioEnergy = effectiveEnergy
    )
}
