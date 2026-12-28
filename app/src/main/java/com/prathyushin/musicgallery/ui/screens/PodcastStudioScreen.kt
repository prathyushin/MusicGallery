package com.prathyushin.musicgallery.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.BusinessCenter
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SentimentVerySatisfied
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.prathyushin.musicgallery.data.SessionStore
import com.prathyushin.musicgallery.model.PodcastEpisode
import com.prathyushin.musicgallery.podcast.PodcastCategory
import com.prathyushin.musicgallery.podcast.PodcastDirectoryItem
import com.prathyushin.musicgallery.podcast.PodcastDirectoryService
import com.prathyushin.musicgallery.podcast.PodcastFeed
import com.prathyushin.musicgallery.podcast.PodcastFeedRepository
import com.prathyushin.musicgallery.ui.LiquidColors
import com.prathyushin.musicgallery.ui.components.formatDuration
import com.prathyushin.musicgallery.ui.motion.elasticOverscroll
import com.prathyushin.musicgallery.webshield.YtClientDomBridge
import com.prathyushin.musicgallery.webshield.YtClientTrack
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.sin

private enum class PodcastDockTab(val label: String, val icon: ImageVector) {
    DISCOVER("Discover", Icons.Rounded.Explore),
    FOLLOWING("Following", Icons.Rounded.Subscriptions),
    DOWNLOADS("Offline", Icons.Rounded.OfflinePin)
}

private fun PodcastCategory.icon(): ImageVector = when (this) {
    PodcastCategory.TRENDING -> Icons.Rounded.LocalFireDepartment
    PodcastCategory.MUSIC -> Icons.Rounded.MusicNote
    PodcastCategory.INDIA -> Icons.Rounded.Public
    PodcastCategory.MALAYALAM -> Icons.Rounded.Language
    PodcastCategory.TECH -> Icons.Rounded.Memory
    PodcastCategory.COMEDY -> Icons.Rounded.SentimentVerySatisfied
    PodcastCategory.SCIENCE -> Icons.Rounded.Science
    PodcastCategory.NEWS -> Icons.Rounded.Newspaper
    PodcastCategory.BUSINESS -> Icons.Rounded.BusinessCenter
    PodcastCategory.STORIES -> Icons.Rounded.AutoStories
}

@Composable
private fun glassCardColor(): Color =
    if (LiquidColors.isLightMode) Color(0xCCFFFFFF) else Color(0xA6101B29)

@Composable
private fun glassDockColor(): Color =
    if (LiquidColors.isLightMode) Color(0xB8FFFFFF) else LiquidColors.SurfaceElevated.copy(alpha = 0.78f)

@Composable
private fun glassBorderColor(): Color =
    if (LiquidColors.isLightMode) Color(0x280F172A) else Color(0x2EFFFFFF)

@Composable
private fun glassSpecularHighlight(): Brush = Brush.verticalGradient(
    colors = if (LiquidColors.isLightMode) {
        listOf(Color(0x99FFFFFF), Color(0x18FFFFFF), Color.Transparent)
    } else {
        listOf(Color(0x28FFFFFF), Color(0x0AFFFFFF), Color.Transparent)
    }
)

@Composable
fun PodcastStudioScreen(
    sessionStore: SessionStore,
    playing: Boolean,
    currentMediaId: String?,
    positionMs: Long,
    durationMs: Long,
    playbackSpeed: Float,
    onSwitchToMusic: () -> Unit,
    onPlayEpisode: (PodcastEpisode, String, Long) -> Unit,
    onPlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    onChangeSpeed: (Float) -> Unit,
    showYtPodcasts: Boolean = false,
    ytClientController: YtClientController? = null,
    onPlayYtPodcast: ((YtClientTrack) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val repository = remember { PodcastFeedRepository() }
    val scope = rememberCoroutineScope()
    val accent = LiquidColors.Accent
    val onAccent = LiquidColors.contentOnAccent(accent)

    var downloadedIds by remember { mutableStateOf(repository.getDownloadedEpisodeIds(context)) }
    var downloadingIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var extraDownloadedEpisodes by remember { mutableStateOf<Map<String, Pair<PodcastEpisode, String>>>(emptyMap()) }

    fun toggleDownload(episode: PodcastEpisode, showTitleHint: String = "Podcast") {
        if (episode.id in downloadingIds) return
        if (episode.id in downloadedIds) {
            repository.deleteDownload(context, episode)
            extraDownloadedEpisodes = extraDownloadedEpisodes - episode.id
            downloadedIds = repository.getDownloadedEpisodeIds(context)
        } else {
            downloadingIds = downloadingIds + episode.id
            scope.launch {
                val res = repository.downloadEpisode(context, episode)
                downloadingIds = downloadingIds - episode.id
                downloadedIds = repository.getDownloadedEpisodeIds(context)
                if (res.isSuccess || episode.id in downloadedIds) {
                    extraDownloadedEpisodes = extraDownloadedEpisodes + (episode.id to (episode to showTitleHint))
                }
            }
        }
    }

    var feedUrls by remember { mutableStateOf(sessionStore.getSavedPodcastFeeds()) }
    var feeds by remember { mutableStateOf<List<PodcastFeed>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showAddFeedDialog by remember { mutableStateOf(false) }
    var newFeedUrl by remember { mutableStateOf("") }
    var selectedFeed by remember { mutableStateOf<PodcastFeed?>(null) }
    var activeEpisode by remember { mutableStateOf<Pair<PodcastEpisode, String>?>(null) }
    var showPodcastPlayer by remember { mutableStateOf(false) }

    // Navigation & Live Podcast Directory state
    var activeTab by remember { mutableStateOf(PodcastDockTab.DISCOVER) }
    var searchExpanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(PodcastCategory.TRENDING) }
    var directoryShows by remember { mutableStateOf<List<PodcastDirectoryItem>>(PodcastDirectoryService.curatedStarterShows) }
    var directoryLoading by remember { mutableStateOf(true) }
    var openingShowFeedUrl by remember { mutableStateOf<String?>(null) }
    var directoryError by remember { mutableStateOf<String?>(null) }

    // YT Client Streaming Podcasts state (unlimited multi-pass discovery, autocomplete & pagination)
    var ytPodcastEpisodes by remember { mutableStateOf<List<YtClientTrack>>(emptyList()) }
    var ytPodcastLoading by remember { mutableStateOf(false) }
    var ytPodcastLoadingMore by remember { mutableStateOf(false) }
    var ytPodcastContinuation by remember { mutableStateOf<String?>(null) }
    var ytPodcastPageIndex by remember { mutableStateOf(1) }
    var ytPodcastSuggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    var activeYtPodcast by remember { mutableStateOf<YtClientTrack?>(null) }

    fun loadMoreYtPodcasts() {
        if (!showYtPodcasts || ytPodcastLoadingMore || ytPodcastLoading) return
        ytPodcastLoadingMore = true
        val nextPage = ytPodcastPageIndex + 1
        val tok = ytPodcastContinuation
        val qSnap = searchQuery.trim()
        val catSnap = selectedCategory.label
        scope.launch {
            val page = YtClientDomBridge.fetchPodcastPage(
                query = qSnap,
                categoryLabel = catSnap,
                continuationToken = tok,
                pageIndex = nextPage
            )
            if (qSnap == searchQuery.trim() && catSnap == selectedCategory.label) {
                val merged = LinkedHashMap<String, YtClientTrack>()
                ytPodcastEpisodes.forEach { merged[it.videoId] = it }
                page.tracks.forEach { merged.putIfAbsent(it.videoId, it) }
                ytPodcastEpisodes = merged.values.take(250)
                ytPodcastContinuation = page.continuationToken
                ytPodcastPageIndex = nextPage
                if (page.tracks.isNotEmpty()) {
                    ytClientController?.mergeTracks(page.tracks, prioritizeIncoming = false)
                }
            }
            ytPodcastLoadingMore = false
        }
    }

    fun playYtPodcastItem(ytEp: YtClientTrack) {
        activeYtPodcast = ytEp
        activeEpisode = PodcastEpisode(
            id = "ytpod_${ytEp.videoId}",
            showId = "ytpod_show_${ytEp.artist.lowercase().hashCode()}",
            title = ytEp.title,
            audioUrl = "ytclient://${ytEp.videoId}",
            durationMs = ytEp.durationSec * 1000L,
            description = "Streaming via YouTube Podcasts",
            artworkUrl = ytEp.artworkUrl
        ) to ytEp.artist
        ytClientController?.mergeTracks(ytPodcastEpisodes, prioritizeIncoming = false)
        onPlayYtPodcast?.invoke(ytEp)
    }

    LaunchedEffect(feedUrls) {
        if (feedUrls.isEmpty()) {
            feeds = emptyList()
            return@LaunchedEffect
        }
        loading = true
        val loaded = coroutineScope {
            feedUrls.map { url ->
                async { repository.load(url).getOrNull() }
            }.awaitAll().filterNotNull()
        }
        feeds = loaded
        loading = false
    }

    LaunchedEffect(selectedCategory, searchQuery) {
        directoryLoading = true
        directoryError = null
        val q = searchQuery.trim()
        if (q.isNotEmpty()) {
            delay(350L)
            directoryShows = PodcastDirectoryService.searchPodcasts(q, limit = 24)
        } else {
            directoryShows = PodcastDirectoryService.browseCategory(selectedCategory, limit = 20)
        }
        directoryLoading = false
    }

    LaunchedEffect(showYtPodcasts, selectedCategory, searchQuery) {
        if (!showYtPodcasts) return@LaunchedEffect
        val q = searchQuery.trim()
        if (q.isNotEmpty()) delay(300L)
        ytPodcastLoading = true
        ytPodcastLoadingMore = false
        ytPodcastPageIndex = 1
        ytPodcastContinuation = null
        val page = YtClientDomBridge.fetchPodcastPage(
            query = q,
            categoryLabel = selectedCategory.label,
            continuationToken = null,
            pageIndex = 1
        )
        ytPodcastEpisodes = page.tracks
        ytPodcastContinuation = page.continuationToken
        if (page.tracks.isNotEmpty()) {
            ytClientController?.mergeTracks(page.tracks, prioritizeIncoming = false)
        }
        ytPodcastLoading = false
    }

    LaunchedEffect(showYtPodcasts, searchQuery) {
        val q = searchQuery.trim()
        if (!showYtPodcasts || q.length < 2) {
            ytPodcastSuggestions = emptyList()
            return@LaunchedEffect
        }
        delay(220L)
        ytPodcastSuggestions = YtClientDomBridge.fetchSearchSuggestions("$q podcast")
    }

    LaunchedEffect(activeEpisode?.first?.id, positionMs) {
        val ep = activeEpisode?.first ?: return@LaunchedEffect
        if (currentMediaId == "podcast:${ep.id}" && positionMs > 0L) {
            sessionStore.saveEpisodeProgress(ep.id, positionMs)
        }
    }

    fun openDirectoryShow(item: PodcastDirectoryItem) {
        if (openingShowFeedUrl != null) return
        openingShowFeedUrl = item.feedUrl
        directoryError = null
        scope.launch {
            val loaded = repository.load(item.feedUrl)
            openingShowFeedUrl = null
            loaded.onSuccess { feed ->
                val patchedShow = if (feed.show.artworkUrl.isNullOrBlank() && !item.artworkUrl.isNullOrBlank()) {
                    feed.show.copy(artworkUrl = item.artworkUrl)
                } else {
                    feed.show
                }
                selectedFeed = feed.copy(show = patchedShow)
            }.onFailure {
                directoryError = "Couldn't open \"${item.title}\" right now. Try another show."
            }
        }
    }

    // Full-screen Liquid Glass backdrop
    val backdropBrush = Brush.verticalGradient(
        colors = if (LiquidColors.isLightMode) {
            listOf(Color(0xFFF2F6FC), Color(0xFFEAF0FA), Color(0xFFF6F8FC))
        } else {
            listOf(LiquidColors.Background, LiquidColors.Surface, LiquidColors.Background)
        }
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(backdropBrush)
    ) {
        // Soft ambient accent aura behind the Liquid Glass surfaces
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accent.copy(alpha = if (LiquidColors.isLightMode) 0.14f else 0.22f), Color.Transparent),
                    center = Offset(size.width * 0.16f, size.height * 0.12f),
                    radius = size.width * 0.65f
                ),
                radius = size.width * 0.65f,
                center = Offset(size.width * 0.16f, size.height * 0.12f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF64DBE8).copy(alpha = if (LiquidColors.isLightMode) 0.12f else 0.16f), Color.Transparent),
                    center = Offset(size.width * 0.88f, size.height * 0.82f),
                    radius = size.width * 0.60f
                ),
                radius = size.width * 0.60f,
                center = Offset(size.width * 0.88f, size.height * 0.82f)
            )
        }

        if (showPodcastPlayer && activeEpisode != null) {
            val (episode, showTitle) = activeEpisode!!
            val isYtEp = episode.id.startsWith("ytpod_")
            val ytState = ytClientController?.playbackState
            val epPlaying = if (isYtEp) {
                ytState?.isPlaying == true
            } else {
                playing && currentMediaId == "podcast:${episode.id}"
            }
            val epPositionMs = if (isYtEp) {
                ((ytState?.currentSec ?: 0.0) * 1000.0).toLong()
            } else if (currentMediaId == "podcast:${episode.id}") {
                positionMs
            } else {
                sessionStore.getEpisodeProgress(episode.id)
            }
            val epDurationMs = if (isYtEp) {
                ((ytState?.durationSec ?: 0.0) * 1000.0).toLong().coerceAtLeast(episode.durationMs)
            } else if (durationMs > 0L && currentMediaId == "podcast:${episode.id}") {
                durationMs
            } else {
                episode.durationMs
            }
            PodcastEditorialPlayer(
                episode = episode,
                showTitle = showTitle,
                playing = epPlaying,
                positionMs = epPositionMs,
                durationMs = epDurationMs,
                playbackSpeed = playbackSpeed,
                isDownloaded = !isYtEp && episode.id in downloadedIds,
                isDownloading = !isYtEp && episode.id in downloadingIds,
                onToggleDownload = {
                    if (!isYtEp) toggleDownload(episode, showTitle)
                },
                onClose = { showPodcastPlayer = false },
                onPlayPause = {
                    if (isYtEp) {
                        ytClientController?.togglePlayPause()
                    } else if (currentMediaId == "podcast:${episode.id}") {
                        onPlayPause()
                    } else {
                        onPlayEpisode(repository.resolvePlayableEpisode(context, episode), showTitle, sessionStore.getEpisodeProgress(episode.id))
                    }
                },
                onSeekTo = { targetMs ->
                    if (isYtEp) ytClientController?.seekTo(targetMs) else onSeekTo(targetMs)
                },
                onSeekBy = { deltaMs ->
                    if (isYtEp) {
                        ytClientController?.seekTo((epPositionMs + deltaMs).coerceAtLeast(0L))
                    } else {
                        onSeekBy(deltaMs)
                    }
                },
                onChangeSpeed = onChangeSpeed
            )
        } else if (selectedFeed != null) {
            val feed = selectedFeed!!
            val isFollowed = feedUrls.any { it.equals(feed.show.feedUrl, ignoreCase = true) }
            PodcastShowDetail(
                feed = feed,
                isFollowed = isFollowed,
                sessionStore = sessionStore,
                currentMediaId = currentMediaId,
                downloadedIds = downloadedIds,
                downloadingIds = downloadingIds,
                onBack = { selectedFeed = null },
                onToggleFollow = {
                    val url = feed.show.feedUrl.orEmpty()
                    if (url.isNotBlank()) {
                        if (isFollowed) sessionStore.removePodcastFeed(url) else sessionStore.addPodcastFeed(url)
                        feedUrls = sessionStore.getSavedPodcastFeeds()
                    }
                },
                onToggleDownload = { ep -> toggleDownload(ep, feed.show.title) },
                onPlayEpisode = { episode ->
                    activeEpisode = episode to feed.show.title
                    val resumeAt = sessionStore.getEpisodeProgress(episode.id)
                    onPlayEpisode(repository.resolvePlayableEpisode(context, episode), feed.show.title, resumeAt)
                    showPodcastPlayer = true
                }
            )
        } else {
            // Edge-to-edge scrolling feed that flows visibly underneath both the floating Liquid Glass top bar and bottom dock
            val continueEpisodes = remember(feeds, positionMs) {
                feeds
                    .flatMap { feed -> feed.episodes.take(4).map { it to feed.show.title } }
                    .sortedByDescending { (ep, _) -> sessionStore.getEpisodeProgress(ep.id) }
            }
            val offlineEpisodes = remember(feeds, downloadedIds, extraDownloadedEpisodes) {
                val fromFeeds = feeds.flatMap { feed ->
                    feed.episodes.filter { it.id in downloadedIds }.map { it to feed.show.title }
                }
                val fromExtras = extraDownloadedEpisodes.values.filter { (ep, _) -> ep.id in downloadedIds }
                (fromFeeds + fromExtras).distinctBy { (ep, _) -> ep.id }
            }
            val bottomContentPad = if (activeEpisode != null) 186.dp else 118.dp
            val podcastListState = rememberLazyListState()

            LazyColumn(
                state = podcastListState,
                modifier = Modifier
                    .fillMaxSize()
                    .elasticOverscroll(podcastListState)
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                contentPadding = PaddingValues(top = 116.dp, bottom = bottomContentPad)
            ) {
                // Expandable Liquid Glass Search Bar
                item {
                    AnimatedVisibility(
                        visible = searchExpanded || searchQuery.isNotBlank(),
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = RoundedCornerShape(24.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = glassCardColor(),
                                unfocusedContainerColor = glassCardColor(),
                                focusedBorderColor = accent.copy(alpha = 0.7f),
                                unfocusedBorderColor = glassBorderColor(),
                                focusedTextColor = LiquidColors.TextPrimary,
                                unfocusedTextColor = LiquidColors.TextPrimary
                            ),
                            placeholder = {
                                Text(
                                    text = "Search any podcast, host, or topic...",
                                    color = LiquidColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            leadingIcon = {
                                Icon(Icons.Rounded.Search, "Search", tint = accent)
                            },
                            trailingIcon = {
                                IconButton(onClick = {
                                    searchQuery = ""
                                    searchExpanded = false
                                }) {
                                    Icon(Icons.Rounded.Close, "Close search", tint = LiquidColors.TextSecondary)
                                }
                            }
                        )
                    }
                }

                if (showYtPodcasts && ytPodcastSuggestions.isNotEmpty() && searchQuery.trim().length >= 2) {
                    item(key = "yt_podcast_suggestions_row") {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(ytPodcastSuggestions, key = { "podsugg_$it" }) { suggestion ->
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(accent.copy(alpha = 0.16f))
                                        .border(0.7.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                                        .clickable {
                                            searchQuery = suggestion
                                            ytPodcastSuggestions = emptyList()
                                        }
                                        .padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(Icons.Rounded.Search, null, tint = accent, modifier = Modifier.size(13.dp))
                                    Text(
                                        text = suggestion,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = LiquidColors.TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                if (directoryError != null) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(accent.copy(alpha = 0.16f))
                                .border(0.8.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = directoryError!!,
                                color = LiquidColors.TextPrimary,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }

                when (activeTab) {
                    PodcastDockTab.DISCOVER -> {
                        // 1. Hero Featured Podcast Banner (inspired by reference card, rendered in Liquid Glass)
                        if (searchQuery.isBlank()) {
                            item {
                                val heroShow = directoryShows.firstOrNull()
                                FeaturedPodcastHeroBanner(
                                    kicker = "ENJOY TOP PODCASTS",
                                    headline = heroShow?.title ?: "Listen to your\nfavorite shows",
                                    subtitle = heroShow?.author ?: "Stream & download free public shows",
                                    artworkUrl = heroShow?.artworkUrl,
                                    accent = accent,
                                    isOpening = heroShow != null && openingShowFeedUrl == heroShow.feedUrl,
                                    onPlayNow = {
                                        if (feeds.isNotEmpty() && feeds.first().episodes.isNotEmpty()) {
                                            val f = feeds.first()
                                            val ep = f.episodes.first()
                                            activeEpisode = ep to f.show.title
                                            onPlayEpisode(
                                                repository.resolvePlayableEpisode(context, ep),
                                                f.show.title,
                                                sessionStore.getEpisodeProgress(ep.id)
                                            )
                                            showPodcastPlayer = true
                                        } else if (heroShow != null) {
                                            openDirectoryShow(heroShow)
                                        }
                                    }
                                )
                            }

                            // 2. Circular Icon Category Row (reference philosophy in Liquid Glass)
                            item {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Category",
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                            color = LiquidColors.TextPrimary
                                        )
                                        Text(
                                            text = selectedCategory.label,
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = accent
                                        )
                                    }
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                        items(PodcastCategory.entries, key = { it.name }) { category ->
                                            val selected = category == selectedCategory
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                modifier = Modifier
                                                    .width(66.dp)
                                                    .clickable { selectedCategory = category }
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(56.dp)
                                                        .clip(CircleShape)
                                                        .background(
                                                            if (selected) accent
                                                            else glassCardColor()
                                                        )
                                                        .border(
                                                            width = if (selected) 1.2.dp else 0.8.dp,
                                                            color = if (selected) Color.White.copy(alpha = 0.5f) else glassBorderColor(),
                                                            shape = CircleShape
                                                        ),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = category.icon(),
                                                        contentDescription = category.label,
                                                        tint = if (selected) onAccent else accent,
                                                        modifier = Modifier.size(24.dp)
                                                    )
                                                }
                                                Spacer(Modifier.height(6.dp))
                                                Text(
                                                    text = category.label,
                                                    color = if (selected) LiquidColors.TextPrimary else LiquidColors.TextSecondary,
                                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // 3. Continue Listening Horizontal Glass Cards with progress bar & %
                            if (continueEpisodes.isNotEmpty()) {
                                item {
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "Continue Listening",
                                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                                color = LiquidColors.TextPrimary
                                            )
                                            Text(
                                                text = "See All",
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                                color = accent,
                                                modifier = Modifier.clickable { activeTab = PodcastDockTab.FOLLOWING }
                                            )
                                        }
                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                            items(continueEpisodes.take(8), key = { it.first.id }) { (episode, showTitle) ->
                                                val savedPos = sessionStore.getEpisodeProgress(episode.id)
                                                val frac = if (episode.durationMs > 0L) {
                                                    (savedPos.toFloat() / episode.durationMs.toFloat()).coerceIn(0f, 1f)
                                                } else 0f
                                                ContinueListeningGlassCard(
                                                    episode = episode,
                                                    showTitle = showTitle,
                                                    progressFraction = frac,
                                                    isDownloaded = episode.id in downloadedIds,
                                                    accent = accent,
                                                    onToggleDownload = { toggleDownload(episode) },
                                                    onClick = {
                                                        activeEpisode = episode to showTitle
                                                        onPlayEpisode(repository.resolvePlayableEpisode(context, episode), showTitle, savedPos)
                                                        showPodcastPlayer = true
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // 3b. Streaming Podcasts (YouTube Client — Unlimited Search & Infinite Pagination)
                        if (showYtPodcasts && onPlayYtPodcast != null) {
                            item(key = "yt_podcasts_header") {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (searchQuery.isNotBlank()) {
                                                "Streaming Podcasts (${ytPodcastEpisodes.size})"
                                            } else {
                                                "YouTube Podcasts · ${selectedCategory.label}"
                                            },
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                            color = LiquidColors.TextPrimary
                                        )
                                        Text(
                                            text = "Tap any episode to stream instantly in Music Gallery",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = LiquidColors.TextSecondary
                                        )
                                    }
                                    if (ytPodcastLoading) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                            color = accent
                                        )
                                    }
                                }
                            }
                            if (ytPodcastEpisodes.isNotEmpty()) {
                                items(ytPodcastEpisodes, key = { "yt_pod_${it.videoId}" }) { ytEp ->
                                    val isCurrentYt = ytClientController?.playbackState?.currentTrack?.videoId == ytEp.videoId
                                    val isPlayingYt = isCurrentYt && ytClientController?.playbackState?.isPlaying == true
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(20.dp))
                                            .background(if (isCurrentYt) accent.copy(alpha = 0.16f) else glassCardColor())
                                            .border(
                                                width = if (isCurrentYt) 1.dp else 0.7.dp,
                                                color = if (isCurrentYt) accent.copy(alpha = 0.6f) else glassBorderColor(),
                                                shape = RoundedCornerShape(20.dp)
                                            )
                                            .clickable {
                                                playYtPodcastItem(ytEp)
                                                showPodcastPlayer = true
                                            }
                                            .padding(horizontal = 12.dp, vertical = 10.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            PodcastArtwork(ytEp.artworkUrl, 56.dp, 14.dp)
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = ytEp.title,
                                                    color = LiquidColors.TextPrimary,
                                                    fontWeight = FontWeight.SemiBold,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Spacer(Modifier.height(3.dp))
                                                Text(
                                                    text = buildString {
                                                        append(ytEp.artist)
                                                        if (ytEp.durationText.isNotBlank()) {
                                                            append(" · ")
                                                            append(ytEp.durationText)
                                                        }
                                                    },
                                                    color = if (isCurrentYt) accent else LiquidColors.TextSecondary,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .size(38.dp)
                                                    .clip(CircleShape)
                                                    .background(if (isCurrentYt) accent else accent.copy(alpha = 0.18f))
                                                    .clickable {
                                                        if (isCurrentYt) {
                                                            ytClientController?.togglePlayPause()
                                                        } else {
                                                            playYtPodcastItem(ytEp)
                                                        }
                                                    },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = if (isPlayingYt) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                                    contentDescription = "Play episode",
                                                    tint = if (isCurrentYt) onAccent else accent,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                                item(key = "yt_podcast_load_more") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 6.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (ytPodcastLoadingMore) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(16.dp),
                                                    strokeWidth = 2.dp,
                                                    color = accent
                                                )
                                                Text(
                                                    text = "Loading more episodes…",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = LiquidColors.TextSecondary
                                                )
                                            }
                                        } else {
                                            Row(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(18.dp))
                                                    .background(accent.copy(alpha = 0.18f))
                                                    .border(0.8.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
                                                    .clickable { loadMoreYtPodcasts() }
                                                    .padding(horizontal = 16.dp, vertical = 9.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Icon(Icons.Rounded.Add, null, tint = accent, modifier = Modifier.size(16.dp))
                                                Text(
                                                    text = "Load More Podcast Episodes (${ytPodcastEpisodes.size} loaded)",
                                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                    color = accent
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // 4. Recommended / Search Results Podcasts
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (searchQuery.isNotBlank()) "Search Results" else "Recommended Podcasts",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = LiquidColors.TextPrimary
                                )
                                if (directoryLoading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = accent
                                    )
                                }
                            }
                        }

                        if (directoryShows.isEmpty() && !directoryLoading) {
                            item {
                                GlassEmptyNotice(
                                    title = "No shows found for \"$searchQuery\"",
                                    subtitle = "Try another search or tap + to add a podcast link."
                                )
                            }
                        } else {
                            items(directoryShows, key = { it.id }) { item ->
                                val isFollowed = feedUrls.any { it.equals(item.feedUrl, ignoreCase = true) }
                                DirectoryShowGlassCard(
                                    item = item,
                                    isFollowed = isFollowed,
                                    isOpening = openingShowFeedUrl == item.feedUrl,
                                    accent = accent,
                                    onAccent = onAccent,
                                    onOpen = { openDirectoryShow(item) },
                                    onToggleFollow = {
                                        if (isFollowed) sessionStore.removePodcastFeed(item.feedUrl)
                                        else sessionStore.addPodcastFeed(item.feedUrl)
                                        feedUrls = sessionStore.getSavedPodcastFeeds()
                                    }
                                )
                            }
                        }
                    }

                    PodcastDockTab.FOLLOWING -> {
                        item {
                            Text(
                                text = "Following (${feeds.size})",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = LiquidColors.TextPrimary
                            )
                        }
                        if (loading) {
                            item {
                                Box(Modifier.fillMaxWidth().padding(vertical = 28.dp), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(color = accent)
                                }
                            }
                        } else if (feeds.isEmpty()) {
                            item {
                                GlassEmptyNotice(
                                    title = "No followed shows yet",
                                    subtitle = "Tap Follow on any show in Discover to keep its latest episodes here."
                                )
                            }
                        } else {
                            item {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    items(feeds, key = { it.show.id }) { feed ->
                                        Box(
                                            modifier = Modifier
                                                .width(142.dp)
                                                .clip(RoundedCornerShape(24.dp))
                                                .background(glassCardColor())
                                                .border(0.8.dp, glassBorderColor(), RoundedCornerShape(24.dp))
                                                .clickable { selectedFeed = feed }
                                                .padding(10.dp)
                                        ) {
                                            Column {
                                                PodcastArtwork(feed.show.artworkUrl, 122.dp, 16.dp)
                                                Spacer(Modifier.height(8.dp))
                                                Text(
                                                    text = feed.show.title,
                                                    color = LiquidColors.TextPrimary,
                                                    fontWeight = FontWeight.Bold,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "${feed.episodes.size} episodes",
                                                    color = LiquidColors.TextSecondary,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            if (continueEpisodes.isNotEmpty()) {
                                item {
                                    Text(
                                        text = "Latest Episodes",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = LiquidColors.TextPrimary
                                    )
                                }
                                items(continueEpisodes, key = { "fol_${it.first.id}" }) { (episode, showTitle) ->
                                    val savedPos = sessionStore.getEpisodeProgress(episode.id)
                                    EpisodeCard(
                                        episode = episode,
                                        showTitle = showTitle,
                                        savedPosMs = savedPos,
                                        isPlayingThis = currentMediaId == "podcast:${episode.id}" && playing,
                                        isDownloaded = episode.id in downloadedIds,
                                        isDownloading = episode.id in downloadingIds,
                                        onToggleDownload = { toggleDownload(episode) },
                                        onClick = {
                                            activeEpisode = episode to showTitle
                                            onPlayEpisode(repository.resolvePlayableEpisode(context, episode), showTitle, savedPos)
                                            showPodcastPlayer = true
                                        }
                                    )
                                }
                            }
                        }
                    }

                    PodcastDockTab.DOWNLOADS -> {
                        item {
                            Text(
                                text = "Offline Episodes (${offlineEpisodes.size})",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = LiquidColors.TextPrimary
                            )
                        }
                        if (offlineEpisodes.isEmpty()) {
                            item {
                                GlassEmptyNotice(
                                    title = "No downloaded episodes",
                                    subtitle = "Tap the download icon on any episode to listen completely offline."
                                )
                            }
                        } else {
                            items(offlineEpisodes, key = { "dl_${it.first.id}" }) { (episode, showTitle) ->
                                val savedPos = sessionStore.getEpisodeProgress(episode.id)
                                EpisodeCard(
                                    episode = episode,
                                    showTitle = showTitle,
                                    savedPosMs = savedPos,
                                    isPlayingThis = currentMediaId == "podcast:${episode.id}" && playing,
                                    isDownloaded = true,
                                    isDownloading = false,
                                    onToggleDownload = { toggleDownload(episode) },
                                    onClick = {
                                        activeEpisode = episode to showTitle
                                        onPlayEpisode(repository.resolvePlayableEpisode(context, episode), showTitle, savedPos)
                                        showPodcastPlayer = true
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Floating Transparent Liquid Glass Top Bar (content scrolls smoothly underneath)
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                LiquidColors.Background.copy(alpha = 0.72f),
                                LiquidColors.Background.copy(alpha = 0.28f),
                                Color.Transparent
                            )
                        )
                    )
                    .statusBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StudioModeToggle(
                        isPodcastMode = true,
                        onSelectMusic = onSwitchToMusic,
                        onSelectPodcast = {},
                        accentColor = accent
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        LiquidGlassIconCircle(
                            icon = Icons.Rounded.Search,
                            contentDescription = "Search podcasts",
                            tint = if (searchExpanded) accent else LiquidColors.TextPrimary,
                            onClick = {
                                activeTab = PodcastDockTab.DISCOVER
                                searchExpanded = !searchExpanded
                                if (!searchExpanded) searchQuery = ""
                            }
                        )
                        LiquidGlassIconCircle(
                            icon = Icons.Rounded.Add,
                            contentDescription = "Add RSS feed",
                            tint = accent,
                            onClick = { showAddFeedDialog = true }
                        )
                    }
                }
            }

            // Floating Transparent Liquid Glass Bottom Dock + Mini Player (scrolling layer flows right underneath!)
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                LiquidColors.Background.copy(alpha = 0.24f),
                                LiquidColors.Background.copy(alpha = 0.62f)
                            )
                        )
                    )
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (activeEpisode != null) {
                    val (ep, showTitle) = activeEpisode!!
                    val isYtMini = ep.id.startsWith("ytpod_")
                    val miniPlaying = if (isYtMini) {
                        ytClientController?.playbackState?.isPlaying == true
                    } else {
                        playing
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(glassDockColor())
                            .background(glassSpecularHighlight())
                            .border(0.9.dp, glassBorderColor(), RoundedCornerShape(24.dp))
                            .clickable { showPodcastPlayer = true }
                            .padding(horizontal = 12.dp, vertical = 9.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            PodcastArtwork(ep.artworkUrl, 42.dp, 12.dp)
                            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                Text(
                                    text = ep.title,
                                    color = LiquidColors.TextPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = showTitle,
                                    color = LiquidColors.TextSecondary,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(accent)
                                    .clickable {
                                        if (isYtMini) ytClientController?.togglePlayPause() else onPlayPause()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (miniPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = "Play or pause",
                                    tint = onAccent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                // Transparent Liquid Glass Bottom Dock
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(28.dp))
                        .background(glassDockColor())
                        .background(glassSpecularHighlight())
                        .border(0.9.dp, glassBorderColor(), RoundedCornerShape(28.dp))
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PodcastDockTab.entries.forEach { tab ->
                            val selected = tab == activeTab
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(24.dp))
                                    .background(if (selected) accent.copy(alpha = 0.22f) else Color.Transparent)
                                    .clickable { activeTab = tab }
                                    .padding(horizontal = 8.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally)
                            ) {
                                Icon(
                                    imageVector = tab.icon,
                                    contentDescription = tab.label,
                                    tint = if (selected) accent else LiquidColors.TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = tab.label,
                                    color = if (selected) LiquidColors.TextPrimary else LiquidColors.TextSecondary,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddFeedDialog) {
        AlertDialog(
            onDismissRequest = {
                showAddFeedDialog = false
                errorMessage = null
            },
            title = { Text("Add Podcast by Link") },
            text = {
                Column {
                    OutlinedTextField(
                        value = newFeedUrl,
                        onValueChange = { newFeedUrl = it },
                        singleLine = true,
                        placeholder = { Text("https://example.com/feed.xml") }
                    )
                    if (!errorMessage.isNullOrBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(errorMessage!!, color = Color(0xFFEF4444), style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val trimmed = newFeedUrl.trim()
                        if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) {
                            errorMessage = "Please enter a valid podcast link starting with https://"
                            return@TextButton
                        }
                        scope.launch {
                            val result = repository.load(trimmed)
                            if (result.isSuccess) {
                                sessionStore.addPodcastFeed(trimmed)
                                feedUrls = sessionStore.getSavedPodcastFeeds()
                                newFeedUrl = ""
                                errorMessage = null
                                showAddFeedDialog = false
                            } else {
                                errorMessage = "Could not load RSS feed. Check the URL and internet connection."
                            }
                        }
                    }
                ) { Text("Add") }
            },
            dismissButton = {
                TextButton(onClick = { showAddFeedDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun LiquidGlassIconCircle(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(42.dp)
            .clip(CircleShape)
            .background(glassDockColor())
            .background(glassSpecularHighlight())
            .border(0.9.dp, glassBorderColor(), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription, tint = tint, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun FeaturedPodcastHeroBanner(
    kicker: String,
    headline: String,
    subtitle: String,
    artworkUrl: String?,
    accent: Color,
    isOpening: Boolean,
    onPlayNow: () -> Unit
) {
    val bannerBrush = Brush.linearGradient(
        colors = listOf(
            accent.copy(alpha = 0.88f),
            accent.copy(alpha = 0.62f),
            LiquidColors.SurfaceElevated.copy(alpha = 0.92f)
        )
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(bannerBrush)
            .border(1.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(28.dp))
            .clickable(onClick = onPlayNow)
            .padding(20.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = kicker,
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.4.sp),
                    color = Color.White.copy(alpha = 0.82f),
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = headline,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.80f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(14.dp))
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color(0xFFD9F99D)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        if (isOpening) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = Color(0xFF0F172A)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = Color(0xFF0F172A),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Text(
                            text = "Play Now",
                            color = Color(0xFF0F172A),
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
            Spacer(Modifier.width(12.dp))
            Box(contentAlignment = Alignment.Center) {
                PodcastArtwork(artworkUrl, 96.dp, 22.dp)
            }
        }
    }
}

@Composable
private fun ContinueListeningGlassCard(
    episode: PodcastEpisode,
    showTitle: String,
    progressFraction: Float,
    isDownloaded: Boolean,
    accent: Color,
    onToggleDownload: () -> Unit,
    onClick: () -> Unit
) {
    val pct = (progressFraction * 100f).toInt().coerceIn(0, 100)
    Box(
        modifier = Modifier
            .width(278.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(glassCardColor())
            .background(glassSpecularHighlight())
            .border(0.8.dp, glassBorderColor(), RoundedCornerShape(24.dp))
            .clickable(onClick = onClick)
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PodcastArtwork(episode.artworkUrl, 68.dp, 16.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = episode.title,
                    color = LiquidColors.TextPrimary,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = showTitle,
                    color = LiquidColors.TextSecondary,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(LiquidColors.TextSecondary.copy(alpha = 0.22f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progressFraction.coerceAtLeast(0.06f))
                                .height(5.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(accent)
                        )
                    }
                    Text(
                        text = "$pct%",
                        color = LiquidColors.TextSecondary,
                        style = MaterialTheme.typography.labelSmall
                    )
                    Icon(
                        imageVector = if (isDownloaded) Icons.Rounded.OfflinePin else Icons.Rounded.Download,
                        contentDescription = "Download",
                        tint = if (isDownloaded) accent else LiquidColors.TextSecondary,
                        modifier = Modifier
                            .size(16.dp)
                            .clickable(onClick = onToggleDownload)
                    )
                }
            }
        }
    }
}

@Composable
private fun DirectoryShowGlassCard(
    item: PodcastDirectoryItem,
    isFollowed: Boolean,
    isOpening: Boolean,
    accent: Color,
    onAccent: Color,
    onOpen: () -> Unit,
    onToggleFollow: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(glassCardColor())
            .background(glassSpecularHighlight())
            .border(0.8.dp, glassBorderColor(), RoundedCornerShape(24.dp))
            .clickable(onClick = onOpen)
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PodcastArtwork(item.artworkUrl, 64.dp, 16.dp)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp)
            ) {
                Text(
                    text = item.title,
                    color = LiquidColors.TextPrimary,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = item.author,
                    color = LiquidColors.TextSecondary,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (item.episodeCount > 0) "${item.genre} · ${item.episodeCount} episodes" else item.genre,
                    color = accent,
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (isOpening) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    strokeWidth = 2.dp,
                    color = accent
                )
            } else {
                Surface(
                    modifier = Modifier.clickable(onClick = onToggleFollow),
                    shape = RoundedCornerShape(18.dp),
                    color = if (isFollowed) accent.copy(alpha = 0.20f) else accent,
                    border = if (isFollowed) BorderStroke(0.8.dp, accent.copy(alpha = 0.5f)) else null
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (isFollowed) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Text(
                            text = if (isFollowed) "Following" else "Follow",
                            color = if (isFollowed) LiquidColors.TextPrimary else onAccent,
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GlassEmptyNotice(title: String, subtitle: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(glassCardColor())
            .border(0.8.dp, glassBorderColor(), RoundedCornerShape(24.dp))
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = LiquidColors.TextPrimary,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = LiquidColors.TextSecondary,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun StudioModeToggle(
    isPodcastMode: Boolean,
    onSelectMusic: () -> Unit,
    onSelectPodcast: () -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color = LiquidColors.Accent
) {
    val isLight = LiquidColors.isLightMode
    val containerBg = if (isLight) Color(0xC8FFFFFF) else LiquidColors.SurfaceElevated.copy(alpha = 0.82f)
    val borderCol = if (isLight) Color(0x280F172A) else Color(0x2EFFFFFF)
    val onAccent = LiquidColors.contentOnAccent(accentColor)

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .background(containerBg)
            .border(0.9.dp, borderCol, RoundedCornerShape(24.dp))
            .padding(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(20.dp))
                .background(if (!isPodcastMode) accentColor else Color.Transparent)
                .clickable(onClick = onSelectMusic)
                .padding(horizontal = 14.dp, vertical = 7.dp)
        ) {
            Text(
                text = "Music",
                color = if (!isPodcastMode) onAccent else LiquidColors.TextSecondary,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
            )
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(20.dp))
                .background(if (isPodcastMode) accentColor else Color.Transparent)
                .clickable(onClick = onSelectPodcast)
                .padding(horizontal = 14.dp, vertical = 7.dp)
        ) {
            Text(
                text = "Podcasts",
                color = if (isPodcastMode) onAccent else LiquidColors.TextSecondary,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
            )
        }
    }
}

@Composable
private fun PodcastShowDetail(
    feed: PodcastFeed,
    isFollowed: Boolean,
    sessionStore: SessionStore,
    currentMediaId: String?,
    downloadedIds: Set<String>,
    downloadingIds: Set<String>,
    onBack: () -> Unit,
    onToggleFollow: () -> Unit,
    onToggleDownload: (PodcastEpisode) -> Unit,
    onPlayEpisode: (PodcastEpisode) -> Unit
) {
    val accent = LiquidColors.Accent
    val onAccent = LiquidColors.contentOnAccent(accent)

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(top = 112.dp, bottom = 120.dp)
        ) {
            item {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    PodcastArtwork(feed.show.artworkUrl, 176.dp, 28.dp)
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = feed.show.title,
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = LiquidColors.TextPrimary,
                        textAlign = TextAlign.Center
                    )
                    if (feed.show.author.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = feed.show.author,
                            style = MaterialTheme.typography.bodyMedium,
                            color = accent,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
            item {
                Text(
                    text = "Episodes (${feed.episodes.size})",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = LiquidColors.TextPrimary
                )
            }
            items(feed.episodes, key = { it.id }) { episode ->
                val savedPos = sessionStore.getEpisodeProgress(episode.id)
                EpisodeCard(
                    episode = episode,
                    showTitle = feed.show.title,
                    savedPosMs = savedPos,
                    isPlayingThis = currentMediaId == "podcast:${episode.id}",
                    isDownloaded = episode.id in downloadedIds,
                    isDownloading = episode.id in downloadingIds,
                    onToggleDownload = { onToggleDownload(episode) },
                    onClick = { onPlayEpisode(episode) }
                )
            }
        }

        // Floating Liquid Glass Top Bar on Show Detail
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(LiquidColors.Background.copy(alpha = 0.75f), Color.Transparent)
                    )
                )
                .statusBarsPadding()
                .padding(horizontal = 18.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            LiquidGlassIconCircle(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Back",
                tint = LiquidColors.TextPrimary,
                onClick = onBack
            )
            Surface(
                modifier = Modifier.clickable(onClick = onToggleFollow),
                shape = RoundedCornerShape(20.dp),
                color = if (isFollowed) glassDockColor() else accent,
                border = BorderStroke(0.9.dp, if (isFollowed) glassBorderColor() else Color.Transparent)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = if (isFollowed) Icons.Rounded.DeleteOutline else Icons.Rounded.Add,
                        contentDescription = null,
                        tint = if (isFollowed) LiquidColors.TextPrimary else onAccent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (isFollowed) "Unfollow" else "Follow",
                        color = if (isFollowed) LiquidColors.TextPrimary else onAccent,
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }
    }
}

@Composable
private fun EpisodeCard(
    episode: PodcastEpisode,
    showTitle: String,
    savedPosMs: Long,
    isPlayingThis: Boolean,
    isDownloaded: Boolean,
    isDownloading: Boolean,
    onToggleDownload: () -> Unit,
    onClick: () -> Unit
) {
    val accent = LiquidColors.Accent
    val onAccent = LiquidColors.contentOnAccent(accent)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(glassCardColor())
            .background(glassSpecularHighlight())
            .border(0.8.dp, glassBorderColor(), RoundedCornerShape(24.dp))
            .clickable(onClick = onClick)
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PodcastArtwork(episode.artworkUrl, 58.dp, 14.dp)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(
                    text = episode.title,
                    color = LiquidColors.TextPrimary,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
                val meta = buildString {
                    append(showTitle)
                    if (isDownloaded) append(" · Offline")
                    if (episode.durationMs > 0L) append(" · ${formatDuration(episode.durationMs)}")
                    if (savedPosMs > 10_000L) append(" · Resume ${formatDuration(savedPosMs)}")
                }
                Text(
                    text = meta,
                    color = LiquidColors.TextSecondary,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onToggleDownload,
                modifier = Modifier.size(36.dp)
            ) {
                when {
                    isDownloading -> CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = accent
                    )
                    isDownloaded -> Icon(
                        imageVector = Icons.Rounded.OfflinePin,
                        contentDescription = "Downloaded offline",
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                    else -> Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = "Download episode",
                        tint = LiquidColors.TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(Modifier.width(4.dp))
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(accent),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isPlayingThis) Icons.Rounded.Headphones else Icons.Rounded.PlayArrow,
                    contentDescription = "Play episode",
                    tint = onAccent,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun PodcastEditorialPlayer(
    episode: PodcastEpisode,
    showTitle: String,
    playing: Boolean,
    positionMs: Long,
    durationMs: Long,
    playbackSpeed: Float,
    isDownloaded: Boolean,
    isDownloading: Boolean,
    onToggleDownload: () -> Unit,
    onClose: () -> Unit,
    onPlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    onChangeSpeed: (Float) -> Unit
) {
    val accent = LiquidColors.Accent
    val onAccent = LiquidColors.contentOnAccent(accent)
    val safeDuration = durationMs.coerceAtLeast(1L)
    val fraction = (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    val speeds = listOf(1.0f, 1.25f, 1.5f, 2.0f)

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(top = 64.dp, bottom = 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Large Square Hero Artwork (reference player layout)
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.86f)
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(28.dp))
                    .border(1.dp, glassBorderColor(), RoundedCornerShape(28.dp))
            ) {
                PodcastArtwork(episode.artworkUrl, 320.dp, 30.dp, fillMax = true)
            }

            Spacer(Modifier.height(22.dp))

            Text(
                text = episode.title,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = LiquidColors.TextPrimary,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = showTitle,
                style = MaterialTheme.typography.bodyMedium,
                color = LiquidColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(Modifier.height(24.dp))

            // Interactive Waveform Scrubber
            PodcastWaveformScrubber(
                seed = episode.id.hashCode(),
                progress = fraction,
                accent = accent,
                onSeekFraction = { frac -> onSeekTo((safeDuration * frac).toLong()) }
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = formatDuration(positionMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = LiquidColors.TextSecondary
                )
                Text(
                    text = formatDuration(durationMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = LiquidColors.TextSecondary
                )
            }

            Spacer(Modifier.height(22.dp))

            // Transport Controls (Speed · -10s · Large Accent Play/Pause · +10s · Download)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    modifier = Modifier.clickable {
                        val nextIdx = (speeds.indexOfFirst { kotlin.math.abs(it - playbackSpeed) < 0.05f } + 1) % speeds.size
                        onChangeSpeed(speeds[nextIdx])
                    },
                    shape = RoundedCornerShape(16.dp),
                    color = glassCardColor(),
                    border = BorderStroke(0.8.dp, glassBorderColor())
                ) {
                    Text(
                        text = "${playbackSpeed}x",
                        color = LiquidColors.TextPrimary,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                    )
                }

                IconButton(onClick = { onSeekBy(-10_000L) }) {
                    Icon(
                        imageVector = Icons.Rounded.Replay10,
                        contentDescription = "Rewind 10 seconds",
                        tint = LiquidColors.TextPrimary,
                        modifier = Modifier.size(30.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(68.dp)
                        .clip(CircleShape)
                        .background(accent)
                        .clickable(onClick = onPlayPause),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = "Play or pause",
                        tint = onAccent,
                        modifier = Modifier.size(34.dp)
                    )
                }

                IconButton(onClick = { onSeekBy(10_000L) }) {
                    Icon(
                        imageVector = Icons.Rounded.Forward10,
                        contentDescription = "Forward 10 seconds",
                        tint = LiquidColors.TextPrimary,
                        modifier = Modifier.size(30.dp)
                    )
                }

                IconButton(onClick = onToggleDownload) {
                    if (isDownloading) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = accent)
                    } else {
                        Icon(
                            imageVector = if (isDownloaded) Icons.Rounded.OfflinePin else Icons.Rounded.Download,
                            contentDescription = "Download episode",
                            tint = if (isDownloaded) accent else LiquidColors.TextPrimary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }

            // About Episode Glass Card
            if (episode.description.isNotBlank()) {
                Spacer(Modifier.height(26.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(glassCardColor())
                        .background(glassSpecularHighlight())
                        .border(0.8.dp, glassBorderColor(), RoundedCornerShape(24.dp))
                        .padding(18.dp)
                ) {
                    Column {
                        Text(
                            text = "About Episode",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = LiquidColors.TextPrimary
                        )
                        Spacer(Modifier.height(8.dp))
                        val cleanDesc = remember(episode.description) {
                            episode.description.replace(Regex("<[^>]*>"), " ").replace(Regex("\\s+"), " ").trim()
                        }
                        Text(
                            text = cleanDesc,
                            style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
                            color = LiquidColors.TextSecondary,
                            maxLines = 6,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Floating Liquid Glass Top Bar on Player
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 18.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            LiquidGlassIconCircle(
                icon = Icons.Rounded.KeyboardArrowDown,
                contentDescription = "Close player",
                tint = LiquidColors.TextPrimary,
                onClick = onClose
            )
            Text(
                text = "Podcast Player",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = LiquidColors.TextPrimary
            )
            Spacer(Modifier.size(42.dp))
        }
    }
}

@Composable
private fun PodcastWaveformScrubber(
    seed: Int,
    progress: Float,
    accent: Color,
    onSeekFraction: (Float) -> Unit
) {
    val barCount = 46
    val bars = remember(seed) {
        List(barCount) { idx ->
            val raw = 0.25f + 0.75f * kotlin.math.abs(sin(idx * 0.62 + seed * 0.13)).toFloat()
            raw.coerceIn(0.22f, 1f)
        }
    }
    val inactiveColor = LiquidColors.TextSecondary.copy(alpha = 0.28f)

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    onSeekFraction(frac)
                }
            }
    ) {
        val gap = size.width / barCount
        val barWidth = (gap * 0.56f).coerceAtLeast(3f)
        bars.forEachIndexed { idx, amp ->
            val x = idx * gap + (gap - barWidth) / 2f
            val h = (size.height * amp).coerceAtLeast(6f)
            val y = (size.height - h) / 2f
            val played = (idx.toFloat() / barCount.toFloat()) <= progress
            drawRoundRect(
                color = if (played) accent else inactiveColor,
                topLeft = Offset(x, y),
                size = Size(barWidth, h),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

@Composable
private fun PodcastArtwork(
    url: String?,
    size: Dp,
    cornerRadius: Dp,
    fillMax: Boolean = false
) {
    val shape = RoundedCornerShape(cornerRadius)
    val accent = LiquidColors.Accent
    val mod = if (fillMax) {
        Modifier.fillMaxSize().clip(shape)
    } else {
        Modifier.size(size).clip(shape)
    }

    if (!url.isNullOrBlank()) {
        AsyncImage(
            model = url,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = mod.background(accent.copy(alpha = 0.16f))
        )
    } else {
        Box(
            modifier = mod.background(
                Brush.linearGradient(
                    listOf(accent.copy(alpha = 0.32f), Color(0xFF64DBE8).copy(alpha = 0.22f))
                )
            ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Podcasts,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(if (fillMax) 64.dp else (size * 0.42f))
            )
        }
    }
}
