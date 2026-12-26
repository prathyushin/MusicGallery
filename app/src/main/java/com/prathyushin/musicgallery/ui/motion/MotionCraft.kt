package com.prathyushin.musicgallery.ui.motion

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.sign
import kotlinx.coroutines.launch

/**
 * Design Engineering & Motion Physics Kit for Music Gallery.
 * Built around interruptible critically damped springs, asymmetric enter/exit timing,
 * GPU-only tactile press feedback, continuous signal smoothing, and reduced-motion respect.
 */
object MotionCraft {

    const val ENTER_DURATION_MS = 240
    const val EXIT_DURATION_MS = 150

    object Springs {
        /** Fast, crisp response for tactile buttons, capsules, and tab pills (zero bounce). */
        fun <T> snappy(): SpringSpec<T> = spring(
            dampingRatio = 0.88f,
            stiffness = 620f
        )

        /** Smooth, critically damped motion for artwork scaling, mini-player height, and progress. */
        fun <T> smooth(): SpringSpec<T> = spring(
            dampingRatio = 0.94f,
            stiffness = 380f
        )

        /** Spatial deceleration for Now Playing stage and modal sheet arrivals. */
        fun <T> spatial(): SpringSpec<T> = spring(
            dampingRatio = 0.90f,
            stiffness = 290f
        )

        /** Subtle tactile settle for media moments such as play/pause or favorite toggle. */
        fun <T> gentleMedia(): SpringSpec<T> = spring(
            dampingRatio = 0.76f,
            stiffness = 460f
        )
    }

    /** Asymmetric enter transition: calm spring arrival with smooth fade. */
    fun sheetEnter(reducedMotion: Boolean = false): EnterTransition {
        if (reducedMotion) return fadeIn(tween(120))
        return slideInVertically(
            initialOffsetY = { it / 6 },
            animationSpec = spring(dampingRatio = 0.90f, stiffness = 300f)
        ) + fadeIn(tween(ENTER_DURATION_MS, easing = FastOutSlowInEasing))
    }

    /** Asymmetric exit transition: faster, decisive dismissal so chrome never lingers. */
    fun sheetExit(reducedMotion: Boolean = false): ExitTransition {
        if (reducedMotion) return fadeOut(tween(90))
        return slideOutVertically(
            targetOffsetY = { it / 8 },
            animationSpec = tween(EXIT_DURATION_MS, easing = FastOutLinearInEasing)
        ) + fadeOut(tween(EXIT_DURATION_MS, easing = FastOutLinearInEasing))
    }

    /** Optical cross-swap for Artwork <-> Synced Lyrics without abrupt layout shifts. */
    fun contentSwap(reducedMotion: Boolean = false): ContentTransform {
        if (reducedMotion) {
            return fadeIn(tween(110)) togetherWith fadeOut(tween(90))
        }
        val enter = fadeIn(tween(ENTER_DURATION_MS, easing = FastOutSlowInEasing)) +
            scaleIn(initialScale = 0.97f, animationSpec = Springs.smooth())
        val exit = fadeOut(tween(EXIT_DURATION_MS, easing = FastOutLinearInEasing)) +
            scaleOut(targetScale = 0.985f, animationSpec = tween(EXIT_DURATION_MS))
        return enter togetherWith exit
    }

    /** Reads Android's system animator scale so reduced-motion preferences are honored everywhere. */
    fun isReducedMotionEnabled(context: Context): Boolean {
        return runCatching {
            val scale = Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            )
            scale <= 0.05f
        }.getOrDefault(false)
    }
}

/**
 * Pure exponential low-pass smoother (Ola-style) for high-frequency audio telemetry
 * and progress signals so visual meters glide smoothly without jitter.
 */
class SmoothSignalFilter(
    initialValue: Float = 0f,
    private val smoothingFactor: Float = 0.22f
) {
    private val alpha = smoothingFactor.coerceIn(0.02f, 1.0f)
    var current: Float = initialValue
        private set

    fun step(target: Float, min: Float = 0f, max: Float = 1f): Float {
        val clamped = target.coerceIn(min, max)
        current += (clamped - current) * alpha
        return current
    }

    fun reset(value: Float) {
        current = value
    }
}

@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) { MotionCraft.isReducedMotionEnabled(context) }
}

/**
 * Continuous interruptible float interpolation for playback progress bars and live meters.
 */
@Composable
fun rememberSmoothFloat(
    targetValue: Float,
    reducedMotion: Boolean = rememberReducedMotion(),
    label: String = "smoothFloat"
): Float {
    val animated by animateFloatAsState(
        targetValue = targetValue,
        animationSpec = if (reducedMotion) snap() else MotionCraft.Springs.smooth(),
        label = label
    )
    return animated
}

/**
 * GPU-only tactile press compression (`scale(0.965f)` by default) with interruptible spring release.
 * Causes zero layout passes and honors system reduced-motion settings.
 */
fun Modifier.tactilePress(
    pressedScale: Float = 0.965f,
    enabled: Boolean = true,
    hapticFeedback: Boolean = false,
    onClick: () -> Unit
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val reducedMotion = rememberReducedMotion()
    val haptics = LocalHapticFeedback.current

    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled && !reducedMotion) pressedScale else 1f,
        animationSpec = if (reducedMotion) snap() else MotionCraft.Springs.snappy(),
        label = "tactilePressScale"
    )

    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled
        ) {
            if (hapticFeedback) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            onClick()
        }
}

/** Convenience helper for concentric nested corner radius calculation. */
fun concentricInnerRadius(outerRadius: Dp, padding: Dp): Dp {
    val diff = outerRadius - padding
    return if (diff.value > 4f) diff else Dp(4f)
}

/**
 * Classic iOS-style rubber-banding resistance curve:
 * `f(x, d) = (x * d * c) / (d + c * |x|)`
 *
 * Smoothly resists as the user pulls further past a list boundary, staying strictly
 * bounded below [maxPullPx] while preserving sign symmetry and zero-crossing continuity.
 */
fun rubberBandOffset(
    rawOverscrollPx: Float,
    maxPullPx: Float,
    resistance: Float = 0.55f
): Float {
    if (maxPullPx <= 0f || resistance <= 0f || rawOverscrollPx == 0f) return 0f
    val absRaw = abs(rawOverscrollPx)
    val damped = (absRaw * maxPullPx * resistance) / (maxPullPx + resistance * absRaw)
    return if (rawOverscrollPx >= 0f) damped else -damped
}

/**
 * Built-in Apple-style rubber-band overscroll (always enabled for all users; no user-facing toggle).
 */
val LocalElasticOverscrollEnabled = compositionLocalOf { true }

/**
 * Pure check for whether a scrollable list actually overflows the viewport.
 * Short lists (e.g., 2 songs that fit on screen without scrolling) stay completely still
 * instead of bouncing unnecessarily.
 */
fun shouldEnableElasticOverscroll(
    canScrollForward: Boolean,
    canScrollBackward: Boolean
): Boolean = canScrollForward || canScrollBackward

/**
 * Convenience overload for [LazyListState]: automatically activates rubber-band bounce
 * ONLY when the list actually overflows the screen (e.g., scrolling a long song library),
 * and stays completely still on short lists that fit on one screen.
 */
fun Modifier.elasticOverscroll(
    listState: LazyListState,
    maxPull: Dp = 72.dp,
    enabled: Boolean = true
): Modifier = elasticOverscroll(
    maxPull = maxPull,
    enabled = enabled,
    canScroll = {
        shouldEnableElasticOverscroll(
            canScrollForward = listState.canScrollForward,
            canScrollBackward = listState.canScrollBackward
        )
    }
)

/**
 * GPU-only Apple-style elastic overscroll bounce ("rubber-banding") for scrollable lists.
 *
 * Intercepts leftover drag/fling past the top or bottom edge via [NestedScrollConnection],
 * translates the content smoothly with progressive rubber-band resistance on the render thread
 * (`graphicsLayer`), and springs back cleanly on release. Respects [LocalElasticOverscrollEnabled],
 * [canScroll], and the system Reduced Motion preference.
 */
fun Modifier.elasticOverscroll(
    maxPull: Dp = 72.dp,
    enabled: Boolean = true,
    canScroll: () -> Boolean = { true }
): Modifier = composed {
    val reducedMotion = rememberReducedMotion()
    val globallyEnabled = LocalElasticOverscrollEnabled.current
    if (!enabled || !globallyEnabled || reducedMotion) return@composed this

    val scope = rememberCoroutineScope()
    val maxPullPx = with(LocalDensity.current) { maxPull.toPx() }
    val visualOffset = remember { Animatable(0f) }
    var rawOverscroll by remember { mutableFloatStateOf(0f) }

    val connection = remember(maxPullPx, canScroll) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput || rawOverscroll == 0f || available.y == 0f) {
                    return Offset.Zero
                }
                // User is dragging back toward resting position: unwind overscroll before normal scrolling.
                val movingBack = (rawOverscroll > 0f && available.y < 0f) ||
                    (rawOverscroll < 0f && available.y > 0f)
                if (!movingBack) return Offset.Zero

                val previousRaw = rawOverscroll
                val nextRaw = previousRaw + available.y
                val consumedY = if (sign(nextRaw) != sign(previousRaw) && nextRaw != 0f) {
                    rawOverscroll = 0f
                    -previousRaw
                } else {
                    rawOverscroll = nextRaw
                    available.y
                }
                val target = rubberBandOffset(rawOverscroll, maxPullPx)
                scope.launch { visualOffset.snapTo(target) }
                return Offset(0f, consumedY)
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (source != NestedScrollSource.UserInput || available.y == 0f || !canScroll()) {
                    return Offset.Zero
                }
                rawOverscroll += available.y
                val target = rubberBandOffset(rawOverscroll, maxPullPx)
                scope.launch { visualOffset.snapTo(target) }
                return Offset(0f, available.y)
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (rawOverscroll != 0f || visualOffset.value != 0f) {
                    rawOverscroll = 0f
                    scope.launch {
                        visualOffset.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(dampingRatio = 0.78f, stiffness = 360f)
                        )
                    }
                    return Velocity(0f, available.y)
                }
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (rawOverscroll != 0f || visualOffset.value != 0f) {
                    rawOverscroll = 0f
                    scope.launch {
                        visualOffset.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(dampingRatio = 0.78f, stiffness = 360f)
                        )
                    }
                    return Velocity(0f, available.y)
                }
                if (abs(available.y) > 250f && canScroll()) {
                    val bump = (available.y * 0.016f).coerceIn(-maxPullPx * 0.42f, maxPullPx * 0.42f)
                    scope.launch {
                        visualOffset.animateTo(
                            targetValue = bump,
                            animationSpec = spring(dampingRatio = 0.92f, stiffness = 520f)
                        )
                        visualOffset.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(dampingRatio = 0.78f, stiffness = 340f)
                        )
                    }
                    return Velocity(0f, available.y)
                }
                return Velocity.Zero
            }
        }
    }

    this
        .nestedScroll(connection)
        .graphicsLayer {
            translationY = visualOffset.value
        }
}
