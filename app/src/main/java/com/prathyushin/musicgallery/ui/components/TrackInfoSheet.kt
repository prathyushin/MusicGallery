package com.prathyushin.musicgallery.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import com.prathyushin.musicgallery.data.AudioInspector
import com.prathyushin.musicgallery.data.AudioTechnicalInfo
import com.prathyushin.musicgallery.data.CoverArtCandidate
import com.prathyushin.musicgallery.data.CoverArtFetcher
import com.prathyushin.musicgallery.data.OnlineTrackMetadata
import com.prathyushin.musicgallery.data.TrackMetadataFetcher
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.ui.LiquidColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun TrackInfoAndEditorSheet(
    track: Track,
    accentColor: Color,
    onSaveMetadata: (title: String, artist: String, album: String, year: Int) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var techInfo by remember(track.id) { mutableStateOf<AudioTechnicalInfo?>(null) }
    var title by remember(track.id) { mutableStateOf(track.title) }
    var artist by remember(track.id) { mutableStateOf(track.artist) }
    var album by remember(track.id) { mutableStateOf(track.album) }
    var yearText by remember(track.id) { mutableStateOf(if (track.year > 0) track.year.toString() else "") }

    var coverQuery by remember(track.id) {
        mutableStateOf(CoverArtFetcher.buildCleanSearchQuery(track.title, track.artist))
    }
    var coverResults by remember(track.id) { mutableStateOf<List<CoverArtCandidate>>(emptyList()) }
    var isSearchingCovers by remember(track.id) { mutableStateOf(false) }
    var coverStatus by remember(track.id) { mutableStateOf<String?>(null) }

    var metaQuery by remember(track.id) {
        mutableStateOf(TrackMetadataFetcher.buildCleanTitleQuery(track.title, track.filePath))
    }
    var metaResults by remember(track.id) { mutableStateOf<List<OnlineTrackMetadata>>(emptyList()) }
    var isSearchingMeta by remember(track.id) { mutableStateOf(false) }
    var metaStatus by remember(track.id) { mutableStateOf<String?>(null) }

    LaunchedEffect(track.id) {
        techInfo = withContext(Dispatchers.IO) { AudioInspector.inspect(context, track) }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Audio Inspector & Tag Editor",
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = LiquidColors.TextPrimary
        )

        // Online Album Cover Search & Apply
        LiquidGlassContainer(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TrackArtwork(
                        track = track,
                        size = 64.dp,
                        cornerRadius = 14.dp
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "Album Cover Art",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = LiquidColors.TextPrimary
                        )
                        Text(
                            text = coverStatus ?: "Search online by song name to add or replace cover art.",
                            style = MaterialTheme.typography.bodySmall,
                            color = LiquidColors.TextSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = coverQuery,
                        onValueChange = { coverQuery = it },
                        label = { Text("Search cover art") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            if (coverQuery.isBlank() || isSearchingCovers) return@Button
                            isSearchingCovers = true
                            coverStatus = "Searching online covers…"
                            scope.launch {
                                val found = CoverArtFetcher.searchCovers(coverQuery, limit = 8)
                                coverResults = found
                                isSearchingCovers = false
                                coverStatus = if (found.isEmpty()) {
                                    "No covers found. Try a shorter song title."
                                } else {
                                    "Tap any cover below to apply it."
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accentColor,
                            contentColor = LiquidColors.contentOnAccent(accentColor)
                        ),
                        modifier = Modifier.height(52.dp)
                    ) {
                        if (isSearchingCovers) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = LiquidColors.contentOnAccent(accentColor)
                            )
                        } else {
                            Text("Find", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                if (coverResults.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(coverResults, key = { it.artworkUrl }) { candidate ->
                            Column(
                                modifier = Modifier
                                    .width(88.dp)
                                    .clickable {
                                        coverStatus = "Saving cover…"
                                        scope.launch {
                                            val saved = CoverArtFetcher.saveCustomCover(
                                                context = context,
                                                trackId = track.id,
                                                imageUrl = candidate.artworkUrl
                                            )
                                            if (saved != null) {
                                                ArtworkRepository.notifyCoverUpdated(track.id, track.albumId)
                                                coverStatus = "Cover applied!"
                                            } else {
                                                coverStatus = "Could not download cover. Try another."
                                            }
                                        }
                                    },
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                AsyncImage(
                                    model = candidate.artworkUrl,
                                    contentDescription = candidate.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(84.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .border(1.dp, accentColor.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = candidate.album.ifBlank { candidate.title },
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

        techInfo?.let { info ->
            LiquidGlassContainer(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    InfoRow("Codec", info.codec)
                    InfoRow(
                        "Bitrate",
                        if (info.bitrateKbps > 0) "${info.bitrateKbps} kbps" else "Variable / Unknown"
                    )
                    InfoRow(
                        "Sample Rate",
                        if (info.sampleRateHz > 0) "%.1f kHz".format(info.sampleRateHz / 1000f) else "Unknown"
                    )
                    InfoRow(
                        "Channels",
                        when (info.channels) {
                            1 -> "Mono"
                            2 -> "Stereo"
                            else -> if (info.channels > 0) "${info.channels} ch" else "Unknown"
                        }
                    )
                    if (info.fileSizeBytes > 0L) {
                        InfoRow("File Size", "%.2f MB".format(info.fileSizeBytes / (1024f * 1024f)))
                    }
                    if (info.filePath.isNotBlank()) {
                        InfoRow("Path", info.filePath)
                    }
                }
            }
        }

        Text(
            text = "Edit Metadata",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = LiquidColors.TextPrimary
        )

        // Online Artist, Album & Year Lookup
        LiquidGlassContainer(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Find Artist & Song Info Online",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = LiquidColors.TextPrimary
                )
                Text(
                    text = metaStatus ?: "Search by song name to auto-fill artist, album, and release year.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LiquidColors.TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = metaQuery,
                        onValueChange = { metaQuery = it },
                        label = { Text("Search song title") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            if (metaQuery.isBlank() || isSearchingMeta) return@Button
                            isSearchingMeta = true
                            metaStatus = "Searching song info…"
                            scope.launch {
                                val found = TrackMetadataFetcher.searchMetadata(metaQuery, limit = 6)
                                metaResults = found
                                isSearchingMeta = false
                                metaStatus = if (found.isEmpty()) {
                                    "No matches found. Try a shorter song title."
                                } else {
                                    "Tap a match below to fill Artist, Album & Year."
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accentColor,
                            contentColor = LiquidColors.contentOnAccent(accentColor)
                        ),
                        modifier = Modifier.height(52.dp)
                    ) {
                        if (isSearchingMeta) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = LiquidColors.contentOnAccent(accentColor)
                            )
                        } else {
                            Text(
                                text = "Lookup",
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (metaResults.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        metaResults.take(5).forEach { match ->
                            val subtitleParts = buildList {
                                add(match.artist)
                                if (match.album.isNotBlank()) add(match.album)
                                if (match.year > 0) add(match.year.toString())
                            }.joinToString(" · ")
                            LiquidGlassContainer(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (match.artist.isNotBlank()) artist = match.artist
                                        if (match.album.isNotBlank()) album = match.album
                                        if (match.year > 0) yearText = match.year.toString()
                                        if (title.isBlank() && match.title.isNotBlank()) title = match.title
                                        metaStatus = "Filled from online match — tap Save Metadata below."
                                    },
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = match.title,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = LiquidColors.TextPrimary,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = subtitleParts,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LiquidColors.TextSecondary,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("Title") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = artist,
            onValueChange = { artist = it },
            label = { Text("Artist") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = album,
            onValueChange = { album = it },
            label = { Text("Album") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = yearText,
            onValueChange = { yearText = it.filter(Char::isDigit).take(4) },
            label = { Text("Year") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Button(
            onClick = {
                onSaveMetadata(title, artist, album, yearText.toIntOrNull() ?: 0)
                onDismiss()
            },
            colors = ButtonDefaults.buttonColors(
                containerColor = accentColor,
                contentColor = LiquidColors.Background
            ),
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
            Text("Save Metadata", fontWeight = FontWeight.Bold)
        }

        Spacer(Modifier.height(14.dp))
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = LiquidColors.TextSecondary, style = MaterialTheme.typography.labelMedium)
        Text(
            text = value,
            color = LiquidColors.TextPrimary,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 16.dp)
        )
    }
}
