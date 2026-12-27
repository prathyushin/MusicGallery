package com.prathyushin.musicgallery.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Refresh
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.prathyushin.musicgallery.data.CommercialRemotesStore
import com.prathyushin.musicgallery.data.YouTubePlaylistItemsResult
import com.prathyushin.musicgallery.data.YouTubePlaylistTrackItem
import com.prathyushin.musicgallery.data.YouTubePlaylistsResult
import com.prathyushin.musicgallery.data.YouTubeUserPlaylist
import com.prathyushin.musicgallery.data.YoutubeSandboxBridge
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.ui.LiquidColors
import kotlinx.coroutines.launch

@Composable
fun YoutubePlaylistsSandboxPanel(
    accentColor: Color,
    likedSandboxTracks: List<Track>,
    likedVideoIds: Set<String>,
    onPlaySandboxTrack: (Track) -> Unit,
    onLikeSandboxTrack: (Track) -> Unit,
    onImportPlaylistToLibrary: (playlistTitle: String, tracks: List<Track>) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val remotesStore = remember(context) { CommercialRemotesStore(context) }

    var oauthToken by remember { mutableStateOf(remotesStore.loadYouTubeOAuthToken()) }
    var showTokenDialog by remember { mutableStateOf(false) }
    var tokenInput by remember { mutableStateOf(oauthToken) }

    var isLoadingPlaylists by remember { mutableStateOf(false) }
    var playlists by remember { mutableStateOf<List<YouTubeUserPlaylist>>(emptyList()) }
    var playlistsError by remember { mutableStateOf<String?>(null) }

    var selectedPlaylist by remember { mutableStateOf<YouTubeUserPlaylist?>(null) }
    var isLoadingItems by remember { mutableStateOf(false) }
    var playlistItems by remember { mutableStateOf<List<YouTubePlaylistTrackItem>>(emptyList()) }
    var itemsError by remember { mutableStateOf<String?>(null) }

    fun loadPlaylists(token: String) {
        if (token.isBlank()) {
            playlists = emptyList()
            playlistsError = null
            return
        }
        scope.launch {
            isLoadingPlaylists = true
            playlistsError = null
            when (val res = YoutubeSandboxBridge.fetchUserPlaylists(token)) {
                is YouTubePlaylistsResult.Success -> {
                    playlists = res.playlists
                }
                is YouTubePlaylistsResult.MissingOAuthToken -> {
                    playlists = emptyList()
                }
                is YouTubePlaylistsResult.Error -> {
                    playlistsError = res.message
                }
            }
            isLoadingPlaylists = false
        }
    }

    fun openPlaylist(playlist: YouTubeUserPlaylist) {
        selectedPlaylist = playlist
        playlistItems = emptyList()
        itemsError = null
        scope.launch {
            isLoadingItems = true
            when (val res = YoutubeSandboxBridge.fetchPlaylistItems(oauthToken, playlist.id)) {
                is YouTubePlaylistItemsResult.Success -> playlistItems = res.items
                is YouTubePlaylistItemsResult.Error -> itemsError = res.message
            }
            isLoadingItems = false
        }
    }

    LaunchedEffect(oauthToken) {
        if (oauthToken.isNotBlank()) {
            loadPlaylists(oauthToken)
        }
    }

    if (showTokenDialog) {
        AlertDialog(
            onDismissRequest = { showTokenDialog = false },
            containerColor = Color(0xFF151821),
            title = {
                Text(
                    text = "YouTube OAuth Token",
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Paste an official YouTube Data API v3 OAuth Bearer token (youtube.readonly scope) to sync your YouTube playlists into MusicGallery. Stored encrypted with Android Keystore.",
                        color = LiquidColors.TextSecondary,
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = tokenInput,
                        onValueChange = { tokenInput = it },
                        singleLine = true,
                        placeholder = { Text("ya29...", style = MaterialTheme.typography.bodySmall) },
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = accentColor,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.16f),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        )
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val trimmed = tokenInput.trim()
                        remotesStore.saveYouTubeOAuthToken(trimmed)
                        oauthToken = trimmed
                        showTokenDialog = false
                        loadPlaylists(trimmed)
                    }
                ) {
                    Text("Save & Sync", color = accentColor, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showTokenDialog = false }) {
                    Text("Cancel", color = LiquidColors.TextSecondary)
                }
            }
        )
    }

    // Playlist detail drill-down
    val activePlaylist = selectedPlaylist
    if (activePlaylist != null) {
        LazyColumn(
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 140.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color(0xFF151821),
                    border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.10f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            IconButton(
                                onClick = { selectedPlaylist = null },
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.08f))
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Back",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = activePlaylist.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${playlistItems.size.takeIf { it > 0 } ?: activePlaylist.itemCount} tracks · Tap any song to play in Sandbox",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LiquidColors.TextSecondary
                                )
                            }
                        }
                        if (playlistItems.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = accentColor.copy(alpha = 0.20f),
                                border = BorderStroke(0.75.dp, accentColor.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        val converted = playlistItems.map { item ->
                                            YoutubeSandboxBridge.buildSandboxTrack(
                                                videoId = item.videoId,
                                                title = item.title,
                                                artist = item.artist,
                                                artworkUrl = item.thumbnailUrl
                                            )
                                        }
                                        onImportPlaylistToLibrary(activePlaylist.title, converted)
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.LibraryAdd,
                                        contentDescription = null,
                                        tint = accentColor,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "Link Playlist to MusicGallery Library",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (isLoadingItems) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = accentColor, modifier = Modifier.size(28.dp))
                    }
                }
            } else if (itemsError != null) {
                item {
                    Text(
                        text = itemsError!!,
                        color = Color(0xFFFCA5A5),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
            } else {
                items(playlistItems, key = { it.videoId }) { item ->
                    val track = remember(item.videoId) {
                        YoutubeSandboxBridge.buildSandboxTrack(
                            videoId = item.videoId,
                            title = item.title,
                            artist = item.artist,
                            artworkUrl = item.thumbnailUrl
                        )
                    }
                    val isLiked = item.videoId in likedVideoIds
                    SandboxTrackRow(
                        track = track,
                        isLiked = isLiked,
                        accentColor = accentColor,
                        onPlay = { onPlaySandboxTrack(track) },
                        onLike = { onLikeSandboxTrack(track) }
                    )
                }
            }
        }
        return
    }

    // Top-level Playlists + YouTube Liked view
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 140.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header card for YouTube Account Playlists
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color(0xFF151821),
                border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.10f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "YouTube Playlists",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (oauthToken.isBlank()) {
                                    "Connect your official YouTube OAuth token to sync playlists"
                                } else {
                                    "${playlists.size} synced playlists · Tap to browse or link to Library"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = LiquidColors.TextSecondary
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (oauthToken.isNotBlank()) {
                                IconButton(onClick = { loadPlaylists(oauthToken) }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = "Refresh Playlists",
                                        tint = Color.White
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    tokenInput = oauthToken
                                    showTokenDialog = true
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Key,
                                    contentDescription = "YouTube OAuth Token",
                                    tint = accentColor
                                )
                            }
                        }
                    }

                    if (playlistsError != null) {
                        Text(
                            text = playlistsError!!,
                            color = Color(0xFFFCA5A5),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }

        if (isLoadingPlaylists) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = accentColor, modifier = Modifier.size(28.dp))
                }
            }
        } else if (playlists.isNotEmpty()) {
            items(playlists, key = { it.id }) { pl ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF151821),
                    border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.08f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { openPlaylist(pl) }
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (pl.thumbnailUrl.isNotBlank()) {
                            AsyncImage(
                                model = pl.thumbnailUrl,
                                contentDescription = pl.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(accentColor.copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.QueueMusic,
                                    contentDescription = null,
                                    tint = accentColor
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = pl.title,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${pl.itemCount} songs",
                                style = MaterialTheme.typography.labelSmall,
                                color = LiquidColors.TextSecondary
                            )
                        }
                    }
                }
            }
        }

        // Local "YouTube Liked" section (auto-populated whenever the user likes a song from Sandbox!)
        item {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "YouTube Liked (${likedSandboxTracks.size})",
                style = MaterialTheme.typography.titleSmall,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }

        if (likedSandboxTracks.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF151821),
                    border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.08f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Tap the heart button while playing in Web Sandbox to auto-link songs to your YouTube Liked playlist.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LiquidColors.TextSecondary,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        } else {
            items(likedSandboxTracks, key = { it.id }) { track ->
                SandboxTrackRow(
                    track = track,
                    isLiked = true,
                    accentColor = accentColor,
                    onPlay = { onPlaySandboxTrack(track) },
                    onLike = { onLikeSandboxTrack(track) }
                )
            }
        }
    }
}

@Composable
private fun SandboxTrackRow(
    track: Track,
    isLiked: Boolean,
    accentColor: Color,
    onPlay: () -> Unit,
    onLike: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF151821),
        border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.08f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onPlay() }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AsyncImage(
                model = track.artworkUri,
                contentDescription = track.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.White.copy(alpha = 0.06f))
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.labelSmall,
                    color = LiquidColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onLike) {
                Icon(
                    imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = "Like track",
                    tint = if (isLiked) Color(0xFFFF4D6D) else LiquidColors.TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = "Play in Sandbox",
                tint = accentColor,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}
