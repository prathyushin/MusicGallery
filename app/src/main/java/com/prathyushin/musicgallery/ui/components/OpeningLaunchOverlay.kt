package com.prathyushin.musicgallery.ui.components

import android.graphics.BitmapFactory
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.prathyushin.musicgallery.R
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

internal data class OpeningLaunchFrame(
    val waveProgress: Float,
    val mergeProgress: Float,
    val treeProgress: Float,
    val ringProgress: Float,
    val scriptProgress: Float,
    val exitProgress: Float
)

internal object OpeningLaunchTimeline {
    const val TOTAL_DURATION_MS = 1950

    fun evaluate(seconds: Float): OpeningLaunchFrame = OpeningLaunchFrame(
        waveProgress = clamp01(seconds / 0.42f),
        mergeProgress = clamp01((seconds - 0.28f) / 0.30f),
        treeProgress = clamp01((seconds - 0.38f) / 0.48f),
        ringProgress = clamp01((seconds - 0.46f) / 0.46f),
        scriptProgress = clamp01((seconds - 0.72f) / 0.78f),
        exitProgress = clamp01((seconds - 1.62f) / 0.33f)
    )

    fun clamp01(v: Float): Float = v.coerceIn(0f, 1f)

    fun easeOutCubic(t: Float): Float {
        val x = clamp01(t)
        return 1f - (1f - x).pow(3)
    }

    fun easeInOutCubic(t: Float): Float {
        val x = clamp01(t)
        return if (x < 0.5f) 4f * x * x * x else 1f - (-2f * x + 2f).pow(3) / 2f
    }

    fun easeOutBack(t: Float): Float {
        val x = clamp01(t)
        val c1 = 1.70158f
        val c3 = c1 + 1f
        return 1f + c3 * (x - 1f).pow(3) + c1 * (x - 1f).pow(2)
    }
}

/**
 * B1 Opening Launch Animation ("Soundwave to Living Tree") with clean
 * Apple "Hello"-style calligraphic write-on for the handwritten Music Gallery script.
 * Zero glow orbs or visual clutter — crisp pure white strokes on deep obsidian.
 */
@Composable
fun OpeningLaunchOverlay(
    reducedMotion: Boolean = false,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    val treeBitmap = remember(context) {
        runCatching {
            BitmapFactory.decodeResource(context.resources, R.drawable.mg_launch_tree)?.asImageBitmap()
        }.getOrNull()
    }
    val wordmarkBitmap = remember(context) {
        runCatching {
            BitmapFactory.decodeResource(context.resources, R.drawable.mg_launch_wordmark)?.asImageBitmap()
        }.getOrNull()
    }

    val clockSeconds = remember { Animatable(0f) }

    LaunchedEffect(reducedMotion) {
        if (reducedMotion) {
            clockSeconds.snapTo(1.50f)
            clockSeconds.animateTo(
                targetValue = 1.95f,
                animationSpec = tween(durationMillis = 360, easing = LinearEasing)
            )
            onFinished()
            return@LaunchedEffect
        }
        clockSeconds.animateTo(
            targetValue = OpeningLaunchTimeline.TOTAL_DURATION_MS / 1000f,
            animationSpec = tween(
                durationMillis = OpeningLaunchTimeline.TOTAL_DURATION_MS,
                easing = LinearEasing
            )
        )
        onFinished()
    }

    // Subtle tactile confirmation tick right as the script finishes writing
    LaunchedEffect(reducedMotion) {
        if (!reducedMotion) {
            kotlinx.coroutines.delay(1480L)
            runCatching { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
        }
    }

    val frame = OpeningLaunchTimeline.evaluate(clockSeconds.value)
    val overlayAlpha = 1f - OpeningLaunchTimeline.easeInOutCubic(frame.exitProgress)
    val exitScale = 1f + OpeningLaunchTimeline.easeInOutCubic(frame.exitProgress) * 0.035f

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = overlayAlpha
                scaleX = exitScale
                scaleY = exitScale
                compositingStrategy = CompositingStrategy.Offscreen
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cx = w * 0.5f
            val cy = h * 0.44f
            val emblemSize = (w * 0.44f).coerceIn(120.dp.toPx(), 176.dp.toPx())
            val ringRadius = emblemSize * 0.458f
            val strokePx = (emblemSize * 0.025f).coerceIn(2.6.dp.toPx(), 4.2.dp.toPx())

            // Pure obsidian background (matches values-v31/styles.xml with zero flash)
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF0C1018), Color(0xFF07090E)),
                    center = Offset(cx, cy),
                    radius = h * 0.72f
                )
            )

            // Phase 1: 5 minimal white audio equalizer bars converging into the trunk
            if (frame.mergeProgress < 0.99f) {
                val barAlpha = 1f - OpeningLaunchTimeline.easeInOutCubic(frame.mergeProgress)
                val spread = (1f - OpeningLaunchTimeline.easeInOutCubic(frame.mergeProgress)) * (emblemSize * 0.135f)
                val barWidth = (emblemSize * 0.034f).coerceIn(3.5.dp.toPx(), 5.5.dp.toPx())
                val baseHeights = floatArrayOf(0.20f, 0.34f, 0.48f, 0.31f, 0.17f)
                for (i in baseHeights.indices) {
                    val xOffset = (i - 2) * spread
                    val pulse = 0.65f + 0.35f * sin(frame.waveProgress * PI.toFloat() * 3f + i * 0.9f)
                    val barH = emblemSize * baseHeights[i] * pulse
                    drawRoundRect(
                        color = Color.White.copy(alpha = barAlpha),
                        topLeft = Offset(cx + xOffset - barWidth / 2f, cy - barH / 2f),
                        size = Size(barWidth, barH),
                        cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                    )
                }
            }

            // Phase 2: Living tree grows smoothly upward from the center trunk
            if (frame.treeProgress > 0f && treeBitmap != null) {
                val tp = OpeningLaunchTimeline.easeOutCubic(frame.treeProgress)
                val treeScale = 0.94f + 0.06f * OpeningLaunchTimeline.easeOutBack(frame.treeProgress)
                val half = emblemSize / 2f
                val clipTop = cy + half - emblemSize * tp
                clipRect(
                    left = cx - half - 4f,
                    top = clipTop,
                    right = cx + half + 4f,
                    bottom = cy + half + 4f
                ) {
                    withTransform({
                        translate(left = cx, top = cy)
                        scale(scaleX = treeScale, scaleY = treeScale, pivot = Offset.Zero)
                    }) {
                        val drawSize = emblemSize.roundToInt()
                        drawImage(
                            image = treeBitmap,
                            dstOffset = IntOffset((-drawSize / 2), (-drawSize / 2)),
                            dstSize = IntSize(drawSize, drawSize),
                            filterQuality = FilterQuality.High
                        )
                    }
                }
            }

            // Phase 3: Crisp white outer circle draws itself 360° cleanly (no glow orb)
            if (frame.ringProgress > 0f) {
                val sweep = OpeningLaunchTimeline.easeInOutCubic(frame.ringProgress) * 360f
                drawArc(
                    color = Color.White,
                    startAngle = -90f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = Offset(cx - ringRadius, cy - ringRadius),
                    size = Size(ringRadius * 2f, ringRadius * 2f),
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }

            // Phase 4: Apple "Hello"-style calligraphic write-on for "Music Gallery" (zero glow)
            if (frame.scriptProgress > 0.001f && wordmarkBitmap != null) {
                val aspect = wordmarkBitmap.height.toFloat() / wordmarkBitmap.width.toFloat().coerceAtLeast(1f)
                val wordW = (w * 0.56f).coerceIn(168.dp.toPx(), 236.dp.toPx())
                val wordH = wordW * aspect
                val x0 = cx - wordW / 2f
                val y0 = cy + emblemSize * 0.58f

                // Smooth calligraphic ink progression with zero circular glow
                val p = OpeningLaunchTimeline.easeInOutCubic(frame.scriptProgress)
                val feather = (wordW * 0.055f).coerceAtLeast(8f)
                val edgeX = x0 + (wordW + feather) * p

                // Draw crisp wordmark into an offscreen-composited region masked by a tight ink edge
                clipRect(
                    left = x0 - 2f,
                    top = y0 - 2f,
                    right = (edgeX + 2f).coerceAtMost(x0 + wordW + 2f),
                    bottom = y0 + wordH + 2f
                ) {
                    drawImage(
                        image = wordmarkBitmap,
                        dstOffset = IntOffset(x0.roundToInt(), y0.roundToInt()),
                        dstSize = IntSize(wordW.roundToInt(), wordH.roundToInt()),
                        filterQuality = FilterQuality.High
                    )
                    // Tight calligraphic ink-tip feather (no glow, pure smooth alpha fade at the active letter edge)
                    if (p < 0.995f) {
                        val fadeStart = (edgeX - feather).coerceAtLeast(x0)
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(Color.White, Color.Transparent),
                                startX = fadeStart,
                                endX = edgeX
                            ),
                            topLeft = Offset(fadeStart, y0 - 2f),
                            size = Size((edgeX - fadeStart).coerceAtLeast(1f), wordH + 4f),
                            blendMode = BlendMode.DstIn
                        )
                    }
                }
            }
        }
    }
}
