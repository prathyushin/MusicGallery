package com.prathyushin.musicgallery

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import com.prathyushin.musicgallery.library.RealLibraryViewModel
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.playback.PlaybackController
import com.prathyushin.musicgallery.ui.MusicGalleryTheme
import com.prathyushin.musicgallery.ui.components.AppDestination
import com.prathyushin.musicgallery.ui.components.ArtworkPalette
import com.prathyushin.musicgallery.ui.components.ArtworkRepository
import com.prathyushin.musicgallery.ui.components.LiquidAuraBackground
import com.prathyushin.musicgallery.ui.components.LiquidBottomNav
import com.prathyushin.musicgallery.ui.components.LiquidMiniPlayer
import com.prathyushin.musicgallery.ui.screens.CollectionDetail
import com.prathyushin.musicgallery.ui.screens.CollectionDetailScreen
import com.prathyushin.musicgallery.ui.screens.HomeScreen
import com.prathyushin.musicgallery.ui.screens.LibraryScreen
import com.prathyushin.musicgallery.ui.screens.LibraryTab
import com.prathyushin.musicgallery.ui.screens.NowPlayingScreen
import com.prathyushin.musicgallery.ui.screens.SearchScreen
import com.prathyushin.musicgallery.ui.screens.StatsScreen

class MainActivity : ComponentActivity() {
    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) recreate()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (!hasAudioPermission()) requestAudioPermission()
        setContent { MusicGalleryApp(this) }
    }

    fun hasAudioPermission(): Boolean {
        val permission = if (Build.VERSION.SDK_INT >= 33) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        return ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
    }

    private fun requestAudioPermission() {
        val permission = if (Build.VERSION.SDK_INT >= 33) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        permissionLauncher.launch(permission)
    }
}

@Composable
fun MusicGalleryApp(activity: ComponentActivity) {
    val context = LocalContext.current
    val libraryViewModel = remember(activity) {
        ViewModelProvider(activity)[RealLibraryViewModel::class.java]
    }
    val tracks by libraryViewModel.tracks.collectAsState()
    val albums by libraryViewModel.albums.collectAsState()
    val artists by libraryViewModel.artists.collectAsState()
    val folders by libraryViewModel.folders.collectAsState()
    val recentlyAdded by libraryViewModel.recentlyAdded.collectAsState()
    val favorites by libraryViewModel.favorites.collectAsState()
    val playlists by libraryViewModel.playlists.collectAsState()
    val weeklyStats by libraryViewModel.weeklyStats.collectAsState()

    val tracksById = remember(tracks) { tracks.associateBy { it.id } }

    var destination by remember { mutableStateOf(AppDestination.HOME) }
    var libraryTab by remember { mutableStateOf(LibraryTab.SONGS) }
    var activeDetail by remember { mutableStateOf<CollectionDetail?>(null) }
    var showPlayer by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var trackForPlaylistDialog by remember { mutableStateOf<Track?>(null) }
    var activePalette by remember { mutableStateOf(ArtworkPalette.Default) }

    val controller = remember {
        PlaybackController(activity.applicationContext) { startedTrackId ->
            libraryViewModel.tracks.value.firstOrNull { it.id == startedTrackId }?.let {
                libraryViewModel.recordTrackPlay(it)
            }
        }
    }

    val playing by controller.isPlaying.collectAsState()
    val currentMediaId by controller.currentMediaId.collectAsState()
    val positionMs by controller.positionMs.collectAsState()
    val durationMs by controller.durationMs.collectAsState()
    val shuffleEnabled by controller.shuffleEnabled.collectAsState()
    val repeatMode by controller.repeatMode.collectAsState()
    val queueMediaIds by controller.queueMediaIds.collectAsState()
    val currentQueueIndex by controller.currentQueueIndex.collectAsState()
    val sleepTimerRemainingMs by controller.sleepTimerRemainingMs.collectAsState()

    val queueTracks = remember(queueMediaIds, tracksById) {
        queueMediaIds.mapNotNull { id -> id.toLongOrNull()?.let { tracksById[it] } }
    }
    val currentTrack = remember(currentMediaId, tracksById, queueTracks, currentQueueIndex) {
        currentMediaId?.toLongOrNull()?.let { tracksById[it] }
            ?: queueTracks.getOrNull(currentQueueIndex)
    }

    LaunchedEffect(activity) {
        if ((activity as? MainActivity)?.hasAudioPermission() == true) {
            libraryViewModel.scanLibrary()
        }
    }

    LaunchedEffect(currentTrack?.id) {
        activePalette = if (currentTrack != null) {
            ArtworkRepository.extractPalette(context, currentTrack)
        } else {
            ArtworkPalette.Default
        }
    }

    DisposableEffect(Unit) {
        onDispose { controller.release() }
    }

    BackHandler(enabled = showPlayer || activeDetail != null) {
        when {
            showPlayer -> showPlayer = false
            activeDetail != null -> activeDetail = null
        }
    }

    fun playList(list: List<Track>, index: Int) {
        if (list.isEmpty() || index !in list.indices) return
        controller.playQueue(list, index)
    }

    MusicGalleryTheme {
        Box(Modifier.fillMaxSize()) {
            LiquidAuraBackground(palette = activePalette)

            Scaffold(
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets(0),
                bottomBar = {
                    if (!showPlayer) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            AnimatedVisibility(
                                visible = currentTrack != null,
                                enter = fadeIn() + slideInVertically { it / 2 },
                                exit = fadeOut() + slideOutVertically { it / 2 }
                            ) {
                                currentTrack?.let { track ->
                                    val effectiveDur = if (durationMs > 0L) durationMs else track.durationMs.coerceAtLeast(1L)
                                    LiquidMiniPlayer(
                                        track = track,
                                        playing = playing,
                                        progress = positionMs.toFloat() / effectiveDur.toFloat(),
                                        isFavorite = track.id in favorites,
                                        accentColor = activePalette.accent,
                                        onOpen = { showPlayer = true },
                                        onToggleFavorite = { libraryViewModel.toggleFavorite(track.id) },
                                        onPlayPause = { if (playing) controller.pause() else controller.resume() },
                                        onNext = controller::next
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            LiquidBottomNav(
                                destination = destination,
                                accentColor = activePalette.accent,
                                onDestination = { next ->
                                    activeDetail = null
                                    destination = next
                                }
                            )
                        }
                    }
                }
            ) { padding ->
                val screenModifier = Modifier
                    .padding(padding)
                    .systemBarsPadding()

                val detail = activeDetail
                if (detail != null) {
                    CollectionDetailScreen(
                        detail = detail,
                        currentTrackId = currentTrack?.id,
                        favorites = favorites,
                        accentColor = activePalette.accent,
                        onBack = { activeDetail = null },
                        onPlayTracks = ::playList,
                        onToggleFavorite = libraryViewModel::toggleFavorite,
                        onPlayNext = controller::playNext,
                        onAddToQueue = controller::addToQueue,
                        onAddToPlaylist = { trackForPlaylistDialog = it },
                        modifier = screenModifier
                    )
                } else {
                    when (destination) {
                        AppDestination.HOME -> HomeScreen(
                            tracks = tracks,
                            recentlyAdded = recentlyAdded,
                            albums = albums,
                            currentTrackId = currentTrack?.id,
                            favorites = favorites,
                            accentColor = activePalette.accent,
                            onPlayTracks = ::playList,
                            onToggleFavorite = libraryViewModel::toggleFavorite,
                            onPlayNext = controller::playNext,
                            onAddToQueue = controller::addToQueue,
                            onAddToPlaylist = { trackForPlaylistDialog = it },
                            onOpenAlbum = { album ->
                                activeDetail = CollectionDetail(
                                    title = album.name,
                                    subtitle = album.artist,
                                    tracks = album.tracks
                                )
                            },
                            modifier = screenModifier
                        )

                        AppDestination.LIBRARY -> LibraryScreen(
                            tracks = tracks,
                            albums = albums,
                            artists = artists,
                            folders = folders,
                            playlists = playlists,
                            favorites = favorites,
                            currentTrackId = currentTrack?.id,
                            selectedTab = libraryTab,
                            onSelectTab = { libraryTab = it },
                            onPlayTracks = ::playList,
                            onToggleFavorite = libraryViewModel::toggleFavorite,
                            onPlayNext = controller::playNext,
                            onAddToQueue = controller::addToQueue,
                            onAddToPlaylist = { trackForPlaylistDialog = it },
                            onOpenAlbum = { album ->
                                activeDetail = CollectionDetail(album.name, album.artist, album.tracks)
                            },
                            onOpenArtist = { artist ->
                                activeDetail = CollectionDetail(artist.name, "${artist.albumCount} albums", artist.tracks)
                            },
                            onOpenFolder = { folder ->
                                activeDetail = CollectionDetail(folder.name, folder.path, folder.tracks)
                            },
                            onOpenFavorites = {
                                val favTracks = tracks.filter { it.id in favorites }
                                activeDetail = CollectionDetail("Liked Songs", "Your favorites", favTracks)
                            },
                            onOpenPlaylist = { playlist ->
                                val plTracks = playlist.trackIds.mapNotNull { tracksById[it] }
                                activeDetail = CollectionDetail(playlist.name, "Playlist", plTracks)
                            },
                            onCreatePlaylist = libraryViewModel::createPlaylist,
                            onDeletePlaylist = libraryViewModel::deletePlaylist,
                            modifier = screenModifier
                        )

                        AppDestination.STATS -> StatsScreen(
                            stats = weeklyStats,
                            allTracks = tracks,
                            accentColor = activePalette.accent,
                            onPlayTracks = ::playList,
                            modifier = screenModifier
                        )

                        AppDestination.SEARCH -> SearchScreen(
                            query = searchQuery,
                            onQueryChange = { searchQuery = it },
                            tracks = tracks,
                            currentTrackId = currentTrack?.id,
                            favorites = favorites,
                            onPlayTracks = ::playList,
                            onToggleFavorite = libraryViewModel::toggleFavorite,
                            onPlayNext = controller::playNext,
                            onAddToQueue = controller::addToQueue,
                            onAddToPlaylist = { trackForPlaylistDialog = it },
                            modifier = screenModifier
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = showPlayer && currentTrack != null,
                enter = fadeIn() + slideInVertically(
                    initialOffsetY = { it },
                    animationSpec = spring(stiffness = Spring.StiffnessLow)
                ),
                exit = fadeOut() + slideOutVertically(
                    targetOffsetY = { it },
                    animationSpec = spring(stiffness = Spring.StiffnessLow)
                )
            ) {
                currentTrack?.let { track ->
                    val effectiveQueue = if (queueTracks.isNotEmpty()) queueTracks else listOf(track)
                    val effectiveIdx = effectiveQueue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
                    NowPlayingScreen(
                        queueTracks = effectiveQueue,
                        currentIndex = effectiveIdx,
                        track = track,
                        playing = playing,
                        positionMs = positionMs,
                        durationMs = durationMs,
                        shuffleEnabled = shuffleEnabled,
                        repeatMode = repeatMode,
                        sleepTimerRemainingMs = sleepTimerRemainingMs,
                        isFavorite = track.id in favorites,
                        palette = activePalette,
                        onClose = { showPlayer = false },
                        onPlayPause = { if (playing) controller.pause() else controller.resume() },
                        onNext = controller::next,
                        onPrevious = controller::previous,
                        onSeekTo = controller::seekTo,
                        onToggleShuffle = controller::toggleShuffle,
                        onCycleRepeat = controller::cycleRepeatMode,
                        onToggleFavorite = { libraryViewModel.toggleFavorite(track.id) },
                        onPageSelected = controller::skipToQueueIndex,
                        onMoveQueueItem = controller::moveQueueItem,
                        onRemoveQueueItem = controller::removeQueueItem,
                        onSetSleepTimer = controller::setSleepTimer,
                        onCancelSleepTimer = controller::cancelSleepTimer
                    )
                }
            }
        }
    }

    trackForPlaylistDialog?.let { targetTrack ->
        AlertDialog(
            onDismissRequest = { trackForPlaylistDialog = null },
            title = { Text("Add to Playlist") },
            text = {
                if (playlists.isEmpty()) {
                    Text("Create a playlist in Library > Playlists first.")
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
                                Text(playlist.name, modifier = Modifier.fillMaxWidth())
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { trackForPlaylistDialog = null }) { Text("Close") }
            }
        )
    }
}
