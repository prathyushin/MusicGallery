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
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
    ALBUMS("Albums"),
    ARTISTS("Artists"),
    FOLDERS("Folders"),
    SONGS("Songs")
}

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
    onOpenAlbum: (AlbumGroup) -> Unit,
    onOpenArtist: (ArtistGroup) -> Unit,
    onOpenFolder: (FolderGroup) -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenPlaylist: (Playlist) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onDeletePlaylist: (Long) -> Unit,
    onImportFolderAsPlaylist: (() -> Unit)? = null,
    onImportM3u8AsPlaylist: (() -> Unit)? = null,
    onSaveFolderAsPlaylist: ((FolderGroup) -> Unit)? = null,
    savedStreamTracks: List<Track> = emptyList(),
    modifier: Modifier = Modifier
) {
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
            if (selectedTab == LibraryTab.PLAYLISTS) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.16f))
                        .border(0.75.dp, accentColor.copy(alpha = 0.42f), CircleShape)
                        .clickable { showCreateDialog = true },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Add, "Create playlist", tint = accentColor, modifier = Modifier.size(20.dp))
                }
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

        when (selectedTab) {
            LibraryTab.SONGS -> {
                if (tracks.isEmpty()) {
                    EmptyLibraryState()
                } else {
                    val songsListState = rememberLazyListState()
                    LazyColumn(
                        state = songsListState,
                        modifier = Modifier.elasticOverscroll(songsListState),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        contentPadding = PaddingValues(bottom = 165.dp)
                    ) {
                        items(tracks, key = { it.id }) { track ->
                            TrackRow(
                                track = track,
                                isPlayingCurrent = track.id == currentTrackId,
                                isFavorite = track.id in favorites,
                                onClick = {
                                    val idx = tracks.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
                                    onPlayTracks(tracks, idx)
                                },
                                onToggleFavorite = { onToggleFavorite(track.id) },
                                onStartRadio = { onStartRadio(track) },
                                onPlayNext = { onPlayNext(track) },
                                onAddToQueue = { onAddToQueue(track) },
                                onAddToPlaylist = { onAddToPlaylist(track) },
                                    onInspectTrack = { onInspectTrack(track) }
                            )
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
                        items(albums, key = { "${it.id}-${it.name}" }) { album ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable { onOpenAlbum(album) }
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
                        items(artists, key = { it.name }) { artist ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable { onOpenArtist(artist) }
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
                        items(folders, key = { it.path }) { folder ->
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
                            if (onImportFolderAsPlaylist != null || onImportM3u8AsPlaylist != null) {
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(actionBg)
                                        .border(0.75.dp, LiquidColors.GlassBorder, RoundedCornerShape(16.dp))
                                        .clickable {
                                            when {
                                                onImportFolderAsPlaylist != null && onImportM3u8AsPlaylist != null ->
                                                    showImportDialog = true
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

                    items(playlists, key = { it.id }) { playlist ->
                        val playlistTracks = remember(playlist.trackIds, tracksById) {
                            playlist.trackIds.mapNotNull { tracksById[it] }
                        }
                        CalmSurfaceCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenPlaylist(playlist) },
                            shape = RoundedCornerShape(20.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (playlistTracks.isNotEmpty()) {
                                    PlaylistCoverArt(
                                        tracks = playlistTracks,
                                        size = 48.dp,
                                        cornerRadius = 14.dp,
                                        titleSeed = playlist.name
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(accentColor.copy(alpha = 0.14f))
                                            .border(0.75.dp, accentColor.copy(alpha = 0.30f), RoundedCornerShape(14.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.QueueMusic, null, tint = accentColor, modifier = Modifier.size(22.dp))
                                    }
                                }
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
                                        text = "Import a playlist file from your device",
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
