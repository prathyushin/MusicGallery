package com.prathyushin.musicgallery.ui.glassplayer

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.prathyushin.musicgallery.ui.components.ArtworkPalette
import com.prathyushin.musicgallery.ui.motion.rememberReducedMotion
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * 4-blob album-art-sampled mesh gradient backdrop for `Glass_player`.
 * Smoothly crossfades over ~1.4s on track change and performs a gentle settling drift
 * before coming to rest, avoiding continuous full-screen GPU redraws when idle.
 */
@Composable
fun GlassPlayerMeshBackdrop(
    palette: ArtworkPalette,
    trackKey: Any?,
    modifier: Modifier = Modifier,
    colorFadeMillis: Int = 1400,
    driftMillis: Int = 6500
) {
    val reducedMotion = rememberReducedMotion()
    val targets = remember(palette) { GlassPlayerTokens.meshColorsFor(palette) }

    val colorSpec = tween<Color>(durationMillis = if (reducedMotion) 0 else colorFadeMillis, easing = FastOutSlowInEasing)
    val c0 by animateColorAsState(targets[0], animationSpec = colorSpec, label = "meshC0")
    val c1 by animateColorAsState(targets[1], animationSpec = colorSpec, label = "meshC1")
    val c2 by animateColorAsState(targets[2], animationSpec = colorSpec, label = "meshC2")
    val c3 by animateColorAsState(targets[3], animationSpec = colorSpec, label = "meshC3")

    val driftProgress = remember { Animatable(0f) }
    LaunchedEffect(trackKey, reducedMotion) {
        if (reducedMotion) {
            driftProgress.snapTo(1f)
        } else {
            driftProgress.snapTo(0f)
            driftProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = driftMillis, easing = FastOutSlowInEasing)
            )
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF07070A))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val baseRadius = min(w, h) * 0.92f
            val angle = driftProgress.value * (PI.toFloat() * 0.65f)

            val p0 = Offset(
                x = w * (0.22f + 0.14f * cos(angle)),
                y = h * (0.20f + 0.10f * sin(angle))
            )
            val p1 = Offset(
                x = w * (0.80f - 0.12f * sin(angle)),
                y = h * (0.28f + 0.12f * cos(angle))
            )
            val p2 = Offset(
                x = w * (0.26f + 0.12f * sin(angle * 0.8f)),
                y = h * (0.76f - 0.10f * cos(angle * 0.8f))
            )
            val p3 = Offset(
                x = w * (0.78f - 0.14f * cos(angle * 0.9f)),
                y = h * (0.78f - 0.08f * sin(angle * 0.9f))
            )

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(c0.copy(alpha = 0.78f), c0.copy(alpha = 0.24f), Color.Transparent),
                    center = p0,
                    radius = baseRadius
                ),
                radius = baseRadius,
                center = p0
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(c1.copy(alpha = 0.72f), c1.copy(alpha = 0.22f), Color.Transparent),
                    center = p1,
                    radius = baseRadius * 0.95f
                ),
                radius = baseRadius * 0.95f,
                center = p1
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(c2.copy(alpha = 0.74f), c2.copy(alpha = 0.20f), Color.Transparent),
                    center = p2,
                    radius = baseRadius * 1.05f
                ),
                radius = baseRadius * 1.05f,
                center = p2
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(c3.copy(alpha = 0.64f), c3.copy(alpha = 0.16f), Color.Transparent),
                    center = p3,
                    radius = baseRadius * 0.90f
                ),
                radius = baseRadius * 0.90f,
                center = p3
            )

            // Subtle contrast scrim so white typography and glass controls stay legible on bright art
            drawRect(
                brush = Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to Color.Black.copy(alpha = 0.28f),
                        0.45f to Color.Black.copy(alpha = 0.16f),
                        1.0f to Color.Black.copy(alpha = 0.48f)
                    )
                )
            )
        }
    }
}
