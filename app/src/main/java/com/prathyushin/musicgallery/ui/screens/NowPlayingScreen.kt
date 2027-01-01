package com.prathyushin.musicgallery.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.platform.LocalDensity
import com.prathyushin.musicgallery.model.TrackSource
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.ui.draw.shadow
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.Verified
import com.prathyushin.musicgallery.ui.components.FindCleanOriginalSheet
import com.prathyushin.musicgallery.ui.components.MusicGalleryIcons
import com.prathyushin.musicgallery.ui.components.MusicVideoCompanionSheet
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Undo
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
import androidx.compose.material.icons.rounded.Image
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
import androidx.compose.runtime.collectAsState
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
import com.prathyushin.musicgallery.playback.QueueHealthHelper
import com.prathyushin.musicgallery.playback.DetectedAudioOutput
import com.prathyushin.musicgallery.playback.DeviceAudioProfile
import com.prathyushin.musicgallery.ui.components.AudioOutputProfileSheet
import com.prathyushin.musicgallery.playback.AudioEffectsState
import com.prathyushin.musicgallery.ui.components.EqualizerSheetContent
import com.prathyushin.musicgallery.ui.LiquidColors
import com.prathyushin.musicgallery.ui.components.ArtworkPalette
import com.prathyushin.musicgallery.ui.components.ArtworkRepository
import com.prathyushin.musicgallery.ui.components.GlassActionRow
import com.prathyushin.musicgallery.ui.components.ImmersiveFullBleedArtworkLayer
import com.prathyushin.musicgallery.ui.components.ImmersiveLowerThirdHeader
import com.prathyushin.musicgallery.ui.components.formatMonoMetadataFooter
import com.prathyushin.musicgallery.ui.components.resolveMonoContrastTokens
import com.prathyushin.musicgallery.ui.components.LiquidGlassContainer
import com.prathyushin.musicgallery.ui.components.Material3MediaScrubber
import com.prathyushin.musicgallery.ui.components.TrackArtwork
import com.prathyushin.musicgallery.ui.components.TrackBadgeRow
import com.prathyushin.musicgallery.ui.components.formatDuration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.absoluteValue
import kotlin.math.sin

private enum class PlayerSheet { NONE, QUEUE, LYRICS, EQ, TOOLS, VIDEO_COMPANION, CLEAN_ORIGINAL }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingScreen(
    showAudioInfo: Boolean = true,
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
    localLibraryTracks: List<Track> = emptyList(),
    onPlayReplacementTrack: ((Track) -> Unit)? = null,
    onPageSelected: (Int) -> Unit,
    similarTracks: List<Track> = emptyList(),
    onStartRadio: (Track) -> Unit = {},
    onChangeArtwork: (Track) -> Unit = {},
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
    canUndoQueue: Boolean = false,
    onUndoQueueChange: (() -> Unit)? = null,
    onDeduplicateQueue: (() -> Unit)? = null,
    onOpenArtist: ((String) -> Unit)? = null,
    onOpenAlbum: ((String) -> Unit)? = null,
    audioOutput: DetectedAudioOutput? = null,
    audioOutputProfile: DeviceAudioProfile? = null,
    onUpdateAudioOutputProfile: ((DetectedAudioOutput, DeviceAudioProfile) -> Unit)? = null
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
    var lyricOffsetMs by remember(track.id) { mutableStateOf(com.prathyushin.musicgallery.data.LyricsOffsetStore.getOffsetMs(context, track)) }
    var carMode by remember { mutableStateOf(false) }
    var showOutputSheet by remember { mutableStateOf(false) }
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

    fun isSameTrack(a: Track, b: Track): Boolean {
        if (a.id == b.id) return true
        if (a.stableTrackKey.isNotBlank() && a.stableTrackKey == b.stableTrackKey) return true
        if (!a.contentUri.isNullOrBlank() && a.contentUri == b.contentUri) return true
        return false
    }

    var pagerReadyForSwipes by remember { mutableStateOf(false) }
    LaunchedEffect(pagerState.settledPage) {
        val page = pagerState.settledPage
        if (!pagerReadyForSwipes) {
            pagerReadyForSwipes = true
            return@LaunchedEffect
        }
        if (page in queueTracks.indices && !isSameTrack(queueTracks[page], track)) {
            onPageSelected(page)
        }
    }

    LaunchedEffect(track.id, track.stableTrackKey, queueTracks.size) {
        val targetPage = queueTracks.indexOfFirst { isSameTrack(it, track) }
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
                shuffleEnabled = shuffleEnabled,
                onToggleShuffle = onToggleShuffle,
                onOpenMore = { activeSheet = PlayerSheet.TOOLS },
                audioOutput = audioOutput,
                onOpenAudioOutput = if (audioOutput != null) { { showOutputSheet = true } } else null,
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

        val useMonoImmersive = customization.uiDesignStyle == UiDesignStyle.LIQUID_GLASS &&
            customization.playerCoverStyle != PlayerCoverStyle.SPATIAL_GLASS &&
            customization.playerCoverStyle != PlayerCoverStyle.VINYL_DISC

        val hasActiveTool = carMode ||
            kotlin.math.abs(playbackSpeed - 1.0f) > 0.02f ||
            abLoop.first != null ||
            songNotes.isNotEmpty() ||
            audioEffects.enabled ||
            sleepTimerRemainingMs != null ||
            repeatMode != Player.REPEAT_MODE_OFF

        if (useMonoImmersive) {
            val monoContrast = remember(palette) { resolveMonoContrastTokens(palette) }
            val metadataFooter = remember(track.id, track.album, track.albumId, track.year, localLibraryTracks.size, queueTracks.size) {
                formatMonoMetadataFooter(
                    track = track,
                    albumTracks = localLibraryTracks,
                    queueTracks = queueTracks
                )
            }
            val isLiveRadioStream = track.album.equals("Live Radio", ignoreCase = true) ||
                track.folderName.equals("Live Radio", ignoreCase = true) ||
                (track.durationMs <= 0L && (track.contentUri?.startsWith("http") == true || track.contentUri?.startsWith("mg://radio/") == true))

            ImmersiveFullBleedArtworkLayer(
                queueTracks = queueTracks,
                pagerState = pagerState,
                playing = playing,
                palette = palette,
                contrast = monoContrast,
                onPrevious = onPrevious,
                onNext = onNext,
                onTogglePlayPause = onPlayPause,
                modifier = Modifier.fillMaxSize()
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Minimal floating top bar: dismiss glass circle + active status pill only when needed
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.24f))
                            .border(0.75.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                            .clickable(onClick = onClose),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Close player",
                            tint = Color.White.copy(alpha = 0.92f),
                            modifier = Modifier.size(26.dp)
                        )
                    }

                    val statusSubtitle = when {
                        sleepTimerRemainingMs != null -> "Sleep · ${formatDuration(sleepTimerRemainingMs)}"
                        abLoop.first != null && abLoop.second != null -> "A-B Loop"
                        kotlin.math.abs(playbackSpeed - 1.0f) > 0.02f -> String.format("%.2fx", playbackSpeed)
                        else -> null
                    }
                    if (statusSubtitle != null) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.34f))
                                .border(0.75.dp, monoContrast.accent.copy(alpha = 0.45f), CircleShape)
                                .clickable { activeSheet = PlayerSheet.TOOLS }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = statusSubtitle,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = monoContrast.accent,
                                maxLines = 1
                            )
                        }
                    } else {
                        Spacer(Modifier.size(44.dp))
                    }
                }

                // Push composition cleanly into the lower third so upper artwork remains pure & unobstructed
                Spacer(Modifier.weight(1f))

                // Bold lower-third title & artist
                ImmersiveLowerThirdHeader(
                    track = track,
                    contrast = monoContrast,
                    onOpenArtist = onOpenArtist
                )

                // Whisper-quiet active note or synced lyric line only when present
                val activeNote = remember(songNotes, positionMs) {
                    songNotes.firstOrNull { kotlin.math.abs(it.timestampMs - positionMs) <= 4_500L }
                }
                if (activeNote != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "${formatDuration(activeNote.timestampMs)} · ${activeNote.note}",
                        color = monoContrast.accent,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(monoContrast.accent.copy(alpha = 0.14f))
                            .padding(horizontal = 14.dp, vertical = 5.dp)
                    )
                } else if (lyrics.isNotEmpty()) {
                    val previewPos = (positionMs + lyricOffsetMs).coerceAtLeast(0L)
                    val previewIdx = lyrics.indexOfLast { it.timestampMs <= previewPos }.coerceAtLeast(0)
                    val currentLine = lyrics.getOrNull(previewIdx)?.text.orEmpty()
                    if (currentLine.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = currentLine,
                            color = Color.White.copy(alpha = 0.68f),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Normal),
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { activeSheet = PlayerSheet.LYRICS }
                                .padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }
                }

                Spacer(Modifier.height(18.dp))

                // Clean minimal scrubber
                if (isLiveRadioStream) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.09f))
                            .border(0.75.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(monoContrast.accent)
                        )
                        Text(
                            text = "LIVE · ${formatDuration(positionMs)}",
                            color = Color.White.copy(alpha = 0.86f),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 1.0.sp,
                                fontFeatureSettings = "tnum"
                            )
                        )
                    }
                } else {
                    when (customization.scrubberStyle) {
                        ScrubberStyle.MATERIAL_3 -> {
                            Material3MediaScrubber(
                                value = progress,
                                playing = playing,
                                activeColor = Color.White,
                                inactiveColor = Color.White.copy(alpha = 0.24f),
                                onValueChange = { fraction ->
                                    onSeekTo((fraction * effectiveDuration).toLong())
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        ScrubberStyle.WAVEFORM -> {
                            WaveformScrubber(
                                trackId = track.id,
                                progress = progress,
                                activeColor = Color.White,
                                onSeekFraction = { fraction -> onSeekTo((fraction * effectiveDuration).toLong()) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(28.dp)
                            )
                        }
                        ScrubberStyle.WAVY -> {
                            ExpressiveWavyScrubber(
                                progress = progress,
                                playing = playing,
                                activeColor = Color.White,
                                onSeekFraction = { fraction -> onSeekTo((fraction * effectiveDuration).toLong()) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(30.dp)
                            )
                        }
                        ScrubberStyle.SMOOTH_BAR -> {
                            var dragFraction by remember(track.id) { mutableStateOf<Float?>(null) }
                            val displayFraction = dragFraction ?: progress
                            Slider(
                                value = displayFraction,
                                onValueChange = { frac -> dragFraction = frac },
                                onValueChangeFinished = {
                                    dragFraction?.let { frac -> onSeekTo((frac * effectiveDuration).toLong()) }
                                    dragFraction = null
                                },
                                colors = SliderDefaults.colors(
                                    thumbColor = Color.White,
                                    activeTrackColor = Color.White,
                                    inactiveTrackColor = Color.White.copy(alpha = 0.22f)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = formatDuration(positionMs),
                            color = Color.White.copy(alpha = 0.52f),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                fontFeatureSettings = "tnum"
                            )
                        )
                        Text(
                            text = formatDuration(effectiveDuration),
                            color = Color.White.copy(alpha = 0.52f),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                fontFeatureSettings = "tnum"
                            )
                        )
                    }
                }

                Spacer(Modifier.height(22.dp))

                // 5-button Liquid Glass circular action row
                GlassActionRow(
                    playing = playing,
                    shuffleMode = shuffleMode,
                    isFavorite = isFavorite,
                    hasActiveTool = hasActiveTool,
                    contrast = monoContrast,
                    onToggleShuffle = onToggleShuffle,
                    onToggleFavorite = onToggleFavorite,
                    onPinNote = { showPinNoteDialog = true },
                    onPlayPause = onPlayPause,
                    onOpenQueue = { activeSheet = PlayerSheet.QUEUE },
                    onOpenMore = { activeSheet = PlayerSheet.TOOLS }
                )

                Spacer(Modifier.height(22.dp))

                // Minimal uppercase metadata footer
                Text(
                    text = metadataFooter,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 1.4.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    color = monoContrast.footerColor,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .padding(bottom = 14.dp)
                        .let { m ->
                            if (onOpenAlbum != null && track.album.isNotBlank()) {
                                m.clickable { onOpenAlbum(track.album) }
                            } else {
                                m
                            }
                        }
                )
            }
        } else {
        if (backdropBitmap != null) {
            // Full-bleed atmospheric artwork wash that softly melts into the glass transport dock
            Image(
                bitmap = backdropBitmap!!.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(72.dp)
                    .graphicsLayer {
                        alpha = 0.68f
                        scaleX = 1.22f
                        scaleY = 1.22f
                    }
            )
            // Soft upper full-bleed artwork header halo
            Image(
                bitmap = backdropBitmap!!.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.56f)
                    .align(Alignment.TopCenter)
                    .blur(18.dp)
                    .graphicsLayer {
                        alpha = 0.34f
                        scaleX = 1.08f
                        scaleY = 1.08f
                    }
            )
        } else {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            listOf(palette.primaryGlow.copy(alpha = 0.46f), LiquidColors.Background)
                        )
                    )
            )
        }

        // Palette-tinted soft vertical scrim melting into the dark glass dock
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to Color.Black.copy(alpha = 0.26f),
                            0.36f to palette.primaryGlow.copy(alpha = 0.16f),
                            0.64f to Color(0xFF090B10).copy(alpha = 0.78f),
                            0.84f to Color(0xFF07080C).copy(alpha = 0.94f),
                            1.0f to Color(0xFF050609).copy(alpha = 0.99f)
                        )
                    )
                )
        )


        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Subtle centered drag handle
            Box(
                modifier = Modifier
                    .padding(top = 6.dp, bottom = 4.dp)
                    .width(36.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.24f))
            )

            // Minimal 3-slot flagship header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Close player",
                        tint = Color.White.copy(alpha = 0.90f),
                        modifier = Modifier.size(28.dp)
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp)
                        .let { m -> if (onOpenAlbum != null && track.album.isNotBlank()) m.clickable { onOpenAlbum(track.album) } else m },
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = track.album.ifBlank { "Now Playing" },
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.2.sp
                        ),
                        color = Color.White.copy(alpha = 0.82f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val statusSubtitle = when {
                        sleepTimerRemainingMs != null -> "Sleep · ${formatDuration(sleepTimerRemainingMs)}"
                        abLoop.first != null && abLoop.second != null -> "A-B Loop On"
                        kotlin.math.abs(playbackSpeed - 1.0f) > 0.02f -> String.format("%.2fx Speed", playbackSpeed)
                        else -> null
                    }
                    if (statusSubtitle != null) {
                        Text(
                            text = statusSubtitle,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Medium,
                                fontFeatureSettings = "tnum"
                            ),
                            color = palette.accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                IconButton(
                    onClick = { activeSheet = PlayerSheet.TOOLS },
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.TopEnd) {
                        Icon(
                            imageVector = Icons.Rounded.MoreHoriz,
                            contentDescription = "Playback options",
                            tint = Color.White.copy(alpha = 0.90f),
                            modifier = Modifier.size(24.dp)
                        )
                        if (hasActiveTool) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(palette.accent)
                            )
                        }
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
                Spacer(Modifier.weight(0.55f))

                // Hero 1:1 square artwork with breathing spring physics (zero horizontal crop)
                val playScale by animateFloatAsState(
                    targetValue = if (playing) 1f else 0.92f,
                    animationSpec = spring(dampingRatio = 0.78f, stiffness = 360f),
                    label = "artworkBreathScale"
                )
                BoxWithConstraints(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    val squareSize = minOf(maxWidth, 340.dp)
                    HorizontalPager(
                        state = pagerState,
                        contentPadding = PaddingValues(horizontal = ((maxWidth - squareSize) / 2).coerceAtLeast(0.dp)),
                        pageSpacing = 20.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(squareSize)
                    ) { page ->
                        val pageTrack = queueTracks[page]
                        val pageOffset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                        val absOffset = pageOffset.absoluteValue.coerceIn(0f, 1f)
                        val pagerScale = lerp(0.86f, 1f, 1f - absOffset)
                        val effectiveScale = if (pageTrack.id == track.id) pagerScale * playScale else pagerScale * 0.92f
                        val alpha = lerp(0.45f, 1f, 1f - absOffset)
                        val rotationY = if (customization.playerCoverStyle == PlayerCoverStyle.COVER_FLOW) {
                            (pageOffset * 20f).coerceIn(-20f, 20f)
                        } else 0f

                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            if (customization.playerCoverStyle == PlayerCoverStyle.VINYL_DISC) {
                                VinylSpinCover(
                                    track = pageTrack,
                                    playing = playing && pageTrack.id == track.id,
                                    accentColor = palette.accent,
                                    modifier = Modifier
                                        .size(squareSize)
                                        .aspectRatio(1f)
                                        .graphicsLayer {
                                            scaleX = effectiveScale
                                            scaleY = effectiveScale
                                            this.alpha = alpha
                                        }
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(squareSize)
                                        .aspectRatio(1f)
                                        .graphicsLayer {
                                            scaleX = effectiveScale
                                            scaleY = effectiveScale
                                            this.alpha = alpha
                                            this.rotationY = rotationY
                                            cameraDistance = 16f * density
                                        }
                                        .shadow(
                                            elevation = if (playing && pageTrack.id == track.id) 24.dp else 10.dp,
                                            shape = RoundedCornerShape(22.dp),
                                            ambientColor = Color.Black,
                                            spotColor = Color.Black
                                        )
                                        .clip(RoundedCornerShape(22.dp))
                                        .border(0.75.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(22.dp))
                                ) {
                                    TrackArtwork(
                                        track = pageTrack,
                                        size = squareSize,
                                        cornerRadius = 22.dp,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.weight(0.65f))

                // Editorial Track Metadata + Favorite Heart
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AnimatedContent(
                        targetState = track,
                        transitionSpec = {
                            (fadeIn(tween(220)) + slideInVertically(tween(220)) { it / 4 }) togetherWith
                                (fadeOut(tween(160)) + slideOutVertically(tween(160)) { -it / 4 })
                        },
                        modifier = Modifier.weight(1f),
                        label = "nowPlayingMeta"
                    ) { t ->
                        Column {
                            Text(
                                text = t.title,
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 22.sp,
                                    lineHeight = 28.sp
                                ),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = t.artist,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Normal
                                ),
                                color = Color.White.copy(alpha = 0.68f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.let { m ->
                                    if (onOpenArtist != null) m.clickable { onOpenArtist(t.artist) } else m
                                }
                            )
                        }
                    }

                    Spacer(Modifier.width(8.dp))
                    val heartScale by animateFloatAsState(
                        targetValue = if (isFavorite) 1.08f else 1f,
                        animationSpec = spring(dampingRatio = 0.55f, stiffness = 500f),
                        label = "favHeartScale"
                    )
                    IconButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = "Favorite",
                            tint = if (isFavorite) LiquidColors.CrimsonGlow else Color.White.copy(alpha = 0.85f),
                            modifier = Modifier
                                .size(26.dp)
                                .graphicsLayer {
                                    scaleX = heartScale
                                    scaleY = heartScale
                                }
                        )
                    }
                }

                // Subtle single-line note or synced lyric whisper (only when present)
                val activeNote = remember(songNotes, positionMs) {
                    songNotes.firstOrNull { kotlin.math.abs(it.timestampMs - positionMs) <= 4_500L }
                }
                if (activeNote != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "${formatDuration(activeNote.timestampMs)} · ${activeNote.note}",
                        color = palette.accent,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.accent.copy(alpha = 0.12f))
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                } else if (lyrics.isNotEmpty()) {
                    val previewPos = (positionMs + lyricOffsetMs).coerceAtLeast(0L)
                    val previewIdx = lyrics.indexOfLast { it.timestampMs <= previewPos }.coerceAtLeast(0)
                    val currentLine = lyrics.getOrNull(previewIdx)?.text.orEmpty()
                    if (currentLine.isNotBlank()) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = currentLine,
                            color = Color.White.copy(alpha = 0.78f),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.White.copy(alpha = 0.06f))
                                .clickable { activeSheet = PlayerSheet.LYRICS }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }

                Spacer(Modifier.height(22.dp))

                // Single clean scrubber (zero competing beat visualizer)
                val isLiveRadioStream = track.album.equals("Live Radio", ignoreCase = true) ||
                    track.folderName.equals("Live Radio", ignoreCase = true) ||
                    (track.durationMs <= 0L && (track.contentUri?.startsWith("http") == true || track.contentUri?.startsWith("mg://radio/") == true))

                if (isLiveRadioStream) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.07f))
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(palette.accent)
                            )
                            Text(
                                text = "LIVE RADIO",
                                color = Color.White.copy(alpha = 0.90f),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.8.sp
                                )
                            )
                        }
                        Text(
                            text = formatDuration(positionMs),
                            color = Color.White.copy(alpha = 0.62f),
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum")
                        )
                    }
                } else {
                    when (customization.scrubberStyle) {
                        ScrubberStyle.MATERIAL_3 -> {
                            Material3MediaScrubber(
                                value = progress,
                                playing = playing,
                                activeColor = Color.White,
                                inactiveColor = Color.White.copy(alpha = 0.24f),
                                onValueChange = { fraction ->
                                    onSeekTo((fraction * effectiveDuration).toLong())
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        ScrubberStyle.WAVEFORM -> {
                            WaveformScrubber(
                                trackId = track.id,
                                progress = progress,
                                activeColor = Color.White,
                                onSeekFraction = { fraction ->
                                    onSeekTo((fraction * effectiveDuration).toLong())
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(32.dp)
                            )
                        }
                        ScrubberStyle.WAVY -> {
                            ExpressiveWavyScrubber(
                                progress = progress,
                                playing = playing,
                                activeColor = Color.White,
                                onSeekFraction = { fraction ->
                                    onSeekTo((fraction * effectiveDuration).toLong())
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(34.dp)
                            )
                        }
                        ScrubberStyle.SMOOTH_BAR -> {
                            var dragFraction by remember(track.id) { mutableStateOf<Float?>(null) }
                            val displayFraction = dragFraction ?: progress
                            Slider(
                                value = displayFraction,
                                onValueChange = { frac -> dragFraction = frac },
                                onValueChangeFinished = {
                                    dragFraction?.let { frac -> onSeekTo((frac * effectiveDuration).toLong()) }
                                    dragFraction = null
                                },
                                colors = SliderDefaults.colors(
                                    thumbColor = Color.White,
                                    activeTrackColor = Color.White,
                                    inactiveTrackColor = Color.White.copy(alpha = 0.20f)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = formatDuration(positionMs),
                            color = Color.White.copy(alpha = 0.56f),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 12.sp,
                                fontFeatureSettings = "tnum"
                            )
                        )
                        Text(
                            text = formatDuration(effectiveDuration),
                            color = Color.White.copy(alpha = 0.56f),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 12.sp,
                                fontFeatureSettings = "tnum"
                            )
                        )
                    }
                }

                Spacer(Modifier.weight(0.55f))

                // Open-air flagship transport controls (zero heavy dark box)
                val playBtnScale by animateFloatAsState(
                    targetValue = if (playing) 1f else 0.94f,
                    animationSpec = spring(dampingRatio = 0.65f, stiffness = 420f),
                    label = "playButtonScale"
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onToggleShuffle,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = if (shuffleMode == ShuffleMode.SMART_SHUFFLE) MusicGalleryIcons.SmartQueue else Icons.Rounded.Shuffle,
                                contentDescription = when (shuffleMode) {
                                    ShuffleMode.OFF -> "Shuffle off"
                                    ShuffleMode.SHUFFLE -> "Shuffle on"
                                    ShuffleMode.SMART_SHUFFLE -> "Smart Shuffle on"
                                },
                                tint = if (shuffleMode != ShuffleMode.OFF) palette.accent else Color.White.copy(alpha = 0.52f),
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(Modifier.height(3.dp))
                            Box(
                                modifier = Modifier
                                    .size(4.dp)
                                    .clip(CircleShape)
                                    .background(if (shuffleMode != ShuffleMode.OFF) palette.accent else Color.Transparent)
                            )
                        }
                    }

                    IconButton(
                        onClick = onPrevious,
                        modifier = Modifier.size(54.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipPrevious,
                            contentDescription = "Previous",
                            tint = Color.White,
                            modifier = Modifier.size(36.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(68.dp)
                            .graphicsLayer {
                                scaleX = playBtnScale
                                scaleY = playBtnScale
                            }
                            .shadow(
                                elevation = 12.dp,
                                shape = CircleShape,
                                ambientColor = Color.Black,
                                spotColor = Color.Black
                            )
                            .clip(CircleShape)
                            .background(Color.White)
                            .clickable(onClick = onPlayPause),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (playing) "Pause" else "Play",
                            tint = Color(0xFF0A0B10),
                            modifier = Modifier.size(34.dp)
                        )
                    }

                    IconButton(
                        onClick = onNext,
                        modifier = Modifier.size(54.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = "Next",
                            tint = Color.White,
                            modifier = Modifier.size(36.dp)
                        )
                    }

                    IconButton(
                        onClick = onCycleRepeat,
                        modifier = Modifier.size(48.dp)
                    ) {
                        val icon = if (repeatMode == Player.REPEAT_MODE_ONE) {
                            Icons.Rounded.RepeatOne
                        } else {
                            Icons.Rounded.Repeat
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = icon,
                                contentDescription = "Repeat",
                                tint = if (repeatMode != Player.REPEAT_MODE_OFF) palette.accent else Color.White.copy(alpha = 0.52f),
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(Modifier.height(3.dp))
                            Box(
                                modifier = Modifier
                                    .size(4.dp)
                                    .clip(CircleShape)
                                    .background(if (repeatMode != Player.REPEAT_MODE_OFF) palette.accent else Color.Transparent)
                            )
                        }
                    }
                }

                val liveAudioStats by com.prathyushin.musicgallery.playback.PlaybackTelemetryBus.liveAudioStats.collectAsState()
                val activeAudioStats = liveAudioStats
                if (showAudioInfo && activeAudioStats != null) {
                    Spacer(Modifier.height(10.dp))
                    com.prathyushin.musicgallery.ui.components.StatsForNerdsPanel(
                        stats = activeAudioStats,
                        accentColor = palette.accent
                    )
                }

                Spacer(Modifier.weight(0.55f))

                // Single clean, non-wrapping 4-item bottom utility bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 14.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    NowPlayingUtilityItem(
                        icon = Icons.Rounded.Lyrics,
                        label = "Lyrics",
                        active = lyrics.isNotEmpty(),
                        accentColor = Color.White,
                        onClick = { activeSheet = PlayerSheet.LYRICS }
                    )
                    NowPlayingUtilityItem(
                        icon = Icons.Rounded.SmartDisplay,
                        label = "Video",
                        active = activeSheet == PlayerSheet.VIDEO_COMPANION,
                        accentColor = palette.accent,
                        onClick = { activeSheet = PlayerSheet.VIDEO_COMPANION }
                    )
                    NowPlayingUtilityItem(
                        icon = Icons.Rounded.GraphicEq,
                        label = "EQ",
                        active = audioEffects.enabled || audioEffects.crossfadeSeconds > 0,
                        accentColor = palette.accent,
                        onClick = { activeSheet = PlayerSheet.EQ }
                    )
                    NowPlayingUtilityItem(
                        icon = Icons.Rounded.Timer,
                        label = if (sleepTimerRemainingMs != null) formatDuration(sleepTimerRemainingMs) else "Timer",
                        active = sleepTimerRemainingMs != null,
                        accentColor = palette.accent,
                        onClick = { showTimerDialog = true }
                    )
                    NowPlayingUtilityItem(
                        icon = Icons.Rounded.QueueMusic,
                        label = "Queue (${queueTracks.size})",
                        active = false,
                        accentColor = Color.White,
                        onClick = { activeSheet = PlayerSheet.QUEUE }
                    )
                }
            }
        }

        }

        if (showOutputSheet && audioOutput != null && audioOutputProfile != null && onUpdateAudioOutputProfile != null) {
            AudioOutputProfileSheet(
                output = audioOutput,
                profile = audioOutputProfile,
                accentColor = palette.accent,
                onDismiss = { showOutputSheet = false },
                onSelectCategory = { newCat ->
                    onUpdateAudioOutputProfile(
                        audioOutput.copy(category = newCat, isUserTagged = true),
                        audioOutputProfile.copy(customCategory = newCat)
                    )
                },
                onSelectEqPreset = { preset ->
                    val presetIdx = audioEffects.presetNames.indexOfFirst { it.equals(preset, ignoreCase = true) }
                    if (presetIdx >= 0) onSelectEqPreset(presetIdx)
                    onUpdateAudioOutputProfile(
                        audioOutput,
                        audioOutputProfile.copy(eqPresetName = preset)
                    )
                },
                onToggleAutoResume = { enabled ->
                    onUpdateAudioOutputProfile(
                        audioOutput,
                        audioOutputProfile.copy(autoResumeOnConnect = enabled)
                    )
                },
                onOpenCarMode = { carMode = true },
                currentTrack = track
            )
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

    if (activeSheet == PlayerSheet.TOOLS) {
        ModalBottomSheet(
            onDismissRequest = { activeSheet = PlayerSheet.NONE },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = Color(0xFF14151B)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 22.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = "Playback Tools",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = Color.White
                )

                // Quick-access utilities (Lyrics, Video, EQ, Timer, Repeat)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    NowPlayingUtilityItem(
                        icon = Icons.Rounded.Lyrics,
                        label = "Lyrics",
                        active = lyrics.isNotEmpty(),
                        accentColor = Color.White,
                        onClick = { activeSheet = PlayerSheet.LYRICS }
                    )
                    NowPlayingUtilityItem(
                        icon = Icons.Rounded.SmartDisplay,
                        label = "Video",
                        active = false,
                        accentColor = palette.accent,
                        onClick = { activeSheet = PlayerSheet.VIDEO_COMPANION }
                    )
                    NowPlayingUtilityItem(
                        icon = Icons.Rounded.GraphicEq,
                        label = "EQ",
                        active = audioEffects.enabled || audioEffects.crossfadeSeconds > 0,
                        accentColor = palette.accent,
                        onClick = { activeSheet = PlayerSheet.EQ }
                    )
                    NowPlayingUtilityItem(
                        icon = Icons.Rounded.Timer,
                        label = if (sleepTimerRemainingMs != null) formatDuration(sleepTimerRemainingMs) else "Timer",
                        active = sleepTimerRemainingMs != null,
                        accentColor = palette.accent,
                        onClick = {
                            activeSheet = PlayerSheet.NONE
                            showTimerDialog = true
                        }
                    )
                    NowPlayingUtilityItem(
                        icon = if (repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                        label = when (repeatMode) {
                            Player.REPEAT_MODE_ONE -> "Repeat 1"
                            Player.REPEAT_MODE_ALL -> "Repeat All"
                            else -> "Repeat"
                        },
                        active = repeatMode != Player.REPEAT_MODE_OFF,
                        accentColor = palette.accent,
                        onClick = onCycleRepeat
                    )
                }

                // Speed presets row
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Playback Speed",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.65f)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val speedPresets = listOf(
                            Triple("0.85x Slowed", 0.85f, 0.90f),
                            Triple("1.0x Normal", 1.0f, 1.0f),
                            Triple("1.15x Sped Up", 1.15f, 1.04f)
                        )
                        speedPresets.forEach { (label, spd, pitch) ->
                            val selected = kotlin.math.abs(playbackSpeed - spd) < 0.03f
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (selected) Color.White else Color.White.copy(alpha = 0.08f))
                                    .clickable { onChangeSpeedPitch(spd, pitch) },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    color = if (selected) Color(0xFF0A0B10) else Color.White.copy(alpha = 0.85f),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Action rows
                val (loopA, loopB) = abLoop
                val loopSubtitle = when {
                    loopA != null && loopB != null -> "${formatDuration(loopA)} – ${formatDuration(loopB)} (Active)"
                    loopA != null -> "Point A set at ${formatDuration(loopA)} · Tap to set B"
                    else -> "Repeat a section of this track"
                }
                NowPlayingToolRow(
                    icon = Icons.Rounded.Loop,
                    title = if (loopA != null && loopB != null) "Clear A-B Loop" else if (loopA != null) "Set Loop Point B" else "A-B Loop",
                    subtitle = loopSubtitle,
                    accent = if (loopA != null) palette.accent else Color.White,
                    onClick = {
                        if (loopA != null && loopB != null) onClearAbLoop() else onToggleAbLoop()
                    }
                )
                NowPlayingToolRow(
                    icon = Icons.Rounded.DirectionsCar,
                    title = if (carMode) "Exit Car / Workout Mode" else "Car / Workout Mode",
                    subtitle = "Large, glanceable controls for driving or training",
                    accent = if (carMode) palette.accent else Color.White,
                    onClick = {
                        carMode = !carMode
                        activeSheet = PlayerSheet.NONE
                    }
                )
                NowPlayingToolRow(
                    icon = Icons.Rounded.BookmarkAdd,
                    title = "Pin Memory Note",
                    subtitle = if (songNotes.isNotEmpty()) "${songNotes.size} note(s) pinned on this track" else "Save a note at ${formatDuration(positionMs)}",
                    accent = if (songNotes.isNotEmpty()) palette.accent else Color.White,
                    onClick = {
                        activeSheet = PlayerSheet.NONE
                        showPinNoteDialog = true
                    }
                )
                NowPlayingToolRow(
                    icon = Icons.Rounded.Image,
                    title = "Change Artwork",
                    subtitle = "Pick from gallery, search online, or paste a link",
                    accent = palette.accent,
                    onClick = {
                        activeSheet = PlayerSheet.NONE
                        onChangeArtwork(track)
                    }
                )
                NowPlayingToolRow(
                    icon = Icons.Rounded.Verified,
                    title = "Find Clean Original",
                    subtitle = "Match this song across local library & open catalogs",
                    accent = palette.accent,
                    onClick = { activeSheet = PlayerSheet.CLEAN_ORIGINAL }
                )
                NowPlayingToolRow(
                    icon = Icons.Rounded.Share,
                    title = "Share Story Card",
                    subtitle = "Export a styled artwork card for this song",
                    accent = Color.White,
                    onClick = {
                        activeSheet = PlayerSheet.NONE
                        uiScope.launch {
                            TrackCardRenderer.shareTrackOrLyricCard(
                                context = context,
                                track = track,
                                accentColorArgb = palette.accent.toArgb()
                            )
                        }
                    }
                )
                Spacer(Modifier.height(6.dp))
            }
        }
    }

    if (activeSheet == PlayerSheet.VIDEO_COMPANION) {
        ModalBottomSheet(
            onDismissRequest = { activeSheet = PlayerSheet.NONE },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = LiquidColors.SurfaceElevated
        ) {
            MusicVideoCompanionSheet(
                track = track,
                accentColor = palette.accent,
                onClose = { activeSheet = PlayerSheet.NONE }
            )
        }
    }

    if (activeSheet == PlayerSheet.CLEAN_ORIGINAL) {
        ModalBottomSheet(
            onDismissRequest = { activeSheet = PlayerSheet.NONE },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = LiquidColors.SurfaceElevated
        ) {
            FindCleanOriginalSheet(
                targetTrack = track,
                localLibrary = localLibraryTracks.ifEmpty { queueTracks },
                accentColor = palette.accent,
                onSelectOriginal = { replacement ->
                    onPlayReplacementTrack?.invoke(replacement)
                },
                onClose = { activeSheet = PlayerSheet.NONE }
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
                val remainingLabel = remember(queueTracks, safeIndex, positionMs) {
                    val remMs = QueueHealthHelper.computeRemainingDurationMs(queueTracks, safeIndex, positionMs)
                    QueueHealthHelper.formatRemainingDuration(remMs)
                }
                val duplicateCount = remember(queueTracks, safeIndex) {
                    QueueHealthHelper.findDuplicateIndices(queueTracks, safeIndex).size
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "Up Next (${queueTracks.size})",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = LiquidColors.TextPrimary
                        )
                        if (remainingLabel.isNotBlank()) {
                            Text(
                                text = remainingLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = LiquidColors.TextSecondary
                            )
                        }
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (canUndoQueue && onUndoQueueChange != null) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(palette.accent.copy(alpha = 0.20f))
                                    .clickable { onUndoQueueChange() }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Rounded.Undo, "Undo queue change", tint = palette.accent, modifier = Modifier.size(15.dp))
                                Text(
                                    text = "Undo",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = palette.accent
                                )
                            }
                        }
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
                if (duplicateCount > 0 && onDeduplicateQueue != null) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White.copy(alpha = 0.08f))
                            .clickable { onDeduplicateQueue() }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.FilterList, null, tint = palette.accent, modifier = Modifier.size(16.dp))
                        Text(
                            text = "Remove $duplicateCount duplicate${if (duplicateCount == 1) "" else "s"}",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = palette.accent
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                val rowHeightPx = with(LocalDensity.current) { 64.dp.toPx() }
                var draggingIndex by remember { mutableIntStateOf(-1) }
                var dragOffsetY by remember { mutableFloatStateOf(0f) }

                LazyColumn(
                    modifier = Modifier.fillMaxWidth().height(440.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    itemsIndexed(queueTracks, key = { idx, item -> "${item.id}-$idx" }) { index, item ->
                        val isCurrent = index == safeIndex
                        val isDragging = draggingIndex == index
                        val sourceLabel = remember(item.id, item.contentUri, item.source) {
                            when (val srcType = item.resolvedSource()) {
                                is TrackSource.LocalFile -> "Local"
                                is TrackSource.SelfHosted -> "Server"
                                is TrackSource.PluginStream -> srcType.pluginId.uppercase()
                                is TrackSource.OpenCatalog -> {
                                    val pid = srcType.providerId.lowercase()
                                    when {
                                        pid.contains("saavn") -> "JioSaavn"
                                        pid.contains("yt") || pid.contains("youtube") -> "YT"
                                        else -> "Open"
                                    }
                                }
                                is TrackSource.PodcastEpisodeSource -> "Podcast"
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .zIndex(if (isDragging) 2f else 0f)
                                .graphicsLayer {
                                    if (isDragging) {
                                        translationY = dragOffsetY.coerceIn(-rowHeightPx, rowHeightPx)
                                        scaleX = 1.02f
                                        scaleY = 1.02f
                                    }
                                }
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    when {
                                        isDragging -> palette.accent.copy(alpha = 0.16f)
                                        isCurrent -> Color.White.copy(alpha = 0.08f)
                                        else -> Color.Transparent
                                    }
                                )
                                .border(
                                    width = if (isDragging) 1.dp else 0.dp,
                                    color = if (isDragging) palette.accent.copy(alpha = 0.55f) else Color.Transparent,
                                    shape = RoundedCornerShape(16.dp)
                                )
                                .clickable { onPageSelected(index) }
                                .padding(horizontal = 6.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (queueTracks.size > 1) {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .pointerInput(index, queueTracks.size) {
                                            detectVerticalDragGestures(
                                                onDragStart = {
                                                    draggingIndex = index
                                                    dragOffsetY = 0f
                                                },
                                                onDragEnd = {
                                                    draggingIndex = -1
                                                    dragOffsetY = 0f
                                                },
                                                onDragCancel = {
                                                    draggingIndex = -1
                                                    dragOffsetY = 0f
                                                },
                                                onVerticalDrag = { change, dragAmount ->
                                                    change.consume()
                                                    val cur = draggingIndex
                                                    if (cur < 0) return@detectVerticalDragGestures
                                                    dragOffsetY += dragAmount
                                                    if (dragOffsetY > rowHeightPx * 0.65f && cur < queueTracks.lastIndex) {
                                                        onMoveQueueItem(cur, cur + 1)
                                                        draggingIndex = cur + 1
                                                        dragOffsetY = 0f
                                                    } else if (dragOffsetY < -rowHeightPx * 0.65f && cur > 0) {
                                                        onMoveQueueItem(cur, cur - 1)
                                                        draggingIndex = cur - 1
                                                        dragOffsetY = 0f
                                                    }
                                                }
                                            )
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DragHandle,
                                        contentDescription = "Drag to reorder",
                                        tint = if (isDragging) palette.accent else LiquidColors.TextSecondary.copy(alpha = 0.65f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            TrackArtwork(track = item, size = 46.dp, cornerRadius = 12.dp)
                            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                                Text(
                                    text = item.title,
                                    color = if (isCurrent) palette.accent else LiquidColors.TextPrimary,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = item.artist,
                                        color = LiquidColors.TextSecondary,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(Color.White.copy(alpha = 0.08f))
                                            .padding(horizontal = 6.dp, vertical = 1.dp)
                                    ) {
                                        Text(
                                            text = sourceLabel,
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                            color = LiquidColors.TextSecondary
                                        )
                                    }
                                }
                            }
                            if (index > 0) {
                                IconButton(onClick = { onMoveQueueItem(index, index - 1) }, modifier = Modifier.size(30.dp)) {
                                    Icon(Icons.Rounded.ArrowUpward, "Move up", tint = LiquidColors.TextSecondary, modifier = Modifier.size(17.dp))
                                }
                            }
                            if (index < queueTracks.lastIndex) {
                                IconButton(onClick = { onMoveQueueItem(index, index + 1) }, modifier = Modifier.size(30.dp)) {
                                    Icon(Icons.Rounded.ArrowDownward, "Move down", tint = LiquidColors.TextSecondary, modifier = Modifier.size(17.dp))
                                }
                            }
                            if (queueTracks.size > 1) {
                                IconButton(onClick = { onRemoveQueueItem(index) }, modifier = Modifier.size(30.dp)) {
                                    Icon(Icons.Rounded.Close, "Remove", tint = LiquidColors.TextSecondary, modifier = Modifier.size(17.dp))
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
        var lyricsFullScreen by remember { mutableStateOf(true) }
        val adjustedPos = (positionMs + lyricOffsetMs).coerceAtLeast(0L)
        val activeLineIndex = remember(lyrics, adjustedPos) {
            lyrics.indexOfLast { it.timestampMs <= adjustedPos }
        }
        LaunchedEffect(activeLineIndex, lyricsFullScreen) {
            if (activeLineIndex >= 0) {
                val targetIndex = (activeLineIndex - if (lyricsFullScreen) 2 else 1).coerceAtLeast(0)
                listState.animateScrollToItem(targetIndex)
            }
        }

        ModalBottomSheet(
            onDismissRequest = { activeSheet = PlayerSheet.NONE },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = Color(0xFF0A0B10),
            dragHandle = null
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (lyricsFullScreen) Modifier.fillMaxHeight(0.95f) else Modifier)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                palette.primaryGlow.copy(alpha = if (lyricsFullScreen) 0.28f else 0.14f),
                                Color(0xFF0B0C12),
                                Color(0xFF07080C)
                            )
                        )
                    )
                    .padding(horizontal = 22.dp, vertical = 16.dp)
            ) {
                // Header: Mini artwork + Title + Artist + Quality/Source Badges + Offset & Fullscreen controls
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TrackArtwork(track = track, size = 46.dp, cornerRadius = 12.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = if (lyricsLoading) "Finding synced lyrics…" else "${track.artist} · $lyricsSource",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.68f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            TrackBadgeRow(track = track, compact = true, showLocalSource = false)
                        }
                    }
                    IconButton(
                        onClick = { lyricsFullScreen = !lyricsFullScreen },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = if (lyricsFullScreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                            contentDescription = if (lyricsFullScreen) "Compact lyrics" else "Full-screen synced lyrics",
                            tint = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(20.dp)
                        )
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
                        Icon(Icons.Rounded.Refresh, "Refresh lyrics", tint = palette.accent, modifier = Modifier.size(18.dp))
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Sync Offset Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (lyrics.any { it.timestampMs > 0L }) "Tap any line to seek" else "Static lyrics",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.45f)
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.09f))
                                .clickable {
                                    lyricOffsetMs = com.prathyushin.musicgallery.data.LyricsOffsetStore.setOffsetMs(
                                        context, track, lyricOffsetMs - 500L
                                    )
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text("-0.5s", color = Color.White.copy(alpha = 0.88f), style = MaterialTheme.typography.labelSmall)
                        }
                        Text(
                            text = "${if (lyricOffsetMs >= 0) "+" else ""}${lyricOffsetMs / 1000f}s",
                            color = palette.accent,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable {
                                    lyricOffsetMs = com.prathyushin.musicgallery.data.LyricsOffsetStore.setOffsetMs(
                                        context, track, 0L
                                    )
                                }
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                        )
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.09f))
                                .clickable {
                                    lyricOffsetMs = com.prathyushin.musicgallery.data.LyricsOffsetStore.setOffsetMs(
                                        context, track, lyricOffsetMs + 500L
                                    )
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text("+0.5s", color = Color.White.copy(alpha = 0.88f), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                if (lyrics.isEmpty()) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .then(if (lyricsFullScreen) Modifier.weight(1f) else Modifier.height(260.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (lyricsLoading) {
                                "Loading synced lyrics…"
                            } else {
                                "No lyrics available for this song yet.\nTap refresh when online to try again."
                            },
                            color = Color.White.copy(alpha = 0.58f),
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (lyricsFullScreen) Modifier.weight(1f) else Modifier.height(400.dp)),
                        verticalArrangement = Arrangement.spacedBy(if (lyricsFullScreen) 24.dp else 16.dp),
                        contentPadding = PaddingValues(
                            top = if (lyricsFullScreen) 32.dp else 8.dp,
                            bottom = if (lyricsFullScreen) 96.dp else 32.dp
                        )
                    ) {
                        itemsIndexed(lyrics) { idx, line ->
                            val isActive = idx == activeLineIndex
                            val isPast = activeLineIndex >= 0 && idx < activeLineIndex
                            val lineAlpha by animateFloatAsState(
                                targetValue = when {
                                    isActive -> 1f
                                    isPast -> 0.32f
                                    else -> 0.44f
                                },
                                animationSpec = tween(260),
                                label = "lyricAlpha"
                            )
                            val lineScale by animateFloatAsState(
                                targetValue = if (isActive) 1.03f else 0.97f,
                                animationSpec = spring(stiffness = 380f),
                                label = "lyricScale"
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .graphicsLayer {
                                        alpha = lineAlpha
                                        scaleX = lineScale
                                        scaleY = lineScale
                                    }
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(if (isActive && lyricsFullScreen) Color.White.copy(alpha = 0.08f) else Color.Transparent)
                                    .clickable { onSeekTo((line.timestampMs - lyricOffsetMs).coerceAtLeast(0L)) }
                                    .padding(horizontal = if (lyricsFullScreen) 12.dp else 4.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = line.text,
                                    color = if (isActive) Color.White else Color.White.copy(alpha = 0.85f),
                                    style = when {
                                        isActive && lyricsFullScreen -> MaterialTheme.typography.headlineSmall.copy(
                                            fontSize = 26.sp,
                                            lineHeight = 34.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                        isActive -> MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                                        lyricsFullScreen -> MaterialTheme.typography.titleLarge.copy(
                                            fontSize = 21.sp,
                                            lineHeight = 29.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        else -> MaterialTheme.typography.titleMedium
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                if (isActive) {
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
                                            tint = Color.White.copy(alpha = 0.72f),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Floating Liquid Glass Playback Controls Bar inside Full-Screen Lyrics
                if (lyricsFullScreen) {
                    Spacer(Modifier.height(10.dp))
                    val safeDur = durationMs.coerceAtLeast(1L)
                    val progress = (positionMs.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(Color.White.copy(alpha = 0.08f))
                            .border(0.75.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(22.dp))
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Material3MediaScrubber(
                            value = progress,
                            playing = playing,
                            onValueChange = { frac -> onSeekTo((frac * safeDur).toLong()) },
                            activeColor = Color.White,
                            inactiveColor = Color.White.copy(alpha = 0.22f),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(formatDuration(positionMs), color = Color.White.copy(alpha = 0.65f), style = MaterialTheme.typography.labelSmall)
                            Text(formatDuration(durationMs), color = Color.White.copy(alpha = 0.65f), style = MaterialTheme.typography.labelSmall)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = onPrevious) {
                                Icon(Icons.Rounded.SkipPrevious, "Previous", tint = Color.White, modifier = Modifier.size(30.dp))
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
                                    contentDescription = if (playing) "Pause" else "Play",
                                    tint = Color(0xFF0A0B10),
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            IconButton(onClick = onNext) {
                                Icon(Icons.Rounded.SkipNext, "Next", tint = Color.White, modifier = Modifier.size(30.dp))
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
            val isDirectWebAudio = remember(track?.contentUri) {
                val uri = track?.contentUri?.toString().orEmpty()
                uri.startsWith("ytclient://") || uri.startsWith("ytsandbox://") || uri.startsWith("jiosaavn://")
            }
            EqualizerSheetContent(
                state = audioEffects,
                accentColor = palette.accent,
                isDirectWebAudioActive = isDirectWebAudio,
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
                                Text(if (count == 1) "End of song" else "$count songs")
                            }
                        }
                    }
                    if (sleepTimerRemainingMs != null) {
                        TextButton(
                            onClick = {
                                val nextMins = ((sleepTimerRemainingMs / 60_000L).toInt() + 10).coerceAtLeast(10)
                                onSetSleepTimer(nextMins)
                                showTimerDialog = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("+10 minutes (extend timer)", color = palette.accent, modifier = Modifier.fillMaxWidth())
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
        var dockDragFraction by remember(track.id) { mutableStateOf<Float?>(null) }
        val dockDisplayFraction = dockDragFraction ?: progress
        val dockDisplayPositionMs = if (dockDragFraction != null) {
            (dockDragFraction!! * effectiveDuration).toLong()
        } else {
            positionMs
        }
        Slider(
            value = dockDisplayFraction,
            onValueChange = { frac -> dockDragFraction = frac },
            onValueChangeFinished = {
                dockDragFraction?.let { frac -> onSeekTo((frac * effectiveDuration).toLong()) }
                dockDragFraction = null
            },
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
            Text(formatDuration(dockDisplayPositionMs), color = Color.White.copy(alpha = 0.72f), style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"))
            Text(formatDuration(effectiveDuration), color = Color.White.copy(alpha = 0.72f), style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"))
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

@Composable
private fun NowPlayingUtilityItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    accentColor: Color,
    onClick: () -> Unit
) {
    val tint = if (active) accentColor else Color.White.copy(alpha = 0.72f)
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(21.dp)
        )
        Text(
            text = label,
            color = tint,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                fontFeatureSettings = "tnum"
            ),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun NowPlayingToolRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    accent: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.05f))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(22.dp)
        )
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                color = Color.White,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                color = Color.White.copy(alpha = 0.58f),
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
