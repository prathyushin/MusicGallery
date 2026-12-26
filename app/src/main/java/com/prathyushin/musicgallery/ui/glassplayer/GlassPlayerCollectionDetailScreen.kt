package com.prathyushin.musicgallery.ui.glassplayer

import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextButton
import androidx.compose.runtime.rememberCoroutineScope
import com.prathyushin.musicgallery.data.CoverArtCandidate
import com.prathyushin.musicgallery.data.CoverArtFetcher
import com.prathyushin.musicgallery.data.InputSanitizer
import com.prathyushin.musicgallery.ui.LiquidColors
import com.prathyushin.musicgallery.ui.screens.OnlineCoverPreviewTile
import kotlinx.coroutines.launch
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
    val scope = rememberCoroutineScope()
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
    var onlineSearchText by remember { mutableStateOf("") }
    var directImageUrlText by remember { mutableStateOf("") }
    var onlineLoading by remember { mutableStateOf(false) }
    var onlineCandidates by remember { mutableStateOf<List<CoverArtCandidate>>(emptyList()) }
    var onlineError by remember { mutableStateOf<String?>(null) }

    val galleryPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val updated = when {
                editablePlaylistId != null -> {
                    val saved = CoverArtFetcher.saveCustomPlaylistCoverFromUri(context, editablePlaylistId, uri)
                    if (saved != null) ArtworkRepository.notifyPlaylistCoverUpdated(editablePlaylistId)
                    saved != null
                }
                editableAlbumId != null -> {
                    val saved = CoverArtFetcher.saveCustomAlbumCoverFromUri(context, editableAlbumId, uri)
                    if (saved != null) ArtworkRepository.notifyAlbumCoverUpdated(editableAlbumId)
                    saved != null
                }
                else -> false
            }
            if (updated) {
                showArtworkDialog = false
                Toast.makeText(context, "Updated artwork for \"${detail.title}\"", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, "Could not load that photo. Try another image.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun runQuickOnlineSearch(query: String) {
        scope.launch {
            onlineLoading = true
            onlineError = null
            onlineCandidates = emptyList()
            val clean = query.trim()
            if (clean.length < 2) {
                onlineLoading = false
                return@launch
            }
            val raw = CoverArtFetcher.searchCovers(clean, limit = 12)
            onlineCandidates = if (editableAlbumId != null) {
                CoverArtFetcher.rankCandidatesForTrack(
                    candidates = raw,
                    title = detail.title,
                    artist = detail.subtitle,
                    album = detail.title
                ).map { it.first }.take(9)
            } else {
                raw.take(9)
            }
            onlineLoading = false
        }
    }

    fun applyQuickOnlineUrl(imageUrl: String) {
        scope.launch {
            onlineLoading = true
            onlineError = null
            val updated = when {
                editablePlaylistId != null -> {
                    val saved = CoverArtFetcher.saveCustomPlaylistCover(context, editablePlaylistId, imageUrl)
                    if (saved != null) ArtworkRepository.notifyPlaylistCoverUpdated(editablePlaylistId)
                    saved != null
                }
                editableAlbumId != null -> {
                    val saved = CoverArtFetcher.saveCustomAlbumCover(context, editableAlbumId, imageUrl)
                    if (saved != null) ArtworkRepository.notifyAlbumCoverUpdated(editableAlbumId)
                    saved != null
                }
                else -> false
            }
            onlineLoading = false
            if (updated) {
                showArtworkDialog = false
                Toast.makeText(context, "Updated artwork for \"${detail.title}\"", Toast.LENGTH_SHORT).show()
            } else {
                onlineError = "Could not load that image. Try another link or result."
            }
        }
    }

    fun openQuickArtworkDialog() {
        val defaultQuery = if (editableAlbumId != null) {
            CoverArtFetcher.buildCleanSearchQuery(detail.title, detail.subtitle)
        } else {
            CoverArtFetcher.buildCleanSearchQuery(detail.title, "")
        }
        onlineSearchText = defaultQuery
        directImageUrlText = ""
        onlineError = null
        showArtworkDialog = true
        runQuickOnlineSearch(defaultQuery)
    }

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
            if (detail.tracks.isEmpty()) {
                item {
                    Box(modifier = Modifier.padding(20.dp)) {
                        EmptyLibraryState(
                            title = "No songs in this collection",
                            subtitle = "Add tracks or scan local audio folders to populate this view."
                        )
                    }
                }
            } else {
                itemsIndexed(detail.tracks, key = { idx, t -> "${t.id}_$idx" }) { index, track ->
                    val isPlayingTrack = track.id == currentTrackId
                    val isFav = track.id in favorites
                    var showTrackMenu by remember(track.id) { mutableStateOf(false) }

                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPlayTracks(detail.tracks, index) }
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
                                if (track.artist.isNotBlank() && !track.artist.equals(detail.subtitle, ignoreCase = true)) {
                                    Text(
                                        text = track.artist,
                                        style = typeTokens.artistSubtitle.copy(fontSize = 12.5.sp),
                                        color = rawTheme.secondaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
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

                            // Overflow menu
                            Box {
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
                                DropdownMenu(
                                    expanded = showTrackMenu,
                                    onDismissRequest = { showTrackMenu = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Play Next") },
                                        onClick = { showTrackMenu = false; onPlayNext(track) }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Add to Queue") },
                                        onClick = { showTrackMenu = false; onAddToQueue(track) }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Add to Playlist") },
                                        onClick = { showTrackMenu = false; onAddToPlaylist(track) }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Start Radio") },
                                        onClick = { showTrackMenu = false; onStartRadio(track) }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Audio Specs") },
                                        onClick = { showTrackMenu = false; onInspectTrack(track) }
                                    )
                                }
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
                                openQuickArtworkDialog()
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
            AlertDialog(
                onDismissRequest = { showArtworkDialog = false },
                containerColor = LiquidColors.SurfaceElevated,
                title = {
                    Text(
                        text = if (editablePlaylistId != null) "Change Playlist Artwork" else "Change Album Artwork",
                        color = LiquidColors.TextPrimary,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = detail.title,
                            style = MaterialTheme.typography.bodySmall,
                            color = LiquidColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = onlineSearchText,
                                onValueChange = { onlineSearchText = it },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                placeholder = { Text("Search cover art", style = MaterialTheme.typography.bodySmall) },
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = accentColor,
                                    unfocusedBorderColor = LiquidColors.GlassBorder,
                                    focusedTextColor = LiquidColors.TextPrimary,
                                    unfocusedTextColor = LiquidColors.TextPrimary
                                )
                            )
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(accentColor.copy(alpha = 0.16f))
                                    .clickable { runQuickOnlineSearch(onlineSearchText) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Search, contentDescription = "Search", tint = accentColor, modifier = Modifier.size(20.dp))
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedTextField(
                                value = directImageUrlText,
                                onValueChange = { directImageUrlText = it },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                placeholder = { Text("Or paste image link (https://...)", style = MaterialTheme.typography.bodySmall) },
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = accentColor,
                                    unfocusedBorderColor = LiquidColors.GlassBorder,
                                    focusedTextColor = LiquidColors.TextPrimary,
                                    unfocusedTextColor = LiquidColors.TextPrimary
                                )
                            )
                            TextButton(
                                enabled = directImageUrlText.trim().isNotEmpty() && !onlineLoading,
                                onClick = {
                                    val raw = directImageUrlText.trim()
                                    if (InputSanitizer.isSafePublicHttpsUrl(raw)) {
                                        applyQuickOnlineUrl(raw)
                                    } else {
                                        onlineError = "Please paste a valid public https:// image link."
                                    }
                                }
                            ) {
                                Text("Use Link", color = accentColor, fontWeight = FontWeight.Bold)
                            }
                        }

                        if (!onlineError.isNullOrBlank()) {
                            Text(
                                text = onlineError.orEmpty(),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFEF4444)
                            )
                        }

                        when {
                            onlineLoading -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(110.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(color = accentColor, modifier = Modifier.size(28.dp))
                                }
                            }
                            onlineCandidates.isEmpty() -> {
                                Text(
                                    text = "No online covers found. Try another search, paste an image link, or pick from Gallery.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LiquidColors.TextSecondary
                                )
                            }
                            else -> {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    onlineCandidates.take(6).chunked(3).forEach { rowItems ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            rowItems.forEach { candidate ->
                                                OnlineCoverPreviewTile(
                                                    candidate = candidate,
                                                    modifier = Modifier.weight(1f),
                                                    onSelect = { applyQuickOnlineUrl(candidate.artworkUrl) }
                                                )
                                            }
                                            repeat(3 - rowItems.size) {
                                                Spacer(Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = { galleryPickerLauncher.launch("image/*") }
                    ) {
                        Text("Pick from Gallery", color = accentColor)
                    }
                },
                dismissButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (hasCustomArtwork) {
                            TextButton(
                                onClick = {
                                    if (editablePlaylistId != null) {
                                        CoverArtFetcher.clearCustomPlaylistCover(context, editablePlaylistId)
                                        ArtworkRepository.notifyPlaylistCoverUpdated(editablePlaylistId)
                                    } else if (editableAlbumId != null) {
                                        CoverArtFetcher.clearCustomAlbumCover(context, editableAlbumId)
                                        ArtworkRepository.notifyAlbumCoverUpdated(editableAlbumId)
                                    }
                                    showArtworkDialog = false
                                    Toast.makeText(context, "Reset artwork for \"${detail.title}\"", Toast.LENGTH_SHORT).show()
                                }
                            ) {
                                Text("Reset", color = Color(0xFFEF4444))
                            }
                        }
                        TextButton(onClick = { showArtworkDialog = false }) {
                            Text("Close", color = LiquidColors.TextSecondary)
                        }
                    }
                }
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
