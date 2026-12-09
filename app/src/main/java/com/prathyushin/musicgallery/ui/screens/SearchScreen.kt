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
import androidx.compose.runtime.remember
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
    modifier: Modifier = Modifier
) {
    val results = remember(query, tracks) {
        if (query.isBlank()) emptyList()
        else tracks.filter {
            it.title.contains(query, ignoreCase = true) ||
                it.artist.contains(query, ignoreCase = true) ||
                it.album.contains(query, ignoreCase = true) ||
                it.folderName.contains(query, ignoreCase = true)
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
            placeholder = { Text("Songs, artists, albums or folders") }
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
            results.isEmpty() -> {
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
