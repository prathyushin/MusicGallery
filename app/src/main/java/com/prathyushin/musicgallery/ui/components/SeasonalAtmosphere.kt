package com.prathyushin.musicgallery.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.rotate
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

enum class SeasonPreference(val label: String) {
    AUTO("Auto (By Date)"),
    WINTER("Winter Snow"),
    CHRISTMAS("Christmas"),
    SPRING("Spring Bloom"),
    SUMMER("Summer Sun"),
    AUTUMN("Autumn Leaves"),
    OFF("Off")
}

enum class ActiveSeason(val badge: String, val greeting: String) {
    WINTER("Winter", "Cozy winter listening"),
    CHRISTMAS("Christmas", "Merry Christmas"),
    SPRING("Spring", "Fresh spring sounds"),
    SUMMER("Summer", "Bright summer vibes"),
    AUTUMN("Autumn", "Warm autumn sessions"),
    NONE("", "")
}

fun resolveActiveSeason(preference: SeasonPreference): ActiveSeason {
    return when (preference) {
        SeasonPreference.WINTER -> ActiveSeason.WINTER
        SeasonPreference.CHRISTMAS -> ActiveSeason.CHRISTMAS
        SeasonPreference.SPRING -> ActiveSeason.SPRING
        SeasonPreference.SUMMER -> ActiveSeason.SUMMER
        SeasonPreference.AUTUMN -> ActiveSeason.AUTUMN
        SeasonPreference.OFF -> ActiveSeason.NONE
        SeasonPreference.AUTO -> {
            val cal = Calendar.getInstance()
            val month = cal.get(Calendar.MONTH) + 1
            val day = cal.get(Calendar.DAY_OF_MONTH)
            when {
                month == 12 && day in 20..26 -> ActiveSeason.CHRISTMAS
                month == 12 || month <= 2 -> ActiveSeason.WINTER
                month in 3..5 -> ActiveSeason.SPRING
                month in 6..8 -> ActiveSeason.SUMMER
                else -> ActiveSeason.AUTUMN
            }
        }
    }
}

fun buildSeasonalGreeting(season: ActiveSeason): String {
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    val timePart = when (hour) {
        in 5..11 -> "GOOD MORNING"
        in 12..16 -> "GOOD AFTERNOON"
        in 17..21 -> "GOOD EVENING"
        else -> "LATE NIGHT"
    }
    return when (season) {
        ActiveSeason.CHRISTMAS -> "MERRY CHRISTMAS"
        ActiveSeason.NONE -> timePart
        else -> "$timePart · ${season.badge.uppercase()}"
    }
}

private data class Particle(
    val xFraction: Float,
    val yOffset: Float,
    val speed: Float,
    val radiusDp: Float,
    val driftAmplitude: Float,
    val phase: Float,
    val alpha: Float,
    val tintIndex: Int
)

@Composable
fun SeasonalAtmosphereOverlay(
    season: ActiveSeason,
    isLightSurface: Boolean = false,
    modifier: Modifier = Modifier
) {
    if (season == ActiveSeason.NONE) return

    if (season == ActiveSeason.SUMMER) {
        SummerSunEmblem(isLightSurface = isLightSurface, modifier = modifier)
        return
    }

    val particleCount = if (season == ActiveSeason.CHRISTMAS) 38 else 32
    val particles = remember(season) {
        val rng = Random(season.ordinal * 97 + 13)
        List(particleCount) {
            Particle(
                xFraction = rng.nextFloat(),
                yOffset = rng.nextFloat(),
                speed = 0.045f + rng.nextFloat() * 0.065f,
                radiusDp = when (season) {
                    ActiveSeason.WINTER, ActiveSeason.CHRISTMAS -> 1.6f + rng.nextFloat() * 2.8f
                    ActiveSeason.SPRING -> 2.4f + rng.nextFloat() * 2.6f
                    ActiveSeason.AUTUMN -> 3.0f + rng.nextFloat() * 3.2f
                    else -> 2.0f
                },
                driftAmplitude = 10f + rng.nextFloat() * 20f,
                phase = rng.nextFloat() * (2f * PI.toFloat()),
                alpha = 0.28f + rng.nextFloat() * 0.42f,
                tintIndex = rng.nextInt(3)
            )
        }
    }

    var elapsedSeconds by remember(season) { mutableLongStateOf(0L) }
    var timeSec by remember(season) { androidx.compose.runtime.mutableFloatStateOf(0f) }

    LaunchedEffect(season) {
        val startNanos = withFrameNanos { it }
        while (true) {
            withFrameNanos { frameNanos ->
                timeSec = (frameNanos - startNanos) / 1_000_000_000f
                elapsedSeconds = timeSec.toLong()
            }
        }
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val t = timeSec

        particles.forEach { p ->
            val yFrac = (p.yOffset + t * p.speed) % 1.0f
            val y = yFrac * (h + 40f) - 20f
            val x = (p.xFraction * w + sin(t * 1.1f + p.phase) * p.driftAmplitude)
                .coerceIn(0f, w)
            val radiusPx = p.radiusDp.dp.toPx()

            val color = when (season) {
                ActiveSeason.WINTER -> if (isLightSurface) {
                    Color(0xFF90A4AE).copy(alpha = p.alpha * 0.7f)
                } else {
                    Color.White.copy(alpha = p.alpha)
                }
                ActiveSeason.CHRISTMAS -> when (p.tintIndex) {
                    0 -> Color(0xFFFFD54F).copy(alpha = p.alpha * 0.85f)
                    1 -> Color(0xFFFF5252).copy(alpha = p.alpha * 0.65f)
                    else -> if (isLightSurface) Color(0xFF90A4AE).copy(alpha = p.alpha * 0.7f) else Color.White.copy(alpha = p.alpha)
                }
                ActiveSeason.SPRING -> when (p.tintIndex) {
                    0 -> Color(0xFFFFB7C5).copy(alpha = p.alpha)
                    1 -> Color(0xFFFFD1DC).copy(alpha = p.alpha)
                    else -> Color(0xFFF48FB1).copy(alpha = p.alpha * 0.85f)
                }
                ActiveSeason.AUTUMN -> when (p.tintIndex) {
                    0 -> Color(0xFFFF9800).copy(alpha = p.alpha)
                    1 -> Color(0xFFE65100).copy(alpha = p.alpha * 0.9f)
                    else -> Color(0xFFFFB74D).copy(alpha = p.alpha)
                }
                else -> Color.White.copy(alpha = p.alpha)
            }

            if (season == ActiveSeason.AUTUMN || season == ActiveSeason.SPRING) {
                rotate(degrees = (t * 28f + p.phase * 40f) % 360f, pivot = Offset(x, y)) {
                    drawOval(
                        color = color,
                        topLeft = Offset(x - radiusPx, y - radiusPx * 0.6f),
                        size = androidx.compose.ui.geometry.Size(radiusPx * 2f, radiusPx * 1.2f)
                    )
                }
            } else {
                drawCircle(
                    color = color,
                    radius = radiusPx,
                    center = Offset(x, y)
                )
            }
        }
    }
}

@Composable
private fun SummerSunEmblem(
    isLightSurface: Boolean,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "summerSun")
    val rotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(26_000, easing = LinearEasing), RepeatMode.Restart),
        label = "sunRotation"
    )
    val pulse by transition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(tween(4200), RepeatMode.Reverse),
        label = "sunPulse"
    )

    Canvas(modifier = modifier.fillMaxSize()) {
        val center = Offset(size.width * 0.86f, size.height * 0.11f)
        val haloRadius = 110.dp.toPx() * pulse
        val coreRadius = 20.dp.toPx()
        val sunColor = if (isLightSurface) Color(0xFFF6A623) else Color(0xFFFFCA28)

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(sunColor.copy(alpha = 0.24f), Color.Transparent),
                center = center,
                radius = haloRadius
            ),
            radius = haloRadius,
            center = center
        )

        rotate(degrees = rotation, pivot = center) {
            val rayCount = 12
            for (i in 0 until rayCount) {
                val angleRad = (i * (360f / rayCount)) * (PI / 180.0)
                val inner = coreRadius + 6.dp.toPx()
                val outer = coreRadius + 15.dp.toPx()
                drawLine(
                    color = sunColor.copy(alpha = 0.55f),
                    start = Offset(
                        center.x + (cos(angleRad) * inner).toFloat(),
                        center.y + (sin(angleRad) * inner).toFloat()
                    ),
                    end = Offset(
                        center.x + (cos(angleRad) * outer).toFloat(),
                        center.y + (sin(angleRad) * outer).toFloat()
                    ),
                    strokeWidth = 2.2.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
        }

        drawCircle(
            color = sunColor.copy(alpha = 0.45f),
            radius = coreRadius,
            center = center
        )
    }
}
