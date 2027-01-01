package com.prathyushin.musicgallery.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prathyushin.musicgallery.data.ExtendedScrubberStyle
import com.prathyushin.musicgallery.data.LyricStageMode
import com.prathyushin.musicgallery.data.TypographyAndLyricConfig
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * 1. Transparent Cassette Deck:
 * Dual spinning reels where tape thickness transfers from left reel to right reel
 * smoothly as [progress] moves from 0f to 1f.
 */
@Composable
fun TransparentCassetteDeck(
    title: String,
    progress: Float,
    isPlaying: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "cassette")
    val spinDeg by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isPlaying) 2400 else 60_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "cassetteSpin"
    )
    val clamped = progress.coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(185.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(Color(0x28FFFFFF))
            .border(1.5.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(22.dp))
            .padding(14.dp)
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            // Polycarbonate cassette shell outline
            drawRoundRect(
                color = Color(0xFF14151B),
                cornerRadius = CornerRadius(24f, 24f),
                style = Stroke(width = 3f)
            )
            // Tape window
            val winTop = h * 0.28f
            val winH = h * 0.48f
            drawRoundRect(
                color = Color(0x55000000),
                topLeft = Offset(w * 0.08f, winTop),
                size = Size(w * 0.84f, winH),
                cornerRadius = CornerRadius(18f, 18f)
            )
            val leftCenter = Offset(w * 0.30f, winTop + winH * 0.5f)
            val rightCenter = Offset(w * 0.70f, winTop + winH * 0.5f)

            // Dynamic tape spool thickness: shrinks on left, grows on right
            val hubRadius = h * 0.11f
            val leftTapeRadius = hubRadius + (1f - clamped) * h * 0.14f + 6f
            val rightTapeRadius = hubRadius + clamped * h * 0.14f + 6f

            drawCircle(color = Color(0xFF3E2723), radius = leftTapeRadius, center = leftCenter)
            drawCircle(color = Color(0xFF3E2723), radius = rightTapeRadius, center = rightCenter)

            // Tape ribbon bridge across bottom guide rollers
            drawLine(
                color = Color(0xFF5D4037),
                start = Offset(leftCenter.x, leftCenter.y + leftTapeRadius),
                end = Offset(rightCenter.x, rightCenter.y + rightTapeRadius),
                strokeWidth = 4f
            )

            // Spinning reel hubs with 6 teeth
            listOf(leftCenter, rightCenter).forEach { center ->
                drawCircle(color = Color.White.copy(alpha = 0.9f), radius = hubRadius, center = center, style = Stroke(width = 4f))
                for (tooth in 0 until 6) {
                    val rad = Math.toRadians((spinDeg + tooth * 60f).toDouble())
                    drawLine(
                        color = accentColor,
                        start = center,
                        end = Offset(
                            center.x + (cos(rad) * hubRadius * 0.85f).toFloat(),
                            center.y + (sin(rad) * hubRadius * 0.85f).toFloat()
                        ),
                        strokeWidth = 3f,
                        cap = StrokeCap.Round
                    )
                }
            }
        }
        Text(
            text = "SIDE A · ${title.take(26)}",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp),
            color = accentColor,
            modifier = Modifier.align(Alignment.TopCenter)
        )
        Text(
            text = "${(clamped * 100).toInt()}% TRANSFERRED",
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.72f),
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}

/**
 * 2. Iridescent CD / MiniDisc Jewel Case:
 * Translucent polycarbonate case with gyroscope-reactive rainbow diffraction sheen.
 */
@Composable
fun IridescentCdJewelCase(
    tiltX: Float,
    isPlaying: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "cd")
    val spin by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isPlaying) 3200 else 60_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "cdSpin"
    )
    Box(
        modifier = modifier
            .size(195.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0x1FFFFFFF))
            .border(1.5.dp, Color.White.copy(alpha = 0.30f), RoundedCornerShape(18.dp)),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(168.dp)) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = size.minDimension * 0.48f
            val shift = (tiltX * 40f)
            drawCircle(
                brush = Brush.sweepGradient(
                    colors = listOf(
                        Color(0xFFE2E8F0),
                        Color(0xFF38BDF8),
                        Color(0xFFF472B6),
                        Color(0xFFFDE047),
                        accentColor,
                        Color(0xFFE2E8F0)
                    ),
                    center = Offset(center.x + shift * 0.25f, center.y)
                ),
                radius = radius,
                center = center
            )
            // Specular highlight beam rotating with playback
            val beamRad = Math.toRadians((spin + tiltX * 50f).toDouble())
            drawLine(
                color = Color.White.copy(alpha = 0.55f),
                start = center,
                end = Offset(
                    center.x + (cos(beamRad) * radius).toFloat(),
                    center.y + (sin(beamRad) * radius).toFloat()
                ),
                strokeWidth = 14f
            )
            // Center spindle hole
            drawCircle(color = Color(0xFF0B0C10), radius = radius * 0.22f, center = center)
            drawCircle(color = Color.White.copy(alpha = 0.5f), radius = radius * 0.26f, center = center, style = Stroke(width = 2.5f))
        }
    }
}

/**
 * 3. Tactile Click-Wheel (DAP Mode):
 * Frosted glass rotary wheel that fires crisp mechanical haptic ticks every 18° of rotation.
 */
@Composable
fun TactileClickWheel(
    accentColor: Color,
    onTickDelta: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    var lastAngleDeg by remember { mutableFloatStateOf(Float.NaN) }
    var accumulatedDeg by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = modifier
            .size(190.dp)
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragEnd = { lastAngleDeg = Float.NaN },
                    onDragCancel = { lastAngleDeg = Float.NaN }
                ) { change, _ ->
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val angle = Math.toDegrees(atan2((change.position.y - cy).toDouble(), (change.position.x - cx).toDouble())).toFloat()
                    if (!lastAngleDeg.isNaN()) {
                        var delta = angle - lastAngleDeg
                        if (delta > 180f) delta -= 360f
                        if (delta < -180f) delta += 360f
                        accumulatedDeg += delta
                        if (kotlin.math.abs(accumulatedDeg) >= 18f) {
                            val steps = (accumulatedDeg / 18f).toInt()
                            accumulatedDeg -= steps * 18f
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onTickDelta(steps)
                        }
                    }
                    lastAngleDeg = angle
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val c = Offset(size.width / 2f, size.height / 2f)
            val outerR = size.minDimension * 0.48f
            val innerR = size.minDimension * 0.19f
            drawCircle(color = Color(0x28FFFFFF), radius = outerR, center = c)
            drawCircle(color = Color.White.copy(alpha = 0.35f), radius = outerR, center = c, style = Stroke(width = 2.5f))
            // Tick notches around the ring
            for (i in 0 until 20) {
                val rad = Math.toRadians(i * 18.0)
                drawLine(
                    color = accentColor.copy(alpha = 0.55f),
                    start = Offset(c.x + (cos(rad) * (outerR - 14f)).toFloat(), c.y + (sin(rad) * (outerR - 14f)).toFloat()),
                    end = Offset(c.x + (cos(rad) * (outerR - 5f)).toFloat(), c.y + (sin(rad) * (outerR - 5f)).toFloat()),
                    strokeWidth = 2f
                )
            }
            drawCircle(color = accentColor.copy(alpha = 0.25f), radius = innerR, center = c)
            drawCircle(color = accentColor, radius = innerR, center = c, style = Stroke(width = 2.5f))
        }
        Text("MENU", style = MaterialTheme.typography.labelSmall, color = Color.White, modifier = Modifier.align(Alignment.TopCenter).padding(top = 12.dp))
        Text("▶❚❚", style = MaterialTheme.typography.labelSmall, color = Color.White, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp))
        Text("OK", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = accentColor)
    }
}

/**
 * 4. Analog Twin-Needle VU Meters + Phosphor CRT Oscilloscope.
 */
@Composable
fun AnalogVuAndCrtOscilloscope(
    isPlaying: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "vu_crt")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 2f * PI.toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isPlaying) 1400 else 8000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "vuPhase"
    )
    val leftLevel = if (isPlaying) (0.48f + 0.36f * sin(phase)).coerceIn(0.05f, 0.96f) else 0.10f
    val rightLevel = if (isPlaying) (0.45f + 0.38f * cos(phase * 1.15f)).coerceIn(0.05f, 0.96f) else 0.10f

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xFF0E1114))
            .border(1.2.dp, accentColor.copy(alpha = 0.4f), RoundedCornerShape(20.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Twin VU meters
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf("L-CH VU" to leftLevel, "R-CH VU" to rightLevel).forEach { (label, level) ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(78.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF231B0E))
                        .border(1.dp, Color(0x66FBBF24), RoundedCornerShape(12.dp))
                ) {
                    Canvas(modifier = Modifier.matchParentSize()) {
                        val pivot = Offset(size.width * 0.5f, size.height * 0.92f)
                        val needleLen = size.height * 0.78f
                        val angleDeg = -140f + level * 100f
                        val rad = Math.toRadians(angleDeg.toDouble())
                        drawArc(
                            color = Color(0xFFFBBF24).copy(alpha = 0.45f),
                            startAngle = -145f,
                            sweepAngle = 75f,
                            useCenter = false,
                            topLeft = Offset(size.width * 0.12f, size.height * 0.16f),
                            size = Size(size.width * 0.76f, size.height * 1.1f),
                            style = Stroke(width = 3f)
                        )
                        drawArc(
                            color = Color(0xFFEF4444).copy(alpha = 0.8f),
                            startAngle = -70f,
                            sweepAngle = 35f,
                            useCenter = false,
                            topLeft = Offset(size.width * 0.12f, size.height * 0.16f),
                            size = Size(size.width * 0.76f, size.height * 1.1f),
                            style = Stroke(width = 4f)
                        )
                        drawLine(
                            color = Color(0xFFFFFBEB),
                            start = pivot,
                            end = Offset(
                                pivot.x + (cos(rad) * needleLen).toFloat(),
                                pivot.y + (sin(rad) * needleLen).toFloat()
                            ),
                            strokeWidth = 3f,
                            cap = StrokeCap.Round
                        )
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFFDE68A),
                        modifier = Modifier.align(Alignment.TopStart).padding(6.dp)
                    )
                }
            }
        }
        // CRT Phosphor Oscilloscope
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(62.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF061612))
                .border(1.dp, Color(0x5522C55E), RoundedCornerShape(12.dp))
        ) {
            val midY = size.height / 2f
            val path = Path()
            var x = 0f
            while (x <= size.width) {
                val nx = x / size.width
                val amp = if (isPlaying) size.height * 0.34f else size.height * 0.04f
                val y = midY + sin(nx * 18f + phase * 2f) * amp * sin(nx * PI.toFloat())
                if (x == 0f) path.moveTo(x, y) else path.lineTo(x, y)
                x += 6f
            }
            drawPath(path = path, color = Color(0xFF34D399), style = Stroke(width = 3f, cap = StrokeCap.Round))
        }
    }
}

/**
 * 5. Extended Scrubber Studio Renderer (6 styles including Dotted Matrix, Particle Trail, Segmented Chapters).
 */
@Composable
fun ExtendedScrubberBar(
    style: ExtendedScrubberStyle,
    progress: Float,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val p = progress.coerceIn(0f, 1f)
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(32.dp)
    ) {
        val w = size.width
        val h = size.height
        val midY = h / 2f
        val headX = w * p

        when (style) {
            ExtendedScrubberStyle.DOTTED_MATRIX -> {
                val cols = 28
                for (i in 0 until cols) {
                    val cx = (i + 0.5f) / cols * w
                    val active = cx <= headX
                    for (row in -1..1) {
                        drawCircle(
                            color = if (active) accentColor else Color.White.copy(alpha = 0.22f),
                            radius = if (active) 3.5f else 2.4f,
                            center = Offset(cx, midY + row * 7f)
                        )
                    }
                }
            }
            ExtendedScrubberStyle.PARTICLE_TRAIL -> {
                drawLine(Color.White.copy(alpha = 0.18f), Offset(0f, midY), Offset(w, midY), strokeWidth = 5f, cap = StrokeCap.Round)
                drawLine(accentColor, Offset(0f, midY), Offset(headX, midY), strokeWidth = 6f, cap = StrokeCap.Round)
                for (spark in 1..6) {
                    val sx = (headX - spark * 14f).coerceAtLeast(0f)
                    val sy = midY + sin(spark * 2.1f) * 8f
                    drawCircle(
                        color = accentColor.copy(alpha = (1f - spark / 7f) * 0.85f),
                        radius = (6f - spark * 0.7f).coerceAtLeast(1.5f),
                        center = Offset(sx, sy)
                    )
                }
                drawCircle(Color.White, radius = 7f, center = Offset(headX, midY))
            }
            ExtendedScrubberStyle.SEGMENTED_CHAPTERS -> {
                val segments = 6
                val gap = 8f
                val segW = (w - gap * (segments - 1)) / segments
                for (i in 0 until segments) {
                    val sx = i * (segW + gap)
                    val segFill = ((headX - sx) / segW).coerceIn(0f, 1f)
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.18f),
                        topLeft = Offset(sx, midY - 4f),
                        size = Size(segW, 8f),
                        cornerRadius = CornerRadius(4f, 4f)
                    )
                    if (segFill > 0f) {
                        drawRoundRect(
                            color = accentColor,
                            topLeft = Offset(sx, midY - 4f),
                            size = Size(segW * segFill, 8f),
                            cornerRadius = CornerRadius(4f, 4f)
                        )
                    }
                }
            }
            ExtendedScrubberStyle.WAVEFORM -> {
                val bars = 36
                val step = w / bars
                for (i in 0 until bars) {
                    val bx = i * step + step * 0.5f
                    val barH = (0.28f + 0.65f * kotlin.math.abs(sin(i * 0.7f))) * h
                    drawLine(
                        color = if (bx <= headX) accentColor else Color.White.copy(alpha = 0.25f),
                        start = Offset(bx, midY - barH / 2f),
                        end = Offset(bx, midY + barH / 2f),
                        strokeWidth = 4f,
                        cap = StrokeCap.Round
                    )
                }
            }
            ExtendedScrubberStyle.WAVY -> {
                val path = Path()
                var x = 0f
                while (x <= headX) {
                    val y = midY + sin(x * 0.08f) * 6f
                    if (x == 0f) path.moveTo(x, y) else path.lineTo(x, y)
                    x += 6f
                }
                drawLine(Color.White.copy(alpha = 0.2f), Offset(headX, midY), Offset(w, midY), strokeWidth = 4f)
                drawPath(path, color = accentColor, style = Stroke(width = 5f, cap = StrokeCap.Round))
            }
            ExtendedScrubberStyle.MATERIAL_3 -> {
                val gap = 10f
                val activeEnd = (headX - gap).coerceAtLeast(0f)
                val path = Path()
                var x = 0f
                while (x <= activeEnd) {
                    val y = midY + sin(x * 0.085f) * 5.5f
                    if (x == 0f) path.moveTo(x, y) else path.lineTo(x, y)
                    x += 5f
                }
                if (activeEnd > 2f) {
                    drawPath(path, color = accentColor, style = Stroke(width = 5f, cap = StrokeCap.Round))
                }
                val inactiveStart = (headX + gap).coerceAtMost(w)
                if (inactiveStart < w) {
                    drawLine(Color.White.copy(alpha = 0.24f), Offset(inactiveStart, midY), Offset(w, midY), strokeWidth = 5f, cap = StrokeCap.Round)
                }
                drawLine(accentColor, Offset(headX, midY - 12f), Offset(headX, midY + 12f), strokeWidth = 5f, cap = StrokeCap.Round)
            }
            ExtendedScrubberStyle.SMOOTH_BAR -> {
                drawLine(Color.White.copy(alpha = 0.2f), Offset(0f, midY), Offset(w, midY), strokeWidth = 6f, cap = StrokeCap.Round)
                drawLine(accentColor, Offset(0f, midY), Offset(headX, midY), strokeWidth = 6f, cap = StrokeCap.Round)
            }
        }
    }
}

/**
 * 6. Kinetic Audio-Reactive Lyrics Stage Preview.
 */
@Composable
fun KineticLyricsStage(
    config: TypographyAndLyricConfig,
    accentColor: Color,
    vocalEnergy: Float = 0.75f,
    modifier: Modifier = Modifier
) {
    val lines = listOf(
        "Raindrops tap the frosted windowpane",
        "Every chord refracts in golden glass",
        "Spinning slow beneath the monsoon sky"
    )
    val align = when (config.lyricStageMode) {
        LyricStageMode.CENTERED_KARAOKE -> TextAlign.Center
        LyricStageMode.LEFT_EDITORIAL -> TextAlign.Start
        LyricStageMode.FLOATING_GLASS_TICKER -> TextAlign.Center
    }
    val kineticWeight = if (config.kineticLyricsEnabled && vocalEnergy > 0.6f) FontWeight.ExtraBold else FontWeight.SemiBold
    val kineticSpacing = (config.letterSpacingSp + if (config.kineticLyricsEnabled) vocalEnergy * 0.8f else 0f).sp

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0x1EFFFFFF))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy((8 * config.lineSpacingMultiplier).dp)
    ) {
        lines.forEachIndexed { idx, line ->
            val isActive = idx == 1
            Text(
                text = line,
                fontFamily = config.theme.fontFamily(),
                fontWeight = if (isActive) kineticWeight else FontWeight.Normal,
                fontSize = if (isActive) 17.sp else 13.sp,
                letterSpacing = if (isActive) kineticSpacing else config.letterSpacingSp.sp,
                color = if (isActive) accentColor else Color.White.copy(alpha = 0.55f),
                textAlign = align,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (!isActive && config.inactiveLineBlurDp > 0.5f) Modifier.blur((config.inactiveLineBlurDp * 0.4f).dp) else Modifier)
            )
        }
    }
}
