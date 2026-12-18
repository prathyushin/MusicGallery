package com.prathyushin.musicgallery.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.material.icons.rounded.Add
import com.prathyushin.musicgallery.ui.components.MusicGalleryIcons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.graphics.Path
import com.prathyushin.musicgallery.data.MusicGalleryDatabase
import com.prathyushin.musicgallery.playback.ShuffleMode
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Loop
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.zIndex
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.media3.common.Player
import com.prathyushin.musicgallery.data.AppCustomization
import com.prathyushin.musicgallery.data.LyricsRepository
import com.prathyushin.musicgallery.data.PlayerCoverStyle
import com.prathyushin.musicgallery.data.ScrubberStyle
import com.prathyushin.musicgallery.data.UiDesignStyle
import com.prathyushin.musicgallery.ui.glassplayer.GlassPlayerNowPlayingStage
import com.prathyushin.musicgallery.model.LyricLine
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.playback.AudioEffectsState
import com.prathyushin.musicgallery.ui.components.EqualizerSheetContent
import com.prathyushin.musicgallery.ui.LiquidColors
import com.prathyushin.musicgallery.ui.components.ArtworkPalette
import com.prathyushin.musicgallery.ui.components.ArtworkRepository
import com.prathyushin.musicgallery.ui.components.LiquidGlassContainer
import com.prathyushin.musicgallery.ui.components.TrackArtwork
import com.prathyushin.musicgallery.ui.components.formatDuration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.absoluteValue
import kotlin.math.sin

private enum class PlayerSheet { NONE, QUEUE, LYRICS, EQ }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingScreen(
    queueTracks: List<Track>,
    currentIndex: Int,
    track: Track,
    playing: Boolean,
    positionMs: Long,
    durationMs: Long,
    playbackSpeed: Float = 1.0f,
    abLoop: Pair<Long?, Long?> = null to null,
    shuffleEnabled: Boolean,
    shuffleMode: ShuffleMode = if (shuffleEnabled) ShuffleMode.SHUFFLE else ShuffleMode.OFF,
    repeatMode: Int,
    sleepTimerRemainingMs: Long?,
    sleepSongsRemaining: Int? = null,
    isFavorite: Boolean,
    palette: ArtworkPalette,
    customization: AppCustomization = AppCustomization(),
    audioEffects: AudioEffectsState,
    onToggleEqEnabled: (Boolean) -> Unit,
    onSelectEqPreset: (Int) -> Unit,
    onEqBandLevelChange: (Int, Int) -> Unit,
    onBassBoostChange: (Int) -> Unit,
    onVirtualizerChange: (Int) -> Unit,
    onCrossfadeChange: (Int) -> Unit,
    onClose: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleFavorite: () -> Unit,
    onPageSelected: (Int) -> Unit,
    similarTracks: List<Track> = emptyList(),
    onStartRadio: (Track) -> Unit = {},
    onQueueSimilarTrack: (Track) -> Unit = {},
    onMoveQueueItem: (Int, Int) -> Unit,
    onRemoveQueueItem: (Int) -> Unit,
    onChangeSpeedPitch: (Float, Float) -> Unit = { _, _ -> },
    onToggleAbLoop: () -> Unit = {},
    onClearAbLoop: () -> Unit = {},
    onSetSleepTimer: (Int) -> Unit,
    onSetSleepAfterSongs: (Int) -> Unit = {},
    onCancelSleepTimer: () -> Unit,
    onSaveQueueAsPlaylist: ((String, List<Long>) -> Unit)? = null,
    onClearUpcomingQueue: (() -> Unit)? = null,
    onOpenArtist: ((String) -> Unit)? = null,
    onOpenAlbum: ((String) -> Unit)? = null
) {
    if (queueTracks.isEmpty()) return

    val context = LocalContext.current
    val safeIndex = currentIndex.coerceIn(0, queueTracks.lastIndex)
    val pagerState = rememberPagerState(initialPage = safeIndex, pageCount = { queueTracks.size })
    var activeSheet by remember { mutableStateOf(PlayerSheet.NONE) }
    var showTimerDialog by remember { mutableStateOf(false) }
    var backdropBitmap by remember(track.id) { mutableStateOf<Bitmap?>(null) }
    var lyrics by remember(track.id) { mutableStateOf<List<LyricLine>>(emptyList()) }
    var lyricsSource by remember(track.id) { mutableStateOf("None") }
    var lyricsLoading by remember(track.id) { mutableStateOf(false) }
    var lyricOffsetMs by remember(track.id) { mutableStateOf(0L) }
    var carMode by remember { mutableStateOf(false) }
    var songNotes by remember(track.id) { mutableStateOf<List<MusicGalleryDatabase.SongNote>>(emptyList()) }
    var showPinNoteDialog by remember { mutableStateOf(false) }
    var noteDraft by remember { mutableStateOf("") }
    var showSaveQueueDialog by remember { mutableStateOf(false) }
    var queuePlaylistDraft by remember { mutableStateOf("") }

    LaunchedEffect(track.id) {
        songNotes = withContext(Dispatchers.IO) {
            val db = MusicGalleryDatabase(context.applicationContext)
            try { db.getSongNotes(track.id) } finally { db.close() }
        }
    }
    val uiScope = rememberCoroutineScope()

    val effectiveDuration = if (durationMs > 0L) durationMs else track.durationMs.coerceAtLeast(1L)
    val progress = (positionMs.toFloat() / effectiveDuration.toFloat()).coerceIn(0f, 1f)

    LaunchedEffect(track.id) {
        backdropBitmap = ArtworkRepository.loadBitmap(context, track, 300)
        lyricsLoading = true
        val res = LyricsRepository.loadLyrics(context, track, allowOnline = true)
        lyrics = res.lines
        lyricsSource = res.source
        lyricsLoading = false
    }

    LaunchedEffect(pagerState.settledPage) {
        val page = pagerState.settledPage
        if (page in queueTracks.indices && queueTracks[page].id != track.id) {
            onPageSelected(page)
        }
    }

    LaunchedEffect(track.id, queueTracks.size) {
        val targetPage = queueTracks.indexOfFirst { it.id == track.id }
        if (targetPage >= 0 && pagerState.currentPage != targetPage) {
            pagerState.scrollToPage(targetPage)
        }
    }

    Box(Modifier.fillMaxSize().background(LiquidColors.Background)) {
        if (customization.uiDesignStyle == UiDesignStyle.GLASS_PLAYER) {
            GlassPlayerNowPlayingStage(
                track = track,
                playing = playing,
                positionMs = positionMs,
                durationMs = effectiveDuration,
                isFavorite = isFavorite,
                palette = palette,
                onClose = onClose,
                onPlayPause = onPlayPause,
                onNext = onNext,
                onPrevious = onPrevious,
                onSeekTo = onSeekTo,
                onToggleFavorite = onToggleFavorite,
                onOpenQueue = { activeSheet = PlayerSheet.QUEUE },
                onOpenEq = { activeSheet = PlayerSheet.EQ },
                modifier = Modifier.fillMaxSize().zIndex(5f)
            )
        } else if (customization.uiDesignStyle == UiDesignStyle.MUSIC_UI) {
            MusicUiNowPlayingStage(
                track = track,
                playing = playing,
                positionMs = positionMs,
                durationMs = effectiveDuration,
                isFavorite = isFavorite,
                palette = palette,
                onClose = onClose,
                onPlayPause = onPlayPause,
                onNext = onNext,
                onPrevious = onPrevious,
                onSeekTo = onSeekTo,
                onToggleFavorite = onToggleFavorite,
                onOpenQueue = { activeSheet = PlayerSheet.QUEUE },
                onOpenEq = { activeSheet = PlayerSheet.EQ },
                modifier = Modifier.fillMaxSize().zIndex(5f)
            )
        } else if (customization.uiDesignStyle == UiDesignStyle.GALLERY_STUDIO) {
            GalleryStudioNowPlayingStage(
                track = track,
                playing = playing,
                positionMs = positionMs,
                durationMs = effectiveDuration,
                isFavorite = isFavorite,
                palette = palette,
                onClose = onClose,
                onPlayPause = onPlayPause,
                onNext = onNext,
                onPrevious = onPrevious,
                onSeekTo = onSeekTo,
                onToggleFavorite = onToggleFavorite,
                onOpenQueue = { activeSheet = PlayerSheet.QUEUE },
                onOpenEq = { activeSheet = PlayerSheet.EQ },
                modifier = Modifier.fillMaxSize().zIndex(5f)
            )
        }
        if (backdropBitmap != null) {
            Image(
                bitmap = backdropBitmap!!.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(100.dp)
                    .graphicsLayer {
                        alpha = 0.50f
                        scaleX = 1.16f
                        scaleY = 1.16f
                    }
            )
        } else {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            listOf(palette.primaryGlow.copy(alpha = 0.35f), LiquidColors.Background)
                        )
                    )
            )
        }

        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Black.copy(alpha = 0.25f),
                            LiquidColors.Background.copy(alpha = 0.60f),
                            LiquidColors.Background.copy(alpha = 0.96f)
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onClose) {
                    Icon(Icons.Rounded.KeyboardArrowDown, "Close player", tint = LiquidColors.TextPrimary)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "NOW PLAYING",
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.2.sp),
                        color = LiquidColors.TextSecondary
                    )
                    if (sleepTimerRemainingMs != null) {
                        Text(
                            text = "Sleep in ${formatDuration(sleepTimerRemainingMs)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.accent
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { carMode = !carMode }) {
                        Icon(
                            imageVector = Icons.Rounded.DirectionsCar,
                            contentDescription = "Car / Workout Mode",
                            tint = if (carMode) palette.accent else LiquidColors.TextPrimary
                        )
                    }
                    IconButton(
                        onClick = {
                            uiScope.launch {
                                TrackCardRenderer.shareTrackOrLyricCard(
                                    context = context,
                                    track = track,
                                    accentColorArgb = palette.accent.toArgb()
                                )
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = "Share Story Card",
                            tint = LiquidColors.TextPrimary
                        )
                    }
                    IconButton(onClick = { showTimerDialog = true }) {
                        Icon(
                            imageVector = Icons.Rounded.Timer,
                            contentDescription = "Sleep timer",
                            tint = if (sleepTimerRemainingMs != null) palette.accent else LiquidColors.TextPrimary
                        )
                    }
                }
            }

            if (customization.playerCoverStyle == PlayerCoverStyle.SPATIAL_GLASS) {
                SpatialGlassNowPlayingBody(
                    queueTracks = queueTracks,
                    pagerState = pagerState,
                    track = track,
                    playing = playing,
                    progress = progress,
                    positionMs = positionMs,
                    effectiveDuration = effectiveDuration,
                    isFavorite = isFavorite,
                    palette = palette,
                    onPlayPause = onPlayPause,
                    onNext = onNext,
                    onPrevious = onPrevious,
                    onSeekTo = onSeekTo,
                    onToggleFavorite = onToggleFavorite,
                    onOpenLyrics = { activeSheet = PlayerSheet.LYRICS },
                    onOpenEq = { activeSheet = PlayerSheet.EQ },
                    onOpenQueue = { activeSheet = PlayerSheet.QUEUE }
                )
            } else {
            Spacer(Modifier.height(14.dp))

            HorizontalPager(
                state = pagerState,
                contentPadding = PaddingValues(horizontal = 38.dp),
                pageSpacing = 14.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(330.dp)
            ) { page ->
                val pageTrack = queueTracks[page]
                val pageOffset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                val absOffset = pageOffset.absoluteValue.coerceIn(0f, 1f)
                val scale = lerp(0.84f, 1f, 1f - absOffset)
                val alpha = lerp(0.45f, 1f, 1f - absOffset)
                val rotationY = if (customization.playerCoverStyle == PlayerCoverStyle.COVER_FLOW) (pageOffset * 22f).coerceIn(-22f, 22f) else 0f

                if (customization.playerCoverStyle == PlayerCoverStyle.VINYL_DISC) {
                    VinylSpinCover(
                        track = pageTrack,
                        playing = playing && pageTrack.id == track.id,
                        accentColor = palette.accent,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                this.alpha = alpha
                            }
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                this.alpha = alpha
                                this.rotationY = rotationY
                                cameraDistance = 16f * density
                            }
                            .clip(RoundedCornerShape(30.dp))
                            .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(30.dp))
                    ) {
                        TrackArtwork(
                            track = pageTrack,
                            size = 330.dp,
                            cornerRadius = 30.dp,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            LiveBeatVisualizerStrip(
                trackId = track.id,
                playing = playing,
                accentColor = palette.accent,
                modifier = Modifier.fillMaxWidth().height(18.dp)
            )
            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = LiquidColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = track.artist,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (onOpenArtist != null) palette.accent.copy(alpha = 0.92f) else LiquidColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .let { m -> if (onOpenArtist != null) m.clickable { onOpenArtist(track.artist) } else m }
                        )
                        Text(
                            text = " · ",
                            style = MaterialTheme.typography.bodyMedium,
                            color = LiquidColors.TextSecondary
                        )
                        Text(
                            text = track.album,
                            style = MaterialTheme.typography.bodyMedium,
                            color = LiquidColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .let { m -> if (onOpenAlbum != null) m.clickable { onOpenAlbum(track.album) } else m }
                        )
                    }
                }
                IconButton(onClick = { showPinNoteDialog = true }) {
                    Icon(
                        imageVector = Icons.Rounded.BookmarkAdd,
                        contentDescription = "Pin memory note at timestamp",
                        tint = if (songNotes.isNotEmpty()) palette.accent else LiquidColors.TextSecondary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = "Favorite",
                        tint = if (isFavorite) LiquidColors.CrimsonGlow else LiquidColors.TextPrimary,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            val activeNote = remember(songNotes, positionMs) {
                songNotes.firstOrNull { kotlin.math.abs(it.timestampMs - positionMs) <= 4_500L }
            }
            if (activeNote != null) {
                LiquidGlassContainer(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    shape = RoundedCornerShape(16.dp),
                    tint = palette.accent.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = "✦ ${formatDuration(activeNote.timestampMs)} · ${activeNote.note}",
                        color = LiquidColors.TextPrimary,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            } else if (lyrics.isNotEmpty()) {
                val previewPos = (positionMs + lyricOffsetMs).coerceAtLeast(0L)
                val previewIdx = lyrics.indexOfLast { it.timestampMs <= previewPos }.coerceAtLeast(0)
                val currentLine = lyrics.getOrNull(previewIdx)?.text.orEmpty()
                val nextLine = lyrics.getOrNull(previewIdx + 1)?.text.orEmpty()
                if (currentLine.isNotBlank()) {
                    LiquidGlassContainer(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                            .clickable { activeSheet = PlayerSheet.LYRICS },
                        shape = RoundedCornerShape(16.dp),
                        tint = Color(0x6614141A)
                    ) {
                        Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                            Text(
                                text = currentLine,
                                color = palette.accent,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (nextLine.isNotBlank()) {
                                Text(
                                    text = nextLine,
                                    color = LiquidColors.TextSecondary.copy(alpha = 0.72f),
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            val isLiveRadioStream = track.album.equals("Live Radio", ignoreCase = true) ||
                track.folderName.equals("Live Radio", ignoreCase = true) ||
                (track.durationMs <= 0L && (track.contentUri?.startsWith("http") == true || track.contentUri?.startsWith("mg://radio/") == true))

            if (isLiveRadioStream) {
                LiquidGlassContainer(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    tint = palette.accent.copy(alpha = 0.14f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = "Live radio stream",
                                tint = palette.accent,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "LIVE RADIO STREAM",
                                color = palette.accent,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                        Text(
                            text = formatDuration(positionMs),
                            color = LiquidColors.TextSecondary,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            } else {
                when (customization.scrubberStyle) {
                    ScrubberStyle.WAVEFORM -> {
                        WaveformScrubber(
                            trackId = track.id,
                            progress = progress,
                            activeColor = palette.accent,
                            onSeekFraction = { fraction ->
                                onSeekTo((fraction * effectiveDuration).toLong())
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp)
                        )
                    }
                    ScrubberStyle.WAVY -> {
                        ExpressiveWavyScrubber(
                            progress = progress,
                            playing = playing,
                            activeColor = palette.accent,
                            onSeekFraction = { fraction ->
                                onSeekTo((fraction * effectiveDuration).toLong())
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(40.dp)
                        )
                    }
                    ScrubberStyle.SMOOTH_BAR -> {
                        Slider(
                            value = progress,
                            onValueChange = { frac -> onSeekTo((frac * effectiveDuration).toLong()) },
                            colors = SliderDefaults.colors(
                                thumbColor = palette.accent,
                                activeTrackColor = palette.accent,
                                inactiveTrackColor = Color.White.copy(alpha = 0.18f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        formatDuration(positionMs),
                        color = LiquidColors.TextSecondary,
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum")
                    )
                    Text(
                        formatDuration(effectiveDuration),
                        color = LiquidColors.TextSecondary,
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum")
                    )
                }
            }

            Spacer(Modifier.weight(1f))

            LiquidGlassContainer(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(34.dp),
                tint = Color(0xB814141A)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onToggleShuffle) {
                        Box(contentAlignment = Alignment.TopEnd) {
                            Icon(
                                imageVector = if (shuffleMode == ShuffleMode.SMART_SHUFFLE) MusicGalleryIcons.SmartQueue else Icons.Rounded.Shuffle,
                                contentDescription = when (shuffleMode) {
                                    ShuffleMode.OFF -> "Shuffle off"
                                    ShuffleMode.SHUFFLE -> "Shuffle on"
                                    ShuffleMode.SMART_SHUFFLE -> "Smart Shuffle on"
                                },
                                tint = if (shuffleMode != ShuffleMode.OFF) palette.accent else LiquidColors.TextSecondary
                            )
                        }
                    }
                    IconButton(onClick = onPrevious) {
                        Icon(
                            imageVector = Icons.Rounded.SkipPrevious,
                            contentDescription = "Previous",
                            tint = LiquidColors.TextPrimary,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(66.dp)
                            .clip(CircleShape)
                            .background(palette.accent)
                            .clickable(onClick = onPlayPause),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = "Play or pause",
                            tint = LiquidColors.Background,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                    IconButton(onClick = onNext) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = "Next",
                            tint = LiquidColors.TextPrimary,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                    IconButton(onClick = onCycleRepeat) {
                        val icon = if (repeatMode == Player.REPEAT_MODE_ONE) {
                            Icons.Rounded.RepeatOne
                        } else {
                            Icons.Rounded.Repeat
                        }
                        Icon(
                            imageVector = icon,
                            contentDescription = "Repeat",
                            tint = if (repeatMode != Player.REPEAT_MODE_OFF) palette.accent else LiquidColors.TextSecondary
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val speedPresets = listOf(
                    Triple("0.85x Slowed", 0.85f, 0.90f),
                    Triple("1.0x", 1.0f, 1.0f),
                    Triple("1.15x", 1.15f, 1.04f)
                )
                speedPresets.forEach { (label, spd, pitch) ->
                    val selected = kotlin.math.abs(playbackSpeed - spd) < 0.03f
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (selected) palette.accent else Color.White.copy(alpha = 0.08f))
                            .clickable { onChangeSpeedPitch(spd, pitch) }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = label,
                            color = if (selected) Color.Black else LiquidColors.TextSecondary,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                val (loopA, loopB) = abLoop
                val loopLabel = when {
                    loopA != null && loopB != null -> "A-B On"
                    loopA != null -> "Set B"
                    else -> "A-B Loop"
                }
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (loopA != null) palette.accent.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.08f))
                        .clickable { onToggleAbLoop() }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Loop,
                        contentDescription = "A-B Loop",
                        tint = if (loopA != null) palette.accent else LiquidColors.TextSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = loopLabel,
                        color = if (loopA != null) palette.accent else LiquidColors.TextSecondary,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                LiquidGlassContainer(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clickable { activeSheet = PlayerSheet.LYRICS },
                    shape = RoundedCornerShape(22.dp)
                ) {
                    Row(
                        Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Lyrics, null, tint = LiquidColors.TextPrimary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Lyrics", color = LiquidColors.TextPrimary, style = MaterialTheme.typography.labelLarge)
                    }
                }

                LiquidGlassContainer(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clickable { activeSheet = PlayerSheet.EQ },
                    shape = RoundedCornerShape(22.dp)
                ) {
                    Row(
                        Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Rounded.GraphicEq,
                            null,
                            tint = if (audioEffects.enabled || audioEffects.crossfadeSeconds > 0) palette.accent else LiquidColors.TextPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("EQ", color = LiquidColors.TextPrimary, style = MaterialTheme.typography.labelLarge)
                    }
                }

                LiquidGlassContainer(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clickable { activeSheet = PlayerSheet.QUEUE },
                    shape = RoundedCornerShape(22.dp)
                ) {
                    Row(
                        Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.QueueMusic, null, tint = LiquidColors.TextPrimary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Queue (${queueTracks.size})", color = LiquidColors.TextPrimary, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            }
        }

        if (carMode) {
            CarWorkoutOverlay(
                track = track,
                playing = playing,
                isFavorite = isFavorite,
                accentColor = palette.accent,
                onExit = { carMode = false },
                onPrevious = onPrevious,
                onPlayPause = onPlayPause,
                onNext = onNext,
                onToggleFavorite = onToggleFavorite
            )
        }
    }

    if (activeSheet == PlayerSheet.QUEUE) {
        ModalBottomSheet(
            onDismissRequest = { activeSheet = PlayerSheet.NONE },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = Color(0xFF141419)
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Up Next (${queueTracks.size})",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = LiquidColors.TextPrimary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (onSaveQueueAsPlaylist != null && queueTracks.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    queuePlaylistDraft = "${track.title} Queue"
                                    showSaveQueueDialog = true
                                },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(Icons.Rounded.PlaylistAdd, "Save queue as playlist", tint = palette.accent)
                            }
                        }
                        if (onClearUpcomingQueue != null && queueTracks.size > 1) {
                            IconButton(
                                onClick = onClearUpcomingQueue,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(Icons.Rounded.DeleteSweep, "Clear upcoming queue", tint = LiquidColors.TextSecondary)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().height(420.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    itemsIndexed(queueTracks, key = { idx, item -> "${item.id}-$idx" }) { index, item ->
                        val isCurrent = index == safeIndex
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (isCurrent) Color.White.copy(alpha = 0.08f) else Color.Transparent)
                                .clickable { onPageSelected(index) }
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TrackArtwork(track = item, size = 46.dp, cornerRadius = 12.dp)
                            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                Text(
                                    text = item.title,
                                    color = if (isCurrent) palette.accent else LiquidColors.TextPrimary,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = item.artist,
                                    color = LiquidColors.TextSecondary,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (index > 0) {
                                IconButton(onClick = { onMoveQueueItem(index, index - 1) }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Rounded.ArrowUpward, "Move up", tint = LiquidColors.TextSecondary, modifier = Modifier.size(18.dp))
                                }
                            }
                            if (index < queueTracks.lastIndex) {
                                IconButton(onClick = { onMoveQueueItem(index, index + 1) }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Rounded.ArrowDownward, "Move down", tint = LiquidColors.TextSecondary, modifier = Modifier.size(18.dp))
                                }
                            }
                            if (queueTracks.size > 1) {
                                IconButton(onClick = { onRemoveQueueItem(index) }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Rounded.Close, "Remove", tint = LiquidColors.TextSecondary, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                    val queueIdSet = queueTracks.map { it.id }.toSet()
                    val filteredSimilar = similarTracks.filter { it.id !in queueIdSet }.take(8)
                    if (filteredSimilar.isNotEmpty()) {
                        item {
                            Spacer(Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Similar to this track",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = palette.accent
                                )
                                Row(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(palette.accent.copy(alpha = 0.18f))
                                        .clickable { onStartRadio(track) }
                                        .padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.Radio, null, tint = palette.accent, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Start Radio", color = palette.accent, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                        itemsIndexed(filteredSimilar, key = { _, item -> "sim-${item.id}" }) { _, sim ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { onQueueSimilarTrack(sim) }
                                    .padding(horizontal = 8.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TrackArtwork(track = sim, size = 44.dp, cornerRadius = 12.dp)
                                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                    Text(
                                        text = sim.title,
                                        color = LiquidColors.TextPrimary,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = sim.artist,
                                        color = LiquidColors.TextSecondary,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(onClick = { onQueueSimilarTrack(sim) }, modifier = Modifier.size(34.dp)) {
                                    Icon(Icons.Rounded.Add, "Add to queue", tint = palette.accent, modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (activeSheet == PlayerSheet.LYRICS) {
        val listState = rememberLazyListState()
        val adjustedPos = (positionMs + lyricOffsetMs).coerceAtLeast(0L)
        val activeLineIndex = remember(lyrics, adjustedPos) {
            lyrics.indexOfLast { it.timestampMs <= adjustedPos }
        }
        LaunchedEffect(activeLineIndex) {
            if (activeLineIndex >= 0) {
                listState.animateScrollToItem(activeLineIndex)
            }
        }

        ModalBottomSheet(
            onDismissRequest = { activeSheet = PlayerSheet.NONE },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = Color(0xFF141419)
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Lyrics",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = LiquidColors.TextPrimary
                        )
                        Text(
                            text = if (lyricsLoading) "Searching LRCLIB…" else lyricsSource,
                            style = MaterialTheme.typography.labelSmall,
                            color = LiquidColors.TextSecondary
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.10f))
                                .clickable { lyricOffsetMs -= 500L }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text("-0.5s", color = LiquidColors.TextPrimary, style = MaterialTheme.typography.labelSmall)
                        }
                        Text(
                            text = "${if (lyricOffsetMs >= 0) "+" else ""}${lyricOffsetMs / 1000f}s",
                            color = palette.accent,
                            style = MaterialTheme.typography.labelSmall
                        )
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.10f))
                                .clickable { lyricOffsetMs += 500L }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text("+0.5s", color = LiquidColors.TextPrimary, style = MaterialTheme.typography.labelSmall)
                        }
                        IconButton(
                            onClick = {
                                uiScope.launch {
                                    lyricsLoading = true
                                    val res = LyricsRepository.loadLyrics(context, track, allowOnline = true)
                                    lyrics = res.lines
                                    lyricsSource = res.source
                                    lyricsLoading = false
                                }
                            },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.Rounded.Refresh, "Fetch online lyrics", tint = palette.accent, modifier = Modifier.size(18.dp))
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                if (lyrics.isEmpty()) {
                    Box(Modifier.fillMaxWidth().height(260.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = if (lyricsLoading) {
                                "Fetching synced lyrics from LRCLIB…"
                            } else {
                                "No local .lrc or online lyrics found for this track.\nTap refresh when online or place a .lrc file next to the audio."
                            },
                            color = LiquidColors.TextSecondary,
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxWidth().height(420.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        contentPadding = PaddingValues(bottom = 32.dp)
                    ) {
                        itemsIndexed(lyrics) { idx, line ->
                            val isActive = idx == activeLineIndex
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSeekTo((line.timestampMs - lyricOffsetMs).coerceAtLeast(0L)) },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = line.text,
                                    color = if (isActive) palette.accent else LiquidColors.TextSecondary.copy(alpha = 0.72f),
                                    style = if (isActive) {
                                        MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                                    } else {
                                        MaterialTheme.typography.titleMedium
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = {
                                        uiScope.launch {
                                            TrackCardRenderer.shareTrackOrLyricCard(
                                                context = context,
                                                track = track,
                                                accentColorArgb = palette.accent.toArgb(),
                                                lyricQuote = line.text
                                            )
                                        }
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Share,
                                        contentDescription = "Share lyric card",
                                        tint = LiquidColors.TextSecondary.copy(alpha = 0.65f),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (activeSheet == PlayerSheet.EQ) {
        ModalBottomSheet(
            onDismissRequest = { activeSheet = PlayerSheet.NONE },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = Color(0xFF141419)
        ) {
            EqualizerSheetContent(
                state = audioEffects,
                accentColor = palette.accent,
                onToggleEnabled = onToggleEqEnabled,
                onSelectPreset = onSelectEqPreset,
                onBandLevelChange = onEqBandLevelChange,
                onBassBoostChange = onBassBoostChange,
                onVirtualizerChange = onVirtualizerChange,
                onCrossfadeChange = onCrossfadeChange
            )
        }
    }

    if (showTimerDialog) {
        val presets = listOf(15, 30, 45, 60)
        AlertDialog(
            onDismissRequest = { showTimerDialog = false },
            title = { Text("Sleep Timer") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    presets.forEach { mins ->
                        TextButton(
                            onClick = {
                                onSetSleepTimer(mins)
                                showTimerDialog = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("$mins minutes", modifier = Modifier.fillMaxWidth())
                        }
                    }
                    Text(
                        text = "Or stop after songs",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = LiquidColors.TextSecondary,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1, 3, 5).forEach { count ->
                            TextButton(
                                onClick = {
                                    onSetSleepAfterSongs(count)
                                    showTimerDialog = false
                                }
                            ) {
                                Text("$count ${if (count == 1) "song" else "songs"}")
                            }
                        }
                    }
                    if (sleepTimerRemainingMs != null || sleepSongsRemaining != null) {
                        TextButton(
                            onClick = {
                                onCancelSleepTimer()
                                showTimerDialog = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            val label = if (sleepSongsRemaining != null) {
                                "Cancel ($sleepSongsRemaining songs left)"
                            } else "Cancel timer"
                            Text(label, color = LiquidColors.CrimsonGlow, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showTimerDialog = false }) { Text("Close") }
            }
        )
    }

    if (showPinNoteDialog) {
        AlertDialog(
            onDismissRequest = { showPinNoteDialog = false },
            title = { Text("Pin Song Memory (${formatDuration(positionMs)})") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = noteDraft,
                        onValueChange = { noteDraft = it },
                        placeholder = { Text("e.g., Wait for the guitar solo…") },
                        singleLine = false,
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (songNotes.isNotEmpty()) {
                        Text(
                            text = "${songNotes.size} saved moment(s) on this track",
                            style = MaterialTheme.typography.labelSmall,
                            color = LiquidColors.TextSecondary
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val textToSave = noteDraft.trim()
                        if (textToSave.isNotEmpty()) {
                            val ts = positionMs
                            uiScope.launch {
                                val updated = withContext(Dispatchers.IO) {
                                    val db = MusicGalleryDatabase(context.applicationContext)
                                    try {
                                        db.addSongNote(track.id, ts, textToSave)
                                        db.getSongNotes(track.id)
                                    } finally {
                                        db.close()
                                    }
                                }
                                songNotes = updated
                            }
                            noteDraft = ""
                        }
                        showPinNoteDialog = false
                    }
                ) { Text("Pin Moment") }
            },
            dismissButton = {
                TextButton(onClick = { showPinNoteDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showSaveQueueDialog && onSaveQueueAsPlaylist != null) {
        AlertDialog(
            onDismissRequest = { showSaveQueueDialog = false },
            title = { Text("Save Queue as Playlist") },
            text = {
                OutlinedTextField(
                    value = queuePlaylistDraft,
                    onValueChange = { queuePlaylistDraft = it },
                    placeholder = { Text("Playlist name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val clean = queuePlaylistDraft.trim().ifBlank { "${track.title} Queue" }
                        onSaveQueueAsPlaylist(clean, queueTracks.map { it.id })
                        showSaveQueueDialog = false
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showSaveQueueDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ExpressiveWavyScrubber(
    progress: Float,
    playing: Boolean,
    activeColor: Color,
    onSeekFraction: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "wavyScrubber")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * kotlin.math.PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(1500, easing = LinearEasing), RepeatMode.Restart),
        label = "wavePhase"
    )
    val amplitude = if (playing) 5.5f else 0.6f
    Canvas(
        modifier = modifier
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    onSeekFraction((offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f))
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    onSeekFraction((change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f))
                }
            }
    ) {
        val midY = size.height / 2f
        val splitX = size.width * progress.coerceIn(0f, 1f)
        val activePath = Path()
        val stepPx = 4f
        var x = 0f
        var started = false
        while (x <= splitX) {
            val y = midY + sin((x * 0.055f) - phase) * amplitude
            if (!started) { activePath.moveTo(x, y); started = true } else { activePath.lineTo(x, y) }
            x += stepPx
        }
        drawLine(
            color = Color.White.copy(alpha = 0.20f),
            start = Offset(splitX, midY),
            end = Offset(size.width, midY),
            strokeWidth = 4.dp.toPx(),
            cap = StrokeCap.Round
        )
        if (started) {
            drawPath(
                path = activePath,
                color = activeColor,
                style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
            )
        }
        drawCircle(color = activeColor, radius = 7.dp.toPx(), center = Offset(splitX, midY))
    }
}

@Composable
private fun WaveformScrubber(
    trackId: Long,
    progress: Float,
    activeColor: Color,
    onSeekFraction: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val barCount = 46
    val bars = remember(trackId) {
        List(barCount) { i ->
            val seed = ((trackId.toInt() xor (i * 31)) and 0xFF) / 255f
            val wave = (sin(i * 0.48 + (trackId % 7)) * 0.35 + 0.5).toFloat()
            (0.22f + (seed * 0.45f + wave * 0.33f)).coerceIn(0.18f, 1f)
        }
    }
    var dragFraction by remember { mutableFloatStateOf(-1f) }
    val displayProgress = if (dragFraction >= 0f) dragFraction else progress

    Canvas(
        modifier = modifier
            .pointerInput(trackId) {
                detectTapGestures { offset ->
                    val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                    onSeekFraction(frac)
                }
            }
            .pointerInput(trackId) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        if (dragFraction >= 0f) {
                            onSeekFraction(dragFraction)
                            dragFraction = -1f
                        }
                    },
                    onDragCancel = { dragFraction = -1f },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        dragFraction = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                    }
                )
            }
    ) {
        val gap = 4.dp.toPx()
        val barWidth = ((size.width - gap * (barCount - 1)) / barCount).coerceAtLeast(2f)
        val centerY = size.height / 2f

        bars.forEachIndexed { index, amplitude ->
            val barFrac = index.toFloat() / barCount.toFloat()
            val played = barFrac <= displayProgress
            val barHeight = (size.height * amplitude).coerceAtLeast(6f)
            val left = index * (barWidth + gap)
            drawRoundRect(
                color = if (played) activeColor else Color.White.copy(alpha = 0.22f),
                topLeft = Offset(left, centerY - barHeight / 2f),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}


@Composable
private fun androidx.compose.foundation.layout.ColumnScope.SpatialGlassNowPlayingBody(
    queueTracks: List<Track>,
    pagerState: androidx.compose.foundation.pager.PagerState,
    track: Track,
    playing: Boolean,
    progress: Float,
    positionMs: Long,
    effectiveDuration: Long,
    isFavorite: Boolean,
    palette: ArtworkPalette,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenEq: () -> Unit,
    onOpenQueue: () -> Unit
) {
    Spacer(Modifier.weight(0.6f))

    // 3D Fanned Spatial Glass Carousel
    HorizontalPager(
        state = pagerState,
        beyondViewportPageCount = 2,
        contentPadding = PaddingValues(horizontal = 54.dp),
        pageSpacing = (-22).dp,
        modifier = Modifier
            .fillMaxWidth()
            .height(378.dp)
    ) { page ->
        val pageTrack = queueTracks[page]
        val pageOffset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
        val absOffset = pageOffset.absoluteValue.coerceIn(0f, 2f)
        val clamped = absOffset.coerceIn(0f, 1f)
        val scale = lerp(0.80f, 1f, 1f - clamped)
        val alpha = lerp(0.62f, 1f, 1f - clamped)
        val rotationY = (pageOffset * 26f).coerceIn(-34f, 34f)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(2f - absOffset)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    this.alpha = alpha
                    this.rotationY = rotationY
                    cameraDistance = 14f * density
                }
                .clip(RoundedCornerShape(30.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.20f),
                            Color(0xFF1A181F).copy(alpha = 0.72f)
                        )
                    )
                )
                .border(1.2.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(30.dp))
                .padding(10.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                TrackArtwork(
                    track = pageTrack,
                    size = 264.dp,
                    cornerRadius = 22.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    text = pageTrack.artist,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = pageTrack.title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.75f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
                Spacer(Modifier.height(10.dp))
            }
        }
    }

    Spacer(Modifier.weight(0.5f))

    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp)) {
        Slider(
            value = progress,
            onValueChange = { frac -> onSeekTo((frac * effectiveDuration).toLong()) },
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = Color.White,
                inactiveTrackColor = Color.White.copy(alpha = 0.24f)
            ),
            modifier = Modifier.fillMaxWidth().height(26.dp)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(formatDuration(positionMs), color = Color.White.copy(alpha = 0.72f), style = MaterialTheme.typography.labelSmall)
            Text(formatDuration(effectiveDuration), color = Color.White.copy(alpha = 0.72f), style = MaterialTheme.typography.labelSmall)
        }
    }

    Spacer(Modifier.height(12.dp))

    // Floating Spatial Glass Control Dock Pill
    LiquidGlassContainer(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp),
        shape = RoundedCornerShape(36.dp),
        tint = Color(0x661C1A22)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xCC0F0F14))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(22.dp))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TrackArtwork(track = track, size = 38.dp, cornerRadius = 10.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = track.artist,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = onToggleFavorite, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = "Favorite",
                            tint = if (isFavorite) LiquidColors.CrimsonGlow else Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth(progress.coerceIn(0f, 1f))
                        .height(2.5.dp)
                        .background(palette.accent)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onPrevious, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Rounded.SkipPrevious, "Previous", tint = Color.White, modifier = Modifier.size(26.dp))
                }
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .clickable(onClick = onPlayPause),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = "Play or pause",
                        tint = Color.Black,
                        modifier = Modifier.size(26.dp)
                    )
                }
                IconButton(onClick = onNext, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Rounded.SkipNext, "Next", tint = Color.White, modifier = Modifier.size(26.dp))
                }
                IconButton(onClick = onOpenLyrics, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Rounded.Lyrics, "Lyrics", tint = Color.White.copy(alpha = 0.88f), modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = onOpenEq, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Rounded.Tune, "Equalizer", tint = Color.White.copy(alpha = 0.88f), modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = onOpenQueue, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Rounded.QueueMusic, "Queue", tint = Color.White.copy(alpha = 0.88f), modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}


@Composable
private fun CarWorkoutOverlay(
    track: Track,
    playing: Boolean,
    isFavorite: Boolean,
    accentColor: Color,
    onExit: () -> Unit,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF07070A))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "CAR & WORKOUT MODE",
                style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 0.2.sp, fontWeight = FontWeight.Bold),
                color = accentColor
            )
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.14f))
                    .clickable(onClick = onExit)
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text("Exit", color = Color.White, fontWeight = FontWeight.Bold)
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = track.artist,
                style = MaterialTheme.typography.titleLarge,
                color = Color.White.copy(alpha = 0.72f),
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(18.dp), modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(112.dp)
                    .clip(RoundedCornerShape(32.dp))
                    .background(accentColor)
                    .clickable(onClick = onPlayPause),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = "Play or pause",
                    tint = Color.Black,
                    modifier = Modifier.size(60.dp)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(92.dp)
                        .clip(RoundedCornerShape(28.dp))
                        .background(Color.White.copy(alpha = 0.12f))
                        .clickable(onClick = onPrevious),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.SkipPrevious, "Previous", tint = Color.White, modifier = Modifier.size(48.dp))
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(92.dp)
                        .clip(RoundedCornerShape(28.dp))
                        .background(Color.White.copy(alpha = 0.12f))
                        .clickable(onClick = onNext),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.SkipNext, "Next", tint = Color.White, modifier = Modifier.size(48.dp))
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(if (isFavorite) accentColor.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.08f))
                    .clickable(onClick = onToggleFavorite),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = "Favorite",
                        tint = if (isFavorite) accentColor else Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = if (isFavorite) "Favorited" else "Add to Favorites",
                        color = if (isFavorite) accentColor else Color.White,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
        }
    }
}


@Composable
private fun VinylSpinCover(
    track: Track,
    playing: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "vinylSpin")
    val spinAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(7500, easing = LinearEasing), RepeatMode.Restart),
        label = "vinylAngle"
    )
    val armAngle by animateFloatAsState(
        targetValue = if (playing) 22f else 0f,
        animationSpec = tween(420),
        label = "tonearm"
    )
    val effectiveSpin = if (playing) spinAngle else 0f

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .size(292.dp)
                .graphicsLayer { rotationZ = effectiveSpin },
            contentAlignment = Alignment.Center
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val r = size.minDimension / 2f
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(Color(0xFF23232D), Color(0xFF0E0E13), Color(0xFF1A1A22))
                    ),
                    radius = r
                )
                for (ring in 1..6) {
                    drawCircle(
                        color = Color.White.copy(alpha = 0.08f),
                        radius = r * (0.48f + ring * 0.075f),
                        style = Stroke(width = 1.2f)
                    )
                }
                drawCircle(
                    color = accentColor.copy(alpha = 0.25f),
                    radius = r * 0.99f,
                    style = Stroke(width = 2.5f)
                )
            }
            TrackArtwork(
                track = track,
                size = 132.dp,
                cornerRadius = 66.dp,
                modifier = Modifier
                    .clip(CircleShape)
                    .border(2.dp, Color.White.copy(alpha = 0.35f), CircleShape)
            )
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF0B0B10))
                    .border(2.dp, Color.White.copy(alpha = 0.45f), CircleShape)
            )
        }

        // Sleek tonearm indicator on top-right
        Canvas(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 12.dp, end = 18.dp)
                .size(90.dp)
                .graphicsLayer {
                    rotationZ = armAngle
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.78f, 0.16f)
                }
        ) {
            val pivot = Offset(size.width * 0.78f, size.height * 0.16f)
            val tip = Offset(size.width * 0.22f, size.height * 0.85f)
            drawCircle(color = Color.White.copy(alpha = 0.75f), radius = 8.dp.toPx(), center = pivot)
            drawLine(
                color = Color.White.copy(alpha = 0.85f),
                start = pivot,
                end = tip,
                strokeWidth = 4.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawCircle(color = accentColor, radius = 5.dp.toPx(), center = tip)
        }
    }
}

@Composable
private fun LiveBeatVisualizerStrip(
    trackId: Long,
    playing: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "beatViz")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2).toFloat(),
        animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart),
        label = "beatPhase"
    )
    Canvas(modifier = modifier) {
        val barCount = 28
        val gap = size.width / barCount
        val barWidth = (gap * 0.52f).coerceAtLeast(2.dp.toPx())
        for (i in 0 until barCount) {
            val seed = ((trackId * 17 + i * 31) % 100) / 100f
            val wave = if (playing) {
                0.28f + 0.72f * kotlin.math.abs(kotlin.math.sin(phase + i * 0.48f + seed * 3f))
            } else {
                0.18f + 0.14f * seed
            }
            val barH = size.height * wave
            val x = i * gap + (gap - barWidth) / 2f
            val y = (size.height - barH) / 2f
            drawLine(
                color = accentColor.copy(alpha = if (playing) 0.78f else 0.30f),
                start = Offset(x, y),
                end = Offset(x, y + barH),
                strokeWidth = barWidth,
                cap = StrokeCap.Round
            )
        }
    }
}
