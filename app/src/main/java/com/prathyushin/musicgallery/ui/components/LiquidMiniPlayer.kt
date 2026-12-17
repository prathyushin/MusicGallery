package com.prathyushin.musicgallery.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.ui.LiquidColors
import com.prathyushin.musicgallery.ui.motion.MotionCraft
import com.prathyushin.musicgallery.ui.motion.rememberSmoothFloat
import com.prathyushin.musicgallery.ui.motion.tactilePress
import com.prathyushin.musicgallery.ui.typography.LocalMusicGalleryType

@Composable
fun LiquidMiniPlayer(
    track: Track,
    playing: Boolean,
    progress: Float,
    isFavorite: Boolean,
    accentColor: Color,
    onOpen: () -> Unit,
    onToggleFavorite: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit
) {
    val context = LocalContext.current
    val typeTokens = LocalMusicGalleryType.current
    val height by animateDpAsState(
        targetValue = if (playing) 70.dp else 66.dp,
        animationSpec = MotionCraft.Springs.smooth(),
        label = "miniPlayerHeight"
    )
    val smoothProgress = rememberSmoothFloat(progress.coerceIn(0f, 1f), label = "miniPlayerProgress")
    val shape = RoundedCornerShape(24.dp)
    var backdropBitmap by remember(track.id, track.albumId) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(track.id, track.albumId) {
        backdropBitmap = ArtworkRepository.loadBitmap(context, track)
    }

    val hasArtBackdrop = backdropBitmap != null || !track.artworkUri.isNullOrBlank()
    val titleColor = if (hasArtBackdrop) Color.White else LiquidColors.TextPrimary
    val subtitleColor = if (hasArtBackdrop) Color.White.copy(alpha = 0.78f) else LiquidColors.TextSecondary
    val iconColor = if (hasArtBackdrop) Color.White else LiquidColors.TextPrimary
    val favoriteInactiveColor = if (hasArtBackdrop) Color.White.copy(alpha = 0.80f) else LiquidColors.TextSecondary
    val borderColor = if (hasArtBackdrop) Color.White.copy(alpha = 0.22f) else LiquidColors.GlassBorder

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .clip(shape)
            .background(
                if (hasArtBackdrop) Color(0xFF0B141D) else LiquidColors.GlassDarkFill
            )
            .border(1.dp, borderColor, shape)
            .tactilePress(pressedScale = 0.985f, onClick = onOpen)
    ) {
        // Music Gallery full-bleed artwork backdrop with dark readability scrim
        when {
            backdropBitmap != null -> {
                Image(
                    bitmap = backdropBitmap!!.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            !track.artworkUri.isNullOrBlank() -> {
                AsyncImage(
                    model = track.artworkUri,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        if (hasArtBackdrop) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color(0xD9071018),
                                Color(0xB8091520),
                                Color(0xCC060D14)
                            )
                        )
                    )
            )
        }

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 9.dp, end = 8.dp, bottom = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TrackArtwork(track = track, size = 48.dp, cornerRadius = 14.dp)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp)
            ) {
                Text(
                    text = track.title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = typeTokens.trackTitleRow,
                    color = titleColor
                )
                Text(
                    text = track.artist,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = typeTokens.albumMeta,
                    color = subtitleColor
                )
            }
            IconButton(onClick = onToggleFavorite, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = "Favorite",
                    tint = if (isFavorite) LiquidColors.CrimsonGlow else favoriteInactiveColor,
                    modifier = Modifier.size(20.dp)
                )
            }
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .tactilePress(pressedScale = 0.92f, hapticFeedback = true, onClick = onPlayPause)
                    .clip(CircleShape)
                    .background(if (hasArtBackdrop) Color.White.copy(alpha = 0.16f) else accentColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = "Play or pause",
                    tint = iconColor,
                    modifier = Modifier.size(22.dp)
                )
            }
            IconButton(onClick = onNext, modifier = Modifier.size(38.dp)) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = "Next",
                    tint = iconColor
                )
            }
        }

        LinearProgressIndicator(
            progress = { smoothProgress },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(3.dp),
            color = if (hasArtBackdrop) Color.White else accentColor,
            trackColor = Color.White.copy(alpha = 0.18f)
        )
    }
}
