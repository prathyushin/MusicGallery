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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.prathyushin.musicgallery.ui.LiquidColors
import com.prathyushin.musicgallery.webshield.YtClientTrack
import com.prathyushin.musicgallery.webshield.YtMusicAlbum
import com.prathyushin.musicgallery.webshield.YtMusicArtist
import com.prathyushin.musicgallery.webshield.YtMusicArtistDetail
import com.prathyushin.musicgallery.webshield.YtMusicCollectionDetail
import com.prathyushin.musicgallery.webshield.YtMusicPlaylist
import com.prathyushin.musicgallery.webshield.YtMusicRichCatalogEngine
import com.prathyushin.musicgallery.webshield.YtMusicRichSearchResult

sealed class YtEntityTarget {
    data class Artist(val browseId: String, val name: String, val artworkUrl: String = "") : YtEntityTarget()
    data class Collection(val browseId: String, val title: String, val artworkUrl: String = "", val isAlbum: Boolean = true) : YtEntityTarget()
}

/**
 * Native Liquid Glass discovery shelves mirroring YouTube Music Desktop:
 *  1) Artists (with monthly listeners / subscribers)
 *  2) Full Movie Soundtracks & Albums
 *  3) Playlists
 */
@Composable
fun YtMusicRichDiscoveryShelves(
    richResult: YtMusicRichSearchResult,
    accentColor: Color,
    onOpenArtist: (YtMusicArtist) -> Unit,
    onOpenAlbum: (YtMusicAlbum) -> Unit,
    onOpenPlaylist: (YtMusicPlaylist) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // 1. Artists (prioritized first with monthly listeners / audience)
        if (richResult.artists.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Artists",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = LiquidColors.TextPrimary
                    )
                    Text(
                        text = "${richResult.artists.size} found · Tap for profile",
                        style = MaterialTheme.typography.labelSmall,
                        color = LiquidColors.TextSecondary.copy(alpha = 0.72f)
                    )
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(richResult.artists, key = { "yt_art_${it.browseId}" }) { artist ->
                        YtArtistCircleCard(
                            artist = artist,
                            accentColor = accentColor,
                            onClick = { onOpenArtist(artist) }
                        )
                    }
                }
            }
        }

        // 2. Full Movie Soundtracks & Albums
        if (richResult.albums.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Albums & Movie Soundtracks",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = LiquidColors.TextPrimary
                    )
                    Text(
                        text = "Full tracklists",
                        style = MaterialTheme.typography.labelSmall,
                        color = accentColor
                    )
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(richResult.albums, key = { "yt_alb_${it.browseId}" }) { album ->
                        YtAlbumCard(
                            album = album,
                            accentColor = accentColor,
                            onClick = { onOpenAlbum(album) }
                        )
                    }
                }
            }
        }

        // 3. Playlists
        if (richResult.playlists.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Playlists",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = LiquidColors.TextPrimary
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(richResult.playlists, key = { "yt_pl_${it.browseId}" }) { pl ->
                        YtPlaylistCard(
                            playlist = pl,
                            accentColor = accentColor,
                            onClick = { onOpenPlaylist(pl) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun YtArtistCircleCard(
    artist: YtMusicArtist,
    accentColor: Color,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(112.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.045f))
            .border(0.75.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(76.dp)
                .clip(CircleShape)
                .background(accentColor.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center
        ) {
            if (artist.artworkUrl.isNotBlank()) {
                AsyncImage(
                    model = artist.artworkUrl,
                    contentDescription = artist.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(Icons.Rounded.Person, contentDescription = null, tint = accentColor, modifier = Modifier.size(34.dp))
            }
        }
        Text(
            text = artist.name,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = LiquidColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        if (artist.monthlyListeners.isNotBlank()) {
            Text(
                text = artist.monthlyListeners,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        } else {
            Text(
                text = "Artist",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = LiquidColors.TextSecondary.copy(alpha = 0.72f),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun YtAlbumCard(
    album: YtMusicAlbum,
    accentColor: Color,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(148.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.045f))
            .border(0.75.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(9.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(130.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color.White.copy(alpha = 0.07f)),
            contentAlignment = Alignment.Center
        ) {
            if (album.artworkUrl.isNotBlank()) {
                AsyncImage(
                    model = album.artworkUrl,
                    contentDescription = album.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(Icons.Rounded.Album, contentDescription = null, tint = accentColor, modifier = Modifier.size(40.dp))
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.68f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = album.year.ifBlank { album.typeLabel },
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                    color = Color.White
                )
            }
        }
        Text(
            text = album.title,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
            color = LiquidColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = album.artist.ifBlank { album.typeLabel },
            style = MaterialTheme.typography.labelSmall,
            color = LiquidColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun YtPlaylistCard(
    playlist: YtMusicPlaylist,
    accentColor: Color,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(142.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.045f))
            .border(0.75.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(9.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(122.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color.White.copy(alpha = 0.07f)),
            contentAlignment = Alignment.Center
        ) {
            if (playlist.artworkUrl.isNotBlank()) {
                AsyncImage(
                    model = playlist.artworkUrl,
                    contentDescription = playlist.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(Icons.Rounded.QueueMusic, contentDescription = null, tint = accentColor, modifier = Modifier.size(36.dp))
            }
        }
        Text(
            text = playlist.title,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
            color = LiquidColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = playlist.subtitle.ifBlank { "Playlist" },
            style = MaterialTheme.typography.labelSmall,
            color = LiquidColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Full-screen Liquid Glass modal browser for YouTube Music Artist Profiles,
 * Full Movie Soundtracks / Albums, and Playlists with navigation backstack
 * (e.g. Search -> Artist -> Movie Album -> Related Artist).
 */
@Composable
fun YtMusicEntityBrowserModal(
    initialTarget: YtEntityTarget,
    accentColor: Color,
    onPlayTrackWithQueue: (List<YtClientTrack>, Int) -> Unit,
    onDismiss: () -> Unit
) {
    val backStack = remember(initialTarget) { mutableStateListOf(initialTarget) }
    val currentTarget = backStack.lastOrNull() ?: initialTarget

    var loading by remember(currentTarget) { mutableStateOf(true) }
    var artistDetail by remember(currentTarget) { mutableStateOf<YtMusicArtistDetail?>(null) }
    var collectionDetail by remember(currentTarget) { mutableStateOf<YtMusicCollectionDetail?>(null) }

    LaunchedEffect(currentTarget) {
        loading = true
        artistDetail = null
        collectionDetail = null
        when (currentTarget) {
            is YtEntityTarget.Artist -> {
                artistDetail = YtMusicRichCatalogEngine.fetchArtistDetail(currentTarget.browseId)
            }
            is YtEntityTarget.Collection -> {
                collectionDetail = YtMusicRichCatalogEngine.fetchCollectionDetail(currentTarget.browseId)
            }
        }
        loading = false
    }

    Dialog(
        onDismissRequest = {
            if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) else onDismiss()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color(0xFF0A0D14)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Top bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = {
                        if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) else onDismiss()
                    }) {
                        Icon(
                            imageVector = if (backStack.size > 1) Icons.AutoMirrored.Rounded.ArrowBack else Icons.Rounded.Close,
                            contentDescription = "Back",
                            tint = Color.White
                        )
                    }
                    Text(
                        text = when (currentTarget) {
                            is YtEntityTarget.Artist -> artistDetail?.name ?: currentTarget.name
                            is YtEntityTarget.Collection -> collectionDetail?.title ?: currentTarget.title
                        },
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }

                when {
                    loading -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                CircularProgressIndicator(color = accentColor, strokeWidth = 2.5.dp)
                                Text(
                                    text = "Loading from YouTube Music…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LiquidColors.TextSecondary
                                )
                            }
                        }
                    }

                    currentTarget is YtEntityTarget.Artist && artistDetail != null -> {
                        val detail = artistDetail!!
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 36.dp),
                            verticalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
                            // Artist Hero Header
                            item {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(22.dp))
                                        .background(
                                            Brush.verticalGradient(
                                                listOf(accentColor.copy(alpha = 0.24f), Color.White.copy(alpha = 0.04f))
                                            )
                                        )
                                        .border(0.75.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(22.dp))
                                        .padding(18.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(116.dp)
                                            .clip(CircleShape)
                                            .background(accentColor.copy(alpha = 0.22f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        val art = detail.artworkUrl.ifBlank { currentTarget.artworkUrl }
                                        if (art.isNotBlank()) {
                                            AsyncImage(
                                                model = art,
                                                contentDescription = detail.name,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        } else {
                                            Icon(Icons.Rounded.Person, contentDescription = null, tint = accentColor, modifier = Modifier.size(50.dp))
                                        }
                                    }
                                    Text(
                                        text = detail.name,
                                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                                        color = Color.White,
                                        textAlign = TextAlign.Center
                                    )
                                    val statsLine = listOf(detail.monthlyListeners, detail.subscribers)
                                        .filter { it.isNotBlank() }
                                        .distinct()
                                        .joinToString(" · ")
                                    if (statsLine.isNotBlank()) {
                                        Text(
                                            text = statsLine,
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = accentColor,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                    if (detail.description.isNotBlank()) {
                                        Text(
                                            text = detail.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = LiquidColors.TextSecondary,
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                    if (detail.topSongs.isNotEmpty()) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            ActionPillButton(
                                                label = "Play Top Songs",
                                                icon = Icons.Rounded.PlayArrow,
                                                background = accentColor,
                                                contentColor = Color(0xFF0A0D14),
                                                onClick = { onPlayTrackWithQueue(detail.topSongs, 0) }
                                            )
                                            ActionPillButton(
                                                label = "Shuffle",
                                                icon = Icons.Rounded.Shuffle,
                                                background = Color.White.copy(alpha = 0.10f),
                                                contentColor = Color.White,
                                                onClick = { onPlayTrackWithQueue(detail.topSongs.shuffled(), 0) }
                                            )
                                        }
                                    }
                                }
                            }

                            // Top Songs
                            if (detail.topSongs.isNotEmpty()) {
                                item {
                                    Text(
                                        text = "Top Songs",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = Color.White
                                    )
                                }
                                itemsIndexed(detail.topSongs, key = { idx, t -> "top_${idx}_${t.videoId}" }) { idx, track ->
                                    YtEntityTrackRow(
                                        index = idx + 1,
                                        track = track,
                                        accentColor = accentColor,
                                        onClick = { onPlayTrackWithQueue(detail.topSongs, idx) }
                                    )
                                }
                            }

                            // Albums & Movie Soundtracks
                            if (detail.albums.isNotEmpty()) {
                                item {
                                    Text(
                                        text = "Albums & Soundtracks",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = Color.White
                                    )
                                }
                                item {
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        items(detail.albums, key = { "art_alb_${it.browseId}" }) { alb ->
                                            YtAlbumCard(
                                                album = alb,
                                                accentColor = accentColor,
                                                onClick = {
                                                    backStack.add(
                                                        YtEntityTarget.Collection(alb.browseId, alb.title, alb.artworkUrl, isAlbum = true)
                                                    )
                                                }
                                            )
                                        }
                                    }
                                }
                            }

                            // Singles & EPs
                            if (detail.singles.isNotEmpty()) {
                                item {
                                    Text(
                                        text = "Singles & EPs",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = Color.White
                                    )
                                }
                                item {
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        items(detail.singles, key = { "art_sng_${it.browseId}" }) { sng ->
                                            YtAlbumCard(
                                                album = sng,
                                                accentColor = accentColor,
                                                onClick = {
                                                    backStack.add(
                                                        YtEntityTarget.Collection(sng.browseId, sng.title, sng.artworkUrl, isAlbum = true)
                                                    )
                                                }
                                            )
                                        }
                                    }
                                }
                            }

                            // Fans Might Also Like
                            if (detail.relatedArtists.isNotEmpty()) {
                                item {
                                    Text(
                                        text = "Fans Might Also Like",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = Color.White
                                    )
                                }
                                item {
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        items(detail.relatedArtists, key = { "rel_art_${it.browseId}" }) { rel ->
                                            YtArtistCircleCard(
                                                artist = rel,
                                                accentColor = accentColor,
                                                onClick = {
                                                    backStack.add(
                                                        YtEntityTarget.Artist(rel.browseId, rel.name, rel.artworkUrl)
                                                    )
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    currentTarget is YtEntityTarget.Collection && collectionDetail != null -> {
                        val detail = collectionDetail!!
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 36.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            item {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(22.dp))
                                        .background(
                                            Brush.verticalGradient(
                                                listOf(accentColor.copy(alpha = 0.22f), Color.White.copy(alpha = 0.04f))
                                            )
                                        )
                                        .border(0.75.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(22.dp))
                                        .padding(18.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    val art = detail.artworkUrl.ifBlank { currentTarget.artworkUrl }
                                    Box(
                                        modifier = Modifier
                                            .size(164.dp)
                                            .clip(RoundedCornerShape(18.dp))
                                            .background(Color.White.copy(alpha = 0.08f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (art.isNotBlank()) {
                                            AsyncImage(
                                                model = art,
                                                contentDescription = detail.title,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        } else {
                                            Icon(Icons.Rounded.Album, contentDescription = null, tint = accentColor, modifier = Modifier.size(56.dp))
                                        }
                                    }
                                    Text(
                                        text = detail.title,
                                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                                        color = Color.White,
                                        textAlign = TextAlign.Center
                                    )
                                    val meta = buildList {
                                        if (detail.subtitle.isNotBlank()) add(detail.subtitle)
                                        add("${detail.tracks.size} songs")
                                    }.joinToString(" · ")
                                    Text(
                                        text = meta,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = LiquidColors.TextSecondary,
                                        textAlign = TextAlign.Center
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        ActionPillButton(
                                            label = if (detail.isAlbum) "Play Full Album" else "Play All",
                                            icon = Icons.Rounded.PlayArrow,
                                            background = accentColor,
                                            contentColor = Color(0xFF0A0D14),
                                            onClick = { onPlayTrackWithQueue(detail.tracks, 0) }
                                        )
                                        ActionPillButton(
                                            label = "Shuffle",
                                            icon = Icons.Rounded.Shuffle,
                                            background = Color.White.copy(alpha = 0.10f),
                                            contentColor = Color.White,
                                            onClick = { onPlayTrackWithQueue(detail.tracks.shuffled(), 0) }
                                        )
                                    }
                                }
                            }

                            itemsIndexed(detail.tracks, key = { idx, t -> "col_${idx}_${t.videoId}" }) { idx, track ->
                                YtEntityTrackRow(
                                    index = idx + 1,
                                    track = track,
                                    accentColor = accentColor,
                                    onClick = { onPlayTrackWithQueue(detail.tracks, idx) }
                                )
                            }
                        }
                    }

                    else -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = "Could not load details right now. Try again.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = LiquidColors.TextSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionPillButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    background: Color,
    contentColor: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(24.dp))
            .background(background)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(18.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = contentColor
        )
    }
}

@Composable
private fun YtEntityTrackRow(
    index: Int,
    track: YtClientTrack,
    accentColor: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.04f))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "$index",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = LiquidColors.TextSecondary.copy(alpha = 0.72f),
            modifier = Modifier.width(22.dp),
            textAlign = TextAlign.Center
        )
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color.White.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center
        ) {
            if (track.artworkUrl.isNotBlank()) {
                AsyncImage(
                    model = track.artworkUrl,
                    contentDescription = track.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = accentColor)
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = track.artist,
                style = MaterialTheme.typography.bodySmall,
                color = LiquidColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (track.durationText.isNotBlank()) {
            Text(
                text = track.durationText,
                style = MaterialTheme.typography.labelSmall,
                color = LiquidColors.TextSecondary.copy(alpha = 0.72f)
            )
        }
    }
}
