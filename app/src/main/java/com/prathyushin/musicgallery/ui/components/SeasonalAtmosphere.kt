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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Path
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

/**
 * Security-locked seasonal resolver:
 * Users may ONLY turn the current real-world season/weather atmosphere ON (AUTO) or OFF.
 * Manual overrides to arbitrary seasons or festivals are intentionally blocked even if
 * present in legacy preferences or imported backups.
 */
fun resolveActiveSeason(
    preference: SeasonPreference,
    region: UserRegion = UserRegion.GLOBAL,
    liveWeatherSeason: ActiveSeason? = null
): ActiveSeason {
    if (preference == SeasonPreference.OFF) return ActiveSeason.NONE
    if (liveWeatherSeason != null && liveWeatherSeason != ActiveSeason.NONE) return liveWeatherSeason

    val cal = Calendar.getInstance()
    val year = cal.get(Calendar.YEAR)
    val month = cal.get(Calendar.MONTH) + 1
    val day = cal.get(Calendar.DAY_OF_MONTH)

    return if (region == UserRegion.INDIA_KERALA) {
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
                    ActiveSeason.WINTER, ActiveSeason.CHRISTMAS -> 5.2f + rng.nextFloat() * 4.6f
                    ActiveSeason.ONAM, ActiveSeason.VISHU -> 5.6f + rng.nextFloat() * 4.4f
                    ActiveSeason.SPRING -> 5.2f + rng.nextFloat() * 4.0f
                    ActiveSeason.AUTUMN -> 6.0f + rng.nextFloat() * 4.5f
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
                    drawCrystalSnowflake(
                        center = Offset(x, y),
                        radius = radiusPx,
                        color = color,
                        rotationDeg = spinDeg
                    )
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
                    drawMapleLeaf(
                        center = Offset(x, y),
                        radius = radiusPx,
                        color = color,
                        rotationDeg = spinDeg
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

        // Original sunlit drifting dandelion pappus seeds
        val t = timeSec
        motes.forEach { p ->
            val yFrac = (p.yOffset + t * p.speed) % 0.65f
            val y = yFrac * h
            val x = (p.xFraction * w + sin(t * 0.65f + p.phase) * p.driftAmplitude).coerceIn(0f, w)
            val r = (p.radiusDp * 2.4f).dp.toPx()
            drawDandelionSeed(
                center = Offset(x, y),
                radius = r,
                color = Color(0xFFFFE57F).copy(alpha = (p.alpha * 1.15f).coerceAtMost(0.75f)),
                tiltDeg = sin(t * 0.8f + p.phase) * 18f
            )
        }
    }
}


/**
 * Draws a crisp 6-pointed crystalline snowflake with symmetrical dendritic V-branches.
 */
private fun DrawScope.drawCrystalSnowflake(
    center: Offset,
    radius: Float,
    color: Color,
    rotationDeg: Float
) {
    val stroke = (radius * 0.16f).coerceIn(1.1f, 2.4f)
    rotate(degrees = rotationDeg, pivot = center) {
        // Subtle icy halo
        drawCircle(
            color = color.copy(alpha = (color.alpha * 0.16f).coerceIn(0f, 1f)),
            radius = radius * 1.15f,
            center = center
        )
        for (i in 0 until 6) {
            val angle = (i * 60.0) * PI / 180.0
            val cosA = cos(angle).toFloat()
            val sinA = sin(angle).toFloat()
            val tip = Offset(center.x + cosA * radius, center.y + sinA * radius)
            drawLine(
                color = color,
                start = center,
                end = tip,
                strokeWidth = stroke,
                cap = StrokeCap.Round
            )
            // Symmetrical crystal side-branches at 60% along each arm
            val branchOrigin = Offset(center.x + cosA * radius * 0.58f, center.y + sinA * radius * 0.58f)
            val branchLen = radius * 0.36f
            for (deltaDeg in listOf(-45.0, 45.0)) {
                val bAngle = angle + deltaDeg * PI / 180.0
                val bEnd = Offset(
                    branchOrigin.x + cos(bAngle).toFloat() * branchLen,
                    branchOrigin.y + sin(bAngle).toFloat() * branchLen
                )
                drawLine(
                    color = color,
                    start = branchOrigin,
                    end = bEnd,
                    strokeWidth = (stroke * 0.85f).coerceAtLeast(0.9f),
                    cap = StrokeCap.Round
                )
            }
        }
        drawCircle(
            color = color,
            radius = stroke * 0.9f,
            center = center
        )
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
 * Draws an original 5-lobe Autumn maple leaf silhouette with petiole stem and delicate veins.
 */
private fun DrawScope.drawMapleLeaf(
    center: Offset,
    radius: Float,
    color: Color,
    rotationDeg: Float
) {
    rotate(degrees = rotationDeg, pivot = center) {
        val r = radius * 1.15f
        val path = Path().apply {
            // Top central lobe
            moveTo(center.x, center.y - r)
            lineTo(center.x + r * 0.24f, center.y - r * 0.36f)
            // Upper-right lobe
            lineTo(center.x + r * 0.86f, center.y - r * 0.42f)
            lineTo(center.x + r * 0.46f, center.y + r * 0.04f)
            // Lower-right lobe
            lineTo(center.x + r * 0.70f, center.y + r * 0.42f)
            lineTo(center.x + r * 0.16f, center.y + r * 0.36f)
            // Base
            lineTo(center.x, center.y + r * 0.56f)
            // Lower-left lobe
            lineTo(center.x - r * 0.16f, center.y + r * 0.36f)
            lineTo(center.x - r * 0.70f, center.y + r * 0.42f)
            // Upper-left lobe
            lineTo(center.x - r * 0.46f, center.y + r * 0.04f)
            lineTo(center.x - r * 0.86f, center.y - r * 0.42f)
            lineTo(center.x - r * 0.24f, center.y - r * 0.36f)
            close()
        }
        drawPath(path = path, color = color)
        val veinColor = Color(0xFFFEF3C7).copy(alpha = (color.alpha * 0.42f).coerceIn(0f, 1f))
        val stroke = (radius * 0.10f).coerceIn(0.8f, 1.5f)
        // Stem + central midrib
        drawLine(
            color = veinColor,
            start = Offset(center.x, center.y + r * 0.92f),
            end = Offset(center.x, center.y - r * 0.65f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
        // Lateral lobe veins
        drawLine(
            color = veinColor,
            start = Offset(center.x, center.y + r * 0.12f),
            end = Offset(center.x + r * 0.54f, center.y - r * 0.24f),
            strokeWidth = stroke * 0.8f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = veinColor,
            start = Offset(center.x, center.y + r * 0.12f),
            end = Offset(center.x - r * 0.54f, center.y - r * 0.24f),
            strokeWidth = stroke * 0.8f,
            cap = StrokeCap.Round
        )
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

/**
 * Draws a delicate floating Summer dandelion pappus seed (slender stem + feathery fan).
 */
private fun DrawScope.drawDandelionSeed(
    center: Offset,
    radius: Float,
    color: Color,
    tiltDeg: Float
) {
    rotate(degrees = tiltDeg, pivot = center) {
        val stroke = (radius * 0.09f).coerceIn(0.8f, 1.4f)
        val top = Offset(center.x, center.y - radius * 0.35f)
        val bottom = Offset(center.x, center.y + radius * 0.75f)
        // Slender stem + seed pod
        drawLine(color = color, start = top, end = bottom, strokeWidth = stroke, cap = StrokeCap.Round)
        drawCircle(color = color, radius = stroke * 1.5f, center = bottom)
        // Feathery pappus crown filaments
        for (deg in listOf(-60.0, -30.0, 0.0, 30.0, 60.0)) {
            val rad = (-90.0 + deg) * PI / 180.0
            val tip = Offset(
                top.x + cos(rad).toFloat() * radius * 0.62f,
                top.y + sin(rad).toFloat() * radius * 0.62f
            )
            drawLine(color = color, start = top, end = tip, strokeWidth = stroke * 0.85f, cap = StrokeCap.Round)
        }
    }
}
