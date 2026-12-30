package com.prathyushin.musicgallery.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.IosShare
import com.prathyushin.musicgallery.ui.components.MusicGalleryIcons
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.prathyushin.musicgallery.data.UiDesignStyle
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.ui.LiquidColors
import com.prathyushin.musicgallery.ui.glassplayer.GlassPlayerCollectionDetailScreen
import com.prathyushin.musicgallery.ui.components.EmptyLibraryState
import com.prathyushin.musicgallery.ui.components.CalmSurfaceCard
import com.prathyushin.musicgallery.ui.components.PlaylistCoverArt
import com.prathyushin.musicgallery.ui.components.TrackArtwork
import com.prathyushin.musicgallery.ui.components.TrackRow

data class CollectionDetail(
    val title: String,
    val subtitle: String,
    val tracks: List<Track>,
    val playlistId: Long? = null,
    val albumId: Long? = null,
    val isArtist: Boolean = false
)

@Composable
fun CollectionDetailScreen(
    detail: CollectionDetail,
    currentTrackId: Long?,
    favorites: Set<Long>,
    accentColor: Color,
    isPinned: Boolean = false,
    onTogglePin: () -> Unit = {},
    onExportM3u8: (() -> Unit)? = null,
    isExcludedFromTaste: Boolean = false,
    onToggleExcludeFromTaste: (() -> Unit)? = null,
    onSmartReorder: (() -> Unit)? = null,
    onBack: () -> Unit,
    onPlayTracks: (List<Track>, Int) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onStartRadio: (Track) -> Unit = {},
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onInspectTrack: (Track) -> Unit = {},
    onChangeTrackArtwork: (Track) -> Unit = {},
    onScrollCollapseChange: (Boolean) -> Unit = {},
    uiDesignStyle: UiDesignStyle = UiDesignStyle.LIQUID_GLASS,
    showNeroBarcodeFooter: Boolean = true,
    modifier: Modifier = Modifier
) {
    if (uiDesignStyle == UiDesignStyle.MUSIC_UI) {
        MusicUiCollectionDetailScreen(
            detail = detail,
            currentTrackId = currentTrackId,
            favorites = favorites,
            accentColor = accentColor,
            isPinned = isPinned,
            showBarcodeFooter = showNeroBarcodeFooter,
            onTogglePin = onTogglePin,
            onExportM3u8 = onExportM3u8,
            isExcludedFromTaste = isExcludedFromTaste,
            onToggleExcludeFromTaste = onToggleExcludeFromTaste,
            onSmartReorder = onSmartReorder,
            onBack = onBack,
            onPlayTracks = onPlayTracks,
            onToggleFavorite = onToggleFavorite,
            onStartRadio = onStartRadio,
            onPlayNext = onPlayNext,
            onAddToQueue = onAddToQueue,
            onAddToPlaylist = onAddToPlaylist,
            onInspectTrack = onInspectTrack,
            onChangeTrackArtwork = onChangeTrackArtwork,
            onScrollCollapseChange = onScrollCollapseChange,
            modifier = modifier
        )
        return
    }
    GlassPlayerCollectionDetailScreen(
        detail = detail,
        currentTrackId = currentTrackId,
        favorites = favorites,
        accentColor = accentColor,
        isPinned = isPinned,
        onTogglePin = onTogglePin,
        onExportM3u8 = onExportM3u8,
        isExcludedFromTaste = isExcludedFromTaste,
        onToggleExcludeFromTaste = onToggleExcludeFromTaste,
        onSmartReorder = onSmartReorder,
        onBack = onBack,
        onPlayTracks = onPlayTracks,
        onToggleFavorite = onToggleFavorite,
        onStartRadio = onStartRadio,
        onPlayNext = onPlayNext,
        onAddToQueue = onAddToQueue,
        onAddToPlaylist = onAddToPlaylist,
        onInspectTrack = onInspectTrack,
        onChangeTrackArtwork = onChangeTrackArtwork,
        onScrollCollapseChange = onScrollCollapseChange,
        modifier = modifier
    )
    return
    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 165.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = LiquidColors.TextPrimary)
                }
                Spacer(Modifier.width(4.dp))
                Text(
                    text = detail.title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = LiquidColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (onSmartReorder != null && detail.tracks.size > 2) {
                    IconButton(onClick = onSmartReorder) {
                        Icon(
                            imageVector = MusicGalleryIcons.SmartQueue,
                            contentDescription = "Smart Reorder by Energy Flow",
                            tint = accentColor
                        )
                    }
                }
                if (onToggleExcludeFromTaste != null) {
                    IconButton(onClick = onToggleExcludeFromTaste) {
                        Icon(
                            imageVector = Icons.Rounded.VisibilityOff,
                            contentDescription = if (isExcludedFromTaste) "Included in Taste Profile" else "Exclude from Taste & Recaps",
                            tint = if (isExcludedFromTaste) accentColor else LiquidColors.TextSecondary
                        )
                    }
                }
                if (onExportM3u8 != null && detail.tracks.isNotEmpty()) {
                    IconButton(onClick = onExportM3u8) {
                        Icon(
                            imageVector = Icons.Rounded.IosShare,
                            contentDescription = "Export Playlist",
                            tint = LiquidColors.TextSecondary
                        )
                    }
                }
                IconButton(onClick = onTogglePin) {
                    Icon(
                        imageVector = Icons.Rounded.PushPin,
                        contentDescription = if (isPinned) "Unpin from Home" else "Pin to Home",
                        tint = if (isPinned) accentColor else LiquidColors.TextSecondary
                    )
                }
            }
        }

        item {
            Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val distinctAlbums = remember(detail.tracks) {
                    detail.tracks.map { if (it.albumId != 0L) it.albumId.toString() else it.album }.distinct().size
                }
                if (detail.playlistId != null || distinctAlbums >= 2) {
                    PlaylistCoverArt(
                        tracks = detail.tracks,
                        size = 196.dp,
                        cornerRadius = 28.dp,
                        titleSeed = detail.title,
                        playlistId = detail.playlistId
                    )
                } else {
                    TrackArtwork(
                        track = detail.tracks.firstOrNull(),
                        size = 196.dp,
                        cornerRadius = 28.dp
                    )
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    text = detail.title,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = LiquidColors.TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "${detail.subtitle} · ${detail.tracks.size} songs",
                    style = MaterialTheme.typography.bodyMedium,
                    color = LiquidColors.TextSecondary
                )
                Spacer(Modifier.height(18.dp))
                if (detail.tracks.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(24.dp))
                                .background(accentColor)
                                .clickable { onPlayTracks(detail.tracks, 0) },
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.PlayArrow, null, tint = LiquidColors.Background, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Play All", color = LiquidColors.Background, fontWeight = FontWeight.Bold)
                        }

                        CalmSurfaceCard(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clickable {
                                    val shuffled = detail.tracks.shuffled()
                                    onPlayTracks(shuffled, 0)
                                },
                            shape = RoundedCornerShape(24.dp)
                        ) {
                            Row(
                                Modifier.fillMaxSize(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Shuffle, null, tint = LiquidColors.TextPrimary, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Shuffle", color = LiquidColors.TextPrimary, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }

        if (detail.tracks.isEmpty()) {
            item {
                EmptyLibraryState("No tracks yet", "Tracks added to this collection will show up here.")
            }
        } else {
            itemsIndexed(detail.tracks, key = { idx, t -> "${t.id}-$idx" }) { index, track ->
                TrackRow(
                    track = track,
                    isPlayingCurrent = track.id == currentTrackId,
                    isFavorite = track.id in favorites,
                    onClick = { onPlayTracks(detail.tracks, index) },
                    onToggleFavorite = { onToggleFavorite(track.id) },
                    onStartRadio = { onStartRadio(track) },
                    onPlayNext = { onPlayNext(track) },
                    onAddToQueue = { onAddToQueue(track) },
                    onAddToPlaylist = { onAddToPlaylist(track) },
                                    onChangeArtwork = { onChangeTrackArtwork(track) },
                                    onInspectTrack = { onInspectTrack(track) }
                )
            }
        }
    }
}
