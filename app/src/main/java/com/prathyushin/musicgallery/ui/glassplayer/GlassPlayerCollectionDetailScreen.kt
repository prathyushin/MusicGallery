package com.prathyushin.musicgallery.ui.glassplayer

import android.graphics.Bitmap
import android.widget.Toast
import com.prathyushin.musicgallery.data.CoverArtFetcher
import com.prathyushin.musicgallery.ui.components.QuickArtworkPickerDialog
import com.prathyushin.musicgallery.ui.components.QuickArtworkTarget
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.rounded.History
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.prathyushin.musicgallery.data.MusicGalleryDatabase
import com.prathyushin.musicgallery.ui.components.TrackBadgeRow
import com.prathyushin.musicgallery.ui.components.TrackContextActionSheet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import com.prathyushin.musicgallery.ui.components.MusicGalleryIcons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Star
import com.prathyushin.musicgallery.ui.components.TrackArtwork
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.ui.components.ArtworkPalette
import com.prathyushin.musicgallery.ui.components.ArtworkRepository
import com.prathyushin.musicgallery.ui.components.EmptyLibraryState
import com.prathyushin.musicgallery.ui.motion.tactilePress
import com.prathyushin.musicgallery.ui.screens.CollectionDetail
import com.prathyushin.musicgallery.ui.typography.LocalMusicGalleryType

/**
 * Computes an atmospheric album surface field and legible foreground colors
 * derived from the album artwork palette.
 */
data class AlbumImmersionPalette(
    val canvasColor: Color,
    val playPillColor: Color,
    val playPillTextColor: Color,
    val primaryText: Color,
    val secondaryText: Color,
    val glassFill: Color,
    val glassBorder: Color,
    val dividerColor: Color
)

fun deriveAlbumImmersionPalette(palette: ArtworkPalette, fallbackAccent: Color): AlbumImmersionPalette {
    // Rich, deep atmospheric color field melted from the artwork's secondary & primary swatches
    val base = lerp(palette.secondaryGlow, palette.primaryGlow, 0.28f)
    val canvas = lerp(base, Color(0xFF0A0A0D), 0.42f)
    val isBrightSurface = canvas.luminance() > 0.42f

    val playPill = lerp(palette.accent, if (isBrightSurface) Color(0xFF2B3530) else Color.White, 0.24f)
        .copy(alpha = 0.86f)
    val playPillText = if (playPill.luminance() > 0.48f) Color(0xFF101216) else Color.White

    return AlbumImmersionPalette(
        canvasColor = canvas,
        playPillColor = playPill,
        playPillTextColor = playPillText,
        primaryText = if (isBrightSurface) Color(0xFF101216) else Color.White,
        secondaryText = if (isBrightSurface) Color(0xB3101216) else Color(0xB3FFFFFF),
        glassFill = if (isBrightSurface) Color(0x1F000000) else Color(0x24FFFFFF),
        glassBorder = if (isBrightSurface) Color(0x28000000) else Color(0x30FFFFFF),
        dividerColor = if (isBrightSurface) Color(0x18000000) else Color(0x1EFFFFFF)
    )
}

fun formatCollectionMetaLine(tracks: List<Track>, kindLabel: String = "ALBUM"): String {
    val count = tracks.size
    val songWord = if (count == 1) "SONG" else "SONGS"
    val totalMin = (tracks.sumOf { it.durationMs.coerceAtLeast(0L) } / 60_000L).coerceAtLeast(1L)
    val durationText = if (totalMin >= 60L) {
        val hrs = totalMin / 60L
        val rem = totalMin % 60L
        if (rem == 0L) "$hrs HR" else "$hrs HR $rem MIN"
    } else {
        "$totalMin MIN"
    }
    return "$kindLabel · $count $songWord · $durationText"
}

/**
 * Full-bleed Album & Playlist Immersion Detail Screen.
 * Edge-to-edge album artwork dissolves seamlessly into an artwork-extracted color field
 * carrying all the way behind the tracklist, with centered editorial title lockup,
 * wide Play pill + 4 circular glass actions, tracked metadata line, animated live
 * equalizer bars on the playing track, and scroll-collapse signaling.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GlassPlayerCollectionDetailScreen(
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
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val typeTokens = LocalMusicGalleryType.current
    val listState = rememberLazyListState()
    val coverTrack = detail.tracks.firstOrNull()
    val coverVersion by ArtworkRepository.coverUpdateVersion.collectAsState()
    val haptic = LocalHapticFeedback.current
    val isArtistPage = remember(detail.isArtist, detail.playlistId, detail.albumId, detail.subtitle) {
        detail.isArtist || (detail.playlistId == null && detail.albumId == null && detail.subtitle.contains("album", ignoreCase = true))
    }
    var artistStats by remember(detail.title, isArtistPage) {
        mutableStateOf<MusicGalleryDatabase.ArtistListeningStats?>(null)
    }
    LaunchedEffect(detail.title, isArtistPage) {
        if (isArtistPage) {
            artistStats = withContext(Dispatchers.IO) {
                runCatching { MusicGalleryDatabase(context.applicationContext).getArtistListeningStats(detail.title) }.getOrNull()
            }
        }
    }

    var coverBitmap by remember(detail.playlistId, coverTrack?.albumId, coverTrack?.id, coverVersion) {
        mutableStateOf<Bitmap?>(null)
    }
    var extractedPalette by remember(detail.playlistId, coverTrack?.albumId, coverTrack?.id, coverVersion) {
        mutableStateOf(
            ArtworkPalette(
                primaryGlow = accentColor,
                secondaryGlow = lerp(accentColor, Color(0xFF14161A), 0.65f),
                accent = accentColor
            )
        )
    }

    LaunchedEffect(detail.playlistId, coverTrack?.id, coverTrack?.albumId, coverVersion) {
        val playlistId = detail.playlistId
        val customPlaylistCover = if (playlistId != null) {
            ArtworkRepository.loadPlaylistCoverBitmap(context, playlistId)
        } else {
            null
        }
        if (customPlaylistCover != null) {
            coverBitmap = customPlaylistCover
            extractedPalette = ArtworkRepository.extractPlaylistPalette(playlistId!!, customPlaylistCover)
        } else if (coverTrack != null) {
            coverBitmap = ArtworkRepository.loadBitmap(context, coverTrack, 1024)
            extractedPalette = ArtworkRepository.extractPalette(context, coverTrack)
        } else {
            coverBitmap = null
        }
    }

    val rawTheme = remember(extractedPalette, accentColor) {
        deriveAlbumImmersionPalette(extractedPalette, accentColor)
    }
    val canvasColor by animateColorAsState(rawTheme.canvasColor, tween(450), label = "albumCanvas")
    val playPillColor by animateColorAsState(rawTheme.playPillColor, tween(450), label = "albumPlayPill")

    val shouldCollapseChrome by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 220
        }
    }
    LaunchedEffect(shouldCollapseChrome) {
        onScrollCollapseChange(shouldCollapseChrome)
    }

    var showHeaderMenu by remember { mutableStateOf(false) }
    val offlineTracks = remember(detail.tracks) {
        detail.tracks.filter { com.prathyushin.musicgallery.playback.OfflineQueueGuard.isTrackPlayableOffline(it) }
    }
    val hasMixedOnlineAndOffline = offlineTracks.isNotEmpty() && offlineTracks.size < detail.tracks.size
    var offlineOnlyFilter by remember(detail.title, detail.playlistId) { mutableStateOf(false) }
    val displayedTracks = remember(detail.tracks, offlineTracks, offlineOnlyFilter, hasMixedOnlineAndOffline) {
        if (offlineOnlyFilter && hasMixedOnlineAndOffline) offlineTracks else detail.tracks
    }
    val editablePlaylistId = detail.playlistId?.takeIf { it != 0L }
    val editableAlbumId = detail.albumId?.takeIf { it != 0L }
    val canEditArtwork = editablePlaylistId != null || editableAlbumId != null
    val hasCustomArtwork = remember(editablePlaylistId, editableAlbumId, coverVersion) {
        when {
            editablePlaylistId != null -> CoverArtFetcher.hasCustomPlaylistCover(context, editablePlaylistId)
            editableAlbumId != null -> CoverArtFetcher.hasCustomAlbumCover(context, editableAlbumId)
            else -> false
        }
    }
    var showArtworkDialog by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(canvasColor)
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 176.dp)
        ) {
            // 1. Full-Bleed Edge-to-Edge Artwork + Seamless Color-Field Melt + Editorial Lockup
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(485.dp)
                ) {
                    // Full-bleed edge-to-edge cover image extending seamlessly behind the status bar
                    if (coverBitmap != null) {
                        Image(
                            bitmap = coverBitmap!!.asImageBitmap(),
                            contentDescription = detail.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(424.dp)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(424.dp)
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            lerp(canvasColor, accentColor, 0.35f),
                                            canvasColor
                                        )
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = rawTheme.primaryText.copy(alpha = 0.25f),
                                modifier = Modifier.size(88.dp)
                            )
                        }
                    }

                    // Smooth top readability gradient merging status bar icons & floating glass buttons into the artwork
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(144.dp)
                            .background(
                                Brush.verticalGradient(
                                    colorStops = arrayOf(
                                        0.0f to Color.Black.copy(alpha = 0.50f),
                                        0.48f to Color.Black.copy(alpha = 0.20f),
                                        1.0f to Color.Transparent
                                    )
                                )
                            )
                    )

                    // Seamless artwork-to-color-field melt gradient
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colorStops = arrayOf(
                                        0.0f to Color.Transparent,
                                        0.38f to Color.Transparent,
                                        0.64f to canvasColor.copy(alpha = 0.72f),
                                        0.82f to canvasColor.copy(alpha = 0.96f),
                                        1.0f to canvasColor
                                    )
                                )
                            )
                    )

                    // Centered Editorial Title, Artist, 5-Control Action Strip & Metadata Line
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = detail.title,
                            style = typeTokens.displayHero.copy(
                                fontSize = 28.sp,
                                fontWeight = FontWeight.Bold,
                                lineHeight = 33.sp,
                                letterSpacing = (-0.4).sp
                            ),
                            color = rawTheme.primaryText,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (detail.subtitle.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = detail.subtitle.uppercase(),
                                style = typeTokens.audioSpecLabel.copy(
                                    fontSize = 11.5.sp,
                                    letterSpacing = 0.2.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = rawTheme.secondaryText,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Spacer(Modifier.height(16.dp))

                        // Iconic Centered 3-Control Hero Row: [Shuffle Glass Orb] [Crisp White Play Circle] [Pin/Star Glass Orb]
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ImmersionCircleAction(
                                icon = Icons.Rounded.Shuffle,
                                contentDescription = "Shuffle collection",
                                fill = Color.White.copy(alpha = 0.14f),
                                border = Color.White.copy(alpha = 0.30f),
                                tint = rawTheme.primaryText,
                                onClick = {
                                    if (detail.tracks.isNotEmpty()) onPlayTracks(detail.tracks.shuffled(), 0)
                                }
                            )

                            Box(
                                modifier = Modifier
                                    .size(62.dp)
                                    .shadow(
                                        elevation = 14.dp,
                                        shape = CircleShape,
                                        ambientColor = Color.Black.copy(alpha = 0.45f),
                                        spotColor = Color.Black.copy(alpha = 0.45f)
                                    )
                                    .clip(CircleShape)
                                    .background(Color.White)
                                    .tactilePress(pressedScale = 0.92f) {
                                        if (detail.tracks.isNotEmpty()) onPlayTracks(detail.tracks, 0)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = "Play all",
                                    tint = Color(0xFF101216),
                                    modifier = Modifier.size(34.dp)
                                )
                            }

                            ImmersionCircleAction(
                                icon = if (isPinned) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                contentDescription = if (isPinned) "Unpin collection" else "Pin collection",
                                fill = if (isPinned) Color.White.copy(alpha = 0.26f) else Color.White.copy(alpha = 0.14f),
                                border = if (isPinned) Color.White.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.30f),
                                tint = rawTheme.primaryText,
                                onClick = onTogglePin
                            )
                        }

                        Spacer(Modifier.height(14.dp))

                        // Tracked Metadata Line
                        Text(
                            text = formatCollectionMetaLine(detail.tracks, kindLabel = if (detail.playlistId != null) "PLAYLIST" else "ALBUM"),
                            style = typeTokens.audioSpecLabel.copy(
                                fontSize = 10.5.sp,
                                letterSpacing = 0.2.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            color = rawTheme.secondaryText.copy(alpha = 0.72f),
                            textAlign = TextAlign.Center
                        )

                        Spacer(Modifier.height(12.dp))
                        HorizontalDivider(thickness = 0.5.dp, color = rawTheme.dividerColor)
                    }
                }
            }

            // 1.4. Artist Listening History Card
            val stats = artistStats
            if (isArtistPage && stats != null) {
                item(key = "artist_listening_history") {
                    val cardShape = RoundedCornerShape(22.dp)
                    val totalMins = (stats.totalListenedMs / 60_000L).coerceAtLeast(0L)
                    val timeLabel = when {
                        totalMins >= 60L -> "${totalMins / 60L}h ${totalMins % 60L}m"
                        totalMins > 0L -> "${totalMins}m"
                        else -> "0m"
                    }
                    val lastPlayedLabel = stats.lastPlayedAtMs?.let { ts ->
                        val diffDays = ((System.currentTimeMillis() - ts).coerceAtLeast(0L) / 86_400_000L)
                        when {
                            diffDays == 0L -> "Played today"
                            diffDays == 1L -> "Played yesterday"
                            diffDays < 30L -> "Played ${diffDays}d ago"
                            else -> "Played ${diffDays / 30L}mo ago"
                        }
                    } ?: "Not played yet"
                    val topTrack = remember(stats, detail.tracks) {
                        val topId = stats.playCountByTrackId.maxByOrNull { it.value }?.key
                        detail.tracks.firstOrNull { it.id == topId }
                    }
                    val topTrackPlays = topTrack?.let { stats.playCountByTrackId[it.id] ?: 0 } ?: 0

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .padding(top = 14.dp, bottom = 4.dp)
                            .clip(cardShape)
                            .background(Color.White.copy(alpha = 0.09f))
                            .border(0.75.dp, Color.White.copy(alpha = 0.22f), cardShape)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.History,
                                    contentDescription = null,
                                    tint = rawTheme.primaryText,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Your Listening History",
                                    style = typeTokens.audioSpecLabel.copy(
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = rawTheme.primaryText
                                )
                            }
                            Text(
                                text = lastPlayedLabel,
                                style = typeTokens.audioSpecLabel.copy(fontSize = 11.sp),
                                color = rawTheme.secondaryText
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color.White.copy(alpha = 0.07f))
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = "${stats.totalPlays}",
                                    style = typeTokens.trackTitleRow.copy(fontSize = 18.sp, fontWeight = FontWeight.ExtraBold),
                                    color = rawTheme.primaryText
                                )
                                Text(
                                    text = if (stats.totalPlays == 1) "Total play" else "Total plays",
                                    style = typeTokens.audioSpecLabel.copy(fontSize = 11.sp),
                                    color = rawTheme.secondaryText
                                )
                            }
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color.White.copy(alpha = 0.07f))
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = timeLabel,
                                    style = typeTokens.trackTitleRow.copy(fontSize = 18.sp, fontWeight = FontWeight.ExtraBold),
                                    color = rawTheme.primaryText
                                )
                                Text(
                                    text = "Time listened",
                                    style = typeTokens.audioSpecLabel.copy(fontSize = 11.sp),
                                    color = rawTheme.secondaryText
                                )
                            }
                        }
                        if (topTrack != null && topTrackPlays > 0) {
                            Text(
                                text = "Most played: ${topTrack.title} ($topTrackPlays ${if (topTrackPlays == 1) "play" else "plays"})",
                                style = typeTokens.albumMeta.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
                                color = rawTheme.secondaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // 1.5. Frosted Translucent Glass Featured Top Track Card
            val featuredTrack = detail.tracks.firstOrNull()
            if (featuredTrack != null) {
                item(key = "featured_top_track") {
                    val cardShape = RoundedCornerShape(22.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 14.dp)
                            .clip(cardShape)
                            .background(Color.White.copy(alpha = 0.10f))
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        Color.White.copy(alpha = 0.14f),
                                        Color.White.copy(alpha = 0.03f),
                                        Color.White.copy(alpha = 0.08f)
                                    )
                                )
                            )
                            .border(
                                width = 1.dp,
                                brush = Brush.linearGradient(
                                    listOf(
                                        Color.White.copy(alpha = 0.36f),
                                        Color.White.copy(alpha = 0.08f),
                                        Color.White.copy(alpha = 0.22f)
                                    )
                                ),
                                shape = cardShape
                            )
                            .tactilePress(pressedScale = 0.98f) { onPlayTracks(detail.tracks, 0) }
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        TrackArtwork(
                            track = featuredTrack,
                            size = 58.dp,
                            cornerRadius = 14.dp
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "Top Song",
                                style = typeTokens.audioSpecLabel.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                color = rawTheme.secondaryText.copy(alpha = 0.80f),
                                maxLines = 1
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = featuredTrack.title,
                                style = typeTokens.trackTitleRow.copy(
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = rawTheme.primaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = featuredTrack.artist,
                                style = typeTokens.albumMeta.copy(fontSize = 13.sp),
                                color = rawTheme.secondaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // 2. Quiet Hairline Tracklist Over the Seamless Color Field
            if (hasMixedOnlineAndOffline) {
                item(key = "collection_offline_filter") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (offlineOnlyFilter) rawTheme.playPillColor.copy(alpha = 0.24f)
                                    else rawTheme.primaryText.copy(alpha = 0.08f)
                                )
                                .border(
                                    width = 0.8.dp,
                                    color = if (offlineOnlyFilter) rawTheme.playPillColor.copy(alpha = 0.65f)
                                    else rawTheme.primaryText.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .clickable { offlineOnlyFilter = !offlineOnlyFilter }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = if (offlineOnlyFilter) {
                                    "Offline Ready (${offlineTracks.size}) · Tap for All"
                                } else {
                                    "Offline Ready (${offlineTracks.size}/${detail.tracks.size})"
                                },
                                style = typeTokens.audioSpecLabel.copy(
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = if (offlineOnlyFilter) rawTheme.primaryText else rawTheme.secondaryText
                            )
                        }
                    }
                }
            }
            if (displayedTracks.isEmpty()) {
                item {
                    Box(modifier = Modifier.padding(20.dp)) {
                        EmptyLibraryState(
                            title = "No songs in this collection",
                            subtitle = "Add tracks or scan local audio folders to populate this view."
                        )
                    }
                }
            } else {
                itemsIndexed(displayedTracks, key = { idx, t -> "${t.id}_$idx" }) { index, track ->
                    val isPlayingTrack = track.id == currentTrackId
                    val isFav = track.id in favorites
                    var showTrackMenu by remember(track.id) { mutableStateOf(false) }

                    Column(modifier = Modifier.fillMaxWidth()) {
                        val trackPlays = artistStats?.playCountByTrackId?.get(track.id) ?: 0
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .combinedClickable(
                                    onClick = { onPlayTracks(displayedTracks, index) },
                                    onLongClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        showTrackMenu = true
                                    }
                                )
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Track index OR live animated equalizer bars
                            Box(
                                modifier = Modifier.width(28.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                if (isPlayingTrack) {
                                    LiveEqualizerBars(color = rawTheme.primaryText)
                                } else {
                                    Text(
                                        text = "${index + 1}",
                                        style = typeTokens.timerCompact.copy(
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium
                                        ),
                                        color = rawTheme.secondaryText.copy(alpha = 0.72f)
                                    )
                                }
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = track.title,
                                    style = typeTokens.trackTitleRow.copy(
                                        fontSize = 15.sp,
                                        fontWeight = if (isPlayingTrack) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = rawTheme.primaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val subText = buildString {
                                    if (track.artist.isNotBlank() && !track.artist.equals(detail.subtitle, ignoreCase = true)) {
                                        append(track.artist)
                                    }
                                    if (trackPlays > 0) {
                                        if (isNotEmpty()) append(" · ")
                                        append("$trackPlays ${if (trackPlays == 1) "play" else "plays"}")
                                    }
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (subText.isNotBlank()) {
                                        Text(
                                            text = subText,
                                            style = typeTokens.artistSubtitle.copy(fontSize = 12.5.sp),
                                            color = rawTheme.secondaryText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                    }
                                    TrackBadgeRow(track = track, compact = true, showLocalSource = false)
                                }
                            }

                            // Favorite heart toggle
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .clickable { onToggleFavorite(track.id) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                    contentDescription = if (isFav) "Remove from favorites" else "Favorite track",
                                    tint = if (isFav) rawTheme.primaryText else rawTheme.secondaryText.copy(alpha = 0.45f),
                                    modifier = Modifier.size(16.dp)
                                )
                            }

                            // Overflow menu -> Unified Liquid Glass Contextual Sheet
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .clickable { showTrackMenu = true },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreHoriz,
                                    contentDescription = "Track options",
                                    tint = rawTheme.secondaryText,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            if (showTrackMenu) {
                                TrackContextActionSheet(
                                    track = track,
                                    isFavorite = isFav,
                                    onDismiss = { showTrackMenu = false },
                                    onPlayNext = { onPlayNext(track) },
                                    onAddToQueue = { onAddToQueue(track) },
                                    onAddToPlaylist = { onAddToPlaylist(track) },
                                    onToggleFavorite = { onToggleFavorite(track.id) },
                                    onStartRadio = { onStartRadio(track) },
                                    onChangeArtwork = { onChangeTrackArtwork(track) },
                                    onInspectTrack = { onInspectTrack(track) }
                                )
                            }
                        }

                        if (index < detail.tracks.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 48.dp, end = 20.dp),
                                thickness = 0.5.dp,
                                color = rawTheme.dividerColor
                            )
                        }
                    }
                }
            }
        }

        // 3. Floating Circular Frosted-Glass Top Actions (Back & More)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.36f))
                    .border(0.75.dp, Color.White.copy(alpha = 0.24f), CircleShape)
                    .tactilePress(pressedScale = 0.90f, onClick = onBack),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                    contentDescription = "Back",
                    tint = Color.White,
                    modifier = Modifier.size(26.dp)
                )
            }

            Box {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.36f))
                        .border(0.75.dp, Color.White.copy(alpha = 0.24f), CircleShape)
                        .tactilePress(pressedScale = 0.90f) { showHeaderMenu = true },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreHoriz,
                        contentDescription = "Collection options",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }

                DropdownMenu(
                    expanded = showHeaderMenu,
                    onDismissRequest = { showHeaderMenu = false }
                ) {
                    if (canEditArtwork) {
                        DropdownMenuItem(
                            text = { Text("Change Artwork") },
                            onClick = {
                                showHeaderMenu = false
                                showArtworkDialog = true
                            }
                        )
                        if (hasCustomArtwork) {
                            DropdownMenuItem(
                                text = { Text("Reset Custom Artwork") },
                                onClick = {
                                    showHeaderMenu = false
                                    if (editablePlaylistId != null) {
                                        CoverArtFetcher.clearCustomPlaylistCover(context, editablePlaylistId)
                                        ArtworkRepository.notifyPlaylistCoverUpdated(editablePlaylistId)
                                    } else if (editableAlbumId != null) {
                                        CoverArtFetcher.clearCustomAlbumCover(context, editableAlbumId)
                                        ArtworkRepository.notifyAlbumCoverUpdated(editableAlbumId)
                                    }
                                    Toast.makeText(context, "Reset artwork for \"${detail.title}\"", Toast.LENGTH_SHORT).show()
                                }
                            )
                        }
                    }
                    if (onSmartReorder != null && detail.tracks.size > 2) {
                        DropdownMenuItem(
                            text = { Text("Smart Reorder by Energy") },
                            onClick = { showHeaderMenu = false; onSmartReorder() }
                        )
                    }
                    if (onExportM3u8 != null && detail.tracks.isNotEmpty()) {
                        DropdownMenuItem(
                            text = { Text("Export Playlist") },
                            onClick = { showHeaderMenu = false; onExportM3u8() }
                        )
                    }
                    if (onToggleExcludeFromTaste != null) {
                        DropdownMenuItem(
                            text = {
                                Text(if (isExcludedFromTaste) "Include in Taste Profile" else "Exclude from Taste Profile")
                            },
                            onClick = { showHeaderMenu = false; onToggleExcludeFromTaste() }
                        )
                    }
                }
            }
        }

        if (showArtworkDialog && canEditArtwork) {
            val target = when {
                editablePlaylistId != null -> QuickArtworkTarget.PlaylistTarget(
                    playlistId = editablePlaylistId,
                    playlistName = detail.title
                )
                else -> QuickArtworkTarget.AlbumTarget(
                    albumId = editableAlbumId!!,
                    albumName = detail.title,
                    artistName = detail.subtitle
                )
            }
            QuickArtworkPickerDialog(
                target = target,
                accentColor = accentColor,
                onDismiss = { showArtworkDialog = false }
            )
        }
    }
}

@Composable
private fun ImmersionCircleAction(
    icon: ImageVector,
    contentDescription: String,
    fill: Color,
    border: Color,
    tint: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(42.dp)
            .clip(CircleShape)
            .background(fill)
            .border(0.75.dp, border, CircleShape)
            .tactilePress(pressedScale = 0.90f, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(19.dp)
        )
    }
}

@Composable
private fun LiveEqualizerBars(color: Color) {
    val transition = rememberInfiniteTransition(label = "eqBars")
    val b1 by transition.animateFloat(
        initialValue = 0.3f, targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(420, easing = LinearEasing), RepeatMode.Reverse),
        label = "eq1"
    )
    val b2 by transition.animateFloat(
        initialValue = 0.9f, targetValue = 0.25f,
        animationSpec = infiniteRepeatable(tween(540, easing = LinearEasing), RepeatMode.Reverse),
        label = "eq2"
    )
    val b3 by transition.animateFloat(
        initialValue = 0.45f, targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(370, easing = LinearEasing), RepeatMode.Reverse),
        label = "eq3"
    )
    val b4 by transition.animateFloat(
        initialValue = 0.8f, targetValue = 0.35f,
        animationSpec = infiniteRepeatable(tween(490, easing = LinearEasing), RepeatMode.Reverse),
        label = "eq4"
    )

    Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier.height(14.dp)
    ) {
        listOf(b1, b2, b3, b4).forEach { frac ->
            Box(
                modifier = Modifier
                    .width(2.2.dp)
                    .height((14f * frac).dp)
                    .clip(RoundedCornerShape(1.5.dp))
                    .background(color)
            )
        }
    }
}
