package com.prathyushin.musicgallery.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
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
    val minHeight by animateDpAsState(
        targetValue = if (playing) 70.dp else 66.dp,
        animationSpec = MotionCraft.Springs.smooth(),
        label = "miniPlayerHeight"
    )
    val smoothProgress = rememberSmoothFloat(progress.coerceIn(0f, 1f), label = "miniPlayerProgress")
    val shape = RoundedCornerShape(28.dp)
    val coverVersion by ArtworkRepository.coverUpdateVersion.collectAsState()
    var backdropBitmap by remember(track.id, track.albumId, coverVersion) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(track.id, track.albumId, coverVersion) {
        backdropBitmap = ArtworkRepository.loadBitmap(context, track)
    }

    val hasArtBackdrop = backdropBitmap != null || !track.artworkUri.isNullOrBlank()
    val titleColor = if (hasArtBackdrop) Color.White else LiquidColors.TextPrimary
    val subtitleColor = if (hasArtBackdrop) Color.White.copy(alpha = 0.82f) else LiquidColors.TextSecondary
    val iconColor = if (hasArtBackdrop) Color.White else LiquidColors.TextPrimary
    val favoriteInactiveColor = if (hasArtBackdrop) Color.White.copy(alpha = 0.84f) else LiquidColors.TextSecondary
    val borderColor = if (hasArtBackdrop) Color.White.copy(alpha = 0.22f) else LiquidColors.GlassBorder

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = minHeight)
            .clip(shape)
            .background(
                if (hasArtBackdrop) Color(0xCC0B141D) else Color(0x66121923)
            )
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.42f),
                        Color.White.copy(alpha = 0.10f),
                        Color.White.copy(alpha = 0.26f)
                    )
                ),
                shape = shape
            )
            .semantics { isTraversalGroup = true }
            .tactilePress(pressedScale = 0.985f, onClick = onOpen)
    ) {
        // Music Gallery full-bleed artwork backdrop with WCAG-hardened dark readability scrim
        when {
            backdropBitmap != null -> {
                Image(
                    bitmap = backdropBitmap!!.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize()
                )
            }
            !track.artworkUri.isNullOrBlank() -> {
                AsyncImage(
                    model = track.artworkUri,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize()
                )
            }
        }

        if (hasArtBackdrop) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color(0xE0071018),
                                Color(0xCC091520),
                                Color(0xD9060D14)
                            )
                        )
                    )
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = minHeight)
                .padding(start = 9.dp, end = 4.dp, top = 4.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            TrackArtwork(track = track, size = 44.dp, cornerRadius = 13.dp)
            AnimatedContent(
                targetState = track.id to (track.title to track.artist),
                transitionSpec = {
                    (fadeIn(tween(180)) + slideInVertically(
                        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)
                    ) { it / 3 }) togetherWith (fadeOut(tween(110)) + slideOutVertically { -it / 4 })
                },
                label = "miniPlayerTrackMeta",
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 10.dp, end = 4.dp)
                    .semantics(mergeDescendants = true) {
                        onClick(label = "Open now playing") {
                            onOpen()
                            true
                        }
                    }
            ) { (_, meta) ->
                Column {
                    Text(
                        text = meta.first,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = typeTokens.trackTitleRow,
                        color = titleColor
                    )
                    Text(
                        text = meta.second,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = typeTokens.albumMeta,
                        color = subtitleColor
                    )
                }
            }
            CompactTactileIconButton(
                onClick = onToggleFavorite,
                contentDescription = "Favorite track",
                visualSize = 36.dp,
                stateDescriptionText = if (isFavorite) "Favorited" else "Not favorited",
                onClickLabel = if (isFavorite) "Remove from favorites" else "Add to favorites"
            ) {
                Icon(
                    imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = null,
                    tint = if (isFavorite) LiquidColors.CrimsonGlow else favoriteInactiveColor,
                    modifier = Modifier.size(20.dp)
                )
            }
            CompactTactileIconButton(
                onClick = onPlayPause,
                contentDescription = if (playing) "Pause" else "Play",
                visualSize = 38.dp,
                containerColor = if (hasArtBackdrop) Color.White.copy(alpha = 0.18f) else accentColor.copy(alpha = 0.14f),
                stateDescriptionText = if (playing) "Playing" else "Paused",
                onClickLabel = if (playing) "Pause playback" else "Play track"
            ) {
                AnimatedContent(
                    targetState = playing,
                    transitionSpec = {
                        (scaleIn(initialScale = 0.80f, animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)) + fadeIn(tween(120))) togetherWith
                            (scaleOut(targetScale = 0.80f, animationSpec = tween(90)) + fadeOut(tween(90)))
                    },
                    label = "miniPlayPauseIcon"
                ) { isPlayingNow ->
                    Icon(
                        imageVector = if (isPlayingNow) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = iconColor,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            CompactTactileIconButton(
                onClick = onNext,
                contentDescription = "Next track",
                visualSize = 36.dp,
                onClickLabel = "Skip to next track"
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = null,
                    tint = iconColor,
                    modifier = Modifier.size(22.dp)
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
