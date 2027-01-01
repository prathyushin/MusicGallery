package com.prathyushin.musicgallery.ui.glassplayer

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prathyushin.musicgallery.data.AudioInspector
import com.prathyushin.musicgallery.data.AudioTechnicalInfo
import com.prathyushin.musicgallery.model.LyricLine
import com.prathyushin.musicgallery.data.LyricsRepository
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.playback.DetectedAudioOutput
import com.prathyushin.musicgallery.ui.components.ArtworkPalette
import com.prathyushin.musicgallery.ui.components.Material3MediaScrubber
import com.prathyushin.musicgallery.ui.components.TrackArtwork
import com.prathyushin.musicgallery.ui.components.formatDuration
import com.prathyushin.musicgallery.ui.components.resolveTrackQualityBadge
import com.prathyushin.musicgallery.ui.components.resolveTrackSourceBadge
import com.prathyushin.musicgallery.ui.motion.tactilePress
import com.prathyushin.musicgallery.ui.typography.LocalMusicGalleryType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Full-bleed Now Playing stage for Music Gallery's `Glass_player` design style.
 *
 * Edge-to-edge full-bleed album artwork dissolving seamlessly into an artwork-tinted dark glass
 * canvas, paired with crisp Star + Overflow frosted circular controls, Google Material Design 3
 * expressive media scrubber, centered lossless/quality pill between elapsed & remaining timers,
 * bold pure-white transport controls, and a minimalist 4-icon utility dock (Lyrics, Cast, Shuffle, Queue).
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
    shuffleEnabled: Boolean = false,
    onToggleShuffle: () -> Unit = {},
    onOpenMore: (() -> Unit)? = null,
    audioOutput: DetectedAudioOutput? = null,
    onOpenAudioOutput: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val typeTokens = LocalMusicGalleryType.current

    var showLyrics by remember(track.id) { mutableStateOf(false) }
    var audioTechInfo by remember(track.id) { mutableStateOf<AudioTechnicalInfo?>(null) }
    var lyrics by remember(track.id) { mutableStateOf<List<LyricLine>>(emptyList()) }

    val safeDuration = durationMs.coerceAtLeast(1L)
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }
    val displayFraction = if (isScrubbing) scrubFraction else (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    val displayPositionMs = (displayFraction * safeDuration).toLong()
    val remainingMs = (safeDuration - displayPositionMs).coerceAtLeast(0L)

    LaunchedEffect(track.id) {
        lyrics = LyricsRepository.loadLyrics(context, track).lines
        audioTechInfo = withContext(Dispatchers.IO) {
            runCatching { AudioInspector.inspect(context, track) }.getOrNull()
        }
    }

    // Derived moody dark atmospheric canvas tone from album art palette
    val baseGlassDark by animateColorAsState(
        targetValue = lerp(palette.primaryGlow, Color(0xFF14151A), 0.78f),
        animationSpec = tween(550),
        label = "glassBaseDark"
    )
    val deepBottomDark by animateColorAsState(
        targetValue = lerp(palette.secondaryGlow, Color(0xFF0C0D12), 0.84f),
        animationSpec = tween(550),
        label = "glassBottomDark"
    )

    // Centered quality / source pill label (e.g. "Hi-Res Lossless", "Lossless", "HQ", or source label)
    val centerQualityPillText = remember(track.id, track.filePath, track.contentUri, audioTechInfo) {
        val q = resolveTrackQualityBadge(track, audioTechInfo)
        val s = resolveTrackSourceBadge(track)
        when {
            q?.label == "Hi-Res" -> "Hi-Res Lossless"
            q?.label == "Lossless" -> "Lossless"
            q != null -> "${q.label} · ${s.label}"
            else -> s.label
        }
    }

    val isExternalOutputActive = audioOutput != null && !audioOutput.displayName.contains("Phone", ignoreCase = true)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(deepBottomDark)
            .pointerInput(onClose) {
                var totalDrag = 0f
                detectVerticalDragGestures(
                    onDragStart = { totalDrag = 0f },
                    onVerticalDrag = { _, dragAmount ->
                        totalDrag += dragAmount
                    },
                    onDragEnd = {
                        if (totalDrag > 160f) onClose()
                    }
                )
            }
    ) {
        // 1. Full-Bleed Edge-to-Edge Artwork (Top ~64% of screen)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.66f)
                .align(Alignment.TopCenter)
        ) {
            TrackArtwork(
                track = track,
                size = 640.dp,
                cornerRadius = 0.dp,
                modifier = Modifier.fillMaxSize()
            )

            // Seamless atmospheric dissolve from full-bleed artwork into lower frosted dark glass
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.00f to Color.Black.copy(alpha = 0.24f),
                                0.20f to Color.Transparent,
                                0.56f to Color.Transparent,
                                0.78f to baseGlassDark.copy(alpha = 0.72f),
                                0.92f to baseGlassDark.copy(alpha = 0.96f),
                                1.00f to baseGlassDark
                            )
                        )
                    )
            )
        }

        // 2. Lower Atmospheric Frosted Glass Canvas Blend
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.46f)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.00f to Color.Transparent,
                            0.22f to baseGlassDark.copy(alpha = 0.94f),
                            0.55f to baseGlassDark,
                            1.00f to deepBottomDark
                        )
                    )
                )
        )

        // 3. Inline Synced Lyrics Overlay when Lyrics mode is toggled
        AnimatedContent(
            targetState = showLyrics,
            transitionSpec = { fadeIn(tween(240)) togetherWith fadeOut(tween(180)) },
            label = "glassFullBleedLyrics",
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.56f)
                .align(Alignment.TopCenter)
        ) { lyricsVisible ->
            if (lyricsVisible) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color(0xFF0A0B10).copy(alpha = 0.88f),
                                    baseGlassDark.copy(alpha = 0.95f),
                                    baseGlassDark
                                )
                            )
                        )
                        .statusBarsPadding()
                        .padding(horizontal = 24.dp, vertical = 18.dp)
                ) {
                    GlassPlayerLyricsPane(
                        lyrics = lyrics,
                        positionMs = positionMs,
                        onSeekTo = onSeekTo,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        // Minimalist translucent swipe-down handle at very top (does not clutter full-bleed art)
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 8.dp)
                .width(36.dp)
                .height(4.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.34f))
                .clickable(onClick = onClose)
        )

        // 4. Lower Controls Stack (anchored cleanly in bottom ~42% matching Glass_player reference)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Track Title & Artist + Star & Overflow Frosted Circular Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = typeTokens.trackTitleHero.copy(
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.2).sp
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
                            fontWeight = FontWeight.Normal
                        ),
                        color = Color.White.copy(alpha = 0.66f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(Modifier.width(12.dp))

                // Star / Favorite Frosted Circular Button
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(
                            if (isFavorite) Color.White.copy(alpha = 0.24f)
                            else Color.White.copy(alpha = 0.14f)
                        )
                        .border(0.5.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                        .tactilePress(pressedScale = 0.88f) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleFavorite()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                        contentDescription = if (isFavorite) "Remove from favorites" else "Favorite",
                        tint = Color.White,
                        modifier = Modifier.size(19.dp)
                    )
                }

                Spacer(Modifier.width(10.dp))

                // Overflow / More Frosted Circular Button
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f))
                        .border(0.5.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                        .tactilePress(pressedScale = 0.88f) {
                            (onOpenMore ?: onOpenEq).invoke()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "More options",
                        tint = Color.White,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // Google Material Design 3 Expressive Media Scrubber
            Material3MediaScrubber(
                value = displayFraction,
                playing = playing,
                onValueChange = { frac ->
                    isScrubbing = true
                    scrubFraction = frac
                },
                onValueChangeFinished = {
                    onSeekTo((scrubFraction * safeDuration).toLong())
                    isScrubbing = false
                },
                activeColor = Color.White,
                inactiveColor = Color.White.copy(alpha = 0.24f),
                thumbColor = Color.White
            )

            Spacer(Modifier.height(4.dp))

            // Elapsed Time | Centered Hi-Res Lossless / Quality Pill | Remaining Time
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = formatDuration(displayPositionMs),
                    style = typeTokens.timerCompact.copy(fontSize = 11.5.sp),
                    color = Color.White.copy(alpha = 0.56f)
                )

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.White.copy(alpha = 0.10f))
                        .border(0.5.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(8.dp))
                        .clickable(onClick = onOpenEq)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = centerQualityPillText,
                        style = typeTokens.audioSpecLabel.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.2.sp
                        ),
                        color = Color.White.copy(alpha = 0.88f),
                        maxLines = 1
                    )
                }

                Text(
                    text = "-${formatDuration(remainingMs)}",
                    style = typeTokens.timerCompact.copy(fontSize = 11.5.sp),
                    color = Color.White.copy(alpha = 0.56f)
                )
            }

            Spacer(Modifier.height(26.dp))

            // High-Contrast Pure White Transport Controls (No noisy outer ring)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .clip(CircleShape)
                        .tactilePress(pressedScale = 0.85f) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onPrevious()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FastRewind,
                        contentDescription = "Previous track",
                        tint = Color.White,
                        modifier = Modifier.size(42.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .tactilePress(pressedScale = 0.86f) {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onPlayPause()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (playing) "Pause" else "Play",
                        tint = Color.White,
                        modifier = Modifier.size(56.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .clip(CircleShape)
                        .tactilePress(pressedScale = 0.85f) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onNext()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FastForward,
                        contentDescription = "Next track",
                        tint = Color.White,
                        modifier = Modifier.size(42.dp)
                    )
                }
            }

            Spacer(Modifier.height(30.dp))

            // Minimalist 4-Icon Bottom Utility Row (Lyrics, Cast, Shuffle, Queue)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                GlassMinimalUtilityIcon(
                    icon = Icons.Rounded.Lyrics,
                    contentDescription = "Synced lyrics",
                    active = showLyrics,
                    onClick = { showLyrics = !showLyrics }
                )
                GlassMinimalUtilityIcon(
                    icon = if (isExternalOutputActive) Icons.Rounded.CastConnected else Icons.Rounded.Cast,
                    contentDescription = "Audio output and casting",
                    active = isExternalOutputActive,
                    onClick = { (onOpenAudioOutput ?: onOpenEq).invoke() }
                )
                GlassMinimalUtilityIcon(
                    icon = Icons.Rounded.Shuffle,
                    contentDescription = "Shuffle",
                    active = shuffleEnabled,
                    onClick = onToggleShuffle
                )
                GlassMinimalUtilityIcon(
                    icon = Icons.AutoMirrored.Rounded.QueueMusic,
                    contentDescription = "Up next queue",
                    active = false,
                    onClick = onOpenQueue
                )
            }
        }
    }
}

@Composable
private fun GlassMinimalUtilityIcon(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(if (active) Color.White.copy(alpha = 0.16f) else Color.Transparent)
            .tactilePress(pressedScale = 0.88f, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (active) Color.White else Color.White.copy(alpha = 0.68f),
            modifier = Modifier.size(22.dp)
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
    val typeTokens = LocalMusicGalleryType.current
    val activeIndex = remember(lyrics, positionMs) {
        lyrics.indexOfLast { it.timestampMs <= positionMs }
    }

    LaunchedEffect(activeIndex) {
        if (activeIndex >= 0) {
            listState.animateScrollToItem((activeIndex - 2).coerceAtLeast(0))
        }
    }

    if (lyrics.isEmpty()) {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            Text(
                text = "No synced lyrics found for this track",
                style = typeTokens.artistSubtitle,
                color = Color.White.copy(alpha = 0.62f)
            )
        }
        return
    }

    LazyColumn(
        state = listState,
        modifier = modifier,
        contentPadding = PaddingValues(vertical = 28.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        itemsIndexed(lyrics) { idx, line ->
            val isActive = idx == activeIndex
            val alpha by animateFloatAsState(
                targetValue = if (isActive) 1f else 0.34f,
                animationSpec = tween(240),
                label = "glassLyricAlpha"
            )
            val scale by animateFloatAsState(
                targetValue = if (isActive) 1.03f else 0.97f,
                animationSpec = tween(240),
                label = "glassLyricScale"
            )
            Text(
                text = line.text,
                style = typeTokens.trackTitleHero.copy(
                    fontSize = if (isActive) 25.sp else 20.sp,
                    lineHeight = if (isActive) 33.sp else 27.sp,
                    fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.SemiBold
                ),
                color = Color.White,
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        this.alpha = alpha
                        scaleX = scale
                        scaleY = scale
                    }
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onSeekTo(line.timestampMs.coerceAtLeast(0L)) }
                    .padding(vertical = 4.dp)
            )
        }
    }
}
