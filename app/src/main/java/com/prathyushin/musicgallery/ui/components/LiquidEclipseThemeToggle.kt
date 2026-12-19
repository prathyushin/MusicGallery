package com.prathyushin.musicgallery.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal data class EclipseTogglePhase(
    val progress: Float,       // 0f = Light (Sun left), 1f = Dark (Moon right)
    val eclipseGlow: Float,    // Peaks at 1f at midpoint (0.5f) for the warm golden solar eclipse ring
    val sunRayFactor: Float,   // 1f in Light Mode, retracts smoothly to 0f at midpoint
    val moonCrescent: Float,   // 1f in Dark Mode, opens smoothly from eclipse at midpoint
    val inactiveSunAlpha: Float,
    val inactiveMoonAlpha: Float
)

internal object EclipseToggleGeometry {
    fun computePhase(rawProgress: Float): EclipseTogglePhase {
        val p = rawProgress.coerceIn(0f, 1f)
        // Smooth bell curve peaking at p = 0.5f for the luminous golden solar eclipse ring
        val eclipse = sin(p * PI).toFloat().coerceIn(0f, 1f)
        val sunRay = ((0.52f - p) / 0.52f).coerceIn(0f, 1f)
        val moonReveal = ((p - 0.46f) / 0.54f).coerceIn(0f, 1f)
        val inactiveSun = ((p - 0.35f) / 0.65f).coerceIn(0f, 1f) * 0.52f
        val inactiveMoon = ((0.65f - p) / 0.65f).coerceIn(0f, 1f) * 0.50f
        return EclipseTogglePhase(
            progress = p,
            eclipseGlow = eclipse * eclipse, // sharper luminous peak around center
            sunRayFactor = sunRay,
            moonCrescent = moonReveal,
            inactiveSunAlpha = inactiveSun,
            inactiveMoonAlpha = inactiveMoon
        )
    }
}

/**
 * Tactile Liquid Glass Dark/Light Mode toggle with spring physics and a mid-travel
 * golden solar-eclipse morph between the Sun (Light Mode, left) and Crescent Moon (Dark Mode, right).
 */
@Composable
fun LiquidEclipseThemeToggle(
    isDarkMode: Boolean,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 96.dp,
    height: Dp = 48.dp
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val progress by animateFloatAsState(
        targetValue = if (isDarkMode) 1f else 0f,
        animationSpec = spring(
            dampingRatio = 0.78f,
            stiffness = 240f
        ),
        label = "eclipse_toggle_progress"
    )

    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.96f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "eclipse_toggle_press"
    )

    val phase = EclipseToggleGeometry.computePhase(progress)

    Box(
        modifier = modifier
            .size(width = width, height = height)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clip(CircleShape)
            .semantics {
                contentDescription = if (isDarkMode) {
                    "Dark Mode active, double tap to switch to White Mode"
                } else {
                    "White Mode active, double tap to switch to Dark Mode"
                }
            }
            .pointerInput(isDarkMode) {
                var dragAccum = 0f
                detectHorizontalDragGestures(
                    onDragStart = { dragAccum = 0f },
                    onHorizontalDrag = { _, dragAmount ->
                        dragAccum += dragAmount
                    },
                    onDragEnd = {
                        if (dragAccum > 18f && !isDarkMode) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggle(true)
                        } else if (dragAccum < -18f && isDarkMode) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggle(false)
                        }
                    }
                )
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Switch
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onToggle(!isDarkMode)
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(width = width, height = height)) {
            val w = size.width
            val h = size.height
            val trackRadius = h / 2f
            val inset = h * 0.085f
            val knobRadius = (h - inset * 2f) / 2f
            val p = phase.progress

            // 1. Outer frosted Liquid Glass stadium track
            val trackTop = lerp(Color(0xFFE7E2DA), Color(0xFF1A1714), p)
            val trackBottom = lerp(Color(0xFFD5CFC6), Color(0xFF0E0C0A), p)
            drawRoundRect(
                brush = Brush.verticalGradient(listOf(trackTop, trackBottom)),
                cornerRadius = CornerRadius(trackRadius, trackRadius)
            )

            // Soft recessed inner sheen inside track
            val sheenColor = lerp(Color(0xFFFFFFFF), Color(0xFFD4B895), p)
            drawRoundRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        sheenColor.copy(alpha = lerpFloat(0.32f, 0.14f, p)),
                        Color.Transparent
                    ),
                    center = Offset(w * (0.28f + 0.44f * p), h * 0.25f),
                    radius = w * 0.65f
                ),
                cornerRadius = CornerRadius(trackRadius, trackRadius)
            )

            // Crisp luminous glass rim border (top-left bright specular -> subtle bottom-right)
            val rimTop = lerp(Color.White.copy(alpha = 0.85f), Color(0xFFEBD9C3).copy(alpha = 0.48f), p)
            val rimMid = lerp(Color(0xFF8C857B).copy(alpha = 0.22f), Color.White.copy(alpha = 0.08f), p)
            val rimBottom = lerp(Color(0xFF6B655D).copy(alpha = 0.35f), Color(0xFFCBB69C).copy(alpha = 0.32f), p)
            val borderStroke = (h * 0.028f).coerceAtLeast(1.dp.toPx())
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = listOf(rimTop, rimMid, rimBottom),
                    start = Offset(0f, 0f),
                    end = Offset(w, h)
                ),
                topLeft = Offset(borderStroke / 2f, borderStroke / 2f),
                size = Size(w - borderStroke, h - borderStroke),
                cornerRadius = CornerRadius(trackRadius, trackRadius),
                style = Stroke(width = borderStroke)
            )

            // 2. Inactive background icons (underneath gliding glass knob)
            val leftCenter = Offset(inset + knobRadius, h / 2f)
            val rightCenter = Offset(w - inset - knobRadius, h / 2f)
            val iconR = knobRadius * 0.34f

            if (phase.inactiveSunAlpha > 0.01f) {
                drawMinimalSunOutline(
                    center = leftCenter,
                    radius = iconR,
                    color = Color(0xFFEBE5DC).copy(alpha = phase.inactiveSunAlpha)
                )
            }
            if (phase.inactiveMoonAlpha > 0.01f) {
                drawMinimalMoonOutline(
                    center = rightCenter,
                    radius = iconR * 1.05f,
                    color = Color(0xFF3E3B36).copy(alpha = phase.inactiveMoonAlpha)
                )
            }

            // 3. Gliding Liquid Glass Knob
            val knobX = leftCenter.x + (rightCenter.x - leftCenter.x) * p
            val knobCenter = Offset(knobX, h / 2f)

            // Soft directional drop shadow underneath knob
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.Black.copy(alpha = lerpFloat(0.20f, 0.50f, p)),
                        Color.Transparent
                    ),
                    center = Offset(knobCenter.x, knobCenter.y + knobRadius * 0.14f),
                    radius = knobRadius * 1.24f
                ),
                radius = knobRadius * 1.24f,
                center = Offset(knobCenter.x, knobCenter.y + knobRadius * 0.14f)
            )

            // Knob frosted glass dome fill
            val knobFillLight = lerp(Color(0xFFF3EFE8), Color(0xFF2B2520), p)
            val knobFillEdge = lerp(Color(0xFFCFC8BE), Color(0xFF14110E), p)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(knobFillLight, knobFillEdge),
                    center = Offset(knobCenter.x - knobRadius * 0.22f, knobCenter.y - knobRadius * 0.25f),
                    radius = knobRadius * 1.35f
                ),
                radius = knobRadius,
                center = knobCenter
            )

            // Warm golden eclipse aura bloom inside the glass dome at midpoint
            if (phase.eclipseGlow > 0.01f) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFF7D69A).copy(alpha = 0.42f * phase.eclipseGlow),
                            Color(0xFFC98F42).copy(alpha = 0.16f * phase.eclipseGlow),
                            Color.Transparent
                        ),
                        center = knobCenter,
                        radius = knobRadius * 0.92f
                    ),
                    radius = knobRadius * 0.92f,
                    center = knobCenter
                )
            }

            // Knob specular glass rim
            val knobRimTop = lerp(Color.White.copy(alpha = 0.92f), Color(0xFFF3E2CB).copy(alpha = 0.56f), p)
            val knobRimBottom = lerp(Color(0xFF7B746A).copy(alpha = 0.34f), Color(0xFFB39D84).copy(alpha = 0.22f), p)
            val knobStroke = (h * 0.03f).coerceAtLeast(1.dp.toPx())
            drawCircle(
                brush = Brush.linearGradient(
                    colors = listOf(knobRimTop, Color.Transparent, knobRimBottom),
                    start = Offset(knobCenter.x - knobRadius, knobCenter.y - knobRadius),
                    end = Offset(knobCenter.x + knobRadius, knobCenter.y + knobRadius)
                ),
                radius = knobRadius - knobStroke / 2f,
                center = knobCenter,
                style = Stroke(width = knobStroke)
            )

            // 4. Center Celestial Morph: Sun -> Golden Solar Eclipse Ring -> Crescent Moon
            val coreR = knobRadius * 0.30f

            // 4a. Sun rays blooming outward as progress -> 0f
            if (phase.sunRayFactor > 0.02f) {
                val rayColor = lerp(Color(0xFF1F1D1A), Color(0xFFF4D59B), 1f - phase.sunRayFactor)
                val rayAlpha = phase.sunRayFactor.coerceIn(0f, 1f)
                val innerRay = coreR * 1.32f
                val outerRay = coreR * (1.32f + 0.52f * phase.sunRayFactor)
                val rayStroke = (h * 0.032f).coerceAtLeast(1.2.dp.toPx())
                for (i in 0 until 8) {
                    val angle = (i * 45.0) * PI / 180.0
                    val dx = cos(angle).toFloat()
                    val dy = sin(angle).toFloat()
                    drawLine(
                        color = rayColor.copy(alpha = rayAlpha),
                        start = Offset(knobCenter.x + dx * innerRay, knobCenter.y + dy * innerRay),
                        end = Offset(knobCenter.x + dx * outerRay, knobCenter.y + dy * outerRay),
                        strokeWidth = rayStroke,
                        cap = StrokeCap.Round
                    )
                }
            }

            // 4b. Central disc / crescent body
            if (phase.moonCrescent > 0.05f) {
                // Smoothly morph from glowing eclipse ring into crisp white Crescent Moon
                val moonColor = lerp(Color(0xFFF7DBA4), Color(0xFFF8F7F4), phase.moonCrescent)
                val moonR = coreR * (1.05f + 0.25f * phase.moonCrescent)
                val cutOffset = moonR * (0.28f + 0.52f * phase.moonCrescent)
                val moonPath = Path().apply {
                    addOval(Rect(knobCenter.x - moonR, knobCenter.y - moonR, knobCenter.x + moonR, knobCenter.y + moonR))
                }
                val cutPath = Path().apply {
                    val cx = knobCenter.x + cutOffset * 0.78f
                    val cy = knobCenter.y - cutOffset * 0.42f
                    val cr = moonR * 0.92f
                    addOval(Rect(cx - cr, cy - cr, cx + cr, cy + cr))
                }
                val crescent = Path().apply {
                    op(moonPath, cutPath, PathOperation.Difference)
                }
                drawPath(
                    path = crescent,
                    color = moonColor.copy(alpha = (0.35f + 0.65f * phase.moonCrescent).coerceIn(0f, 1f))
                )
            } else {
                // Sun core smoothly darkening into eclipse disc
                val coreColor = lerp(Color(0xFF1F1D1A), Color(0xFF14110E), p * 2f)
                drawCircle(
                    color = coreColor.copy(alpha = (1f - phase.eclipseGlow * 0.15f).coerceIn(0f, 1f)),
                    radius = coreR,
                    center = knobCenter
                )
            }

            // 4c. Signature Golden Eclipse Corona Ring at midpoint
            if (phase.eclipseGlow > 0.01f) {
                val ringStroke = (h * 0.044f).coerceAtLeast(1.6.dp.toPx())
                drawCircle(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            Color(0xFFFBE2B4).copy(alpha = 0.95f * phase.eclipseGlow),
                            Color(0xFFD6A054).copy(alpha = 0.70f * phase.eclipseGlow),
                            Color(0xFFFFEBC4).copy(alpha = 0.98f * phase.eclipseGlow),
                            Color(0xFFC48B3E).copy(alpha = 0.65f * phase.eclipseGlow),
                            Color(0xFFFBE2B4).copy(alpha = 0.95f * phase.eclipseGlow)
                        ),
                        center = knobCenter
                    ),
                    radius = coreR * 1.12f,
                    center = knobCenter,
                    style = Stroke(width = ringStroke)
                )
            }
        }
    }
}

private fun DrawScope.drawMinimalSunOutline(center: Offset, radius: Float, color: Color) {
    val strokeW = (radius * 0.16f).coerceAtLeast(1.dp.toPx())
    drawCircle(
        color = color,
        radius = radius * 0.48f,
        center = center,
        style = Stroke(width = strokeW)
    )
    for (i in 0 until 8) {
        val angle = (i * 45.0) * PI / 180.0
        val dx = cos(angle).toFloat()
        val dy = sin(angle).toFloat()
        drawLine(
            color = color,
            start = Offset(center.x + dx * radius * 0.72f, center.y + dy * radius * 0.72f),
            end = Offset(center.x + dx * radius * 1.05f, center.y + dy * radius * 1.05f),
            strokeWidth = strokeW,
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawMinimalMoonOutline(center: Offset, radius: Float, color: Color) {
    val strokeW = (radius * 0.15f).coerceAtLeast(1.dp.toPx())
    val outer = Path().apply {
        addOval(Rect(center.x - radius * 0.72f, center.y - radius * 0.72f, center.x + radius * 0.72f, center.y + radius * 0.72f))
    }
    val cut = Path().apply {
        val cx = center.x + radius * 0.42f
        val cy = center.y - radius * 0.24f
        val cr = radius * 0.64f
        addOval(Rect(cx - cr, cy - cr, cx + cr, cy + cr))
    }
    val crescent = Path().apply {
        op(outer, cut, PathOperation.Difference)
    }
    drawPath(path = crescent, color = color, style = Stroke(width = strokeW))
}

private fun lerpFloat(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction
