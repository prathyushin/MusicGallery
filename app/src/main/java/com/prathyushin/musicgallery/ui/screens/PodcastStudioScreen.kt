package com.prathyushin.musicgallery.ui.screens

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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.RssFeed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.prathyushin.musicgallery.data.SessionStore
import com.prathyushin.musicgallery.model.PodcastEpisode
import com.prathyushin.musicgallery.podcast.PodcastFeed
import com.prathyushin.musicgallery.podcast.PodcastFeedRepository
import com.prathyushin.musicgallery.ui.components.formatDuration
import kotlinx.coroutines.launch
import kotlin.math.sin

private object StudioLightColors {
    val Canvas = Color(0xFFF8F6F2)
    val Card = Color(0xFFFFFFFF)
    val CardMuted = Color(0xFFF1EEE8)
    val Ink = Color(0xFF141824)
    val InkSecondary = Color(0xFF6B7080)
    val Amber = Color(0xFFF6A623)
    val AmberSoft = Color(0xFFFFF3DC)
    val Navy = Color(0xFF1A2B49)
    val Border = Color(0xFFE6E1D8)
}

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
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val repository = remember { PodcastFeedRepository() }
    val scope = rememberCoroutineScope()
    var downloadedIds by remember { mutableStateOf(repository.getDownloadedEpisodeIds(context)) }
    var downloadingIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    fun toggleDownload(episode: PodcastEpisode) {
        if (episode.id in downloadingIds) return
        if (episode.id in downloadedIds) {
            repository.deleteDownload(context, episode)
            downloadedIds = repository.getDownloadedEpisodeIds(context)
        } else {
            downloadingIds = downloadingIds + episode.id
            scope.launch {
                repository.downloadEpisode(context, episode)
                downloadingIds = downloadingIds - episode.id
                downloadedIds = repository.getDownloadedEpisodeIds(context)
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

    LaunchedEffect(feedUrls) {
        if (feedUrls.isEmpty()) {
            feeds = emptyList()
            return@LaunchedEffect
        }
        loading = true
        val loaded = mutableListOf<PodcastFeed>()
        feedUrls.forEach { url ->
            repository.load(url).onSuccess { loaded += it }
        }
        feeds = loaded
        loading = false
    }

    LaunchedEffect(activeEpisode?.first?.id, positionMs) {
        val ep = activeEpisode?.first ?: return@LaunchedEffect
        if (currentMediaId == "podcast:${ep.id}" && positionMs > 0L) {
            sessionStore.saveEpisodeProgress(ep.id, positionMs)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(StudioLightColors.Canvas)
    ) {
        if (showPodcastPlayer && activeEpisode != null) {
            val (episode, showTitle) = activeEpisode!!
            PodcastEditorialPlayer(
                episode = episode,
                showTitle = showTitle,
                playing = playing && currentMediaId == "podcast:${episode.id}",
                positionMs = if (currentMediaId == "podcast:${episode.id}") positionMs else sessionStore.getEpisodeProgress(episode.id),
                durationMs = if (durationMs > 0L && currentMediaId == "podcast:${episode.id}") durationMs else episode.durationMs,
                playbackSpeed = playbackSpeed,
                onClose = { showPodcastPlayer = false },
                onPlayPause = {
                    if (currentMediaId == "podcast:${episode.id}") {
                        onPlayPause()
                    } else {
                        onPlayEpisode(repository.resolvePlayableEpisode(context, episode), showTitle, sessionStore.getEpisodeProgress(episode.id))
                    }
                },
                onSeekTo = onSeekTo,
                onSeekBy = onSeekBy,
                onChangeSpeed = onChangeSpeed
            )
        } else if (selectedFeed != null) {
            val feed = selectedFeed!!
            PodcastShowDetail(
                feed = feed,
                sessionStore = sessionStore,
                currentMediaId = currentMediaId,
                downloadedIds = downloadedIds,
                downloadingIds = downloadingIds,
                onBack = { selectedFeed = null },
                onRemoveFeed = {
                    sessionStore.removePodcastFeed(feed.show.feedUrl.orEmpty())
                    feedUrls = sessionStore.getSavedPodcastFeeds()
                    selectedFeed = null
                },
                onToggleDownload = ::toggleDownload,
                onPlayEpisode = { episode ->
                    activeEpisode = episode to feed.show.title
                    val resumeAt = sessionStore.getEpisodeProgress(episode.id)
                    onPlayEpisode(repository.resolvePlayableEpisode(context, episode), feed.show.title, resumeAt)
                    showPodcastPlayer = true
                }
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                contentPadding = PaddingValues(top = 12.dp, bottom = 110.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StudioModeToggle(
                            isPodcastMode = true,
                            onSelectMusic = onSwitchToMusic,
                            onSelectPodcast = {}
                        )
                        Surface(
                            modifier = Modifier
                                .size(42.dp)
                                .clickable { showAddFeedDialog = true },
                            shape = CircleShape,
                            color = StudioLightColors.Amber
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Add, "Add RSS feed", tint = StudioLightColors.Card)
                            }
                        }
                    }
                }

                item {
                    Column {
                        Text(
                            text = "PODCAST STUDIO",
                            style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.2.sp),
                            color = StudioLightColors.Amber,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Listen to your\nfavorite shows.",
                            style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
                            color = StudioLightColors.Ink
                        )
                    }
                }

                if (loading) {
                    item {
                        Box(Modifier.fillMaxWidth().padding(vertical = 32.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = StudioLightColors.Amber)
                        }
                    }
                }

                if (feeds.isEmpty() && !loading) {
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(28.dp),
                            color = StudioLightColors.Card,
                            shadowElevation = 2.dp
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(CircleShape)
                                        .background(StudioLightColors.AmberSoft),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.RssFeed,
                                        contentDescription = null,
                                        tint = StudioLightColors.Amber,
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                                Spacer(Modifier.height(14.dp))
                                Text(
                                    text = "RSS-First Podcast Studio",
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = StudioLightColors.Ink
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "Add any podcast RSS feed URL to subscribe, browse episodes, and resume where you left off.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = StudioLightColors.InkSecondary,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(Modifier.height(18.dp))
                                Surface(
                                    modifier = Modifier.clickable { showAddFeedDialog = true },
                                    shape = RoundedCornerShape(22.dp),
                                    color = StudioLightColors.Navy
                                ) {
                                    Text(
                                        text = "Add RSS Feed",
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp)
                                    )
                                }
                            }
                        }
                    }
                } else if (feeds.isNotEmpty()) {
                    item {
                        val featured = feeds.first()
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedFeed = featured },
                            shape = RoundedCornerShape(28.dp),
                            color = StudioLightColors.Amber
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(18.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = "SUBSCRIBED SHOW",
                                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.2.sp),
                                        color = StudioLightColors.Navy
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = featured.show.title,
                                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                        color = StudioLightColors.Ink,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = "${featured.episodes.size} episodes",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = StudioLightColors.Navy
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                PodcastArtwork(featured.show.artworkUrl, 86.dp, 22.dp)
                            }
                        }
                    }

                    item {
                        Text(
                            text = "Your Shows",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = StudioLightColors.Ink
                        )
                        Spacer(Modifier.height(10.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(feeds, key = { it.show.id }) { feed ->
                                Surface(
                                    modifier = Modifier
                                        .width(146.dp)
                                        .clickable { selectedFeed = feed },
                                    shape = RoundedCornerShape(22.dp),
                                    color = StudioLightColors.Card,
                                    shadowElevation = 1.dp
                                ) {
                                    Column(Modifier.padding(10.dp)) {
                                        PodcastArtwork(feed.show.artworkUrl, 126.dp, 16.dp)
                                        Spacer(Modifier.height(8.dp))
                                        Text(
                                            text = feed.show.title,
                                            color = StudioLightColors.Ink,
                                            fontWeight = FontWeight.Bold,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = feed.show.author.ifBlank { "${feed.episodes.size} episodes" },
                                            color = StudioLightColors.InkSecondary,
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    val latestEpisodes = feeds.flatMap { feed ->
                        feed.episodes.take(4).map { it to feed.show.title }
                    }
                    if (latestEpisodes.isNotEmpty()) {
                        item {
                            Text(
                                text = "Latest Episodes",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = StudioLightColors.Ink
                            )
                        }
                        items(latestEpisodes, key = { it.first.id }) { (episode, showTitle) ->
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
        }

        if (!showPodcastPlayer && activeEpisode != null) {
            val (ep, showTitle) = activeEpisode!!
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .fillMaxWidth()
                    .clickable { showPodcastPlayer = true },
                shape = RoundedCornerShape(24.dp),
                color = StudioLightColors.Navy,
                shadowElevation = 6.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PodcastArtwork(ep.artworkUrl, 44.dp, 12.dp)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(
                            text = ep.title,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = showTitle,
                            color = Color.White.copy(alpha = 0.72f),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1
                        )
                    }
                    IconButton(onClick = onPlayPause) {
                        Icon(
                            imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = "Play or pause",
                            tint = StudioLightColors.Amber
                        )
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
            title = { Text("Subscribe to RSS Feed") },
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
                        Text(errorMessage!!, color = Color(0xFFD32F2F), style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val trimmed = newFeedUrl.trim()
                        if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) {
                            errorMessage = "Enter a valid http:// or https:// RSS feed URL."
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
fun StudioModeToggle(
    isPodcastMode: Boolean,
    onSelectMusic: () -> Unit,
    onSelectPodcast: () -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color = com.prathyushin.musicgallery.ui.LiquidColors.Accent
) {
    val isLight = isPodcastMode || com.prathyushin.musicgallery.ui.LiquidColors.isLightMode
    val containerBg = if (isLight) Color(0xE8FFFFFF) else Color(0xCC101820)
    val borderCol = if (isLight) Color(0x220F172A) else Color(0x26FFFFFF)
    val onAccent = com.prathyushin.musicgallery.ui.LiquidColors.contentOnAccent(accentColor)

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .background(containerBg)
            .border(1.dp, borderCol, RoundedCornerShape(24.dp))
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
                color = if (!isPodcastMode) onAccent else StudioLightColors.InkSecondary,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
            )
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(20.dp))
                .background(if (isPodcastMode) StudioLightColors.Navy else Color.Transparent)
                .clickable(onClick = onSelectPodcast)
                .padding(horizontal = 14.dp, vertical = 7.dp)
        ) {
            Text(
                text = "Podcasts",
                color = if (isPodcastMode) Color.White else com.prathyushin.musicgallery.ui.LiquidColors.TextSecondary,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
            )
        }
    }
}

@Composable
private fun PodcastShowDetail(
    feed: PodcastFeed,
    sessionStore: SessionStore,
    currentMediaId: String?,
    downloadedIds: Set<String>,
    downloadingIds: Set<String>,
    onBack: () -> Unit,
    onRemoveFeed: () -> Unit,
    onToggleDownload: (PodcastEpisode) -> Unit,
    onPlayEpisode: (PodcastEpisode) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 10.dp, bottom = 110.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = StudioLightColors.Ink)
                }
                IconButton(onClick = onRemoveFeed) {
                    Icon(Icons.Rounded.DeleteOutline, "Unsubscribe", tint = StudioLightColors.InkSecondary)
                }
            }
        }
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
                    color = StudioLightColors.Ink,
                    textAlign = TextAlign.Center
                )
                if (feed.show.author.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = feed.show.author,
                        style = MaterialTheme.typography.bodyMedium,
                        color = StudioLightColors.Amber,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
        item {
            Text(
                text = "Episodes (${feed.episodes.size})",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = StudioLightColors.Ink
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
    Surface(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(22.dp),
        color = StudioLightColors.Card,
        shadowElevation = 1.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PodcastArtwork(episode.artworkUrl, 58.dp, 14.dp)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(
                    text = episode.title,
                    color = StudioLightColors.Ink,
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
                    color = StudioLightColors.InkSecondary,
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
                        color = StudioLightColors.Navy
                    )
                    isDownloaded -> Icon(
                        imageVector = Icons.Rounded.OfflinePin,
                        contentDescription = "Downloaded offline (tap to remove)",
                        tint = StudioLightColors.Navy,
                        modifier = Modifier.size(20.dp)
                    )
                    else -> Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = "Download episode",
                        tint = StudioLightColors.InkSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(Modifier.width(4.dp))
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(if (isPlayingThis) StudioLightColors.Navy else StudioLightColors.Amber),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isPlayingThis) Icons.Rounded.Headphones else Icons.Rounded.PlayArrow,
                    contentDescription = "Play episode",
                    tint = Color.White,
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
    onClose: () -> Unit,
    onPlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    onChangeSpeed: (Float) -> Unit
) {
    val speeds = listOf(1.0f, 1.25f, 1.5f, 2.0f, 2.5f, 3.0f)
    val effectiveDuration = durationMs.coerceAtLeast(1L)
    val progress = (positionMs.toFloat() / effectiveDuration.toFloat()).coerceIn(0f, 1f)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(StudioLightColors.AmberSoft, StudioLightColors.Canvas, StudioLightColors.Card)
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose) {
                Icon(Icons.Rounded.KeyboardArrowDown, "Close podcast player", tint = StudioLightColors.Ink)
            }
            Text(
                text = "EPISODE",
                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.2.sp),
                color = StudioLightColors.InkSecondary
            )
            Surface(
                modifier = Modifier.clickable {
                    val nextIdx = (speeds.indexOf(playbackSpeed) + 1) % speeds.size
                    onChangeSpeed(speeds[nextIdx])
                },
                shape = RoundedCornerShape(14.dp),
                color = StudioLightColors.CardMuted
            ) {
                Text(
                    text = "${playbackSpeed}x",
                    color = StudioLightColors.Navy,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }

        Spacer(Modifier.height(22.dp))

        Box(
            modifier = Modifier
                .size(240.dp)
                .clip(CircleShape)
                .border(8.dp, StudioLightColors.Amber.copy(alpha = 0.22f), CircleShape)
                .padding(10.dp)
        ) {
            PodcastArtwork(episode.artworkUrl, 220.dp, 110.dp, Modifier.fillMaxSize())
        }

        Spacer(Modifier.height(24.dp))

        Text(
            text = episode.title,
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            color = StudioLightColors.Ink,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = showTitle,
            style = MaterialTheme.typography.bodyMedium,
            color = StudioLightColors.InkSecondary
        )

        Spacer(Modifier.height(28.dp))

        EditorialWaveform(
            seedKey = episode.id.hashCode(),
            progress = progress,
            onSeekFraction = { frac -> onSeekTo((frac * effectiveDuration).toLong()) },
            modifier = Modifier.fillMaxWidth().height(48.dp)
        )

        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(formatDuration(positionMs), color = StudioLightColors.InkSecondary, style = MaterialTheme.typography.labelSmall)
            Text(formatDuration(effectiveDuration), color = StudioLightColors.InkSecondary, style = MaterialTheme.typography.labelSmall)
        }

        Spacer(Modifier.weight(1f))

        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 32.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { onSeekBy(-10_000L) }, modifier = Modifier.size(52.dp)) {
                Icon(Icons.Rounded.Replay10, "Back 10s", tint = StudioLightColors.Navy, modifier = Modifier.size(30.dp))
            }
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(StudioLightColors.Amber)
                    .clickable(onClick = onPlayPause),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = "Play or pause",
                    tint = Color.White,
                    modifier = Modifier.size(36.dp)
                )
            }
            IconButton(onClick = { onSeekBy(10_000L) }, modifier = Modifier.size(52.dp)) {
                Icon(Icons.Rounded.Forward10, "Forward 10s", tint = StudioLightColors.Navy, modifier = Modifier.size(30.dp))
            }
        }
    }
}

@Composable
private fun EditorialWaveform(
    seedKey: Int,
    progress: Float,
    onSeekFraction: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val barCount = 42
    val bars = remember(seedKey) {
        List(barCount) { i ->
            val wave = (sin(i * 0.52 + (seedKey % 5)) * 0.4 + 0.55).toFloat()
            wave.coerceIn(0.2f, 1f)
        }
    }
    Canvas(
        modifier = modifier.pointerInput(seedKey) {
            detectTapGestures { offset ->
                onSeekFraction((offset.x / size.width.toFloat()).coerceIn(0f, 1f))
            }
        }
    ) {
        val gap = 4.dp.toPx()
        val barWidth = ((size.width - gap * (barCount - 1)) / barCount).coerceAtLeast(2f)
        val centerY = size.height / 2f
        bars.forEachIndexed { idx, amp ->
            val played = (idx.toFloat() / barCount.toFloat()) <= progress
            val h = (size.height * amp).coerceAtLeast(6f)
            drawRoundRect(
                color = if (played) StudioLightColors.Amber else StudioLightColors.Navy.copy(alpha = 0.20f),
                topLeft = Offset(idx * (barWidth + gap), centerY - h / 2f),
                size = Size(barWidth, h),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

@Composable
private fun PodcastArtwork(
    url: String?,
    size: androidx.compose.ui.unit.Dp,
    cornerRadius: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(StudioLightColors.AmberSoft),
        contentAlignment = Alignment.Center
    ) {
        if (!url.isNullOrBlank()) {
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.Podcasts,
                contentDescription = null,
                tint = StudioLightColors.Amber,
                modifier = Modifier.size((size / 2.6f).coerceAtLeast(20.dp))
            )
        }
    }
}
