package com.prathyushin.musicgallery.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.offset
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.ui.LiquidColors

@Composable
fun TrackArtwork(
    track: Track?,
    size: Dp,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 16.dp
) {
    val context = LocalContext.current
    val coverVersion by ArtworkRepository.coverUpdateVersion.collectAsState()
    var bitmap by remember(track?.id, track?.albumId, coverVersion) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(track?.id, track?.albumId, coverVersion) {
        bitmap = if (track != null) ArtworkRepository.loadBitmap(context, track, ArtworkRepository.HD_ARTWORK_PX) else null
    }

    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.03f))
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        when {
            bitmap != null -> {
                Image(
                    bitmap = bitmap!!.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    filterQuality = FilterQuality.High,
                    modifier = Modifier.fillMaxSize()
                )
            }
            !track?.artworkUri.isNullOrBlank() -> {
                AsyncImage(
                    model = track?.artworkUri,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            else -> {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = LiquidColors.TextSecondary,
                    modifier = Modifier.size((size / 3).coerceAtLeast(18.dp))
                )
            }
        }
    }
}

@Composable
fun TrackRow(
    track: Track,
    isPlayingCurrent: Boolean = false,
    isFavorite: Boolean = false,
    onClick: () -> Unit,
    onToggleFavorite: (() -> Unit)? = null,
    onStartRadio: (() -> Unit)? = null,
    onPlayNext: (() -> Unit)? = null,
    onAddToQueue: (() -> Unit)? = null,
    onAddToPlaylist: (() -> Unit)? = null,
    onChangeArtwork: (() -> Unit)? = null,
    onInspectTrack: (() -> Unit)? = null
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val dragOffset = remember { Animatable(0f) }
    val swipeThresholdPx = 110f
    var triggeredDetent by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
    ) {
        if (dragOffset.value > 12f && onAddToQueue != null) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(LiquidColors.Accent.copy(alpha = 0.22f))
                    .padding(start = 18.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.QueueMusic, null, tint = LiquidColors.Accent, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Queue", color = LiquidColors.Accent, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }
            }
        } else if (dragOffset.value < -12f && onToggleFavorite != null) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(LiquidColors.CrimsonGlow.copy(alpha = 0.24f))
                    .padding(end = 18.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (isFavorite) "Unlike" else "Like",
                        color = LiquidColors.CrimsonGlow,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.Rounded.Favorite, null, tint = LiquidColors.CrimsonGlow, modifier = Modifier.size(20.dp))
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(dragOffset.value.roundToInt(), 0) }
                .clip(RoundedCornerShape(18.dp))
                .background(if (dragOffset.value != 0f) LiquidColors.Background.copy(alpha = 0.94f) else Color.Transparent)
                .pointerInput(onAddToQueue, onToggleFavorite) {
                    if (onAddToQueue == null && onToggleFavorite == null) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            val finalX = dragOffset.value
                            if (finalX >= swipeThresholdPx && onAddToQueue != null) {
                                onAddToQueue()
                            } else if (finalX <= -swipeThresholdPx && onToggleFavorite != null) {
                                onToggleFavorite()
                            }
                            triggeredDetent = false
                            scope.launch {
                                dragOffset.animateTo(
                                    0f,
                                    spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
                                )
                            }
                        },
                        onDragCancel = {
                            triggeredDetent = false
                            scope.launch { dragOffset.animateTo(0f) }
                        },
                        onHorizontalDrag = { _, dragAmount ->
                            val minX = if (onToggleFavorite != null) -160f else 0f
                            val maxX = if (onAddToQueue != null) 160f else 0f
                            val next = (dragOffset.value + dragAmount * 0.72f).coerceIn(minX, maxX)
                            scope.launch { dragOffset.snapTo(next) }
                            val crossed = next >= swipeThresholdPx || next <= -swipeThresholdPx
                            if (crossed && !triggeredDetent) {
                                triggeredDetent = true
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            } else if (!crossed) {
                                triggeredDetent = false
                            }
                        }
                    )
                }
                .clickable(onClick = onClick)
                .padding(horizontal = 6.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
        TrackArtwork(track = track, size = 54.dp, cornerRadius = 14.dp)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(
                text = track.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                color = if (isPlayingCurrent) LiquidColors.Accent else LiquidColors.TextPrimary
            )
            Text(
                text = "${track.artist} · ${formatDuration(track.durationMs)}",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall,
                color = LiquidColors.TextSecondary
            )
        }
        if (onToggleFavorite != null) {
            IconButton(onClick = onToggleFavorite, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = "Favorite",
                    tint = if (isFavorite) LiquidColors.CrimsonGlow else LiquidColors.TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        if (onStartRadio != null || onPlayNext != null || onAddToQueue != null || onAddToPlaylist != null || onChangeArtwork != null || onInspectTrack != null) {
            Box {
                IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "More options",
                        tint = LiquidColors.TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    if (onStartRadio != null) {
                        DropdownMenuItem(
                            text = { Text("Start radio") },
                            onClick = {
                                menuExpanded = false
                                onStartRadio()
                            }
                        )
                    }
                    if (onPlayNext != null) {
                        DropdownMenuItem(
                            text = { Text("Play next") },
                            onClick = {
                                menuExpanded = false
                                onPlayNext()
                            }
                        )
                    }
                    if (onAddToQueue != null) {
                        DropdownMenuItem(
                            text = { Text("Add to queue") },
                            onClick = {
                                menuExpanded = false
                                onAddToQueue()
                            }
                        )
                    }
                    if (onAddToPlaylist != null) {
                        DropdownMenuItem(
                            text = { Text("Add to playlist") },
                            onClick = {
                                menuExpanded = false
                                onAddToPlaylist()
                            }
                        )
                    }
                    if (onChangeArtwork != null) {
                        DropdownMenuItem(
                            text = { Text("Change Artwork") },
                            onClick = {
                                menuExpanded = false
                                onChangeArtwork()
                            }
                        )
                    }
                    if (onInspectTrack != null) {
                        DropdownMenuItem(
                            text = { Text("Info & Edit Tags") },
                            onClick = {
                                menuExpanded = false
                                onInspectTrack()
                            }
                        )
                    }
                }
            }
        }
    }
    }
}

@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier
) {
    Column(modifier) {
        Text(
            text = title,
            color = LiquidColors.TextPrimary,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = LiquidColors.TextSecondary,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
fun EmptyLibraryState(
    title: String = "No local music found",
    subtitle: String = "Add audio files to your device and reopen Music Gallery."
) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 72.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = Icons.Rounded.LibraryMusic,
                contentDescription = null,
                tint = LiquidColors.TextSecondary,
                modifier = Modifier.size(44.dp)
            )
            Spacer(Modifier.height(12.dp))
            Text(title, color = LiquidColors.TextPrimary, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(5.dp))
            Text(subtitle, color = LiquidColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
        }
    }
}

fun formatDuration(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val totalSeconds = ms / 1000L
    return "%d:%02d".format(totalSeconds / 60L, totalSeconds % 60L)
}
