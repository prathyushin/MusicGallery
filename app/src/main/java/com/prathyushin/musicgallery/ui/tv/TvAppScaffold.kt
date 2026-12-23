package com.prathyushin.musicgallery.ui.tv

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import coil.compose.AsyncImage
import com.prathyushin.musicgallery.R
import com.prathyushin.musicgallery.model.AlbumGroup
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.ui.components.ArtworkPalette

enum class TvDestination(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Rounded.Home),
    LIBRARY("Library", Icons.Rounded.LibraryMusic),
    SEARCH("Search", Icons.Rounded.Search),
    NOW_PLAYING("Playing", Icons.Rounded.MusicNote)
}

private const val TV_SEEK_STEP_MS = 10_000L

/**
 * Pure Kotlin helper for mapping Android TV remote / media hardware key codes to playback actions.
 * Unit-tested in AndroidTvKeyHandlerTest.
 */
enum class TvPlaybackKeyAction {
    TOGGLE_PLAY_PAUSE,
    PLAY,
    PAUSE,
    NEXT,
    PREVIOUS,
    SEEK_FORWARD,
    SEEK_BACKWARD
}

fun mapTvKeyCodeToAction(
    keyCode: Int,
    onNowPlayingStage: Boolean = false
): TvPlaybackKeyAction? = when (keyCode) {
    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> TvPlaybackKeyAction.TOGGLE_PLAY_PAUSE
    KeyEvent.KEYCODE_MEDIA_PLAY -> TvPlaybackKeyAction.PLAY
    KeyEvent.KEYCODE_MEDIA_PAUSE -> TvPlaybackKeyAction.PAUSE
    KeyEvent.KEYCODE_MEDIA_NEXT -> TvPlaybackKeyAction.NEXT
    KeyEvent.KEYCODE_MEDIA_PREVIOUS -> TvPlaybackKeyAction.PREVIOUS
    KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> TvPlaybackKeyAction.SEEK_FORWARD
    KeyEvent.KEYCODE_MEDIA_REWIND -> TvPlaybackKeyAction.SEEK_BACKWARD
    KeyEvent.KEYCODE_DPAD_RIGHT -> if (onNowPlayingStage) TvPlaybackKeyAction.SEEK_FORWARD else null
    KeyEvent.KEYCODE_DPAD_LEFT -> if (onNowPlayingStage) TvPlaybackKeyAction.SEEK_BACKWARD else null
    else -> null
}

private fun formatTvTime(ms: Long): String {
    val totalSec = (ms.coerceAtLeast(0L) / 1000L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "%d:%02d".format(min, sec)
}

@Composable
fun TvAppScaffold(
    tracks: List<Track>,
    albums: List<AlbumGroup>,
    recentlyPlayed: List<Track>,
    favorites: List<Track>,
    currentTrack: Track?,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    shuffleEnabled: Boolean,
    repeatMode: Int,
    activePalette: ArtworkPalette,
    onPlayQueue: (List<Track>, Int) -> Unit,
    onPlayPause: () -> Unit,
    onPlay: () -> Unit,
    onPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeekBy: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleFavorite: (Track) -> Unit,
    isFavorite: (Long) -> Boolean
) {
    var selectedDest by remember { mutableStateOf(TvDestination.HOME) }
    var searchQuery by remember { mutableStateOf("") }

    val voiceSearchLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val spoken = matches?.firstOrNull()?.trim()
            if (!spoken.isNullOrEmpty()) {
                searchQuery = spoken
                selectedDest = TvDestination.SEARCH
            }
        }
    }

    BackHandler(enabled = selectedDest != TvDestination.HOME) {
        selectedDest = TvDestination.HOME
    }

    val backgroundBrush = remember(activePalette) {
        Brush.radialGradient(
            colors = listOf(
                activePalette.accent.copy(alpha = 0.24f),
                Color(0xFF0A0D12),
                Color(0xFF05070A)
            )
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(backgroundBrush)
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val action = mapTvKeyCodeToAction(
                    keyCode = event.nativeKeyEvent.keyCode,
                    onNowPlayingStage = false
                ) ?: return@onPreviewKeyEvent false
                when (action) {
                    TvPlaybackKeyAction.TOGGLE_PLAY_PAUSE -> onPlayPause()
                    TvPlaybackKeyAction.PLAY -> onPlay()
                    TvPlaybackKeyAction.PAUSE -> onPause()
                    TvPlaybackKeyAction.NEXT -> onNext()
                    TvPlaybackKeyAction.PREVIOUS -> onPrevious()
                    TvPlaybackKeyAction.SEEK_FORWARD -> onSeekBy(TV_SEEK_STEP_MS)
                    TvPlaybackKeyAction.SEEK_BACKWARD -> onSeekBy(-TV_SEEK_STEP_MS)
                }
                true
            }
    ) {
        // 5% overscan-safe zone (48dp horizontal, 27dp vertical on 1080p TV)
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 48.dp, vertical = 27.dp),
            horizontalArrangement = Arrangement.spacedBy(28.dp)
        ) {
            TvNavigationRail(
                selected = selectedDest,
                accentColor = activePalette.accent,
                onSelect = { selectedDest = it }
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    when (selectedDest) {
                        TvDestination.HOME -> TvHomeContent(
                            recentlyPlayed = recentlyPlayed,
                            favorites = favorites,
                            albums = albums,
                            tracks = tracks,
                            accentColor = activePalette.accent,
                            onPlayQueue = { list, idx ->
                                onPlayQueue(list, idx)
                                selectedDest = TvDestination.NOW_PLAYING
                            }
                        )
                        TvDestination.LIBRARY -> TvLibraryContent(
                            tracks = tracks,
                            favorites = favorites,
                            accentColor = activePalette.accent,
                            onPlayQueue = { list, idx ->
                                onPlayQueue(list, idx)
                                selectedDest = TvDestination.NOW_PLAYING
                            }
                        )
                        TvDestination.SEARCH -> TvSearchContent(
                            query = searchQuery,
                            onQueryChange = { searchQuery = it },
                            tracks = tracks,
                            accentColor = activePalette.accent,
                            onVoiceSearch = {
                                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                    putExtra(
                                        RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                                        RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                                    )
                                    putExtra(RecognizerIntent.EXTRA_PROMPT, "Search Music Gallery")
                                }
                                runCatching { voiceSearchLauncher.launch(intent) }
                            },
                            onPlayQueue = { list, idx ->
                                onPlayQueue(list, idx)
                                selectedDest = TvDestination.NOW_PLAYING
                            }
                        )
                        TvDestination.NOW_PLAYING -> TvNowPlayingStage(
                            track = currentTrack,
                            isPlaying = isPlaying,
                            positionMs = positionMs,
                            durationMs = durationMs,
                            shuffleEnabled = shuffleEnabled,
                            repeatMode = repeatMode,
                            accentColor = activePalette.accent,
                            isFavorite = currentTrack?.let { isFavorite(it.id) } ?: false,
                            onPlayPause = onPlayPause,
                            onNext = onNext,
                            onPrevious = onPrevious,
                            onSeekBy = onSeekBy,
                            onToggleShuffle = onToggleShuffle,
                            onCycleRepeat = onCycleRepeat,
                            onToggleFavorite = { currentTrack?.let(onToggleFavorite) }
                        )
                    }
                }

                if (currentTrack != null && selectedDest != TvDestination.NOW_PLAYING) {
                    TvMiniPlayerBar(
                        track = currentTrack,
                        isPlaying = isPlaying,
                        positionMs = positionMs,
                        durationMs = durationMs,
                        accentColor = activePalette.accent,
                        onOpenNowPlaying = { selectedDest = TvDestination.NOW_PLAYING },
                        onPlayPause = onPlayPause,
                        onNext = onNext
                    )
                }
            }
        }
    }
}

@Composable
private fun TvNavigationRail(
    selected: TvDestination,
    accentColor: Color,
    onSelect: (TvDestination) -> Unit
) {
    Column(
        modifier = Modifier
            .width(188.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(24.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(24.dp))
            .padding(horizontal = 14.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Official pure white/black Music Gallery logo badge
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.White)
                    .padding(4.dp),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.music_gallery_logo),
                    contentDescription = "Music Gallery",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Text(
                text = "Music Gallery",
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(Modifier.height(10.dp))

        TvDestination.entries.forEach { dest ->
            val isSelected = dest == selected
            TvFocusableSurface(
                shape = RoundedCornerShape(16.dp),
                accentColor = accentColor,
                baseBackground = if (isSelected) Color.White.copy(alpha = 0.16f) else Color.Transparent,
                onClick = { onSelect(dest) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = dest.icon,
                        contentDescription = dest.label,
                        tint = if (isSelected) Color.White else Color.White.copy(alpha = 0.72f),
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = dest.label,
                        color = if (isSelected) Color.White else Color.White.copy(alpha = 0.78f),
                        fontSize = 16.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun TvHomeContent(
    recentlyPlayed: List<Track>,
    favorites: List<Track>,
    albums: List<AlbumGroup>,
    tracks: List<Track>,
    accentColor: Color,
    onPlayQueue: (List<Track>, Int) -> Unit
) {
    if (tracks.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(
                    imageVector = Icons.Rounded.LibraryMusic,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.55f),
                    modifier = Modifier.size(56.dp)
                )
                Text(
                    text = "No local audio files found yet",
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Connect storage or allow media permission to browse your library on TV.",
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 15.sp
                )
            }
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(26.dp),
        contentPadding = PaddingValues(bottom = 16.dp)
    ) {
        if (recentlyPlayed.isNotEmpty()) {
            item {
                TvTrackShelf(
                    title = "Jump Back In",
                    tracks = recentlyPlayed.take(12),
                    accentColor = accentColor,
                    onPlay = { idx -> onPlayQueue(recentlyPlayed, idx) }
                )
            }
        }

        if (favorites.isNotEmpty()) {
            item {
                TvTrackShelf(
                    title = "Favorites",
                    tracks = favorites.take(12),
                    accentColor = accentColor,
                    onPlay = { idx -> onPlayQueue(favorites, idx) }
                )
            }
        }

        if (albums.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Albums",
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp)
                    ) {
                        items(albums.take(12), key = { it.name }) { album ->
                            TvAlbumCard(
                                album = album,
                                accentColor = accentColor,
                                onClick = {
                                    if (album.tracks.isNotEmpty()) onPlayQueue(album.tracks, 0)
                                }
                            )
                        }
                    }
                }
            }
        }

        item {
            TvTrackShelf(
                title = "All Tracks",
                tracks = tracks.take(18),
                accentColor = accentColor,
                onPlay = { idx -> onPlayQueue(tracks, idx) }
            )
        }
    }
}

@Composable
private fun TvTrackShelf(
    title: String,
    tracks: List<Track>,
    accentColor: Color,
    onPlay: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = title,
            color = Color.White,
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            contentPadding = PaddingValues(horizontal = 4.dp)
        ) {
            items(tracks.size, key = { tracks[it].id }) { index ->
                TvTrackCard(
                    track = tracks[index],
                    accentColor = accentColor,
                    onClick = { onPlay(index) }
                )
            }
        }
    }
}

@Composable
private fun TvTrackCard(
    track: Track,
    accentColor: Color,
    onClick: () -> Unit
) {
    val artUri = track.artworkUri
    TvFocusableSurface(
        shape = RoundedCornerShape(18.dp),
        accentColor = accentColor,
        baseBackground = Color.White.copy(alpha = 0.07f),
        onClick = onClick,
        modifier = Modifier.width(172.dp)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = 0.08f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.35f),
                    modifier = Modifier.size(36.dp)
                )
                AsyncImage(
                    model = artUri,
                    contentDescription = track.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = track.title,
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = track.artist,
                    color = Color.White.copy(alpha = 0.68f),
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun TvAlbumCard(
    album: AlbumGroup,
    accentColor: Color,
    onClick: () -> Unit
) {
    val artUri = album.tracks.firstOrNull()?.artworkUri
    TvFocusableSurface(
        shape = RoundedCornerShape(18.dp),
        accentColor = accentColor,
        baseBackground = Color.White.copy(alpha = 0.07f),
        onClick = onClick,
        modifier = Modifier.width(172.dp)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = 0.08f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Album,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.35f),
                    modifier = Modifier.size(36.dp)
                )
                AsyncImage(
                    model = artUri,
                    contentDescription = album.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = album.name,
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = album.artist,
                    color = Color.White.copy(alpha = 0.68f),
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun TvLibraryContent(
    tracks: List<Track>,
    favorites: List<Track>,
    accentColor: Color,
    onPlayQueue: (List<Track>, Int) -> Unit
) {
    var showFavoritesOnly by remember { mutableStateOf(false) }
    val activeList = if (showFavoritesOnly) favorites else tracks

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Library",
                color = Color.White,
                fontSize = 24.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(end = 12.dp)
            )
            TvFilterChip(
                label = "All Tracks (${tracks.size})",
                selected = !showFavoritesOnly,
                accentColor = accentColor,
                onClick = { showFavoritesOnly = false }
            )
            TvFilterChip(
                label = "Favorites (${favorites.size})",
                selected = showFavoritesOnly,
                accentColor = accentColor,
                onClick = { showFavoritesOnly = true }
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            items(activeList.size, key = { activeList[it].id }) { index ->
                val track = activeList[index]
                TvTrackRow(
                    track = track,
                    accentColor = accentColor,
                    onClick = { onPlayQueue(activeList, index) }
                )
            }
        }
    }
}

@Composable
private fun TvSearchContent(
    query: String,
    onQueryChange: (String) -> Unit,
    tracks: List<Track>,
    accentColor: Color,
    onVoiceSearch: () -> Unit,
    onPlayQueue: (List<Track>, Int) -> Unit
) {
    val results = remember(query, tracks) {
        val q = query.trim()
        if (q.isEmpty()) tracks.take(20)
        else tracks.filter {
            it.title.contains(q, ignoreCase = true) ||
                it.artist.contains(q, ignoreCase = true) ||
                it.album.contains(q, ignoreCase = true)
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = { Text("Search tracks, artists, albums", color = Color.White.copy(alpha = 0.5f)) },
                singleLine = true,
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = Color.White.copy(alpha = 0.75f)) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = accentColor,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    cursorColor = accentColor
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.weight(1f)
            )
            TvFocusableSurface(
                shape = RoundedCornerShape(16.dp),
                accentColor = accentColor,
                baseBackground = Color.White.copy(alpha = 0.1f),
                onClick = onVoiceSearch
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Mic, contentDescription = "Voice search", tint = Color.White)
                    Text("Voice", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            items(results.size, key = { results[it].id }) { index ->
                TvTrackRow(
                    track = results[index],
                    accentColor = accentColor,
                    onClick = { onPlayQueue(results, index) }
                )
            }
        }
    }
}

@Composable
private fun TvTrackRow(
    track: Track,
    accentColor: Color,
    onClick: () -> Unit
) {
    val artUri = track.artworkUri
    TvFocusableSurface(
        shape = RoundedCornerShape(14.dp),
        accentColor = accentColor,
        baseBackground = Color.White.copy(alpha = 0.05f),
        onClick = onClick,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.White.copy(alpha = 0.08f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = Color.White.copy(alpha = 0.35f), modifier = Modifier.size(22.dp))
                AsyncImage(
                    model = artUri,
                    contentDescription = track.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${track.artist} · ${track.album}",
                    color = Color.White.copy(alpha = 0.65f),
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = formatTvTime(track.durationMs),
                color = Color.White.copy(alpha = 0.65f),
                fontSize = 13.sp
            )
        }
    }
}

@Composable
private fun TvNowPlayingStage(
    track: Track?,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    shuffleEnabled: Boolean,
    repeatMode: Int,
    accentColor: Color,
    isFavorite: Boolean,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeekBy: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    if (track == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = "Select a track to start listening",
                color = Color.White.copy(alpha = 0.72f),
                fontSize = 20.sp
            )
        }
        return
    }

    val artUri = track.artworkUri
    val progress = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f

    Row(
        modifier = Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (mapTvKeyCodeToAction(event.nativeKeyEvent.keyCode, onNowPlayingStage = true)) {
                    TvPlaybackKeyAction.SEEK_FORWARD -> {
                        onSeekBy(TV_SEEK_STEP_MS)
                        true
                    }
                    TvPlaybackKeyAction.SEEK_BACKWARD -> {
                        onSeekBy(-TV_SEEK_STEP_MS)
                        true
                    }
                    else -> false
                }
            }
            .padding(horizontal = 24.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(48.dp)
    ) {
        // Large 10-foot artwork
        Box(
            modifier = Modifier
                .size(340.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(Color.White.copy(alpha = 0.08f))
                .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(28.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = Color.White.copy(alpha = 0.35f), modifier = Modifier.size(72.dp))
            AsyncImage(
                model = artUri,
                contentDescription = track.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = track.title,
                    color = Color.White,
                    fontSize = 36.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = track.artist,
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = track.album,
                    color = Color.White.copy(alpha = 0.58f),
                    fontSize = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Progress bar (left/right D-pad seeks ±10s)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LinearProgressIndicator(
                    progress = { progress },
                    color = accentColor,
                    trackColor = Color.White.copy(alpha = 0.18f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(formatTvTime(positionMs), color = Color.White.copy(alpha = 0.72f), fontSize = 14.sp)
                    Text("D-pad Left/Right ±10s", color = Color.White.copy(alpha = 0.42f), fontSize = 12.sp)
                    Text(formatTvTime(durationMs), color = Color.White.copy(alpha = 0.72f), fontSize = 14.sp)
                }
            }

            // 5-way D-pad transport controls
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                TvIconControl(
                    icon = Icons.Rounded.Shuffle,
                    contentDescription = "Shuffle",
                    accentColor = accentColor,
                    active = shuffleEnabled,
                    onClick = onToggleShuffle
                )
                TvIconControl(
                    icon = Icons.Rounded.SkipPrevious,
                    contentDescription = "Previous",
                    accentColor = accentColor,
                    onClick = onPrevious
                )
                TvIconControl(
                    icon = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    accentColor = accentColor,
                    primary = true,
                    onClick = onPlayPause
                )
                TvIconControl(
                    icon = Icons.Rounded.SkipNext,
                    contentDescription = "Next",
                    accentColor = accentColor,
                    onClick = onNext
                )
                TvIconControl(
                    icon = if (repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                    contentDescription = "Repeat",
                    accentColor = accentColor,
                    active = repeatMode != Player.REPEAT_MODE_OFF,
                    onClick = onCycleRepeat
                )
                TvIconControl(
                    icon = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = "Favorite",
                    accentColor = accentColor,
                    active = isFavorite,
                    onClick = onToggleFavorite
                )
            }
        }
    }
}

@Composable
private fun TvMiniPlayerBar(
    track: Track,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    accentColor: Color,
    onOpenNowPlaying: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit
) {
    val artUri = track.artworkUri
    val progress = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Color.White.copy(alpha = 0.08f))
            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(20.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        TvFocusableSurface(
            shape = RoundedCornerShape(12.dp),
            accentColor = accentColor,
            baseBackground = Color.Transparent,
            onClick = onOpenNowPlaying,
            modifier = Modifier.weight(1f)
        ) {
            Row(
                modifier = Modifier.padding(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                AsyncImage(
                    model = artUri,
                    contentDescription = track.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.White.copy(alpha = 0.1f))
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = track.title,
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = track.artist,
                        color = Color.White.copy(alpha = 0.68f),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    LinearProgressIndicator(
                        progress = { progress },
                        color = accentColor,
                        trackColor = Color.White.copy(alpha = 0.18f),
                        modifier = Modifier
                            .fillMaxWidth(0.7f)
                            .height(3.dp)
                            .clip(CircleShape)
                    )
                }
            }
        }
        TvIconControl(
            icon = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            contentDescription = if (isPlaying) "Pause" else "Play",
            accentColor = accentColor,
            primary = true,
            size = 48.dp,
            onClick = onPlayPause
        )
        TvIconControl(
            icon = Icons.Rounded.SkipNext,
            contentDescription = "Next",
            accentColor = accentColor,
            size = 44.dp,
            onClick = onNext
        )
    }
}

@Composable
private fun TvFilterChip(
    label: String,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit
) {
    TvFocusableSurface(
        shape = CircleShape,
        accentColor = accentColor,
        baseBackground = if (selected) accentColor.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.08f),
        onClick = onClick
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )
    }
}

@Composable
private fun TvIconControl(
    icon: ImageVector,
    contentDescription: String,
    accentColor: Color,
    primary: Boolean = false,
    active: Boolean = false,
    size: androidx.compose.ui.unit.Dp = if (primary) 64.dp else 52.dp,
    onClick: () -> Unit
) {
    val bg = when {
        primary -> accentColor
        active -> accentColor.copy(alpha = 0.28f)
        else -> Color.White.copy(alpha = 0.1f)
    }
    TvFocusableSurface(
        shape = CircleShape,
        accentColor = Color.White,
        baseBackground = bg,
        onClick = onClick,
        modifier = Modifier.size(size)
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = Color.White,
                modifier = Modifier.size(if (primary) 34.dp else 24.dp)
            )
        }
    }
}

@Composable
private fun TvFocusableSurface(
    shape: Shape,
    accentColor: Color,
    baseBackground: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.05f else 1f,
        animationSpec = tween(durationMillis = 120),
        label = "tvFocusScale"
    )
    val borderColor by animateColorAsState(
        targetValue = if (focused) Color.White else Color.Transparent,
        animationSpec = tween(durationMillis = 120),
        label = "tvFocusBorder"
    )
    val bgColor by animateColorAsState(
        targetValue = if (focused) accentColor.copy(alpha = 0.22f) else baseBackground,
        animationSpec = tween(durationMillis = 120),
        label = "tvFocusBg"
    )

    Box(
        modifier = modifier
            .scale(scale)
            .clip(shape)
            .background(bgColor)
            .border(width = if (focused) 2.5.dp else 0.dp, color = borderColor, shape = shape)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable(onClick = onClick)
    ) {
        content()
    }
}
