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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import com.prathyushin.musicgallery.data.UserRegion
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

enum class SeasonPreference(val label: String) {
    AUTO("Auto (By Date & Region)"),
    WINTER("Winter Snow / Mist"),
    CHRISTMAS("Christmas"),
    SPRING("Spring Bloom"),
    SUMMER("Summer Sun"),
    AUTUMN("Autumn Leaves"),
    MONSOON("Kerala Monsoon Rain"),
    ONAM("Onam Pookkalam"),
    VISHU("Vishu Kani Konna"),
    FESTIVE("Diwali / Pooram Sparks"),
    OFF("Off")
}

enum class ActiveSeason(val badge: String, val festivalGreeting: String?) {
    WINTER("Winter", null),
    CHRISTMAS("Christmas", "MERRY CHRISTMAS"),
    SPRING("Spring", null),
    SUMMER("Summer", null),
    AUTUMN("Autumn", null),
    MONSOON("Monsoon", "MONSOON MOOD"),
    ONAM("Onam", "HAPPY ONAM"),
    VISHU("Vishu", "HAPPY VISHU"),
    FESTIVE("Festival", "FESTIVE VIBES"),
    NONE("", null)
}

fun resolveActiveSeason(
    preference: SeasonPreference,
    region: UserRegion = UserRegion.GLOBAL,
    liveWeatherSeason: ActiveSeason? = null
): ActiveSeason {
    return when (preference) {
        SeasonPreference.WINTER -> ActiveSeason.WINTER
        SeasonPreference.CHRISTMAS -> ActiveSeason.CHRISTMAS
        SeasonPreference.SPRING -> ActiveSeason.SPRING
        SeasonPreference.SUMMER -> ActiveSeason.SUMMER
        SeasonPreference.AUTUMN -> ActiveSeason.AUTUMN
        SeasonPreference.MONSOON -> ActiveSeason.MONSOON
        SeasonPreference.ONAM -> ActiveSeason.ONAM
        SeasonPreference.VISHU -> ActiveSeason.VISHU
        SeasonPreference.FESTIVE -> ActiveSeason.FESTIVE
        SeasonPreference.OFF -> ActiveSeason.NONE
        SeasonPreference.AUTO -> {
            if (liveWeatherSeason != null) return liveWeatherSeason
            val cal = Calendar.getInstance()
            val year = cal.get(Calendar.YEAR)
            val month = cal.get(Calendar.MONTH) + 1
            val day = cal.get(Calendar.DAY_OF_MONTH)

            if (region == UserRegion.INDIA_KERALA) {
                resolveKeralaFestivalOrSeason(year, month, day)
            } else {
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
}

private fun resolveKeralaFestivalOrSeason(year: Int, month: Int, day: Int): ActiveSeason {
    // Vishu (April 14-15)
    if (month == 4 && day in 14..15) return ActiveSeason.VISHU

    // Onam (Thiruvonam windows 2026-2030)
    val isOnam = when (year) {
        2026 -> month == 8 && day in 24..28
        2027 -> month == 9 && day in 10..14
        2028 -> month == 8 && day in 30..31 || month == 9 && day in 1..3
        2029 -> month == 8 && day in 20..24
        2030 -> month == 9 && day in 8..12
        else -> month == 8 && day in 25..31
    }
    if (isOnam) return ActiveSeason.ONAM

    // Diwali / Thrissur Pooram / Republic Day / Independence Day
    val isDiwali = when (year) {
        2026 -> month == 11 && day in 7..9
        2027 -> month == 10 && day in 28..30
        2028 -> month == 10 && day in 16..18
        else -> month == 11 && day in 1..3
    }
    if (isDiwali) return ActiveSeason.FESTIVE
    if ((month == 1 && day == 26) || (month == 8 && day == 15)) return ActiveSeason.FESTIVE

    // Christmas (widely celebrated across Kerala in December)
    if (month == 12 && day in 20..26) return ActiveSeason.CHRISTMAS

    // Kerala Seasons:
    // Mar - May: Venal (Summer Sun)
    // Jun - Nov: Edavappathi & Thulavarsham (Monsoon Rain)
    // Dec - Feb: Cool Winter Mist
    return when (month) {
        in 3..5 -> ActiveSeason.SUMMER
        in 6..11 -> ActiveSeason.MONSOON
        else -> ActiveSeason.WINTER
    }
}

fun buildSeasonalGreeting(season: ActiveSeason, userName: String = ""): String {
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    val timePart = when (hour) {
        in 5..11 -> "GOOD MORNING"
        in 12..16 -> "GOOD AFTERNOON"
        in 17..21 -> "GOOD EVENING"
        else -> "LATE NIGHT"
    }
    val base = season.festivalGreeting ?: if (season == ActiveSeason.NONE) timePart else "$timePart · ${season.badge.uppercase()}"
    val cleanName = userName.trim()
    return if (cleanName.isNotEmpty()) "$base, ${cleanName.uppercase()}" else base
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

    val particleCount = when (season) {
        ActiveSeason.MONSOON -> 46
        ActiveSeason.CHRISTMAS, ActiveSeason.ONAM -> 38
        else -> 32
    }

    val particles = remember(season) {
        val rng = Random(season.ordinal * 97 + 13)
        List(particleCount) {
            Particle(
                xFraction = rng.nextFloat(),
                yOffset = rng.nextFloat(),
                speed = if (season == ActiveSeason.MONSOON) 0.35f + rng.nextFloat() * 0.25f else 0.045f + rng.nextFloat() * 0.065f,
                radiusDp = when (season) {
                    ActiveSeason.WINTER, ActiveSeason.CHRISTMAS -> 1.6f + rng.nextFloat() * 2.8f
                    ActiveSeason.SPRING, ActiveSeason.ONAM, ActiveSeason.VISHU -> 2.4f + rng.nextFloat() * 2.8f
                    ActiveSeason.AUTUMN -> 3.0f + rng.nextFloat() * 3.2f
                    ActiveSeason.FESTIVE -> 1.8f + rng.nextFloat() * 2.4f
                    else -> 2.0f
                },
                driftAmplitude = if (season == ActiveSeason.MONSOON) 2f else 10f + rng.nextFloat() * 20f,
                phase = rng.nextFloat() * (2f * PI.toFloat()),
                alpha = if (season == ActiveSeason.MONSOON) 0.16f + rng.nextFloat() * 0.22f else 0.28f + rng.nextFloat() * 0.42f,
                tintIndex = rng.nextInt(3)
            )
        }
    }

    var timeSec by remember(season) { mutableFloatStateOf(0f) }

    LaunchedEffect(season) {
        val startNanos = withFrameNanos { it }
        while (true) {
            withFrameNanos { frameNanos ->
                timeSec = (frameNanos - startNanos) / 1_000_000_000f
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
            val x = (p.xFraction * w + sin(t * 1.1f + p.phase) * p.driftAmplitude).coerceIn(0f, w)
            val radiusPx = p.radiusDp.dp.toPx()

            if (season == ActiveSeason.MONSOON) {
                val rainColor = if (isLightSurface) {
                    Color(0xFF4A6FA5).copy(alpha = p.alpha)
                } else {
                    Color(0xFF90CAF9).copy(alpha = p.alpha)
                }
                val dropLen = 18.dp.toPx()
                drawLine(
                    color = rainColor,
                    start = Offset(x, y),
                    end = Offset(x - 3.dp.toPx(), y + dropLen),
                    strokeWidth = 1.3.dp.toPx(),
                    cap = StrokeCap.Round
                )
                return@forEach
            }

            val color = when (season) {
                ActiveSeason.WINTER -> if (isLightSurface) Color(0xFF90A4AE).copy(alpha = p.alpha * 0.7f) else Color.White.copy(alpha = p.alpha)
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
                ActiveSeason.ONAM -> when (p.tintIndex) {
                    0 -> Color(0xFFFFC107).copy(alpha = p.alpha)
                    1 -> Color(0xFFFF6D00).copy(alpha = p.alpha * 0.9f)
                    else -> Color(0xFFE91E63).copy(alpha = p.alpha * 0.8f)
                }
                ActiveSeason.VISHU -> Color(0xFFFFD600).copy(alpha = p.alpha)
                ActiveSeason.FESTIVE -> when (p.tintIndex) {
                    0 -> Color(0xFFFFD54F).copy(alpha = p.alpha)
                    1 -> Color(0xFFFF7043).copy(alpha = p.alpha)
                    else -> Color(0xFFFFECB3).copy(alpha = p.alpha * 0.85f)
                }
                else -> Color.White.copy(alpha = p.alpha)
            }

            if (season == ActiveSeason.AUTUMN || season == ActiveSeason.SPRING || season == ActiveSeason.ONAM || season == ActiveSeason.VISHU) {
                rotate(degrees = (t * 28f + p.phase * 40f) % 360f, pivot = Offset(x, y)) {
                    drawOval(
                        color = color,
                        topLeft = Offset(x - radiusPx, y - radiusPx * 0.6f),
                        size = Size(radiusPx * 2f, radiusPx * 1.2f)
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
        if (size.width <= 1f || size.height <= 1f) return@Canvas
        val center = Offset(size.width * 0.86f, size.height * 0.11f)
        val haloRadius = (110.dp.toPx() * pulse).coerceAtLeast(1f)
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
