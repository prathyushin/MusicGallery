package com.prathyushin.musicgallery.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import com.prathyushin.musicgallery.data.IndicSearchDatabase
import com.prathyushin.musicgallery.data.LyricsRepository
import com.prathyushin.musicgallery.data.LyricsSearchHit
import com.prathyushin.musicgallery.ui.components.LiquidGlassContainer
import com.prathyushin.musicgallery.ui.components.formatDuration
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.ui.LiquidColors
import com.prathyushin.musicgallery.ui.components.TrackRow

@Composable
fun SearchScreen(
    query: String,
    onQueryChange: (String) -> Unit,
    tracks: List<Track>,
    currentTrackId: Long?,
    favorites: Set<Long>,
    onPlayTracks: (List<Track>, Int) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onStartRadio: (Track) -> Unit = {},
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onInspectTrack: (Track) -> Unit = {},
    onPlayTrackAtTimestamp: ((Track, Long) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val indicDb = remember(context) { IndicSearchDatabase(context) }
    var lyricHits by remember { mutableStateOf<List<LyricsSearchHit>>(emptyList()) }

    LaunchedEffect(tracks) {
        if (tracks.isNotEmpty()) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching { indicDb.indexTracks(tracks) }
            }
        }
    }

    LaunchedEffect(query, tracks) {
        lyricHits = if (query.trim().length >= 3) {
            LyricsRepository.searchOfflineLyrics(context, query, tracks)
        } else emptyList()
    }

    val results = remember(query, tracks) {
        if (query.isBlank()) emptyList()
        else {
            val ftsIds = runCatching { indicDb.searchTrackIds(query, 80) }.getOrDefault(emptyList())
            val direct = tracks.filter {
                it.title.contains(query, ignoreCase = true) ||
                    it.artist.contains(query, ignoreCase = true) ||
                    it.album.contains(query, ignoreCase = true) ||
                    it.folderName.contains(query, ignoreCase = true)
            }
            if (ftsIds.isEmpty()) {
                direct
            } else {
                val byId = tracks.associateBy { it.id }
                val ftsTracks = ftsIds.mapNotNull { byId[it] }
                (ftsTracks + direct).distinctBy { it.id }
            }
        }
    }

    Column(modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(12.dp))
        Text(
            text = "Search",
            style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
            color = LiquidColors.TextPrimary
        )
        Spacer(Modifier.height(14.dp))
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = RoundedCornerShape(22.dp),
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Rounded.Close, "Clear search")
                    }
                }
            },
            placeholder = { Text("Songs, artists, albums, folders or lyrics") }
        )
        Spacer(Modifier.height(16.dp))

        when {
            query.isBlank() -> {
                Text(
                    text = "Instant offline search across ${tracks.size} local tracks.",
                    color = LiquidColors.TextSecondary,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            results.isEmpty() && lyricHits.isEmpty() -> {
                Box(Modifier.fillMaxWidth().padding(vertical = 72.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Rounded.SearchOff, null, tint = LiquidColors.TextSecondary, modifier = Modifier.size(44.dp))
                        Spacer(Modifier.height(12.dp))
                        Text("No matches in your library", color = LiquidColors.TextPrimary, fontWeight = FontWeight.Bold)
                    }
                }
            }
            else -> {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    contentPadding = PaddingValues(bottom = 165.dp)
                ) {
                    if (lyricHits.isNotEmpty()) {
                        item {
                            Text(
                                text = "MATCHED IN LYRICS",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = LiquidColors.Accent,
                                modifier = Modifier.padding(top = 4.dp, bottom = 6.dp)
                            )
                        }
                        itemsIndexed(lyricHits, key = { idx, h -> "lyric_${h.track.id}_$idx" }) { _, hit ->
                            LiquidGlassContainer(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 6.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable {
                                        if (onPlayTrackAtTimestamp != null) {
                                            onPlayTrackAtTimestamp(hit.track, hit.timestampMs)
                                        } else {
                                            onPlayTracks(listOf(hit.track), 0)
                                        }
                                    },
                                shape = RoundedCornerShape(18.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.Lyrics, null, tint = LiquidColors.Accent, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = "“${hit.matchedLine}”",
                                            color = LiquidColors.TextPrimary,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${hit.track.title} · ${hit.track.artist} · ${formatDuration(hit.timestampMs)}",
                                            color = LiquidColors.TextSecondary,
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                    itemsIndexed(results, key = { _, t -> t.id }) { index, track ->
                        TrackRow(
                            track = track,
                            isPlayingCurrent = track.id == currentTrackId,
                            isFavorite = track.id in favorites,
                            onClick = { onPlayTracks(results, index) },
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
    }
}
