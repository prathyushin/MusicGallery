package com.prathyushin.musicgallery.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import com.prathyushin.musicgallery.ui.components.MusicGalleryIcons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.SpatialAudio
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prathyushin.musicgallery.data.AppCustomization
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import com.prathyushin.musicgallery.data.FreeMusicMegaAggregator
import com.prathyushin.musicgallery.data.HomeSection
import com.prathyushin.musicgallery.data.LegalCatalogTrack
import com.prathyushin.musicgallery.data.ListeningFocus
import com.prathyushin.musicgallery.data.OfflineDownloadManager
import com.prathyushin.musicgallery.data.StreamingQualityFilter
import com.prathyushin.musicgallery.data.ListeningSessionEngine
import com.prathyushin.musicgallery.data.PrimaryActionKind
import com.prathyushin.musicgallery.data.ExperienceMode
import com.prathyushin.musicgallery.data.UiDesignStyle
import com.prathyushin.musicgallery.data.WeeklyDiscoveryDrop
import com.prathyushin.musicgallery.ui.glassplayer.GlassPlayerHomeScreen
import com.prathyushin.musicgallery.model.AlbumGroup
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.radio.CuratedMix
import com.prathyushin.musicgallery.radio.DaylistMix
import com.prathyushin.musicgallery.radio.MusicMood
import com.prathyushin.musicgallery.ui.LiquidColors
import com.prathyushin.musicgallery.ui.motion.elasticOverscroll
import com.prathyushin.musicgallery.ui.components.ActiveSeason
import com.prathyushin.musicgallery.ui.components.EmptyLibraryState
import com.prathyushin.musicgallery.ui.components.LiquidGlassContainer
import com.prathyushin.musicgallery.ui.components.SectionHeader
import com.prathyushin.musicgallery.ui.components.PlaylistCoverArt
import com.prathyushin.musicgallery.ui.components.TrackArtwork
import com.prathyushin.musicgallery.ui.components.TrackRow
import com.prathyushin.musicgallery.radio.FestivalCalendarEngine
import com.prathyushin.musicgallery.ui.components.rememberHomeGreetingState
import com.prathyushin.musicgallery.ui.components.rememberCurrentHourOfDay
import com.prathyushin.musicgallery.webshield.JioSaavnTrack
import com.prathyushin.musicgallery.webshield.YtClientTrack
import androidx.compose.material3.CircularProgressIndicator

private enum class HomeFilterChip(val label: String) {
    ALL("All"),
    PODCASTS("Podcasts"),
    ROMANCE("Romance"),
    SAD("Sad"),
    PARTY("Party"),
    RECENT("Recent"),
    FAVORITES("Favorites"),
    ALBUMS("Albums")
}

@Composable
fun HomeScreen(
    tracks: List<Track>,
    recentlyAdded: List<Track>,
    mostPlayed: List<Track> = emptyList(),
    recentlyPlayed: List<Track> = emptyList(),
    weatherMix: CuratedMix? = null,
    liveWeatherTempC: Float? = null,
    liveWeatherCode: Int? = null,
    habitMix: CuratedMix? = null,
    daylistMix: DaylistMix? = null,
    weeklyDiscoveryDrop: WeeklyDiscoveryDrop? = null,
    lastCollection: Pair<String, String>? = null,
    onResumeLastCollection: (() -> Unit)? = null,
    rediscoverMix: CuratedMix? = null,
    deepCutsMix: CuratedMix? = null,
    constellationMix: CuratedMix? = null,
    energyFlowMix: CuratedMix? = null,
    similarMix: CuratedMix? = null,
    onSelectMood: (MusicMood) -> Unit = {},
    albums: List<AlbumGroup>,
    currentTrackId: Long?,
    favorites: Set<Long>,
    accentColor: Color,
    activeSeason: ActiveSeason = ActiveSeason.NONE,
    userName: String = "",
    customization: AppCustomization = AppCustomization(),
    onPlayTracks: (List<Track>, Int) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onStartRadio: (Track) -> Unit = {},
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onInspectTrack: (Track) -> Unit,
    onChangeTrackArtwork: (Track) -> Unit = {},
    onOpenAlbum: (AlbumGroup) -> Unit,
    pinnedMixTitles: Set<String> = emptySet(),
    onTogglePinMix: (String) -> Unit = {},
    onSurpriseMe: () -> Unit = {},
    onOpenStudioHub: () -> Unit = {},
    onOpenMix: (String, String, List<Track>) -> Unit,
    listeningFocus: ListeningFocus = ListeningFocus.BOTH,
    onOpenExplore: () -> Unit = {},
    onOpenPodcasts: (() -> Unit)? = null,
    savedStreamTracks: List<Track> = emptyList(),
    ytClientTracks: List<YtClientTrack> = emptyList(),
    jioSaavnTracks: List<JioSaavnTrack> = emptyList(),
    isStreamingCatalogLoading: Boolean = false,
    onPlayYtClientTrack: ((YtClientTrack) -> Unit)? = null,
    onPlayJioSaavnTrack: ((JioSaavnTrack) -> Unit)? = null,
    onPlayStreamTrack: ((Track) -> Unit)? = null,
    onScrollCollapseChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val currentHour = rememberCurrentHourOfDay()
    val activeFestival = remember(currentHour) {
        FestivalCalendarEngine.resolveActiveFestival()
    }
    val homeGreeting = rememberHomeGreetingState(
        hourOfDay = currentHour,
        weatherCode = liveWeatherCode,
        userName = userName,
        activeSeason = activeSeason,
        activeFestival = activeFestival
    )
    var festivalOnlineTracks by remember(activeFestival?.id) { mutableStateOf<List<Track>>(emptyList()) }
    LaunchedEffect(activeFestival?.id) {
        val festival = activeFestival ?: return@LaunchedEffect
        val primaryQuery = festival.discoveryQueries.firstOrNull() ?: return@LaunchedEffect
        val fetched = FreeMusicMegaAggregator.fetchUnifiedPage(
            query = primaryQuery,
            pageIndex = 1,
            limitPerSource = 8
        ).getOrNull().orEmpty().map { it.toTrack() }
        festivalOnlineTracks = fetched
    }
    val festivalTracks = remember(activeFestival?.id, tracks, festivalOnlineTracks) {
        val festival = activeFestival ?: return@remember emptyList()
        val localMatches = FestivalCalendarEngine.matchLocalFestivalTracks(tracks, festival, limit = 8)
        (localMatches + festivalOnlineTracks).distinctBy { it.title.lowercase() to it.artist.lowercase() }.take(16)
    }
    val onAccentColor = LiquidColors.contentOnAccent(accentColor)
    val labelAccent = LiquidColors.readableAccent(accentColor)
    var selectedFilter by rememberSaveable { mutableStateOf(HomeFilterChip.ALL) }

    val favoriteTracks = remember(tracks, savedStreamTracks, favorites) {
        val byId = (tracks + savedStreamTracks).associateBy { it.id }
        favorites.mapNotNull { byId[it] }
    }
    val mode = customization.experienceMode
    val isPurePlayer = mode == ExperienceMode.PURE_PLAYER
    val isFullStudio = mode == ExperienceMode.FULL_STUDIO
    var homeOnlinePicks by remember { mutableStateOf<List<LegalCatalogTrack>>(emptyList()) }
    var homeOnlineLoading by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        homeOnlineLoading = true
        homeOnlinePicks = runCatching {
            FreeMusicMegaAggregator.fetchHomeFeaturedStreamingTracks(limit = 16)
                .getOrNull()
                .orEmpty()
        }.getOrDefault(emptyList())
        homeOnlineLoading = false
    }
    val hasAnyStreamingHomeContent = jioSaavnTracks.isNotEmpty() || ytClientTracks.isNotEmpty() || homeOnlinePicks.isNotEmpty()
    val quickPicks = remember(favoriteTracks, recentlyAdded, tracks) {
        (favoriteTracks + recentlyAdded + tracks)
            .distinctBy { it.id }
            .filter { StreamingQualityFilter.isEligibleHomeTrack(it) }
            .sortedByDescending { track ->
                (if (!track.artworkUri.isNullOrBlank()) 2 else 0) +
                    (if (track.id in favorites) 1 else 0)
            }
            .take(4)
    }
    val featuredQueue = remember(daylistMix, mostPlayed, favoriteTracks, tracks) {
        daylistMix?.tracks?.takeIf { it.isNotEmpty() }
            ?: mostPlayed.takeIf { it.isNotEmpty() }
            ?: favoriteTracks.takeIf { it.isNotEmpty() }
            ?: tracks
    }
    val featuredTrack = featuredQueue.firstOrNull()

    if (customization.uiDesignStyle == UiDesignStyle.GLASS_PLAYER) {
        GlassPlayerHomeScreen(
            tracks = tracks,
            albums = albums,
            recentlyPlayed = recentlyPlayed,
            recentlyAdded = recentlyAdded,
            currentTrackId = currentTrackId,
            accentColor = accentColor,
            userName = userName,
            headline = homeGreeting.headline,
            greeting = homeGreeting.firstOpenSubtext.orEmpty(),
            weatherSubtext = "",
            activeFestival = activeFestival,
            festivalTracks = festivalTracks,
            onPlayTracks = onPlayTracks,
            onShuffleAll = { if (tracks.isNotEmpty()) onPlayTracks(tracks.shuffled(), 0) },
            onOpenAlbum = onOpenAlbum,
            onScrollCollapseChange = onScrollCollapseChange,
            modifier = modifier
        )
        return
    }

    if (customization.uiDesignStyle == UiDesignStyle.MUSIC_UI) {
        MusicUiHomeScreen(
            tracks = tracks,
            albums = albums,
            recentlyPlayed = recentlyPlayed,
            recentlyAdded = recentlyAdded,
            currentTrackId = currentTrackId,
            accentColor = accentColor,
            userName = userName,
            headline = homeGreeting.headline,
            greeting = homeGreeting.firstOpenSubtext.orEmpty(),
            onPlayTracks = onPlayTracks,
            onShuffleAll = { if (tracks.isNotEmpty()) onPlayTracks(tracks.shuffled(), 0) },
            onOpenAlbum = onOpenAlbum,
            modifier = modifier
        )
        return
    }

    if (customization.uiDesignStyle == UiDesignStyle.GALLERY_STUDIO) {
        val listenNowRecents = remember(recentlyPlayed, recentlyAdded, tracks) {
            (recentlyPlayed + recentlyAdded + tracks).distinctBy { it.id }.take(10)
        }
        val studioListState = rememberLazyListState()
        LazyColumn(
            state = studioListState,
            modifier = modifier.fillMaxSize().elasticOverscroll(studioListState).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            contentPadding = PaddingValues(top = 12.dp, bottom = 165.dp)
        ) {
            item {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = homeGreeting.headline,
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.8).sp
                        ),
                        color = LiquidColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val firstOpenLine = homeGreeting.firstOpenSubtext
                    if (!firstOpenLine.isNullOrBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = firstOpenLine,
                            style = MaterialTheme.typography.bodySmall,
                            color = LiquidColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (tracks.isEmpty()) {
                if (hasAnyStreamingHomeContent) {
                    item(key = "gs_home_streaming_shelves") {
                        HomeLiveStreamingShelves(
                            jioSaavnTracks = jioSaavnTracks,
                            ytClientTracks = ytClientTracks,
                            homeOnlinePicks = homeOnlinePicks,
                            accentColor = accentColor,
                            cornerRadius = customization.cornerStyle.cardRadius,
                            onPlayJioSaavnTrack = onPlayJioSaavnTrack,
                            onPlayYtClientTrack = onPlayYtClientTrack,
                            onPlayStreamTrack = onPlayStreamTrack,
                            onPlayTracks = onPlayTracks
                        )
                    }
                } else if (homeOnlineLoading || isStreamingCatalogLoading) {
                    item(key = "gs_home_streaming_loading") {
                        HomeStreamingLoadingCard(accentColor = accentColor)
                    }
                } else {
                    item { EmptyLibraryState() }
                }
            } else {
                if (listenNowRecents.isNotEmpty()) {
                    item {
                        Text(
                            text = "Recents",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = LiquidColors.TextPrimary
                        )
                    }
                    items(listenNowRecents.distinctBy { it.id }.take(6), key = { "bc_rec_${it.id}" }) { track ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    val idx = listenNowRecents.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
                                    onPlayTracks(listenNowRecents, idx)
                                }
                                .padding(vertical = 6.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TrackArtwork(track = track, size = 48.dp, cornerRadius = 10.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (track.id == currentTrackId) labelAccent else LiquidColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = track.artist,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LiquidColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = if (track.id in favorites) Icons.Rounded.Favorite else Icons.Rounded.PlayArrow,
                                contentDescription = "Play",
                                tint = if (track.id in favorites) labelAccent else LiquidColors.TextSecondary.copy(alpha = 0.6f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                if (albums.isNotEmpty()) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                text = "Albums",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = LiquidColors.TextPrimary
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                items(albums.distinctBy { "${it.id}_${it.name}" }.take(18), key = { "bc_alb_${it.id}_${it.name}" }) { album ->
                                    Column(
                                        modifier = Modifier
                                            .width(146.dp)
                                            .clickable { onOpenAlbum(album) }
                                    ) {
                                        album.tracks.firstOrNull()?.let { lead ->
                                            TrackArtwork(track = lead, size = 146.dp, cornerRadius = 16.dp)
                                        }
                                        Spacer(Modifier.height(7.dp))
                                        Text(
                                            text = album.name,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = LiquidColors.TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = album.artist,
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

                if (favoriteTracks.isNotEmpty()) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "Favorites",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = LiquidColors.TextPrimary
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                items(favoriteTracks.distinctBy { it.id }.take(12), key = { "bc_fav_${it.id}" }) { fav ->
                                    Column(
                                        modifier = Modifier
                                            .width(124.dp)
                                            .clickable {
                                                val idx = favoriteTracks.indexOfFirst { it.id == fav.id }.coerceAtLeast(0)
                                                onPlayTracks(favoriteTracks, idx)
                                            }
                                    ) {
                                        TrackArtwork(track = fav, size = 124.dp, cornerRadius = 14.dp)
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            text = fav.title,
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = LiquidColors.TextPrimary,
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
        return
    }

    val homeListState = rememberLazyListState()
    LazyColumn(
        state = homeListState,
        modifier = modifier.fillMaxSize().elasticOverscroll(homeListState).padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        contentPadding = PaddingValues(top = 10.dp, bottom = 165.dp)
    ) {
        // Hybrid Poetic 2-Word Vibe Headline + Once-a-Day Session-Aware Greeting
        item {
            val subtextLine = if (tracks.isEmpty()) {
                when {
                    hasAnyStreamingHomeContent -> "Live picks from JioSaavn, YT & Streaming World"
                    homeOnlineLoading || isStreamingCatalogLoading -> "Loading live streaming picks…"
                    else -> homeGreeting.firstOpenSubtext ?: "Ready to stream from Explore"
                }
            } else {
                homeGreeting.firstOpenSubtext
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp)
            ) {
                Text(
                    text = homeGreeting.headline,
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontSize = 28.sp,
                        lineHeight = 34.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.5).sp
                    ),
                    color = LiquidColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtextLine.isNullOrBlank()) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = subtextLine,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 12.5.sp,
                            lineHeight = 16.sp,
                            letterSpacing = 0.1.sp
                        ),
                        color = LiquidColors.TextSecondary.copy(alpha = 0.86f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Core-loop single-tap primary CTA: shortest path from cold start to audio
        item {
            val primaryAction = remember(listeningFocus, lastCollection, daylistMix, tracks.size, recentlyPlayed) {
                ListeningSessionEngine.resolveHomePrimaryAction(
                    focus = listeningFocus,
                    lastCollection = lastCollection,
                    daylistTitle = daylistMix?.title,
                    daylistCount = daylistMix?.tracks?.size ?: 0,
                    localTrackCount = tracks.size,
                    recentTrack = recentlyPlayed.firstOrNull() ?: tracks.firstOrNull()
                )
            }
            val isLight = LiquidColors.isLightMode
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (isLight) Color(0x140F172A) else Color.White.copy(alpha = 0.06f))
                    .border(0.75.dp, accentColor.copy(alpha = 0.28f), RoundedCornerShape(20.dp))
                    .clickable {
                        when (primaryAction.kind) {
                            PrimaryActionKind.RESUME_LAST -> onResumeLastCollection?.invoke() ?: onSurpriseMe()
                            PrimaryActionKind.PLAY_DAYLIST -> {
                                val list = daylistMix?.tracks.orEmpty()
                                if (list.isNotEmpty()) onPlayTracks(list, 0) else onSurpriseMe()
                            }
                            PrimaryActionKind.SURPRISE_ME -> onSurpriseMe()
                            PrimaryActionKind.DISCOVER_OPEN_MUSIC -> onOpenExplore()
                        }
                    }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = primaryAction.eyebrow,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.5.sp
                        ),
                        color = labelAccent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = primaryAction.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = LiquidColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = primaryAction.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = LiquidColors.TextSecondary.copy(alpha = 0.84f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(accentColor)
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = onAccentColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = primaryAction.actionLabel,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = onAccentColor,
                        maxLines = 1
                    )
                }
            }
        }

        // Clean horizontal filter chips (All / Recent / Favorites / Albums)
        if (tracks.isNotEmpty()) {
            item {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items(HomeFilterChip.entries) { chip ->
                        val active = selectedFilter == chip
                        val chipBg = if (active) accentColor else LiquidColors.GlassDarkFill
                        val chipBorder = if (active) accentColor else LiquidColors.GlassBorder
                        val chipText = if (active) onAccentColor else LiquidColors.TextPrimary
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(chipBg)
                                .border(1.dp, chipBorder, CircleShape)
                                .clickable {
                                    if (chip == HomeFilterChip.PODCASTS && onOpenPodcasts != null) {
                                        onOpenPodcasts()
                                    } else {
                                        selectedFilter = chip
                                    }
                                }
                                .padding(horizontal = 16.dp, vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = chip.label,
                                color = chipText,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                                )
                            )
                        }
                    }
                }
            }
        }

        if (tracks.isEmpty()) {
            if (hasAnyStreamingHomeContent) {
                item(key = "home_live_streaming_shelves") {
                    HomeLiveStreamingShelves(
                        jioSaavnTracks = jioSaavnTracks,
                        ytClientTracks = ytClientTracks,
                        homeOnlinePicks = homeOnlinePicks,
                        accentColor = accentColor,
                        cornerRadius = customization.cornerStyle.cardRadius,
                        onPlayJioSaavnTrack = onPlayJioSaavnTrack,
                        onPlayYtClientTrack = onPlayYtClientTrack,
                        onPlayStreamTrack = onPlayStreamTrack,
                        onPlayTracks = onPlayTracks
                    )
                }
            } else if (homeOnlineLoading || isStreamingCatalogLoading) {
                item(key = "home_live_streaming_loading") {
                    HomeStreamingLoadingCard(accentColor = accentColor)
                }
            } else {
                item {
                    EmptyLibraryState(
                        title = "No local music yet",
                        subtitle = "Grant storage access for local files, or tap Explore to stream online."
                    )
                }
            }
        } else if (selectedFilter == HomeFilterChip.ROMANCE ||
            selectedFilter == HomeFilterChip.SAD ||
            selectedFilter == HomeFilterChip.PARTY
        ) {
            val (moodEnum, moodKeywords, moodSubtitle) = when (selectedFilter) {
                HomeFilterChip.ROMANCE -> Triple(
                    MusicMood.CHILL,
                    listOf("love", "romance", "romantic", "heart", "sweet", "ishq", "prem", "pyar", "soft", "acoustic", "soul"),
                    "Warm, intimate & melodic picks"
                )
                HomeFilterChip.SAD -> Triple(
                    MusicMood.MELANCHOLY,
                    MusicMood.MELANCHOLY.keywords,
                    "Reflective, soulful & late-night tracks"
                )
                else -> Triple(
                    MusicMood.HAPPY,
                    listOf("party", "dance", "club", "dj", "remix", "beat", "happy", "pop", "electro", "energy", "hype"),
                    "Upbeat grooves & high-energy tracks"
                )
            }
            val moodMatches = tracks.filter { t ->
                val hay = "${t.title} ${t.artist} ${t.album}".lowercase()
                moodKeywords.any { kw -> hay.contains(kw) }
            }.ifEmpty { tracks.take(16) }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionHeader(selectedFilter.label, moodSubtitle)
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(accentColor.copy(alpha = 0.18f))
                            .border(1.dp, accentColor.copy(alpha = 0.35f), CircleShape)
                            .clickable { onSelectMood(moodEnum) }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "Start Radio",
                            color = labelAccent,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }
                }
            }
            items(moodMatches.distinctBy { it.id }.take(24), key = { "filter-mood-${selectedFilter.name}-${it.id}" }) { track ->
                TrackRow(
                    track = track,
                    isPlayingCurrent = track.id == currentTrackId,
                    isFavorite = track.id in favorites,
                    onClick = {
                        val idx = moodMatches.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
                        onPlayTracks(moodMatches, idx)
                    },
                    onToggleFavorite = { onToggleFavorite(track.id) },
                    onStartRadio = { onStartRadio(track) },
                    onPlayNext = { onPlayNext(track) },
                    onAddToQueue = { onAddToQueue(track) },
                    onAddToPlaylist = { onAddToPlaylist(track) },
                    onChangeArtwork = { onChangeTrackArtwork(track) },
                    onInspectTrack = { onInspectTrack(track) }
                )
            }
        } else if (selectedFilter == HomeFilterChip.RECENT) {
            val recentList = (recentlyPlayed + recentlyAdded).distinctBy { it.id }
            item {
                SectionHeader("Recently Played & Added", "${recentList.size} recent tracks")
            }
            items(recentList.distinctBy { it.id }, key = { "filter-recent-${it.id}" }) { track ->
                TrackRow(
                    track = track,
                    isPlayingCurrent = track.id == currentTrackId,
                    isFavorite = track.id in favorites,
                    onClick = {
                        val idx = recentList.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
                        onPlayTracks(recentList, idx)
                    },
                    onToggleFavorite = { onToggleFavorite(track.id) },
                    onStartRadio = { onStartRadio(track) },
                    onPlayNext = { onPlayNext(track) },
                    onAddToQueue = { onAddToQueue(track) },
                    onAddToPlaylist = { onAddToPlaylist(track) },
                    onChangeArtwork = { onChangeTrackArtwork(track) },
                    onInspectTrack = { onInspectTrack(track) }
                )
            }
        } else if (selectedFilter == HomeFilterChip.FAVORITES) {
            item {
                SectionHeader("Favorites", "${favoriteTracks.size} liked tracks")
            }
            if (favoriteTracks.isEmpty()) {
                item {
                    EmptyLibraryState(
                        title = "No favorites yet",
                        subtitle = "Tap the heart on any song to build your personal favorites collection."
                    )
                }
            } else {
                items(favoriteTracks.distinctBy { it.id }, key = { "filter-fav-${it.id}" }) { track ->
                    TrackRow(
                        track = track,
                        isPlayingCurrent = track.id == currentTrackId,
                        isFavorite = true,
                        onClick = {
                            val idx = favoriteTracks.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
                            onPlayTracks(favoriteTracks, idx)
                        },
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
        } else if (selectedFilter == HomeFilterChip.ALBUMS) {
            item {
                SectionHeader("Albums", "${albums.size} albums in your library")
            }
            items(albums.distinctBy { "${it.id}-${it.name}" }, key = { "filter-album-${it.id}-${it.name}" }) { album ->
                LiquidGlassContainer(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenAlbum(album) },
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TrackArtwork(
                            track = album.tracks.firstOrNull(),
                            size = 56.dp,
                            cornerRadius = 14.dp
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = album.name,
                                color = LiquidColors.TextPrimary,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${album.artist} · ${album.tracks.size} songs",
                                color = LiquidColors.TextSecondary,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(accentColor.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Open album",
                                tint = labelAccent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        } else {
            // Compact 2x3 "Listen Again" artwork grid with 18dp soft corners and subtle palette glow
            val listenAgainItems = (recentlyPlayed + mostPlayed + tracks).distinctBy { it.id }.take(6)
            if (listenAgainItems.isNotEmpty()) {
                item {
                    SectionHeader("Listen Again", "Quick return to your rotation")
                }
                item {
                    ListenAgainGrid(
                        tracks = listenAgainItems,
                        currentTrackId = currentTrackId,
                        accentColor = accentColor,
                        onPlay = { idx -> onPlayTracks(listenAgainItems, idx) }
                    )
                }
            }

            // Featured editorial "Soundtrack of Today" hero card (inspired by 1000075091.jpg)
            if (featuredTrack != null) {
                item {
                    SectionHeader("Inspired for you", "Curated offline from your listening")
                }
                item {
                    SoundtrackHeroCard(
                        title = daylistMix?.title ?: "Soundtrack of the day",
                        subtitle = daylistMix?.subtitle ?: "Fresh picks · Bold vibes. Made for your mood.",
                        featuredTrack = featuredTrack,
                        trackCount = featuredQueue.size,
                        isFavorite = featuredTrack.id in favorites,
                        accentColor = accentColor,
                        onPlay = { onPlayTracks(featuredQueue, 0) },
                        onToggleFavorite = { onToggleFavorite(featuredTrack.id) },
                        onOpen = {
                            onOpenMix(
                                daylistMix?.title ?: "Soundtrack of the day",
                                daylistMix?.subtitle ?: "Curated from your offline library",
                                featuredQueue
                            )
                        }
                    )
                }
            }

            if (lastCollection != null && onResumeLastCollection != null) {
                item {
                    LiquidGlassContainer(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onResumeLastCollection),
                        shape = RoundedCornerShape(20.dp),
                        tint = LiquidColors.GlassDarkFill
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(
                                    text = "Continue Listening",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.2.sp
                                    ),
                                    color = labelAccent
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = lastCollection.first,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = LiquidColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (lastCollection.second.isNotBlank()) {
                                    Spacer(Modifier.height(1.dp))
                                    Text(
                                        text = lastCollection.second,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = LiquidColors.TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(accentColor),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.PlayArrow,
                                    contentDescription = "Resume",
                                    tint = onAccentColor,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (isFullStudio && daylistMix != null && daylistMix.tracks.isNotEmpty()) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .padding(horizontal = 16.dp)
                                .graphicsLayer {
                                    translationY = -7.dp.toPx()
                                    rotationZ = -1.6f
                                }
                                .clip(RoundedCornerShape(22.dp))
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(
                                            accentColor.copy(alpha = 0.55f),
                                            LiquidColors.CobaltDeep.copy(alpha = 0.45f)
                                        )
                                    )
                                )
                        )
                        LiquidGlassContainer(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenMix(daylistMix.title, daylistMix.subtitle, daylistMix.tracks) },
                            shape = RoundedCornerShape(22.dp),
                            tint = LiquidColors.GlassDarkFill
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                PlaylistCoverArt(tracks = daylistMix.tracks, size = 68.dp, cornerRadius = 16.dp, titleSeed = daylistMix.title)
                                Spacer(Modifier.width(14.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = "YOUR DAYLIST · ${daylistMix.refreshCountdown.uppercase()}",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 0.9.sp
                                        ),
                                        color = labelAccent,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        text = daylistMix.title,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = LiquidColors.TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = "${daylistMix.tracks.size} tracks · ${daylistMix.subtitle}",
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

            if (isFullStudio && weeklyDiscoveryDrop != null && weeklyDiscoveryDrop.tracks.isNotEmpty()) {
                item {
                    LiquidGlassContainer(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onOpenMix(
                                    weeklyDiscoveryDrop.title,
                                    "${weeklyDiscoveryDrop.refreshCountdown} · ${weeklyDiscoveryDrop.subtitle}",
                                    weeklyDiscoveryDrop.tracks
                                )
                            },
                        shape = RoundedCornerShape(22.dp),
                        tint = accentColor.copy(alpha = 0.10f)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TrackArtwork(
                                track = weeklyDiscoveryDrop.tracks.firstOrNull(),
                                size = 56.dp,
                                cornerRadius = 14.dp
                            )
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = "WEEKLY DISCOVERY · ${weeklyDiscoveryDrop.refreshCountdown.uppercase()}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.8.sp
                                    ),
                                    color = labelAccent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = weeklyDiscoveryDrop.title,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = LiquidColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "${weeklyDiscoveryDrop.tracks.size} tracks · ${weeklyDiscoveryDrop.subtitle}",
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

            item {
                val allAvailableMixes = buildList {
                    similarMix?.takeIf { it.tracks.isNotEmpty() }?.let { add(it) }
                    weatherMix?.takeIf { it.tracks.isNotEmpty() }?.let { add(it) }
                    habitMix?.takeIf { it.tracks.isNotEmpty() }?.let { add(it) }
                    constellationMix?.takeIf { it.tracks.isNotEmpty() }?.let { add(it) }
                    deepCutsMix?.takeIf { it.tracks.isNotEmpty() }?.let { add(it) }
                    energyFlowMix?.takeIf { it.tracks.isNotEmpty() }?.let { add(it) }
                    rediscoverMix?.takeIf { it.tracks.isNotEmpty() }?.let { add(it) }
                    if (favoriteTracks.isNotEmpty()) add(CuratedMix("Liked Songs", "Your favorite tracks", favoriteTracks))
                    if (mostPlayed.isNotEmpty()) add(CuratedMix("Most Played", "Your top offline repeats", mostPlayed))
                }
                val pinned = allAvailableMixes.filter { it.title in pinnedMixTitles }

                if (!isPurePlayer) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isFullStudio) {
                            item {
                                Row(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(accentColor)
                                        .clickable(onClick = onSurpriseMe)
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(MusicGalleryIcons.SmartQueue, null, tint = onAccentColor, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "Surprise Me",
                                        color = onAccentColor,
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                                    )
                                }
                            }
                        }
                        items(pinned.distinctBy { it.title }, key = { "pin-${it.title}" }) { mix ->
                            LiquidGlassContainer(
                                modifier = Modifier.clickable { onOpenMix(mix.title, mix.subtitle, mix.tracks) },
                                shape = CircleShape
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.PushPin, null, tint = labelAccent, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = mix.title,
                                        color = LiquidColors.TextPrimary,
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (isFullStudio) {
                item {
                    SectionHeader("Moods & Vibes", "Tailored offline mixes from your acoustic library")
                }
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(MusicMood.entries) { mood ->
                            LiquidGlassContainer(
                                modifier = Modifier.clickable { onSelectMood(mood) },
                                shape = RoundedCornerShape(18.dp)
                            ) {
                                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                                    Text(
                                        text = mood.label,
                                        color = LiquidColors.TextPrimary,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                    )
                                    Text(
                                        text = mood.subtitle,
                                        color = LiquidColors.TextSecondary,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        }
                    }
                }
            }

            val hasMixes = mostPlayed.isNotEmpty() || recentlyPlayed.isNotEmpty() || favoriteTracks.isNotEmpty() ||
                weatherMix != null || habitMix != null || rediscoverMix != null ||
                deepCutsMix != null || constellationMix != null || energyFlowMix != null || similarMix != null
            customization.normalizedHomeSectionOrder().forEach { section ->
                when (section) {
                    HomeSection.SMART_MIXES -> {
                        if (isFullStudio && customization.showSmartMixes && hasMixes) {
                            item {
                                SectionHeader("Smart Mixes", "Auto-curated from your offline listening")
                            }
                            item {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    if (weatherMix != null && weatherMix.tracks.isNotEmpty()) {
                                        item {
                                            SmartMixCard(
                                                title = weatherMix.title,
                                                subtitle = weatherMix.subtitle,
                                                tracks = weatherMix.tracks,
                                                radius = customization.cornerStyle.cardRadius,
                                                onClick = { onOpenMix(weatherMix.title, weatherMix.subtitle, weatherMix.tracks) }
                                            )
                                        }
                                    }
                                    if (habitMix != null && habitMix.tracks.isNotEmpty()) {
                                        item {
                                            SmartMixCard(
                                                title = habitMix.title,
                                                subtitle = habitMix.subtitle,
                                                tracks = habitMix.tracks,
                                                radius = customization.cornerStyle.cardRadius,
                                                onClick = { onOpenMix(habitMix.title, habitMix.subtitle, habitMix.tracks) }
                                            )
                                        }
                                    }
                                    if (rediscoverMix != null && rediscoverMix.tracks.isNotEmpty()) {
                                        item {
                                            SmartMixCard(
                                                title = rediscoverMix.title,
                                                subtitle = rediscoverMix.subtitle,
                                                tracks = rediscoverMix.tracks,
                                                radius = customization.cornerStyle.cardRadius,
                                                onClick = { onOpenMix(rediscoverMix.title, rediscoverMix.subtitle, rediscoverMix.tracks) }
                                            )
                                        }
                                    }
                                    if (similarMix != null && similarMix.tracks.isNotEmpty()) {
                                        item {
                                            SmartMixCard(
                                                title = similarMix.title,
                                                subtitle = similarMix.subtitle,
                                                tracks = similarMix.tracks,
                                                radius = customization.cornerStyle.cardRadius,
                                                onClick = { onOpenMix(similarMix.title, similarMix.subtitle, similarMix.tracks) }
                                            )
                                        }
                                    }
                                    if (constellationMix != null && constellationMix.tracks.isNotEmpty()) {
                                        item {
                                            SmartMixCard(
                                                title = constellationMix.title,
                                                subtitle = constellationMix.subtitle,
                                                tracks = constellationMix.tracks,
                                                radius = customization.cornerStyle.cardRadius,
                                                onClick = { onOpenMix(constellationMix.title, constellationMix.subtitle, constellationMix.tracks) }
                                            )
                                        }
                                    }
                                    if (deepCutsMix != null && deepCutsMix.tracks.isNotEmpty()) {
                                        item {
                                            SmartMixCard(
                                                title = deepCutsMix.title,
                                                subtitle = deepCutsMix.subtitle,
                                                tracks = deepCutsMix.tracks,
                                                radius = customization.cornerStyle.cardRadius,
                                                onClick = { onOpenMix(deepCutsMix.title, deepCutsMix.subtitle, deepCutsMix.tracks) }
                                            )
                                        }
                                    }
                                    if (energyFlowMix != null && energyFlowMix.tracks.isNotEmpty()) {
                                        item {
                                            SmartMixCard(
                                                title = energyFlowMix.title,
                                                subtitle = energyFlowMix.subtitle,
                                                tracks = energyFlowMix.tracks,
                                                radius = customization.cornerStyle.cardRadius,
                                                onClick = { onOpenMix(energyFlowMix.title, energyFlowMix.subtitle, energyFlowMix.tracks) }
                                            )
                                        }
                                    }
                                    if (mostPlayed.isNotEmpty()) {
                                        item {
                                            SmartMixCard(
                                                title = "Most Played",
                                                subtitle = "${mostPlayed.size} tracks",
                                                tracks = mostPlayed,
                                                radius = customization.cornerStyle.cardRadius,
                                                onClick = { onOpenMix("Most Played", "Your top offline repeats", mostPlayed) }
                                            )
                                        }
                                    }
                                    if (recentlyPlayed.isNotEmpty()) {
                                        item {
                                            SmartMixCard(
                                                title = "Recently Played",
                                                subtitle = "${recentlyPlayed.size} tracks",
                                                tracks = recentlyPlayed,
                                                radius = customization.cornerStyle.cardRadius,
                                                onClick = { onOpenMix("Recently Played", "Pick up where you left off", recentlyPlayed) }
                                            )
                                        }
                                    }
                                    if (favoriteTracks.isNotEmpty()) {
                                        item {
                                            SmartMixCard(
                                                title = "Liked Songs",
                                                subtitle = "${favoriteTracks.size} favorites",
                                                tracks = favoriteTracks,
                                                radius = customization.cornerStyle.cardRadius,
                                                onClick = { onOpenMix("Liked Songs", "Your favorite tracks", favoriteTracks) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    HomeSection.TRENDING_ONLINE -> {
                        if (customization.showTrendingOnline && homeOnlinePicks.isNotEmpty()) {
                            item {
                                SectionHeader(
                                    title = "Trending Online",
                                    subtitle = "Popular full-length songs listeners are playing & liking"
                                )
                            }
                            item {
                                val onlineTracks = remember(homeOnlinePicks) { homeOnlinePicks.map { it.toTrack() } }
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    items(
                                        items = homeOnlinePicks.distinctBy { "${it.provider}_${it.id}" },
                                        key = { "home_online_${it.provider}_${it.id}" }
                                    ) { catTrack ->
                                        val engagement = StreamingQualityFilter.formatEngagementLabel(
                                            playCount = catTrack.playCount,
                                            favoriteCount = catTrack.favoriteCount
                                        )
                                        val sourceBadge = OfflineDownloadManager.normalizeSourceBadge(catTrack.provider)
                                        LiquidGlassContainer(
                                            modifier = Modifier
                                                .width(164.dp)
                                                .clickable {
                                                    if (onPlayStreamTrack != null) {
                                                        onPlayStreamTrack(catTrack.toTrack())
                                                    } else {
                                                        val idx = homeOnlinePicks.indexOfFirst {
                                                            it.provider == catTrack.provider && it.id == catTrack.id
                                                        }.coerceAtLeast(0)
                                                        onPlayTracks(onlineTracks, idx)
                                                    }
                                                },
                                            shape = RoundedCornerShape(customization.cornerStyle.cardRadius)
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(10.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(144.dp)
                                                        .clip(RoundedCornerShape(14.dp))
                                                        .background(Color.White.copy(alpha = 0.08f))
                                                ) {
                                                    AsyncImage(
                                                        model = catTrack.artworkUrl,
                                                        contentDescription = catTrack.title,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.fillMaxSize()
                                                    )
                                                    Box(
                                                        modifier = Modifier
                                                            .align(Alignment.TopStart)
                                                            .padding(6.dp)
                                                            .clip(RoundedCornerShape(8.dp))
                                                            .background(Color.Black.copy(alpha = 0.62f))
                                                            .padding(horizontal = 7.dp, vertical = 3.dp)
                                                    ) {
                                                        Text(
                                                            text = sourceBadge,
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
                                                    text = catTrack.title,
                                                    color = LiquidColors.TextPrimary,
                                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = catTrack.artist,
                                                    color = LiquidColors.TextSecondary,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                if (engagement.isNotEmpty()) {
                                                    Text(
                                                        text = engagement,
                                                        color = accentColor,
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            fontSize = 10.sp,
                                                            fontWeight = FontWeight.SemiBold
                                                        ),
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
                    HomeSection.QUICK_PICKS -> {
                        if (customization.showQuickPicks) {
                            item {
                                SectionHeader("Quick Picks", "Jump straight back into your library")
                            }
                            item {
                                val rows = if (quickPicks.size > 2) 2 else 1
                                LazyVerticalGrid(
                                    columns = GridCells.Fixed(2),
                                    modifier = Modifier.height((rows * 90 + (rows - 1) * 12).dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                    userScrollEnabled = false
                                ) {
                                    items(quickPicks.distinctBy { it.id }, key = { it.id }) { track ->
                                        LiquidGlassContainer(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(90.dp)
                                                .clickable {
                                                    val idx = tracks.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
                                                    onPlayTracks(tracks, idx)
                                                },
                                            shape = RoundedCornerShape(18.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxSize().padding(10.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                TrackArtwork(track = track, size = 64.dp, cornerRadius = 12.dp)
                                                Spacer(Modifier.width(10.dp))
                                                Column(Modifier.weight(1f)) {
                                                    Text(
                                                        text = track.title,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis,
                                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                                        color = LiquidColors.TextPrimary
                                                    )
                                                    Text(
                                                        text = track.artist,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = LiquidColors.TextSecondary
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    HomeSection.ALBUMS_RAIL -> {
                        if (customization.showAlbumsRail && albums.isNotEmpty()) {
                            item {
                                SectionHeader("Albums", "Tap any album to explore its tracks")
                            }
                            item {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                    items(albums.distinctBy { "${it.id}-${it.name}" }.take(12), key = { "${it.id}-${it.name}" }) { album ->
                                        Column(
                                            modifier = Modifier
                                                .width(142.dp)
                                                .clickable { onOpenAlbum(album) }
                                        ) {
                                            TrackArtwork(
                                                track = album.tracks.firstOrNull(),
                                                size = 142.dp,
                                                cornerRadius = 18.dp
                                            )
                                            Spacer(Modifier.height(8.dp))
                                            Text(
                                                text = album.name,
                                                color = LiquidColors.TextPrimary,
                                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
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
                                        }
                                    }
                                }
                            }
                        }
                    }
                    HomeSection.RECENTLY_ADDED -> {
                        if (customization.showRecentlyAdded && recentlyAdded.isNotEmpty()) {
                            item {
                                SectionHeader("Recently Added", "Newest audio files on this device")
                            }
                            item {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    items(recentlyAdded.distinctBy { it.id }.take(10), key = { "recent-${it.id}" }) { track ->
                                        LiquidGlassContainer(
                                            modifier = Modifier
                                                .width(136.dp)
                                                .clickable {
                                                    val idx = recentlyAdded.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
                                                    onPlayTracks(recentlyAdded, idx)
                                                },
                                            shape = RoundedCornerShape(18.dp)
                                        ) {
                                            Column(Modifier.padding(10.dp)) {
                                                TrackArtwork(track = track, size = 116.dp, cornerRadius = 14.dp)
                                                Spacer(Modifier.height(8.dp))
                                                Text(
                                                    text = track.title,
                                                    color = LiquidColors.TextPrimary,
                                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = track.artist,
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
                        }
                    }
                }
            }

        }
    }
}

@Composable
private fun SoundtrackHeroCard(
    title: String,
    subtitle: String,
    featuredTrack: Track,
    trackCount: Int,
    isFavorite: Boolean,
    accentColor: Color,
    onPlay: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpen: () -> Unit
) {
    val shape = RoundedCornerShape(24.dp)
    val startBg = if (LiquidColors.isLightMode) Color(0xFF102030) else Color(0xFF0A1824)
    val endBg = accentColor.copy(alpha = 0.85f)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(176.dp)
            .clip(shape)
            .background(Brush.linearGradient(colors = listOf(startBg, endBg)))
            .border(1.dp, Color.White.copy(alpha = 0.18f), shape)
            .clickable(onClick = onOpen)
    ) {
        // Right-aligned artwork framed cleanly inside the editorial hero card
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .width(154.dp)
                .fillMaxHeight()
        ) {
            TrackArtwork(
                track = featuredTrack,
                size = 176.dp,
                cornerRadius = 0.dp,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                startBg,
                                startBg.copy(alpha = 0.45f),
                                Color.Transparent
                            )
                        )
                    )
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxWidth(0.68f)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = title,
                    color = Color.White,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        lineHeight = 25.sp
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(5.dp))
                Text(
                    text = "$subtitle · $trackCount tracks",
                    color = Color.White.copy(alpha = 0.82f),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(14.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .clickable(onClick = onPlay),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Play Soundtrack",
                        tint = Color(0xFF0A141E),
                        modifier = Modifier.size(24.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.18f))
                        .clickable(onClick = onToggleFavorite),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = "Favorite",
                        tint = if (isFavorite) LiquidColors.CrimsonGlow else Color.White,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SmartMixCard(
    title: String,
    subtitle: String,
    tracks: List<Track>,
    radius: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit
) {
    val cardShape = RoundedCornerShape(radius)
    LiquidGlassContainer(
        modifier = Modifier
            .width(164.dp)
            .height(200.dp)
            .clickable(onClick = onClick),
        shape = cardShape
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            PlaylistCoverArt(
                tracks = tracks,
                modifier = Modifier.fillMaxSize(),
                cornerRadius = radius,
                titleSeed = title
            )
            // Keep top 55% crystal clear; crisp bottom scrim for high-contrast title readability
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to Color.Transparent,
                                0.54f to Color.Transparent,
                                0.78f to Color(0xBD04141E),
                                1.0f to Color(0xF004141E)
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 12.dp)
            ) {
                Text(
                    text = title,
                    color = Color(0xFFF5F8FA),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = Color(0xFFD0DCE6),
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

internal fun formatTimeOfDayGreeting(hourOfDay: Int): String = when (hourOfDay) {
    in 5..11 -> "Good morning"
    in 12..16 -> "Good afternoon"
    in 17..20 -> "Good evening"
    else -> "Good night"
}

internal fun formatWeatherWhisper(
    weatherCode: Int?,
    temperatureC: Float?,
    hourOfDay: Int
): String {
    if (weatherCode != null) {
        when (weatherCode) {
            95, 96, 99 -> return "Stormy out there, right? Stay in with a cozy mix."
            63, 65, 81, 82 -> return "Heavy rain outside, right? Warm up with a cozy mix."
            51, 53, 55, 56, 57, 61, 66, 67, 80 -> return "Raining outside, right? Perfect for a chill vibe."
            71, 73, 75, 77, 85, 86 -> return "Too cold and snowy out — warm up with a mix?"
            45, 48 -> return "Misty outside, right? Settle in with mellow tracks."
        }
    }
    if (temperatureC != null) {
        if (temperatureC <= 17f) return "Too cold out there — warm up with a mix?"
        if (temperatureC >= 32f) return "Too hot out there — cool down with a track?"
    }
    if (weatherCode != null && weatherCode in setOf(0, 1, 2, 3)) {
        return "Good weather out, right? Ready for some music?"
    }
    return when (hourOfDay) {
        in 5..11 -> "Fresh morning ahead — ease in with a track?"
        in 12..16 -> "Keeping the afternoon flowing?"
        in 17..20 -> "Unwinding for the evening?"
        else -> "Quiet night — ready for late-night tracks?"
    }
}


@Composable
private fun ListenAgainGrid(
    tracks: List<Track>,
    currentTrackId: Long?,
    accentColor: Color,
    onPlay: (Int) -> Unit
) {
    val rows = remember(tracks) { tracks.chunked(3) }
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        rows.forEachIndexed { rowIdx, rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                rowItems.forEachIndexed { colIdx, track ->
                    val flatIndex = rowIdx * 3 + colIdx
                    ListenAgainCard(
                        track = track,
                        isPlaying = track.id == currentTrackId,
                        glowColor = accentColor.copy(alpha = 0.18f),
                        onClick = { onPlay(flatIndex) },
                        modifier = Modifier.weight(1f)
                    )
                }
                repeat(3 - rowItems.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ListenAgainCard(
    track: Track,
    isPlaying: Boolean,
    glowColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cardShape = RoundedCornerShape(18.dp)
    val isLight = LiquidColors.isLightMode
    val surfaceColor = if (isLight) Color(0x140F172A) else Color.White.copy(alpha = 0.055f)
    val borderColor = if (isPlaying) glowColor.copy(alpha = 0.75f) else LiquidColors.GlassBorder.copy(alpha = 0.65f)

    Box(
        modifier = modifier
            .clip(cardShape)
            .background(
                Brush.radialGradient(
                    colors = listOf(glowColor, surfaceColor)
                )
            )
            .border(if (isPlaying) 1.25.dp else 0.75.dp, borderColor, cardShape)
            .clickable(onClick = onClick)
            .padding(8.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                TrackArtwork(
                    track = track,
                    size = 96.dp,
                    cornerRadius = 12.dp,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Text(
                text = track.title,
                color = LiquidColors.TextPrimary,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = track.artist,
                color = LiquidColors.TextSecondary.copy(alpha = 0.82f),
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}


@Composable
private fun HomeStreamingLoadingCard(accentColor: Color) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = 0.05f))
            .border(0.75.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(18.dp))
            .padding(horizontal = 16.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CircularProgressIndicator(
            color = accentColor,
            strokeWidth = 2.dp,
            modifier = Modifier.size(20.dp)
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "Loading Streaming World, YT & JioSaavn…",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = LiquidColors.TextPrimary
            )
            Text(
                text = "No storage permission needed to stream live music",
                style = MaterialTheme.typography.bodySmall,
                color = LiquidColors.TextSecondary
            )
        }
    }
}

@Composable
private fun HomeLiveStreamingShelves(
    jioSaavnTracks: List<JioSaavnTrack>,
    ytClientTracks: List<YtClientTrack>,
    homeOnlinePicks: List<LegalCatalogTrack>,
    accentColor: Color,
    cornerRadius: androidx.compose.ui.unit.Dp,
    onPlayJioSaavnTrack: ((JioSaavnTrack) -> Unit)?,
    onPlayYtClientTrack: ((YtClientTrack) -> Unit)?,
    onPlayStreamTrack: ((Track) -> Unit)?,
    onPlayTracks: (List<Track>, Int) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        if (jioSaavnTracks.isNotEmpty() && onPlayJioSaavnTrack != null) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(
                    title = "JioSaavn Top Hits",
                    subtitle = "Trending Indian & regional hits · instant playback"
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(
                        items = jioSaavnTracks.filter { it.songId.isNotBlank() }.distinctBy { it.songId }.take(14),
                        key = { "home_jio_${it.songId}" }
                    ) { jsTrack ->
                        HomeStreamArtworkCard(
                            title = jsTrack.title,
                            artist = jsTrack.artist,
                            artworkUrl = jsTrack.artworkUrl,
                            badgeText = "JioSaavn",
                            badgeColor = Color(0xFF2BC5B4),
                            cornerRadius = cornerRadius,
                            onClick = { onPlayJioSaavnTrack(jsTrack) }
                        )
                    }
                }
            }
        }

        if (ytClientTracks.isNotEmpty() && onPlayYtClientTrack != null) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(
                    title = "Streaming World · YT",
                    subtitle = "Fresh trending tracks ready to play"
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(
                        items = ytClientTracks.filter { it.videoId.isNotBlank() }.distinctBy { it.videoId }.take(14),
                        key = { "home_yt_${it.videoId}" }
                    ) { ytTrack ->
                        HomeStreamArtworkCard(
                            title = ytTrack.title,
                            artist = ytTrack.artist,
                            artworkUrl = ytTrack.artworkUrl,
                            badgeText = "YT",
                            badgeColor = accentColor,
                            cornerRadius = cornerRadius,
                            onClick = { onPlayYtClientTrack(ytTrack) }
                        )
                    }
                }
            }
        }

        if (homeOnlinePicks.isNotEmpty()) {
            val onlineTracks = remember(homeOnlinePicks) { homeOnlinePicks.map { it.toTrack() } }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(
                    title = "Open Catalog Picks",
                    subtitle = "Free full-length tracks across Audius, Archive & Jamendo"
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(
                        items = homeOnlinePicks.filter { it.id.isNotBlank() }.distinctBy { "${it.provider}_${it.id}" }.take(14),
                        key = { "home_open_empty_${it.provider}_${it.id}" }
                    ) { catTrack ->
                        val sourceBadge = OfflineDownloadManager.normalizeSourceBadge(catTrack.provider)
                        HomeStreamArtworkCard(
                            title = catTrack.title,
                            artist = catTrack.artist,
                            artworkUrl = catTrack.artworkUrl.orEmpty(),
                            badgeText = sourceBadge,
                            badgeColor = accentColor,
                            cornerRadius = cornerRadius,
                            onClick = {
                                if (onPlayStreamTrack != null) {
                                    onPlayStreamTrack(catTrack.toTrack())
                                } else {
                                    val idx = homeOnlinePicks.indexOfFirst {
                                        it.provider == catTrack.provider && it.id == catTrack.id
                                    }.coerceAtLeast(0)
                                    onPlayTracks(onlineTracks, idx)
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeStreamArtworkCard(
    title: String,
    artist: String,
    artworkUrl: String,
    badgeText: String,
    badgeColor: Color,
    cornerRadius: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit
) {
    LiquidGlassContainer(
        modifier = Modifier
            .width(156.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(cornerRadius)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(136.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.08f))
            ) {
                AsyncImage(
                    model = artworkUrl.ifBlank { null },
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black.copy(alpha = 0.68f))
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = badgeColor,
                        maxLines = 1
                    )
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.65f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Play $title",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = LiquidColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = artist.ifBlank { badgeText },
                style = MaterialTheme.typography.bodySmall,
                color = LiquidColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
