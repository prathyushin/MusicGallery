package com.prathyushin.musicgallery.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prathyushin.musicgallery.model.AlbumGroup
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.ui.LiquidColors
import com.prathyushin.musicgallery.ui.components.TrackArtwork
import com.prathyushin.musicgallery.ui.components.formatDuration

/**
 * Music User Interface — Content-first Home layout.
 * Follows strict two-layer separation: solid readable content with generous spacing,
 * clean typography hierarchy, concentric radii, and a single disciplined accent color.
 * Liquid Glass is reserved exclusively for floating navigation and playback controls.
 */
@Composable
fun MusicUiHomeScreen(
    tracks: List<Track>,
    albums: List<AlbumGroup>,
    recentlyPlayed: List<Track>,
    recentlyAdded: List<Track>,
    currentTrackId: Long?,
    accentColor: Color,
    userName: String,
    greeting: String,
    onPlayTracks: (List<Track>, Int) -> Unit,
    onShuffleAll: () -> Unit,
    onOpenAlbum: (AlbumGroup) -> Unit,
    modifier: Modifier = Modifier
) {
    val onAccent = LiquidColors.contentOnAccent(accentColor)
    val labelAccent = LiquidColors.readableAccent(accentColor)
    val dividerColor = if (LiquidColors.isLightMode) Color(0x140F172A) else Color(0x14FFFFFF)

    val topPicks = remember(recentlyPlayed, recentlyAdded, tracks) {
        (recentlyPlayed + recentlyAdded + tracks).distinctBy { it.id }.take(10)
    }
    val recentRows = remember(recentlyAdded, tracks) {
        (recentlyAdded + tracks).distinctBy { it.id }.take(12)
    }
    val featuredAlbums = remember(albums) { albums.take(10) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        contentPadding = PaddingValues(top = 14.dp, bottom = 172.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        // Editorial Header — large bold title, tight tracking, single primary CTA
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Listen Now",
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.9).sp
                        ),
                        color = LiquidColors.TextPrimary
                    )
                    if (userName.isNotBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = greeting,
                            style = MaterialTheme.typography.bodyMedium,
                            color = LiquidColors.TextSecondary
                        )
                    }
                }
                if (tracks.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .height(44.dp)
                            .clip(CircleShape)
                            .background(accentColor)
                            .clickable(onClick = onShuffleAll)
                            .padding(horizontal = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shuffle,
                            contentDescription = "Shuffle",
                            tint = onAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Play",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = onAccent
                        )
                    }
                }
            }
        }

        if (tracks.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 64.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Your Library Is Empty",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = LiquidColors.TextPrimary
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Add audio files on your device or explore Open Music in Browse.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = LiquidColors.TextSecondary
                    )
                }
            }
            return@LazyColumn
        }

        // Top Picks — clean edge-to-edge artwork cards, zero overlapping chrome
        if (topPicks.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Top Picks",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.4).sp
                        ),
                        color = LiquidColors.TextPrimary
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        itemsIndexed(topPicks, key = { _, t -> "mui_pick_${t.id}" }) { index, track ->
                            val isCurrent = track.id == currentTrackId
                            Column(
                                modifier = Modifier
                                    .width(156.dp)
                                    .clickable { onPlayTracks(topPicks, index) }
                            ) {
                                TrackArtwork(
                                    track = track,
                                    size = 156.dp,
                                    cornerRadius = 16.dp
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = if (isCurrent) labelAccent else LiquidColors.TextPrimary,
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
                        }
                    }
                }
            }
        }

        // Albums Rail — clean square artwork, concentric radii
        if (featuredAlbums.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Albums",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.4).sp
                        ),
                        color = LiquidColors.TextPrimary
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        items(featuredAlbums, key = { "mui_alb_${it.id}" }) { album ->
                            val leadTrack = album.tracks.firstOrNull()
                            Column(
                                modifier = Modifier
                                    .width(140.dp)
                                    .clickable { onOpenAlbum(album) }
                            ) {
                                if (leadTrack != null) {
                                    TrackArtwork(
                                        track = leadTrack,
                                        size = 140.dp,
                                        cornerRadius = 14.dp
                                    )
                                }
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = album.name,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = LiquidColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = album.artist,
                                    style = MaterialTheme.typography.bodySmall,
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

        // Recently Added — solid quiet rows separated by hairline dividers (no glass on content cells)
        if (recentRows.isNotEmpty()) {
            item {
                Text(
                    text = "Recently Added",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.4).sp
                    ),
                    color = LiquidColors.TextPrimary
                )
            }
            itemsIndexed(recentRows, key = { _, t -> "mui_row_${t.id}" }) { index, track ->
                val isCurrent = track.id == currentTrackId
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp)
                            .clickable { onPlayTracks(recentRows, index) },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TrackArtwork(
                            track = track,
                            size = 48.dp,
                            cornerRadius = 10.dp
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.title,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium
                                ),
                                color = if (isCurrent) labelAccent else LiquidColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${track.artist} · ${formatDuration(track.durationMs)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = LiquidColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (isCurrent) {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = "Now playing",
                                tint = labelAccent,
                                modifier = Modifier.size(20.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Play",
                                tint = LiquidColors.TextSecondary.copy(alpha = 0.55f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    if (index < recentRows.lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 62.dp),
                            thickness = 0.5.dp,
                            color = dividerColor
                        )
                    }
                }
            }
        }
    }
}
