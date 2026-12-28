package com.prathyushin.musicgallery.ui.screens

import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prathyushin.musicgallery.data.CoverArtFetcher
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.ui.components.ArtworkPalette
import com.prathyushin.musicgallery.ui.components.ArtworkRepository
import com.prathyushin.musicgallery.ui.components.EmptyLibraryState
import com.prathyushin.musicgallery.ui.components.MusicGalleryIcons
import com.prathyushin.musicgallery.ui.components.PlaylistCoverArt
import com.prathyushin.musicgallery.ui.components.QuickArtworkPickerDialog
import com.prathyushin.musicgallery.ui.components.QuickArtworkTarget
import com.prathyushin.musicgallery.ui.components.formatDuration
import com.prathyushin.musicgallery.ui.glassplayer.formatCollectionMetaLine
import com.prathyushin.musicgallery.ui.motion.tactilePress
import com.prathyushin.musicgallery.ui.typography.LocalMusicGalleryType

/**
 * Nero-inspired Album, Playlist, and Artist Detail Screen for the "Music User Interface" style.
 *
 * Design principles:
 * - Content-first two-layer hierarchy: large centered artwork + metadata on top, quiet solid rows below.
 * - Soft vertical gradient gently derived from [ArtworkPalette] melting into a calm solid canvas.
 * - Circular geometry for all action controls (Star/Pin, Export/Queue, Shuffle, Play).
 * - Liquid Glass reserved strictly for floating top navigation & circular action buttons.
 * - Optional Nero-style barcode metadata footer with release year, runtime, and quality badge.
 */
@Composable
fun MusicUiCollectionDetailScreen(
    detail: CollectionDetail,
    currentTrackId: Long?,
    favorites: Set<Long>,
    accentColor: Color,
    isPinned: Boolean = false,
    showBarcodeFooter: Boolean = true,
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

    val theme = rememberAnimatedMusicUiTheme(
        palette = extractedPalette,
        fallbackAccent = accentColor
    )

    val isScrolledPastHero by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 420
        }
    }
    LaunchedEffect(isScrolledPastHero) {
        onScrollCollapseChange(isScrolledPastHero)
    }

    val kindLabel = remember(detail.playlistId, detail.albumId, detail.subtitle) {
        when {
            detail.playlistId != null -> "PLAYLIST"
            detail.albumId != null -> "ALBUM"
            detail.subtitle.contains("Artist", ignoreCase = true) -> "ARTIST"
            else -> "COLLECTION"
        }
    }
    val metaLine = remember(detail.tracks, kindLabel) {
        formatCollectionMetaLine(detail.tracks, kindLabel)
    }
    val qualityBadge = remember(detail.tracks) {
        MusicUserInterfaceTheme.resolveCollectionQualityBadge(detail.tracks)
    }
    val releaseYear = remember(detail.tracks) {
        MusicUserInterfaceTheme.resolveReleaseYear(detail.tracks)
    }
    val distinctAlbums = remember(detail.tracks) {
        detail.tracks.map { if (it.albumId != 0L) it.albumId.toString() else it.album }.distinct().size
    }

    var overflowMenuOpen by remember { mutableStateOf(false) }
    var showArtworkPicker by remember { mutableStateOf(false) }

    val backdropBrush = remember(theme.topGradientColor, theme.midGradientColor, theme.canvasColor) {
        Brush.verticalGradient(
            colorStops = arrayOf(
                0.00f to theme.topGradientColor,
                0.38f to theme.midGradientColor,
                0.68f to theme.canvasColor,
                1.00f to theme.canvasColor
            )
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(backdropBrush)
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 172.dp)
        ) {
            // Layer 1: Content-first Hero Header (large centered artwork + title + quality badge + circular controls)
            item(key = "nero_hero_header") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(top = 64.dp, start = 24.dp, end = 24.dp, bottom = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Large high-resolution centered artwork with concentric 22.dp corners
                    Box(
                        modifier = Modifier
                            .size(264.dp)
                            .shadow(
                                elevation = 24.dp,
                                shape = RoundedCornerShape(22.dp),
                                ambientColor = theme.topGradientColor.copy(alpha = 0.55f),
                                spotColor = Color.Black.copy(alpha = 0.45f)
                            )
                            .clip(RoundedCornerShape(22.dp))
                            .background(theme.floatingGlassFill)
                            .clickable(enabled = detail.playlistId != null || detail.albumId != null || coverTrack != null) {
                                showArtworkPicker = true
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        val bmp = coverBitmap
                        when {
                            bmp != null -> {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = detail.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            detail.playlistId != null || distinctAlbums >= 2 -> {
                                PlaylistCoverArt(
                                    tracks = detail.tracks,
                                    size = 264.dp,
                                    cornerRadius = 22.dp,
                                    titleSeed = detail.title,
                                    playlistId = detail.playlistId
                                )
                            }
                            else -> {
                                Icon(
                                    imageVector = Icons.Rounded.MusicNote,
                                    contentDescription = null,
                                    tint = theme.secondaryText,
                                    modifier = Modifier.size(72.dp)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(22.dp))

                    // Clean, bold, well-spaced album/collection title
                    Text(
                        text = detail.title,
                        style = typeTokens.displayHero.copy(
                            fontSize = 25.sp,
                            lineHeight = 30.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = theme.primaryText,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(Modifier.height(6.dp))

                    // Lighter artist / subtitle
                    Text(
                        text = detail.subtitle,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Medium,
                            fontSize = 15.sp
                        ),
                        color = theme.secondaryText,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(Modifier.height(10.dp))

                    // Metadata & Quality Badge row
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(theme.badgeFill)
                                .border(0.75.dp, theme.badgeBorder, RoundedCornerShape(6.dp))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = qualityBadge,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.8.sp,
                                    fontSize = 10.sp
                                ),
                                color = theme.secondaryText,
                                maxLines = 1
                            )
                        }
                        Text(
                            text = if (releaseYear != null) "$releaseYear · $metaLine" else metaLine,
                            style = MaterialTheme.typography.labelSmall.copy(
                                letterSpacing = 0.6.sp,
                                fontSize = 11.sp
                            ),
                            color = theme.tertiaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (detail.tracks.isNotEmpty()) {
                        Spacer(Modifier.height(22.dp))

                        // Nero Circular Geometry Action Row (Liquid Glass strictly on floating controls)
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // 1. Star / Pin to Home
                            NeroCircularGlassButton(
                                icon = if (isPinned) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                contentDescription = if (isPinned) "Unpin from Home" else "Pin to Home",
                                iconTint = if (isPinned) theme.accentColor else theme.primaryText,
                                fillColor = theme.floatingGlassFill,
                                borderColor = if (isPinned) theme.accentColor.copy(alpha = 0.55f) else theme.floatingGlassBorder,
                                onClick = onTogglePin
                            )

                            // 2. Export or Queue All
                            if (onExportM3u8 != null) {
                                NeroCircularGlassButton(
                                    icon = Icons.Rounded.IosShare,
                                    contentDescription = "Export Playlist",
                                    iconTint = theme.primaryText,
                                    fillColor = theme.floatingGlassFill,
                                    borderColor = theme.floatingGlassBorder,
                                    onClick = onExportM3u8
                                )
                            } else {
                                NeroCircularGlassButton(
                                    icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                                    contentDescription = "Queue All Tracks",
                                    iconTint = theme.primaryText,
                                    fillColor = theme.floatingGlassFill,
                                    borderColor = theme.floatingGlassBorder,
                                    onClick = {
                                        detail.tracks.forEach { onAddToQueue(it) }
                                        Toast.makeText(
                                            context,
                                            "Added ${detail.tracks.size} tracks to queue",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                )
                            }

                            // 3. Shuffle
                            NeroCircularGlassButton(
                                icon = Icons.Rounded.Shuffle,
                                contentDescription = "Shuffle",
                                iconTint = theme.primaryText,
                                fillColor = theme.floatingGlassFill,
                                borderColor = theme.floatingGlassBorder,
                                onClick = { onPlayTracks(detail.tracks.shuffled(), 0) }
                            )

                            // 4. Primary Play (Circular accent hero button)
                            NeroCircularGlassButton(
                                icon = Icons.Rounded.PlayArrow,
                                contentDescription = "Play All",
                                iconTint = theme.onAccentColor,
                                fillColor = theme.accentColor,
                                borderColor = theme.accentColor.copy(alpha = 0.4f),
                                size = 56.dp,
                                iconSize = 28.dp,
                                onClick = { onPlayTracks(detail.tracks, 0) }
                            )
                        }
                    }
                }
            }

            // Hairline separator between Hero Layer 1 and Quiet Tracklist Layer 2
            item(key = "nero_layer_divider") {
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 20.dp),
                    thickness = 0.75.dp,
                    color = theme.dividerColor
                )
            }

            if (detail.tracks.isEmpty()) {
                item(key = "nero_empty") {
                    Box(modifier = Modifier.padding(24.dp)) {
                        EmptyLibraryState(
                            "No tracks yet",
                            "Tracks added to this collection will appear here."
                        )
                    }
                }
            } else {
                // Layer 2: Quiet solid numbered rows
                itemsIndexed(detail.tracks, key = { idx, t -> "mui_${t.id}_$idx" }) { index, track ->
                    val displayTrackNum = remember(track.trackNumber, index) {
                        val rawNum = track.trackNumber % 1000
                        val num = if (rawNum in 1..999 && detail.albumId != null) rawNum else index + 1
                        num.toString().padStart(2, '0')
                    }
                    NeroQuietTrackRow(
                        trackNumberLabel = displayTrackNum,
                        track = track,
                        isPlayingCurrent = track.id == currentTrackId,
                        isFavorite = track.id in favorites,
                        theme = theme,
                        onClick = { onPlayTracks(detail.tracks, index) },
                        onToggleFavorite = { onToggleFavorite(track.id) },
                        onStartRadio = { onStartRadio(track) },
                        onPlayNext = { onPlayNext(track) },
                        onAddToQueue = { onAddToQueue(track) },
                        onAddToPlaylist = { onAddToPlaylist(track) },
                        onInspectTrack = { onInspectTrack(track) },
                        onChangeArtwork = { onChangeTrackArtwork(track) }
                    )
                    if (index < detail.tracks.lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 58.dp, end = 20.dp),
                            thickness = 0.5.dp,
                            color = theme.dividerColor
                        )
                    }
                }

                // Phase 3: Distinctive Nero Barcode Metadata Footer (toggleable in Appearance Settings)
                if (showBarcodeFooter) {
                    item(key = "nero_barcode_footer") {
                        NeroBarcodeMetadataFooter(
                            title = detail.title,
                            artist = detail.subtitle,
                            trackCount = detail.tracks.size,
                            totalDurationMs = detail.tracks.sumOf { it.durationMs.coerceAtLeast(0L) },
                            releaseYear = releaseYear,
                            qualityBadge = qualityBadge,
                            theme = theme
                        )
                    }
                }
            }
        }

        // Floating Minimal Top Navigation Bar (Liquid Glass strictly on floating controls)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    if (isScrolledPastHero) theme.canvasColor.copy(alpha = 0.92f)
                    else Color.Transparent
                )
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            NeroCircularGlassButton(
                icon = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                contentDescription = "Back",
                iconTint = theme.primaryText,
                fillColor = theme.floatingGlassFill,
                borderColor = theme.floatingGlassBorder,
                size = 42.dp,
                iconSize = 24.dp,
                onClick = onBack
            )

            if (isScrolledPastHero) {
                Text(
                    text = detail.title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = theme.primaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 12.dp)
                )
            } else {
                Spacer(Modifier.weight(1f))
            }

            Box {
                NeroCircularGlassButton(
                    icon = Icons.Rounded.MoreHoriz,
                    contentDescription = "More Options",
                    iconTint = theme.primaryText,
                    fillColor = theme.floatingGlassFill,
                    borderColor = theme.floatingGlassBorder,
                    size = 42.dp,
                    iconSize = 22.dp,
                    onClick = { overflowMenuOpen = true }
                )
                DropdownMenu(
                    expanded = overflowMenuOpen,
                    onDismissRequest = { overflowMenuOpen = false }
                ) {
                    if (onSmartReorder != null && detail.tracks.size > 2) {
                        DropdownMenuItem(
                            text = { Text("Smart Reorder by Energy") },
                            onClick = {
                                overflowMenuOpen = false
                                onSmartReorder()
                            }
                        )
                    }
                    if (onToggleExcludeFromTaste != null) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    if (isExcludedFromTaste) "Include in Taste & Recaps"
                                    else "Exclude from Taste & Recaps"
                                )
                            },
                            onClick = {
                                overflowMenuOpen = false
                                onToggleExcludeFromTaste()
                            }
                        )
                    }
                    if (onExportM3u8 != null && detail.tracks.isNotEmpty()) {
                        DropdownMenuItem(
                            text = { Text("Export Playlist (.m3u8)") },
                            onClick = {
                                overflowMenuOpen = false
                                onExportM3u8()
                            }
                        )
                    }
                    if (detail.playlistId != null || detail.albumId != null || coverTrack != null) {
                        DropdownMenuItem(
                            text = { Text("Change Cover Artwork") },
                            onClick = {
                                overflowMenuOpen = false
                                showArtworkPicker = true
                            }
                        )
                    }
                }
            }
        }
    }

    if (showArtworkPicker) {
        val editableAlbumId = detail.albumId ?: coverTrack?.albumId?.takeIf { it != 0L }
        val target = when {
            detail.playlistId != null -> QuickArtworkTarget.PlaylistTarget(
                playlistId = detail.playlistId,
                playlistName = detail.title
            )
            editableAlbumId != null -> QuickArtworkTarget.AlbumTarget(
                albumId = editableAlbumId,
                albumName = detail.title,
                artistName = detail.subtitle
            )
            else -> null
        }
        if (target != null) {
            QuickArtworkPickerDialog(
                target = target,
                accentColor = theme.accentColor,
                onDismiss = { showArtworkPicker = false }
            )
        }
    }
}

@Composable
private fun NeroCircularGlassButton(
    icon: ImageVector,
    contentDescription: String,
    iconTint: Color,
    fillColor: Color,
    borderColor: Color,
    size: Dp = 46.dp,
    iconSize: Dp = 21.dp,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(size)
            .tactilePress(pressedScale = 0.93f, hapticFeedback = true, onClick = onClick)
            .clip(CircleShape)
            .background(fillColor)
            .border(0.75.dp, borderColor, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconTint,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
private fun NeroQuietTrackRow(
    trackNumberLabel: String,
    track: Track,
    isPlayingCurrent: Boolean,
    isFavorite: Boolean,
    theme: MusicUiPaletteTokens,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onStartRadio: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onInspectTrack: () -> Unit,
    onChangeArtwork: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (isPlayingCurrent) theme.quietRowHighlight else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Subtle tabular track number or live playing equalizer bars
        Box(
            modifier = Modifier.width(30.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            if (isPlayingCurrent) {
                NeroMiniEqualizer(color = theme.accentColor)
            } else {
                Text(
                    text = trackNumberLabel,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.sp
                    ),
                    color = theme.tertiaryText,
                    maxLines = 1
                )
            }
        }

        Spacer(Modifier.width(8.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = if (isPlayingCurrent) FontWeight.Bold else FontWeight.SemiBold,
                    fontSize = 15.sp
                ),
                color = if (isPlayingCurrent) theme.accentColor else theme.primaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = track.artist,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                color = theme.secondaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(Modifier.width(10.dp))

        if (isFavorite) {
            Icon(
                imageVector = Icons.Rounded.Favorite,
                contentDescription = "Favorite",
                tint = theme.accentColor.copy(alpha = 0.85f),
                modifier = Modifier.size(14.dp)
            )
            Spacer(Modifier.width(8.dp))
        }

        Text(
            text = formatDuration(track.durationMs),
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = FontFamily.Monospace,
                fontSize = 11.5.sp
            ),
            color = theme.tertiaryText,
            maxLines = 1
        )

        Box {
            Box(
                modifier = Modifier
                    .padding(start = 6.dp)
                    .size(32.dp)
                    .clip(CircleShape)
                    .clickable { menuExpanded = true },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreHoriz,
                    contentDescription = "Track Options",
                    tint = theme.tertiaryText,
                    modifier = Modifier.size(18.dp)
                )
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false }
            ) {
                DropdownMenuItem(
                    text = { Text(if (isFavorite) "Remove from Favorites" else "Add to Favorites") },
                    leadingIcon = {
                        Icon(
                            if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = null
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onToggleFavorite()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Play Next") },
                    onClick = {
                        menuExpanded = false
                        onPlayNext()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Add to Queue") },
                    onClick = {
                        menuExpanded = false
                        onAddToQueue()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Start Radio") },
                    onClick = {
                        menuExpanded = false
                        onStartRadio()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Add to Playlist") },
                    onClick = {
                        menuExpanded = false
                        onAddToPlaylist()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Track Info") },
                    onClick = {
                        menuExpanded = false
                        onInspectTrack()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Change Artwork") },
                    onClick = {
                        menuExpanded = false
                        onChangeArtwork()
                    }
                )
            }
        }
    }
}

@Composable
private fun NeroMiniEqualizer(color: Color) {
    val transition = rememberInfiniteTransition(label = "neroEq")
    val bar1 by transition.animateFloat(
        initialValue = 0.30f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(420, easing = LinearEasing), RepeatMode.Reverse),
        label = "eq1"
    )
    val bar2 by transition.animateFloat(
        initialValue = 0.90f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(tween(360, easing = LinearEasing), RepeatMode.Reverse),
        label = "eq2"
    )
    val bar3 by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(480, easing = LinearEasing), RepeatMode.Reverse),
        label = "eq3"
    )
    Row(
        modifier = Modifier.height(14.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        listOf(bar1, bar2, bar3).forEach { frac ->
            Box(
                modifier = Modifier
                    .width(2.5.dp)
                    .height((14f * frac).dp)
                    .clip(RoundedCornerShape(1.5.dp))
                    .background(color)
            )
        }
    }
}

/**
 * Distinctive Nero-inspired physical-release barcode metadata footer:
 * clean monochrome barcode bars + release year, track count, runtime, copyright, and quality stamp.
 */
@Composable
private fun NeroBarcodeMetadataFooter(
    title: String,
    artist: String,
    trackCount: Int,
    totalDurationMs: Long,
    releaseYear: Int?,
    qualityBadge: String,
    theme: MusicUiPaletteTokens
) {
    val weights = remember(title, artist, trackCount) {
        MusicUserInterfaceTheme.generateBarcodeWeights("$title|$artist|$trackCount", barCount = 46)
    }
    val totalMin = (totalDurationMs / 60_000L).coerceAtLeast(1L)
    val runtimeLabel = if (totalMin >= 60L) {
        val h = totalMin / 60L
        val m = totalMin % 60L
        if (m == 0L) "$h hr" else "$h hr $m min"
    } else {
        "$totalMin min"
    }
    val serialCode = remember(title, trackCount, releaseYear) {
        val h = kotlin.math.abs("$title$trackCount".hashCode()).toString().padStart(8, '0').take(8)
        val yr = releaseYear?.toString() ?: "2026"
        "MG-$yr-${h.substring(0, 4)}-${h.substring(4, 8)}"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 28.dp, start = 24.dp, end = 24.dp, bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        HorizontalDivider(
            thickness = 0.75.dp,
            color = theme.dividerColor
        )

        Spacer(Modifier.height(6.dp))

        // Crisp monochrome barcode drawn via Canvas
        Canvas(
            modifier = Modifier
                .fillMaxWidth(0.72f)
                .height(34.dp)
        ) {
            val totalUnits = weights.sum() + weights.size // 1 unit gap between bars
            val unitWidth = size.width / totalUnits.toFloat()
            var x = 0f
            weights.forEachIndexed { idx, w ->
                val isGuard = idx == 0 || idx == 2 || idx == weights.lastIndex ||
                    idx == weights.lastIndex - 2 || idx == weights.size / 2
                val barHeight = if (isGuard) size.height else size.height * 0.84f
                drawRect(
                    color = theme.barcodeInk,
                    topLeft = Offset(x, 0f),
                    size = Size(w * unitWidth, barHeight)
                )
                x += (w + 1) * unitWidth
            }
        }

        Text(
            text = serialCode,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = FontFamily.Monospace,
                letterSpacing = 2.2.sp,
                fontSize = 10.sp
            ),
            color = theme.tertiaryText
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "$trackCount ${if (trackCount == 1) "track" else "tracks"} · $runtimeLabel",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                color = theme.secondaryText
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .background(theme.badgeFill)
                    .border(0.75.dp, theme.badgeBorder, RoundedCornerShape(5.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = qualityBadge,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.7.sp,
                        fontSize = 9.5.sp
                    ),
                    color = theme.secondaryText
                )
            }
        }

        val copyrightLine = buildString {
            append("℗ ")
            if (releaseYear != null) append("$releaseYear ")
            append(artist.ifBlank { "MusicGallery" })
            append(" · MusicGallery")
        }
        Text(
            text = copyrightLine,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
            color = theme.tertiaryText,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
