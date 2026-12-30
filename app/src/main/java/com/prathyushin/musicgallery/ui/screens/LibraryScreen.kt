package com.prathyushin.musicgallery.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import android.widget.Toast
import com.prathyushin.musicgallery.data.LibraryPinStore
import com.prathyushin.musicgallery.data.PinTargetType
import com.prathyushin.musicgallery.data.PinnedLibraryItem
import com.prathyushin.musicgallery.ui.components.CollectionContextActionSheet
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.CircularProgressIndicator
import com.prathyushin.musicgallery.data.HybridLibraryManager
import com.prathyushin.musicgallery.data.LibraryOrigin
import com.prathyushin.musicgallery.data.LibraryOriginFilter
import com.prathyushin.musicgallery.data.TrackDownloadStatus
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import com.prathyushin.musicgallery.data.OfflineDownloadManager
import com.prathyushin.musicgallery.data.OfflineDownloadStatus
import com.prathyushin.musicgallery.data.OfflineDownloadTask
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prathyushin.musicgallery.model.AlbumGroup
import com.prathyushin.musicgallery.model.ArtistGroup
import com.prathyushin.musicgallery.model.FolderGroup
import com.prathyushin.musicgallery.model.Playlist
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.ui.LiquidColors
import com.prathyushin.musicgallery.ui.motion.elasticOverscroll
import com.prathyushin.musicgallery.ui.components.EmptyLibraryState
import com.prathyushin.musicgallery.ui.components.CalmSurfaceCard
import com.prathyushin.musicgallery.ui.components.PlaylistCoverArt
import com.prathyushin.musicgallery.ui.components.TrackArtwork
import com.prathyushin.musicgallery.ui.components.TrackRow

enum class LibraryTab(val label: String) {
    PLAYLISTS("Playlists"),
    DOWNLOADED("Downloaded"),
    ALBUMS("Albums"),
    ARTISTS("Artists"),
    FOLDERS("Folders"),
    SONGS("Songs")
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LibraryScreen(
    tracks: List<Track>,
    albums: List<AlbumGroup>,
    artists: List<ArtistGroup>,
    folders: List<FolderGroup>,
    playlists: List<Playlist>,
    favorites: Set<Long>,
    currentTrackId: Long?,
    accentColor: Color = LiquidColors.Accent,
    selectedTab: LibraryTab,
    onSelectTab: (LibraryTab) -> Unit,
    onPlayTracks: (List<Track>, Int) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onStartRadio: (Track) -> Unit = {},
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onInspectTrack: (Track) -> Unit = {},
    onChangeTrackArtwork: (Track) -> Unit = {},
    onOpenAlbum: (AlbumGroup) -> Unit,
    onOpenArtist: (ArtistGroup) -> Unit,
    onOpenFolder: (FolderGroup) -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenPlaylist: (Playlist) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onDeletePlaylist: (Long) -> Unit,
    onImportFolderAsPlaylist: (() -> Unit)? = null,
    onImportM3u8AsPlaylist: (() -> Unit)? = null,
    onImportCsvAsPlaylist: (() -> Unit)? = null,
    wantedTracksCount: Int = 0,
    onOpenWantedTracks: (() -> Unit)? = null,
    onSaveFolderAsPlaylist: ((FolderGroup) -> Unit)? = null,
    savedStreamTracks: List<Track> = emptyList(),
    downloadStatuses: Map<Long, TrackDownloadStatus> = emptyMap(),
    onDownloadTrack: ((Track) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val downloadContext = LocalContext.current
    val haptic = LocalHapticFeedback.current
    LibraryPinStore.ensureLoaded(downloadContext)
    val pinnedItems by LibraryPinStore.pinnedItems.collectAsState()
    var contextAlbum by remember { mutableStateOf<AlbumGroup?>(null) }
    var contextArtist by remember { mutableStateOf<ArtistGroup?>(null) }
    var contextPlaylist by remember { mutableStateOf<Playlist?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }

    Column(modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Library",
                    style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
                    color = LiquidColors.TextPrimary
                )
                Text(
                    text = "${tracks.size} local tracks",
                    style = MaterialTheme.typography.bodySmall,
                    color = LiquidColors.TextSecondary
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(LibraryTab.entries) { tab ->
                val isSelected = selectedTab == tab
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (isSelected) accentColor.copy(alpha = 0.22f)
                            else if (LiquidColors.isLightMode) Color.Black.copy(alpha = 0.04f)
                            else Color.White.copy(alpha = 0.055f)
                        )
                        .border(
                            width = 0.75.dp,
                            color = if (isSelected) accentColor.copy(alpha = 0.62f) else LiquidColors.GlassBorder,
                            shape = RoundedCornerShape(14.dp)
                        )
                        .clickable { onSelectTab(tab) }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = tab.label,
                        color = if (isSelected) LiquidColors.TextPrimary else LiquidColors.TextSecondary,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 13.sp
                        ),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        val downloadTasks by OfflineDownloadManager.tasks.collectAsState()
        val wifiOnlyDownloads by OfflineDownloadManager.wifiOnlyDownloads.collectAsState()

        val allKnownTracksByPinKey = remember(tracks, savedStreamTracks) {
            (tracks + savedStreamTracks).associateBy { LibraryPinStore.trackPinKey(it) }
        }
        val albumsByPinKey = remember(albums) {
            albums.associateBy { LibraryPinStore.albumPinKey(it.name, it.artist) }
        }
        val artistsByPinKey = remember(artists) {
            artists.associateBy { LibraryPinStore.artistPinKey(it.name) }
        }
        val playlistsByPinKey = remember(playlists) {
            playlists.associateBy { LibraryPinStore.playlistPinKey(it.id, it.name) }
        }

        if (pinnedItems.isNotEmpty()) {
            Column(modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PushPin,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "Pinned",
                        color = LiquidColors.TextPrimary,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(pinnedItems.distinctBy { it.compositeId }, key = { "pin_${it.compositeId}" }) { pin ->
                        val resolvedTrack = when (pin.type) {
                            PinTargetType.TRACK -> allKnownTracksByPinKey[pin.key]
                            PinTargetType.ALBUM -> albumsByPinKey[pin.key]?.tracks?.firstOrNull()
                            PinTargetType.ARTIST -> artistsByPinKey[pin.key]?.tracks?.firstOrNull()
                            PinTargetType.PLAYLIST -> {
                                val pl = playlistsByPinKey[pin.key]
                                pl?.trackIds?.firstOrNull()?.let { id ->
                                    tracks.firstOrNull { it.id == id } ?: savedStreamTracks.firstOrNull { it.id == id }
                                }
                            }
                        }
                        Row(
                            modifier = Modifier
                                .width(188.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    if (LiquidColors.isLightMode) Color.Black.copy(alpha = 0.045f)
                                    else Color.White.copy(alpha = 0.07f)
                                )
                                .border(0.75.dp, accentColor.copy(alpha = 0.30f), RoundedCornerShape(16.dp))
                                .combinedClickable(
                                    onClick = {
                                        when (pin.type) {
                                            PinTargetType.ALBUM -> albumsByPinKey[pin.key]?.let(onOpenAlbum)
                                            PinTargetType.ARTIST -> artistsByPinKey[pin.key]?.let(onOpenArtist)
                                            PinTargetType.PLAYLIST -> playlistsByPinKey[pin.key]?.let(onOpenPlaylist)
                                            PinTargetType.TRACK -> allKnownTracksByPinKey[pin.key]?.let { t ->
                                                onPlayTracks(listOf(t), 0)
                                            }
                                        }
                                    },
                                    onLongClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        LibraryPinStore.unpin(downloadContext, pin.type, pin.key)
                                        Toast.makeText(downloadContext, "Unpinned '${pin.title}'", Toast.LENGTH_SHORT).show()
                                    }
                                )
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            TrackArtwork(
                                track = resolvedTrack,
                                size = 40.dp,
                                cornerRadius = if (pin.type == PinTargetType.ARTIST) 20.dp else 10.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = pin.title,
                                    color = LiquidColors.TextPrimary,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = pin.type.label,
                                    color = accentColor,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        when (selectedTab) {
            LibraryTab.DOWNLOADED -> {
                val activeTasks = downloadTasks.filter { it.status != OfflineDownloadStatus.COMPLETED }
                val completedTasks = downloadTasks.filter { it.status == OfflineDownloadStatus.COMPLETED }
                val completedTrackKeys = completedTasks.map { it.track.title.lowercase() }.toSet()
                val mediaStoreDownloaded = tracks.filter { t ->
                    (t.folderPath.contains("MusicGallery", ignoreCase = true) ||
                        t.folderName.equals("MusicGallery", ignoreCase = true)) &&
                        t.title.lowercase() !in completedTrackKeys
                }
                val downloadedListState = rememberLazyListState()
                LazyColumn(
                    state = downloadedListState,
                    modifier = Modifier.elasticOverscroll(downloadedListState),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 165.dp)
                ) {
                    item(key = "dl_wifi_bar") {
                        CalmSurfaceCard(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(accentColor.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Rounded.Wifi,
                                        contentDescription = null,
                                        tint = accentColor,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = "Auto-download on Wi-Fi only",
                                        color = LiquidColors.TextPrimary,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                                    )
                                    Text(
                                        text = if (wifiOnlyDownloads) "Queued tracks wait for Wi-Fi automatically"
                                        else "Downloads run over Wi-Fi and mobile data",
                                        color = LiquidColors.TextSecondary,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                Switch(
                                    checked = wifiOnlyDownloads,
                                    onCheckedChange = { enabled ->
                                        OfflineDownloadManager.setWifiOnly(downloadContext, enabled)
                                    }
                                )
                            }
                        }
                    }

                    if (activeTasks.isNotEmpty()) {
                        item(key = "dl_active_header") {
                            Text(
                                text = "Download Queue (${activeTasks.size})",
                                color = LiquidColors.TextPrimary,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                        items(activeTasks.distinctBy { it.taskId }, key = { "active_${it.taskId}" }) { task ->
                            DownloadQueueItemCard(
                                task = task,
                                accentColor = accentColor,
                                onPlayNow = { onPlayTracks(listOf(task.effectiveTrack()), 0) },
                                onPause = { OfflineDownloadManager.pause(downloadContext, task.taskId) },
                                onResume = { OfflineDownloadManager.resume(downloadContext, task.taskId) },
                                onRetry = { OfflineDownloadManager.retry(downloadContext, task.taskId) },
                                onCancel = { OfflineDownloadManager.removeTask(downloadContext, task.taskId) }
                            )
                        }
                    }

                    val allCompletedTracks = completedTasks.map { it.effectiveTrack() } + mediaStoreDownloaded
                    if (allCompletedTracks.isNotEmpty()) {
                        item(key = "dl_saved_header") {
                            Text(
                                text = "Saved Offline (${allCompletedTracks.size})",
                                color = LiquidColors.TextPrimary,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                        items(completedTasks.distinctBy { it.taskId }, key = { "done_${it.taskId}" }) { task ->
                            val track = task.effectiveTrack()
                            CalmSurfaceCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        val idx = allCompletedTracks.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
                                        onPlayTracks(allCompletedTracks, idx)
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
                                    TrackArtwork(
                                        track = track,
                                        size = 48.dp,
                                        cornerRadius = 12.dp
                                    )
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = track.title,
                                            color = if (track.id == currentTrackId) accentColor else LiquidColors.TextPrimary,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = track.artist,
                                                color = LiquidColors.TextSecondary,
                                                style = MaterialTheme.typography.bodySmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(accentColor.copy(alpha = 0.14f))
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            ) {
                                                Text(
                                                    text = task.sourceName,
                                                    color = accentColor,
                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                    IconButton(onClick = { OfflineDownloadManager.removeTask(downloadContext, task.taskId) }) {
                                        Icon(
                                            Icons.Rounded.DeleteOutline,
                                            contentDescription = "Remove from Downloaded list",
                                            tint = LiquidColors.TextSecondary,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }
                            }
                        }
                        items(mediaStoreDownloaded.distinctBy { it.id }, key = { "ms_${it.id}" }) { track ->
                            TrackRow(
                                track = track,
                                isPlayingCurrent = track.id == currentTrackId,
                                isFavorite = track.id in favorites,
                                onClick = {
                                    val idx = allCompletedTracks.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
                                    onPlayTracks(allCompletedTracks, idx)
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
                    } else if (activeTasks.isEmpty()) {
                        item(key = "dl_empty") {
                            CalmSurfaceCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 12.dp),
                                shape = RoundedCornerShape(22.dp)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 24.dp, vertical = 28.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.CloudDone,
                                        contentDescription = null,
                                        tint = accentColor,
                                        modifier = Modifier.size(34.dp)
                                    )
                                    Text(
                                        text = "No Downloaded Tracks Yet",
                                        color = LiquidColors.TextPrimary,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                    )
                                    Text(
                                        text = "Download free tracks from Open Music to listen offline anytime with saved artwork and metadata.",
                                        color = LiquidColors.TextSecondary,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }
                }
            }

            LibraryTab.SONGS -> {
                var originFilter by remember { mutableStateOf(LibraryOriginFilter.ALL) }
                val downloadedIds = remember(downloadStatuses) {
                    downloadStatuses.filterValues { it == TrackDownloadStatus.DOWNLOADED }.keys
                }
                val unifiedEntries = remember(tracks, savedStreamTracks, downloadedIds) {
                    HybridLibraryManager.mergeUnifiedLibrary(
                        localTracks = tracks,
                        streamedTracks = savedStreamTracks,
                        downloadedTrackIds = downloadedIds
                    )
                }
                val localCount = remember(unifiedEntries) { unifiedEntries.count { it.origin == LibraryOrigin.LOCAL } }
                val downloadedCount = remember(unifiedEntries) { unifiedEntries.count { it.origin == LibraryOrigin.DOWNLOADED } }
                val streamedCount = remember(unifiedEntries) { unifiedEntries.count { it.origin == LibraryOrigin.STREAMED } }
                val visibleEntries = remember(unifiedEntries, originFilter) {
                    HybridLibraryManager.filterByOrigin(unifiedEntries, originFilter)
                }
                val visibleTracks = remember(visibleEntries) { visibleEntries.map { it.track } }

                Column(modifier = Modifier.fillMaxSize()) {
                    // Unified Library source filter chips (All · Local · Downloaded · Streamed)
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(bottom = 10.dp)
                    ) {
                        items(LibraryOriginFilter.entries) { filter ->
                            val count = when (filter) {
                                LibraryOriginFilter.ALL -> unifiedEntries.size
                                LibraryOriginFilter.LOCAL -> localCount
                                LibraryOriginFilter.DOWNLOADED -> downloadedCount
                                LibraryOriginFilter.STREAMED -> streamedCount
                            }
                            val selected = originFilter == filter
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(
                                        if (selected) accentColor.copy(alpha = 0.20f)
                                        else if (LiquidColors.isLightMode) Color.Black.copy(alpha = 0.04f)
                                        else Color.White.copy(alpha = 0.05f)
                                    )
                                    .border(
                                        0.75.dp,
                                        if (selected) accentColor.copy(alpha = 0.55f) else LiquidColors.GlassBorder,
                                        CircleShape
                                    )
                                    .clickable { originFilter = filter }
                                    .padding(horizontal = 12.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = "${filter.label} ($count)",
                                    color = if (selected) LiquidColors.TextPrimary else LiquidColors.TextSecondary,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }

                    if (visibleEntries.isEmpty()) {
                        val emptyTitle = when (originFilter) {
                            LibraryOriginFilter.ALL -> "Your unified library is empty"
                            LibraryOriginFilter.LOCAL -> "No local files yet"
                            LibraryOriginFilter.DOWNLOADED -> "No downloaded tracks yet"
                            LibraryOriginFilter.STREAMED -> "No streamed tracks saved yet"
                        }
                        val emptySub = when (originFilter) {
                            LibraryOriginFilter.STREAMED -> "Play or like tracks from Online Discover to see them here."
                            LibraryOriginFilter.DOWNLOADED -> "Tap the download icon on any streamed track to save it offline."
                            else -> "Local songs and streamed tracks appear together here."
                        }
                        EmptyLibraryState(emptyTitle, emptySub)
                    } else {
                        val songsListState = rememberLazyListState()
                        LazyColumn(
                            state = songsListState,
                            modifier = Modifier.elasticOverscroll(songsListState),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            contentPadding = PaddingValues(bottom = 165.dp)
                        ) {
                            items(visibleEntries.distinctBy { it.track.id }, key = { it.track.id }) { entry ->
                                val track = entry.track
                                val dlStatus = downloadStatuses[track.id] ?: TrackDownloadStatus.IDLE
                                val badgeColor = when (entry.origin) {
                                    LibraryOrigin.LOCAL -> LiquidColors.TextSecondary
                                    LibraryOrigin.DOWNLOADED -> Color(0xFF34D399)
                                    LibraryOrigin.STREAMED -> accentColor
                                }
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(modifier = Modifier.weight(1f)) {
                                            TrackRow(
                                                track = track,
                                                isPlayingCurrent = track.id == currentTrackId,
                                                isFavorite = track.id in favorites,
                                                onClick = {
                                                    val idx = visibleTracks.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
                                                    onPlayTracks(visibleTracks, idx)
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
                                        // Origin badge + 1-tap Streamed -> Download action
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.padding(end = 4.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(badgeColor.copy(alpha = 0.12f))
                                                    .padding(horizontal = 7.dp, vertical = 3.dp)
                                            ) {
                                                Icon(
                                                    imageVector = when (entry.origin) {
                                                        LibraryOrigin.LOCAL -> Icons.Rounded.Storage
                                                        LibraryOrigin.DOWNLOADED -> Icons.Rounded.CloudDone
                                                        LibraryOrigin.STREAMED -> Icons.Rounded.CloudQueue
                                                    },
                                                    contentDescription = entry.origin.badgeLabel,
                                                    tint = badgeColor,
                                                    modifier = Modifier.size(11.dp)
                                                )
                                                Text(
                                                    text = entry.origin.badgeLabel,
                                                    color = badgeColor,
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.SemiBold
                                                    ),
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            }
                                            if (entry.origin == LibraryOrigin.STREAMED && onDownloadTrack != null) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(32.dp)
                                                        .clip(CircleShape)
                                                        .background(accentColor.copy(alpha = 0.14f))
                                                        .clickable(enabled = dlStatus != TrackDownloadStatus.DOWNLOADING) {
                                                            onDownloadTrack(track)
                                                        },
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    when (dlStatus) {
                                                        TrackDownloadStatus.DOWNLOADING -> {
                                                            CircularProgressIndicator(
                                                                modifier = Modifier.size(14.dp),
                                                                strokeWidth = 1.8.dp,
                                                                color = accentColor
                                                            )
                                                        }
                                                        TrackDownloadStatus.DOWNLOADED -> {
                                                            Icon(
                                                                imageVector = Icons.Rounded.CheckCircle,
                                                                contentDescription = "Downloaded",
                                                                tint = Color(0xFF34D399),
                                                                modifier = Modifier.size(16.dp)
                                                            )
                                                        }
                                                        else -> {
                                                            Icon(
                                                                imageVector = Icons.Rounded.Download,
                                                                contentDescription = "Download offline",
                                                                tint = accentColor,
                                                                modifier = Modifier.size(16.dp)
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

            LibraryTab.ALBUMS -> {
                if (albums.isEmpty()) {
                    EmptyLibraryState("No albums found", "Local albums will appear here after scanning.")
                } else {
                    val albumsListState = rememberLazyListState()
                    LazyColumn(
                        state = albumsListState,
                        modifier = Modifier.elasticOverscroll(albumsListState),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 165.dp)
                    ) {
                        val sortedAlbums = albums
                            .distinctBy { "${it.id}-${it.name}" }
                            .sortedByDescending { LibraryPinStore.isAlbumPinned(it) }
                        items(sortedAlbums, key = { "${it.id}-${it.name}" }) { album ->
                            val isPinnedAlbum = LibraryPinStore.isAlbumPinned(album)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .combinedClickable(
                                        onClick = { onOpenAlbum(album) },
                                        onLongClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            contextAlbum = album
                                        }
                                    )
                                    .padding(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TrackArtwork(track = album.tracks.firstOrNull(), size = 60.dp, cornerRadius = 16.dp)
                                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                                    Text(
                                        text = album.name,
                                        color = LiquidColors.TextPrimary,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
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
                                if (isPinnedAlbum) {
                                    Icon(
                                        imageVector = Icons.Rounded.PushPin,
                                        contentDescription = "Pinned",
                                        tint = accentColor,
                                        modifier = Modifier.padding(end = 8.dp).size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            LibraryTab.ARTISTS -> {
                if (artists.isEmpty()) {
                    EmptyLibraryState("No artists found", "Artists from your device library will appear here.")
                } else {
                    val artistsListState = rememberLazyListState()
                    LazyColumn(
                        state = artistsListState,
                        modifier = Modifier.elasticOverscroll(artistsListState),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 165.dp)
                    ) {
                        val sortedArtists = artists
                            .distinctBy { it.name }
                            .sortedByDescending { LibraryPinStore.isArtistPinned(it) }
                        items(sortedArtists, key = { it.name }) { artist ->
                            val isPinnedArtist = LibraryPinStore.isArtistPinned(artist)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .combinedClickable(
                                        onClick = { onOpenArtist(artist) },
                                        onLongClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            contextArtist = artist
                                        }
                                    )
                                    .padding(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TrackArtwork(
                                    track = artist.tracks.firstOrNull(),
                                    size = 58.dp,
                                    cornerRadius = 29.dp,
                                    modifier = Modifier.clip(CircleShape)
                                )
                                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                                    Text(
                                        text = artist.name,
                                        color = LiquidColors.TextPrimary,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${artist.albumCount} albums · ${artist.tracks.size} songs",
                                        color = LiquidColors.TextSecondary,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                if (isPinnedArtist) {
                                    Icon(
                                        imageVector = Icons.Rounded.PushPin,
                                        contentDescription = "Pinned",
                                        tint = accentColor,
                                        modifier = Modifier.padding(end = 8.dp).size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            LibraryTab.FOLDERS -> {
                if (folders.isEmpty()) {
                    EmptyLibraryState("No music folders found", "Folders containing local audio files will appear here.")
                } else {
                    val foldersListState = rememberLazyListState()
                    LazyColumn(
                        state = foldersListState,
                        modifier = Modifier.elasticOverscroll(foldersListState),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 165.dp)
                    ) {
                        items(folders.distinctBy { it.path }, key = { it.path }) { folder ->
                            CalmSurfaceCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenFolder(folder) },
                                shape = RoundedCornerShape(20.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Folder,
                                        contentDescription = null,
                                        tint = LiquidColors.Accent,
                                        modifier = Modifier.size(32.dp)
                                    )
                                    Spacer(Modifier.width(14.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = folder.name,
                                            color = LiquidColors.TextPrimary,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${folder.tracks.size} songs · ${folder.path}",
                                            color = LiquidColors.TextSecondary,
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (onSaveFolderAsPlaylist != null && folder.tracks.isNotEmpty()) {
                                        IconButton(onClick = { onSaveFolderAsPlaylist(folder) }) {
                                            Icon(
                                                imageVector = Icons.Rounded.PlaylistAdd,
                                                contentDescription = "Save folder as playlist",
                                                tint = LiquidColors.Accent
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            LibraryTab.PLAYLISTS -> {
                val tracksById = remember(tracks, savedStreamTracks) {
                    tracks.associateBy { it.id } + savedStreamTracks.associateBy { it.id }
                }
                val resolvedFavoriteCount = remember(favorites, tracksById) {
                    favorites.count { it in tracksById }
                }
                val actionBg = if (LiquidColors.isLightMode) Color.Black.copy(alpha = 0.04f) else Color.White.copy(alpha = 0.055f)
                val playlistsListState = rememberLazyListState()
                LazyColumn(
                    state = playlistsListState,
                    modifier = Modifier.elasticOverscroll(playlistsListState),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 165.dp)
                ) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(accentColor.copy(alpha = 0.14f))
                                    .border(0.75.dp, accentColor.copy(alpha = 0.36f), RoundedCornerShape(16.dp))
                                    .clickable { showCreateDialog = true }
                                    .padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally)
                            ) {
                                Icon(Icons.Rounded.Add, null, tint = accentColor, modifier = Modifier.size(18.dp))
                                Text(
                                    text = "Create Playlist",
                                    color = LiquidColors.TextPrimary,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            val importOptionsCount = listOfNotNull(
                                onImportFolderAsPlaylist,
                                onImportM3u8AsPlaylist,
                                onImportCsvAsPlaylist
                            ).size
                            if (importOptionsCount > 0) {
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(actionBg)
                                        .border(0.75.dp, LiquidColors.GlassBorder, RoundedCornerShape(16.dp))
                                        .clickable {
                                            when {
                                                importOptionsCount > 1 ->
                                                    showImportDialog = true
                                                onImportCsvAsPlaylist != null ->
                                                    onImportCsvAsPlaylist()
                                                onImportFolderAsPlaylist != null ->
                                                    onImportFolderAsPlaylist()
                                                onImportM3u8AsPlaylist != null ->
                                                    onImportM3u8AsPlaylist()
                                            }
                                        }
                                        .padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally)
                                ) {
                                    Icon(Icons.Rounded.PlaylistAdd, null, tint = accentColor, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = "Import Playlist",
                                        color = LiquidColors.TextPrimary,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                    if (wantedTracksCount > 0 && onOpenWantedTracks != null) {
                        item {
                            CalmSurfaceCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(onClick = onOpenWantedTracks),
                                shape = RoundedCornerShape(18.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(Icons.Rounded.QueueMusic, null, tint = accentColor, modifier = Modifier.size(20.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = "Wanted Tracks ($wantedTracksCount)",
                                            color = LiquidColors.TextPrimary,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                                        )
                                        Text(
                                            text = "Unmatched songs from CSV imports saved locally",
                                            color = LiquidColors.TextSecondary,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                    Icon(
                                        Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                        null,
                                        tint = LiquidColors.TextSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                    item {
                        CalmSurfaceCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onOpenFavorites),
                            shape = RoundedCornerShape(20.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(LiquidColors.CrimsonGlow.copy(alpha = 0.16f))
                                        .border(0.75.dp, LiquidColors.CrimsonGlow.copy(alpha = 0.34f), RoundedCornerShape(14.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Favorite,
                                        contentDescription = null,
                                        tint = LiquidColors.CrimsonGlow,
                                        modifier = Modifier.size(23.dp)
                                    )
                                }
                                Spacer(Modifier.width(13.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = "Liked Songs",
                                        color = LiquidColors.TextPrimary,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "$resolvedFavoriteCount songs",
                                        color = LiquidColors.TextSecondary,
                                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum")
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = LiquidColors.TextSecondary.copy(alpha = 0.65f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    val sortedPlaylists = playlists
                        .distinctBy { it.id }
                        .sortedByDescending { LibraryPinStore.isPlaylistPinned(it) }
                    items(sortedPlaylists, key = { it.id }) { playlist ->
                        val playlistTracks = remember(playlist.trackIds, tracksById) {
                            playlist.trackIds.mapNotNull { tracksById[it] }
                        }
                        val isPinnedPl = LibraryPinStore.isPlaylistPinned(playlist)
                        CalmSurfaceCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .combinedClickable(
                                    onClick = { onOpenPlaylist(playlist) },
                                    onLongClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        contextPlaylist = playlist
                                    }
                                ),
                            shape = RoundedCornerShape(20.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                PlaylistCoverArt(
                                    tracks = playlistTracks,
                                    size = 48.dp,
                                    cornerRadius = 14.dp,
                                    titleSeed = playlist.name,
                                    playlistId = playlist.id
                                )
                                Spacer(Modifier.width(13.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = playlist.name,
                                        color = LiquidColors.TextPrimary,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${playlist.trackIds.size} songs",
                                        color = LiquidColors.TextSecondary,
                                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum")
                                    )
                                }
                                if (isPinnedPl) {
                                    Icon(
                                        imageVector = Icons.Rounded.PushPin,
                                        contentDescription = "Pinned",
                                        tint = accentColor,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                IconButton(onClick = { onDeletePlaylist(playlist.id) }) {
                                    Icon(Icons.Rounded.DeleteOutline, "Delete playlist", tint = LiquidColors.TextSecondary.copy(alpha = 0.72f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text("Import Playlist") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (onImportFolderAsPlaylist != null) {
                        CalmSurfaceCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showImportDialog = false
                                    onImportFolderAsPlaylist()
                                },
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(Icons.Rounded.CreateNewFolder, null, tint = accentColor, modifier = Modifier.size(22.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = "From Music Folder",
                                        color = LiquidColors.TextPrimary,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                                    )
                                    Text(
                                        text = "Turn any folder on your phone into a playlist",
                                        color = LiquidColors.TextSecondary,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }
                    if (onImportCsvAsPlaylist != null) {
                        CalmSurfaceCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showImportDialog = false
                                    onImportCsvAsPlaylist()
                                },
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(Icons.Rounded.FileOpen, null, tint = accentColor, modifier = Modifier.size(22.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = "From Spotify / Apple Music CSV",
                                        color = LiquidColors.TextPrimary,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                                    )
                                    Text(
                                        text = "Exportify or TuneMyMusic CSV · matched locally & open catalogs",
                                        color = LiquidColors.TextSecondary,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }
                    if (onImportM3u8AsPlaylist != null) {
                        CalmSurfaceCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showImportDialog = false
                                    onImportM3u8AsPlaylist()
                                },
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(Icons.Rounded.FileOpen, null, tint = accentColor, modifier = Modifier.size(22.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = "From Saved Playlist File",
                                        color = LiquidColors.TextPrimary,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                                    )
                                    Text(
                                        text = "Import an M3U / M3U8 playlist file from your device",
                                        color = LiquidColors.TextSecondary,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) { Text("Cancel") }
            }
        )
    }

    contextAlbum?.let { album ->
        val pinned = LibraryPinStore.isAlbumPinned(album)
        CollectionContextActionSheet(
            title = album.name,
            subtitle = album.artist,
            typeLabel = "Album",
            trackCount = album.tracks.size,
            coverTrack = album.tracks.firstOrNull(),
            isPinned = pinned,
            onDismiss = { contextAlbum = null },
            onPlayAll = { if (album.tracks.isNotEmpty()) onPlayTracks(album.tracks, 0) },
            onShuffle = { if (album.tracks.isNotEmpty()) onPlayTracks(album.tracks.shuffled(), 0) },
            onTogglePin = {
                val nowPinned = LibraryPinStore.toggleAlbumPin(downloadContext, album)
                Toast.makeText(
                    downloadContext,
                    if (nowPinned) "Pinned '${album.name}' to Library" else "Unpinned '${album.name}'",
                    Toast.LENGTH_SHORT
                ).show()
            }
        )
    }

    contextArtist?.let { artist ->
        val pinned = LibraryPinStore.isArtistPinned(artist)
        CollectionContextActionSheet(
            title = artist.name,
            subtitle = "${artist.albumCount} albums",
            typeLabel = "Artist",
            trackCount = artist.tracks.size,
            coverTrack = artist.tracks.firstOrNull(),
            isPinned = pinned,
            onDismiss = { contextArtist = null },
            onPlayAll = { if (artist.tracks.isNotEmpty()) onPlayTracks(artist.tracks, 0) },
            onShuffle = { if (artist.tracks.isNotEmpty()) onPlayTracks(artist.tracks.shuffled(), 0) },
            onTogglePin = {
                val nowPinned = LibraryPinStore.toggleArtistPin(downloadContext, artist)
                Toast.makeText(
                    downloadContext,
                    if (nowPinned) "Pinned '${artist.name}' to Library" else "Unpinned '${artist.name}'",
                    Toast.LENGTH_SHORT
                ).show()
            }
        )
    }

    contextPlaylist?.let { playlist ->
        val pinned = LibraryPinStore.isPlaylistPinned(playlist)
        val plTracks = playlist.trackIds.mapNotNull { id ->
            tracks.firstOrNull { it.id == id } ?: savedStreamTracks.firstOrNull { it.id == id }
        }
        CollectionContextActionSheet(
            title = playlist.name,
            subtitle = "${playlist.trackIds.size} songs",
            typeLabel = "Playlist",
            trackCount = playlist.trackIds.size,
            coverTrack = plTracks.firstOrNull(),
            isPinned = pinned,
            onDismiss = { contextPlaylist = null },
            onPlayAll = { if (plTracks.isNotEmpty()) onPlayTracks(plTracks, 0) },
            onShuffle = { if (plTracks.isNotEmpty()) onPlayTracks(plTracks.shuffled(), 0) },
            onTogglePin = {
                val nowPinned = LibraryPinStore.togglePlaylistPin(downloadContext, playlist, plTracks.firstOrNull()?.artworkUri)
                Toast.makeText(
                    downloadContext,
                    if (nowPinned) "Pinned '${playlist.name}' to Library" else "Unpinned '${playlist.name}'",
                    Toast.LENGTH_SHORT
                ).show()
            },
            onDelete = { onDeletePlaylist(playlist.id) }
        )
    }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("New Playlist") },
            text = {
                OutlinedTextField(
                    value = newPlaylistName,
                    onValueChange = { newPlaylistName = it },
                    singleLine = true,
                    placeholder = { Text("Playlist name") }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (newPlaylistName.isNotBlank()) {
                            onCreatePlaylist(newPlaylistName)
                            newPlaylistName = ""
                            showCreateDialog = false
                        }
                    }
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun DownloadQueueItemCard(
    task: OfflineDownloadTask,
    accentColor: Color,
    onPlayNow: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRetry: () -> Unit,
    onCancel: () -> Unit
) {
    CalmSurfaceCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TrackArtwork(
                    track = task.effectiveTrack(),
                    size = 44.dp,
                    cornerRadius = 11.dp
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        text = task.track.title,
                        color = LiquidColors.TextPrimary,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val statusSubtitle = when (task.status) {
                        OfflineDownloadStatus.DOWNLOADING -> {
                            val pct = (task.progress * 100).toInt().coerceIn(0, 100)
                            val sizeLabel = OfflineDownloadManager.formatDownloadBytes(task.bytesDownloaded)
                            "${task.sourceName} · $pct% ($sizeLabel)"
                        }
                        OfflineDownloadStatus.FAILED -> task.errorMessage ?: "Download failed"
                        else -> "${task.sourceName} · ${task.status.label}"
                    }
                    Text(
                        text = statusSubtitle,
                        color = if (task.status == OfflineDownloadStatus.FAILED) Color(0xFFFF6B6B) else LiquidColors.TextSecondary,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onPlayNow, modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.Rounded.PlayArrow,
                        contentDescription = "Play while downloading",
                        tint = accentColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
                when (task.status) {
                    OfflineDownloadStatus.DOWNLOADING, OfflineDownloadStatus.QUEUED -> {
                        IconButton(onClick = onPause, modifier = Modifier.size(34.dp)) {
                            Icon(
                                Icons.Rounded.Pause,
                                contentDescription = "Pause download",
                                tint = LiquidColors.TextPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    OfflineDownloadStatus.PAUSED, OfflineDownloadStatus.WAITING_WIFI -> {
                        IconButton(onClick = onResume, modifier = Modifier.size(34.dp)) {
                            Icon(
                                Icons.Rounded.DownloadDone,
                                contentDescription = "Resume download",
                                tint = accentColor,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    OfflineDownloadStatus.FAILED -> {
                        IconButton(onClick = onRetry, modifier = Modifier.size(34.dp)) {
                            Icon(
                                Icons.Rounded.Refresh,
                                contentDescription = "Retry download",
                                tint = accentColor,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    OfflineDownloadStatus.COMPLETED -> Unit
                }
                IconButton(onClick = onCancel, modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Cancel download",
                        tint = LiquidColors.TextSecondary,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
            if (task.status == OfflineDownloadStatus.DOWNLOADING || task.status == OfflineDownloadStatus.PAUSED) {
                LinearProgressIndicator(
                    progress = { task.progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = accentColor,
                    trackColor = LiquidColors.TextSecondary.copy(alpha = 0.16f)
                )
            }
        }
    }
}
