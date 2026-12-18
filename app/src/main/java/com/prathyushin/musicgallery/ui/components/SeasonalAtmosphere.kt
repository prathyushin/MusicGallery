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
    WINTER("Winter Mist"),
    CHRISTMAS("Christmas"),
    SPRING("Spring Bloom"),
    SUMMER("Summer Sun"),
    AUTUMN("Autumn Leaves"),
    MONSOON("Monsoon Rain"),
    ONAM("Onam Pookkalam"),
    VISHU("Vishu Kani Konna"),
    FESTIVE("Diwali / Festive Sparks"),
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
                resolveIndiaFestivalOrSeason(year, month, day)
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

private fun resolveIndiaFestivalOrSeason(year: Int, month: Int, day: Int): ActiveSeason {
    if (month == 4 && day in 14..15) return ActiveSeason.VISHU

    val isOnam = when (year) {
        2026 -> month == 8 && day in 24..28
        2027 -> month == 9 && day in 10..14
        2028 -> month == 8 && day in 30..31 || month == 9 && day in 1..3
        2029 -> month == 8 && day in 20..24
        2030 -> month == 9 && day in 8..12
        else -> month == 8 && day in 25..31
    }
    if (isOnam) return ActiveSeason.ONAM

    val isDiwali = when (year) {
        2026 -> month == 11 && day in 7..9
        2027 -> month == 10 && day in 28..30
        2028 -> month == 10 && day in 16..18
        else -> month == 11 && day in 1..3
    }
    if (isDiwali) return ActiveSeason.FESTIVE
    if ((month == 1 && day == 26) || (month == 8 && day == 15)) return ActiveSeason.FESTIVE

    if (month == 12 && day in 20..26) return ActiveSeason.CHRISTMAS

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

/**
 * First-layer (deep background) seasonal & weather atmosphere overlay.
 * Drawn behind all UI cards and controls with a soft seasonal top-edge wash
 * and crisp, legible animated particles (snow, rain, petals, leaves, sun rays).
 */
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
        ActiveSeason.MONSOON -> 36
        ActiveSeason.CHRISTMAS, ActiveSeason.ONAM -> 28
        ActiveSeason.WINTER -> 26
        else -> 24
    }

    val particles = remember(season) {
        val rng = Random(season.ordinal * 97 + 13)
        List(particleCount) {
            Particle(
                xFraction = rng.nextFloat(),
                yOffset = rng.nextFloat(),
                speed = if (season == ActiveSeason.MONSOON) 0.28f + rng.nextFloat() * 0.16f else 0.022f + rng.nextFloat() * 0.028f,
                radiusDp = when (season) {
                    ActiveSeason.WINTER, ActiveSeason.CHRISTMAS -> 1.8f + rng.nextFloat() * 2.4f
                    ActiveSeason.SPRING, ActiveSeason.ONAM, ActiveSeason.VISHU -> 2.2f + rng.nextFloat() * 2.4f
                    ActiveSeason.AUTUMN -> 2.4f + rng.nextFloat() * 2.6f
                    ActiveSeason.FESTIVE -> 1.8f + rng.nextFloat() * 2.2f
                    else -> 2.0f
                },
                driftAmplitude = if (season == ActiveSeason.MONSOON) 2.0f else 10f + rng.nextFloat() * 16f,
                phase = rng.nextFloat() * (2f * PI.toFloat()),
                alpha = if (season == ActiveSeason.MONSOON) 0.24f + rng.nextFloat() * 0.26f else 0.26f + rng.nextFloat() * 0.32f,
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

    val topWashColor = when (season) {
        ActiveSeason.WINTER -> if (isLightSurface) Color(0xFF60A5FA) else Color(0xFF7DD3FC)
        ActiveSeason.CHRISTMAS -> if (isLightSurface) Color(0xFFD97706) else Color(0xFFF59E0B)
        ActiveSeason.MONSOON -> if (isLightSurface) Color(0xFF3B82F6) else Color(0xFF38BDF8)
        ActiveSeason.SPRING -> Color(0xFFF472B6)
        ActiveSeason.AUTUMN -> Color(0xFFEA580C)
        ActiveSeason.ONAM -> Color(0xFFF59E0B)
        ActiveSeason.VISHU -> Color(0xFFEAB308)
        ActiveSeason.FESTIVE -> Color(0xFFFB923C)
        else -> Color.Transparent
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return@Canvas
        val t = timeSec

        // Soft top-edge atmospheric sky wash so the active season reads immediately
        val washAlpha = if (isLightSurface) 0.14f else 0.18f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    topWashColor.copy(alpha = washAlpha),
                    topWashColor.copy(alpha = washAlpha * 0.35f),
                    Color.Transparent
                ),
                center = Offset(w * 0.5f, 0f),
                radius = (w * 0.92f).coerceAtLeast(1f)
            ),
            radius = (w * 0.92f).coerceAtLeast(1f),
            center = Offset(w * 0.5f, 0f)
        )

        particles.forEach { p ->
            val yFrac = (p.yOffset + t * p.speed) % 1.0f
            val y = yFrac * (h + 60f) - 30f
            val x = (p.xFraction * w + sin(t * 0.7f + p.phase) * p.driftAmplitude).coerceIn(0f, w)
            val radiusPx = p.radiusDp.dp.toPx()

            if (season == ActiveSeason.MONSOON) {
                val rainColor = if (isLightSurface) {
                    Color(0xFF2563EB).copy(alpha = p.alpha * 0.95f)
                } else {
                    Color(0xFF93C5FD).copy(alpha = p.alpha)
                }
                val dropLen = (14f + (p.tintIndex * 4f)).dp.toPx()
                drawLine(
                    color = rainColor,
                    start = Offset(x, y),
                    end = Offset(x - 3.2.dp.toPx(), y + dropLen),
                    strokeWidth = 1.25.dp.toPx(),
                    cap = StrokeCap.Round
                )
                return@forEach
            }

            val color = when (season) {
                ActiveSeason.WINTER -> if (isLightSurface) Color(0xFF3B82F6).copy(alpha = p.alpha * 0.75f) else Color(0xFFE0F2FE).copy(alpha = p.alpha)
                ActiveSeason.CHRISTMAS -> when (p.tintIndex) {
                    0 -> Color(0xFFFFD54F).copy(alpha = p.alpha)
                    1 -> Color(0xFFFF6B6B).copy(alpha = p.alpha * 0.85f)
                    else -> if (isLightSurface) Color(0xFF3B82F6).copy(alpha = p.alpha * 0.75f) else Color(0xFFE0F2FE).copy(alpha = p.alpha)
                }
                ActiveSeason.SPRING -> when (p.tintIndex) {
                    0 -> Color(0xFFFFB7C5).copy(alpha = p.alpha)
                    1 -> Color(0xFFF9A8D4).copy(alpha = p.alpha)
                    else -> Color(0xFFF472B6).copy(alpha = p.alpha * 0.9f)
                }
                ActiveSeason.AUTUMN -> when (p.tintIndex) {
                    0 -> Color(0xFFFF9800).copy(alpha = p.alpha)
                    1 -> Color(0xFFEA580C).copy(alpha = p.alpha * 0.9f)
                    else -> Color(0xFFFBBF24).copy(alpha = p.alpha)
                }
                ActiveSeason.ONAM -> when (p.tintIndex) {
                    0 -> Color(0xFFFFC107).copy(alpha = p.alpha)
                    1 -> Color(0xFFFF6D00).copy(alpha = p.alpha * 0.95f)
                    else -> Color(0xFFEC4899).copy(alpha = p.alpha * 0.85f)
                }
                ActiveSeason.VISHU -> Color(0xFFFACC15).copy(alpha = p.alpha)
                ActiveSeason.FESTIVE -> when (p.tintIndex) {
                    0 -> Color(0xFFFFD54F).copy(alpha = p.alpha)
                    1 -> Color(0xFFFF7043).copy(alpha = p.alpha)
                    else -> Color(0xFFFFECB3).copy(alpha = p.alpha * 0.9f)
                }
                else -> Color.White.copy(alpha = p.alpha)
            }

            if (season == ActiveSeason.AUTUMN || season == ActiveSeason.SPRING || season == ActiveSeason.ONAM || season == ActiveSeason.VISHU) {
                rotate(degrees = (t * 20f + p.phase * 40f) % 360f, pivot = Offset(x, y)) {
                    drawOval(
                        color = color,
                        topLeft = Offset(x - radiusPx, y - radiusPx * 0.6f),
                        size = Size(radiusPx * 2f, radiusPx * 1.2f)
                    )
                }
            } else {
                // Soft glow halo + crisp core for snow/festive sparks
                drawCircle(
                    color = color.copy(alpha = (color.alpha * 0.35f).coerceIn(0f, 1f)),
                    radius = radiusPx * 2.1f,
                    center = Offset(x, y)
                )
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
    val pulse by transition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            tween(4200, easing = LinearEasing),
            RepeatMode.Reverse
        ),
        label = "sunPulse"
    )
    val rotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            tween(36000, easing = LinearEasing),
            RepeatMode.Restart
        ),
        label = "sunRotate"
    )

    val motes = remember {
        val rng = Random(404)
        List(16) {
            Particle(
                xFraction = rng.nextFloat(),
                yOffset = rng.nextFloat() * 0.55f,
                speed = 0.012f + rng.nextFloat() * 0.014f,
                radiusDp = 1.6f + rng.nextFloat() * 2.0f,
                driftAmplitude = 10f + rng.nextFloat() * 14f,
                phase = rng.nextFloat() * (2f * PI.toFloat()),
                alpha = 0.22f + rng.nextFloat() * 0.24f,
                tintIndex = 0
            )
        }
    }

    var timeSec by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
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
        if (w <= 1f || h <= 1f) return@Canvas
        val center = Offset(w - 36.dp.toPx(), 64.dp.toPx())
        val baseRadius = 110.dp.toPx() * pulse
        val glowAlpha = if (isLightSurface) 0.24f else 0.26f
        val coreAlpha = if (isLightSurface) 0.36f else 0.42f

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFFFFD54F).copy(alpha = glowAlpha),
                    Color(0xFFFF9800).copy(alpha = glowAlpha * 0.45f),
                    Color.Transparent
                ),
                center = center,
                radius = baseRadius.coerceAtLeast(1f)
            ),
            radius = baseRadius.coerceAtLeast(1f),
            center = center
        )

        drawCircle(
            color = Color(0xFFFFE082).copy(alpha = coreAlpha * 0.6f),
            radius = 16.dp.toPx() * pulse,
            center = center
        )

        val rayCount = 12
        for (i in 0 until rayCount) {
            val angleRad = ((rotation + i * (360f / rayCount)) * PI / 180.0).toFloat()
            val inner = 22.dp.toPx()
            val outer = 38.dp.toPx() * pulse
            drawLine(
                color = Color(0xFFFFE082).copy(alpha = coreAlpha),
                start = Offset(center.x + cos(angleRad) * inner, center.y + sin(angleRad) * inner),
                end = Offset(center.x + cos(angleRad) * outer, center.y + sin(angleRad) * outer),
                strokeWidth = 1.6.dp.toPx(),
                cap = StrokeCap.Round
            )
        }

        // Warm drifting sunlit dust motes
        val t = timeSec
        motes.forEach { p ->
            val yFrac = (p.yOffset + t * p.speed) % 0.6f
            val y = yFrac * h
            val x = (p.xFraction * w + sin(t * 0.6f + p.phase) * p.driftAmplitude).coerceIn(0f, w)
            val r = p.radiusDp.dp.toPx()
            drawCircle(
                color = Color(0xFFFFE082).copy(alpha = p.alpha),
                radius = r,
                center = Offset(x, y)
            )
        }
    }
}
