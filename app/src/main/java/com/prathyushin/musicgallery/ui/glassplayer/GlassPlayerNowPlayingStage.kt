package com.prathyushin.musicgallery.ui.glassplayer

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prathyushin.musicgallery.data.AudioInspector
import com.prathyushin.musicgallery.data.LyricsRepository
import com.prathyushin.musicgallery.model.LyricLine
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.playback.DetectedAudioOutput
import com.prathyushin.musicgallery.ui.components.AudioOutputPill
import com.prathyushin.musicgallery.ui.components.ArtworkPalette
import com.prathyushin.musicgallery.data.AudioTechnicalInfo
import com.prathyushin.musicgallery.ui.components.TrackArtwork
import com.prathyushin.musicgallery.ui.components.TrackBadgeRow
import com.prathyushin.musicgallery.ui.components.formatDuration
import com.prathyushin.musicgallery.ui.motion.rememberReducedMotion
import com.prathyushin.musicgallery.ui.motion.tactilePress
import com.prathyushin.musicgallery.ui.typography.LocalMusicGalleryType

/**
 * Full-screen Now Playing stage for Music Gallery's `Glass_player` design style.
 * Combines a 4-blob album-art mesh gradient backdrop, breathing square artwork,
 * hairline expanding capsule scrubber, tabular time readouts, inline synced lyrics,
 * and a frosted glass utility dock.
 */
@Composable
fun GlassPlayerNowPlayingStage(
    track: Track,
    playing: Boolean,
    positionMs: Long,
    durationMs: Long,
    isFavorite: Boolean,
    palette: ArtworkPalette,
    onClose: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenEq: () -> Unit,
    audioOutput: DetectedAudioOutput? = null,
    onOpenAudioOutput: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val reducedMotion = rememberReducedMotion()
    val typeTokens = LocalMusicGalleryType.current

    var showLyrics by remember(track.id) { mutableStateOf(false) }
    var audioTechInfo by remember(track.id) { mutableStateOf<AudioTechnicalInfo?>(null) }
    LaunchedEffect(track.id) {
        audioTechInfo = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { AudioInspector.inspect(context, track) }.getOrNull()
        }
    }
    var lyrics by remember(track.id) { mutableStateOf<List<LyricLine>>(emptyList()) }
    var audioBadge by remember(track.id) { mutableStateOf<String?>(null) }

    val safeDuration = durationMs.coerceAtLeast(1L)
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }
    val displayFraction = if (isScrubbing) scrubFraction else (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    val displayPositionMs = (displayFraction * safeDuration).toLong()
    val remainingMs = (safeDuration - displayPositionMs).coerceAtLeast(0L)

    LaunchedEffect(track.id) {
        lyrics = LyricsRepository.loadLyrics(context, track).lines
        val info = AudioInspector.inspect(context, track)
        val codec = info.codec.takeIf { it.isNotBlank() }
        val rate = if (info.sampleRateHz > 0) "${info.sampleRateHz / 1000} kHz" else null
        audioBadge = listOfNotNull(codec, rate).joinToString(" · ").takeIf { it.isNotBlank() }
    }

    val artworkScale by animateFloatAsState(
        targetValue = if (playing) 1f else 0.86f,
        animationSpec = if (reducedMotion) tween(0) else GlassPlayerTokens.artworkScaleSpring(),
        label = "glassPlayerArtScale"
    )

    Box(modifier = modifier.fillMaxSize()) {
        // 1. Live 4-blob Album-Art Mesh Gradient Backdrop
        GlassPlayerMeshBackdrop(
            palette = palette,
            trackKey = track.id,
            modifier = Modifier.fillMaxSize()
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top drag handle pill
            Box(
                modifier = Modifier
                    .width(38.dp)
                    .height(5.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.32f))
                    .clickable(onClick = onClose)
            )

            Spacer(Modifier.height(10.dp))

            // Top bar: dismiss + quality pill + EQ trigger
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.12f))
                        .border(0.75.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                        .tactilePress(pressedScale = 0.90f, onClick = onClose),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Collapse player",
                        tint = Color.White,
                        modifier = Modifier.size(26.dp)
                    )
                }

                if (audioOutput != null && onOpenAudioOutput != null) {
                    AudioOutputPill(
                        output = audioOutput,
                        accentColor = palette.accent,
                        onClick = onOpenAudioOutput
                    )
                } else if (!audioBadge.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.12f))
                            .border(0.75.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                            .clickable(onClick = onOpenEq)
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = audioBadge!!,
                            style = typeTokens.audioSpecLabel.copy(
                                fontSize = 11.sp,
                                letterSpacing = 0.6.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = Color.White.copy(alpha = 0.90f),
                            maxLines = 1
                        )
                    }
                } else {
                    Spacer(Modifier.width(44.dp))
                }

                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.12f))
                        .border(0.75.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                        .tactilePress(pressedScale = 0.90f, onClick = onOpenEq),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Equalizer,
                        contentDescription = "Audio settings and equalizer",
                        tint = Color.White,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            // 2. Heroic Artwork OR Inline Synced Lyrics Stage
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                AnimatedContent(
                    targetState = showLyrics,
                    transitionSpec = { fadeIn(tween(240)) togetherWith fadeOut(tween(180)) },
                    label = "glassArtworkLyricsSwitch"
                ) { lyricsMode ->
                    if (!lyricsMode) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.92f)
                                .aspectRatio(1f)
                                .graphicsLayer {
                                    scaleX = artworkScale
                                    scaleY = artworkScale
                                }
                                .shadow(
                                    elevation = if (playing) 28.dp else 14.dp,
                                    shape = RoundedCornerShape(GlassPlayerTokens.PlayerArtworkRadius),
                                    ambientColor = Color.Black.copy(alpha = 0.55f),
                                    spotColor = Color.Black.copy(alpha = 0.55f)
                                )
                                .clip(RoundedCornerShape(GlassPlayerTokens.PlayerArtworkRadius))
                                .border(
                                    0.75.dp,
                                    Color.White.copy(alpha = 0.18f),
                                    RoundedCornerShape(GlassPlayerTokens.PlayerArtworkRadius)
                                )
                        ) {
                            TrackArtwork(
                                track = track,
                                size = 340.dp,
                                modifier = Modifier.fillMaxSize(),
                                cornerRadius = GlassPlayerTokens.PlayerArtworkRadius
                            )
                        }
                    } else {
                        GlassPlayerLyricsPane(
                            lyrics = lyrics,
                            positionMs = positionMs,
                            onSeekTo = onSeekTo,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }

            Spacer(Modifier.height(18.dp))

            // 3. Editorial Track Info + Frosted Favorite Pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = typeTokens.trackTitleHero.copy(
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = track.artist,
                        style = typeTokens.artistSubtitle.copy(
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = Color.White.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(6.dp))
                    TrackBadgeRow(
                        track = track,
                        audioInfo = audioTechInfo,
                        compact = false,
                        showLocalSource = true
                    )
                }

                Spacer(Modifier.width(12.dp))

                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(
                            if (isFavorite) GlassPlayerTokens.SignatureAccent.copy(alpha = 0.24f)
                            else Color.White.copy(alpha = 0.14f)
                        )
                        .border(
                            0.75.dp,
                            if (isFavorite) GlassPlayerTokens.SignatureAccent.copy(alpha = 0.6f)
                            else Color.White.copy(alpha = 0.18f),
                            CircleShape
                        )
                        .tactilePress(pressedScale = 0.88f) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleFavorite()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = if (isFavorite) "Remove from favorites" else "Add to favorites",
                        tint = if (isFavorite) GlassPlayerTokens.SignatureAccent else Color.White,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // 4. Hairline Expanding Capsule Scrubber + Tabular Timers
            GlassPlayerThinSlider(
                value = displayFraction,
                onValueChange = { frac ->
                    isScrubbing = true
                    scrubFraction = frac
                },
                onValueChangeFinished = {
                    onSeekTo((scrubFraction * safeDuration).toLong())
                    isScrubbing = false
                }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = formatDuration(displayPositionMs),
                    style = typeTokens.timerCompact.copy(fontSize = 12.sp),
                    color = Color.White.copy(alpha = 0.68f)
                )
                Text(
                    text = "-${formatDuration(remainingMs)}",
                    style = typeTokens.timerCompact.copy(fontSize = 12.sp),
                    color = Color.White.copy(alpha = 0.68f)
                )
            }

            Spacer(Modifier.height(14.dp))

            // 5. High-Clarity Transport Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .tactilePress(pressedScale = 0.86f) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onPrevious()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipPrevious,
                        contentDescription = "Previous track",
                        tint = Color.White,
                        modifier = Modifier.size(38.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.16f))
                        .border(1.dp, Color.White.copy(alpha = 0.26f), CircleShape)
                        .tactilePress(pressedScale = 0.88f) {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onPlayPause()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (playing) "Pause" else "Play",
                        tint = Color.White,
                        modifier = Modifier.size(44.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .tactilePress(pressedScale = 0.86f) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onNext()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "Next track",
                        tint = Color.White,
                        modifier = Modifier.size(38.dp)
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            // 6. Frosted Bottom Utility Capsule (Lyrics, EQ, Queue)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.11f))
                    .border(0.75.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                GlassDockAction(
                    icon = Icons.Rounded.Lyrics,
                    label = "Lyrics",
                    selected = showLyrics,
                    onClick = { showLyrics = !showLyrics }
                )
                GlassDockAction(
                    icon = Icons.Rounded.Equalizer,
                    label = "Sound",
                    selected = false,
                    onClick = onOpenEq
                )
                GlassDockAction(
                    icon = Icons.AutoMirrored.Rounded.QueueMusic,
                    label = "Queue",
                    selected = false,
                    onClick = onOpenQueue
                )
            }
        }
    }
}

@Composable
private fun GlassDockAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .height(44.dp)
            .clip(CircleShape)
            .background(if (selected) Color.White.copy(alpha = 0.22f) else Color.Transparent)
            .tactilePress(pressedScale = 0.92f, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) Color.White else Color.White.copy(alpha = 0.76f),
            modifier = Modifier.size(19.dp)
        )
        Text(
            text = label,
            style = LocalMusicGalleryType.current.navLabel.copy(
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = if (selected) Color.White else Color.White.copy(alpha = 0.76f)
        )
    }
}

@Composable
private fun GlassPlayerLyricsPane(
    lyrics: List<LyricLine>,
    positionMs: Long,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val activeIdx = remember(lyrics, positionMs) {
        lyrics.indexOfLast { it.timestampMs <= positionMs }.coerceAtLeast(0)
    }
    LaunchedEffect(activeIdx) {
        if (lyrics.isNotEmpty() && activeIdx in lyrics.indices) {
            listState.animateScrollToItem((activeIdx - 1).coerceAtLeast(0))
        }
    }

    if (lyrics.isEmpty()) {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            Text(
                text = "No synced lyrics found for this track",
                style = LocalMusicGalleryType.current.artistSubtitle,
                color = Color.White.copy(alpha = 0.65f)
            )
        }
        return
    }

    LazyColumn(
        state = listState,
        modifier = modifier,
        contentPadding = PaddingValues(vertical = 28.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        itemsIndexed(lyrics) { idx, line ->
            val isActive = idx == activeIdx
            Text(
                text = line.text,
                style = LocalMusicGalleryType.current.lyricsActive.copy(
                    fontSize = if (isActive) 24.sp else 20.sp,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                    lineHeight = if (isActive) 31.sp else 26.sp
                ),
                color = if (isActive) Color.White else Color.White.copy(alpha = 0.36f),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onSeekTo(line.timestampMs) }
                    .padding(vertical = 4.dp)
            )
        }
    }
}
