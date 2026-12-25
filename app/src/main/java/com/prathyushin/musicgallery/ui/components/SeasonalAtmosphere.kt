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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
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

/**
 * Security-locked seasonal resolver:
 * Users may ONLY turn the current real-world season/weather atmosphere ON (AUTO) or OFF.
 * Manual overrides to arbitrary seasons or festivals are intentionally blocked even if
 * present in legacy preferences or imported backups.
 */
fun resolveActiveSeason(
    preference: SeasonPreference,
    region: UserRegion = UserRegion.GLOBAL,
    liveWeatherSeason: ActiveSeason? = null,
    now: Calendar = Calendar.getInstance()
): ActiveSeason {
    if (preference == SeasonPreference.OFF) return ActiveSeason.NONE

    val year = now.get(Calendar.YEAR)
    val month = now.get(Calendar.MONTH) + 1
    val day = now.get(Calendar.DAY_OF_MONTH)

    // 1. Calendar festivals ALWAYS take top priority over live weather (both Global and India)
    val activeFestival = resolveCalendarFestival(region, year, month, day)
    if (activeFestival != null) return activeFestival

    // 2. Real-world live weather on non-festival dates
    if (liveWeatherSeason != null && liveWeatherSeason != ActiveSeason.NONE) return liveWeatherSeason

    // 3. Calendar season fallback
    return if (region == UserRegion.INDIA_KERALA) {
        when (month) {
            in 3..5 -> ActiveSeason.SUMMER
            in 6..9 -> ActiveSeason.MONSOON
            in 10..11 -> ActiveSeason.AUTUMN
            else -> ActiveSeason.WINTER
        }
    } else {
        when (month) {
            12, 1, 2 -> ActiveSeason.WINTER
            in 3..5 -> ActiveSeason.SPRING
            in 6..8 -> ActiveSeason.SUMMER
            else -> ActiveSeason.AUTUMN
        }
    }
}

internal fun resolveCalendarFestival(
    region: UserRegion,
    year: Int,
    month: Int,
    day: Int
): ActiveSeason? {
    // Shared global & Indian celebrations
    if (month == 12 && day in 20..26) return ActiveSeason.CHRISTMAS
    if ((month == 12 && day == 31) || (month == 1 && day in 1..2)) return ActiveSeason.FESTIVE

    if (region == UserRegion.INDIA_KERALA) {
        // Makar Sankranti / Pongal
        if (month == 1 && day in 14..15) return ActiveSeason.FESTIVE
        // Republic Day & Independence Day
        if ((month == 1 && day == 26) || (month == 8 && day == 15)) return ActiveSeason.FESTIVE
        // Holi
        val isHoli = when (year) {
            2026 -> month == 3 && day in 3..4
            2027 -> month == 3 && day in 22..23
            2028 -> month == 3 && day in 11..12
            2029 -> month == 3 && day == 1
            2030 -> month == 3 && day in 19..20
            else -> month == 3 && day in 14..15
        }
        if (isHoli) return ActiveSeason.SPRING
        // Vishu
        if (month == 4 && day in 14..15) return ActiveSeason.VISHU
        // Onam
        val isOnam = when (year) {
            2026 -> month == 8 && day in 24..28
            2027 -> month == 9 && day in 10..14
            2028 -> (month == 8 && day in 30..31) || (month == 9 && day in 1..3)
            2029 -> month == 8 && day in 20..24
            2030 -> month == 9 && day in 8..12
            else -> month == 8 && day in 25..31
        }
        if (isOnam) return ActiveSeason.ONAM
        // Diwali
        val isDiwali = when (year) {
            2026 -> month == 11 && day in 7..9
            2027 -> month == 10 && day in 28..30
            2028 -> month == 10 && day in 16..18
            2029 -> month == 11 && day in 4..6
            2030 -> month == 10 && day in 25..27
            else -> month == 11 && day in 1..3
        }
        if (isDiwali) return ActiveSeason.FESTIVE
    }

    return null
}

/**
 * Returns true during local daytime hours (6:00 AM – 6:59 PM) when the sun should be visible,
 * and false at night (7:00 PM – 5:59 AM) when the sun should be gone.
 */
fun isDaytimeHour(hourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)): Boolean {
    return hourOfDay in 6..18
}

/**
 * Returns the local time-of-day greeting:
 * - 5:00 AM – 11:59 AM  -> GOOD MORNING
 * - 12:00 PM – 4:59 PM  -> GOOD AFTERNOON
 * - 5:00 PM – 8:59 PM   -> GOOD EVENING
 * - 9:00 PM – 4:59 AM   -> GOOD NIGHT
 */
fun resolveTimeOfDayGreeting(hourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)): String {
    return when (hourOfDay) {
        in 5..11 -> "GOOD MORNING"
        in 12..16 -> "GOOD AFTERNOON"
        in 17..20 -> "GOOD EVENING"
        else -> "GOOD NIGHT"
    }
}

fun buildSeasonalGreeting(
    season: ActiveSeason,
    userName: String = "",
    hourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
): String {
    val timePart = resolveTimeOfDayGreeting(hourOfDay)
    val base = season.festivalGreeting ?: if (season == ActiveSeason.NONE) timePart else "$timePart · ${season.badge.uppercase()}"
    val cleanName = userName.trim()
    return if (cleanName.isNotEmpty()) "$base, ${cleanName.uppercase()}" else base
}

/**
 * Lifecycle-aware live local hour-of-day state that refreshes immediately on resume
 * and checks once per minute so greetings and day/night sky sync automatically.
 */
@Composable
fun rememberCurrentHourOfDay(): Int {
    val lifecycleOwner = LocalLifecycleOwner.current
    var hour by remember { mutableIntStateOf(Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) }
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                delay(60_000L)
            }
        }
    }
    return hour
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
        val currentHour = rememberCurrentHourOfDay()
        if (isDaytimeHour(currentHour)) {
            SummerSunEmblem(isLightSurface = isLightSurface, modifier = modifier)
        } else {
            SummerNightSkyEmblem(isLightSurface = isLightSurface, modifier = modifier)
        }
        return
    }

    val particleCount = when (season) {
        ActiveSeason.MONSOON -> 36
        ActiveSeason.WINTER -> 32
        ActiveSeason.CHRISTMAS, ActiveSeason.ONAM -> 28
        ActiveSeason.AUTUMN -> 22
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
                    ActiveSeason.WINTER, ActiveSeason.CHRISTMAS -> 3.6f + rng.nextFloat() * 4.4f
                    ActiveSeason.ONAM, ActiveSeason.VISHU -> 5.6f + rng.nextFloat() * 4.4f
                    ActiveSeason.SPRING -> 5.2f + rng.nextFloat() * 4.0f
                    ActiveSeason.AUTUMN -> 4.8f + rng.nextFloat() * 4.2f
                    ActiveSeason.FESTIVE -> 4.6f + rng.nextFloat() * 3.8f
                    else -> 4.0f
                },
                driftAmplitude = if (season == ActiveSeason.MONSOON) 2.0f else 10f + rng.nextFloat() * 16f,
                phase = rng.nextFloat() * (2f * PI.toFloat()),
                alpha = if (season == ActiveSeason.MONSOON) 0.24f + rng.nextFloat() * 0.26f else 0.26f + rng.nextFloat() * 0.32f,
                tintIndex = rng.nextInt(3)
            )
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    var timeSec by remember(season) { mutableFloatStateOf(0f) }

    // Cap ambient seasonal particles (snow, maple leaves, rain) to 30 FPS and pause when backgrounded
    LaunchedEffect(season, lifecycleOwner) {
        val minIntervalNanos = 33_333_333L
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var lastNanos = withFrameNanos { it }
            var accSec = timeSec
            while (true) {
                val frameNanos = withFrameNanos { it }
                val delta = frameNanos - lastNanos
                if (delta >= minIntervalNanos) {
                    accSec += delta / 1_000_000_000f
                    timeSec = accSec
                    lastNanos = frameNanos
                }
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
                val dropLen = (15f + (p.tintIndex * 5f)).dp.toPx()
                drawLine(
                    color = rainColor,
                    start = Offset(x, y),
                    end = Offset(x - 3.6.dp.toPx(), y + dropLen),
                    strokeWidth = 1.3.dp.toPx(),
                    cap = StrokeCap.Round
                )
                // Delicate expanding water-ripple ring near lower third for every 3rd drop
                if (p.tintIndex == 0 && yFrac > 0.72f) {
                    val rippleProgress = ((yFrac - 0.72f) / 0.28f).coerceIn(0f, 1f)
                    val rippleR = (4.dp.toPx() + rippleProgress * 14.dp.toPx())
                    val rippleAlpha = ((1f - rippleProgress) * p.alpha * 0.65f).coerceIn(0f, 1f)
                    drawOval(
                        color = rainColor.copy(alpha = rippleAlpha),
                        topLeft = Offset(x - rippleR, y - rippleR * 0.35f),
                        size = Size(rippleR * 2f, rippleR * 0.7f),
                        style = Stroke(width = 1.dp.toPx())
                    )
                }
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
                    0 -> Color(0xFFFF9E2C).copy(alpha = (p.alpha * 1.15f).coerceAtMost(0.85f)) // Marigold orange
                    1 -> Color(0xFFFFD23F).copy(alpha = (p.alpha * 1.15f).coerceAtMost(0.85f)) // Saffron yellow
                    else -> Color(0xFFF45B69).copy(alpha = (p.alpha * 1.05f).coerceAtMost(0.80f)) // Hibiscus rose
                }
                ActiveSeason.VISHU -> when (p.tintIndex) {
                    0 -> Color(0xFFFFD700).copy(alpha = (p.alpha * 1.2f).coerceAtMost(0.88f)) // Pure Kanikonna gold
                    1 -> Color(0xFFFFE55C).copy(alpha = (p.alpha * 1.15f).coerceAtMost(0.85f)) // Sunlit yellow petal
                    else -> Color(0xFFF5B700).copy(alpha = (p.alpha * 1.15f).coerceAtMost(0.85f)) // Warm Cassia amber-yellow
                }
                ActiveSeason.FESTIVE -> when (p.tintIndex) {
                    0 -> Color(0xFFFFD54F).copy(alpha = p.alpha)
                    1 -> Color(0xFFFF7043).copy(alpha = p.alpha)
                    else -> Color(0xFFFFECB3).copy(alpha = p.alpha * 0.9f)
                }
                else -> Color.White.copy(alpha = p.alpha)
            }

            val spinDeg = (t * 18f + p.phase * 57f) % 360f
            when (season) {
                ActiveSeason.WINTER -> {
                    if (p.tintIndex == 2) {
                        // Soft background depth-of-field snow bokeh orb
                        drawSnowBokehOrb(
                            center = Offset(x, y),
                            radius = radiusPx * 0.72f,
                            color = color.copy(alpha = (color.alpha * 0.65f).coerceIn(0f, 1f))
                        )
                    } else {
                        drawCrystalSnowflake(
                            center = Offset(x, y),
                            radius = radiusPx,
                            color = color,
                            rotationDeg = spinDeg
                        )
                    }
                }
                ActiveSeason.CHRISTMAS -> {
                    when (p.tintIndex) {
                        0 -> drawStarSparkle(
                            center = Offset(x, y),
                            radius = radiusPx * 0.92f,
                            color = color,
                            rotationDeg = spinDeg * 0.5f
                        )
                        1 -> drawHollyBauble(
                            center = Offset(x, y),
                            radius = radiusPx * 0.65f,
                            color = color
                        )
                        else -> drawCrystalSnowflake(
                            center = Offset(x, y),
                            radius = radiusPx,
                            color = color,
                            rotationDeg = spinDeg
                        )
                    }
                }
                ActiveSeason.SPRING -> {
                    if (p.tintIndex == 0) {
                        drawSakuraBlossom(
                            center = Offset(x, y),
                            radius = radiusPx * 0.92f,
                            petalColor = color,
                            rotationDeg = spinDeg
                        )
                    } else {
                        drawNotchedSakuraPetal(
                            center = Offset(x, y),
                            radius = radiusPx,
                            color = color,
                            rotationDeg = spinDeg
                        )
                    }
                }
                ActiveSeason.AUTUMN -> {
                    val flutter = 0.42f + 0.58f * kotlin.math.abs(cos(t * 1.15f + p.phase))
                    drawMapleLeaf(
                        center = Offset(x, y),
                        radius = radiusPx,
                        color = color,
                        rotationDeg = spinDeg,
                        flutterScaleX = flutter,
                        softBackground = p.tintIndex == 2 && p.alpha < 0.36f
                    )
                }
                ActiveSeason.ONAM -> {
                    if (p.tintIndex == 0) {
                        drawPookkalamMarigold(
                            center = Offset(x, y),
                            radius = radiusPx * 0.95f,
                            color = color,
                            rotationDeg = spinDeg
                        )
                    } else {
                        drawFlowerPetal(
                            center = Offset(x, y),
                            radius = radiusPx,
                            color = color,
                            rotationDeg = spinDeg,
                            veinColor = Color(0xFFFFF8E7).copy(alpha = (color.alpha * 0.48f).coerceIn(0f, 1f))
                        )
                    }
                }
                ActiveSeason.VISHU -> {
                    if (p.tintIndex == 0) {
                        drawKanikonnaBlossom(
                            center = Offset(x, y),
                            radius = radiusPx * 0.98f,
                            petalColor = color,
                            rotationDeg = spinDeg
                        )
                    } else {
                        drawFlowerPetal(
                            center = Offset(x, y),
                            radius = radiusPx,
                            color = color,
                            rotationDeg = spinDeg,
                            veinColor = Color(0xFFD97706).copy(alpha = (color.alpha * 0.42f).coerceIn(0f, 1f))
                        )
                    }
                }
                ActiveSeason.FESTIVE -> {
                    // Gently rising Diwali diya flames & warm star sparks
                    val risingY = h - y
                    if (p.tintIndex == 1) {
                        drawDiyaFlame(
                            center = Offset(x, risingY),
                            radius = radiusPx,
                            outerColor = color
                        )
                    } else {
                        drawStarSparkle(
                            center = Offset(x, risingY),
                            radius = radiusPx * 0.88f,
                            color = color,
                            rotationDeg = spinDeg * 0.4f
                        )
                    }
                }
                else -> {
                    drawStarSparkle(
                        center = Offset(x, y),
                        radius = radiusPx,
                        color = color,
                        rotationDeg = spinDeg
                    )
                }
            }
        }
    }
}

@Composable
private fun SummerNightSkyEmblem(
    isLightSurface: Boolean,
    modifier: Modifier = Modifier
) {
    val stars = remember {
        val rng = Random(909)
        List(22) {
            Particle(
                xFraction = rng.nextFloat(),
                yOffset = 0.02f + rng.nextFloat() * 0.36f,
                speed = 0.7f + rng.nextFloat() * 1.4f,
                radiusDp = 0.9f + rng.nextFloat() * 1.4f,
                driftAmplitude = 0f,
                phase = rng.nextFloat() * (2f * PI.toFloat()),
                alpha = 0.22f + rng.nextFloat() * 0.42f,
                tintIndex = rng.nextInt(3)
            )
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    var timeSec by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(lifecycleOwner) {
        val minIntervalNanos = 41_666_666L // 24 FPS gentle twinkle
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var lastNanos = withFrameNanos { it }
            var accSec = timeSec
            while (true) {
                val frameNanos = withFrameNanos { it }
                val delta = frameNanos - lastNanos
                if (delta >= minIntervalNanos) {
                    accSec += delta / 1_000_000_000f
                    timeSec = accSec
                    lastNanos = frameNanos
                }
            }
        }
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return@Canvas

        // Soft upper-right moonlight atmosphere (zero sun at night)
        val moonCenter = Offset(w * 0.92f, 22.dp.toPx())
        val haloR = 115.dp.toPx()
        val intensity = if (isLightSurface) 0.55f else 1.0f

        drawCircle(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.00f to Color(0xFFE0F2FE).copy(alpha = 0.16f * intensity),
                    0.35f to Color(0xFF93C5FD).copy(alpha = 0.10f * intensity),
                    0.70f to Color(0xFF3B82F6).copy(alpha = 0.04f * intensity),
                    1.00f to Color.Transparent
                ),
                center = moonCenter,
                radius = haloR
            ),
            radius = haloR,
            center = moonCenter
        )

        // Tiny gently twinkling night stars in the upper sky
        for (star in stars) {
            val twinkle = 0.45f + 0.55f * (0.5f + 0.5f * sin(timeSec * star.speed + star.phase))
            val starColor = when (star.tintIndex) {
                0 -> Color(0xFFF8FAFC)
                1 -> Color(0xFFDBEAFE)
                else -> Color(0xFFE0E7FF)
            }
            val cx = star.xFraction * w
            val cy = star.yOffset * h
            val r = star.radiusDp.dp.toPx()
            drawCircle(
                color = starColor.copy(alpha = (star.alpha * twinkle * intensity).coerceIn(0f, 0.75f)),
                radius = r,
                center = Offset(cx, cy)
            )
        }
    }
}

@Composable
private fun SummerSunEmblem(
    isLightSurface: Boolean,
    modifier: Modifier = Modifier
) {
    val motes = remember {
        val rng = Random(404)
        List(18) {
            Particle(
                xFraction = rng.nextFloat(),
                yOffset = rng.nextFloat() * 0.70f,
                speed = 0.008f + rng.nextFloat() * 0.012f,
                radiusDp = 1.8f + rng.nextFloat() * 2.8f,
                driftAmplitude = 10f + rng.nextFloat() * 14f,
                phase = rng.nextFloat() * (2f * PI.toFloat()),
                alpha = 0.14f + rng.nextFloat() * 0.22f,
                tintIndex = rng.nextInt(3)
            )
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    var timeSec by remember { mutableFloatStateOf(0f) }
    // Single 30 FPS lifecycle-aware clock drives pulse, flare drift, and golden dust motes together
    LaunchedEffect(lifecycleOwner) {
        val minIntervalNanos = 33_333_333L
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var lastNanos = withFrameNanos { it }
            var accSec = timeSec
            while (true) {
                val frameNanos = withFrameNanos { it }
                val delta = frameNanos - lastNanos
                if (delta >= minIntervalNanos) {
                    accSec += delta / 1_000_000_000f
                    timeSec = accSec
                    lastNanos = frameNanos
                }
            }
        }
    }
    val pulse = 1.0f + 0.06f * sin(timeSec * (PI.toFloat() / 5.2f))
    val flareDrift = sin(timeSec * (PI.toFloat() / 9.0f))

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return@Canvas

        // Miniature optical sun tucked softly in the upper-right sky (clear of Settings gear)
        val sunCenter = Offset(w * 0.95f, 14.dp.toPx())
        val outerGlowR = 135.dp.toPx() * pulse
        val midGlowR = 58.dp.toPx() * pulse
        val coreR = 16.dp.toPx() * pulse
        val intensity = if (isLightSurface) 0.85f else 1.0f

        // 1. Atmospheric warm golden sky bloom
        drawCircle(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.00f to Color(0xFFFFF8E1).copy(alpha = 0.26f * intensity),
                    0.22f to Color(0xFFFDE68A).copy(alpha = 0.20f * intensity),
                    0.55f to Color(0xFFFB923C).copy(alpha = 0.09f * intensity),
                    1.00f to Color.Transparent
                ),
                center = sunCenter,
                radius = outerGlowR.coerceAtLeast(1f)
            ),
            radius = outerGlowR.coerceAtLeast(1f),
            center = sunCenter
        )

        // 2. Soft radiant solar halo + luminous miniature core
        drawCircle(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.00f to Color(0xFFFFFBEB).copy(alpha = 0.52f * intensity),
                    0.45f to Color(0xFFFDE047).copy(alpha = 0.22f * intensity),
                    1.00f to Color.Transparent
                ),
                center = sunCenter,
                radius = midGlowR.coerceAtLeast(1f)
            ),
            radius = midGlowR.coerceAtLeast(1f),
            center = sunCenter
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFFFFFFFF).copy(alpha = 0.65f * intensity),
                    Color(0xFFFFF3C4).copy(alpha = 0.30f * intensity),
                    Color.Transparent
                ),
                center = sunCenter,
                radius = coreR.coerceAtLeast(1f)
            ),
            radius = coreR.coerceAtLeast(1f),
            center = sunCenter
        )

        // 3. Delicate photographic lens-flare bokeh disc along the diagonal optical axis
        val axisDx = -w * 0.24f + flareDrift * 6.dp.toPx()
        val axisDy = 74.dp.toPx() + flareDrift * 3.dp.toPx()
        val warmFlareCenter = Offset(sunCenter.x + axisDx * 0.55f, sunCenter.y + axisDy * 0.55f)
        val warmFlareR = 26.dp.toPx() * pulse
        drawCircle(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.00f to Color(0xFFFB923C).copy(alpha = 0.03f * intensity),
                    0.72f to Color(0xFFFB923C).copy(alpha = 0.09f * intensity),
                    0.94f to Color(0xFFFED7AA).copy(alpha = 0.14f * intensity),
                    1.00f to Color.Transparent
                ),
                center = warmFlareCenter,
                radius = warmFlareR.coerceAtLeast(1f)
            ),
            radius = warmFlareR.coerceAtLeast(1f),
            center = warmFlareCenter
        )

        // 4. Whisper-subtle iridescent chromatic lens halo ring (inspired by real optical flare)
        val haloCenter = Offset(sunCenter.x + axisDx * 1.15f, sunCenter.y + axisDy * 1.15f)
        val haloR = 54.dp.toPx()
        val spectralColors = listOf(
            Color(0xFFF59E0B) to 1.00f,
            Color(0xFFF472B6) to 0.96f,
            Color(0xFF38BDF8) to 0.92f
        )
        spectralColors.forEach { (tint, frac) ->
            drawCircle(
                color = tint.copy(alpha = 0.055f * intensity),
                radius = haloR * frac,
                center = haloCenter,
                style = Stroke(width = 2.2.dp.toPx())
            )
        }

        // 5. Miniature luminous golden sun-motes (soft optical bokeh orbs)
        val t = timeSec
        motes.forEach { p ->
            val yFrac = (p.yOffset + t * p.speed) % 0.72f
            val y = yFrac * h
            val x = (p.xFraction * w + sin(t * 0.55f + p.phase) * p.driftAmplitude).coerceIn(0f, w)
            val shimmer = 0.65f + 0.35f * sin(t * 1.4f + p.phase)
            val r = p.radiusDp.dp.toPx() * (0.9f + 0.2f * shimmer)
            val moteColor = when (p.tintIndex) {
                0 -> Color(0xFFFFFBEB)
                1 -> Color(0xFFFDE68A)
                else -> Color(0xFFFDBA74)
            }
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        moteColor.copy(alpha = (p.alpha * shimmer * 1.1f).coerceIn(0f, 0.55f)),
                        moteColor.copy(alpha = (p.alpha * shimmer * 0.35f).coerceIn(0f, 0.22f)),
                        Color.Transparent
                    ),
                    center = Offset(x, y),
                    radius = (r * 2.2f).coerceAtLeast(1f)
                ),
                radius = (r * 2.2f).coerceAtLeast(1f),
                center = Offset(x, y)
            )
        }
    }
}

/**
 * Soft out-of-focus snow bokeh orb for photographic winter depth-of-field.
 */
private fun DrawScope.drawSnowBokehOrb(
    center: Offset,
    radius: Float,
    color: Color
) {
    drawCircle(
        brush = Brush.radialGradient(
            colorStops = arrayOf(
                0.00f to Color.White.copy(alpha = (color.alpha * 0.75f).coerceIn(0f, 1f)),
                0.55f to color.copy(alpha = (color.alpha * 0.45f).coerceIn(0f, 1f)),
                1.00f to Color.Transparent
            ),
            center = center,
            radius = (radius * 1.65f).coerceAtLeast(1f)
        ),
        radius = (radius * 1.65f).coerceAtLeast(1f),
        center = center
    )
}

/**
 * Draws a miniature macro 6-pointed dendritic crystal snowflake with a hexagonal ice core,
 * two symmetrical tiers of fern-like side-spurs, and a subtle frosted specular halo.
 */
private fun DrawScope.drawCrystalSnowflake(
    center: Offset,
    radius: Float,
    color: Color,
    rotationDeg: Float
) {
    val primaryStroke = (radius * 0.115f).coerceIn(0.85f, 1.85f)
    val spurStroke = (primaryStroke * 0.76f).coerceAtLeast(0.65f)
    val highlightColor = Color.White.copy(alpha = (color.alpha * 0.92f).coerceIn(0f, 1f))

    rotate(degrees = rotationDeg, pivot = center) {
        // Subtle frosted ice halo
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    color.copy(alpha = (color.alpha * 0.24f).coerceIn(0f, 1f)),
                    color.copy(alpha = (color.alpha * 0.08f).coerceIn(0f, 1f)),
                    Color.Transparent
                ),
                center = center,
                radius = (radius * 1.35f).coerceAtLeast(1f)
            ),
            radius = (radius * 1.35f).coerceAtLeast(1f),
            center = center
        )

        // Hexagonal translucent ice core plate
        val coreR = radius * 0.24f
        val hexPath = Path().apply {
            for (i in 0 until 6) {
                val a = (i * 60.0) * PI / 180.0
                val px = center.x + cos(a).toFloat() * coreR
                val py = center.y + sin(a).toFloat() * coreR
                if (i == 0) moveTo(px, py) else lineTo(px, py)
            }
            close()
        }
        drawPath(path = hexPath, color = color.copy(alpha = (color.alpha * 0.42f).coerceIn(0f, 1f)))
        drawPath(path = hexPath, color = highlightColor, style = Stroke(width = spurStroke))

        // 6 symmetrical crystalline arms with dual-tier dendritic fern branches
        for (i in 0 until 6) {
            val angle = (i * 60.0) * PI / 180.0
            val cosA = cos(angle).toFloat()
            val sinA = sin(angle).toFloat()
            val tip = Offset(center.x + cosA * radius, center.y + sinA * radius)

            // Main crystal spine
            drawLine(
                color = highlightColor,
                start = center,
                end = tip,
                strokeWidth = primaryStroke,
                cap = StrokeCap.Round
            )

            // Inner dendritic V-branches at 44%
            val innerOrigin = Offset(center.x + cosA * radius * 0.44f, center.y + sinA * radius * 0.44f)
            val innerLen = radius * 0.34f
            for (deltaDeg in listOf(-56.0, 56.0)) {
                val bAngle = angle + deltaDeg * PI / 180.0
                drawLine(
                    color = color,
                    start = innerOrigin,
                    end = Offset(
                        innerOrigin.x + cos(bAngle).toFloat() * innerLen,
                        innerOrigin.y + sin(bAngle).toFloat() * innerLen
                    ),
                    strokeWidth = spurStroke,
                    cap = StrokeCap.Round
                )
            }

            // Outer dendritic V-branches at 72%
            val outerOrigin = Offset(center.x + cosA * radius * 0.72f, center.y + sinA * radius * 0.72f)
            val outerLen = radius * 0.24f
            for (deltaDeg in listOf(-52.0, 52.0)) {
                val bAngle = angle + deltaDeg * PI / 180.0
                drawLine(
                    color = highlightColor,
                    start = outerOrigin,
                    end = Offset(
                        outerOrigin.x + cos(bAngle).toFloat() * outerLen,
                        outerOrigin.y + sin(bAngle).toFloat() * outerLen
                    ),
                    strokeWidth = spurStroke * 0.9f,
                    cap = StrokeCap.Round
                )
            }

            // Tiny crystal tip sparkle
            drawCircle(
                color = highlightColor,
                radius = (primaryStroke * 0.62f).coerceAtLeast(0.7f),
                center = tip
            )
        }
    }
}

/**
 * Draws a graceful curved flower petal / leaf silhouette (used for Onam Pookkalam petals,
 * Vishu Kanikonna yellow petals, Spring blossoms, and Autumn leaves).
 */
private fun DrawScope.drawFlowerPetal(
    center: Offset,
    radius: Float,
    color: Color,
    rotationDeg: Float,
    veinColor: Color
) {
    rotate(degrees = rotationDeg, pivot = center) {
        val len = radius * 1.35f
        val halfW = radius * 0.62f
        val path = Path().apply {
            moveTo(center.x, center.y - len)
            cubicTo(
                center.x + halfW, center.y - len * 0.35f,
                center.x + halfW * 0.85f, center.y + len * 0.55f,
                center.x, center.y + len * 0.85f
            )
            cubicTo(
                center.x - halfW * 0.85f, center.y + len * 0.55f,
                center.x - halfW, center.y - len * 0.35f,
                center.x, center.y - len
            )
            close()
        }
        drawPath(path = path, color = color)
        drawLine(
            color = veinColor,
            start = Offset(center.x, center.y + len * 0.65f),
            end = Offset(center.x, center.y - len * 0.55f),
            strokeWidth = (radius * 0.11f).coerceIn(0.8f, 1.6f),
            cap = StrokeCap.Round
        )
    }
}

/**
 * Draws a delicate 5-petal golden yellow Kanikonna (Cassia fistula) blossom for Vishu.
 */
private fun DrawScope.drawKanikonnaBlossom(
    center: Offset,
    radius: Float,
    petalColor: Color,
    rotationDeg: Float
) {
    rotate(degrees = rotationDeg, pivot = center) {
        val petalDist = radius * 0.52f
        val petalR = radius * 0.42f
        for (i in 0 until 5) {
            val angle = (i * 72.0) * PI / 180.0
            val px = center.x + cos(angle).toFloat() * petalDist
            val py = center.y + sin(angle).toFloat() * petalDist
            drawOval(
                color = petalColor,
                topLeft = Offset(px - petalR, py - petalR * 0.78f),
                size = Size(petalR * 2f, petalR * 1.56f)
            )
        }
        // Warm amber center stamen
        drawCircle(
            color = Color(0xFFB45309).copy(alpha = (petalColor.alpha * 0.9f).coerceIn(0f, 1f)),
            radius = (radius * 0.22f).coerceAtLeast(1.5f),
            center = center
        )
    }
}


/**
 * Draws an original 4-point Bethlehem / Festive star sparkle with tapered crystal rays.
 */
private fun DrawScope.drawStarSparkle(
    center: Offset,
    radius: Float,
    color: Color,
    rotationDeg: Float
) {
    rotate(degrees = rotationDeg, pivot = center) {
        val inner = radius * 0.24f
        val path = Path().apply {
            moveTo(center.x, center.y - radius)
            quadraticTo(center.x + inner * 0.4f, center.y - inner * 0.4f, center.x + radius, center.y)
            quadraticTo(center.x + inner * 0.4f, center.y + inner * 0.4f, center.x, center.y + radius)
            quadraticTo(center.x - inner * 0.4f, center.y + inner * 0.4f, center.x - radius, center.y)
            quadraticTo(center.x - inner * 0.4f, center.y - inner * 0.4f, center.x, center.y - radius)
            close()
        }
        drawCircle(
            color = color.copy(alpha = (color.alpha * 0.22f).coerceIn(0f, 1f)),
            radius = radius * 1.1f,
            center = center
        )
        drawPath(path = path, color = color)
    }
}

/**
 * Draws a delicate Christmas bauble ornament with a tiny golden cap and specular highlight.
 */
private fun DrawScope.drawHollyBauble(
    center: Offset,
    radius: Float,
    color: Color
) {
    drawCircle(color = color, radius = radius, center = center)
    // Specular highlight dot
    drawCircle(
        color = Color.White.copy(alpha = (color.alpha * 0.55f).coerceIn(0f, 1f)),
        radius = radius * 0.26f,
        center = Offset(center.x - radius * 0.30f, center.y - radius * 0.30f)
    )
    // Tiny gold ornament cap
    drawLine(
        color = Color(0xFFFFD54F).copy(alpha = color.alpha),
        start = Offset(center.x - radius * 0.28f, center.y - radius * 1.05f),
        end = Offset(center.x + radius * 0.28f, center.y - radius * 1.05f),
        strokeWidth = (radius * 0.28f).coerceAtLeast(1.4f),
        cap = StrokeCap.Round
    )
}

/**
 * Draws a notched Spring Sakura (cherry blossom) petal with its signature V-notch at the tip.
 */
private fun DrawScope.drawNotchedSakuraPetal(
    center: Offset,
    radius: Float,
    color: Color,
    rotationDeg: Float
) {
    rotate(degrees = rotationDeg, pivot = center) {
        val len = radius * 1.25f
        val halfW = radius * 0.72f
        val path = Path().apply {
            moveTo(center.x, center.y + len * 0.80f)
            cubicTo(
                center.x - halfW, center.y + len * 0.20f,
                center.x - halfW * 0.95f, center.y - len * 0.75f,
                center.x - halfW * 0.26f, center.y - len
            )
            // Signature sakura tip V-notch
            lineTo(center.x, center.y - len * 0.72f)
            lineTo(center.x + halfW * 0.26f, center.y - len)
            cubicTo(
                center.x + halfW * 0.95f, center.y - len * 0.75f,
                center.x + halfW, center.y + len * 0.20f,
                center.x, center.y + len * 0.80f
            )
            close()
        }
        drawPath(path = path, color = color)
    }
}

/**
 * Draws a delicate 5-petal Spring Sakura blossom with a soft blush center.
 */
private fun DrawScope.drawSakuraBlossom(
    center: Offset,
    radius: Float,
    petalColor: Color,
    rotationDeg: Float
) {
    rotate(degrees = rotationDeg, pivot = center) {
        for (i in 0 until 5) {
            val angle = i * 72f
            rotate(degrees = angle, pivot = center) {
                drawNotchedSakuraPetal(
                    center = Offset(center.x, center.y - radius * 0.48f),
                    radius = radius * 0.44f,
                    color = petalColor,
                    rotationDeg = 0f
                )
            }
        }
        drawCircle(
            color = Color(0xFFBE185D).copy(alpha = (petalColor.alpha * 0.75f).coerceIn(0f, 1f)),
            radius = (radius * 0.18f).coerceAtLeast(1.4f),
            center = center
        )
    }
}

/**
 * Draws an organic miniature 5-lobed serrated Autumn maple leaf with warm gradient shading,
 * slender curved petiole stem, radiating palmate veins, and subtle 3D tumbling flutter.
 */
private fun DrawScope.drawMapleLeaf(
    center: Offset,
    radius: Float,
    color: Color,
    rotationDeg: Float,
    flutterScaleX: Float = 1f,
    softBackground: Boolean = false
) {
    rotate(degrees = rotationDeg, pivot = center) {
        scale(scaleX = flutterScaleX.coerceIn(0.35f, 1f), scaleY = 1f, pivot = center) {
            val r = radius * 1.18f
            val baseAlpha = if (softBackground) (color.alpha * 0.58f).coerceIn(0f, 1f) else color.alpha

            if (softBackground) {
                // Soft out-of-focus distant autumn leaf bokeh glow
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            color.copy(alpha = (baseAlpha * 0.55f).coerceIn(0f, 1f)),
                            Color.Transparent
                        ),
                        center = center,
                        radius = (r * 1.35f).coerceAtLeast(1f)
                    ),
                    radius = (r * 1.35f).coerceAtLeast(1f),
                    center = center
                )
            }

            // Organic serrated 5-lobed maple leaf silhouette
            val leafPath = Path().apply {
                // Crown central lobe with serrated side teeth
                moveTo(center.x, center.y - r * 1.05f)
                lineTo(center.x + r * 0.14f, center.y - r * 0.72f)
                lineTo(center.x + r * 0.30f, center.y - r * 0.76f)
                lineTo(center.x + r * 0.24f, center.y - r * 0.44f)
                // Upper-right serrated lobe
                lineTo(center.x + r * 0.68f, center.y - r * 0.56f)
                lineTo(center.x + r * 0.62f, center.y - r * 0.34f)
                lineTo(center.x + r * 0.94f, center.y - r * 0.26f)
                lineTo(center.x + r * 0.62f, center.y - r * 0.04f)
                lineTo(center.x + r * 0.76f, center.y + r * 0.12f)
                lineTo(center.x + r * 0.42f, center.y + r * 0.16f)
                // Lower-right basal lobe
                lineTo(center.x + r * 0.62f, center.y + r * 0.42f)
                lineTo(center.x + r * 0.24f, center.y + r * 0.38f)
                lineTo(center.x + r * 0.10f, center.y + r * 0.52f)
                // Notched stem base
                lineTo(center.x, center.y + r * 0.44f)
                // Lower-left basal lobe
                lineTo(center.x - r * 0.10f, center.y + r * 0.52f)
                lineTo(center.x - r * 0.24f, center.y + r * 0.38f)
                lineTo(center.x - r * 0.62f, center.y + r * 0.42f)
                lineTo(center.x - r * 0.42f, center.y + r * 0.16f)
                // Upper-left serrated lobe
                lineTo(center.x - r * 0.76f, center.y + r * 0.12f)
                lineTo(center.x - r * 0.62f, center.y - r * 0.04f)
                lineTo(center.x - r * 0.94f, center.y - r * 0.26f)
                lineTo(center.x - r * 0.62f, center.y - r * 0.34f)
                lineTo(center.x - r * 0.68f, center.y - r * 0.56f)
                // Left side of central crown lobe
                lineTo(center.x - r * 0.24f, center.y - r * 0.44f)
                lineTo(center.x - r * 0.30f, center.y - r * 0.76f)
                lineTo(center.x - r * 0.14f, center.y - r * 0.72f)
                close()
            }

            // Warm multi-tone autumn shading (sunlit amber heart -> burnt orange -> russet tips)
            val leafBrush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.00f to Color(0xFFFBBF24).copy(alpha = (baseAlpha * 1.05f).coerceIn(0f, 0.92f)),
                    0.52f to color.copy(alpha = baseAlpha),
                    1.00f to Color(0xFF9A3412).copy(alpha = (baseAlpha * 0.95f).coerceIn(0f, 0.90f))
                ),
                center = Offset(center.x, center.y + r * 0.10f),
                radius = (r * 1.15f).coerceAtLeast(1f)
            )
            drawPath(path = leafPath, brush = leafBrush)

            // Delicate sunlit-russet edge definition
            drawPath(
                path = leafPath,
                color = Color(0xFF7C2D12).copy(alpha = (baseAlpha * 0.38f).coerceIn(0f, 1f)),
                style = Stroke(width = (radius * 0.07f).coerceIn(0.6f, 1.1f))
            )

            // Slender curved petiole stem
            val stemStroke = (radius * 0.085f).coerceIn(0.65f, 1.3f)
            val stemColor = Color(0xFF9A3412).copy(alpha = (baseAlpha * 0.85f).coerceIn(0f, 1f))
            val stemPath = Path().apply {
                moveTo(center.x, center.y + r * 0.42f)
                quadraticTo(
                    center.x + r * 0.08f, center.y + r * 0.74f,
                    center.x + r * 0.22f, center.y + r * 1.04f
                )
            }
            drawPath(path = stemPath, color = stemColor, style = Stroke(width = stemStroke, cap = StrokeCap.Round))

            // Fine palmate inner venation
            if (!softBackground) {
                val veinColor = Color(0xFFFEF3C7).copy(alpha = (baseAlpha * 0.40f).coerceIn(0f, 1f))
                val veinStroke = (radius * 0.065f).coerceIn(0.55f, 1.05f)
                val origin = Offset(center.x, center.y + r * 0.38f)
                drawLine(veinColor, origin, Offset(center.x, center.y - r * 0.78f), veinStroke, StrokeCap.Round)
                drawLine(veinColor, origin, Offset(center.x + r * 0.68f, center.y - r * 0.24f), veinStroke * 0.85f, StrokeCap.Round)
                drawLine(veinColor, origin, Offset(center.x - r * 0.68f, center.y - r * 0.24f), veinStroke * 0.85f, StrokeCap.Round)
                drawLine(veinColor, origin, Offset(center.x + r * 0.46f, center.y + r * 0.34f), veinStroke * 0.75f, StrokeCap.Round)
                drawLine(veinColor, origin, Offset(center.x - r * 0.46f, center.y + r * 0.34f), veinStroke * 0.75f, StrokeCap.Round)
            }
        }
    }
}

/**
 * Draws an original 8-petal Onam Pookkalam marigold flower floret.
 */
private fun DrawScope.drawPookkalamMarigold(
    center: Offset,
    radius: Float,
    color: Color,
    rotationDeg: Float
) {
    rotate(degrees = rotationDeg, pivot = center) {
        val dist = radius * 0.46f
        val pR = radius * 0.34f
        for (i in 0 until 8) {
            val angle = (i * 45.0) * PI / 180.0
            val px = center.x + cos(angle).toFloat() * dist
            val py = center.y + sin(angle).toFloat() * dist
            drawCircle(color = color, radius = pR, center = Offset(px, py))
        }
        drawCircle(
            color = Color(0xFFFFF8E7).copy(alpha = (color.alpha * 0.85f).coerceIn(0f, 1f)),
            radius = radius * 0.24f,
            center = center
        )
    }
}

/**
 * Draws a warm rising Diwali Diya flame teardrop with bright golden core.
 */
private fun DrawScope.drawDiyaFlame(
    center: Offset,
    radius: Float,
    outerColor: Color
) {
    val h = radius * 1.45f
    val w = radius * 0.72f
    val outer = Path().apply {
        moveTo(center.x, center.y - h)
        cubicTo(center.x + w, center.y - h * 0.15f, center.x + w, center.y + h * 0.65f, center.x, center.y + h * 0.75f)
        cubicTo(center.x - w, center.y + h * 0.65f, center.x - w, center.y - h * 0.15f, center.x, center.y - h)
        close()
    }
    drawCircle(
        color = outerColor.copy(alpha = (outerColor.alpha * 0.25f).coerceIn(0f, 1f)),
        radius = radius * 1.4f,
        center = center
    )
    drawPath(path = outer, color = outerColor)
    drawCircle(
        color = Color(0xFFFFFBEB).copy(alpha = (outerColor.alpha * 0.9f).coerceIn(0f, 1f)),
        radius = radius * 0.34f,
        center = Offset(center.x, center.y + h * 0.18f)
    )
}

