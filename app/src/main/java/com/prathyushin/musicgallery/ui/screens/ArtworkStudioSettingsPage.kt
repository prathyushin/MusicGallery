package com.prathyushin.musicgallery.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.prathyushin.musicgallery.data.CoverArtCandidate
import com.prathyushin.musicgallery.data.CoverArtFetcher
import com.prathyushin.musicgallery.model.Playlist
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.ui.LiquidColors
import com.prathyushin.musicgallery.ui.components.ArtworkRepository
import com.prathyushin.musicgallery.ui.components.CalmSurfaceCard
import com.prathyushin.musicgallery.ui.components.PlaylistCoverArt
import com.prathyushin.musicgallery.ui.components.TrackArtwork
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Dedicated Artwork & Cover Studio inside Settings (kept separate from Home/Library chrome).
 *
 * Provides:
 * 1. One-tap automatic album art matching for downloaded songs missing covers.
 * 2. Dedicated Playlist Covers section (pick a custom photo from gallery or reset to mosaic).
 * 3. Dedicated Song Covers section (filter by Missing Art or All Songs, search online or pick photo).
 */
@Composable
internal fun ArtworkStudioSettingsPage(
    tracks: List<Track>,
    playlists: List<Playlist>,
    accentColor: Color,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val coverVersion by ArtworkRepository.coverUpdateVersion.collectAsState()

    val tracksById = remember(tracks) { tracks.associateBy { it.id } }

    var missingTrackIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var isScanningLibrary by remember { mutableStateOf(true) }

    var isBatchFetching by remember { mutableStateOf(false) }
    var batchCompleted by remember { mutableIntStateOf(0) }
    var batchTotal by remember { mutableIntStateOf(0) }
    var batchUpdated by remember { mutableIntStateOf(0) }
    var batchCurrentTitle by remember { mutableStateOf("") }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    var showOnlyMissing by remember { mutableStateOf(true) }
    var songSearchQuery by remember { mutableStateOf("") }

    // Pending target when launching system photo picker
    var pendingSongForPhoto by remember { mutableStateOf<Track?>(null) }
    var pendingPlaylistForPhoto by remember { mutableStateOf<Playlist?>(null) }

    // Online cover picker dialog state for a single song
    var onlinePickerTrack by remember { mutableStateOf<Track?>(null) }
    var onlinePickerLoading by remember { mutableStateOf(false) }
    var onlinePickerCandidates by remember { mutableStateOf<List<CoverArtCandidate>>(emptyList()) }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        val targetSong = pendingSongForPhoto
        val targetPlaylist = pendingPlaylistForPhoto
        pendingSongForPhoto = null
        pendingPlaylistForPhoto = null
        if (uri == null) return@rememberLauncherForActivityResult

        scope.launch {
            if (targetSong != null) {
                val saved = CoverArtFetcher.saveCustomCoverFromUri(context, targetSong.id, uri)
                if (saved != null) {
                    ArtworkRepository.notifyCoverUpdated(targetSong.id, targetSong.albumId)
                    missingTrackIds = missingTrackIds - targetSong.id
                    statusBanner = "Updated cover for \"${targetSong.title}\""
                } else {
                    statusBanner = "Could not load that image. Please try another photo."
                }
            } else if (targetPlaylist != null) {
                val saved = CoverArtFetcher.saveCustomPlaylistCoverFromUri(context, targetPlaylist.id, uri)
                if (saved != null) {
                    ArtworkRepository.notifyPlaylistCoverUpdated(targetPlaylist.id)
                    statusBanner = "Updated cover for playlist \"${targetPlaylist.name}\""
                } else {
                    statusBanner = "Could not load that image. Please try another photo."
                }
            }
        }
    }

    LaunchedEffect(tracks.size, coverVersion) {
        isScanningLibrary = true
        val missing = withContext(Dispatchers.IO) {
            tracks.filter { track ->
                val isRadio = track.album.equals("Live Radio", ignoreCase = true) ||
                    track.folderName.equals("Live Radio", ignoreCase = true)
                !isRadio && !CoverArtFetcher.hasAnyLocalArtwork(context, track)
            }.map { it.id }.toSet()
        }
        missingTrackIds = missing
        isScanningLibrary = false
    }

    val filteredSongs = remember(tracks, missingTrackIds, showOnlyMissing, songSearchQuery) {
        val base = if (showOnlyMissing) {
            tracks.filter { it.id in missingTrackIds }
        } else {
            tracks
        }
        val q = songSearchQuery.trim().lowercase()
        val matched = if (q.isEmpty()) {
            base
        } else {
            base.filter {
                it.title.lowercase().contains(q) ||
                    it.artist.lowercase().contains(q) ||
                    it.album.lowercase().contains(q)
            }
        }
        matched.take(80)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(LiquidColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 48.dp)
    ) {
        item {
            SettingsPageTopBar(
                title = "Artwork & Cover Studio",
                subtitle = "Fix missing album art & customize song or playlist covers",
                onBack = onBack
            )
        }

        // Section 1: Automatic Album Art Finder
        item {
            SettingsGroupCard("Automatic Album Art", accentColor) {
                AboutMetaRow(
                    "Songs Checked",
                    if (isScanningLibrary) "Scanning library..." else "${tracks.size} songs"
                )
                AboutMetaRow(
                    "Missing Cover Art",
                    if (isScanningLibrary) "Checking..." else "${missingTrackIds.size} songs"
                )
                if (!statusBanner.isNullOrBlank()) {
                    Text(
                        text = statusBanner.orEmpty(),
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = accentColor,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                if (isBatchFetching) {
                    Spacer(Modifier.height(6.dp))
                    val progress = if (batchTotal > 0) {
                        (batchCompleted.toFloat() / batchTotal.toFloat()).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape),
                        color = accentColor,
                        trackColor = accentColor.copy(alpha = 0.18f)
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Matching $batchCompleted of $batchTotal · $batchUpdated found · $batchCurrentTitle",
                        style = MaterialTheme.typography.labelSmall,
                        color = LiquidColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                } else {
                    Text(
                        text = "Matches downloaded songs online and saves accurate high-resolution album covers automatically.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LiquidColors.TextSecondary
                    )
                }
                Spacer(Modifier.height(8.dp))
                CalmSurfaceCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clickable(enabled = !isBatchFetching && !isScanningLibrary) {
                            scope.launch {
                                isBatchFetching = true
                                batchCompleted = 0
                                batchTotal = missingTrackIds.size
                                batchUpdated = 0
                                batchCurrentTitle = ""
                                statusBanner = null
                                val result = CoverArtFetcher.batchAutoFetchMissingCovers(
                                    context = context,
                                    tracks = tracks,
                                    onTrackUpdated = { updatedTrack ->
                                        ArtworkRepository.notifyCoverUpdated(updatedTrack.id, updatedTrack.albumId)
                                    },
                                    onProgress = { done, total, updated, current ->
                                        batchCompleted = done
                                        batchTotal = total
                                        batchUpdated = updated
                                        batchCurrentTitle = current
                                    }
                                )
                                ArtworkRepository.notifyAllCoversUpdated()
                                isBatchFetching = false
                                statusBanner = when {
                                    result.missingFound == 0 -> "All songs already have album art."
                                    result.updated > 0 -> "Downloaded accurate artwork for ${result.updated} of ${result.missingFound} songs."
                                    else -> "No online matches found for the remaining ${result.missingFound} songs. You can pick photos below."
                                }
                            }
                        },
                    shape = CircleShape
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoFixHigh,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (isBatchFetching) "Finding Album Art..." else "Auto-Fetch Missing Album Art",
                            color = accentColor,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Section 2: Dedicated Playlist Covers Section
        item {
            SettingsGroupCard("Playlist Covers", accentColor) {
                if (playlists.isEmpty()) {
                    Text(
                        text = "Create a playlist in Library first, then set any custom cover photo here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LiquidColors.TextSecondary
                    )
                } else {
                    Text(
                        text = "Choose a custom cover photo for any playlist, or reset back to the automatic 4-track mosaic.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LiquidColors.TextSecondary
                    )
                    Spacer(Modifier.height(6.dp))
                    playlists.distinctBy { it.id }.forEach { playlist ->
                        val plTracks = remember(playlist.trackIds, tracksById) {
                            playlist.trackIds.mapNotNull { tracksById[it] }
                        }
                        val hasCustom = remember(playlist.id, coverVersion) {
                            CoverArtFetcher.hasCustomPlaylistCover(context, playlist.id)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PlaylistCoverArt(
                                tracks = plTracks,
                                size = 48.dp,
                                cornerRadius = 12.dp,
                                titleSeed = playlist.name,
                                playlistId = playlist.id
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = playlist.name,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = LiquidColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (hasCustom) {
                                        "Custom cover · ${playlist.trackIds.size} songs"
                                    } else {
                                        "Auto mosaic · ${playlist.trackIds.size} songs"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (hasCustom) accentColor else LiquidColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (hasCustom) {
                                IconButton(
                                    onClick = {
                                        CoverArtFetcher.clearCustomPlaylistCover(context, playlist.id)
                                        ArtworkRepository.notifyPlaylistCoverUpdated(playlist.id)
                                        statusBanner = "Reset cover for \"${playlist.name}\""
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = "Reset playlist cover",
                                        tint = LiquidColors.TextSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(accentColor.copy(alpha = 0.14f))
                                    .border(0.75.dp, accentColor.copy(alpha = 0.35f), CircleShape)
                                    .clickable {
                                        pendingSongForPhoto = null
                                        pendingPlaylistForPhoto = playlist
                                        imagePickerLauncher.launch("image/*")
                                    }
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.PhotoLibrary,
                                        contentDescription = null,
                                        tint = accentColor,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        text = if (hasCustom) "Change" else "Add Photo",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = accentColor
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Section 3: Dedicated Song Covers Section
        item {
            SettingsGroupCard("Song Covers", accentColor) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CoverFilterChip(
                        label = "Missing Art (${missingTrackIds.size})",
                        selected = showOnlyMissing,
                        accentColor = accentColor,
                        modifier = Modifier.weight(1f),
                        onClick = { showOnlyMissing = true }
                    )
                    CoverFilterChip(
                        label = "All Songs (${tracks.size})",
                        selected = !showOnlyMissing,
                        accentColor = accentColor,
                        modifier = Modifier.weight(1f),
                        onClick = { showOnlyMissing = false }
                    )
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = songSearchQuery,
                    onValueChange = { songSearchQuery = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = {
                        Text(
                            text = "Search song, artist, or album",
                            style = MaterialTheme.typography.bodySmall,
                            color = LiquidColors.TextSecondary
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = LiquidColors.TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    trailingIcon = {
                        if (songSearchQuery.isNotEmpty()) {
                            IconButton(onClick = { songSearchQuery = "" }) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Clear search",
                                    tint = LiquidColors.TextSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = accentColor,
                        unfocusedBorderColor = LiquidColors.GlassBorder,
                        focusedTextColor = LiquidColors.TextPrimary,
                        unfocusedTextColor = LiquidColors.TextPrimary
                    )
                )

                if (filteredSongs.isEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = if (showOnlyMissing && songSearchQuery.isBlank()) {
                            "Every song in your library has album art. Switch to \"All Songs\" to customize any track."
                        } else {
                            "No songs match that filter."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = LiquidColors.TextSecondary
                    )
                }
            }
        }

        items(filteredSongs, key = { it.id }) { track ->
            val hasCustom = remember(track.id, coverVersion) {
                CoverArtFetcher.hasCustomCover(context, track.id)
            }
            CalmSurfaceCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TrackArtwork(
                        track = track,
                        size = 46.dp,
                        cornerRadius = 11.dp
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = LiquidColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (hasCustom) "${track.artist} · Custom cover" else track.artist,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (hasCustom) accentColor else LiquidColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (hasCustom) {
                        IconButton(
                            onClick = {
                                CoverArtFetcher.clearCustomCover(context, track.id)
                                ArtworkRepository.notifyCoverUpdated(track.id, track.albumId)
                                statusBanner = "Reset cover for \"${track.title}\""
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Reset song cover",
                                tint = LiquidColors.TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            onlinePickerTrack = track
                            onlinePickerLoading = true
                            onlinePickerCandidates = emptyList()
                            scope.launch {
                                val query = CoverArtFetcher.buildCleanSearchQuery(track.title, track.artist)
                                val raw = CoverArtFetcher.searchCovers(query, limit = 10)
                                val ranked = CoverArtFetcher.rankCandidatesForTrack(
                                    candidates = raw,
                                    title = track.title,
                                    artist = track.artist,
                                    album = track.album,
                                    durationMs = track.durationMs
                                )
                                onlinePickerCandidates = ranked.map { it.first }.take(6)
                                onlinePickerLoading = false
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "Find cover online",
                            tint = accentColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            pendingPlaylistForPhoto = null
                            pendingSongForPhoto = track
                            imagePickerLauncher.launch("image/*")
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Image,
                            contentDescription = "Pick photo from gallery",
                            tint = LiquidColors.TextPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }

    // Online Cover Picker Dialog for choosing the exact album cover for a song
    val pickerTrack = onlinePickerTrack
    if (pickerTrack != null) {
        AlertDialog(
            onDismissRequest = { onlinePickerTrack = null },
            containerColor = LiquidColors.SurfaceElevated,
            title = {
                Text(
                    text = "Select Album Art",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = LiquidColors.TextPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "${pickerTrack.title} · ${pickerTrack.artist}",
                        style = MaterialTheme.typography.bodySmall,
                        color = LiquidColors.TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    when {
                        onlinePickerLoading -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(120.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = accentColor, modifier = Modifier.size(28.dp))
                            }
                        }
                        onlinePickerCandidates.isEmpty() -> {
                            Text(
                                text = "No online album art matches found. You can pick a photo from your device instead.",
                                style = MaterialTheme.typography.bodySmall,
                                color = LiquidColors.TextSecondary
                            )
                        }
                        else -> {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                onlinePickerCandidates.chunked(3).forEach { rowItems ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        rowItems.forEach { candidate ->
                                            OnlineCoverPreviewTile(
                                                candidate = candidate,
                                                modifier = Modifier.weight(1f),
                                                onSelect = {
                                                    scope.launch {
                                                        val saved = CoverArtFetcher.saveCustomCover(
                                                            context = context,
                                                            trackId = pickerTrack.id,
                                                            imageUrl = candidate.artworkUrl
                                                        )
                                                        if (saved != null) {
                                                            ArtworkRepository.notifyCoverUpdated(
                                                                pickerTrack.id,
                                                                pickerTrack.albumId
                                                            )
                                                            missingTrackIds = missingTrackIds - pickerTrack.id
                                                            statusBanner = "Applied album art to \"${pickerTrack.title}\""
                                                        }
                                                        onlinePickerTrack = null
                                                    }
                                                }
                                            )
                                        }
                                        repeat(3 - rowItems.size) {
                                            Spacer(Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val target = pickerTrack
                        onlinePickerTrack = null
                        pendingPlaylistForPhoto = null
                        pendingSongForPhoto = target
                        imagePickerLauncher.launch("image/*")
                    }
                ) {
                    Text("Pick Photo", color = accentColor)
                }
            },
            dismissButton = {
                TextButton(onClick = { onlinePickerTrack = null }) {
                    Text("Close", color = LiquidColors.TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun CoverFilterChip(
    label: String,
    selected: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(38.dp)
            .clip(CircleShape)
            .background(if (selected) accentColor.copy(alpha = 0.18f) else LiquidColors.SurfaceElevated)
            .border(
                width = 0.85.dp,
                color = if (selected) accentColor.copy(alpha = 0.55f) else LiquidColors.GlassBorder,
                shape = CircleShape
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = if (selected) accentColor else LiquidColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun OnlineCoverPreviewTile(
    candidate: CoverArtCandidate,
    modifier: Modifier = Modifier,
    onSelect: () -> Unit
) {
    var bmp by remember(candidate.artworkUrl) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(candidate.artworkUrl) {
        bmp = CoverArtFetcher.downloadBitmap(candidate.artworkUrl)
    }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onSelect),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(12.dp))
                .background(LiquidColors.Background)
                .border(0.75.dp, LiquidColors.GlassBorder, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            val loaded = bmp
            if (loaded != null) {
                Image(
                    bitmap = loaded.asImageBitmap(),
                    contentDescription = candidate.album.ifBlank { candidate.title },
                    contentScale = ContentScale.Crop,
                    filterQuality = FilterQuality.High,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Image,
                    contentDescription = null,
                    tint = LiquidColors.TextSecondary.copy(alpha = 0.4f),
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = candidate.album.ifBlank { candidate.title },
            style = MaterialTheme.typography.labelSmall,
            color = LiquidColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
