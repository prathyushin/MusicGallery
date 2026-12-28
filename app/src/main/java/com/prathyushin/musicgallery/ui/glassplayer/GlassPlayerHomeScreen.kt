package com.prathyushin.musicgallery.ui.glassplayer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prathyushin.musicgallery.model.AlbumGroup
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.radio.FestivalEvent
import com.prathyushin.musicgallery.ui.LiquidColors
import com.prathyushin.musicgallery.ui.components.TrackArtwork
import com.prathyushin.musicgallery.ui.components.formatDuration
import com.prathyushin.musicgallery.ui.motion.tactilePress
import com.prathyushin.musicgallery.ui.typography.LocalMusicGalleryType

private enum class GlassHomeChip(val label: String) {
    ALL("All"),
    RECENT("Listen Again"),
    ALBUMS("Albums"),
    LONG_FORM("Deep Cuts")
}

/**
 * Full `Glass_player` Home screen:
 * - Pure OLED black / crisp daylight canvas
 * - Editorial large title header + frosted filter pills
 * - Signature 3-row horizontal Speed Dial grid (3.35 columns visible, 10dp rounded tiles)
 * - Editorial Top Picks showcase rail (18dp cards with gradient tint + frosted play pill)
 * - Clean Albums shelf & Recently Added tracks with hairline dividers
 */
@Composable
fun GlassPlayerHomeScreen(
    tracks: List<Track>,
    albums: List<AlbumGroup>,
    recentlyPlayed: List<Track>,
    recentlyAdded: List<Track>,
    currentTrackId: Long?,
    accentColor: Color,
    userName: String,
    headline: String = "Home",
    greeting: String = "",
    weatherSubtext: String = "",
    activeFestival: FestivalEvent? = null,
    festivalTracks: List<Track> = emptyList(),
    onPlayTracks: (List<Track>, Int) -> Unit,
    onShuffleAll: () -> Unit,
    onOpenAlbum: (AlbumGroup) -> Unit,
    onScrollCollapseChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val homeListState = rememberLazyListState()
    val shouldCollapse by remember {
        derivedStateOf {
            homeListState.firstVisibleItemIndex > 0 || homeListState.firstVisibleItemScrollOffset > 220
        }
    }
    LaunchedEffect(shouldCollapse) {
        onScrollCollapseChange(shouldCollapse)
    }
    val typeTokens = LocalMusicGalleryType.current
    val isLight = LiquidColors.isLightMode
    val primaryText = if (isLight) Color(0xFF0A0A0D) else Color.White
    val secondaryText = GlassPlayerTokens.secondaryTextColor()
    var selectedChip by remember { mutableStateOf(GlassHomeChip.ALL) }

    val speedDialTracks = remember(recentlyPlayed, tracks) {
        (recentlyPlayed + tracks).distinctBy { it.id }.take(15)
    }
    val topPickTracks = remember(recentlyAdded, tracks) {
        (recentlyAdded + tracks).distinctBy { it.album }.take(6)
    }
    val filteredTracks = remember(selectedChip, tracks, recentlyPlayed) {
        when (selectedChip) {
            GlassHomeChip.ALL -> tracks.take(12)
            GlassHomeChip.RECENT -> (recentlyPlayed.ifEmpty { tracks }).take(12)
            GlassHomeChip.ALBUMS -> tracks.distinctBy { it.album }.take(12)
            GlassHomeChip.LONG_FORM -> tracks.sortedByDescending { it.durationMs }.take(12)
        }
    }

    LazyColumn(
        state = homeListState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 8.dp, bottom = 172.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        // 1. Editorial Header + Shuffle Pill
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = GlassPlayerTokens.PageGutter),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = headline.ifBlank { "Home" },
                        style = typeTokens.displayHero.copy(
                            fontSize = 32.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.5).sp
                        ),
                        color = primaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (greeting.isNotBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = greeting,
                            style = typeTokens.artistSubtitle.copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            color = secondaryText.copy(alpha = 0.88f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (weatherSubtext.isNotBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = weatherSubtext,
                            style = typeTokens.artistSubtitle.copy(
                                fontSize = 11.5.sp,
                                lineHeight = 15.sp
                            ),
                            color = secondaryText.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (tracks.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .height(40.dp)
                            .clip(CircleShape)
                            .background(GlassPlayerTokens.surfaceVariantColor())
                            .border(0.75.dp, GlassPlayerTokens.outlineColor(), CircleShape)
                            .tactilePress(pressedScale = 0.94f, onClick = onShuffleAll)
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shuffle,
                            contentDescription = "Shuffle all tracks",
                            tint = accentColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Shuffle",
                            style = typeTokens.navLabel.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                            color = primaryText
                        )
                    }
                }
            }
        }

        // 1b. Festival Spotlight Mix (appears automatically on Indian & International festival days)
        if (activeFestival != null && festivalTracks.isNotEmpty()) {
            item(key = "festival_spotlight_${activeFestival.id}") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = GlassPlayerTokens.PageGutter)
                        .clip(RoundedCornerShape(20.dp))
                        .background(GlassPlayerTokens.surfaceVariantColor())
                        .border(0.75.dp, accentColor.copy(alpha = 0.28f), RoundedCornerShape(20.dp))
                        .clickable { onPlayTracks(festivalTracks, 0) }
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = activeFestival.title.uppercase(),
                                style = typeTokens.navLabel.copy(
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.8.sp
                                ),
                                color = accentColor
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = activeFestival.mixTitle,
                                style = typeTokens.displayHero.copy(
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = primaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = activeFestival.mixSubtitle,
                                style = typeTokens.artistSubtitle.copy(fontSize = 12.sp),
                                color = secondaryText,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(accentColor)
                                .tactilePress(pressedScale = 0.92f) { onPlayTracks(festivalTracks, 0) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Play ${activeFestival.mixTitle}",
                                tint = com.prathyushin.musicgallery.ui.LiquidColors.contentOnAccent(accentColor),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Text(
                        text = festivalTracks.take(3).joinToString(" · ") { it.title },
                        style = typeTokens.artistSubtitle.copy(fontSize = 11.5.sp),
                        color = primaryText.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // 2. Quick Filter Chips
        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = GlassPlayerTokens.PageGutter),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(GlassHomeChip.entries) { chip ->
                    val active = selectedChip == chip
                    Box(
                        modifier = Modifier
                            .height(36.dp)
                            .clip(CircleShape)
                            .background(
                                if (active) primaryText
                                else GlassPlayerTokens.surfaceVariantColor()
                            )
                            .border(
                                0.75.dp,
                                if (active) Color.Transparent else GlassPlayerTokens.outlineColor(),
                                CircleShape
                            )
                            .clickable { selectedChip = chip }
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = chip.label,
                            style = typeTokens.navLabel.copy(
                                fontSize = 13.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                            ),
                            color = if (active) GlassPlayerTokens.backgroundColor() else primaryText
                        )
                    }
                }
            }
        }

        // 3. Signature 3-Row Speed Dial Grid (3.35 columns visible)
        if (speedDialTracks.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Speed Dial",
                        style = typeTokens.sectionHeading.copy(
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.25).sp
                        ),
                        color = primaryText,
                        modifier = Modifier.padding(horizontal = GlassPlayerTokens.PageGutter)
                    )
                    val columns = remember(speedDialTracks) { speedDialTracks.chunked(3) }
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val avail = maxWidth - GlassPlayerTokens.PageGutter
                        val rawTile = (avail - GlassPlayerTokens.SpeedDialTileGap * 3) / 3.35f
                        val tileSize = rawTile.coerceIn(88.dp, GlassPlayerTokens.SpeedDialTileMax)

                        LazyRow(
                            contentPadding = PaddingValues(horizontal = GlassPlayerTokens.PageGutter),
                            horizontalArrangement = Arrangement.spacedBy(GlassPlayerTokens.SpeedDialTileGap)
                        ) {
                            items(columns) { colTracks ->
                                Column(verticalArrangement = Arrangement.spacedBy(GlassPlayerTokens.SpeedDialTileGap)) {
                                    colTracks.forEach { track ->
                                        val isCurrent = track.id == currentTrackId
                                        Box(
                                            modifier = Modifier
                                                .size(tileSize)
                                                .clip(RoundedCornerShape(GlassPlayerTokens.SpeedDialTileRadius))
                                                .border(
                                                    width = if (isCurrent) 1.5.dp else 0.5.dp,
                                                    color = if (isCurrent) accentColor else GlassPlayerTokens.outlineColor(),
                                                    shape = RoundedCornerShape(GlassPlayerTokens.SpeedDialTileRadius)
                                                )
                                                .tactilePress(pressedScale = 0.95f) {
                                                    val idx = speedDialTracks.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
                                                    onPlayTracks(speedDialTracks, idx)
                                                }
                                        ) {
                                            TrackArtwork(
                                                track = track,
                                                size = tileSize,
                                                cornerRadius = GlassPlayerTokens.SpeedDialTileRadius
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .background(
                                                        Brush.verticalGradient(
                                                            0.45f to Color.Transparent,
                                                            1.0f to Color.Black.copy(alpha = 0.78f)
                                                        )
                                                    )
                                            )
                                            Text(
                                                text = track.title,
                                                style = typeTokens.navLabel.copy(
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                ),
                                                color = Color.White,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier
                                                    .align(Alignment.BottomStart)
                                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                                            )
                                            if (isCurrent) {
                                                Icon(
                                                    imageVector = Icons.Rounded.GraphicEq,
                                                    contentDescription = "Now playing",
                                                    tint = accentColor,
                                                    modifier = Modifier
                                                        .align(Alignment.TopEnd)
                                                        .padding(6.dp)
                                                        .size(16.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Top Picks Editorial Showcase Rail
        if (topPickTracks.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Top Picks for You",
                        style = typeTokens.sectionHeading.copy(
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.25).sp
                        ),
                        color = primaryText,
                        modifier = Modifier.padding(horizontal = GlassPlayerTokens.PageGutter)
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = GlassPlayerTokens.PageGutter),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        itemsIndexed(topPickTracks) { idx, track ->
                            Column(
                                modifier = Modifier
                                    .width(248.dp)
                                    .clip(RoundedCornerShape(GlassPlayerTokens.TopPickCardRadius))
                                    .background(GlassPlayerTokens.surfaceColor())
                                    .border(0.75.dp, GlassPlayerTokens.outlineColor(), RoundedCornerShape(GlassPlayerTokens.TopPickCardRadius))
                                    .tactilePress(pressedScale = 0.97f) {
                                        onPlayTracks(topPickTracks, idx)
                                    }
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(210.dp)
                                ) {
                                    TrackArtwork(
                                        track = track,
                                        size = 248.dp,
                                        modifier = Modifier.fillMaxSize(),
                                        cornerRadius = 0.dp
                                    )
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(12.dp)
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.56f))
                                            .border(0.75.dp, Color.White.copy(alpha = 0.28f), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.PlayArrow,
                                            contentDescription = "Play ${track.title}",
                                            tint = Color.White,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                                Column(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = track.album.ifBlank { "Featured Track" }.uppercase(),
                                        style = typeTokens.audioSpecLabel.copy(fontSize = 10.sp, letterSpacing = 0.8.sp),
                                        color = accentColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = track.title,
                                        style = typeTokens.trackTitleRow.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
                                        color = primaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = track.artist,
                                        style = typeTokens.artistSubtitle.copy(fontSize = 13.sp),
                                        color = secondaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 5. Albums Horizontal Shelf
        if (albums.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Albums",
                        style = typeTokens.sectionHeading.copy(
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.25).sp
                        ),
                        color = primaryText,
                        modifier = Modifier.padding(horizontal = GlassPlayerTokens.PageGutter)
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = GlassPlayerTokens.PageGutter),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        items(albums.take(12)) { album ->
                            val coverTrack = album.tracks.firstOrNull()
                            Column(
                                modifier = Modifier
                                    .width(154.dp)
                                    .tactilePress(pressedScale = 0.96f) { onOpenAlbum(album) },
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(154.dp)
                                        .clip(RoundedCornerShape(GlassPlayerTokens.ThumbnailRadius))
                                        .border(0.5.dp, GlassPlayerTokens.outlineColor(), RoundedCornerShape(GlassPlayerTokens.ThumbnailRadius))
                                ) {
                                    if (coverTrack != null) {
                                        TrackArtwork(
                                            track = coverTrack,
                                            size = 154.dp,
                                            cornerRadius = GlassPlayerTokens.ThumbnailRadius
                                        )
                                    }
                                }
                                Text(
                                    text = album.name,
                                    style = typeTokens.trackTitleRow.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
                                    color = primaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = album.artist,
                                    style = typeTokens.artistSubtitle.copy(fontSize = 12.sp),
                                    color = secondaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // 6. Filtered Songs List (Clean Hairline Rows)
        if (filteredTracks.isNotEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = GlassPlayerTokens.PageGutter)
                ) {
                    Text(
                        text = when (selectedChip) {
                            GlassHomeChip.ALL -> "Quick Queue"
                            GlassHomeChip.RECENT -> "Listen Again"
                            GlassHomeChip.ALBUMS -> "Album Highlights"
                            GlassHomeChip.LONG_FORM -> "Extended Sessions"
                        },
                        style = typeTokens.sectionHeading.copy(
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.25).sp
                        ),
                        color = primaryText
                    )
                    Spacer(Modifier.height(10.dp))
                    filteredTracks.forEachIndexed { idx, track ->
                        val isCurrent = track.id == currentTrackId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onPlayTracks(filteredTracks, idx) }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(GlassPlayerTokens.ThumbnailRadius))
                                    .border(0.5.dp, GlassPlayerTokens.outlineColor(), RoundedCornerShape(GlassPlayerTokens.ThumbnailRadius))
                            ) {
                                TrackArtwork(
                                    track = track,
                                    size = 48.dp,
                                    cornerRadius = GlassPlayerTokens.ThumbnailRadius
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = track.title,
                                    style = typeTokens.trackTitleRow.copy(
                                        fontSize = 15.sp,
                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (isCurrent) accentColor else primaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = track.artist,
                                    style = typeTokens.artistSubtitle.copy(fontSize = 13.sp),
                                    color = secondaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = formatDuration(track.durationMs),
                                style = typeTokens.timerCompact.copy(fontSize = 12.sp),
                                color = secondaryText
                            )
                        }
                        if (idx < filteredTracks.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 60.dp),
                                thickness = 0.5.dp,
                                color = GlassPlayerTokens.outlineColor()
                            )
                        }
                    }
                }
            }
        }
    }
}
