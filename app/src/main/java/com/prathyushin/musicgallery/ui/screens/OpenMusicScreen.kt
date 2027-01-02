package com.prathyushin.musicgallery.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.collectAsState
import com.prathyushin.musicgallery.data.OfflineDownloadManager
import com.prathyushin.musicgallery.data.OfflineDownloadStatus
import com.prathyushin.musicgallery.data.OpenAlbumAssembler
import com.prathyushin.musicgallery.data.OpenAlbumRelease
import com.prathyushin.musicgallery.data.OriginalTrackVerifier
import com.prathyushin.musicgallery.data.StreamingQualityFilter
import com.prathyushin.musicgallery.data.TrackOriginalityTier
import com.prathyushin.musicgallery.data.VerifiedTrackCluster
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.prathyushin.musicgallery.data.AudiusCatalogClient
import com.prathyushin.musicgallery.data.FunkwhaleCatalogClient
import com.prathyushin.musicgallery.data.SomaFmCatalogClient
import com.prathyushin.musicgallery.data.FreeMusicMegaAggregator
import com.prathyushin.musicgallery.data.CcMixterCatalogClient
import com.prathyushin.musicgallery.data.JamendoCatalogClient
import com.prathyushin.musicgallery.data.LegalCatalogTrack
import com.prathyushin.musicgallery.data.LibriVoxCatalogClient
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import com.prathyushin.musicgallery.data.LicensingReportStore
import com.prathyushin.musicgallery.data.OnlineFeedFreshnessEngine
import com.prathyushin.musicgallery.data.MusopenCommonsClient
import com.prathyushin.musicgallery.data.OpenMusicCatalog
import com.prathyushin.musicgallery.data.OpenMusicCategory
import com.prathyushin.musicgallery.data.AudiophileCollection
import com.prathyushin.musicgallery.data.AudiophileLosslessCatalog
import android.widget.Toast
import com.prathyushin.musicgallery.data.ChartResolutionOutcome
import com.prathyushin.musicgallery.data.OpenMusicItem
import com.prathyushin.musicgallery.data.PublicChartEntry
import com.prathyushin.musicgallery.data.PublicChartRegion
import com.prathyushin.musicgallery.data.DynamicExploreEngine
import com.prathyushin.musicgallery.data.PublicPlaylistCatalogClient
import com.prathyushin.musicgallery.data.PublicPlaylistSummary
import com.prathyushin.musicgallery.data.SearchSection
import com.prathyushin.musicgallery.data.SmartSearchResult
import com.prathyushin.musicgallery.data.SmartSearchSuggestionEngine
import com.prathyushin.musicgallery.ui.components.SmartSearchDropdown
import com.prathyushin.musicgallery.data.EnrichedChartEntry
import com.prathyushin.musicgallery.data.PublicMusicChartsClient
import com.prathyushin.musicgallery.recommendation.ondevice.RecoDao
import com.prathyushin.musicgallery.recommendation.ondevice.RecommendationEngine
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Shield
import com.prathyushin.musicgallery.data.YoutubeCatalogFetchResult
import com.prathyushin.musicgallery.data.YoutubeOfficialCatalogClient
import com.prathyushin.musicgallery.data.YoutubeSandboxBridge
import com.prathyushin.musicgallery.data.OpenverseAudioClient
import com.prathyushin.musicgallery.data.PodcastIndexClient
import com.prathyushin.musicgallery.data.RadioMusicCatalogClient
import com.prathyushin.musicgallery.data.NetworkAudioStore
import com.prathyushin.musicgallery.data.ServerProtocol
import com.prathyushin.musicgallery.data.LegalCatalogCredStore
import com.prathyushin.musicgallery.data.plugins.PluginStore
import com.prathyushin.musicgallery.data.sources.MusicSourceRegistry
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.webshield.JioSaavnDomBridge
import com.prathyushin.musicgallery.webshield.YtMusicRichCatalogEngine
import com.prathyushin.musicgallery.webshield.YtMusicRichSearchResult
import com.prathyushin.musicgallery.webshield.JioSaavnPlaylist
import com.prathyushin.musicgallery.webshield.JioSaavnTrack
import com.prathyushin.musicgallery.ui.LiquidColors
import com.prathyushin.musicgallery.ui.components.CalmSurfaceCard
import com.prathyushin.musicgallery.ui.motion.MotionCraft
import com.prathyushin.musicgallery.ui.motion.elasticOverscroll
import com.prathyushin.musicgallery.ui.motion.tactilePress
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.material.icons.rounded.Add
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val TurquoiseSea = Color(0xFF64DBE8)
private val ElectricCobalt = Color(0xFF3781FC)

private enum class OpenCatalogProvider(val label: String) {
    SONGS("All Songs"),
    YT_CLIENT("YT Client"),
    JIO_SAAVN("JioSaavn"),
    HI_RES_FLAC("Hi-Res FLAC"),
    SELF_HOSTED("My Server"),
    SOUNDCLOUD("SoundCloud"),
    PLUGINS("Plugins"),
    JAMENDO("Jamendo"),
    SOMAFM("SomaFM Hi-Fi"),
    FUNKWHALE("Funkwhale"),
    LIVE_RADIO("Live Radio"),
    ARCHIVE("Archive & Live"),
    CCMIXTER("ccMixter"),
    MUSOPEN("Classical"),
    LIBRIVOX("Audiobooks"),
    OPENVERSE("Sounds & SFX"),
    PODCASTS("Podcasts")
}

enum class OpenMusicQuickFilter(
    val label: String,
    val songQuery: String,
    val radioQuery: String
) {
    TRENDING("Trending", "", ""),
    MALAYALAM("Malayalam", "malayalam", "malayalam"),
    HINDI("Hindi", "hindi", "hindi"),
    TAMIL("Tamil", "tamil", "tamil"),
    TELUGU("Telugu", "telugu", "telugu"),
    KANNADA("Kannada", "kannada", "kannada"),
    PUNJABI("Punjabi", "punjabi", "punjabi"),
    ENGLISH("English", "english pop", "english"),
    HIP_HOP("Hip Hop", "hip hop", "hip hop"),
    JAZZ("Jazz", "jazz", "jazz"),
    POP("Pop", "pop vocal", "pop"),
    ROCK("Rock", "rock", "rock"),
    INDIE("Indie", "indie", "indie"),
    CLASSICAL("Classical", "classical", "classical"),
    LOFI("Lo-Fi", "lofi", "lofi")
}

private fun formatCatalogDuration(durationMs: Long): String {
    if (durationMs <= 0L) return ""
    val totalSec = durationMs / 1000L
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return "%d:%02d".format(mins, secs)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun OpenMusicScreen(
    accentColor: Color,
    currentTrackId: Long?,
    onPlayStreamTrack: (Track) -> Unit,
    onPlayStreamQueue: ((List<Track>, Int) -> Unit)? = null,
    onDownloadStreamTrack: (Track) -> Unit,
    onOpenStreamingHub: (Int) -> Unit = {},
    onOpenDownloads: () -> Unit = {},
    favoriteIds: Set<Long> = emptySet(),
    onToggleFavorite: ((Track) -> Unit)? = null,
    localTracks: List<Track> = emptyList(),
    recoDao: RecoDao? = null,
    recommendationEngine: RecommendationEngine? = null,
    externalYtClientController: YtClientController? = null,
    showYtClientCatalog: Boolean = true,
    externalJioSaavnController: JioSaavnController? = null,
    showJioSaavnCatalog: Boolean = true,
    onOpenYtSandboxTrack: ((Track) -> Unit)? = null,
    onOpenYtSandboxSearch: ((String) -> Unit)? = null,
    onLikeYtSandboxTrack: ((Track) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val reportStore = remember(context) { LicensingReportStore(context) }
    val freshnessEngine = remember(context) { OnlineFeedFreshnessEngine(context) }
    val scope = rememberCoroutineScope()
    val visibleProviders = remember(context, showYtClientCatalog, showJioSaavnCatalog) {
        val hasServer = runCatching { NetworkAudioStore(context).loadServerConfig().isConfigured }.getOrDefault(false)
        val hasSoundCloud = runCatching { LegalCatalogCredStore(context).getSoundCloudToken().isNotBlank() }.getOrDefault(false)
        val hasJamendo = runCatching { LegalCatalogCredStore(context).getJamendoClientId().isNotBlank() }.getOrDefault(false)
        val hasPlugins = runCatching {
            MusicSourceRegistry.allProviders().any { it.sourceId.startsWith("plugin:") }
        }.getOrDefault(false)
        OpenCatalogProvider.entries.filter { p ->
            when (p) {
                OpenCatalogProvider.YT_CLIENT -> showYtClientCatalog
                OpenCatalogProvider.JIO_SAAVN -> showJioSaavnCatalog
                OpenCatalogProvider.SELF_HOSTED -> hasServer
                OpenCatalogProvider.SOUNDCLOUD -> hasSoundCloud
                OpenCatalogProvider.JAMENDO -> hasJamendo
                OpenCatalogProvider.PLUGINS -> hasPlugins
                else -> true
            }
        }
    }
    var selectedProvider by remember { mutableStateOf(OpenCatalogProvider.SONGS) }
    var selectedQuickFilter by remember { mutableStateOf(OpenMusicQuickFilter.TRENDING) }
    var selectedSourceBadgeFilter by remember { mutableStateOf("All Sources") }
    val downloadTasks by OfflineDownloadManager.tasks.collectAsState()
    var featuredAlbums by remember { mutableStateOf<List<OpenAlbumRelease>>(emptyList()) }
    var selectedAlbumDialog by remember { mutableStateOf<OpenAlbumRelease?>(null) }
    val localJioController = if (externalJioSaavnController == null) rememberJioSaavnController() else null
    val jioSaavnController = externalJioSaavnController ?: localJioController ?: remember { JioSaavnController() }
    var selectedJioPlaylist by remember { mutableStateOf<JioSaavnPlaylist?>(null) }
    var selectedJioPlaylistTracks by remember { mutableStateOf<List<JioSaavnTrack>>(emptyList()) }
    var selectedJioPlaylistLoading by remember { mutableStateOf(false) }
    var publicPlaylists by remember { mutableStateOf<List<PublicPlaylistSummary>>(emptyList()) }
    var publicPlaylistsLoading by remember { mutableStateOf(false) }
    var selectedPublicPlaylist by remember { mutableStateOf<PublicPlaylistSummary?>(null) }
    var selectedPublicPlaylistTracks by remember { mutableStateOf<List<PublicChartEntry>>(emptyList()) }
    var selectedPublicPlaylistLoading by remember { mutableStateOf(false) }
    var resolvingPlaylistTrackRank by remember { mutableStateOf<Int?>(null) }
    var versionsClusterDialog by remember { mutableStateOf<VerifiedTrackCluster?>(null) }
    var selectedCategory by remember { mutableStateOf(OpenMusicCategory.MALAYALAM) }
    var selectedAudiophileCollection by remember { mutableStateOf(AudiophileCollection.ALL_HIRES) }
    var searchInput by remember { mutableStateOf("") }
    var activeQuery by remember { mutableStateOf("") }
    var items by remember { mutableStateOf<List<OpenMusicItem>>(emptyList()) }
    var directTracks by remember { mutableStateOf<List<LegalCatalogTrack>>(emptyList()) }
    var registryTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var setupCtaTab by remember { mutableStateOf<Int?>(null) }
    var hiddenKeys by remember { mutableStateOf(runCatching { reportStore.getHiddenIds() }.getOrDefault(emptySet())) }
    val listState = rememberLazyListState()
    var loading by remember { mutableStateOf(true) }
    var loadingMore by remember { mutableStateOf(false) }
    var currentPage by remember { mutableStateOf(1) }
    var rotationStep by remember { mutableStateOf(0) }
    var feedSessionId by remember { mutableStateOf(0) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var resolvingId by remember { mutableStateOf<String?>(null) }
    var downloadingId by remember { mutableStateOf<String?>(null) }
    var attributionTrack by remember { mutableStateOf<LegalCatalogTrack?>(null) }
    var regionalProfile by remember(context) {
        mutableStateOf(runCatching { DynamicExploreEngine.detectOnDeviceProfile(context) }.getOrElse { com.prathyushin.musicgallery.data.RegionalProfile("IN") })
    }
    var pinnedFilters by remember(context) {
        mutableStateOf(runCatching { DynamicExploreEngine.getPinnedFilters(context) }.getOrDefault(emptySet()))
    }
    var chartRegion by remember {
        mutableStateOf(runCatching { DynamicExploreEngine.defaultChartRegion(regionalProfile.countryCode) }.getOrElse { PublicChartRegion.INDIA })
    }
    var userPickedChartRegion by remember { mutableStateOf(false) }
    var forYourVibeEnabled by remember { mutableStateOf(true) }
    var chartEntries by remember { mutableStateOf<List<PublicChartEntry>>(emptyList()) }
    var chartVelocityBadges by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var chartsLoading by remember { mutableStateOf(false) }
    var resolvingChartRank by remember { mutableStateOf<Int?>(null) }

    val orderedFilters = remember(regionalProfile, localTracks.size, recoDao, pinnedFilters) {
        runCatching {
            DynamicExploreEngine.orderQuickFilters(
                profile = regionalProfile,
                localTracks = localTracks,
                recoDao = recoDao,
                pinned = pinnedFilters
            )
        }.getOrElse { listOf(OpenMusicQuickFilter.TRENDING, OpenMusicQuickFilter.MALAYALAM, OpenMusicQuickFilter.HINDI) }
    }
    val searchPlaceholder = remember(orderedFilters) {
        runCatching { DynamicExploreEngine.buildSearchPlaceholder(orderedFilters) }.getOrDefault("Search songs, artists…")
    }
    val orderedChartRegions = remember(regionalProfile.countryCode) {
        runCatching { DynamicExploreEngine.orderChartRegions(regionalProfile.countryCode) }.getOrDefault(listOf(PublicChartRegion.INDIA, PublicChartRegion.GLOBAL))
    }
    val enrichedChartEntries = remember(chartEntries, chartVelocityBadges, recommendationEngine, forYourVibeEnabled) {
        runCatching {
            DynamicExploreEngine.enrichAndPredictChart(
                entries = chartEntries,
                recommendationEngine = recommendationEngine,
                velocityBadges = chartVelocityBadges,
                prioritizePersonalFit = forYourVibeEnabled
            )
        }.getOrDefault(emptyList())
    }

    LaunchedEffect(Unit) {
        try {
            val resolved = DynamicExploreEngine.resolveCoarseRegionHintIfNeeded(context)
            if (resolved != regionalProfile) {
                regionalProfile = resolved
                if (!userPickedChartRegion) {
                    chartRegion = DynamicExploreEngine.defaultChartRegion(resolved.countryCode)
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            // Keep on-device regional profile safely
        }
    }

    // PublicChartsShelf is retired in favor of Unified Top Charts; skip unused chart fetch on Explore open.

    suspend fun fetchDirectPage(
        provider: OpenCatalogProvider,
        songQuery: String,
        radioQuery: String,
        pageIndex: Int
    ): Result<List<LegalCatalogTrack>> {
        val pageSize = 24
        val offset = ((pageIndex - 1) * pageSize).coerceAtLeast(0)
        return when (provider) {
            OpenCatalogProvider.SONGS -> {
                val primary = FreeMusicMegaAggregator.fetchUnifiedPage(
                    query = songQuery,
                    pageIndex = pageIndex,
                    limitPerSource = 12
                )
                val primaryList = primary.getOrNull().orEmpty()
                if (primaryList.isNotEmpty() || songQuery.isBlank()) {
                    primary
                } else {
                    RadioMusicCatalogClient.searchMusicStations(radioQuery, 20, offset)
                }
            }
            OpenCatalogProvider.HI_RES_FLAC ->
                AudiophileLosslessCatalog.fetchLosslessCatalog(
                    collection = selectedAudiophileCollection,
                    userQuery = songQuery,
                    limit = 16,
                    page = pageIndex
                )
            OpenCatalogProvider.LIVE_RADIO ->
                RadioMusicCatalogClient.searchMusicStations(radioQuery, pageSize, offset)
            OpenCatalogProvider.OPENVERSE ->
                OpenverseAudioClient.searchAudio(songQuery.ifBlank { "ambient lofi piano" }, 20)
                    .map { list -> list.map { it.toLegalCatalogTrack() } }
            OpenCatalogProvider.CCMIXTER -> CcMixterCatalogClient.searchTracks(songQuery, pageSize, offset)
            OpenCatalogProvider.MUSOPEN -> {
                val primary = MusopenCommonsClient.searchRecordings(songQuery.ifBlank { "Musopen" }, 20, offset)
                    .getOrNull().orEmpty()
                if (primary.isNotEmpty()) {
                    Result.success(primary)
                } else {
                    val classicalQ = if (songQuery.isBlank()) "classical" else "$songQuery classical"
                    val audiusFallback = AudiusCatalogClient.searchTracks(classicalQ, pageSize, offset)
                        .getOrNull().orEmpty()
                    if (audiusFallback.isNotEmpty()) {
                        Result.success(audiusFallback)
                    } else {
                        RadioMusicCatalogClient.searchMusicStations("classical", pageSize, offset)
                    }
                }
            }
            OpenCatalogProvider.LIBRIVOX -> LibriVoxCatalogClient.searchAudiobooks(songQuery, 15, offset)
            OpenCatalogProvider.JAMENDO -> {
                val hasKey = LegalCatalogCredStore(context).getJamendoClientId().isNotBlank()
                if (hasKey) {
                    JamendoCatalogClient.searchTracks(context, songQuery, pageSize, offset)
                } else {
                    FreeMusicMegaAggregator.fetchUnifiedPage(songQuery, pageIndex = pageIndex, limitPerSource = 12)
                }
            }
            OpenCatalogProvider.SOMAFM -> SomaFmCatalogClient.fetchChannels(songQuery, pageSize)
            OpenCatalogProvider.FUNKWHALE -> FunkwhaleCatalogClient.searchTracks(songQuery, pageSize, pageIndex)
            OpenCatalogProvider.PODCASTS -> PodcastIndexClient.searchPodcasts(context, songQuery)
            OpenCatalogProvider.YT_CLIENT,
            OpenCatalogProvider.JIO_SAAVN,
            OpenCatalogProvider.SELF_HOSTED,
            OpenCatalogProvider.SOUNDCLOUD,
            OpenCatalogProvider.PLUGINS,
            OpenCatalogProvider.ARCHIVE -> Result.success(emptyList())
        }
    }

    fun loadCatalog(
        cat: OpenMusicCategory,
        query: String,
        provider: OpenCatalogProvider = selectedProvider,
        quickFilter: OpenMusicQuickFilter = selectedQuickFilter
    ) {
        if (provider == OpenCatalogProvider.YT_CLIENT || provider == OpenCatalogProvider.JIO_SAAVN) {
            loading = false
            return
        }
        val session = feedSessionId + 1
        feedSessionId = session
        loading = true
        loadingMore = false
        currentPage = 1
        rotationStep = 0
        errorText = null
        setupCtaTab = null
        scope.launch {
            try {
            if (provider == OpenCatalogProvider.SELF_HOSTED ||
                provider == OpenCatalogProvider.SOUNDCLOUD ||
                provider == OpenCatalogProvider.PLUGINS
            ) {
                items = emptyList()
                directTracks = emptyList()
                val effectiveQ = query.ifBlank { quickFilter.songQuery }
                when (provider) {
                    OpenCatalogProvider.SELF_HOSTED -> {
                        val cfg = NetworkAudioStore(context).loadServerConfig()
                        if (!cfg.isConfigured) {
                            registryTracks = emptyList()
                            loading = false
                            setupCtaTab = 1
                            errorText = "Connect your Navidrome, OpenSubsonic, or Jellyfin server (LAN auto-discovery & Quick Connect supported) to stream your personal cloud library here."
                            return@launch
                        }
                        val sourceId = if (cfg.protocol == ServerProtocol.JELLYFIN) "jellyfin" else "opensubsonic"
                        val prov = MusicSourceRegistry.get(sourceId)
                        val res = if (effectiveQ.isBlank()) {
                            prov?.browse(context, "recent", 30)
                        } else {
                            prov?.search(context, effectiveQ, 30)
                        } ?: Result.failure(IllegalStateException("Server source unavailable"))
                        res.onSuccess { list ->
                            if (feedSessionId != session) return@onSuccess
                            registryTracks = list
                            loading = false
                            if (list.isEmpty()) {
                                errorText = "Connected to ${cfg.protocol.label}, but no tracks matched '$effectiveQ'. Try another search or check your server library."
                            }
                        }.onFailure { err ->
                            if (feedSessionId != session) return@onFailure
                            registryTracks = emptyList()
                            loading = false
                            setupCtaTab = 1
                            errorText = "Couldn't reach ${cfg.protocol.label} (${err.message ?: "offline"}). Check server settings."
                        }
                    }
                    OpenCatalogProvider.SOUNDCLOUD -> {
                        val token = LegalCatalogCredStore(context).getSoundCloudToken()
                        if (token.isBlank()) {
                            registryTracks = emptyList()
                            loading = false
                            setupCtaTab = 2
                            errorText = "Add your SoundCloud OAuth token in Sources → Keys to stream official SoundCloud HLS tracks."
                            return@launch
                        }
                        val prov = MusicSourceRegistry.get("soundcloud")
                        val res = prov?.search(context, effectiveQ.ifBlank { "electronic" }, 24)
                            ?: Result.failure(IllegalStateException("SoundCloud source unavailable"))
                        res.onSuccess { list ->
                            if (feedSessionId != session) return@onSuccess
                            registryTracks = list
                            loading = false
                            if (list.isEmpty()) {
                                errorText = "No SoundCloud HLS tracks matched '$effectiveQ'."
                            }
                        }.onFailure { err ->
                            if (feedSessionId != session) return@onFailure
                            registryTracks = emptyList()
                            loading = false
                            setupCtaTab = 2
                            errorText = "Couldn't load SoundCloud right now. Check your connection and try again."
                        }
                    }
                    OpenCatalogProvider.PLUGINS -> {
                        PluginStore(context).syncEnabledPluginsToRegistry()
                        val pluginProviders = MusicSourceRegistry.allProviders().filter { it.sourceId.startsWith("plugin:") }
                        if (pluginProviders.isEmpty()) {
                            registryTracks = emptyList()
                            loading = false
                            setupCtaTab = 3
                            errorText = "No custom sources added yet. Add one in Settings → Sources."
                            return@launch
                        }
                        val gathered = mutableListOf<Track>()
                        pluginProviders.forEach { p ->
                            val r = if (effectiveQ.isBlank()) p.browse(context, "featured", 16) else p.search(context, effectiveQ, 16)
                            r.getOrNull()?.let { gathered.addAll(it) }
                        }
                        if (feedSessionId != session) return@launch
                        registryTracks = gathered.distinctBy { it.resolvedStableKey() }
                        loading = false
                        if (registryTracks.isEmpty()) {
                            errorText = "Installed plugins returned no tracks for '$effectiveQ'."
                        }
                    }
                    else -> Unit
                }
            } else if (provider == OpenCatalogProvider.ARCHIVE) {
                directTracks = emptyList()
                registryTracks = emptyList()
                val archiveQuery = query.ifBlank { quickFilter.songQuery }
                OpenMusicCatalog.fetchCatalog(category = cat, userQuery = archiveQuery, limit = 24, page = 1)
                    .onSuccess { list ->
                        if (feedSessionId != session) return@onSuccess
                        val filtered = list.filterNot { "${provider.name}:${it.identifier}" in hiddenKeys }
                        items = filtered
                        loading = false
                        if (filtered.isEmpty()) {
                            errorText = "No open-licensed tracks matched. Try another language, genre, or keyword."
                        } else {
                            // Quietly pre-resolve top 3 tracks in background so tapping Play starts instantly
                            filtered.take(3).forEach { topItem ->
                                scope.launch { OpenMusicCatalog.resolvePlayableTrack(topItem) }
                            }
                        }
                    }
                    .onFailure { err ->
                        if (feedSessionId != session) return@onFailure
                        loading = false
                        errorText = "Couldn't reach Internet Archive (${err.message ?: "offline"}). Check connection and retry."
                    }
            } else if (provider == OpenCatalogProvider.SONGS) {
                items = emptyList()
                registryTracks = emptyList()
                val effectiveSongQuery = query.ifBlank { quickFilter.songQuery }
                val effectiveRadioQuery = query.ifBlank { quickFilter.radioQuery }
                val res = FreeMusicMegaAggregator.fetchUnifiedPageProgressive(
                    query = effectiveSongQuery,
                    pageIndex = 1,
                    limitPerSource = 12,
                    onPartial = { partial ->
                        if (feedSessionId != session) return@fetchUnifiedPageProgressive
                        val clean = com.prathyushin.musicgallery.radio.CanonicalTrackMatcher.deduplicatePreferOriginal(
                            items = partial
                                .distinctBy { "${it.provider}_${it.id}" }
                                .filterNot { "${provider.name}:${it.id}" in hiddenKeys },
                            titleOf = { it.title },
                            artistOf = { it.artist },
                            durationOf = { it.durationMs }
                        )
                        if (clean.isNotEmpty()) {
                            directTracks = clean
                            loading = false
                        }
                    }
                )
                if (feedSessionId != session) return@launch
                val finalList = com.prathyushin.musicgallery.radio.CanonicalTrackMatcher.deduplicatePreferOriginal(
                    items = res.getOrNull().orEmpty()
                        .distinctBy { "${it.provider}_${it.id}" }
                        .filterNot { "${provider.name}:${it.id}" in hiddenKeys },
                    titleOf = { it.title },
                    artistOf = { it.artist },
                    durationOf = { it.durationMs }
                )
                if (finalList.isNotEmpty()) {
                    directTracks = finalList
                    loading = false
                } else {
                    val radioFallback = RadioMusicCatalogClient.searchMusicStations(effectiveRadioQuery, 20, 0)
                        .getOrNull().orEmpty()
                        .filterNot { "${provider.name}:${it.id}" in hiddenKeys }
                    if (feedSessionId != session) return@launch
                    directTracks = radioFallback
                    loading = false
                    if (radioFallback.isEmpty()) {
                        errorText = "No songs matched right now. Check connection and tap to retry."
                    }
                }
            } else {
                items = emptyList()
                registryTracks = emptyList()
                val sessionCursor = freshnessEngine.nextSessionCursor("feed_${provider.name}_${quickFilter.name}")
                val startPage = if (query.isBlank()) {
                    freshnessEngine.nextDiscoveryPage("${provider.name}_${quickFilter.name}", maxCyclePages = 6)
                } else 1
                val dynamicSongQuery = freshnessEngine.resolveDynamicDiscoveryQuery(
                    baseQuery = query.ifBlank { quickFilter.songQuery },
                    isDefaultTrending = query.isBlank() && quickFilter == OpenMusicQuickFilter.TRENDING,
                    cursor = sessionCursor
                )
                val effectiveRadioQuery = query.ifBlank { quickFilter.radioQuery }
                var res = fetchDirectPage(provider, dynamicSongQuery, effectiveRadioQuery, pageIndex = startPage)
                // If deeper rotated page or flavor returned empty, gracefully wrap back to page 1
                if (res.getOrNull().isNullOrEmpty() && (startPage > 1 || dynamicSongQuery != query.ifBlank { quickFilter.songQuery })) {
                    res = fetchDirectPage(provider, query.ifBlank { quickFilter.songQuery }, effectiveRadioQuery, pageIndex = 1)
                    currentPage = 1
                } else {
                    currentPage = startPage
                }
                res.onSuccess { list ->
                    if (feedSessionId != session) return@onSuccess
                    val clean = com.prathyushin.musicgallery.radio.CanonicalTrackMatcher.deduplicatePreferOriginal(
                        items = list
                            .distinctBy { "${it.provider}_${it.id}" }
                            .filterNot { "${provider.name}:${it.id}" in hiddenKeys },
                        titleOf = { it.title },
                        artistOf = { it.artist },
                        durationOf = { it.durationMs }
                    )
                    if (clean.isNotEmpty()) {
                        val freshlyOrdered = freshnessEngine.orderFreshFeed(clean)
                        directTracks = freshlyOrdered
                        freshnessEngine.recordShownTop(freshlyOrdered, limit = 12)
                        loading = false
                    } else {
                        // Seamless fallback so users never hit an empty dead-end screen
                        val fallback = AudiusCatalogClient.searchTracks(
                            dynamicSongQuery.ifBlank { provider.label },
                            limit = 16,
                            offset = ((startPage - 1) * 16).coerceAtLeast(0)
                        ).getOrNull().orEmpty()
                        if (feedSessionId != session) return@onSuccess
                        val orderedFallback = freshnessEngine.orderFreshFeed(fallback)
                        directTracks = orderedFallback
                        freshnessEngine.recordShownTop(orderedFallback, limit = 12)
                        loading = false
                        if (orderedFallback.isEmpty()) {
                            errorText = "No songs matched in ${provider.label}. Try another keyword or tap to retry."
                        }
                    }
                }.onFailure { err ->
                    if (feedSessionId != session) return@onFailure
                    loading = false
                    errorText = "Couldn't reach ${provider.label} (${err.message ?: "offline"}). Check connection and retry."
                }
            }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                if (feedSessionId == session) {
                    loading = false
                    if (directTracks.isEmpty() && items.isEmpty() && registryTracks.isEmpty()) {
                        errorText = "Couldn't load Explore right now. Tap refresh to try again."
                    }
                }
            }
        }
    }

    fun loadMoreCatalog() {
        if (loading || loadingMore || errorText != null) return
        if (selectedProvider == OpenCatalogProvider.SELF_HOSTED ||
            selectedProvider == OpenCatalogProvider.SOUNDCLOUD ||
            selectedProvider == OpenCatalogProvider.PLUGINS
        ) return
        val session = feedSessionId
        loadingMore = true
        val nextPage = currentPage + 1
        val provider = selectedProvider
        val quickFilter = selectedQuickFilter
        val query = activeQuery
        val cat = selectedCategory
        val currentRotation = rotationStep

        scope.launch {
            try {
            if (provider == OpenCatalogProvider.ARCHIVE) {
                val existingIds = items.map { it.identifier }.toSet()
                val archiveCats = OpenMusicCategory.entries.filterNot { it == OpenMusicCategory.SHORT_BEATS }
                val activeCat = if (currentRotation == 0) cat else archiveCats[(cat.ordinal + currentRotation) % archiveCats.size]
                val archiveQuery = if (currentRotation == 0) query.ifBlank { quickFilter.songQuery } else ""
                val fetched = OpenMusicCatalog.fetchCatalog(
                    category = activeCat,
                    userQuery = archiveQuery,
                    limit = 24,
                    page = nextPage
                ).getOrNull().orEmpty()
                if (feedSessionId != session) return@launch
                var fresh = fetched.filterNot { it.identifier in existingIds || "${provider.name}:${it.identifier}" in hiddenKeys }
                if (fresh.isEmpty()) {
                    // Seamless endless rotation into next open category so scrolling never stops
                    val nextRot = currentRotation + 1
                    val rotCat = archiveCats[(cat.ordinal + nextRot) % archiveCats.size]
                    val rotPage = (nextRot / archiveCats.size) + 1
                    val rotFetched = OpenMusicCatalog.fetchCatalog(
                        category = rotCat,
                        userQuery = "",
                        limit = 24,
                        page = rotPage
                    ).getOrNull().orEmpty()
                    if (feedSessionId != session) return@launch
                    fresh = rotFetched.filterNot { it.identifier in existingIds || "${provider.name}:${it.identifier}" in hiddenKeys }
                    rotationStep = nextRot
                    currentPage = rotPage
                } else {
                    currentPage = nextPage
                }
                if (fresh.isNotEmpty()) {
                    items = items + fresh
                }
                loadingMore = false
            } else {
                val existingKeys = directTracks.map { "${it.provider}_${it.id}" }.toSet()
                val existingCanonicalKeys = directTracks.map {
                    com.prathyushin.musicgallery.radio.CanonicalTrackMatcher.canonicalKey(it.title, it.artist)
                }.toSet()
                val filters = OpenMusicQuickFilter.entries
                val activeFilter = if (currentRotation == 0) quickFilter else filters[(quickFilter.ordinal + currentRotation) % filters.size]
                val songQ = if (currentRotation == 0) query.ifBlank { activeFilter.songQuery } else activeFilter.songQuery
                val radioQ = if (currentRotation == 0) query.ifBlank { activeFilter.radioQuery } else activeFilter.radioQuery

                val fetched = fetchDirectPage(provider, songQ, radioQ, nextPage).getOrNull().orEmpty()
                if (feedSessionId != session) return@launch
                var fresh = com.prathyushin.musicgallery.radio.CanonicalTrackMatcher.deduplicatePreferOriginal(
                    items = fetched
                        .distinctBy { "${it.provider}_${it.id}" }
                        .filterNot { "${it.provider}_${it.id}" in existingKeys || "${provider.name}:${it.id}" in hiddenKeys },
                    titleOf = { it.title },
                    artistOf = { it.artist },
                    durationOf = { it.durationMs },
                    alreadyShownKeys = existingCanonicalKeys
                )

                if (fresh.isEmpty()) {
                    // Rotate into next discovery filter so endless scrolling always surfaces fresh music
                    val nextRot = currentRotation + 1
                    val rotFilter = filters[(quickFilter.ordinal + nextRot) % filters.size]
                    val rotPage = (nextRot / filters.size) + 1
                    val rotFetched = fetchDirectPage(provider, rotFilter.songQuery, rotFilter.radioQuery, rotPage).getOrNull().orEmpty()
                    if (feedSessionId != session) return@launch
                    fresh = rotFetched
                        .distinctBy { "${it.provider}_${it.id}" }
                        .filterNot { "${it.provider}_${it.id}" in existingKeys || "${provider.name}:${it.id}" in hiddenKeys }
                    rotationStep = nextRot
                    currentPage = rotPage
                } else {
                    currentPage = nextPage
                }
                if (fresh.isNotEmpty()) {
                    val orderedMore = freshnessEngine.orderFreshFeed(fresh)
                    directTracks = directTracks + orderedMore
                    freshnessEngine.recordShownTop(orderedMore, limit = 8)
                }
                loadingMore = false
            }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                loadingMore = false
            }
        }
    }

    LaunchedEffect(selectedProvider, selectedCategory, selectedQuickFilter, activeQuery, selectedAudiophileCollection) {
        loadCatalog(selectedCategory, activeQuery, selectedProvider, selectedQuickFilter)
    }
    var unifiedChip by remember { mutableStateOf("All") }
    var showMoreSources by remember { mutableStateOf(false) }

    LaunchedEffect(activeQuery, selectedProvider, unifiedChip) {
        if (selectedProvider != OpenCatalogProvider.SONGS || unifiedChip != "Open") return@LaunchedEffect
        featuredAlbums = try {
            OpenAlbumAssembler.fetchFeaturedOpenAlbums(activeQuery, limit = 8)
                .getOrNull()
                .orEmpty()
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            emptyList()
        }
    }

    // Endless scroll trigger: automatically load more tracks as user approaches the bottom
    LaunchedEffect(listState, feedSessionId, selectedProvider, unifiedChip) {
        if (selectedProvider == OpenCatalogProvider.SONGS && unifiedChip != "Open") return@LaunchedEffect
        if (selectedProvider == OpenCatalogProvider.YT_CLIENT || selectedProvider == OpenCatalogProvider.JIO_SAAVN) return@LaunchedEffect
        try {
            snapshotFlow {
                val layout = listState.layoutInfo
                val lastVisible = layout.visibleItemsInfo.lastOrNull()?.index ?: 0
                val total = layout.totalItemsCount
                lastVisible to total
            }
                .distinctUntilChanged()
                .collect { (lastVisible, total) ->
                    val hasItems = if (selectedProvider == OpenCatalogProvider.ARCHIVE) items.isNotEmpty() else directTracks.isNotEmpty()
                    if (hasItems && total > 4 && lastVisible >= total - 5 && !loading && !loadingMore) {
                        loadMoreCatalog()
                    }
                }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            // Non-fatal
        }
    }

    selectedPublicPlaylist?.let { playlist ->
        PublicPlaylistDetailDialog(
            playlist = playlist,
            tracks = selectedPublicPlaylistTracks,
            loading = selectedPublicPlaylistLoading,
            resolvingRank = resolvingPlaylistTrackRank,
            accentColor = accentColor,
            onDismiss = { selectedPublicPlaylist = null },
            onPlayAll = {
                if (resolvingPlaylistTrackRank != null || selectedPublicPlaylistTracks.isEmpty()) return@PublicPlaylistDetailDialog
                val first = selectedPublicPlaylistTracks.firstOrNull() ?: return@PublicPlaylistDetailDialog
                resolvingPlaylistTrackRank = first.rank
                scope.launch {
                    try {
                        val resolved = mutableListOf<Track>()
                        for (entry in selectedPublicPlaylistTracks.take(8)) {
                            when (val out = PublicMusicChartsClient.resolveToFullTrack(context, entry, localTracks)) {
                                is ChartResolutionOutcome.ResolvedFullTrack -> resolved += out.track
                                is ChartResolutionOutcome.ResolvedPreviewTrack -> resolved += out.track
                                is ChartResolutionOutcome.FallbackSearchQuery -> Unit
                            }
                        }
                        if (resolved.isNotEmpty()) {
                            if (onPlayStreamQueue != null) onPlayStreamQueue(resolved, 0)
                            else resolved.firstOrNull()?.let { onPlayStreamTrack(it) }
                            selectedPublicPlaylist = null
                        } else {
                            searchInput = playlist.title
                            activeQuery = playlist.title
                            selectedPublicPlaylist = null
                        }
                    } finally {
                        resolvingPlaylistTrackRank = null
                    }
                }
            },
            onTapTrack = { entry ->
                if (resolvingPlaylistTrackRank != null) return@PublicPlaylistDetailDialog
                resolvingPlaylistTrackRank = entry.rank
                scope.launch {
                    try {
                        when (val outcome = PublicMusicChartsClient.resolveToFullTrack(context, entry, localTracks)) {
                            is ChartResolutionOutcome.ResolvedFullTrack -> onPlayStreamTrack(outcome.track)
                            is ChartResolutionOutcome.ResolvedPreviewTrack -> onPlayStreamTrack(outcome.track)
                            is ChartResolutionOutcome.FallbackSearchQuery -> {
                                searchInput = outcome.query
                                activeQuery = outcome.query
                                selectedPublicPlaylist = null
                            }
                        }
                    } finally {
                        resolvingPlaylistTrackRank = null
                    }
                }
            }
        )
    }

    selectedJioPlaylist?.let { jioPl ->
        JioSaavnPlaylistDetailSheet(
            playlist = jioPl,
            tracks = selectedJioPlaylistTracks,
            loading = selectedJioPlaylistLoading,
            playingSongId = jioSaavnController.playbackState.currentTrack?.songId,
            isPlaying = jioSaavnController.playbackState.isPlaying,
            accentColor = accentColor,
            onDismiss = { selectedJioPlaylist = null },
            onPlayTrack = { tr ->
                jioSaavnController.mergeTracks(selectedJioPlaylistTracks, prioritizeIncoming = true)
                jioSaavnController.playTrack(tr)
            },
            onPlayAll = { list ->
                if (list.isNotEmpty()) {
                    jioSaavnController.mergeTracks(list, prioritizeIncoming = true)
                    list.firstOrNull()?.let { jioSaavnController.playTrack(it) }
                }
                selectedJioPlaylist = null
            }
        )
    }

        selectedAlbumDialog?.let { album ->
        AlertDialog(
            onDismissRequest = { selectedAlbumDialog = null },
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(album.title, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${album.artist} · ${OpenAlbumAssembler.formatAlbumSummary(album)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = LiquidColors.TextSecondary
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    album.tracks.take(12).forEachIndexed { idx, track ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.White.copy(alpha = 0.06f))
                                .clickable {
                                    val idx = album.tracks.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
                                    if (onPlayStreamQueue != null && album.tracks.size > 1) {
                                        onPlayStreamQueue(album.tracks, idx)
                                    } else {
                                        onPlayStreamTrack(track)
                                    }
                                    selectedAlbumDialog = null
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "${idx + 1}.",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = accentColor
                            )
                            Text(
                                text = track.title,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                color = LiquidColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = formatCatalogDuration(track.durationMs),
                                style = MaterialTheme.typography.labelSmall,
                                color = LiquidColors.TextSecondary
                            )
                        }
                    }
                    if (album.tracks.size > 12) {
                        Text(
                            text = "+${album.tracks.size - 12} more tracks in this release",
                            style = MaterialTheme.typography.labelSmall,
                            color = LiquidColors.TextSecondary
                        )
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (album.downloadAllowed) {
                        TextButton(
                            onClick = {
                                album.tracks.forEach { onDownloadStreamTrack(it) }
                                selectedAlbumDialog = null
                                onOpenDownloads()
                            }
                        ) {
                            Text("Download All")
                        }
                    }
                    TextButton(
                        onClick = {
                            album.tracks.firstOrNull()?.let { onPlayStreamTrack(it) }
                            selectedAlbumDialog = null
                        }
                    ) {
                        Text("Play Album")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedAlbumDialog = null }) {
                    Text("Close")
                }
            }
        )
    }

    versionsClusterDialog?.let { cluster ->
        AlertDialog(
            onDismissRequest = { versionsClusterDialog = null },
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(cluster.primaryTrack.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "Original & ${cluster.alternateCount} alternate version(s)",
                        style = MaterialTheme.typography.bodySmall,
                        color = LiquidColors.TextSecondary
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val allVersions = listOf(cluster.primaryTrack) + cluster.alternateVersions
                    allVersions.take(8).forEachIndexed { idx, ver ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.White.copy(alpha = if (idx == 0) 0.11f else 0.05f))
                                .clickable {
                                    onPlayStreamTrack(ver.toTrack())
                                    versionsClusterDialog = null
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = ver.title,
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = LiquidColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${if (idx == 0) "Original" else "Alternate"} · ${OfflineDownloadManager.normalizeSourceBadge(ver.provider)} · ${formatCatalogDuration(ver.durationMs)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (idx == 0) Color(0xFF4ADE80) else LiquidColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Play version",
                                tint = accentColor,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { versionsClusterDialog = null }) {
                    Text("Done")
                }
            }
        )
    }

    attributionTrack?.let { infoTrack ->
        AlertDialog(
            onDismissRequest = { attributionTrack = null },
            title = { Text("License & Attribution", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(infoTrack.title, fontWeight = FontWeight.SemiBold)
                    Text("Creator: ${infoTrack.artist}", style = MaterialTheme.typography.bodySmall)
                    Text("Source: ${infoTrack.provider} · ${infoTrack.licenseBadge}", style = MaterialTheme.typography.bodySmall)
                    Text(
                        infoTrack.attributionText.ifBlank {
                            "\"${infoTrack.title}\" by ${infoTrack.artist} (${infoTrack.licenseBadge})"
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        if (infoTrack.downloadAllowed) "Offline saving is permitted under this track's license."
                        else "Streaming only — offline download is disabled to honor this license.",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (infoTrack.downloadAllowed) TurquoiseSea else ElectricCobalt
                    )
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            val seed = infoTrack
                            attributionTrack = null
                            selectedProvider = OpenCatalogProvider.SONGS
                            selectedSourceBadgeFilter = "All Sources"
                            loading = true
                            scope.launch {
                                val similar = FreeMusicMegaAggregator.fetchSimilarFreeTracks(
                                    seedTitle = seed.title,
                                    seedArtist = seed.artist,
                                    seedGenreHint = seed.album
                                ).getOrNull().orEmpty()
                                if (similar.isNotEmpty()) {
                                    directTracks = similar
                                    errorText = null
                                }
                                loading = false
                            }
                        }
                    ) {
                        Text("Similar Tracks")
                    }
                    TextButton(onClick = { attributionTrack = null }) {
                        Text("Done")
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        val key = "${selectedProvider.name}:${infoTrack.id}"
                        reportStore.hideItem(key, "Reported via Attribution sheet")
                        hiddenKeys = reportStore.getHiddenIds()
                        directTracks = directTracks.filterNot { it.id == infoTrack.id }
                        attributionTrack = null
                    }
                ) {
                    Text("Report & Hide")
                }
            }
        )
    }

    val localYtController = if (externalYtClientController == null) rememberYtClientController() else null
    val ytClientController = externalYtClientController ?: localYtController ?: remember { YtClientController() }
    val isYtHostedExternally = externalYtClientController != null

    var ytCatalogResult by remember { mutableStateOf(YoutubeCatalogFetchResult()) }
    var ytCatalogLoading by remember { mutableStateOf(false) }
    var ytLoadingMore by remember { mutableStateOf(false) }
    var ytContinuationToken by remember { mutableStateOf<String?>(null) }
    var ytPageIndex by remember { mutableStateOf(1) }
    var ytReloadTick by remember { mutableStateOf(0) }
    var ytRichResult by remember { mutableStateOf<YtMusicRichSearchResult?>(null) }
    var activeYtEntity by remember { mutableStateOf<YtEntityTarget?>(null) }
    activeYtEntity?.let { entityTarget ->
        YtMusicEntityBrowserModal(
            initialTarget = entityTarget,
            accentColor = accentColor,
            onPlayTrackWithQueue = { queue, idx ->
                val chosen = queue.getOrNull(idx) ?: return@YtMusicEntityBrowserModal
                ytClientController.mergeTracks(queue, prioritizeIncoming = true)
                ytClientController.playTrack(chosen)
            },
            onDismiss = { activeYtEntity = null }
        )
    }


    var showYtApiKeyDialog by remember { mutableStateOf(false) }
    var ytApiKeyDraft by remember { mutableStateOf(runCatching { YoutubeOfficialCatalogClient.getApiKey(context) }.getOrDefault("")) }
    var ytSearchSuggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    var smartSearchResult by remember { mutableStateOf(SmartSearchResult(originalQuery = "")) }
    var searchDropdownDismissed by remember { mutableStateOf(true) }
    val exploreFocusManager = LocalFocusManager.current
    val exploreKeyboard = LocalSoftwareKeyboardController.current
    val dismissExploreDropdown: () -> Unit = {
        searchDropdownDismissed = true
        exploreFocusManager.clearFocus()
        exploreKeyboard?.hide()
    }
    val searchHistoryPrefs = remember(context) {
        runCatching { context.getSharedPreferences("streaming_world_search_history", android.content.Context.MODE_PRIVATE) }.getOrNull()
    }
    var ytRecentSearches by remember {
        mutableStateOf(
            runCatching {
                searchHistoryPrefs?.getString("recent_queries", "")
                    .orEmpty()
                    .split("|")
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .take(8)
            }.getOrDefault(emptyList())
        )
    }

    fun recordRecentSearch(raw: String) {
        val clean = raw.trim()
        if (clean.length < 2) return
        val updated = (listOf(clean) + ytRecentSearches.filterNot { it.equals(clean, ignoreCase = true) }).take(8)
        ytRecentSearches = updated
        runCatching { searchHistoryPrefs?.edit()?.putString("recent_queries", updated.joinToString("|"))?.apply() }
    }

    fun loadMoreYtTracks() {
        if (ytLoadingMore || ytCatalogLoading) return
        ytLoadingMore = true
        val nextPage = ytPageIndex + 1
        val tokenToUse = ytContinuationToken
        val qSnap = activeQuery
        val fSnap = selectedQuickFilter.label
        scope.launch {
            try {
                val page = com.prathyushin.musicgallery.webshield.YtClientDomBridge.fetchCatalogPage(
                    query = qSnap,
                    quickFilterLabel = fSnap,
                    continuationToken = tokenToUse,
                    pageIndex = nextPage
                )
                if (qSnap == activeQuery && fSnap == selectedQuickFilter.label) {
                    val merged = LinkedHashMap<String, com.prathyushin.musicgallery.webshield.YtClientTrack>()
                    ytCatalogResult.tracks.filter { it.videoId.isNotBlank() }.forEach { merged[it.videoId] = it }
                    page.tracks.filter { it.videoId.isNotBlank() }.forEach { merged.putIfAbsent(it.videoId, it) }
                    val updatedList = merged.values.take(250)
                    ytCatalogResult = ytCatalogResult.copy(tracks = updatedList)
                    ytContinuationToken = page.continuationToken
                    ytPageIndex = nextPage
                    if (page.tracks.isNotEmpty()) {
                        ytClientController.mergeTracks(page.tracks, prioritizeIncoming = false)
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                // Non-fatal
            } finally {
                ytLoadingMore = false
            }
        }
    }

    // Google-style 0ms local fuzzy + autocorrect + live online autocomplete across Music, Albums, Playlists & Podcasts
    LaunchedEffect(searchInput, showYtClientCatalog, selectedProvider, publicPlaylists.size, localTracks.size) {
        val q = searchInput.trim()
        val section = when (selectedProvider) {
            OpenCatalogProvider.PODCASTS -> SearchSection.PODCAST
            else -> SearchSection.ALL
        }
        if (q.isBlank()) {
            smartSearchResult = SmartSearchResult(originalQuery = "")
            ytSearchSuggestions = emptyList()
            searchDropdownDismissed = true
            return@LaunchedEffect
        }
        delay(75L)
        try {
            val recents = withContext(Dispatchers.IO) {
                SmartSearchSuggestionEngine.getRecentSearches(context, section)
            }
            val playlistTitles = publicPlaylists.map { it.title }
            val localSugg = withContext(Dispatchers.Default) {
                SmartSearchSuggestionEngine.suggestLocal(
                    rawQuery = q,
                    section = section,
                    localTracks = localTracks,
                    localPlaylists = playlistTitles,
                    recentSearches = recents
                )
            }
            if (searchInput.trim() == q) {
                smartSearchResult = localSugg
            }
            if (q.length < 2) return@LaunchedEffect
            delay(180L)
            val onlineMerged = withContext(Dispatchers.IO) {
                SmartSearchSuggestionEngine.suggestWithOnline(
                    rawQuery = q,
                    section = section,
                    localTracks = localTracks,
                    localPlaylists = playlistTitles,
                    recentSearches = recents
                )
            }
            if (searchInput.trim() == q) {
                smartSearchResult = onlineMerged
                ytSearchSuggestions = onlineMerged.suggestions.map { it.text }
            }
            if (showYtClientCatalog && selectedProvider == OpenCatalogProvider.YT_CLIENT && q != activeQuery) {
                delay(360L)
                if (searchInput.trim() == q && q != activeQuery) {
                    activeQuery = q
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            // Non-fatal
        }
    }

    // Fetch & persist public playlists for the Explore feed (region/taste or search-aware)
    LaunchedEffect(activeQuery, selectedQuickFilter, regionalProfile.countryCode, regionalProfile.regionName) {
        try {
            val hint = activeQuery.trim().ifBlank {
                if (selectedQuickFilter != OpenMusicQuickFilter.TRENDING) {
                    selectedQuickFilter.label
                } else {
                    orderedFilters.firstOrNull { it != OpenMusicQuickFilter.TRENDING }?.label.orEmpty()
                }
            }
            val cacheKey = hint.trim().lowercase().ifBlank { "featured" }
            val cached = runCatching { PublicPlaylistCatalogClient.loadCachedPlaylists(context, cacheKey) }.getOrDefault(emptyList())
            if (cached.isNotEmpty() && publicPlaylists.isEmpty()) {
                publicPlaylists = cached
            }
            publicPlaylistsLoading = true
            PublicPlaylistCatalogClient.fetchExplorePlaylists(context = context, queryHint = hint, limit = 14)
                .onSuccess { list -> if (list.isNotEmpty()) publicPlaylists = list }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            // Non-fatal: keep cached or empty playlists
        } finally {
            publicPlaylistsLoading = false
        }
    }

    LaunchedEffect(selectedPublicPlaylist?.id) {
        val pl = selectedPublicPlaylist ?: return@LaunchedEffect
        selectedPublicPlaylistTracks = emptyList()
        selectedPublicPlaylistLoading = true
        try {
            PublicPlaylistCatalogClient.fetchPlaylistTracks(pl, limit = 35)
                .onSuccess { tracksList -> selectedPublicPlaylistTracks = tracksList }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            // Non-fatal
        } finally {
            selectedPublicPlaylistLoading = false
        }
    }

    LaunchedEffect(showYtClientCatalog, selectedProvider, activeQuery, selectedQuickFilter.label, ytReloadTick) {
        if (showYtClientCatalog && selectedProvider == OpenCatalogProvider.YT_CLIENT) {
            val richQ = activeQuery.trim().ifBlank {
                when (selectedQuickFilter.label.lowercase()) {
                    "trending", "" -> "top trending indian songs"
                    else -> "${selectedQuickFilter.label} songs"
                }
            }
            ytRichResult = runCatching { YtMusicRichCatalogEngine.searchRich(richQ) }.getOrNull()
        } else {
            ytRichResult = null
        }
    }

    LaunchedEffect(showYtClientCatalog, selectedProvider, activeQuery, selectedQuickFilter.label, ytReloadTick) {
        val wantsYtFeed = showYtClientCatalog && (
            selectedProvider == OpenCatalogProvider.YT_CLIENT ||
                selectedProvider == OpenCatalogProvider.SONGS
            )
        ytClientController.catalogActive = wantsYtFeed
        val wantsJioFeed = showJioSaavnCatalog && (
            selectedProvider == OpenCatalogProvider.JIO_SAAVN ||
                selectedProvider == OpenCatalogProvider.SONGS
            )
        jioSaavnController.catalogActive = wantsJioFeed
        if (wantsJioFeed) {
            jioSaavnController.catalogSearchQuery = activeQuery
            jioSaavnController.catalogQuickFilter = selectedQuickFilter.label
        }
        if (wantsYtFeed) {
            ytCatalogLoading = true
            ytLoadingMore = false
            ytPageIndex = 1
            ytContinuationToken = null
            try {
                if (activeQuery.isNotBlank()) recordRecentSearch(activeQuery)
                val directPage = com.prathyushin.musicgallery.webshield.YtClientDomBridge.fetchCatalogPage(
                    query = activeQuery,
                    quickFilterLabel = selectedQuickFilter.label,
                    continuationToken = null,
                    pageIndex = 1
                )
                val directJsonTracks = directPage.tracks
                val hasApiKey = YoutubeOfficialCatalogClient.getApiKey(context).isNotBlank()
                val officialResult = if (hasApiKey || directJsonTracks.isEmpty()) {
                    YoutubeOfficialCatalogClient.fetchCatalog(
                        context = context,
                        query = activeQuery,
                        quickFilterLabel = selectedQuickFilter.label,
                        forceRefresh = ytReloadTick > 0
                    )
                } else {
                    YoutubeCatalogFetchResult(tracks = directJsonTracks)
                }
                val merged = LinkedHashMap<String, com.prathyushin.musicgallery.webshield.YtClientTrack>()
                directJsonTracks.filter { it.videoId.isNotBlank() }.forEach { merged[it.videoId] = it }
                officialResult.tracks.filter { it.videoId.isNotBlank() }.forEach { merged.putIfAbsent(it.videoId, it) }
                val finalTracks = merged.values.take(120)
                ytContinuationToken = directPage.continuationToken
                ytCatalogResult = officialResult.copy(
                    tracks = finalTracks,
                    needsApiKey = false,
                    errorMessage = if (finalTracks.isNotEmpty()) null else officialResult.errorMessage
                )
                if (finalTracks.isNotEmpty()) {
                    ytClientController.mergeTracks(finalTracks, prioritizeIncoming = true)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                // Non-fatal: keep existing YT feed safely
            } finally {
                ytCatalogLoading = false
            }
        }
    }

    if (showYtApiKeyDialog) {
        AlertDialog(
            onDismissRequest = { showYtApiKeyDialog = false },
            title = { Text("YouTube Data API v3 Key", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Add a free Google Cloud YouTube Data API v3 key to browse live YouTube Music charts and search results natively inside Streaming World—just like Internet Archive and Jamendo.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LiquidColors.TextSecondary
                    )
                    OutlinedTextField(
                        value = ytApiKeyDraft,
                        onValueChange = { ytApiKeyDraft = it },
                        label = { Text("API Key") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        YoutubeOfficialCatalogClient.saveApiKey(context, ytApiKeyDraft)
                        showYtApiKeyDialog = false
                        ytReloadTick++
                        Toast.makeText(
                            context,
                            if (ytApiKeyDraft.isBlank()) "Cleared YouTube API key" else "Saved YouTube API key",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                ) { Text("Save", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showYtApiKeyDialog = false }) { Text("Cancel") }
            }
        )
    }

    Box(modifier = modifier.fillMaxSize()) {

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .elasticOverscroll(listState)
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 165.dp)
    ) {
        item(key = "explorer_calm_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Explorer",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = LiquidColors.TextPrimary
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.06f))
                            .border(0.75.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(14.dp))
                            .tactilePress(pressedScale = 0.94f) {
                                val targetTab = when (selectedProvider) {
                                    OpenCatalogProvider.SELF_HOSTED -> 1
                                    OpenCatalogProvider.SOUNDCLOUD, OpenCatalogProvider.JAMENDO -> 2
                                    OpenCatalogProvider.PLUGINS -> 3
                                    else -> 1
                                }
                                onOpenStreamingHub(targetTab)
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Hub,
                            contentDescription = "Sources & Servers",
                            tint = LiquidColors.TextSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Sources",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                            color = LiquidColors.TextSecondary
                        )
                    }
                    IconButton(
                        onClick = {
                            loadCatalog(selectedCategory, activeQuery, selectedProvider, selectedQuickFilter)
                            ytReloadTick++
                        },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Refresh,
                            contentDescription = "Refresh",
                            tint = LiquidColors.TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        item(key = "explorer_search_bar") {
            OutlinedTextField(
                value = searchInput,
                onValueChange = {
                    searchInput = it
                    searchDropdownDismissed = it.trim().isEmpty()
                },
                singleLine = true,
                placeholder = {
                    Text(
                        "Search songs, artists…",
                        color = LiquidColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = {
                    Icon(
                        Icons.Rounded.Search,
                        contentDescription = null,
                        tint = LiquidColors.TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                },
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (searchInput.isNotBlank() || activeQuery.isNotBlank()) {
                            IconButton(
                                onClick = {
                                    searchInput = ""
                                    activeQuery = ""
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Clear search",
                                    tint = LiquidColors.TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        if (searchInput.isNotBlank()) {
                            Text(
                                text = "Search",
                                color = accentColor,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                modifier = Modifier
                                    .clickable {
                                        activeQuery = searchInput.trim()
                                        dismissExploreDropdown()
                                    }
                                    .padding(end = 12.dp, top = 6.dp, bottom = 6.dp)
                            )
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    activeQuery = searchInput.trim()
                    dismissExploreDropdown()
                }),
                shape = RoundedCornerShape(18.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Color.White.copy(alpha = 0.06f),
                    unfocusedContainerColor = Color.White.copy(alpha = 0.045f),
                    focusedBorderColor = accentColor.copy(alpha = 0.70f),
                    unfocusedBorderColor = Color.White.copy(alpha = 0.11f),
                    focusedTextColor = LiquidColors.TextPrimary,
                    unfocusedTextColor = LiquidColors.TextPrimary
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Google-style predictive search & typo autocorrect dropdown ("Did you mean" + completions)
        if (!searchDropdownDismissed && searchInput.trim().isNotEmpty() &&
            (smartSearchResult.suggestions.isNotEmpty() || !smartSearchResult.didYouMean.isNullOrBlank())
        ) {
            item(key = "smart_search_dropdown_explore") {
                SmartSearchDropdown(
                    result = smartSearchResult,
                    accentColor = accentColor,
                    maxSuggestions = 4,
                    onDismiss = dismissExploreDropdown,
                    onSelectSuggestion = { chosen ->
                        val section = if (selectedProvider == OpenCatalogProvider.PODCASTS) SearchSection.PODCAST else SearchSection.ALL
                        SmartSearchSuggestionEngine.recordRecentSearch(context, section, chosen)
                        searchInput = chosen
                        activeQuery = chosen
                        dismissExploreDropdown()
                    },
                    onFillQuery = { chosen ->
                        searchInput = chosen
                        searchDropdownDismissed = false
                    }
                )
            }
        }

        // Single calm horizontal row of unified filter chips: All, Trending, Malayalam, Hindi, YT, Open, + More
        item(key = "unified_single_chip_row") {
            val topRegionalFilters = remember(orderedFilters) {
                orderedFilters
                    .filterNot { it == OpenMusicQuickFilter.TRENDING }
                    .take(2)
                    .ifEmpty { listOf(OpenMusicQuickFilter.MALAYALAM, OpenMusicQuickFilter.HINDI) }
            }
            val primaryChips = remember(showYtClientCatalog, showJioSaavnCatalog, topRegionalFilters) {
                buildList {
                    add("All")
                    add("Trending")
                    topRegionalFilters.forEach { add(it.label) }
                    if (showYtClientCatalog) add("YT")
                    if (showJioSaavnCatalog) add("JioSaavn")
                    add("Hi-Res FLAC")
                    add("Open")
                    add("More")
                }
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(primaryChips.distinct(), key = { idx, c -> "uchip_${idx}_$c" }) { _, chip ->
                    val isMoreChip = chip == "More"
                    val selected = if (isMoreChip) showMoreSources else (unifiedChip == chip && activeQuery.isBlank())
                    val chipBg by animateColorAsState(
                        targetValue = if (selected) accentColor else Color.White.copy(alpha = 0.045f),
                        animationSpec = MotionCraft.Springs.snappy(),
                        label = "unifiedChipBg"
                    )
                    val borderCol = if (selected) Color.Transparent else Color.White.copy(alpha = 0.12f)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(chipBg)
                            .border(0.75.dp, borderCol, RoundedCornerShape(12.dp))
                            .tactilePress(pressedScale = 0.94f) {
                                when (chip) {
                                    "All" -> {
                                        unifiedChip = "All"
                                        activeQuery = ""
                                        searchInput = ""
                                        selectedProvider = OpenCatalogProvider.SONGS
                                        selectedQuickFilter = OpenMusicQuickFilter.TRENDING
                                    }
                                    "Trending" -> {
                                        unifiedChip = "Trending"
                                        activeQuery = ""
                                        searchInput = ""
                                        selectedProvider = OpenCatalogProvider.SONGS
                                        selectedQuickFilter = OpenMusicQuickFilter.TRENDING
                                    }
                                    "Malayalam" -> {
                                        unifiedChip = "Malayalam"
                                        activeQuery = ""
                                        searchInput = ""
                                        selectedProvider = OpenCatalogProvider.SONGS
                                        selectedQuickFilter = OpenMusicQuickFilter.MALAYALAM
                                    }
                                    "Hindi" -> {
                                        unifiedChip = "Hindi"
                                        activeQuery = ""
                                        searchInput = ""
                                        selectedProvider = OpenCatalogProvider.SONGS
                                        selectedQuickFilter = OpenMusicQuickFilter.HINDI
                                    }
                                    "YT" -> {
                                        unifiedChip = "YT"
                                        selectedProvider = OpenCatalogProvider.YT_CLIENT
                                    }
                                    "JioSaavn" -> {
                                        unifiedChip = "JioSaavn"
                                        selectedProvider = OpenCatalogProvider.JIO_SAAVN
                                    }
                                    "Hi-Res FLAC" -> {
                                        unifiedChip = "Hi-Res FLAC"
                                        activeQuery = ""
                                        searchInput = ""
                                        selectedProvider = OpenCatalogProvider.HI_RES_FLAC
                                    }
                                    "Open" -> {
                                        unifiedChip = "Open"
                                        selectedProvider = OpenCatalogProvider.SONGS
                                    }
                                    "More" -> {
                                        showMoreSources = !showMoreSources
                                    }
                                    else -> {
                                        val matchedFilter = OpenMusicQuickFilter.entries.firstOrNull { it.label == chip }
                                        if (matchedFilter != null) {
                                            unifiedChip = chip
                                            activeQuery = ""
                                            searchInput = ""
                                            selectedProvider = OpenCatalogProvider.SONGS
                                            selectedQuickFilter = matchedFilter
                                        }
                                    }
                                }
                            }
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = if (isMoreChip) (if (showMoreSources) "Less" else "More") else chip,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (selected) LiquidColors.Background else LiquidColors.TextSecondary
                        )
                    }
                }
            }
        }

        // Optional expandable row for niche catalogs (My Server, SomaFM, Archive, Live Radio, etc.)
        if (showMoreSources) {
            item(key = "extra_sources_row") {
                val extraProviders = remember(visibleProviders) {
                    visibleProviders.filterNot {
                        it == OpenCatalogProvider.SONGS || it == OpenCatalogProvider.YT_CLIENT || it == OpenCatalogProvider.JIO_SAAVN || it == OpenCatalogProvider.HI_RES_FLAC
                    }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(extraProviders.distinctBy { it.name }, key = { idx, p -> "extra_${idx}_${p.name}" }) { _, prov ->
                        val selected = prov == selectedProvider
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) accentColor.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.04f))
                                .border(0.75.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(12.dp))
                                .tactilePress(pressedScale = 0.94f) {
                                    unifiedChip = prov.label
                                    selectedProvider = prov
                                }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = prov.label,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                color = if (selected) accentColor else LiquidColors.TextSecondary
                            )
                        }
                    }
                }
            }
        }

        if (selectedProvider == OpenCatalogProvider.HI_RES_FLAC) {
            item(key = "audiophile_collection_chips") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(AudiophileCollection.entries, key = { it.name }) { col ->
                        val selected = col == selectedAudiophileCollection
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (selected) accentColor.copy(alpha = 0.24f) else Color(0x1AFFFFFF))
                                .border(
                                    0.75.dp,
                                    if (selected) accentColor.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.10f),
                                    RoundedCornerShape(16.dp)
                                )
                                .clickable {
                                    selectedAudiophileCollection = col
                                }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = col.label,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (selected) accentColor else LiquidColors.TextSecondary
                            )
                        }
                    }
                }
            }
        }

        if (selectedProvider == OpenCatalogProvider.ARCHIVE) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(OpenMusicCategory.entries.filterNot { it == OpenMusicCategory.SHORT_BEATS }) { cat ->
                        val selected = cat == selectedCategory && activeQuery.isBlank()
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (selected) accentColor.copy(alpha = 0.22f) else Color(0x1AFFFFFF))
                                .clickable {
                                    activeQuery = ""
                                    searchInput = ""
                                    selectedQuickFilter = OpenMusicQuickFilter.TRENDING
                                    selectedCategory = cat
                                }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = cat.label,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (selected) accentColor else LiquidColors.TextSecondary
                            )
                        }
                    }
                }
            }
        }

        // Public Playlists Shelf (live public playlists cached locally & dynamically matched to Explore)
        if (selectedProvider == OpenCatalogProvider.SONGS && (publicPlaylists.isNotEmpty() || publicPlaylistsLoading)) {
            item(key = "explore_public_playlists_shelf") {
                PublicPlaylistsShelf(
                    playlists = publicPlaylists,
                    loading = publicPlaylistsLoading,
                    accentColor = accentColor,
                    onOpenPlaylist = { pl -> selectedPublicPlaylist = pl }
                )
            }
        }

        // Unified 2-up Top Charts Hero Cards (calm solid hierarchy, subtle YT / Open origin pills)
        val showUnifiedMixed = selectedProvider == OpenCatalogProvider.SONGS && unifiedChip != "Open"
        val topYtHero = if (showUnifiedMixed && showYtClientCatalog) ytCatalogResult.tracks.firstOrNull() else null
        val topOpenHero = if (selectedProvider == OpenCatalogProvider.SONGS) directTracks.firstOrNull() else null
        val secondYtHero = if (showUnifiedMixed && showYtClientCatalog) ytCatalogResult.tracks.getOrNull(1) else null

        if (selectedProvider == OpenCatalogProvider.SONGS && (topYtHero != null || topOpenHero != null)) {
            item(key = "unified_top_charts_header") {
                Column(modifier = Modifier.padding(top = 6.dp)) {
                    Text(
                        text = "Top Charts",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = LiquidColors.TextPrimary
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = if (unifiedChip == "Open") "From open music catalogs" else "Mixed from your library & streaming",
                        style = MaterialTheme.typography.bodySmall,
                        color = LiquidColors.TextSecondary
                    )
                }
            }
            item(key = "unified_top_charts_two_up") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    val leftCardTitle = topYtHero?.title ?: topOpenHero?.title.orEmpty()
                    val leftCardArtist = topYtHero?.artist ?: topOpenHero?.artist.orEmpty()
                    val leftCardArt = topYtHero?.artworkUrl ?: topOpenHero?.artworkUrl.orEmpty()
                    val leftBadge = if (topYtHero != null) "YT" else "Open"
                    UnifiedTopChartCard(
                        rank = 1,
                        sourceBadge = leftBadge,
                        title = leftCardTitle,
                        artist = leftCardArtist,
                        artworkUrl = leftCardArt,
                        accentColor = accentColor,
                        onClick = {
                            if (topYtHero != null) {
                                ytClientController.playTrack(topYtHero)
                            } else if (topOpenHero != null) {
                                onPlayStreamTrack(topOpenHero.toTrack())
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )

                    val rightIsOpen = topOpenHero != null && (topYtHero != null || directTracks.size > 1)
                    val rightOpenTrack = if (topYtHero != null) topOpenHero else directTracks.getOrNull(1)
                    if (rightIsOpen && rightOpenTrack != null) {
                        UnifiedTopChartCard(
                            rank = 2,
                            sourceBadge = "Open",
                            title = rightOpenTrack.title,
                            artist = rightOpenTrack.artist,
                            artworkUrl = rightOpenTrack.artworkUrl.orEmpty(),
                            accentColor = accentColor,
                            onClick = { onPlayStreamTrack(rightOpenTrack.toTrack()) },
                            modifier = Modifier.weight(1f)
                        )
                    } else if (secondYtHero != null) {
                        UnifiedTopChartCard(
                            rank = 2,
                            sourceBadge = "YT",
                            title = secondYtHero.title,
                            artist = secondYtHero.artist,
                            artworkUrl = secondYtHero.artworkUrl,
                            accentColor = accentColor,
                            onClick = { ytClientController.playTrack(secondYtHero) },
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }

        // Mixed Unified Tracks List (Local + YT + Open with quiet origin pills)
        if (showUnifiedMixed) {
            val queryLower = activeQuery.trim().lowercase()
            val matchingLocal = (if (queryLower.isNotBlank()) {
                localTracks.filter {
                    it.title.lowercase().contains(queryLower) || it.artist.lowercase().contains(queryLower)
                }
            } else {
                localTracks
            }).distinctBy { it.id }.take(3)
            val mixedYt = ytCatalogResult.tracks.filter { it.videoId.isNotBlank() }.distinctBy { it.videoId }.drop(if (topYtHero != null) 1 else 0).take(8)
            val mixedJio = if (showJioSaavnCatalog) jioSaavnController.tracks.filter { it.songId.isNotBlank() }.distinctBy { it.songId }.take(12) else emptyList()
            val mixedOpen = directTracks.filter { it.id.isNotBlank() }.distinctBy { "${it.provider}_${it.id}" }.drop(if (topOpenHero != null) 1 else 0).take(8)
            val hasMixedRows = matchingLocal.isNotEmpty() || mixedYt.isNotEmpty() || mixedJio.isNotEmpty() || mixedOpen.isNotEmpty()

            if (hasMixedRows) {
                item(key = "unified_tracks_section_header") {
                    Text(
                        text = "Tracks",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = LiquidColors.TextPrimary,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
                // Interleave Local, YT, JioSaavn, and Open cleanly so everything lives in one system
                val maxLen = maxOf(matchingLocal.size, mixedYt.size, mixedJio.size, mixedOpen.size)
                for (i in 0 until maxLen) {
                    val localItem = matchingLocal.getOrNull(i)
                    if (localItem != null) {
                        item(key = "unified_local_${i}_${localItem.id}") {
                            UnifiedMixedTrackRow(
                                title = localItem.title,
                                artist = localItem.artist,
                                artworkModel = localItem.artworkUri,
                                sourceBadge = "Local",
                                isActive = currentTrackId == localItem.id,
                                accentColor = accentColor,
                                onClick = { onPlayStreamTrack(localItem) }
                            )
                        }
                    }
                    val ytItem = mixedYt.getOrNull(i)
                    if (ytItem != null) {
                        item(key = "unified_yt_${i}_${ytItem.videoId}") {
                            val activeVid = ytClientController.playbackState.currentTrack?.videoId
                            UnifiedMixedTrackRow(
                                title = ytItem.title,
                                artist = ytItem.artist,
                                artworkModel = ytItem.artworkUrl,
                                sourceBadge = "YT",
                                isActive = activeVid == ytItem.videoId,
                                accentColor = accentColor,
                                onClick = { ytClientController.playTrack(ytItem) }
                            )
                        }
                    }
                    val jioItem = mixedJio.getOrNull(i)
                    if (jioItem != null) {
                        item(key = "unified_jio_${i}_${jioItem.songId}") {
                            val activeJioId = jioSaavnController.playbackState.currentTrack?.songId
                            UnifiedMixedTrackRow(
                                title = jioItem.title,
                                artist = jioItem.artist,
                                artworkModel = jioItem.artworkUrl,
                                sourceBadge = "JioSaavn",
                                isActive = activeJioId == jioItem.songId,
                                accentColor = accentColor,
                                onClick = { jioSaavnController.playTrack(jioItem) }
                            )
                        }
                    }
                    val openItem = mixedOpen.getOrNull(i)
                    if (openItem != null) {
                        item(key = "unified_open_${i}_${openItem.provider}_${openItem.id}") {
                            val openTrackModel = remember(openItem.provider, openItem.id) { openItem.toTrack() }
                            UnifiedMixedTrackRow(
                                title = openItem.title,
                                artist = openItem.artist,
                                artworkModel = openItem.artworkUrl,
                                sourceBadge = "Open",
                                isActive = currentTrackId == openTrackModel.id,
                                accentColor = accentColor,
                                onClick = { onPlayStreamTrack(openTrackModel) }
                            )
                        }
                    }
                }
            }
        }

        if (selectedProvider == OpenCatalogProvider.JIO_SAAVN) {
            item(key = "jiosaavn_status_header") {
                JioSaavnStatusHeader(
                    blockedCount = jioSaavnController.blockedCount,
                    accentColor = accentColor,
                    onShieldClick = { jioSaavnController.showShieldInfo = true },
                    onRefreshClick = { jioSaavnController.catalogRefreshNonce += 1 }
                )
            }

            val jioFeed = jioSaavnController.exploreFeed
            val displayJioTracks = jioSaavnController.tracks.ifEmpty { jioFeed.topHits }

            if (jioFeed.topCharts.isNotEmpty()) {
                item(key = "jiosaavn_top_charts_shelf") {
                    JioSaavnPlaylistShelf(
                        title = "JioSaavn Top Charts",
                        subtitle = "Live chart playlists · Tap to explore & play",
                        playlists = jioFeed.topCharts,
                        accentColor = accentColor,
                        onSelectPlaylist = { pl ->
                            selectedJioPlaylist = pl
                            selectedJioPlaylistTracks = emptyList()
                            selectedJioPlaylistLoading = true
                            scope.launch {
                                val loaded = JioSaavnDomBridge.fetchPlaylistTracks(pl.playlistId)
                                selectedJioPlaylistTracks = loaded
                                if (loaded.isNotEmpty()) {
                                    jioSaavnController.mergeTracks(loaded, prioritizeIncoming = false)
                                }
                                selectedJioPlaylistLoading = false
                            }
                        }
                    )
                }
            }

            if (jioFeed.editorialPlaylists.isNotEmpty()) {
                item(key = "jiosaavn_editorial_playlists_shelf") {
                    JioSaavnPlaylistShelf(
                        title = "Curated & Custom Playlists",
                        subtitle = "Editorial & community playlists from JioSaavn",
                        playlists = jioFeed.editorialPlaylists,
                        accentColor = accentColor,
                        onSelectPlaylist = { pl ->
                            selectedJioPlaylist = pl
                            selectedJioPlaylistTracks = emptyList()
                            selectedJioPlaylistLoading = true
                            scope.launch {
                                val loaded = JioSaavnDomBridge.fetchPlaylistTracks(pl.playlistId)
                                selectedJioPlaylistTracks = loaded
                                if (loaded.isNotEmpty()) {
                                    jioSaavnController.mergeTracks(loaded, prioritizeIncoming = false)
                                }
                                selectedJioPlaylistLoading = false
                            }
                        }
                    )
                }
            }

            if (jioSaavnController.loading && displayJioTracks.isEmpty()) {
                item(key = "jiosaavn_loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = Color(0xFF2BC5B4))
                            Spacer(Modifier.height(12.dp))
                            val label = activeQuery.ifBlank { selectedQuickFilter.label }
                            Text("Loading $label on JioSaavn…", color = LiquidColors.TextSecondary)
                        }
                    }
                }
            } else if (displayJioTracks.isNotEmpty()) {
                item(key = "jiosaavn_top_hits_header") {
                    Text(
                        text = if (activeQuery.isBlank()) "Top Hits" else "JioSaavn Results",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = LiquidColors.TextPrimary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
                itemsIndexed(displayJioTracks.distinctBy { it.songId }, key = { idx, t -> "js_row_${idx}_${t.songId}" }) { _, jsTrack ->
                    val activeSid = jioSaavnController.playbackState.currentTrack?.songId
                    val trackModel = remember(jsTrack.songId) { jsTrack.toTrack() }
                    JioSaavnTrackRowCard(
                        track = jsTrack,
                        isSelected = activeSid == jsTrack.songId || currentTrackId == trackModel.id,
                        isPlaying = activeSid == jsTrack.songId && jioSaavnController.playbackState.isPlaying,
                        isLiked = trackModel.id in favoriteIds || jsTrack.songId in jioSaavnController.likedSongIds,
                        accentColor = accentColor,
                        onPlayClick = { jioSaavnController.playTrack(jsTrack) },
                        onLikeClick = {
                            jioSaavnController.toggleLike(jsTrack.songId)
                            onToggleFavorite?.invoke(trackModel)
                        },
                        onInfoClick = { jioSaavnController.infoTrack = jsTrack }
                    )
                }
            }
        } else if (selectedProvider == OpenCatalogProvider.YT_CLIENT) {
            item(key = "yt_client_status_header") {
                YtClientStatusHeader(
                    blockedCount = ytClientController.blockedCount,
                    accentColor = accentColor,
                    onShieldClick = { ytClientController.showShieldInfo = true },
                    onRefreshClick = { ytReloadTick++ }
                )
            }

            val displayYtTracks = ytCatalogResult.tracks.ifEmpty { ytClientController.tracks }
            if (ytCatalogLoading && displayYtTracks.isEmpty() && ytCatalogResult.chartFallbackItems.isEmpty()) {
                item(key = "yt_client_loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = accentColor)
                            Spacer(Modifier.height(12.dp))
                            val label = activeQuery.ifBlank { selectedQuickFilter.label }
                            Text("Finding $label songs…", color = LiquidColors.TextSecondary)
                        }
                    }
                }
            } else if (displayYtTracks.isNotEmpty()) {
                val richExplore = ytRichResult
                if (richExplore != null && (richExplore.artists.isNotEmpty() || richExplore.albums.isNotEmpty() || richExplore.playlists.isNotEmpty())) {
                    item(key = "yt_explore_rich_discovery") {
                        YtMusicRichDiscoveryShelves(
                            richResult = richExplore,
                            accentColor = accentColor,
                            onOpenArtist = { artist ->
                                activeYtEntity = YtEntityTarget.Artist(artist.browseId, artist.name, artist.artworkUrl)
                            },
                            onOpenAlbum = { album ->
                                activeYtEntity = YtEntityTarget.Collection(album.browseId, album.title, album.artworkUrl, isAlbum = true)
                            },
                            onOpenPlaylist = { pl ->
                                activeYtEntity = YtEntityTarget.Collection(pl.browseId, pl.title, pl.artworkUrl, isAlbum = false)
                            }
                        )
                    }
                }
                item(key = "yt_client_top_charts") {
                    YtClientTopChartsShelf(
                        tracks = displayYtTracks,
                        playingVideoId = ytClientController.playbackState.currentTrack?.videoId,
                        isPlaying = ytClientController.playbackState.isPlaying,
                        accentColor = accentColor,
                        onPlayTrack = { ytTrack -> ytClientController.playTrack(ytTrack) }
                    )
                }
                itemsIndexed(displayYtTracks.distinctBy { it.videoId }, key = { idx, t -> "yt_row_${idx}_${t.videoId}" }) { _, ytTrack ->
                    val activeVid = ytClientController.playbackState.currentTrack?.videoId
                    val trackModel = remember(ytTrack.videoId) { ytTrack.toTrack() }
                    YtClientTrackRowCard(
                        track = ytTrack,
                        isSelected = activeVid == ytTrack.videoId || currentTrackId == trackModel.id,
                        isPlaying = activeVid == ytTrack.videoId && ytClientController.playbackState.isPlaying,
                        isLiked = trackModel.id in favoriteIds || ytTrack.videoId in ytClientController.likedVideoIds,
                        accentColor = accentColor,
                        onPlayClick = { ytClientController.playTrack(ytTrack) },
                        onLikeClick = {
                            ytClientController.toggleLike(ytTrack.videoId)
                        },
                        onInfoClick = { ytClientController.infoTrack = ytTrack }
                    )
                }
                item(key = "yt_client_load_more_footer") {
                    LaunchedEffect(displayYtTracks.size, activeQuery, selectedQuickFilter.label) {
                        if (displayYtTracks.size in 1..200 && !ytLoadingMore && !ytCatalogLoading) {
                            // Auto-load next page smoothly when the user scrolls to the bottom
                            loadMoreYtTracks()
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (ytLoadingMore) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = accentColor,
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp
                                )
                                Text(
                                    text = "Loading more songs… (${displayYtTracks.size} loaded)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = LiquidColors.TextSecondary
                                )
                            }
                        } else {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(accentColor.copy(alpha = 0.20f))
                                    .tactilePress(pressedScale = 0.96f) { loadMoreYtTracks() }
                                    .padding(horizontal = 18.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = null,
                                    tint = accentColor,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Load More Songs (${displayYtTracks.size} loaded)",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = accentColor
                                )
                            }
                        }
                    }
                }
            } else if (ytCatalogResult.chartFallbackItems.isNotEmpty()) {
                itemsIndexed(ytCatalogResult.chartFallbackItems.distinctBy { "${it.rank}_${it.title}" }, key = { idx, e -> "yt_chart_${idx}_${e.rank}_${e.title}" }) { _, entry ->
                    CalmSurfaceCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .tactilePress(pressedScale = 0.985f) {
                                scope.launch {
                                    val matches = com.prathyushin.musicgallery.webshield.YtClientDomBridge.fetchCatalogViaHttp(
                                        query = "${entry.title} ${entry.artist}",
                                        quickFilterLabel = "Trending"
                                    )
                                    val first = matches.firstOrNull()
                                    if (first != null) {
                                        ytClientController.mergeTracks(matches, prioritizeIncoming = false)
                                        ytClientController.playTrack(first)
                                    } else {
                                        Toast.makeText(context, "Could not start track right now. Tap refresh to retry.", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            AsyncImage(
                                model = entry.artworkUrl,
                                contentDescription = entry.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(50.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color.White.copy(alpha = 0.08f))
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.title,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = LiquidColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${entry.artist} · Tap to play",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LiquidColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Play song",
                                tint = accentColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            } else {
                item(key = "yt_client_empty") {
                    CalmSurfaceCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "No songs loaded yet. Check your connection and tap refresh.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = LiquidColors.TextPrimary
                            )
                            Text(
                                text = "Tap to retry",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = accentColor,
                                modifier = Modifier.clickable { ytReloadTick++ }
                            )
                        }
                    }
                }
            }
        } else if (loading) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = accentColor)
                        Spacer(Modifier.height(12.dp))
                        val label = activeQuery.ifBlank { selectedQuickFilter.label }
                        Text("Finding $label ${selectedProvider.label.lowercase()}…", color = LiquidColors.TextSecondary)
                    }
                }
            }
        } else if (errorText != null) {
            item {
                CalmSurfaceCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = errorText.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = LiquidColors.TextPrimary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            setupCtaTab?.let { tabIdx ->
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(accentColor)
                                        .tactilePress(pressedScale = 0.95f) { onOpenStreamingHub(tabIdx) }
                                        .padding(horizontal = 14.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = when (tabIdx) {
                                            1 -> "Connect Server"
                                            2 -> "Add API / OAuth Key"
                                            3 -> "Open Plugin Manager"
                                            else -> "Open Sources Hub"
                                        },
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = LiquidColors.Background
                                    )
                                }
                            }
                            Text(
                                text = "Tap to retry",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = accentColor,
                                modifier = Modifier.clickable {
                                    loadCatalog(selectedCategory, activeQuery, selectedProvider, selectedQuickFilter)
                                }
                            )
                        }
                    }
                }
            }
        } else if (selectedProvider == OpenCatalogProvider.SELF_HOSTED ||
            selectedProvider == OpenCatalogProvider.SOUNDCLOUD ||
            selectedProvider == OpenCatalogProvider.PLUGINS
        ) {
            itemsIndexed(registryTracks.distinctBy { it.resolvedStableKey() }, key = { idx, t -> "reg_${idx}_${t.resolvedStableKey()}" }) { _, rTrack ->
                val isPlayingThis = currentTrackId == rTrack.id
                val durationLabel = remember(rTrack.durationMs) { formatCatalogDuration(rTrack.durationMs) }
                CalmSurfaceCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .tactilePress(pressedScale = 0.985f) { onPlayStreamTrack(rTrack) },
                    shape = RoundedCornerShape(22.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(accentColor.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!rTrack.artworkUri.isNullOrBlank()) {
                                AsyncImage(
                                    model = rTrack.artworkUri,
                                    contentDescription = rTrack.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(Icons.Rounded.LibraryMusic, null, tint = accentColor, modifier = Modifier.size(22.dp))
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = rTrack.title,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (isPlayingThis) accentColor else LiquidColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = listOfNotNull(
                                    rTrack.artist.takeIf { it.isNotBlank() },
                                    rTrack.folderName.takeIf { it.isNotBlank() },
                                    durationLabel.takeIf { it.isNotBlank() }
                                ).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = LiquidColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(if (isPlayingThis) accentColor else accentColor.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Play",
                                tint = if (isPlayingThis) LiquidColors.Background else accentColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        } else if (selectedProvider != OpenCatalogProvider.ARCHIVE && !(selectedProvider == OpenCatalogProvider.SONGS && unifiedChip != "Open")) {
            val activeDownloads = downloadTasks.filter { it.status != OfflineDownloadStatus.COMPLETED }
            if (activeDownloads.isNotEmpty()) {
                item(key = "open_active_downloads_banner") {
                    val currentDl = activeDownloads.firstOrNull { it.status == OfflineDownloadStatus.DOWNLOADING }
                        ?: activeDownloads.firstOrNull() ?: return@item
                    CalmSurfaceCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenDownloads() },
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${activeDownloads.size} in Download Queue · ${currentDl.track.title}",
                                    color = LiquidColors.TextPrimary,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "View",
                                    color = accentColor,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                                )
                            }
                            if (currentDl.status == OfflineDownloadStatus.DOWNLOADING) {
                                LinearProgressIndicator(
                                    progress = { currentDl.progress.coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(3.dp)
                                        .clip(RoundedCornerShape(3.dp)),
                                    color = accentColor,
                                    trackColor = LiquidColors.TextSecondary.copy(alpha = 0.16f)
                                )
                            }
                        }
                    }
                }
            }
            if (selectedProvider == OpenCatalogProvider.SONGS && directTracks.isNotEmpty()) {
                val availableSources = listOf("All Sources") + directTracks
                    .map { OfflineDownloadManager.normalizeSourceBadge(it.provider) }
                    .distinct()
                    .sorted()
                if (availableSources.size > 2) {
                    item(key = "open_source_filter_row") {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            itemsIndexed(availableSources.distinct(), key = { idx, s -> "src_filter_${idx}_$s" }) { _, srcLabel ->
                                val selected = selectedSourceBadgeFilter == srcLabel
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(
                                            if (selected) accentColor.copy(alpha = 0.22f)
                                            else Color.White.copy(alpha = 0.06f)
                                        )
                                        .clickable { selectedSourceBadgeFilter = srcLabel }
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = srcLabel,
                                        color = if (selected) accentColor else LiquidColors.TextSecondary,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
            val isLiveRadioProvider = selectedProvider == OpenCatalogProvider.LIVE_RADIO ||
                selectedProvider == OpenCatalogProvider.SOMAFM
            val visibleDirectTracks = directTracks
                .distinctBy { "${it.provider}_${it.id}" }
                .filter { ct ->
                    StreamingQualityFilter.isEligibleStreamingTrack(
                        track = ct,
                        allowUnknownDuration = isLiveRadioProvider
                    ) && (
                        selectedProvider != OpenCatalogProvider.SONGS ||
                            selectedSourceBadgeFilter == "All Sources" ||
                            OfflineDownloadManager.normalizeSourceBadge(ct.provider) == selectedSourceBadgeFilter
                    )
                }
            if (selectedProvider == OpenCatalogProvider.SONGS && featuredAlbums.isNotEmpty()) {
                item(key = "open_full_albums_header") {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Full Albums & Soundtracks",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = LiquidColors.TextPrimary
                        )
                        Text(
                            text = "Complete open-license albums & film soundtracks ready to stream or save",
                            style = MaterialTheme.typography.bodySmall,
                            color = LiquidColors.TextSecondary
                        )
                    }
                }
                item(key = "open_full_albums_rail") {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        itemsIndexed(featuredAlbums.distinctBy { it.albumId }, key = { idx, a -> "open_album_${idx}_${a.albumId}" }) { _, album ->
                            CalmSurfaceCard(
                                modifier = Modifier
                                    .width(164.dp)
                                    .clickable { selectedAlbumDialog = album },
                                shape = RoundedCornerShape(18.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(140.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(Color.White.copy(alpha = 0.08f))
                                    ) {
                                        AsyncImage(
                                            model = album.artworkUrl,
                                            contentDescription = album.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopStart)
                                                .padding(6.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(Color.Black.copy(alpha = 0.65f))
                                                .padding(horizontal = 7.dp, vertical = 3.dp)
                                        ) {
                                            Text(
                                                text = if (album.isSoundtrack) "Soundtrack" else "${album.trackCount} tracks",
                                                color = Color.White,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                ),
                                                maxLines = 1
                                            )
                                        }
                                    }
                                    Text(
                                        text = album.title,
                                        color = LiquidColors.TextPrimary,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = album.artist,
                                        color = LiquidColors.TextSecondary,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${album.sourceBadge} · ${album.trackCount} tracks",
                                        color = accentColor,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
            val clusteredDirect = OriginalTrackVerifier.clusterByOriginal(visibleDirectTracks)
            itemsIndexed(clusteredDirect.distinctBy { "${it.primaryTrack.provider}_${it.primaryTrack.id}" }, key = { idx, c -> "dir_${idx}_${c.primaryTrack.provider}_${c.primaryTrack.id}" }) { _, cluster ->
                val catTrack = cluster.primaryTrack
                val trackObj = remember(catTrack) { catTrack.toTrack() }
                val isPlayingThis = currentTrackId == trackObj.id
                val pillColor = if (catTrack.downloadAllowed) TurquoiseSea else ElectricCobalt
                val durationLabel = remember(catTrack.durationMs) { formatCatalogDuration(catTrack.durationMs) }
                val pillLabel = when {
                    durationLabel.isNotEmpty() -> durationLabel
                    catTrack.downloadAllowed -> "Offline Ready"
                    else -> "Live Stream"
                }

                CalmSurfaceCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateItem(
                            fadeInSpec = tween(220),
                            placementSpec = MotionCraft.Springs.smooth()
                        )
                        .tactilePress(pressedScale = 0.975f) {
                            freshnessEngine.recordPlayedTrack(trackObj)
                            val siblingList = directTracks.map { it.toTrack() }
                            val idx = siblingList.indexOfFirst { it.id == trackObj.id }
                            if (onPlayStreamQueue != null && siblingList.size > 1 && idx >= 0) {
                                onPlayStreamQueue(siblingList, idx)
                            } else {
                                onPlayStreamTrack(trackObj)
                            }
                        },
                    shape = RoundedCornerShape(22.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0x28FFFFFF)),
                            contentAlignment = Alignment.Center
                        ) {
                            AsyncImage(
                                model = catTrack.artworkUrl,
                                contentDescription = catTrack.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = catTrack.title,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (isPlayingThis) accentColor else LiquidColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = catTrack.artist,
                                style = MaterialTheme.typography.bodySmall,
                                color = LiquidColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(top = 2.dp)
                            ) {
                                val sourceBadge = OfflineDownloadManager.normalizeSourceBadge(catTrack.provider)
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(accentColor.copy(alpha = 0.16f))
                                        .clickable { attributionTrack = catTrack }
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = sourceBadge,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = accentColor,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(pillColor.copy(alpha = 0.16f))
                                        .clickable { attributionTrack = catTrack }
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = pillLabel,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = pillColor,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (cluster.originalityTier == TrackOriginalityTier.VERIFIED_ORIGINAL) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(Color(0xFF4ADE80).copy(alpha = 0.16f))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = "Original",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = Color(0xFF4ADE80),
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                                if (cluster.alternateCount > 0) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(Color.White.copy(alpha = 0.10f))
                                            .clickable { versionsClusterDialog = cluster }
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = "+${cluster.alternateCount} versions",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = LiquidColors.TextPrimary,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                } else {
                                    Text(
                                        text = catTrack.licenseBadge,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LiquidColors.TextMuted,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.clickable { attributionTrack = catTrack }
                                    )
                                }
                            }
                        }
                        val isLiked = trackObj.id in favoriteIds
                        if (onToggleFavorite != null) {
                            IconButton(
                                onClick = {
                                    if (!isLiked) freshnessEngine.recordLikedTrack(trackObj)
                                    onToggleFavorite(trackObj)
                                }
                            ) {
                                Icon(
                                    imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                    contentDescription = if (isLiked) "Unlike track" else "Like track",
                                    tint = if (isLiked) accentColor else LiquidColors.TextSecondary
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .clickable { attributionTrack = catTrack },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Info,
                                    contentDescription = "License & Attribution",
                                    tint = LiquidColors.TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            if (catTrack.downloadAllowed) {
                                val dlTask = downloadTasks.firstOrNull {
                                    it.taskId == OfflineDownloadManager.taskIdFor(trackObj)
                                }
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            if (dlTask?.status == OfflineDownloadStatus.COMPLETED) {
                                                onOpenDownloads()
                                            } else {
                                                onDownloadStreamTrack(trackObj)
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    when (dlTask?.status) {
                                        OfflineDownloadStatus.COMPLETED -> {
                                            Icon(
                                                imageVector = Icons.Rounded.CheckCircle,
                                                contentDescription = "Downloaded offline",
                                                tint = Color(0xFF4ADE80),
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        OfflineDownloadStatus.DOWNLOADING,
                                        OfflineDownloadStatus.QUEUED,
                                        OfflineDownloadStatus.WAITING_WIFI -> {
                                            CircularProgressIndicator(
                                                progress = { dlTask.progress.coerceIn(0.08f, 1f) },
                                                modifier = Modifier.size(18.dp),
                                                strokeWidth = 2.dp,
                                                color = TurquoiseSea
                                            )
                                        }
                                        else -> {
                                            Icon(
                                                imageVector = Icons.Rounded.Download,
                                                contentDescription = "Save offline",
                                                tint = TurquoiseSea,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(accentColor),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = "Stream",
                                    tint = LiquidColors.Background,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        } else {
            itemsIndexed(items.distinctBy { it.identifier }, key = { idx, it -> "arc_${idx}_${it.identifier}" }) { _, item ->
                val expectedId = remember(item.identifier) { OpenMusicCatalog.deterministicStreamId(item.identifier) }
                val isPlayingThis = currentTrackId == expectedId
                val isResolving = resolvingId == item.identifier
                val isDownloading = downloadingId == item.identifier

                CalmSurfaceCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateItem(
                            fadeInSpec = tween(220),
                            placementSpec = MotionCraft.Springs.smooth()
                        )
                        .tactilePress(pressedScale = 0.975f, enabled = !isResolving) {
                            resolvingId = item.identifier
                            scope.launch {
                                OpenMusicCatalog.resolvePlayableTrack(item)
                                    .onSuccess { track -> onPlayStreamTrack(track) }
                                    .onFailure { err -> errorText = "Stream unavailable: ${err.message}" }
                                resolvingId = null
                            }
                        },
                    shape = RoundedCornerShape(22.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0x28FFFFFF)),
                            contentAlignment = Alignment.Center
                        ) {
                            AsyncImage(
                                model = item.artworkUrl,
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (isPlayingThis) accentColor else LiquidColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = item.creator,
                                style = MaterialTheme.typography.bodySmall,
                                color = LiquidColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(top = 2.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(TurquoiseSea.copy(alpha = 0.16f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "Offline Ready",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = TurquoiseSea,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = item.licenseBadge,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LiquidColors.TextMuted,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        val key = "${selectedProvider.name}:${item.identifier}"
                                        reportStore.hideItem(key)
                                        hiddenKeys = reportStore.getHiddenIds()
                                        items = items.filterNot { it.identifier == item.identifier }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.VisibilityOff,
                                    contentDescription = "Hide / Report licensing issue",
                                    tint = LiquidColors.TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .clickable(enabled = !isDownloading) {
                                        downloadingId = item.identifier
                                        scope.launch {
                                            OpenMusicCatalog.resolvePlayableTrack(item)
                                                .onSuccess { track -> onDownloadStreamTrack(track) }
                                            downloadingId = null
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                if (isDownloading) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = TurquoiseSea)
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Download,
                                        contentDescription = "Save offline",
                                        tint = TurquoiseSea,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(accentColor),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isResolving) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = LiquidColors.Background
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = "Stream",
                                        tint = LiquidColors.Background,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        if (loadingMore) {
            item(key = "endless_loading_footer") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 18.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(
                        color = accentColor,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "Loading more tracks…",
                        style = MaterialTheme.typography.labelMedium,
                        color = LiquidColors.TextSecondary,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        if (selectedProvider == OpenCatalogProvider.ARCHIVE && !loading && items.isNotEmpty() && currentPage == 1) {
            item {
                CulturalArchivesSection(accentColor = accentColor)
            }
        }
    }

        // Standalone fallback mini-player only when OpenMusicScreen is used outside MainActivity
        if (!isYtHostedExternally) YtClientMiniPlayer(
            playbackState = ytClientController.playbackState,
            isLiked = ytClientController.playbackState.currentTrack?.videoId in ytClientController.likedVideoIds,
            accentColor = accentColor,
            onTogglePlayPause = { ytClientController.togglePlayPause() },
            onNext = { ytClientController.playNext() },
            onLike = {
                ytClientController.playbackState.currentTrack?.videoId?.let { ytClientController.toggleLike(it) }
            },
            onClose = { ytClientController.stopPlayback() },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 104.dp)
        )
    }
}

@Composable
private fun PublicChartsShelf(
    selectedRegion: PublicChartRegion,
    orderedRegions: List<PublicChartRegion>,
    enrichedEntries: List<EnrichedChartEntry>,
    forYourVibeEnabled: Boolean,
    onToggleForYourVibe: () -> Unit,
    loading: Boolean,
    resolvingRank: Int?,
    accentColor: Color,
    onSelectRegion: (PublicChartRegion) -> Unit,
    onTapEntry: (PublicChartEntry) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "Top Charts",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = LiquidColors.TextPrimary
                )
                Text(
                    text = if (forYourVibeEnabled) {
                        "Picked for your taste right now · tap to play"
                    } else {
                        "Popular songs right now · tap any song to play"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = LiquidColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val vibeBg by animateColorAsState(
                    targetValue = if (forYourVibeEnabled) accentColor.copy(alpha = 0.24f) else Color(0x1EFFFFFF),
                    animationSpec = MotionCraft.Springs.snappy(),
                    label = "vibeToggleBg"
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(vibeBg)
                        .tactilePress(pressedScale = 0.94f) { onToggleForYourVibe() }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = if (forYourVibeEnabled) "✦ For Your Vibe" else "Chart Order",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (forYourVibeEnabled) accentColor else LiquidColors.TextSecondary
                    )
                }
                if (loading && enrichedEntries.isNotEmpty()) {
                    CircularProgressIndicator(
                        color = accentColor,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(orderedRegions, key = { idx, r -> "regn_${idx}_${r.name}" }) { _, region ->
                val selected = region == selectedRegion
                val chipBg by animateColorAsState(
                    targetValue = if (selected) accentColor else Color(0x1EFFFFFF),
                    animationSpec = MotionCraft.Springs.snappy(),
                    label = "chartRegionBg"
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(chipBg)
                        .tactilePress(pressedScale = 0.94f) { onSelectRegion(region) }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = region.label,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = if (selected) LiquidColors.Background else LiquidColors.TextPrimary
                    )
                }
            }
        }

        if (loading && enrichedEntries.isEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(
                    color = accentColor,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Loading ${selectedRegion.label} Top Charts…",
                    style = MaterialTheme.typography.bodySmall,
                    color = LiquidColors.TextSecondary
                )
            }
        } else if (enrichedEntries.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                itemsIndexed(enrichedEntries.distinctBy { "${it.entry.rank}_${it.entry.title}" }, key = { idx, e -> "enr_${idx}_${selectedRegion.name}_${e.entry.rank}" }) { _, item ->
                    val entry = item.entry
                    val isResolving = resolvingRank == entry.rank
                    CalmSurfaceCard(
                        modifier = Modifier
                            .width(152.dp)
                            .tactilePress(pressedScale = 0.96f) { onTapEntry(entry) },
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(126.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0x26FFFFFF))
                            ) {
                                if (entry.artworkUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = entry.artworkUrl,
                                        contentDescription = entry.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.LibraryMusic,
                                            contentDescription = null,
                                            tint = accentColor,
                                            modifier = Modifier.size(32.dp)
                                        )
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(6.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0xB80A0F14))
                                        .padding(horizontal = 7.dp, vertical = 3.dp)
                                ) {
                                    val durLabel = formatCatalogDuration(entry.durationMs)
                                    Text(
                                        text = if (durLabel.isNotBlank()) "#${entry.rank} · $durLabel" else "#${entry.rank}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = Color.White
                                    )
                                }

                                if (!item.velocityLabel.isNullOrBlank()) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(6.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(
                                                if (item.velocityLabel.startsWith("▲")) Color(0xCC16A34A)
                                                else Color(0xCC2563EB)
                                            )
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = item.velocityLabel,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 10.sp
                                            ),
                                            color = Color.White
                                        )
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(6.dp)
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(accentColor),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isResolving) {
                                        CircularProgressIndicator(
                                            color = LiquidColors.Background,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.PlayArrow,
                                            contentDescription = "Play ${entry.title}",
                                            tint = LiquidColors.Background,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = entry.title,
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = LiquidColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = entry.artist,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LiquidColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (!item.vibeMatchLabel.isNullOrBlank()) {
                                    Text(
                                        text = "✦ ${item.vibeMatchLabel}",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 10.sp
                                        ),
                                        color = if (item.isHighVibeMatch) accentColor else LiquidColors.TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}


@Composable
private fun UnifiedTopChartCard(
    rank: Int,
    sourceBadge: String,
    title: String,
    artist: String,
    artworkUrl: String,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .tactilePress(pressedScale = 0.96f, onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(18.dp))
                .background(Color.White.copy(alpha = 0.06f))
        ) {
            AsyncImage(
                model = artworkUrl.ifBlank { null },
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            // Subtle rank + origin pills in top-left
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xC40A100D))
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "#$rank",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color.White
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0x9E0A100D))
                        .border(0.5.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = sourceBadge,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                        color = Color.White.copy(alpha = 0.92f)
                    )
                }
            }
            // Soft translucent play button in bottom-right
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(10.dp)
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color(0xB818221D))
                    .border(0.75.dp, Color.White.copy(alpha = 0.24f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Play $title",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = LiquidColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = artist.ifBlank { "Music Gallery" },
            style = MaterialTheme.typography.bodySmall,
            color = LiquidColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun UnifiedMixedTrackRow(
    title: String,
    artist: String,
    artworkModel: Any?,
    sourceBadge: String,
    isActive: Boolean,
    accentColor: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (isActive) accentColor.copy(alpha = 0.10f) else Color.Transparent)
            .tactilePress(pressedScale = 0.985f, onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(50.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color.White.copy(alpha = 0.07f)),
            contentAlignment = Alignment.Center
        ) {
            AsyncImage(
                model = artworkModel,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium
                ),
                color = if (isActive) accentColor else LiquidColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = artist.ifBlank { "Music Gallery" },
                style = MaterialTheme.typography.bodySmall,
                color = LiquidColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(Color.White.copy(alpha = 0.06f))
                .border(0.6.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(10.dp))
                .padding(horizontal = 9.dp, vertical = 4.dp)
        ) {
            Text(
                text = sourceBadge,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                color = LiquidColors.TextSecondary
            )
        }
    }
}


@Composable
private fun PublicPlaylistsShelf(
    playlists: List<PublicPlaylistSummary>,
    loading: Boolean,
    accentColor: Color,
    onOpenPlaylist: (PublicPlaylistSummary) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "Public Playlists",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = LiquidColors.TextPrimary
                )
                Text(
                    text = "Curated public collections · cached for instant playback",
                    style = MaterialTheme.typography.bodySmall,
                    color = LiquidColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (loading && playlists.isNotEmpty()) {
                CircularProgressIndicator(
                    color = accentColor,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        if (loading && playlists.isEmpty()) {
            Row(
                modifier = Modifier.padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(
                    color = accentColor,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Fetching public playlists…",
                    style = MaterialTheme.typography.bodySmall,
                    color = LiquidColors.TextSecondary
                )
            }
        } else if (playlists.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                itemsIndexed(playlists.distinctBy { it.id }, key = { idx, p -> "pubpl_${idx}_${p.id}" }) { _, playlist ->
                    CalmSurfaceCard(
                        modifier = Modifier
                            .width(156.dp)
                            .tactilePress(pressedScale = 0.96f) { onOpenPlaylist(playlist) },
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(132.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0x26FFFFFF))
                            ) {
                                if (playlist.artworkUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = playlist.artworkUrl,
                                        contentDescription = playlist.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.LibraryMusic,
                                            contentDescription = null,
                                            tint = accentColor,
                                            modifier = Modifier.size(32.dp)
                                        )
                                    }
                                }
                                if (playlist.trackCount > 0) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(6.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color(0xB80A0F14))
                                            .padding(horizontal = 7.dp, vertical = 3.dp)
                                    ) {
                                        Text(
                                            text = "${playlist.trackCount} tracks",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = Color.White
                                        )
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(6.dp)
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(accentColor),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = "Open ${playlist.title}",
                                        tint = LiquidColors.Background,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = playlist.title,
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = LiquidColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = playlist.curator,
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
        }
    }
}

@Composable
private fun PublicPlaylistDetailDialog(
    playlist: PublicPlaylistSummary,
    tracks: List<PublicChartEntry>,
    loading: Boolean,
    resolvingRank: Int?,
    accentColor: Color,
    onDismiss: () -> Unit,
    onPlayAll: () -> Unit,
    onTapTrack: (PublicChartEntry) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0x26FFFFFF))
                ) {
                    if (playlist.artworkUrl.isNotBlank()) {
                        AsyncImage(
                            model = playlist.artworkUrl,
                            contentDescription = playlist.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.LibraryMusic,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(24.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = playlist.title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${playlist.curator} · ${if (tracks.isNotEmpty()) tracks.size else playlist.trackCount} tracks",
                        style = MaterialTheme.typography.labelSmall,
                        color = LiquidColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        text = {
            if (loading && tracks.isEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 20.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(color = accentColor, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("Loading playlist tracks…", style = MaterialTheme.typography.bodySmall)
                }
            } else if (tracks.isEmpty()) {
                Text(
                    text = "No playable tracks loaded for this playlist right now.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LiquidColors.TextSecondary
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(320.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    itemsIndexed(tracks.distinctBy { "${it.rank}_${it.title}" }, key = { idx, e -> "pltrk_${idx}_${e.rank}_${e.title}" }) { _, entry ->
                        val isResolving = resolvingRank == entry.rank
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.White.copy(alpha = 0.05f))
                                .clickable { onTapTrack(entry) }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "${entry.rank}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = LiquidColors.TextSecondary,
                                modifier = Modifier.width(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.title,
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = LiquidColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = entry.artist,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LiquidColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (isResolving) {
                                CircularProgressIndicator(color = accentColor, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = "Play ${entry.title}",
                                    tint = accentColor,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (tracks.isNotEmpty()) {
                TextButton(onClick = onPlayAll) {
                    Text("Play All", color = accentColor, fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}
