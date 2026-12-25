package com.prathyushin.musicgallery.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.prathyushin.musicgallery.playback.ShuffleMode
import com.prathyushin.musicgallery.ui.LiquidColors

/**
 * Refined MONO-style horizontal row of 5 circular Liquid Glass actions:
 * Shuffle, Favorite/Pin (long-press pins a memory note), Play/Pause centerpiece, Queue, and More.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GlassActionRow(
    playing: Boolean,
    shuffleMode: ShuffleMode,
    isFavorite: Boolean,
    hasActiveTool: Boolean,
    contrast: MonoContrastTokens,
    onToggleShuffle: () -> Unit,
    onToggleFavorite: () -> Unit,
    onPinNote: () -> Unit,
    onPlayPause: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenMore: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current

    val playBtnScale by animateFloatAsState(
        targetValue = if (playing) 1f else 0.95f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
        label = "monoPlayScale"
    )
    val heartScale by animateFloatAsState(
        targetValue = if (isFavorite) 1.12f else 1f,
        animationSpec = spring(dampingRatio = 0.52f, stiffness = 480f),
        label = "monoHeartScale"
    )

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 1. Shuffle
        GlassCircleActionButton(
            icon = if (shuffleMode == ShuffleMode.SMART_SHUFFLE) MusicGalleryIcons.SmartQueue else Icons.Rounded.Shuffle,
            contentDescription = when (shuffleMode) {
                ShuffleMode.OFF -> "Shuffle off"
                ShuffleMode.SHUFFLE -> "Shuffle on"
                ShuffleMode.SMART_SHUFFLE -> "Smart Shuffle on"
            },
            active = shuffleMode != ShuffleMode.OFF,
            activeTint = contrast.accent,
            contrast = contrast,
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onToggleShuffle()
            }
        )

        // 2. Favorite / Pin (long-press pins a memory note)
        GlassCircleActionButton(
            icon = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            contentDescription = if (isFavorite) "Remove from favorites" else "Add to favorites",
            active = isFavorite,
            activeTint = LiquidColors.CrimsonGlow,
            contrast = contrast,
            iconScale = heartScale,
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onToggleFavorite()
            },
            onLongClick = {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onPinNote()
            }
        )

        // 3. Play / Pause primary centerpiece
        val playInteraction = remember { MutableInteractionSource() }
        Box(
            modifier = Modifier
                .size(66.dp)
                .liquidGlassPressScale(playInteraction, pressedScale = 0.94f)
                .graphicsLayer {
                    scaleX = playBtnScale
                    scaleY = playBtnScale
                }
                .clip(CircleShape)
                .background(contrast.primaryButtonFill)
                .border(0.75.dp, Color.White.copy(alpha = 0.45f), CircleShape)
                .combinedClickable(
                    interactionSource = playInteraction,
                    indication = null,
                    role = Role.Button,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onPlayPause()
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (playing) "Pause" else "Play",
                tint = contrast.primaryButtonContent,
                modifier = Modifier.size(32.dp)
            )
        }

        // 4. Queue
        GlassCircleActionButton(
            icon = Icons.Rounded.QueueMusic,
            contentDescription = "Open queue",
            active = false,
            activeTint = contrast.accent,
            contrast = contrast,
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onOpenQueue()
            }
        )

        // 5. More (Lyrics, Video, EQ, Timer, Repeat, Tools)
        GlassCircleActionButton(
            icon = Icons.Rounded.MoreHoriz,
            contentDescription = "More playback options",
            active = hasActiveTool,
            activeTint = contrast.accent,
            contrast = contrast,
            showDotWhenActive = true,
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onOpenMore()
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GlassCircleActionButton(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    activeTint: Color,
    contrast: MonoContrastTokens,
    size: Dp = 50.dp,
    iconScale: Float = 1f,
    showDotWhenActive: Boolean = false,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    val fill = if (active && !showDotWhenActive) {
        activeTint.copy(alpha = 0.22f)
    } else {
        contrast.glassFill
    }
    val borderBrush = Brush.linearGradient(
        colors = listOf(
            if (active && !showDotWhenActive) activeTint.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.34f),
            Color.White.copy(alpha = 0.08f),
            contrast.glassBorder
        )
    )

    Box(
        modifier = Modifier
            .size(size)
            .liquidGlassPressScale(interactionSource, pressedScale = 0.93f)
            .clip(CircleShape)
            .background(fill)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.14f),
                        Color.Transparent
                    )
                )
            )
            .border(0.75.dp, borderBrush, CircleShape)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
                onLongClick = onLongClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(contentAlignment = Alignment.TopEnd) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (active && !showDotWhenActive) activeTint else Color.White.copy(alpha = 0.90f),
                modifier = Modifier
                    .size(22.dp)
                    .graphicsLayer {
                        scaleX = iconScale
                        scaleY = iconScale
                    }
            )
            if (showDotWhenActive && active) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(activeTint)
                )
            }
        }
    }
}
