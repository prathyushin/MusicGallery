package com.prathyushin.musicgallery.ui.components

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.prathyushin.musicgallery.data.CoverArtCandidate
import com.prathyushin.musicgallery.data.CoverArtFetcher
import com.prathyushin.musicgallery.data.InputSanitizer
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.ui.LiquidColors
import com.prathyushin.musicgallery.ui.screens.OnlineCoverPreviewTile
import kotlinx.coroutines.launch

sealed class QuickArtworkTarget {
    abstract val dialogTitle: String
    abstract val displayTitle: String
    abstract val defaultSearchQuery: String

    data class TrackTarget(val track: Track) : QuickArtworkTarget() {
        override val dialogTitle: String = "Change Song Artwork"
        override val displayTitle: String = "${track.title} · ${track.artist}"
        override val defaultSearchQuery: String =
            CoverArtFetcher.buildCleanSearchQuery(track.title, track.artist)
    }

    data class AlbumTarget(
        val albumId: Long,
        val albumName: String,
        val artistName: String
    ) : QuickArtworkTarget() {
        override val dialogTitle: String = "Change Album Artwork"
        override val displayTitle: String = albumName
        override val defaultSearchQuery: String =
            CoverArtFetcher.buildCleanSearchQuery(albumName, artistName)
    }

    data class PlaylistTarget(
        val playlistId: Long,
        val playlistName: String
    ) : QuickArtworkTarget() {
        override val dialogTitle: String = "Change Playlist Artwork"
        override val displayTitle: String = playlistName
        override val defaultSearchQuery: String =
            CoverArtFetcher.buildCleanSearchQuery(playlistName, "")
    }
}

@Composable
fun QuickArtworkPickerDialog(
    target: QuickArtworkTarget,
    accentColor: Color,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val coverVersion by ArtworkRepository.coverUpdateVersion.collectAsState()

    val hasCustomArtwork = remember(target, coverVersion) {
        when (target) {
            is QuickArtworkTarget.TrackTarget -> CoverArtFetcher.hasCustomCover(context, target.track.id)
            is QuickArtworkTarget.AlbumTarget -> CoverArtFetcher.hasCustomAlbumCover(context, target.albumId)
            is QuickArtworkTarget.PlaylistTarget -> CoverArtFetcher.hasCustomPlaylistCover(context, target.playlistId)
        }
    }

    var onlineSearchText by remember(target) { mutableStateOf(target.defaultSearchQuery) }
    var directImageUrlText by remember(target) { mutableStateOf("") }
    var onlineLoading by remember(target) { mutableStateOf(false) }
    var onlineCandidates by remember(target) { mutableStateOf<List<CoverArtCandidate>>(emptyList()) }
    var onlineError by remember(target) { mutableStateOf<String?>(null) }

    fun runOnlineSearch(query: String) {
        scope.launch {
            onlineLoading = true
            onlineError = null
            onlineCandidates = emptyList()
            val clean = query.trim()
            if (clean.length < 2) {
                onlineLoading = false
                return@launch
            }
            val raw = CoverArtFetcher.searchCovers(clean, limit = 15, includeWebImages = true)
            val isDefaultQuery = clean.equals(target.defaultSearchQuery.trim(), ignoreCase = true)
            onlineCandidates = if (!isDefaultQuery) {
                raw.take(12)
            } else {
                val musicFirst = raw.filter { it.source != "Web" }
                val webExtra = raw.filter { it.source == "Web" }
                val rankedMusic = when (target) {
                    is QuickArtworkTarget.TrackTarget -> CoverArtFetcher.rankCandidatesForTrack(
                        candidates = musicFirst,
                        title = target.track.title,
                        artist = target.track.artist,
                        album = target.track.album,
                        durationMs = target.track.durationMs
                    ).map { it.first }
                    is QuickArtworkTarget.AlbumTarget -> CoverArtFetcher.rankCandidatesForTrack(
                        candidates = musicFirst,
                        title = target.albumName,
                        artist = target.artistName,
                        album = target.albumName
                    ).map { it.first }
                    is QuickArtworkTarget.PlaylistTarget -> musicFirst
                }
                (rankedMusic.take(6) + webExtra.take(6)).distinctBy { it.artworkUrl }.take(12)
            }
            onlineLoading = false
        }
    }

    fun applyImageUrl(imageUrl: String, allowWebsiteExtract: Boolean = false) {
        scope.launch {
            onlineLoading = true
            onlineError = null
            val updated = when (target) {
                is QuickArtworkTarget.TrackTarget -> {
                    val saved = CoverArtFetcher.saveCustomCover(context, target.track.id, imageUrl)
                    if (saved != null) ArtworkRepository.notifyCoverUpdated(target.track.id, target.track.albumId)
                    saved != null
                }
                is QuickArtworkTarget.AlbumTarget -> {
                    val saved = CoverArtFetcher.saveCustomAlbumCover(context, target.albumId, imageUrl)
                    if (saved != null) ArtworkRepository.notifyAlbumCoverUpdated(target.albumId)
                    saved != null
                }
                is QuickArtworkTarget.PlaylistTarget -> {
                    val saved = CoverArtFetcher.saveCustomPlaylistCover(context, target.playlistId, imageUrl)
                    if (saved != null) ArtworkRepository.notifyPlaylistCoverUpdated(target.playlistId)
                    saved != null
                }
            }
            if (updated) {
                onlineLoading = false
                Toast.makeText(context, "Updated artwork for \"${target.displayTitle}\"", Toast.LENGTH_SHORT).show()
                onDismiss()
            } else if (allowWebsiteExtract) {
                val extracted = CoverArtFetcher.fetchImagesFromWebsite(imageUrl, limit = 15)
                onlineLoading = false
                if (extracted.isNotEmpty()) {
                    onlineCandidates = extracted
                    onlineError = null
                } else {
                    onlineError = "No downloadable photos found at that link. Try a direct image link or another search."
                }
            } else {
                onlineLoading = false
                onlineError = "Could not load that photo. Tap another result or paste a link."
            }
        }
    }

    val galleryPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val updated = when (target) {
                is QuickArtworkTarget.TrackTarget -> {
                    val saved = CoverArtFetcher.saveCustomCoverFromUri(context, target.track.id, uri)
                    if (saved != null) ArtworkRepository.notifyCoverUpdated(target.track.id, target.track.albumId)
                    saved != null
                }
                is QuickArtworkTarget.AlbumTarget -> {
                    val saved = CoverArtFetcher.saveCustomAlbumCoverFromUri(context, target.albumId, uri)
                    if (saved != null) ArtworkRepository.notifyAlbumCoverUpdated(target.albumId)
                    saved != null
                }
                is QuickArtworkTarget.PlaylistTarget -> {
                    val saved = CoverArtFetcher.saveCustomPlaylistCoverFromUri(context, target.playlistId, uri)
                    if (saved != null) ArtworkRepository.notifyPlaylistCoverUpdated(target.playlistId)
                    saved != null
                }
            }
            if (updated) {
                Toast.makeText(context, "Updated artwork for \"${target.displayTitle}\"", Toast.LENGTH_SHORT).show()
                onDismiss()
            } else {
                Toast.makeText(context, "Could not load that photo. Try another image.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    LaunchedEffect(target) {
        runOnlineSearch(target.defaultSearchQuery)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LiquidColors.SurfaceElevated,
        title = {
            Text(
                text = target.dialogTitle,
                color = LiquidColors.TextPrimary,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = target.displayTitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = LiquidColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                            .clickable { runOnlineSearch(onlineSearchText) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Search, contentDescription = "Search", tint = accentColor, modifier = Modifier.size(20.dp))
                    }
                }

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
                                applyImageUrl(raw, allowWebsiteExtract = true)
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
                            text = "No online covers found. Try another search, paste an image link, or pick from Gallery.",
                            style = MaterialTheme.typography.bodySmall,
                            color = LiquidColors.TextSecondary
                        )
                    }
                    else -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 260.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            onlineCandidates.take(12).chunked(3).forEach { rowItems ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    rowItems.forEach { candidate ->
                                        OnlineCoverPreviewTile(
                                            candidate = candidate,
                                            modifier = Modifier.weight(1f),
                                            onSelect = { applyImageUrl(candidate.artworkUrl) }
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
                onClick = { galleryPickerLauncher.launch("image/*") }
            ) {
                Text("Pick from Gallery", color = accentColor)
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (hasCustomArtwork) {
                    TextButton(
                        onClick = {
                            when (target) {
                                is QuickArtworkTarget.TrackTarget -> {
                                    CoverArtFetcher.clearCustomCover(context, target.track.id)
                                    ArtworkRepository.notifyCoverUpdated(target.track.id, target.track.albumId)
                                }
                                is QuickArtworkTarget.AlbumTarget -> {
                                    CoverArtFetcher.clearCustomAlbumCover(context, target.albumId)
                                    ArtworkRepository.notifyAlbumCoverUpdated(target.albumId)
                                }
                                is QuickArtworkTarget.PlaylistTarget -> {
                                    CoverArtFetcher.clearCustomPlaylistCover(context, target.playlistId)
                                    ArtworkRepository.notifyPlaylistCoverUpdated(target.playlistId)
                                }
                            }
                            Toast.makeText(context, "Reset artwork for \"${target.displayTitle}\"", Toast.LENGTH_SHORT).show()
                            onDismiss()
                        }
                    ) {
                        Text("Reset", color = Color(0xFFEF4444))
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("Close", color = LiquidColors.TextSecondary)
                }
            }
        }
    )
}
