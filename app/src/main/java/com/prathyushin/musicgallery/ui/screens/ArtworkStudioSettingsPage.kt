package com.prathyushin.musicgallery.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Language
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
import com.prathyushin.musicgallery.data.InputSanitizer
import com.prathyushin.musicgallery.model.AlbumGroup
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

private enum class ArtworkStudioTab(val label: String) {
    SONGS("Songs"),
    ALBUMS("Albums"),
    PLAYLISTS("Playlists")
}

private sealed class CoverEditTarget {
    data class SongTarget(val track: Track) : CoverEditTarget()
    data class AlbumTarget(val album: AlbumGroup) : CoverEditTarget()
    data class PlaylistTarget(val playlist: Playlist) : CoverEditTarget()

    val displayTitle: String
        get() = when (this) {
            is SongTarget -> track.title
            is AlbumTarget -> album.name
            is PlaylistTarget -> playlist.name
        }

    val defaultSearchQuery: String
        get() = when (this) {
            is SongTarget -> CoverArtFetcher.buildCleanSearchQuery(track.title, track.artist)
            is AlbumTarget -> CoverArtFetcher.buildCleanSearchQuery(album.name, album.artist)
            is PlaylistTarget -> CoverArtFetcher.buildCleanSearchQuery(playlist.name, "")
        }
}

private sealed class RenameTarget {
    data class SongRename(val track: Track) : RenameTarget()
    data class AlbumRename(val album: AlbumGroup) : RenameTarget()
    data class PlaylistRename(val playlist: Playlist) : RenameTarget()
}

/**
 * Dedicated Artwork & Cover Studio inside Settings (kept separate from Home/Library chrome).
 *
 * Lets users edit artwork (from BOTH Internet search / direct image link AND phone Gallery)
 * and rename any Song, Album, or Playlist, plus batch auto-fetch missing album art.
 */
@Composable
internal fun ArtworkStudioSettingsPage(
    tracks: List<Track>,
    albums: List<AlbumGroup>,
    playlists: List<Playlist>,
    accentColor: Color,
    onUpdateTrackMetadata: (trackId: Long, title: String, artist: String, album: String, year: Int) -> Unit = { _, _, _, _, _ -> },
    onRenameAlbum: (albumId: Long, oldAlbumName: String, newAlbumName: String) -> Unit = { _, _, _ -> },
    onRenamePlaylist: (playlistId: Long, newName: String) -> Unit = { _, _ -> },
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val coverVersion by ArtworkRepository.coverUpdateVersion.collectAsState()

    val tracksById = remember(tracks) { tracks.associateBy { it.id } }

    var activeTab by remember { mutableStateOf(ArtworkStudioTab.SONGS) }
    var missingTrackIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var isScanningLibrary by remember { mutableStateOf(true) }

    var isBatchFetching by remember { mutableStateOf(false) }
    var batchCompleted by remember { mutableIntStateOf(0) }
    var batchTotal by remember { mutableIntStateOf(0) }
    var batchUpdated by remember { mutableIntStateOf(0) }
    var batchCurrentTitle by remember { mutableStateOf("") }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    var showOnlyMissing by remember { mutableStateOf(true) }
    var searchQuery by remember { mutableStateOf("") }

    // Pending gallery target
    var pendingGalleryTarget by remember { mutableStateOf<CoverEditTarget?>(null) }

    // Online cover search + direct URL import dialog state (works for Song, Album, and Playlist!)
    var onlineTarget by remember { mutableStateOf<CoverEditTarget?>(null) }
    var onlineSearchText by remember { mutableStateOf("") }
    var directImageUrlText by remember { mutableStateOf("") }
    var onlineLoading by remember { mutableStateOf(false) }
    var onlineCandidates by remember { mutableStateOf<List<CoverArtCandidate>>(emptyList()) }
    var onlineError by remember { mutableStateOf<String?>(null) }

    // Rename dialog state (works for Song, Album, and Playlist!)
    var renameTarget by remember { mutableStateOf<RenameTarget?>(null) }

    fun applyImageUrlToTarget(target: CoverEditTarget, imageUrl: String, allowWebsiteExtract: Boolean = false) {
        scope.launch {
            onlineLoading = true
            onlineError = null
            val savedOk = when (target) {
                is CoverEditTarget.SongTarget -> {
                    val saved = CoverArtFetcher.saveCustomCover(context, target.track.id, imageUrl)
                    if (saved != null) {
                        ArtworkRepository.notifyCoverUpdated(target.track.id, target.track.albumId)
                        missingTrackIds = missingTrackIds - target.track.id
                        statusBanner = "Updated cover for \"${target.track.title}\""
                        onlineTarget = null
                    }
                    saved != null
                }
                is CoverEditTarget.AlbumTarget -> {
                    val saved = CoverArtFetcher.saveCustomAlbumCover(context, target.album.id, imageUrl)
                    if (saved != null) {
                        ArtworkRepository.notifyAlbumCoverUpdated(target.album.id)
                        missingTrackIds = missingTrackIds - target.album.tracks.map { it.id }.toSet()
                        statusBanner = "Updated album cover for \"${target.album.name}\""
                        onlineTarget = null
                    }
                    saved != null
                }
                is CoverEditTarget.PlaylistTarget -> {
                    val saved = CoverArtFetcher.saveCustomPlaylistCover(context, target.playlist.id, imageUrl)
                    if (saved != null) {
                        ArtworkRepository.notifyPlaylistCoverUpdated(target.playlist.id)
                        statusBanner = "Updated playlist cover for \"${target.playlist.name}\""
                        onlineTarget = null
                    }
                    saved != null
                }
            }
            if (!savedOk) {
                if (allowWebsiteExtract) {
                    val extracted = CoverArtFetcher.fetchImagesFromWebsite(imageUrl, limit = 15)
                    if (extracted.isNotEmpty()) {
                        onlineCandidates = extracted
                        onlineError = null
                    } else {
                        onlineError = "No downloadable photos found at that link. Try a direct image link or another search."
                    }
                } else {
                    onlineError = "Could not load that photo. Tap another result or paste a link."
                }
            }
            onlineLoading = false
        }
    }

    fun runOnlineCoverSearch(target: CoverEditTarget, query: String) {
        scope.launch {
            onlineLoading = true
            onlineError = null
            onlineCandidates = emptyList()
            val clean = query.trim()
            if (clean.length < 2) {
                onlineLoading = false
                return@launch
            }
            val isDefaultQuery = clean.equals(target.defaultSearchQuery.trim(), ignoreCase = true)
            val rawWebFirst = !isDefaultQuery || target is CoverEditTarget.PlaylistTarget
            val raw = CoverArtFetcher.searchCovers(
                query = clean,
                limit = 60,
                includeWebImages = true,
                page = 0,
                rawWebFirst = rawWebFirst
            )
            onlineCandidates = if (rawWebFirst) {
                // Respect the user's exact custom web search order without re-ranking or truncation
                raw
            } else {
                val musicFirst = raw.filter { it.source != "Web" }
                val webExtra = raw.filter { it.source == "Web" }
                val rankedMusic = when (target) {
                    is CoverEditTarget.SongTarget -> CoverArtFetcher.rankCandidatesForTrack(
                        candidates = musicFirst,
                        title = target.track.title,
                        artist = target.track.artist,
                        album = target.track.album,
                        durationMs = target.track.durationMs
                    ).map { it.first }
                    is CoverEditTarget.AlbumTarget -> CoverArtFetcher.rankCandidatesForTrack(
                        candidates = musicFirst,
                        title = target.album.name,
                        artist = target.album.artist,
                        album = target.album.name
                    ).map { it.first }
                    is CoverEditTarget.PlaylistTarget -> musicFirst
                }
                (rankedMusic + webExtra).distinctBy { it.artworkUrl }
            }
            onlineLoading = false
        }
    }

    fun openOnlinePicker(target: CoverEditTarget) {
        onlineTarget = target
        val initialQuery = target.defaultSearchQuery
        onlineSearchText = initialQuery
        directImageUrlText = ""
        onlineError = null
        runOnlineCoverSearch(target, initialQuery)
    }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        val target = pendingGalleryTarget
        pendingGalleryTarget = null
        if (uri == null || target == null) return@rememberLauncherForActivityResult

        scope.launch {
            when (target) {
                is CoverEditTarget.SongTarget -> {
                    val saved = CoverArtFetcher.saveCustomCoverFromUri(context, target.track.id, uri)
                    if (saved != null) {
                        ArtworkRepository.notifyCoverUpdated(target.track.id, target.track.albumId)
                        missingTrackIds = missingTrackIds - target.track.id
                        statusBanner = "Updated cover for \"${target.track.title}\""
                    } else {
                        statusBanner = "Could not load that photo. Please try another image."
                    }
                }
                is CoverEditTarget.AlbumTarget -> {
                    val saved = CoverArtFetcher.saveCustomAlbumCoverFromUri(context, target.album.id, uri)
                    if (saved != null) {
                        ArtworkRepository.notifyAlbumCoverUpdated(target.album.id)
                        missingTrackIds = missingTrackIds - target.album.tracks.map { it.id }.toSet()
                        statusBanner = "Updated album cover for \"${target.album.name}\""
                    } else {
                        statusBanner = "Could not load that photo. Please try another image."
                    }
                }
                is CoverEditTarget.PlaylistTarget -> {
                    val saved = CoverArtFetcher.saveCustomPlaylistCoverFromUri(context, target.playlist.id, uri)
                    if (saved != null) {
                        ArtworkRepository.notifyPlaylistCoverUpdated(target.playlist.id)
                        statusBanner = "Updated playlist cover for \"${target.playlist.name}\""
                    } else {
                        statusBanner = "Could not load that photo. Please try another image."
                    }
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
                !isRadio && !CoverArtFetcher.hasAnyLocalArtwork(context, track) &&
                    !CoverArtFetcher.hasCustomAlbumCover(context, track.albumId)
            }.map { it.id }.toSet()
        }
        missingTrackIds = missing
        isScanningLibrary = false
    }

    val q = searchQuery.trim().lowercase()
    val filteredSongs = remember(tracks, missingTrackIds, showOnlyMissing, q) {
        val base = if (showOnlyMissing) tracks.filter { it.id in missingTrackIds } else tracks
        val matched = if (q.isEmpty()) base else base.filter {
            it.title.lowercase().contains(q) ||
                it.artist.lowercase().contains(q) ||
                it.album.lowercase().contains(q)
        }
        matched.take(80)
    }
    val filteredAlbums = remember(albums, q) {
        val base = albums.distinctBy { if (it.id != 0L) "id_${it.id}" else "name_${it.name.lowercase()}" }
        val matched = if (q.isEmpty()) base else base.filter {
            it.name.lowercase().contains(q) || it.artist.lowercase().contains(q)
        }
        matched.take(80)
    }
    val filteredPlaylists = remember(playlists, q) {
        val base = playlists.distinctBy { it.id }
        if (q.isEmpty()) base else base.filter { it.name.lowercase().contains(q) }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(LiquidColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 48.dp)
    ) {
        item {
            SettingsPageTopBar(
                title = "Artwork & Cover Studio",
                subtitle = "Edit covers & names for songs, albums, and playlists",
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
                    } else 0f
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
                        text = "Automatically downloads accurate high-resolution album covers, or import your own from the internet or phone gallery below.",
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
                                    else -> "No online matches found for the remaining ${result.missingFound} songs. You can import from internet or gallery below."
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

        // Section 2: Segmented Switcher (Songs | Albums | Playlists) + Search
        item {
            SettingsGroupCard("Edit Covers & Names", accentColor) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ArtworkStudioTab.entries.forEach { tab ->
                        val count = when (tab) {
                            ArtworkStudioTab.SONGS -> tracks.size
                            ArtworkStudioTab.ALBUMS -> albums.size
                            ArtworkStudioTab.PLAYLISTS -> playlists.size
                        }
                        CoverFilterChip(
                            label = "${tab.label} ($count)",
                            selected = activeTab == tab,
                            accentColor = accentColor,
                            modifier = Modifier.weight(1f),
                            onClick = { activeTab = tab }
                        )
                    }
                }

                if (activeTab == ArtworkStudioTab.SONGS) {
                    Spacer(Modifier.height(8.dp))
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
                }

                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = {
                        Text(
                            text = when (activeTab) {
                                ArtworkStudioTab.SONGS -> "Search song, artist, or album"
                                ArtworkStudioTab.ALBUMS -> "Search album or artist"
                                ArtworkStudioTab.PLAYLISTS -> "Search playlists"
                            },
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
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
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
            }
        }

        // Section 3: Tab-specific list (each row has Rename + Import from Internet + Pick from Gallery + Reset)
        when (activeTab) {
            ArtworkStudioTab.SONGS -> {
                if (filteredSongs.isEmpty()) {
                    item {
                        Text(
                            text = if (showOnlyMissing && q.isBlank()) {
                                "Every song in your library has album art. Switch to \"All Songs\" to customize any song's cover or name."
                            } else {
                                "No songs match that filter."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = LiquidColors.TextSecondary,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                } else {
                    items(filteredSongs, key = { "song_${it.id}" }) { track ->
                        val hasCustom = remember(track.id, coverVersion) {
                            CoverArtFetcher.hasCustomCover(context, track.id)
                        }
                        StudioMediaItemRow(
                            title = track.title,
                            subtitle = if (hasCustom) "${track.artist} · Custom cover" else "${track.artist} · ${track.album}",
                            isCustom = hasCustom,
                            accentColor = accentColor,
                            leadingArt = {
                                TrackArtwork(track = track, size = 48.dp, cornerRadius = 11.dp)
                            },
                            onRename = { renameTarget = RenameTarget.SongRename(track) },
                            onImportInternet = { openOnlinePicker(CoverEditTarget.SongTarget(track)) },
                            onPickGallery = {
                                pendingGalleryTarget = CoverEditTarget.SongTarget(track)
                                imagePickerLauncher.launch("image/*")
                            },
                            onReset = if (hasCustom) {
                                {
                                    CoverArtFetcher.clearCustomCover(context, track.id)
                                    ArtworkRepository.notifyCoverUpdated(track.id, track.albumId)
                                    statusBanner = "Reset cover for \"${track.title}\""
                                }
                            } else null
                        )
                    }
                }
            }

            ArtworkStudioTab.ALBUMS -> {
                if (filteredAlbums.isEmpty()) {
                    item {
                        Text(
                            text = "No albums found.",
                            style = MaterialTheme.typography.bodySmall,
                            color = LiquidColors.TextSecondary,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                } else {
                    items(filteredAlbums, key = { "album_${it.id}_${it.name}" }) { album ->
                        val hasCustom = remember(album.id, coverVersion) {
                            CoverArtFetcher.hasCustomAlbumCover(context, album.id)
                        }
                        StudioMediaItemRow(
                            title = album.name,
                            subtitle = if (hasCustom) {
                                "${album.artist} · ${album.tracks.size} songs · Custom cover"
                            } else {
                                "${album.artist} · ${album.tracks.size} songs"
                            },
                            isCustom = hasCustom,
                            accentColor = accentColor,
                            leadingArt = {
                                TrackArtwork(
                                    track = album.tracks.firstOrNull(),
                                    size = 48.dp,
                                    cornerRadius = 11.dp
                                )
                            },
                            onRename = { renameTarget = RenameTarget.AlbumRename(album) },
                            onImportInternet = { openOnlinePicker(CoverEditTarget.AlbumTarget(album)) },
                            onPickGallery = {
                                pendingGalleryTarget = CoverEditTarget.AlbumTarget(album)
                                imagePickerLauncher.launch("image/*")
                            },
                            onReset = if (hasCustom) {
                                {
                                    CoverArtFetcher.clearCustomAlbumCover(context, album.id)
                                    ArtworkRepository.notifyAlbumCoverUpdated(album.id)
                                    statusBanner = "Reset album cover for \"${album.name}\""
                                }
                            } else null
                        )
                    }
                }
            }

            ArtworkStudioTab.PLAYLISTS -> {
                if (filteredPlaylists.isEmpty()) {
                    item {
                        Text(
                            text = "Create a playlist in Library first, then change its cover photo or name here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = LiquidColors.TextSecondary,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                } else {
                    items(filteredPlaylists, key = { "playlist_${it.id}" }) { playlist ->
                        val plTracks = remember(playlist.trackIds, tracksById) {
                            playlist.trackIds.mapNotNull { tracksById[it] }
                        }
                        val hasCustom = remember(playlist.id, coverVersion) {
                            CoverArtFetcher.hasCustomPlaylistCover(context, playlist.id)
                        }
                        StudioMediaItemRow(
                            title = playlist.name,
                            subtitle = if (hasCustom) {
                                "Custom cover · ${playlist.trackIds.size} songs"
                            } else {
                                "Auto mosaic · ${playlist.trackIds.size} songs"
                            },
                            isCustom = hasCustom,
                            accentColor = accentColor,
                            leadingArt = {
                                PlaylistCoverArt(
                                    tracks = plTracks,
                                    size = 48.dp,
                                    cornerRadius = 11.dp,
                                    titleSeed = playlist.name,
                                    playlistId = playlist.id
                                )
                            },
                            onRename = { renameTarget = RenameTarget.PlaylistRename(playlist) },
                            onImportInternet = { openOnlinePicker(CoverEditTarget.PlaylistTarget(playlist)) },
                            onPickGallery = {
                                pendingGalleryTarget = CoverEditTarget.PlaylistTarget(playlist)
                                imagePickerLauncher.launch("image/*")
                            },
                            onReset = if (hasCustom) {
                                {
                                    CoverArtFetcher.clearCustomPlaylistCover(context, playlist.id)
                                    ArtworkRepository.notifyPlaylistCoverUpdated(playlist.id)
                                    statusBanner = "Reset cover for \"${playlist.name}\""
                                }
                            } else null
                        )
                    }
                }
            }
        }
    }

    // Unified "Import Cover from Internet" Dialog (Online Search + Direct Image Link + Gallery Switch)
    val activeOnlineTarget = onlineTarget
    if (activeOnlineTarget != null) {
        AlertDialog(
            onDismissRequest = { onlineTarget = null },
            containerColor = LiquidColors.SurfaceElevated,
            title = {
                Text(
                    text = "Import Cover from Internet",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = LiquidColors.TextPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = activeOnlineTarget.displayTitle,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = LiquidColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    // Editable internet search query
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = onlineSearchText,
                            onValueChange = { onlineSearchText = it },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            placeholder = { Text("Search any photo, movie, artist, or song", style = MaterialTheme.typography.bodySmall) },
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = accentColor,
                                unfocusedBorderColor = LiquidColors.GlassBorder,
                                focusedTextColor = LiquidColors.TextPrimary,
                                unfocusedTextColor = LiquidColors.TextPrimary
                            )
                        )
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(accentColor.copy(alpha = 0.16f))
                                .clickable { runOnlineCoverSearch(activeOnlineTarget, onlineSearchText) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Search, contentDescription = "Search", tint = accentColor, modifier = Modifier.size(20.dp))
                        }
                    }

                    // Direct Internet Image Link import
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = directImageUrlText,
                            onValueChange = { directImageUrlText = it },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            placeholder = { Text("Or paste photo / website link (https://...)", style = MaterialTheme.typography.bodySmall) },
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = accentColor,
                                unfocusedBorderColor = LiquidColors.GlassBorder,
                                focusedTextColor = LiquidColors.TextPrimary,
                                unfocusedTextColor = LiquidColors.TextPrimary
                            )
                        )
                        TextButton(
                            enabled = directImageUrlText.trim().isNotEmpty() && !onlineLoading,
                            onClick = {
                                val raw = directImageUrlText.trim()
                                if (InputSanitizer.isSafePublicHttpsUrl(raw)) {
                                    applyImageUrlToTarget(activeOnlineTarget, raw, allowWebsiteExtract = true)
                                } else {
                                    onlineError = "Please paste a valid public https:// image link."
                                }
                            }
                        ) {
                            Text("Use Link", color = accentColor, fontWeight = FontWeight.Bold)
                        }
                    }

                    if (!onlineError.isNullOrBlank()) {
                        Text(
                            text = onlineError.orEmpty(),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFEF4444)
                        )
                    }

                    when {
                        onlineLoading -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(110.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = accentColor, modifier = Modifier.size(28.dp))
                            }
                        }
                        onlineCandidates.isEmpty() -> {
                            Text(
                                text = "No online covers found for that search. Try a different search term, paste an image link, or pick from Gallery.",
                                style = MaterialTheme.typography.bodySmall,
                                color = LiquidColors.TextSecondary
                            )
                        }
                        else -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 220.dp, max = 380.dp)
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                onlineCandidates.chunked(3).forEach { rowItems ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        rowItems.forEach { candidate ->
                                            OnlineCoverPreviewTile(
                                                candidate = candidate,
                                                modifier = Modifier.weight(1f),
                                                onSelect = { applyImageUrlToTarget(activeOnlineTarget, candidate.artworkUrl) }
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
                        val target = activeOnlineTarget
                        onlineTarget = null
                        pendingGalleryTarget = target
                        imagePickerLauncher.launch("image/*")
                    }
                ) {
                    Text("Pick from Gallery", color = accentColor)
                }
            },
            dismissButton = {
                TextButton(onClick = { onlineTarget = null }) {
                    Text("Close", color = LiquidColors.TextSecondary)
                }
            }
        )
    }

    // Unified Rename Dialog for Song, Album, or Playlist
    val activeRename = renameTarget
    if (activeRename != null) {
        var titleInput by remember(activeRename) {
            mutableStateOf(
                when (activeRename) {
                    is RenameTarget.SongRename -> activeRename.track.title
                    is RenameTarget.AlbumRename -> activeRename.album.name
                    is RenameTarget.PlaylistRename -> activeRename.playlist.name
                }
            )
        }
        var artistInput by remember(activeRename) {
            mutableStateOf(if (activeRename is RenameTarget.SongRename) activeRename.track.artist else "")
        }
        var albumInput by remember(activeRename) {
            mutableStateOf(if (activeRename is RenameTarget.SongRename) activeRename.track.album else "")
        }

        AlertDialog(
            onDismissRequest = { renameTarget = null },
            containerColor = LiquidColors.SurfaceElevated,
            title = {
                Text(
                    text = when (activeRename) {
                        is RenameTarget.SongRename -> "Edit Song Details"
                        is RenameTarget.AlbumRename -> "Rename Album"
                        is RenameTarget.PlaylistRename -> "Rename Playlist"
                    },
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = LiquidColors.TextPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = titleInput,
                        onValueChange = { titleInput = it },
                        singleLine = true,
                        label = {
                            Text(
                                when (activeRename) {
                                    is RenameTarget.SongRename -> "Song name"
                                    is RenameTarget.AlbumRename -> "Album name"
                                    is RenameTarget.PlaylistRename -> "Playlist name"
                                }
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (activeRename is RenameTarget.SongRename) {
                        OutlinedTextField(
                            value = artistInput,
                            onValueChange = { artistInput = it },
                            singleLine = true,
                            label = { Text("Artist") },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = albumInput,
                            onValueChange = { albumInput = it },
                            singleLine = true,
                            label = { Text("Album") },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = titleInput.trim().isNotEmpty(),
                    onClick = {
                        val cleanTitle = titleInput.trim()
                        when (activeRename) {
                            is RenameTarget.SongRename -> {
                                onUpdateTrackMetadata(
                                    activeRename.track.id,
                                    cleanTitle,
                                    artistInput.trim().ifBlank { activeRename.track.artist },
                                    albumInput.trim().ifBlank { activeRename.track.album },
                                    activeRename.track.year
                                )
                                statusBanner = "Renamed song to \"$cleanTitle\""
                            }
                            is RenameTarget.AlbumRename -> {
                                onRenameAlbum(activeRename.album.id, activeRename.album.name, cleanTitle)
                                statusBanner = "Renamed album to \"$cleanTitle\""
                            }
                            is RenameTarget.PlaylistRename -> {
                                onRenamePlaylist(activeRename.playlist.id, cleanTitle)
                                statusBanner = "Renamed playlist to \"$cleanTitle\""
                            }
                        }
                        renameTarget = null
                    }
                ) {
                    Text("Save", color = accentColor, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text("Cancel", color = LiquidColors.TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun StudioMediaItemRow(
    title: String,
    subtitle: String,
    isCustom: Boolean,
    accentColor: Color,
    leadingArt: @Composable () -> Unit,
    onRename: () -> Unit,
    onImportInternet: () -> Unit,
    onPickGallery: () -> Unit,
    onReset: (() -> Unit)?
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
                verticalAlignment = Alignment.CenterVertically
            ) {
                leadingArt()
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = LiquidColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isCustom) accentColor else LiquidColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (onReset != null) {
                    IconButton(onClick = onReset) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Reset cover",
                            tint = LiquidColors.TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Clean 3-action strip: Rename | Internet | Gallery
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StudioActionChip(
                    icon = Icons.Rounded.Edit,
                    label = "Rename",
                    tint = LiquidColors.TextPrimary,
                    modifier = Modifier.weight(1f),
                    onClick = onRename
                )
                StudioActionChip(
                    icon = Icons.Rounded.Language,
                    label = "Internet",
                    tint = accentColor,
                    modifier = Modifier.weight(1f),
                    onClick = onImportInternet
                )
                StudioActionChip(
                    icon = Icons.Rounded.PhotoLibrary,
                    label = "Gallery",
                    tint = accentColor,
                    modifier = Modifier.weight(1f),
                    onClick = onPickGallery
                )
            }
        }
    }
}

@Composable
private fun StudioActionChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .height(34.dp)
            .clip(CircleShape)
            .background(tint.copy(alpha = 0.10f))
            .border(0.75.dp, tint.copy(alpha = 0.28f), CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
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
internal fun OnlineCoverPreviewTile(
    candidate: CoverArtCandidate,
    modifier: Modifier = Modifier,
    onSelect: () -> Unit
) {
    var bmp by remember(candidate.artworkUrl) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(candidate.artworkUrl, candidate.thumbnailUrl) {
        bmp = CoverArtFetcher.downloadPreviewThumbnail(
            primaryUrl = candidate.thumbnailUrl.ifBlank { candidate.artworkUrl },
            fallbackUrl = candidate.artworkUrl
        )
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
