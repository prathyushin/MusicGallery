package com.prathyushin.musicgallery.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.prathyushin.musicgallery.ui.motion.rememberReducedMotion
import kotlin.math.PI
import kotlin.math.sin

/**
 * Google Material Design 3 Expressive Media Scrubber.
 *
 * Features the signature M3 vertical pill handle with track gap, rounded inactive capsule track,
 * and a smoothly animated wavy active progress track while playing (flattening seamlessly to a
 * crisp straight M3 capsule line when paused, scrubbing, or with reduced motion enabled).
 */
@Composable
fun Material3MediaScrubber(
    value: Float,
    playing: Boolean,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit = {},
    activeColor: Color = Color.White,
    inactiveColor: Color = Color.White.copy(alpha = 0.24f),
    thumbColor: Color = activeColor,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    val reducedMotion = rememberReducedMotion()
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(value.coerceIn(0f, 1f)) }
    val displayFraction = if (isDragging) dragFraction else value.coerceIn(0f, 1f)

    // Smoothly animate wave amplitude: lively M3 expressive wave while playing, flat when paused/dragging
    val waveAmplitudeFactor by animateFloatAsState(
        targetValue = if (playing && !isDragging && !reducedMotion) 1f else 0f,
        animationSpec = tween(durationMillis = 320),
        label = "m3WaveAmp"
    )

    val handleHeight by animateDpAsState(
        targetValue = if (isDragging) 24.dp else 18.dp,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 500f),
        label = "m3HandleHeight"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "m3WavePhase")
    val wavePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "m3Phase"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(34.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onValueChange(frac)
                    onValueChangeFinished()
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        dragFraction = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onValueChange(dragFraction)
                    },
                    onDragEnd = {
                        isDragging = false
                        onValueChangeFinished()
                    },
                    onDragCancel = {
                        isDragging = false
                        onValueChangeFinished()
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        dragFraction = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        onValueChange(dragFraction)
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp)
        ) {
            val w = size.width
            val cy = size.height / 2f
            val trackStrokePx = 4.dp.toPx()
            val handleWidthPx = 4.dp.toPx()
            val handleHeightPx = handleHeight.toPx()
            val gapPx = 5.dp.toPx()
            val padX = handleWidthPx / 2f + 1.dp.toPx()
            val usableW = (w - padX * 2f).coerceAtLeast(1f)
            val thumbX = padX + usableW * displayFraction

            // 1. Inactive Track (right side of M3 handle gap)
            val inactiveStart = (thumbX + handleWidthPx / 2f + gapPx).coerceAtMost(w - padX)
            if (inactiveStart < w - padX) {
                drawLine(
                    color = inactiveColor,
                    start = Offset(inactiveStart, cy),
                    end = Offset(w - padX, cy),
                    strokeWidth = trackStrokePx,
                    cap = StrokeCap.Round
                )
            }

            // 2. Active Track (left side of M3 handle gap) — M3 Expressive Wave or crisp straight capsule
            val activeEnd = (thumbX - handleWidthPx / 2f - gapPx).coerceAtLeast(padX)
            if (activeEnd > padX + 1f) {
                if (waveAmplitudeFactor > 0.02f) {
                    val maxAmpPx = 3.2.dp.toPx() * waveAmplitudeFactor
                    val wavelengthPx = 26.dp.toPx()
                    val stepPx = 3f
                    val path = Path()
                    var x = padX
                    var first = true
                    while (x <= activeEnd) {
                        val edgeFade = ((activeEnd - x) / 14.dp.toPx()).coerceIn(0f, 1f)
                        val startFade = ((x - padX) / 8.dp.toPx()).coerceIn(0f, 1f)
                        val localAmp = maxAmpPx * edgeFade * startFade
                        val y = cy + sin((x / wavelengthPx) * (2.0 * PI) - wavePhase).toFloat() * localAmp
                        if (first) {
                            path.moveTo(x, y)
                            first = false
                        } else {
                            path.lineTo(x, y)
                        }
                        x += stepPx
                    }
                    path.lineTo(activeEnd, cy)
                    drawPath(
                        path = path,
                        color = activeColor,
                        style = Stroke(width = trackStrokePx, cap = StrokeCap.Round)
                    )
                } else {
                    drawLine(
                        color = activeColor,
                        start = Offset(padX, cy),
                        end = Offset(activeEnd, cy),
                        strokeWidth = trackStrokePx,
                        cap = StrokeCap.Round
                    )
                }
            }

            // 3. Signature Material 3 Vertical Pill Handle
            drawRoundRect(
                color = thumbColor,
                topLeft = Offset(thumbX - handleWidthPx / 2f, cy - handleHeightPx / 2f),
                size = Size(handleWidthPx, handleHeightPx),
                cornerRadius = CornerRadius(handleWidthPx / 2f, handleWidthPx / 2f)
            )
        }
    }
}
