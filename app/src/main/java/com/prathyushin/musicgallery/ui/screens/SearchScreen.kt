package com.prathyushin.musicgallery.ui.screens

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.prathyushin.musicgallery.data.LegalCatalogTrack
import com.prathyushin.musicgallery.data.LibriVoxCatalogClient
import com.prathyushin.musicgallery.data.LyricsRepository
import com.prathyushin.musicgallery.data.LyricsSearchHit
import com.prathyushin.musicgallery.data.OpenverseAudioClient
import com.prathyushin.musicgallery.data.RadioBrowserClient
import com.prathyushin.musicgallery.data.RadioStation
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.ui.LiquidColors
import com.prathyushin.musicgallery.ui.components.LiquidGlassContainer
import com.prathyushin.musicgallery.ui.components.TrackRow
import com.prathyushin.musicgallery.ui.components.formatDuration
import kotlinx.coroutines.delay

private val SearchTurquoise = Color(0xFF64DBE8)
private val SearchFlushOrange = Color(0xFFFF6D04)

private enum class SearchScope(val label: String) {
    ALL("All"),
    LOCAL("Local"),
    LIVE_RADIO("Live Radio"),
    OPEN_MUSIC("Open Music"),
    AUDIOBOOKS("Audiobooks")
}

private enum class LanguageFilter(val label: String, val queryHint: String) {
    ALL("All", ""),
    MALAYALAM("Malayalam", "malayalam"),
    HINDI("Hindi", "hindi"),
    TAMIL("Tamil", "tamil"),
    TELUGU("Telugu", "telugu"),
    CARNATIC("Carnatic", "carnatic"),
    HINDUSTANI("Hindustani", "hindustani"),
    ENGLISH("English", "english")
}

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
    onSearchTracks: ((String) -> List<Track>)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedScope by remember { mutableStateOf(SearchScope.ALL) }
    var selectedLang by remember { mutableStateOf(LanguageFilter.ALL) }
    var lyricHits by remember { mutableStateOf<List<LyricsSearchHit>>(emptyList()) }
    var onlineRadioHits by remember { mutableStateOf<List<RadioStation>>(emptyList()) }
    var onlineOpenHits by remember { mutableStateOf<List<LegalCatalogTrack>>(emptyList()) }
    var loadingOnline by remember { mutableStateOf(false) }

    val effectiveQuery = remember(query, selectedLang) {
        val base = query.trim()
        when {
            base.isNotEmpty() && selectedLang != LanguageFilter.ALL -> "$base ${selectedLang.queryHint}"
            base.isNotEmpty() -> base
            selectedLang != LanguageFilter.ALL -> selectedLang.queryHint
            else -> ""
        }
    }

    LaunchedEffect(effectiveQuery, tracks, selectedScope) {
        lyricHits = if (effectiveQuery.length >= 3 && (selectedScope == SearchScope.ALL || selectedScope == SearchScope.LOCAL)) {
            LyricsRepository.searchOfflineLyrics(context, effectiveQuery, tracks)
        } else emptyList()
    }

    LaunchedEffect(effectiveQuery, selectedScope) {
        if (effectiveQuery.length < 2 || selectedScope == SearchScope.LOCAL) {
            onlineRadioHits = emptyList()
            onlineOpenHits = emptyList()
            loadingOnline = false
            return@LaunchedEffect
        }
        loadingOnline = true
        delay(320L)
        if (selectedScope == SearchScope.ALL || selectedScope == SearchScope.LIVE_RADIO) {
            onlineRadioHits = RadioBrowserClient.searchStations(query = effectiveQuery, limit = 6)
                .getOrDefault(emptyList())
        } else {
            onlineRadioHits = emptyList()
        }
        onlineOpenHits = when (selectedScope) {
            SearchScope.ALL, SearchScope.OPEN_MUSIC -> OpenverseAudioClient.searchAudio(effectiveQuery, pageSize = 8)
                .getOrDefault(emptyList())
                .map { it.toLegalCatalogTrack() }
            SearchScope.AUDIOBOOKS -> LibriVoxCatalogClient.searchAudiobooks(effectiveQuery, limit = 8)
                .getOrDefault(emptyList())
            else -> emptyList()
        }
        loadingOnline = false
    }

    val localResults = remember(effectiveQuery, tracks, selectedScope) {
        if (effectiveQuery.isBlank() || (selectedScope != SearchScope.ALL && selectedScope != SearchScope.LOCAL)) {
            emptyList()
        } else {
            onSearchTracks?.invoke(effectiveQuery) ?: tracks.filter {
                it.title.contains(effectiveQuery, ignoreCase = true) ||
                    it.artist.contains(effectiveQuery, ignoreCase = true) ||
                    it.album.contains(effectiveQuery, ignoreCase = true) ||
                    it.folderName.contains(effectiveQuery, ignoreCase = true)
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
        Spacer(Modifier.height(12.dp))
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
            placeholder = { Text("Local songs, lyrics, live radio, open music…") }
        )
        Spacer(Modifier.height(10.dp))

        // Scope Chips
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(SearchScope.entries) { scope ->
                val selected = scope == selectedScope
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (selected) LiquidColors.Accent.copy(alpha = 0.24f) else LiquidColors.GlassDarkFill)
                        .clickable { selectedScope = scope }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = scope.label,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = if (selected) LiquidColors.Accent else LiquidColors.TextSecondary
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))

        // Language & Tradition Chips
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(LanguageFilter.entries) { lang ->
                val selected = lang == selectedLang
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) SearchTurquoise.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.06f))
                        .clickable { selectedLang = lang }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = lang.label,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (selected) SearchTurquoise else LiquidColors.TextSecondary
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))

        when {
            effectiveQuery.isBlank() -> {
                Text(
                    text = "Instant Indic & multilingual search across ${tracks.size} local tracks, offline lyrics, live radio, and Openverse.",
                    color = LiquidColors.TextSecondary,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            localResults.isEmpty() && lyricHits.isEmpty() && onlineRadioHits.isEmpty() && onlineOpenHits.isEmpty() && !loadingOnline -> {
                Box(Modifier.fillMaxWidth().padding(vertical = 72.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Rounded.SearchOff, null, tint = LiquidColors.TextSecondary, modifier = Modifier.size(44.dp))
                        Spacer(Modifier.height(12.dp))
                        Text("No matches found", color = LiquidColors.TextPrimary, fontWeight = FontWeight.Bold)
                    }
                }
            }
            else -> {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(bottom = 165.dp)
                ) {
                    if (lyricHits.isNotEmpty()) {
                        item {
                            Text(
                                text = "Matched in Lyrics",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = LiquidColors.Accent,
                                modifier = Modifier.padding(top = 4.dp, bottom = 4.dp)
                            )
                        }
                        itemsIndexed(lyricHits, key = { idx, h -> "lyric_${h.track.id}_$idx" }) { _, hit ->
                            LiquidGlassContainer(
                                modifier = Modifier
                                    .fillMaxWidth()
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

                    if (localResults.isNotEmpty()) {
                        item {
                            Text(
                                text = "LOCAL LIBRARY (${localResults.size})",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = SearchTurquoise,
                                modifier = Modifier.padding(top = 4.dp, bottom = 4.dp)
                            )
                        }
                        itemsIndexed(localResults, key = { _, t -> t.id }) { index, track ->
                            TrackRow(
                                track = track,
                                isPlayingCurrent = track.id == currentTrackId,
                                isFavorite = track.id in favorites,
                                onClick = { onPlayTracks(localResults, index) },
                                onToggleFavorite = { onToggleFavorite(track.id) },
                                onStartRadio = { onStartRadio(track) },
                                onPlayNext = { onPlayNext(track) },
                                onAddToQueue = { onAddToQueue(track) },
                                onAddToPlaylist = { onAddToPlaylist(track) },
                                onInspectTrack = { onInspectTrack(track) }
                            )
                        }
                    }

                    if (loadingOnline) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = LiquidColors.Accent)
                                Spacer(Modifier.width(8.dp))
                                Text("Searching live radio & open catalogs…", style = MaterialTheme.typography.labelSmall, color = LiquidColors.TextSecondary)
                            }
                        }
                    }

                    if (onlineRadioHits.isNotEmpty()) {
                        item {
                            Text(
                                text = "Live Radio",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = SearchFlushOrange,
                                modifier = Modifier.padding(top = 6.dp, bottom = 4.dp)
                            )
                        }
                        items(onlineRadioHits, key = { "radio_${it.stationUuid}" }) { station ->
                            val radioTrack = remember(station) { RadioBrowserClient.toTrack(station) }
                            LiquidGlassContainer(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable { onPlayTracks(listOf(radioTrack), 0) },
                                shape = RoundedCornerShape(18.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.Radio, null, tint = SearchFlushOrange, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = station.name,
                                            color = LiquidColors.TextPrimary,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = listOfNotNull(
                                                "LIVE · ${if (station.isHls) "HLS" else "ICY"}",
                                                station.country.takeIf { it.isNotBlank() },
                                                station.bitrate.takeIf { it > 0 }?.let { "${it}kbps" }
                                            ).joinToString(" · "),
                                            color = SearchFlushOrange,
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1
                                        )
                                    }
                                    Icon(Icons.Rounded.PlayArrow, "Play station", tint = SearchFlushOrange)
                                }
                            }
                        }
                    }

                    if (onlineOpenHits.isNotEmpty()) {
                        item {
                            Text(
                                text = if (selectedScope == SearchScope.AUDIOBOOKS) "OPEN AUDIOBOOKS" else "OPEN MUSIC (CREATIVE COMMONS)",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = SearchTurquoise,
                                modifier = Modifier.padding(top = 6.dp, bottom = 4.dp)
                            )
                        }
                        items(onlineOpenHits, key = { "open_${it.provider}_${it.id}" }) { catTrack ->
                            val trackObj = remember(catTrack) { catTrack.toTrack() }
                            LiquidGlassContainer(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable { onPlayTracks(listOf(trackObj), 0) },
                                shape = RoundedCornerShape(18.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.Public, null, tint = SearchTurquoise, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = catTrack.title,
                                            color = LiquidColors.TextPrimary,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${catTrack.artist} · ${catTrack.provider} · ${catTrack.licenseBadge}",
                                            color = LiquidColors.TextSecondary,
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Icon(Icons.Rounded.PlayArrow, "Stream track", tint = SearchTurquoise)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
