package com.prathyushin.musicgallery.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prathyushin.musicgallery.data.AudioInspector
import com.prathyushin.musicgallery.model.LyricLine
import com.prathyushin.musicgallery.data.LyricsRepository
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.ui.LiquidColors
import com.prathyushin.musicgallery.ui.components.TrackArtwork
import com.prathyushin.musicgallery.ui.components.ArtworkPalette
import com.prathyushin.musicgallery.ui.components.LiquidGlassContainer
import com.prathyushin.musicgallery.ui.components.formatDuration
import com.prathyushin.musicgallery.ui.components.liquidGlassPressScale

/**
 * Music User Interface — Now Playing Stage.
 * Layer 1 (Content): Quiet artwork-derived surface, heroic concentric album art that scales
 * smoothly to communicate play/pause state, and crisp typography hierarchy.
 * Layer 2 (Floating Controls): Liquid Glass applied strictly to the floating transport dock
 * and bottom utility capsule, with generous 48dp+ touch targets and one disciplined accent.
 */
@Composable
fun MusicUiNowPlayingStage(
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
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isLight = LiquidColors.isLightMode
    val accent = palette.accent
    val primaryText = if (isLight) Color(0xFF0F172A) else Color.White
    val secondaryText = if (isLight) Color(0xFF475569) else Color(0xB8FFFFFF)

    var showLyrics by remember(track.id) { mutableStateOf(false) }
    var lyrics by remember(track.id) { mutableStateOf<List<LyricLine>>(emptyList()) }
    var lyricsLoading by remember(track.id) { mutableStateOf(false) }

    val techInfo = remember(track.id) { AudioInspector.inspect(context, track) }
    val qualityCaption = remember(techInfo) {
        buildList {
            if (techInfo.codec.isNotBlank()) add(techInfo.codec)
            if (techInfo.sampleRateHz > 0) add("${techInfo.sampleRateHz / 1000} kHz")
            if (techInfo.bitrateKbps > 0) add("${techInfo.bitrateKbps} kbps")
        }.joinToString(" · ")
    }

    LaunchedEffect(track.id, showLyrics) {
        if (showLyrics && lyrics.isEmpty()) {
            lyricsLoading = true
            lyrics = LyricsRepository.loadLyrics(context, track).lines
            lyricsLoading = false
        }
    }

    // Purposeful motion: artwork scales gently to communicate playing vs paused state
    val artScale by animateFloatAsState(
        targetValue = if (playing) 1.0f else 0.91f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "musicUiArtScale"
    )

    val bgBrush = remember(palette.primaryGlow, isLight) {
        if (isLight) {
            Brush.verticalGradient(
                listOf(
                    palette.primaryGlow.copy(alpha = 0.14f),
                    Color(0xFFF4F7FB),
                    Color(0xFFEDF2F8)
                )
            )
        } else {
            Brush.verticalGradient(
                listOf(
                    palette.primaryGlow.copy(alpha = 0.28f),
                    Color(0xFF0A1118),
                    Color(0xFF060B10)
                )
            )
        }
    }

    val safeDuration = durationMs.coerceAtLeast(1L)
    val sliderFraction = (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(bgBrush)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Subtle grab handle & dismiss button
        Spacer(Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .width(38.dp)
                .height(4.dp)
                .clip(CircleShape)
                .background(secondaryText.copy(alpha = 0.35f))
                .clickable(onClick = onClose)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose, modifier = Modifier.size(48.dp)) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Minimize player",
                    tint = primaryText,
                    modifier = Modifier.size(28.dp)
                )
            }
            Text(
                text = track.album.ifBlank { "Music Gallery" },
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                color = secondaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
            )
            Spacer(Modifier.size(48.dp))
        }

        Spacer(Modifier.height(10.dp))

        // Layer 1: Hero Content (Artwork or In-Place Synced Lyrics)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center
        ) {
            AnimatedContent(
                targetState = showLyrics,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "musicUiContentSwap"
            ) { lyricsMode ->
                if (!lyricsMode) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.92f)
                            .aspectRatio(1f)
                            .graphicsLayer {
                                scaleX = artScale
                                scaleY = artScale
                            }
                            .shadow(
                                elevation = if (playing) 28.dp else 12.dp,
                                shape = RoundedCornerShape(22.dp),
                                ambientColor = Color.Black.copy(alpha = 0.45f),
                                spotColor = Color.Black.copy(alpha = 0.45f)
                            )
                    ) {
                        TrackArtwork(
                            track = track,
                            size = 320.dp,
                            cornerRadius = 22.dp,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                } else {
                    val activeIdx = remember(lyrics, positionMs) {
                        lyrics.indexOfLast { it.timestampMs <= positionMs }.coerceAtLeast(0)
                    }
                    val listState = rememberLazyListState()
                    LaunchedEffect(activeIdx) {
                        if (lyrics.isNotEmpty()) {
                            listState.animateScrollToItem((activeIdx - 1).coerceAtLeast(0))
                        }
                    }
                    if (lyricsLoading) {
                        Text("Loading lyrics…", color = secondaryText, style = MaterialTheme.typography.bodyLarge)
                    } else if (lyrics.isEmpty()) {
                        Text("No lyrics available for this track.", color = secondaryText, style = MaterialTheme.typography.bodyLarge)
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(vertical = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
                            itemsIndexed(lyrics) { idx, line ->
                                val active = idx == activeIdx
                                Text(
                                    text = line.text,
                                    style = MaterialTheme.typography.headlineSmall.copy(
                                        fontSize = if (active) 24.sp else 20.sp,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                                        lineHeight = 32.sp
                                    ),
                                    color = if (active) primaryText else secondaryText.copy(alpha = 0.42f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { onSeekTo(line.timestampMs) }
                                        .padding(vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        // Title, Artist & single accent Favorite toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.4).sp
                    ),
                    color = primaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.bodyLarge,
                    color = secondaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onToggleFavorite, modifier = Modifier.size(48.dp)) {
                Icon(
                    imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = "Favorite",
                    tint = if (isFavorite) accent else secondaryText,
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // Clean Scrubber + Time & Quiet Audio Quality Spec
        Slider(
            value = sliderFraction,
            onValueChange = { onSeekTo((it * safeDuration).toLong()) },
            colors = SliderDefaults.colors(
                thumbColor = primaryText,
                activeTrackColor = primaryText,
                inactiveTrackColor = secondaryText.copy(alpha = 0.24f)
            ),
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = formatDuration(positionMs),
                style = MaterialTheme.typography.labelSmall,
                color = secondaryText
            )
            if (qualityCaption.isNotBlank()) {
                Text(
                    text = qualityCaption,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                    color = secondaryText.copy(alpha = 0.75f)
                )
            }
            Text(
                text = formatDuration(durationMs),
                style = MaterialTheme.typography.labelSmall,
                color = secondaryText
            )
        }

        Spacer(Modifier.height(18.dp))

        // Layer 2: Floating Liquid Glass Transport Capsule (Glass strictly on controls)
        val playInteraction = remember { MutableInteractionSource() }
        LiquidGlassContainer(
            shape = CircleShape,
            opticalRefraction = true,
            tint = if (isLight) Color(0xCCFFFFFF) else Color(0x99101C28),
            modifier = Modifier.fillMaxWidth(0.84f)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onPrevious, modifier = Modifier.size(52.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.SkipPrevious,
                        contentDescription = "Previous",
                        tint = primaryText,
                        modifier = Modifier.size(34.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .liquidGlassPressScale(playInteraction)
                        .clip(CircleShape)
                        .background(accent)
                        .clickable(interactionSource = playInteraction, indication = null, onClick = onPlayPause),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (playing) "Pause" else "Play",
                        tint = LiquidColors.contentOnAccent(accent),
                        modifier = Modifier.size(36.dp)
                    )
                }
                IconButton(onClick = onNext, modifier = Modifier.size(52.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "Next",
                        tint = primaryText,
                        modifier = Modifier.size(34.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // Layer 2: Floating Liquid Glass Secondary Controls Pill (Lyrics · Equalizer · Queue)
        LiquidGlassContainer(
            shape = CircleShape,
            opticalRefraction = false,
            tint = if (isLight) Color(0xB8FFFFFF) else Color(0x88101C28)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { showLyrics = !showLyrics }, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Lyrics,
                        contentDescription = "Lyrics",
                        tint = if (showLyrics) accent else secondaryText,
                        modifier = Modifier.size(22.dp)
                    )
                }
                IconButton(onClick = onOpenEq, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Equalizer,
                        contentDescription = "Equalizer",
                        tint = secondaryText,
                        modifier = Modifier.size(22.dp)
                    )
                }
                IconButton(onClick = onOpenQueue, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                        contentDescription = "Queue",
                        tint = secondaryText,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(18.dp))
    }
}
