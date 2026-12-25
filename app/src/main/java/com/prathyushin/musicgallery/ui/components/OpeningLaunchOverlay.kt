package com.prathyushin.musicgallery.ui.components

import android.graphics.BitmapFactory
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.prathyushin.musicgallery.R
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Process-level cold-launch gate ensuring the opening logo reveal plays ONLY ONCE
 * on a genuine cold application launch — never on configuration changes, returning to
 * the home screen, or warm restarts while background music playback is active.
 */
object OpeningLaunchGate {
    private val consumed = AtomicBoolean(false)

    fun consumeColdLaunch(): Boolean = consumed.compareAndSet(false, true)

    fun markCompleted() {
        consumed.set(true)
    }

    internal fun resetForTesting() {
        consumed.set(false)
    }
}

internal data class OpeningLaunchFrame(
    val trunkProgress: Float,
    val baseFlareProgress: Float,
    val lowerRightBranch: Float,
    val lowerRightTwig: Float,
    val midLeftBranch: Float,
    val midLeftTwig: Float,
    val upperRightBranch: Float,
    val upperRightTwig: Float,
    val topLeftCrown: Float,
    val treeComplete: Boolean,
    val musicWordProgress: Float,
    val galleryWordProgress: Float,
    val wordmarkComplete: Boolean,
    val exitProgress: Float
)

/**
 * Pure, deterministic Apple-inspired motion timeline for the Music Gallery opening reveal:
 *  - 0.00s..0.08s: Clean pure white canvas breath
 *  - 0.08s..1.05s: Phase 1 — Organic tree emergence (trunk upward, then each branch outward)
 *  - 1.06s..1.84s: Phase 2 — Calligraphic handwritten "Music Gallery" stroke-reveal (two-word cadence)
 *  - 1.84s..2.14s: Phase 3 — Calm centered hold of the completed logo
 *  - 2.14s..2.48s: Seamless pure-opacity fade into the existing home screen
 */
internal object OpeningLaunchTimeline {
    const val TOTAL_DURATION_MS = 2480
    const val REDUCED_HOLD_END_SEC = 2.14f

    fun evaluate(seconds: Float): OpeningLaunchFrame {
        val trunk = easeOutQuart(clamp01((seconds - 0.08f) / 0.64f))
        val baseFlare = easeOutCubic(clamp01((seconds - 0.08f) / 0.24f))
        val lrBranch = easeOutCubic(clamp01((seconds - 0.30f) / 0.44f))
        val lrTwig = easeOutCubic(clamp01((seconds - 0.50f) / 0.34f))
        val mlBranch = easeOutCubic(clamp01((seconds - 0.38f) / 0.44f))
        val mlTwig = easeOutCubic(clamp01((seconds - 0.56f) / 0.34f))
        val urBranch = easeOutCubic(clamp01((seconds - 0.52f) / 0.42f))
        val urTwig = easeOutCubic(clamp01((seconds - 0.68f) / 0.32f))
        val tlCrown = easeOutCubic(clamp01((seconds - 0.60f) / 0.42f))

        val musicWord = easeInOutSine(clamp01((seconds - 1.06f) / 0.34f))
        val galleryWord = easeInOutSine(clamp01((seconds - 1.47f) / 0.37f))
        val exit = easeInOutCubic(clamp01((seconds - 2.14f) / 0.34f))

        return OpeningLaunchFrame(
            trunkProgress = trunk,
            baseFlareProgress = baseFlare,
            lowerRightBranch = lrBranch,
            lowerRightTwig = lrTwig,
            midLeftBranch = mlBranch,
            midLeftTwig = mlTwig,
            upperRightBranch = urBranch,
            upperRightTwig = urTwig,
            topLeftCrown = tlCrown,
            treeComplete = seconds >= 1.05f,
            musicWordProgress = musicWord,
            galleryWordProgress = galleryWord,
            wordmarkComplete = seconds >= 1.84f,
            exitProgress = exit
        )
    }

    fun clamp01(v: Float): Float = v.coerceIn(0f, 1f)

    fun easeOutCubic(t: Float): Float {
        val x = clamp01(t)
        return 1f - (1f - x).pow(3)
    }

    fun easeOutQuart(t: Float): Float {
        val x = clamp01(t)
        return 1f - (1f - x).pow(4)
    }

    fun easeInOutCubic(t: Float): Float {
        val x = clamp01(t)
        return if (x < 0.5f) 4f * x * x * x else 1f - (-2f * x + 2f).pow(3) / 2f
    }

    fun easeInOutSine(t: Float): Float {
        val x = clamp01(t)
        return -(cos(PI * x).toFloat() - 1f) / 2f
    }
}

private data class BranchStrokeSpec(
    val points: List<Pair<Float, Float>>,
    val widthFraction: Float
)

/**
 * Exact normalized centerline skeleton of `R.drawable.mg_launch_tree` (512x512).
 * Used as directional `PathMeasure` masks over the original tree bitmap so every
 * branch grows along its own organic curve while retaining 100% original geometry.
 */
private object TreeSkeletonGeometry {
    val baseLeft = BranchStrokeSpec(
        points = listOf(0.505f to 0.905f, 0.440f to 0.906f, 0.380f to 0.914f),
        widthFraction = 0.088f
    )
    val baseRight = BranchStrokeSpec(
        points = listOf(0.505f to 0.905f, 0.568f to 0.906f, 0.628f to 0.914f),
        widthFraction = 0.088f
    )
    val trunk = BranchStrokeSpec(
        points = listOf(
            0.505f to 0.918f,
            0.506f to 0.800f,
            0.504f to 0.660f,
            0.502f to 0.520f,
            0.505f to 0.390f,
            0.510f to 0.300f,
            0.495f to 0.215f,
            0.486f to 0.135f,
            0.495f to 0.070f
        ),
        widthFraction = 0.130f
    )
    val lowerRightMain = BranchStrokeSpec(
        points = listOf(0.515f to 0.660f, 0.562f to 0.612f, 0.628f to 0.562f, 0.720f to 0.532f, 0.830f to 0.476f),
        widthFraction = 0.092f
    )
    val lowerRightTwig = BranchStrokeSpec(
        points = listOf(0.635f to 0.555f, 0.675f to 0.502f, 0.732f to 0.443f),
        widthFraction = 0.072f
    )
    val midLeftMain = BranchStrokeSpec(
        points = listOf(0.492f to 0.545f, 0.452f to 0.478f, 0.395f to 0.428f, 0.312f to 0.398f, 0.200f to 0.334f),
        widthFraction = 0.092f
    )
    val midLeftTwig = BranchStrokeSpec(
        points = listOf(0.365f to 0.415f, 0.340f to 0.362f, 0.310f to 0.302f),
        widthFraction = 0.072f
    )
    val upperRightMain = BranchStrokeSpec(
        points = listOf(0.514f to 0.320f, 0.562f to 0.272f, 0.622f to 0.228f, 0.686f to 0.168f, 0.724f to 0.123f),
        widthFraction = 0.088f
    )
    val upperRightTwig = BranchStrokeSpec(
        points = listOf(0.612f to 0.238f, 0.680f to 0.230f, 0.744f to 0.208f),
        widthFraction = 0.072f
    )
    val topLeftCrown = BranchStrokeSpec(
        points = listOf(0.488f to 0.215f, 0.452f to 0.172f, 0.414f to 0.132f, 0.386f to 0.092f),
        widthFraction = 0.072f
    )

    val allSpecs = listOf(
        baseLeft, baseRight, trunk,
        lowerRightMain, lowerRightTwig,
        midLeftMain, midLeftTwig,
        upperRightMain, upperRightTwig,
        topLeftCrown
    )

    fun buildScaledPath(spec: BranchStrokeSpec, left: Float, top: Float, size: Float): Path {
        val path = Path()
        val pts = spec.points
        if (pts.isEmpty()) return path
        path.moveTo(left + pts[0].first * size, top + pts[0].second * size)
        if (pts.size == 2) {
            path.lineTo(left + pts[1].first * size, top + pts[1].second * size)
        } else {
            for (i in 1 until pts.size - 1) {
                val x1 = left + pts[i].first * size
                val y1 = top + pts[i].second * size
                val x2 = left + pts[i + 1].first * size
                val y2 = top + pts[i + 1].second * size
                path.quadraticTo(x1, y1, (x1 + x2) * 0.5f, (y1 + y2) * 0.5f)
            }
            val last = pts.last()
            path.lineTo(left + last.first * size, top + last.second * size)
        }
        return path
    }
}

/**
 * Minimal, Apple-inspired cold-launch logo reveal for Music Gallery.
 *
 * Contains ONLY:
 *  - Clean pure white background (#FFFFFF)
 *  - Original black tree emblem without its surrounding circle (`R.drawable.mg_launch_tree`)
 *  - Original black handwritten "Music Gallery" wordmark (`R.drawable.mg_launch_wordmark`)
 *
 * Zero glow, zero bounce, zero 3D/zoom, zero shadows, zero extra text or decorative effects.
 */
@Composable
fun OpeningLaunchOverlay(
    reducedMotion: Boolean = false,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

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

    val blackTint = remember { ColorFilter.tint(Color.Black) }
    val pathMeasure = remember { PathMeasure() }
    val segmentPath = remember { Path() }
    val slantedMaskPath = remember { Path() }
    val cachedBranchPaths = remember { HashMap<Int, Path>(12) }
    val cachedLayoutKey = remember { FloatArray(3) { Float.NaN } }
    val clockSeconds = remember { Animatable(0f) }

    DisposableEffect(Unit) {
        onDispose {
            OpeningLaunchGate.markCompleted()
        }
    }

    LaunchedEffect(reducedMotion) {
        if (reducedMotion) {
            // Respect system reduced-motion: calm brief hold of the finished mark, then smooth fade
            clockSeconds.snapTo(1.88f)
            clockSeconds.animateTo(
                targetValue = OpeningLaunchTimeline.TOTAL_DURATION_MS / 1000f,
                animationSpec = tween(durationMillis = 480, easing = LinearEasing)
            )
            OpeningLaunchGate.markCompleted()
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
        OpeningLaunchGate.markCompleted()
        onFinished()
    }

    val frame = OpeningLaunchTimeline.evaluate(clockSeconds.value)
    val overlayAlpha = 1f - frame.exitProgress

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = overlayAlpha
                compositingStrategy = CompositingStrategy.Offscreen
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (w <= 1f || h <= 1f) return@Canvas
            val minDim = minOf(w, h)
            val cx = w * 0.5f

            // Pure white background
            drawRect(color = Color.White)

            // Responsive, balanced lockup dimensions centered horizontally & vertically
            val treeSize = (minDim * 0.42f).coerceIn(124.dp.toPx(), 196.dp.toPx())
            val wordAspect = if (wordmarkBitmap != null && wordmarkBitmap.width > 0) {
                wordmarkBitmap.height.toFloat() / wordmarkBitmap.width.toFloat()
            } else {
                183f / 640f
            }
            val wordW = (treeSize * 1.38f).coerceAtMost(w * 0.72f)
            val wordH = wordW * wordAspect
            val gap = treeSize * 0.10f

            // Optical vertical centering of the combined tree + wordmark composition
            val totalHeight = treeSize + gap + wordH
            val topY = (h - totalHeight) * 0.5f
            val treeLeft = cx - treeSize * 0.5f
            val treeTop = topY
            val wordLeft = cx - wordW * 0.5f
            val wordTop = treeTop + treeSize + gap

            // Phase 1: Original black tree emblem (without surrounding circle)
            if (treeBitmap != null && frame.trunkProgress > 0.001f) {
                val dstSize = IntSize(treeSize.roundToInt(), treeSize.roundToInt())
                val dstOffset = IntOffset(treeLeft.roundToInt(), treeTop.roundToInt())

                if (frame.treeComplete) {
                    drawImage(
                        image = treeBitmap,
                        dstOffset = dstOffset,
                        dstSize = dstSize,
                        colorFilter = blackTint,
                        filterQuality = FilterQuality.High
                    )
                } else {
                    // Draw directional trunk & branch growth masks into offscreen layer, then SrcIn original black tree
                    if (cachedLayoutKey[0] != treeLeft || cachedLayoutKey[1] != treeTop || cachedLayoutKey[2] != treeSize) {
                        cachedLayoutKey[0] = treeLeft
                        cachedLayoutKey[1] = treeTop
                        cachedLayoutKey[2] = treeSize
                        cachedBranchPaths.clear()
                        TreeSkeletonGeometry.allSpecs.forEachIndexed { idx, spec ->
                            cachedBranchPaths[idx] = TreeSkeletonGeometry.buildScaledPath(spec, treeLeft, treeTop, treeSize)
                        }
                    }
                    drawDirectionalTreeGrowth(
                        treeBitmap = treeBitmap,
                        dstOffset = dstOffset,
                        dstSize = dstSize,
                        treeLeft = treeLeft,
                        treeTop = treeTop,
                        treeSize = treeSize,
                        frame = frame,
                        blackTint = blackTint,
                        cachedBranchPaths = cachedBranchPaths,
                        pathMeasure = pathMeasure,
                        segmentPath = segmentPath
                    )
                }
            }

            // Phase 2: Original black handwritten "Music Gallery" wordmark with calligraphic stroke-reveal
            if (wordmarkBitmap != null && frame.musicWordProgress > 0.001f) {
                val wordDstOffset = IntOffset(wordLeft.roundToInt(), wordTop.roundToInt())
                val wordDstSize = IntSize(wordW.roundToInt(), wordH.roundToInt())

                if (frame.wordmarkComplete) {
                    drawImage(
                        image = wordmarkBitmap,
                        dstOffset = wordDstOffset,
                        dstSize = wordDstSize,
                        colorFilter = blackTint,
                        filterQuality = FilterQuality.High
                    )
                } else {
                    // Natural two-word signature sweep with ~20° cursive pen slant matching the real script
                    val musicEndNorm = 0.492f
                    val galleryStartNorm = 0.504f
                    val slantPx = wordH * 0.34f
                    val featherPx = (wordW * 0.042f).coerceAtLeast(6f)

                    val activeEdgeX = if (frame.galleryWordProgress <= 0.001f) {
                        wordLeft + wordW * (0.042f + (musicEndNorm - 0.042f) * frame.musicWordProgress)
                    } else {
                        wordLeft + wordW * (galleryStartNorm + (1.01f - galleryStartNorm) * frame.galleryWordProgress)
                    }

                    slantedMaskPath.reset()
                    slantedMaskPath.moveTo(wordLeft - slantPx, wordTop - 2f)
                    slantedMaskPath.lineTo(activeEdgeX + slantPx * 0.5f, wordTop - 2f)
                    slantedMaskPath.lineTo(activeEdgeX - slantPx * 0.5f, wordTop + wordH + 2f)
                    slantedMaskPath.lineTo(wordLeft - slantPx, wordTop + wordH + 2f)
                    slantedMaskPath.close()

                    clipPath(slantedMaskPath) {
                        drawImage(
                            image = wordmarkBitmap,
                            dstOffset = wordDstOffset,
                            dstSize = wordDstSize,
                            colorFilter = blackTint,
                            filterQuality = FilterQuality.High
                        )
                        // Subtle ink-tip feather along the active writing front (zero glow)
                        val fadeStart = (activeEdgeX - featherPx).coerceAtLeast(wordLeft)
                        val fadeEnd = (activeEdgeX + slantPx * 0.45f).coerceAtLeast(fadeStart + 1f)
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(Color.Transparent, Color.White),
                                startX = fadeStart,
                                endX = fadeEnd
                            ),
                            topLeft = Offset(fadeStart, wordTop - 2f),
                            size = Size((fadeEnd - fadeStart).coerceAtLeast(1f), wordH + 4f),
                            blendMode = BlendMode.SrcOver
                        )
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawDirectionalTreeGrowth(
    treeBitmap: androidx.compose.ui.graphics.ImageBitmap,
    dstOffset: IntOffset,
    dstSize: IntSize,
    treeLeft: Float,
    treeTop: Float,
    treeSize: Float,
    frame: OpeningLaunchFrame,
    blackTint: ColorFilter,
    cachedBranchPaths: Map<Int, Path>,
    pathMeasure: PathMeasure,
    segmentPath: Path
) {
    // Draw the directional growth mask first in transparent-background coordinates,
    // then composite the original tree bitmap strictly inside the grown branches (SrcIn)
    // using an isolated saveLayer via clip + offscreen white-canvas preservation.
    drawContext.canvas.saveLayer(
        androidx.compose.ui.geometry.Rect(
            left = treeLeft - 4f,
            top = treeTop - 4f,
            right = treeLeft + treeSize + 4f,
            bottom = treeTop + treeSize + 4f
        ),
        androidx.compose.ui.graphics.Paint()
    )
    try {
        drawImage(
            image = treeBitmap,
            dstOffset = dstOffset,
            dstSize = dstSize,
            colorFilter = blackTint,
            filterQuality = FilterQuality.High
        )

        // Compose all active growth strokes into a single combined mask layer
        drawContext.canvas.saveLayer(
            androidx.compose.ui.geometry.Rect(
                left = treeLeft - 4f,
                top = treeTop - 4f,
                right = treeLeft + treeSize + 4f,
                bottom = treeTop + treeSize + 4f
            ),
            androidx.compose.ui.graphics.Paint().apply {
                blendMode = BlendMode.DstIn
            }
        )
        try {
            fun drawMaskSegment(specIndex: Int, spec: BranchStrokeSpec, progress: Float) {
                if (progress <= 0.001f) return
                val fullPath = cachedBranchPaths[specIndex] ?: return
                pathMeasure.setPath(fullPath, forceClosed = false)
                val len = pathMeasure.length
                if (len <= 0f) return
                segmentPath.reset()
                pathMeasure.getSegment(0f, len * progress.coerceIn(0f, 1f), segmentPath, startWithMoveTo = true)
                drawPath(
                    path = segmentPath,
                    color = Color.Black,
                    style = Stroke(
                        width = spec.widthFraction * treeSize,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }

            drawMaskSegment(0, TreeSkeletonGeometry.baseLeft, frame.baseFlareProgress)
            drawMaskSegment(1, TreeSkeletonGeometry.baseRight, frame.baseFlareProgress)
            drawMaskSegment(2, TreeSkeletonGeometry.trunk, frame.trunkProgress)
            drawMaskSegment(3, TreeSkeletonGeometry.lowerRightMain, frame.lowerRightBranch)
            drawMaskSegment(4, TreeSkeletonGeometry.lowerRightTwig, frame.lowerRightTwig)
            drawMaskSegment(5, TreeSkeletonGeometry.midLeftMain, frame.midLeftBranch)
            drawMaskSegment(6, TreeSkeletonGeometry.midLeftTwig, frame.midLeftTwig)
            drawMaskSegment(7, TreeSkeletonGeometry.upperRightMain, frame.upperRightBranch)
            drawMaskSegment(8, TreeSkeletonGeometry.upperRightTwig, frame.upperRightTwig)
            drawMaskSegment(9, TreeSkeletonGeometry.topLeftCrown, frame.topLeftCrown)
        } finally {
            drawContext.canvas.restore()
        }
    } finally {
        drawContext.canvas.restore()
    }
}
