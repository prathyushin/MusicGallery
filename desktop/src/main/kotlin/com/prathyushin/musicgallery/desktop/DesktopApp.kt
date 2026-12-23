package com.prathyushin.musicgallery.desktop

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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.nio.file.Path
import javax.imageio.ImageIO
import javax.swing.JFileChooser

private enum class DesktopTab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Rounded.Home),
    LIBRARY("Library", Icons.Rounded.LibraryMusic),
    SEARCH("Search", Icons.Rounded.Search),
    QUEUE("Queue", Icons.Rounded.QueueMusic)
}

private enum class DesktopFilter(val label: String) {
    ALL("All"),
    LOSSLESS("Lossless"),
    FAVORITES("Favorites")
}

private val AccentCyan = Color(0xFF4CC9F0)
private val DeepCanvas = Color(0xFF07090E)
private val GlassCard = Color(0x14FFFFFF)
private val GlassBorder = Color(0x26FFFFFF)

@Composable
fun DesktopMusicGalleryApp(engine: DesktopAudioEngine) {
    val playback by engine.state.collectAsState()
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableStateOf(DesktopTab.HOME) }
    var selectedFilter by remember { mutableStateOf(DesktopFilter.ALL) }
    var searchQuery by remember { mutableStateOf("") }
    var tracks by remember { mutableStateOf<List<DesktopTrack>>(emptyList()) }
    var favorites by remember { mutableStateOf<Set<String>>(emptySet()) }
    var scannedFolders by remember { mutableStateOf<List<Path>>(emptyList()) }
    var isScanning by remember { mutableStateOf(false) }

    val logoBitmap: ImageBitmap? = remember {
        runCatching {
            val stream = DesktopLibraryScanner::class.java.getResourceAsStream("/logo.png")
            stream?.use { ImageIO.read(it)?.toComposeImageBitmap() }
        }.getOrNull()
    }

    fun scanDirectories(dirs: List<Path>) {
        if (dirs.isEmpty()) return
        isScanning = true
        scope.launch {
            val found = withContext(Dispatchers.IO) {
                dirs.flatMap { DesktopLibraryScanner.scanFolder(it) }.distinctBy { it.id }
            }
            tracks = (tracks + found).distinctBy { it.id }
            scannedFolders = (scannedFolders + dirs).distinct()
            isScanning = false
        }
    }

    LaunchedEffect(Unit) {
        val defaults = DesktopLibraryScanner.defaultMusicDirectories()
        if (defaults.isNotEmpty()) scanDirectories(defaults)
    }

    val filteredTracks = remember(tracks, selectedFilter, favorites) {
        when (selectedFilter) {
            DesktopFilter.ALL -> tracks
            DesktopFilter.LOSSLESS -> tracks.filter { it.isLossless }
            DesktopFilter.FAVORITES -> tracks.filter { it.id in favorites }
        }
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = AccentCyan,
            background = DeepCanvas,
            surface = Color(0xFF0E121B)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(Color(0xFF101929), DeepCanvas, Color(0xFF04060A))
                    )
                )
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Left Glass Sidebar
                DesktopSidebar(
                    logoBitmap = logoBitmap,
                    selectedTab = selectedTab,
                    trackCount = tracks.size,
                    losslessCount = tracks.count { it.isLossless },
                    onSelectTab = { selectedTab = it },
                    onAddFolder = {
                        val chooser = JFileChooser().apply {
                            fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
                            dialogTitle = "Select Music Folder"
                        }
                        if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
                            chooser.selectedFile?.toPath()?.let { scanDirectories(listOf(it)) }
                        }
                    }
                )

                // Main Content Pane
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color.White.copy(alpha = 0.04f))
                        .border(1.dp, GlassBorder, RoundedCornerShape(24.dp))
                        .padding(20.dp)
                ) {
                    when (selectedTab) {
                        DesktopTab.HOME -> DesktopHomePane(
                            tracks = filteredTracks,
                            allTracksCount = tracks.size,
                            isScanning = isScanning,
                            selectedFilter = selectedFilter,
                            currentTrackId = playback.currentTrack?.id,
                            favorites = favorites,
                            onSelectFilter = { selectedFilter = it },
                            onPlay = { list, idx -> engine.playQueue(list, idx) },
                            onToggleFavorite = { id ->
                                favorites = if (id in favorites) favorites - id else favorites + id
                            }
                        )
                        DesktopTab.LIBRARY -> DesktopTrackListPane(
                            title = "Library",
                            subtitle = "${tracks.size} local tracks across ${scannedFolders.size} folder(s)",
                            tracks = tracks,
                            currentTrackId = playback.currentTrack?.id,
                            favorites = favorites,
                            onPlay = { list, idx -> engine.playQueue(list, idx) },
                            onToggleFavorite = { id ->
                                favorites = if (id in favorites) favorites - id else favorites + id
                            }
                        )
                        DesktopTab.SEARCH -> DesktopSearchPane(
                            query = searchQuery,
                            onQueryChange = { searchQuery = it },
                            tracks = tracks,
                            currentTrackId = playback.currentTrack?.id,
                            favorites = favorites,
                            onPlay = { list, idx -> engine.playQueue(list, idx) },
                            onToggleFavorite = { id ->
                                favorites = if (id in favorites) favorites - id else favorites + id
                            }
                        )
                        DesktopTab.QUEUE -> DesktopTrackListPane(
                            title = "Up Next Queue",
                            subtitle = "${playback.queue.size} queued tracks",
                            tracks = playback.queue,
                            currentTrackId = playback.currentTrack?.id,
                            favorites = favorites,
                            onPlay = { list, idx -> engine.playQueue(list, idx) },
                            onToggleFavorite = { id ->
                                favorites = if (id in favorites) favorites - id else favorites + id
                            }
                        )
                    }
                }
            }

            // Persistent Bottom Glass Transport Bar
            DesktopTransportBar(
                state = playback,
                onPlayPause = engine::togglePlayPause,
                onNext = engine::next,
                onPrevious = engine::previous,
                onSeekTo = engine::seekTo,
                onVolumeChange = engine::setVolume,
                onToggleShuffle = engine::toggleShuffle,
                onCycleRepeat = engine::cycleRepeatMode
            )
        }
    }
}

@Composable
private fun DesktopSidebar(
    logoBitmap: ImageBitmap?,
    selectedTab: DesktopTab,
    trackCount: Int,
    losslessCount: Int,
    onSelectTab: (DesktopTab) -> Unit,
    onAddFolder: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(220.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(24.dp))
            .background(GlassCard)
            .border(1.dp, GlassBorder, RoundedCornerShape(24.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Official pure white/black Music Gallery logo header
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(bottom = 12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.White)
                    .padding(4.dp),
                contentAlignment = Alignment.Center
            ) {
                if (logoBitmap != null) {
                    Image(
                        bitmap = logoBitmap,
                        contentDescription = "Music Gallery",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = Color.Black)
                }
            }
            Column {
                Text("Music Gallery", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text("Desktop 6.1", color = Color.White.copy(alpha = 0.6f), fontSize = 11.sp)
            }
        }

        DesktopTab.entries.forEach { tab ->
            val active = tab == selectedTab
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (active) AccentCyan.copy(alpha = 0.2f) else Color.Transparent)
                    .border(
                        width = if (active) 1.dp else 0.dp,
                        color = if (active) AccentCyan.copy(alpha = 0.45f) else Color.Transparent,
                        shape = RoundedCornerShape(14.dp)
                    )
                    .clickable { onSelectTab(tab) }
                    .padding(horizontal = 12.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = tab.icon,
                    contentDescription = tab.label,
                    tint = if (active) Color.White else Color.White.copy(alpha = 0.72f),
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = tab.label,
                    color = if (active) Color.White else Color.White.copy(alpha = 0.78f),
                    fontSize = 14.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                )
            }
        }

        Spacer(Modifier.weight(1f))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color.White.copy(alpha = 0.1f))
                .border(1.dp, GlassBorder, RoundedCornerShape(14.dp))
                .clickable(onClick = onAddFolder)
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, tint = AccentCyan, modifier = Modifier.size(18.dp))
            Text("Add Music Folder", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }

        Text(
            text = "$trackCount tracks · $losslessCount lossless",
            color = Color.White.copy(alpha = 0.55f),
            fontSize = 11.sp,
            modifier = Modifier.padding(top = 4.dp, start = 4.dp)
        )
    }
}

@Composable
private fun DesktopHomePane(
    tracks: List<DesktopTrack>,
    allTracksCount: Int,
    isScanning: Boolean,
    selectedFilter: DesktopFilter,
    currentTrackId: String?,
    favorites: Set<String>,
    onSelectFilter: (DesktopFilter) -> Unit,
    onPlay: (List<DesktopTrack>, Int) -> Unit,
    onToggleFavorite: (String) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Listen Again", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = if (isScanning) "Scanning local folders..." else "$allTracksCount local tracks ready offline",
                    color = Color.White.copy(alpha = 0.65f),
                    fontSize = 13.sp
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DesktopFilter.entries.forEach { f ->
                    val active = f == selectedFilter
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (active) AccentCyan else Color.White.copy(alpha = 0.08f))
                            .clickable { onSelectFilter(f) }
                            .padding(horizontal = 14.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = f.label,
                            color = if (active) Color.Black else Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        if (tracks.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "Click \"Add Music Folder\" on the left to load your local FLAC, WAV, MP3, or M4A library.",
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 14.sp
                )
            }
            return
        }

        // Compact 2x3 Listen Again Grid
        val topSix = tracks.take(6)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            topSix.chunked(3).forEachIndexed { rIdx, row ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEachIndexed { cIdx, track ->
                        val flat = rIdx * 3 + cIdx
                        val playing = track.id == currentTrackId
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    Brush.radialGradient(
                                        listOf(AccentCyan.copy(alpha = if (playing) 0.28f else 0.14f), GlassCard)
                                    )
                                )
                                .border(
                                    width = if (playing) 1.25.dp else 0.75.dp,
                                    color = if (playing) AccentCyan else GlassBorder,
                                    shape = RoundedCornerShape(16.dp)
                                )
                                .clickable { onPlay(tracks, flat) }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color.White.copy(alpha = 0.1f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = AccentCyan, modifier = Modifier.size(22.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(track.title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(track.artist, color = Color.White.copy(alpha = 0.65f), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }

        DesktopTrackRows(
            tracks = tracks,
            currentTrackId = currentTrackId,
            favorites = favorites,
            onPlay = onPlay,
            onToggleFavorite = onToggleFavorite
        )
    }
}

@Composable
private fun DesktopTrackListPane(
    title: String,
    subtitle: String,
    tracks: List<DesktopTrack>,
    currentTrackId: String?,
    favorites: Set<String>,
    onPlay: (List<DesktopTrack>, Int) -> Unit,
    onToggleFavorite: (String) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text(subtitle, color = Color.White.copy(alpha = 0.65f), fontSize = 13.sp)
        DesktopTrackRows(tracks, currentTrackId, favorites, onPlay, onToggleFavorite)
    }
}

@Composable
private fun DesktopSearchPane(
    query: String,
    onQueryChange: (String) -> Unit,
    tracks: List<DesktopTrack>,
    currentTrackId: String?,
    favorites: Set<String>,
    onPlay: (List<DesktopTrack>, Int) -> Unit,
    onToggleFavorite: (String) -> Unit
) {
    val results = remember(query, tracks) {
        val q = query.trim()
        if (q.isEmpty()) tracks
        else tracks.filter {
            it.title.contains(q, true) || it.artist.contains(q, true) ||
                it.album.contains(q, true) || it.format.contains(q, true)
        }
    }
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = { Text("Search tracks, artists, albums, FLAC...", color = Color.White.copy(alpha = 0.45f)) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = Color.White.copy(alpha = 0.7f)) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = AccentCyan,
                unfocusedBorderColor = GlassBorder,
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White
            ),
            modifier = Modifier.fillMaxWidth()
        )
        DesktopTrackRows(results, currentTrackId, favorites, onPlay, onToggleFavorite)
    }
}

@Composable
private fun DesktopTrackRows(
    tracks: List<DesktopTrack>,
    currentTrackId: String?,
    favorites: Set<String>,
    onPlay: (List<DesktopTrack>, Int) -> Unit,
    onToggleFavorite: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        contentPadding = PaddingValues(bottom = 12.dp)
    ) {
        itemsIndexed(tracks, key = { _, t -> t.id }) { idx, track ->
            val playing = track.id == currentTrackId
            val isFav = track.id in favorites
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (playing) AccentCyan.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.03f))
                    .clickable { onPlay(tracks, idx) }
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("${idx + 1}", color = Color.White.copy(alpha = 0.45f), fontSize = 12.sp, modifier = Modifier.width(26.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        color = if (playing) AccentCyan else Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${track.artist} · ${track.album}",
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (track.isLossless) AccentCyan.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.08f))
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = track.format,
                        color = if (track.isLossless) AccentCyan else Color.White.copy(alpha = 0.72f),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Text(formatDesktopDuration(track.durationMs), color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
                IconButton(onClick = { onToggleFavorite(track.id) }, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = if (isFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = "Favorite",
                        tint = if (isFav) Color(0xFFFF4D6D) else Color.White.copy(alpha = 0.55f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun DesktopTransportBar(
    state: DesktopPlaybackState,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit
) {
    val track = state.currentTrack
    val progress = if (state.durationMs > 0L) (state.positionMs.toFloat() / state.durationMs.toFloat()).coerceIn(0f, 1f) else 0f

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xE60B0F17))
            .border(width = 1.dp, color = GlassBorder)
            .padding(horizontal = 20.dp, vertical = 10.dp)
    ) {
        if (!state.statusMessage.isNullOrBlank()) {
            Text(
                text = state.statusMessage,
                color = Color(0xFFFFB703),
                fontSize = 11.sp,
                modifier = Modifier.padding(bottom = 4.dp)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Now playing meta
            Column(modifier = Modifier.width(240.dp)) {
                Text(
                    text = track?.title ?: "Not Playing",
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = track?.let { "${it.artist} · ${it.format}" } ?: "Select a track to play",
                    color = Color.White.copy(alpha = 0.65f),
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Center transport + scrubber
            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(onClick = onToggleShuffle) {
                        Icon(
                            Icons.Rounded.Shuffle,
                            contentDescription = "Shuffle",
                            tint = if (state.shuffleEnabled) AccentCyan else Color.White.copy(alpha = 0.6f)
                        )
                    }
                    IconButton(onClick = onPrevious) {
                        Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", tint = Color.White)
                    }
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(AccentCyan)
                            .clickable(onClick = onPlayPause),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (state.isPlaying) "Pause" else "Play",
                            tint = Color.Black,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    IconButton(onClick = onNext) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = "Next", tint = Color.White)
                    }
                    IconButton(onClick = onCycleRepeat) {
                        Icon(
                            imageVector = if (state.repeatMode == DesktopRepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                            contentDescription = "Repeat",
                            tint = if (state.repeatMode != DesktopRepeatMode.OFF) AccentCyan else Color.White.copy(alpha = 0.6f)
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(formatDesktopDuration(state.positionMs), color = Color.White.copy(alpha = 0.6f), fontSize = 11.sp)
                    Slider(
                        value = progress,
                        onValueChange = { frac ->
                            if (state.durationMs > 0L) onSeekTo((frac * state.durationMs).toLong())
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = AccentCyan,
                            activeTrackColor = AccentCyan,
                            inactiveTrackColor = Color.White.copy(alpha = 0.2f)
                        ),
                        modifier = Modifier.weight(1f).height(24.dp)
                    )
                    Text(formatDesktopDuration(state.durationMs), color = Color.White.copy(alpha = 0.6f), fontSize = 11.sp)
                }
            }

            // Right volume slider
            Row(
                modifier = Modifier.width(150.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Rounded.VolumeUp, contentDescription = "Volume", tint = Color.White.copy(alpha = 0.75f), modifier = Modifier.size(18.dp))
                Slider(
                    value = state.volume,
                    onValueChange = onVolumeChange,
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = Color.White,
                        inactiveTrackColor = Color.White.copy(alpha = 0.22f)
                    ),
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
