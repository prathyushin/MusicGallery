package com.prathyushin.musicgallery.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import com.prathyushin.musicgallery.data.ElasticFuzzySearchEngine
import com.prathyushin.musicgallery.data.FreeMusicMegaAggregator
import com.prathyushin.musicgallery.data.LegalCatalogTrack
import com.prathyushin.musicgallery.data.plugins.PluginStore
import com.prathyushin.musicgallery.data.sources.MusicSourceRegistry
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.coroutineScope
import com.prathyushin.musicgallery.data.LibriVoxCatalogClient
import com.prathyushin.musicgallery.data.LyricsRepository
import com.prathyushin.musicgallery.data.LyricsSearchHit
import com.prathyushin.musicgallery.data.OpenverseAudioClient
import com.prathyushin.musicgallery.data.RadioBrowserClient
import com.prathyushin.musicgallery.data.RadioStation
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.ui.LiquidColors
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import com.prathyushin.musicgallery.ui.components.CalmSurfaceCard
import com.prathyushin.musicgallery.ui.components.FindCleanOriginalSheet
import com.prathyushin.musicgallery.data.SearchSection
import com.prathyushin.musicgallery.data.SmartSearchResult
import com.prathyushin.musicgallery.data.SmartSearchSuggestionEngine
import com.prathyushin.musicgallery.ui.components.SmartSearchDropdown
import com.prathyushin.musicgallery.ui.components.TrackRow
import com.prathyushin.musicgallery.ui.components.formatDuration
import com.prathyushin.musicgallery.ui.motion.elasticOverscroll
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import com.prathyushin.musicgallery.webshield.JioSaavnDomBridge
import com.prathyushin.musicgallery.webshield.JioSaavnTrack
import com.prathyushin.musicgallery.webshield.YtClientDomBridge
import com.prathyushin.musicgallery.webshield.YtClientTrack
import com.prathyushin.musicgallery.webshield.YtMusicRichCatalogEngine
import com.prathyushin.musicgallery.webshield.YtMusicRichSearchResult

private val SearchTurquoise = Color(0xFF64DBE8)
private val SearchFlushOrange = Color(0xFFFF6D04)

private enum class SearchScope(val label: String) {
    ALL("All"),
    LOCAL("Local"),
    ALBUMS("Albums"),
    PLAYLISTS("Playlists"),
    STREAMING("Streaming"),
    SERVERS("My Server"),
    PLUGINS("Plugins"),
    LIVE_RADIO("Live Radio"),
    AUDIOBOOKS("Audiobooks")
}

private enum class LanguageFilter(val label: String, val queryHint: String) {
    ALL("All", ""),
    MALAYALAM("Malayalam", "malayalam"),
    HINDI("Hindi", "hindi"),
    TAMIL("Tamil", "tamil"),
    TELUGU("Telugu", "telugu"),
    CARNATIC("Carnatic", "carnatic"),
    HINDUSTANI("Hindustani", "hindustani"),
    ENGLISH("English", "english")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    query: String,
    onQueryChange: (String) -> Unit,
    tracks: List<Track>,
    currentTrackId: Long?,
    favorites: Set<Long>,
    onPlayTracks: (List<Track>, Int) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onStartRadio: (Track) -> Unit = {},
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onInspectTrack: (Track) -> Unit = {},
    onChangeTrackArtwork: (Track) -> Unit = {},
    onPlayTrackAtTimestamp: ((Track, Long) -> Unit)? = null,
    onPlayStreamTrack: ((Track) -> Unit)? = null,
    onOpenStreamingHub: ((Int) -> Unit)? = null,
    onSearchTracks: ((String) -> List<Track>)? = null,
    showYtClientCatalog: Boolean = false,
    onPlayYtClientTrack: ((YtClientTrack) -> Unit)? = null,
    onSeedYtPool: ((List<YtClientTrack>) -> Unit)? = null,
    showJioSaavnCatalog: Boolean = false,
    onPlayJioSaavnTrack: ((JioSaavnTrack) -> Unit)? = null,
    onSeedJioSaavnPool: ((List<JioSaavnTrack>) -> Unit)? = null,
    playlistNames: List<String> = emptyList(),
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedScope by remember { mutableStateOf(SearchScope.ALL) }
    var selectedLang by remember { mutableStateOf(LanguageFilter.ALL) }
    var lyricHits by remember { mutableStateOf<List<LyricsSearchHit>>(emptyList()) }
    var onlineRadioHits by remember { mutableStateOf<List<RadioStation>>(emptyList()) }
    var onlineOpenHits by remember { mutableStateOf<List<LegalCatalogTrack>>(emptyList()) }
    var registryStreamHits by remember { mutableStateOf<List<Track>>(emptyList()) }
    var ytStreamHits by remember { mutableStateOf<List<YtClientTrack>>(emptyList()) }
    var ytRichResult by remember { mutableStateOf<YtMusicRichSearchResult?>(null) }
    var activeYtEntity by remember { mutableStateOf<YtEntityTarget?>(null) }
    var jioSaavnHits by remember { mutableStateOf<List<JioSaavnTrack>>(emptyList()) }
    var ytContinuationToken by remember { mutableStateOf<String?>(null) }
    var ytPageIndex by remember { mutableStateOf(1) }
    var ytLoadingMore by remember { mutableStateOf(false) }
    var ytSuggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    var smartSearchResult by remember { mutableStateOf(SmartSearchResult(originalQuery = "")) }
    var dropdownDismissed by remember { mutableStateOf(true) }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val dismissSearchDropdown: () -> Unit = {
        dropdownDismissed = true
        focusManager.clearFocus()
        keyboardController?.hide()
    }
    val searchScope = rememberCoroutineScope()
    var loadingOnline by remember { mutableStateOf(false) }
    var cleanOriginalTarget by remember { mutableStateOf<Track?>(null) }

    val effectiveQuery = remember(query, selectedLang) {
        val base = query.trim()
        when {
            base.isNotEmpty() && selectedLang != LanguageFilter.ALL -> "$base ${selectedLang.queryHint}"
            base.isNotEmpty() -> base
            selectedLang != LanguageFilter.ALL -> selectedLang.queryHint
            else -> ""
        }
    }

    LaunchedEffect(effectiveQuery, tracks.size, selectedScope) {
        if (effectiveQuery.length < 3 || (selectedScope != SearchScope.ALL && selectedScope != SearchScope.LOCAL)) {
            lyricHits = emptyList()
            return@LaunchedEffect
        }
        delay(260L)
        lyricHits = try {
            withContext(Dispatchers.IO) {
                LyricsRepository.searchOfflineLyrics(context, effectiveQuery, tracks)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            emptyList()
        }
    }

    LaunchedEffect(effectiveQuery, selectedScope) {
        if (effectiveQuery.length < 2 || selectedScope == SearchScope.LOCAL) {
            onlineRadioHits = emptyList()
            onlineOpenHits = emptyList()
            registryStreamHits = emptyList()
            ytStreamHits = emptyList()
            ytRichResult = null
            jioSaavnHits = emptyList()
            ytContinuationToken = null
            ytPageIndex = 1
            loadingOnline = false
            return@LaunchedEffect
        }
        loadingOnline = true
        delay(280L)
        runCatching { withContext(Dispatchers.IO) { PluginStore(context).syncEnabledPluginsToRegistry() } }
        onlineRadioHits = emptyList()
        onlineOpenHits = emptyList()
        registryStreamHits = emptyList()
        ytStreamHits = emptyList()
        jioSaavnHits = emptyList()
        ytContinuationToken = null
        ytPageIndex = 1
        // Elasticsearch-style typo recovery for online providers (e.g. "veliever" -> "Believer")
        val onlineQuery = smartSearchResult.didYouMean
            ?.takeIf { it.isNotBlank() && !it.equals(effectiveQuery, ignoreCase = true) }
            ?: effectiveQuery
        coroutineScope {
            // Stream each online source into the UI as soon as IT finishes (no waiting for the slowest server)
            val radioJob = async {
                if (selectedScope == SearchScope.ALL || selectedScope == SearchScope.LIVE_RADIO) {
                    val hits = withTimeoutOrNull(3_200L) {
                        RadioBrowserClient.searchStations(query = onlineQuery, limit = 6)
                            .getOrDefault(emptyList())
                    }.orEmpty()
                    onlineRadioHits = hits
                }
            }
            val openJob = async {
                when (selectedScope) {
                    SearchScope.ALL, SearchScope.STREAMING -> {
                        FreeMusicMegaAggregator.fetchUnifiedPageProgressive(
                            query = onlineQuery,
                            pageIndex = 1,
                            limitPerSource = 6,
                            onPartial = { partial ->
                                if (partial.isNotEmpty()) onlineOpenHits = partial
                            }
                        )
                    }
                    SearchScope.AUDIOBOOKS -> {
                        onlineOpenHits = withTimeoutOrNull(3_500L) {
                            LibriVoxCatalogClient.searchAudiobooks(onlineQuery, limit = 8)
                                .getOrDefault(emptyList())
                        }.orEmpty()
                    }
                    else -> Unit
                }
            }
            val registryJob = async {
                val providers = when (selectedScope) {
                    SearchScope.ALL, SearchScope.STREAMING ->
                        MusicSourceRegistry.allProviders().filter { it.sourceId != "audius" }
                    SearchScope.SERVERS ->
                        listOfNotNull(
                            MusicSourceRegistry.get("opensubsonic"),
                            MusicSourceRegistry.get("jellyfin")
                        )
                    SearchScope.PLUGINS ->
                        MusicSourceRegistry.allProviders().filter { it.sourceId.startsWith("plugin:") }
                    else -> emptyList()
                }
                if (providers.isNotEmpty()) {
                    val limitEach = if (selectedScope == SearchScope.ALL || selectedScope == SearchScope.STREAMING) 5 else 12
                    val hits = providers.map { provider ->
                        async {
                            withTimeoutOrNull(3_000L) {
                                provider.search(context, onlineQuery, limitEach).getOrNull().orEmpty()
                            }.orEmpty()
                        }
                    }.awaitAll().flatten().distinctBy { it.resolvedStableKey() }
                    registryStreamHits = hits
                }
            }
            val ytJob = async {
                if (showYtClientCatalog && (selectedScope == SearchScope.ALL || selectedScope == SearchScope.STREAMING)) {
                    val page = withTimeoutOrNull(6_500L) {
                        YtClientDomBridge.fetchCatalogPage(
                            query = onlineQuery,
                            quickFilterLabel = "",
                            continuationToken = null,
                            pageIndex = 1
                        )
                    }
                    if (page != null) {
                        ytStreamHits = page.tracks
                        ytContinuationToken = page.continuationToken
                    }
                }
            }
            val ytRichJob = async {
                if (showYtClientCatalog && (selectedScope == SearchScope.ALL || selectedScope == SearchScope.STREAMING)) {
                    ytRichResult = withTimeoutOrNull(7_000L) {
                        YtMusicRichCatalogEngine.searchRich(onlineQuery)
                    }
                } else {
                    ytRichResult = null
                }
            }
            val jioJob = async {
                if (showJioSaavnCatalog && (selectedScope == SearchScope.ALL || selectedScope == SearchScope.STREAMING)) {
                    val fetched = withTimeoutOrNull(6_500L) {
                        JioSaavnDomBridge.fetchSearchTracks(query = onlineQuery, quickFilterLabel = "")
                    }
                    if (fetched != null) {
                        jioSaavnHits = fetched
                    }
                } else {
                    jioSaavnHits = emptyList()
                }
            }
            listOf(radioJob, openJob, registryJob, ytJob, ytRichJob, jioJob).awaitAll()
        }
        loadingOnline = false
    }

    val cachedLocalAlbums = remember(tracks) {
        tracks.asSequence()
            .map { it.album }
            .filter { it.isNotBlank() && !it.equals("Unknown Album", true) }
            .distinct()
            .take(500)
            .toList()
    }

    LaunchedEffect(query, selectedScope, tracks.size, playlistNames.size) {
        val q = query.trim()
        val section = when (selectedScope) {
            SearchScope.ALBUMS -> SearchSection.ALBUM
            SearchScope.PLAYLISTS -> SearchSection.PLAYLIST
            else -> SearchSection.ALL
        }
        if (q.isEmpty()) {
            smartSearchResult = SmartSearchResult(originalQuery = "")
            ytSuggestions = emptyList()
            dropdownDismissed = true
            return@LaunchedEffect
        }
        delay(75L)
        try {
            val recents = withContext(Dispatchers.IO) {
                SmartSearchSuggestionEngine.getRecentSearches(context, section)
            }
            val localSuggestion = withContext(Dispatchers.Default) {
                SmartSearchSuggestionEngine.suggestLocal(
                    rawQuery = q,
                    section = section,
                    localTracks = tracks,
                    localAlbums = cachedLocalAlbums,
                    localPlaylists = playlistNames,
                    recentSearches = recents
                )
            }
            if (query.trim() == q) {
                smartSearchResult = localSuggestion
            }
            if (q.length < 2) return@LaunchedEffect
            delay(180L)
            val merged = withContext(Dispatchers.IO) {
                SmartSearchSuggestionEngine.suggestWithOnline(
                    rawQuery = q,
                    section = section,
                    localTracks = tracks,
                    localAlbums = cachedLocalAlbums,
                    localPlaylists = playlistNames,
                    recentSearches = recents
                )
            }
            if (query.trim() == q) {
                smartSearchResult = merged
                ytSuggestions = merged.suggestions.map { it.text }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            // Keep existing suggestions safely
        }
    }

    var localResults by remember { mutableStateOf<List<Track>>(emptyList()) }
    LaunchedEffect(effectiveQuery, tracks.size, selectedScope) {
        if (effectiveQuery.isBlank() || (selectedScope != SearchScope.ALL && selectedScope != SearchScope.LOCAL)) {
            localResults = emptyList()
            return@LaunchedEffect
        }
        delay(90L)
        localResults = try {
            withContext(Dispatchers.Default) {
                val exactHits = onSearchTracks?.invoke(effectiveQuery) ?: tracks.filter {
                    it.title.contains(effectiveQuery, ignoreCase = true) ||
                        it.artist.contains(effectiveQuery, ignoreCase = true) ||
                        it.album.contains(effectiveQuery, ignoreCase = true) ||
                        it.folderName.contains(effectiveQuery, ignoreCase = true)
                }
                val fuzzyHits = if (effectiveQuery.length >= 3 && exactHits.size < 40) {
                    ElasticFuzzySearchEngine.searchTracks(
                        rawQuery = effectiveQuery,
                        tracks = tracks,
                        minScore = 0.56,
                        limit = 60
                    )
                } else {
                    emptyList()
                }
                val combined = if (fuzzyHits.isEmpty()) exactHits else (exactHits + fuzzyHits)
                combined.distinctBy { it.id }.take(120)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            emptyList()
        }
    }

    Column(modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Search",
                style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
                color = LiquidColors.TextPrimary
            )
            if (onOpenStreamingHub != null) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(LiquidColors.Accent.copy(alpha = 0.18f))
                        .clickable { onOpenStreamingHub(1) }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(Icons.Rounded.Hub, "Streaming Sources", tint = LiquidColors.Accent, modifier = Modifier.size(16.dp))
                    Text(
                        text = "Sources",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = LiquidColors.Accent
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { updated ->
                onQueryChange(updated)
                dropdownDismissed = updated.trim().isEmpty()
            },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = RoundedCornerShape(22.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = {
                if (query.trim().isNotEmpty()) {
                    val section = when (selectedScope) {
                        SearchScope.ALBUMS -> SearchSection.ALBUM
                        SearchScope.PLAYLISTS -> SearchSection.PLAYLIST
                        else -> SearchSection.ALL
                    }
                    SmartSearchSuggestionEngine.recordRecentSearch(context, section, query.trim())
                }
                dismissSearchDropdown()
            }),
            leadingIcon = {
                IconButton(onClick = { dismissSearchDropdown() }) {
                    Icon(Icons.Rounded.Search, "Search")
                }
            },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = {
                        onQueryChange("")
                        dropdownDismissed = true
                    }) {
                        Icon(Icons.Rounded.Close, "Clear search")
                    }
                }
            },
            placeholder = { Text("Local, JioSaavn, Streaming, Podcasts, Plugins…") }
        )
        Spacer(Modifier.height(10.dp))

        // Scope Chips
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(SearchScope.entries) { scope ->
                val selected = scope == selectedScope
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (selected) LiquidColors.Accent.copy(alpha = 0.24f) else LiquidColors.GlassDarkFill)
                        .clickable { selectedScope = scope; dismissSearchDropdown() }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = scope.label,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = if (selected) LiquidColors.Accent else LiquidColors.TextSecondary
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))

        // Language & Tradition Chips
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(LanguageFilter.entries) { lang ->
                val selected = lang == selectedLang
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) SearchTurquoise.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.06f))
                        .clickable { selectedLang = lang; dismissSearchDropdown() }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = lang.label,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (selected) SearchTurquoise else LiquidColors.TextSecondary
                    )
                }
            }
        }
        if (!dropdownDismissed && query.trim().isNotEmpty() &&
            (smartSearchResult.suggestions.isNotEmpty() || !smartSearchResult.didYouMean.isNullOrBlank())
        ) {
            Spacer(Modifier.height(8.dp))
            SmartSearchDropdown(
                result = smartSearchResult,
                accentColor = LiquidColors.Accent,
                maxSuggestions = 4,
                onDismiss = dismissSearchDropdown,
                onSelectSuggestion = { chosen ->
                    val section = when (selectedScope) {
                        SearchScope.ALBUMS -> SearchSection.ALBUM
                        SearchScope.PLAYLISTS -> SearchSection.PLAYLIST
                        else -> SearchSection.ALL
                    }
                    SmartSearchSuggestionEngine.recordRecentSearch(context, section, chosen)
                    onQueryChange(chosen)
                    dismissSearchDropdown()
                },
                onFillQuery = { chosen ->
                    onQueryChange(chosen)
                    dropdownDismissed = false
                }
            )
        }
        val correctionBanner = smartSearchResult.didYouMean
            ?.takeIf { it.isNotBlank() && !it.equals(query.trim(), ignoreCase = true) }
        if (dropdownDismissed && correctionBanner != null) {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(LiquidColors.Accent.copy(alpha = 0.14f))
                    .clickable {
                        onQueryChange(correctionBanner)
                        dropdownDismissed = true
                    }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Rounded.Search, null, tint = LiquidColors.Accent, modifier = Modifier.size(16.dp))
                Text(
                    text = "Did you mean: $correctionBanner",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = LiquidColors.Accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.height(12.dp))

        when {
            effectiveQuery.isBlank() -> {
                Text(
                    text = "Unified search across ${tracks.size} local tracks, offline lyrics, Audius, Internet Archive, OpenSubsonic, Jellyfin, SoundCloud HLS, live radio, and JS plugins.",
                    color = LiquidColors.TextSecondary,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            localResults.isEmpty() && lyricHits.isEmpty() && onlineRadioHits.isEmpty() && onlineOpenHits.isEmpty() && registryStreamHits.isEmpty() && ytStreamHits.isEmpty() && jioSaavnHits.isEmpty() && !loadingOnline -> {
                Box(Modifier.fillMaxWidth().padding(vertical = 72.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Rounded.SearchOff, null, tint = LiquidColors.TextSecondary, modifier = Modifier.size(44.dp))
                        Spacer(Modifier.height(12.dp))
                        Text("No matches found", color = LiquidColors.TextPrimary, fontWeight = FontWeight.Bold)
                        if (correctionBanner != null) {
                            Spacer(Modifier.height(10.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(LiquidColors.Accent.copy(alpha = 0.22f))
                                    .clickable { onQueryChange(correctionBanner) }
                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = "Search for “$correctionBanner” instead",
                                    color = LiquidColors.Accent,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                                )
                            }
                        }
                    }
                }
            }
            else -> {
                val searchListState = rememberLazyListState()
                LaunchedEffect(searchListState.isScrollInProgress) {
                    if (searchListState.isScrollInProgress && !dropdownDismissed) {
                        dismissSearchDropdown()
                    }
                }
                LazyColumn(
                    state = searchListState,
                    modifier = Modifier.elasticOverscroll(searchListState),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(bottom = 165.dp)
                ) {
                    if (lyricHits.isNotEmpty()) {
                        item {
                            Text(
                                text = "Matched in Lyrics",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = LiquidColors.Accent,
                                modifier = Modifier.padding(top = 4.dp, bottom = 4.dp)
                            )
                        }
                        itemsIndexed(lyricHits, key = { idx, h -> "lyric_${h.track.id}_$idx" }) { _, hit ->
                            CalmSurfaceCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable {
                                        if (onPlayTrackAtTimestamp != null) {
                                            onPlayTrackAtTimestamp(hit.track, hit.timestampMs)
                                        } else {
                                            onPlayTracks(listOf(hit.track), 0)
                                        }
                                    },
                                shape = RoundedCornerShape(18.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.Lyrics, null, tint = LiquidColors.Accent, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = "“${hit.matchedLine}”",
                                            color = LiquidColors.TextPrimary,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${hit.track.title} · ${hit.track.artist} · ${formatDuration(hit.timestampMs)}",
                                            color = LiquidColors.TextSecondary,
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (localResults.isNotEmpty()) {
                        item {
                            Text(
                                text = "LOCAL LIBRARY (${localResults.size})",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = SearchTurquoise,
                                modifier = Modifier.padding(top = 4.dp, bottom = 4.dp)
                            )
                        }
                        itemsIndexed(localResults.distinctBy { it.id }, key = { idx, t -> "loc_${idx}_${t.id}" }) { index, track ->
                            TrackRow(
                                track = track,
                                isPlayingCurrent = track.id == currentTrackId,
                                isFavorite = track.id in favorites,
                                onClick = { onPlayTracks(localResults, index) },
                                onToggleFavorite = { onToggleFavorite(track.id) },
                                onStartRadio = { onStartRadio(track) },
                                onPlayNext = { onPlayNext(track) },
                                onAddToQueue = { onAddToQueue(track) },
                                onAddToPlaylist = { onAddToPlaylist(track) },
                                onChangeArtwork = { onChangeTrackArtwork(track) },
                                onInspectTrack = { onInspectTrack(track) }
                            )
                        }
                    }

                    val richSnap = ytRichResult
                    if (showYtClientCatalog && richSnap != null && (richSnap.artists.isNotEmpty() || richSnap.albums.isNotEmpty() || richSnap.playlists.isNotEmpty()) && onPlayYtClientTrack != null) {
                        item(key = "yt_rich_discovery_shelves") {
                            YtMusicRichDiscoveryShelves(
                                richResult = richSnap,
                                accentColor = LiquidColors.Accent,
                                onOpenArtist = { artist ->
                                    dismissSearchDropdown()
                                    activeYtEntity = YtEntityTarget.Artist(artist.browseId, artist.name, artist.artworkUrl)
                                },
                                onOpenAlbum = { album ->
                                    dismissSearchDropdown()
                                    activeYtEntity = YtEntityTarget.Collection(album.browseId, album.title, album.artworkUrl, isAlbum = true)
                                },
                                onOpenPlaylist = { pl ->
                                    dismissSearchDropdown()
                                    activeYtEntity = YtEntityTarget.Collection(pl.browseId, pl.title, pl.artworkUrl, isAlbum = false)
                                },
                                modifier = Modifier.padding(top = 6.dp, bottom = 6.dp)
                            )
                        }
                    }

                    if (ytStreamHits.isNotEmpty() && onPlayYtClientTrack != null) {
                        item(key = "yt_search_section_header") {
                            Text(
                                text = "STREAMING WORLD (${ytStreamHits.size})",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = LiquidColors.Accent,
                                modifier = Modifier.padding(top = 4.dp, bottom = 4.dp)
                            )
                        }
                        itemsIndexed(ytStreamHits.filter { it.videoId.isNotBlank() }.distinctBy { it.videoId }, key = { idx, t -> "yt_s_${idx}_${t.videoId}" }) { _, ytTrack ->
                            CalmSurfaceCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable {
                                        dismissSearchDropdown()
                                        onSeedYtPool?.invoke(ytStreamHits)
                                        onPlayYtClientTrack(ytTrack)
                                    },
                                shape = RoundedCornerShape(18.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AsyncImage(
                                        model = ytTrack.artworkUrl,
                                        contentDescription = ytTrack.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(Color.White.copy(alpha = 0.08f))
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = ytTrack.title,
                                            color = LiquidColors.TextPrimary,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = buildString {
                                                append(ytTrack.artist)
                                                if (ytTrack.durationText.isNotBlank()) {
                                                    append(" · ")
                                                    append(ytTrack.durationText)
                                                }
                                            },
                                            color = LiquidColors.TextSecondary,
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = "Play",
                                        tint = LiquidColors.Accent,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }
                        item(key = "yt_search_load_more") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                if (ytLoadingMore) {
                                    CircularProgressIndicator(
                                        color = LiquidColors.Accent,
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Text(
                                        text = "Load More Streaming Songs (${ytStreamHits.size} loaded)",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = LiquidColors.Accent,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(LiquidColors.Accent.copy(alpha = 0.16f))
                                            .clickable {
                                                if (ytLoadingMore) return@clickable
                                                ytLoadingMore = true
                                                val nextPage = ytPageIndex + 1
                                                val token = ytContinuationToken
                                                val qSnap = effectiveQuery
                                                searchScope.launch {
                                                    val page = YtClientDomBridge.fetchCatalogPage(
                                                        query = qSnap,
                                                        quickFilterLabel = "",
                                                        continuationToken = token,
                                                        pageIndex = nextPage
                                                    )
                                                    if (qSnap == effectiveQuery) {
                                                        val merged = LinkedHashMap<String, YtClientTrack>()
                                                        ytStreamHits.forEach { merged[it.videoId] = it }
                                                        page.tracks.forEach { merged.putIfAbsent(it.videoId, it) }
                                                        ytStreamHits = merged.values.take(200)
                                                        ytContinuationToken = page.continuationToken
                                                        ytPageIndex = nextPage
                                                    }
                                                    ytLoadingMore = false
                                                }
                                            }
                                            .padding(horizontal = 14.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (loadingOnline) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = LiquidColors.Accent)
                                Spacer(Modifier.width(8.dp))
                                Text("Searching online…", style = MaterialTheme.typography.labelSmall, color = LiquidColors.TextSecondary)
                            }
                        }
                    }

                    if (registryStreamHits.isNotEmpty()) {
                        item {
                            Text(
                                text = "CONNECTED SERVERS, SOUNDCLOUD & PLUGINS (${registryStreamHits.size})",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = LiquidColors.Accent,
                                modifier = Modifier.padding(top = 6.dp, bottom = 4.dp)
                            )
                        }
                        itemsIndexed(registryStreamHits.distinctBy { it.resolvedStableKey() }, key = { idx, tr -> "reg_${idx}_${tr.resolvedStableKey()}" }) { _, rTrack ->
                            CalmSurfaceCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable {
                                        if (onPlayStreamTrack != null) onPlayStreamTrack(rTrack)
                                        else onPlayTracks(listOf(rTrack), 0)
                                    },
                                shape = RoundedCornerShape(18.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (!rTrack.artworkUri.isNullOrBlank()) {
                                        AsyncImage(
                                            model = rTrack.artworkUri,
                                            contentDescription = rTrack.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.size(38.dp).clip(RoundedCornerShape(10.dp))
                                        )
                                    } else {
                                        Icon(Icons.Rounded.Hub, null, tint = LiquidColors.Accent, modifier = Modifier.size(22.dp))
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = rTrack.title,
                                            color = LiquidColors.TextPrimary,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${rTrack.artist} · ${rTrack.folderName.ifBlank { rTrack.album }}",
                                            color = LiquidColors.TextSecondary,
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(
                                        onClick = { cleanOriginalTarget = rTrack },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(Icons.Rounded.Verified, "Find clean original", tint = LiquidColors.TextSecondary, modifier = Modifier.size(18.dp))
                                    }
                                    Icon(Icons.Rounded.PlayArrow, "Stream track", tint = LiquidColors.Accent)
                                }
                            }
                        }
                    }

                    if (onlineOpenHits.isNotEmpty()) {
                        item {
                            Text(
                                text = if (selectedScope == SearchScope.AUDIOBOOKS) "OPEN AUDIOBOOKS" else "STREAMING CATALOGS (${onlineOpenHits.size})",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = SearchTurquoise,
                                modifier = Modifier.padding(top = 6.dp, bottom = 4.dp)
                            )
                        }
                        itemsIndexed(onlineOpenHits.distinctBy { "${it.provider}_${it.id}" }, key = { idx, ct -> "open_${idx}_${ct.provider}_${ct.id}" }) { _, catTrack ->
                            val trackObj = remember(catTrack) { catTrack.toTrack() }
                            CalmSurfaceCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable { if (onPlayStreamTrack != null) onPlayStreamTrack(trackObj) else onPlayTracks(listOf(trackObj), 0) },
                                shape = RoundedCornerShape(18.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.Public, null, tint = SearchTurquoise, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = catTrack.title,
                                            color = LiquidColors.TextPrimary,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${catTrack.artist} · ${catTrack.provider} · ${catTrack.licenseBadge}",
                                            color = LiquidColors.TextSecondary,
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Icon(Icons.Rounded.PlayArrow, "Stream track", tint = SearchTurquoise)
                                }
                            }
                        }
                    }
                    if (onlineRadioHits.isNotEmpty()) {
                        item {
                            Text(
                                text = "Live Radio",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = SearchFlushOrange,
                                modifier = Modifier.padding(top = 6.dp, bottom = 4.dp)
                            )
                        }
                        itemsIndexed(onlineRadioHits.distinctBy { it.stationUuid }, key = { idx, st -> "radio_${idx}_${st.stationUuid}" }) { _, station ->
                            val radioTrack = remember(station) { RadioBrowserClient.toTrack(station) }
                            CalmSurfaceCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable { onPlayTracks(listOf(radioTrack), 0) },
                                shape = RoundedCornerShape(18.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.Radio, null, tint = SearchFlushOrange, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = station.name,
                                            color = LiquidColors.TextPrimary,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = listOfNotNull(
                                                "LIVE · ${if (station.isHls) "HLS" else "ICY"}",
                                                station.country.takeIf { it.isNotBlank() },
                                                station.bitrate.takeIf { it > 0 }?.let { "${it}kbps" }
                                            ).joinToString(" · "),
                                            color = SearchFlushOrange,
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1
                                        )
                                    }
                                    Icon(Icons.Rounded.PlayArrow, "Play station", tint = SearchFlushOrange)
                                }
                            }
                        }
                    }

                    if (jioSaavnHits.isNotEmpty() && onPlayJioSaavnTrack != null) {
                        item(key = "jiosaavn_search_section_header") {
                            Text(
                                text = "JIOSAAVN (${jioSaavnHits.size.coerceAtMost(6)} of ${jioSaavnHits.size})",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color(0xFF2BC5B4),
                                modifier = Modifier.padding(top = 4.dp, bottom = 4.dp)
                            )
                        }
                        itemsIndexed(jioSaavnHits.filter { it.songId.isNotBlank() }.distinctBy { it.songId }.take(6), key = { idx, t -> "js_s_${idx}_${t.songId}" }) { _, jsTrack ->
                            CalmSurfaceCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable {
                                        dismissSearchDropdown()
                                        onSeedJioSaavnPool?.invoke(jioSaavnHits)
                                        onPlayJioSaavnTrack(jsTrack)
                                    },
                                shape = RoundedCornerShape(18.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AsyncImage(
                                        model = jsTrack.artworkUrl,
                                        contentDescription = jsTrack.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(Color.White.copy(alpha = 0.08f))
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = jsTrack.title,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = LiquidColors.TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${jsTrack.artist} · JioSaavn",
                                            style = MaterialTheme.typography.bodySmall,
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
    }

    activeYtEntity?.let { entityTarget ->
        YtMusicEntityBrowserModal(
            initialTarget = entityTarget,
            accentColor = LiquidColors.Accent,
            onPlayTrackWithQueue = { queue, idx ->
                val chosen = queue.getOrNull(idx) ?: return@YtMusicEntityBrowserModal
                onSeedYtPool?.invoke(queue)
                onPlayYtClientTrack?.invoke(chosen)
            },
            onDismiss = { activeYtEntity = null }
        )
    }

    cleanOriginalTarget?.let { target ->
        ModalBottomSheet(
            onDismissRequest = { cleanOriginalTarget = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = LiquidColors.SurfaceElevated
        ) {
            FindCleanOriginalSheet(
                targetTrack = target,
                localLibrary = tracks,
                accentColor = LiquidColors.Accent,
                onSelectOriginal = { replacement ->
                    if (replacement.id < 0L && onPlayStreamTrack != null) {
                        onPlayStreamTrack(replacement)
                    } else {
                        onPlayTracks(listOf(replacement), 0)
                    }
                },
                onClose = { cleanOriginalTarget = null }
            )
        }
    }
}
