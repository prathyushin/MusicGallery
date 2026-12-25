package com.prathyushin.musicgallery.ui.components

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.delay
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private data class SoapPrismBubble(
    val id: Int,
    val x: Float,
    val y: Float,
    val radius: Float,
    val popped: Boolean = false
)

/**
 * Living Atmosphere Overlay refracting behind/across the Liquid Glass UI:
 * - Circadian Light (Golden Hour Caustics, Blue Hour Fireflies, Dawn Mist Dew)
 * - Hyper-Tactile Weather Physics (Gyroscope Monsoon Droplets, Sheet Lightning, Heat-Haze, Breezy Motes)
 * - Celestial Milestones (Full Moon Halo, Eclipse Corona, NYE Bokeh, Tappable Anniversary Prisms)
 * - Regional Micro-Atmospheres (Onam Pookkalam, Diwali Diya Embers, Holi Pigment Bloom)
 */
@Composable
fun LivingAtmosphereOverlay(
    config: LivingAtmosphereConfig,
    accentColor: Color,
    trackChangeNonce: Int = 0,
    motionSpeed: Float = 1.0f,
    modifier: Modifier = Modifier
) {
    if (!config.enabled) return

    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val now = remember { Calendar.getInstance() }
    val hour = now.get(Calendar.HOUR_OF_DAY)
    val minute = now.get(Calendar.MINUTE)
    val month1 = now.get(Calendar.MONTH) + 1
    val day = now.get(Calendar.DAY_OF_MONTH)

    val activeCircadian = config.circadianOverride ?: LivingAtmosphereEngine.resolveCircadianPhase(hour, minute)
    val activeWeather = config.weatherOverride ?: WeatherPhysicsMode.CALM
    val activeFestival = if (config.festivalOverride == FestivalAtmosphere.AUTO) {
        LivingAtmosphereEngine.resolveFestivalAtmosphere(month1, day)
    } else {
        config.festivalOverride
    }
    val lunar = remember { LivingAtmosphereEngine.computeLunarPhase(System.currentTimeMillis()) }

    val lifecycleOwner = LocalLifecycleOwner.current
    val speedMul = motionSpeed.coerceIn(0.5f, 1.5f)
    var slowPhase by remember { mutableFloatStateOf(0f) }
    var pulsePhase by remember { mutableFloatStateOf(0f) }
    // Thermal-friendly 24 FPS lifecycle-aware clock instead of continuous 120Hz infinite transitions
    LaunchedEffect(speedMul, lifecycleOwner) {
        val stepMs = 42L
        var elapsedMs = 0L
        val slowPeriodMs = (14_000f / speedMul).coerceAtLeast(1_000f)
        val pulsePeriodMs = (3_600f / speedMul).coerceAtLeast(500f)
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                delay(stepMs)
                elapsedMs += stepMs
                slowPhase = (elapsedMs % slowPeriodMs.toLong()) / slowPeriodMs
                val halfCycle = (elapsedMs % (pulsePeriodMs.toLong() * 2L)) / pulsePeriodMs
                pulsePhase = if (halfCycle <= 1f) halfCycle else 2f - halfCycle
            }
        }
    }

    // Gyroscope / accelerometer gravity vector for Monsoon Droplets
    var gravX by remember { mutableFloatStateOf(0f) }
    var gravY by remember { mutableFloatStateOf(0.8f) }
    DisposableEffect(activeWeather) {
        if (activeWeather != WeatherPhysicsMode.MONSOON_DROPLETS) {
            onDispose {}
        } else {
            val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            val accel = sm?.getDefaultSensor(Sensor.TYPE_GRAVITY)
                ?: sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    gravX = (-event.values[0] / 9.81f).coerceIn(-1f, 1f)
                    gravY = (event.values[1] / 9.81f).coerceIn(0.15f, 1f)
                }
                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }
            if (accel != null) {
                runCatching { sm?.registerListener(listener, accel, SensorManager.SENSOR_DELAY_UI) }
            }
            onDispose { runCatching { sm?.unregisterListener(listener) } }
        }
    }

    var droplets by remember {
        mutableStateOf(
            List(18) { idx ->
                GlassDroplet(
                    id = idx,
                    x = ((idx * 53 + 11) % 92 + 4) / 100f,
                    y = ((idx * 37) % 95) / 100f,
                    radius = 0.010f + (idx % 4) * 0.003f
                )
            }
        )
    }
    LaunchedEffect(activeWeather, lifecycleOwner) {
        if (activeWeather != WeatherPhysicsMode.MONSOON_DROPLETS) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (activeWeather == WeatherPhysicsMode.MONSOON_DROPLETS) {
                droplets = LivingAtmosphereEngine.stepDroplets(droplets, gravX, gravY, dtSec = 0.05f * speedMul)
                delay(50L)
            }
        }
    }

    // Holi watercolor pigment bloom on track skip
    var holiBloomAlpha by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(trackChangeNonce, activeFestival) {
        if (activeFestival == FestivalAtmosphere.HOLI_SPRING_BLOOM) {
            holiBloomAlpha = 0.45f
            while (holiBloomAlpha > 0.01f) {
                delay(40L)
                holiBloomAlpha = (holiBloomAlpha - 0.025f).coerceAtLeast(0f)
            }
        }
    }

    // Tappable Anniversary Soap-Bubble Prisms
    var prisms by remember {
        mutableStateOf(
            List(7) { idx ->
                SoapPrismBubble(
                    id = idx,
                    x = 0.14f + (idx * 0.12f) % 0.76f,
                    y = 0.18f + ((idx * 29) % 60) / 100f,
                    radius = 28f + (idx % 3) * 10f
                )
            }
        )
    }

    val touchModifier = if (activeFestival == FestivalAtmosphere.ANNIVERSARY_PRISMS) {
        Modifier.pointerInput(prisms) {
            detectTapGestures { tap ->
                val hit = prisms.firstOrNull { b ->
                    !b.popped && hypot(tap.x - b.x * size.width, tap.y - b.y * size.height) <= b.radius * 1.4f
                }
                if (hit != null) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    prisms = prisms.map { if (it.id == hit.id) it.copy(popped = true) else it }
                }
            }
        }
    } else {
        Modifier
    }

    Box(modifier = modifier.fillMaxSize().then(touchModifier)) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (w <= 1f || h <= 1f) return@Canvas

            // 1. Circadian Light Layer
            when (activeCircadian) {
                CircadianPhase.GOLDEN_HOUR -> {
                    val shift = (slowPhase - 0.5f) * w * 0.35f
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color(0x38FFB347),
                                Color(0x18FF8C42),
                                Color.Transparent
                            ),
                            start = Offset(shift, 0f),
                            end = Offset(w * 0.85f + shift, h * 0.65f)
                        )
                    )
                }
                CircadianPhase.BLUE_HOUR_FIREFLIES -> {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color(0x28131B4B), Color(0x140D1330), Color.Transparent)
                        )
                    )
                    for (i in 0 until 7) {
                        val angle = slowPhase * 2f * PI.toFloat() + i * 1.1f
                        val fx = w * (0.12f + (i * 0.13f) % 0.78f) + cos(angle) * 26f
                        val fy = h * (0.58f + (i % 4) * 0.08f) + sin(angle * 0.8f) * 18f
                        val glow = 0.25f + 0.55f * ((sin(pulsePhase * PI.toFloat() + i) + 1f) * 0.5f)
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(Color(0xFFE9FF70).copy(alpha = glow), Color.Transparent),
                                center = Offset(fx, fy),
                                radius = 26f
                            ),
                            radius = 26f,
                            center = Offset(fx, fy)
                        )
                    }
                }
                CircadianPhase.DAWN_MIST -> {
                    val dew = LivingAtmosphereEngine.computeDawnDewIntensity(hour, minute)
                        .takeIf { it > 0.05f } ?: 0.75f
                    for (i in 0 until 24) {
                        val onLeft = i % 2 == 0
                        val bx = if (onLeft) (8f + (i % 3) * 10f) else (w - 8f - (i % 3) * 10f)
                        val by = h * (0.08f + (i / 24f) * 0.84f)
                        drawCircle(
                            color = Color.White.copy(alpha = 0.22f * dew),
                            radius = (4f + (i % 3) * 2f) * dew,
                            center = Offset(bx, by)
                        )
                    }
                }
                CircadianPhase.DAYLIGHT -> Unit
            }

            // 2. Hyper-Tactile Weather Physics
            when (activeWeather) {
                WeatherPhysicsMode.MONSOON_DROPLETS -> {
                    droplets.forEach { d ->
                        val cx = d.x * w
                        val cy = d.y * h
                        val r = d.radius * w
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0.34f),
                                    Color(0xFF93C5FD).copy(alpha = 0.14f),
                                    Color.Transparent
                                ),
                                center = Offset(cx - r * 0.25f, cy - r * 0.25f),
                                radius = r.coerceAtLeast(1f)
                            ),
                            radius = r,
                            center = Offset(cx, cy)
                        )
                        drawCircle(
                            color = Color.White.copy(alpha = 0.32f),
                            radius = r,
                            center = Offset(cx, cy),
                            style = Stroke(width = 1.2f)
                        )
                    }
                }
                WeatherPhysicsMode.SHEET_LIGHTNING -> {
                    val flash = if (slowPhase in 0.74f..0.77f || slowPhase in 0.79f..0.81f) 0.22f else 0f
                    if (flash > 0f) {
                        drawRect(color = Color(0xFFC7D2FE).copy(alpha = flash))
                    }
                }
                WeatherPhysicsMode.SUMMER_HEAT_HAZE -> {
                    val path = Path()
                    val baseY = h * 0.84f
                    path.moveTo(0f, baseY)
                    var x = 0f
                    while (x <= w) {
                        val y = baseY + sin(x * 0.025f + slowPhase * 2f * PI.toFloat()) * 10f
                        path.lineTo(x, y)
                        x += 24f
                    }
                    drawPath(
                        path = path,
                        color = Color(0xFFFFB703).copy(alpha = 0.16f),
                        style = Stroke(width = 6f, cap = StrokeCap.Round)
                    )
                }
                WeatherPhysicsMode.BREEZY_MOTES -> {
                    for (i in 0 until 14) {
                        val mx = ((slowPhase * (0.6f + (i % 4) * 0.25f) + i * 0.11f) % 1f) * w
                        val my = h * (0.14f + (i * 0.06f) % 0.72f) + sin(slowPhase * 6f + i) * 14f
                        drawCircle(
                            color = Color(0xFFFFF3C4).copy(alpha = 0.28f),
                            radius = 3.5f + (i % 3) * 1.5f,
                            center = Offset(mx, my)
                        )
                    }
                }
                WeatherPhysicsMode.CALM -> Unit
            }

            // 3. Celestial Lunar Halo / Eclipse Corona
            if (config.lunarHaloEnabled && (lunar.isFullMoon || lunar.isEclipseDay || config.eclipseCoronaPreview)) {
                val isCorona = lunar.isEclipseDay || config.eclipseCoronaPreview
                val center = Offset(w * 0.5f, h * 0.34f)
                val ringRadius = w * 0.36f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = if (isCorona) {
                            listOf(Color.Transparent, Color(0x55FDBA74), Color(0x22FEF08A), Color.Transparent)
                        } else {
                            listOf(Color.Transparent, Color(0x38E2E8F0), Color.Transparent)
                        },
                        center = center,
                        radius = (ringRadius * 1.25f).coerceAtLeast(1f)
                    ),
                    radius = ringRadius * 1.25f,
                    center = center
                )
            }

            // 4. Regional & Festival Micro-Atmospheres
            when (activeFestival) {
                FestivalAtmosphere.ONAM_POOKKALAM -> {
                    val center = Offset(w * 0.5f, h * 0.34f)
                    val floral = listOf(Color(0x30FACC15), Color(0x28FB923C), Color(0x24EC4899), Color(0x2422C55E))
                    floral.forEachIndexed { idx, col ->
                        val r = w * (0.18f + idx * 0.065f) + pulsePhase * 8f
                        drawCircle(
                            color = col,
                            radius = r,
                            center = center,
                            style = Stroke(width = 7f)
                        )
                    }
                }
                FestivalAtmosphere.DIWALI_KARTHIKA_DEEPAM -> {
                    for (i in 0 until 12) {
                        val rise = (slowPhase + i * 0.09f) % 1f
                        val ex = w * (0.08f + (i * 0.082f) % 0.84f) + sin(rise * 8f + i) * 16f
                        val ey = h * (1.02f - rise * 0.55f)
                        val alpha = (1f - rise) * 0.65f
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(Color(0xFFFFD166).copy(alpha = alpha), Color.Transparent),
                                center = Offset(ex, ey),
                                radius = 16f
                            ),
                            radius = 16f,
                            center = Offset(ex, ey)
                        )
                    }
                }
                FestivalAtmosphere.HOLI_SPRING_BLOOM -> {
                    val alpha = holiBloomAlpha.coerceAtLeast(0.14f)
                    val pigments = listOf(Color(0xFFEC4899), Color(0xFF38BDF8), Color(0xFFFACC15), Color(0xFFA855F7))
                    pigments.forEachIndexed { idx, col ->
                        val cx = w * (0.22f + idx * 0.19f)
                        val cy = h * (0.25f + (idx % 2) * 0.25f)
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(col.copy(alpha = alpha), Color.Transparent),
                                center = Offset(cx, cy),
                                radius = (w * 0.34f).coerceAtLeast(1f)
                            ),
                            radius = w * 0.34f,
                            center = Offset(cx, cy)
                        )
                    }
                }
                FestivalAtmosphere.CHRISTMAS_FESTIVE_GLOW -> {
                    val warmGold = Color(0xFFFFD54F)
                    val crimson = Color(0xFFFF6B6B)
                    val frost = Color(0xFFE0F2FE)
                    for (i in 0 until 7) {
                        val phase = slowPhase * 2f * PI.toFloat() + i * 0.9f
                        val cx = w * ((i * 0.145f + 0.08f) % 0.92f)
                        val cy = h * (0.14f + (i % 3) * 0.24f) + sin(phase) * 18f
                        val r = 42f + (i % 3) * 20f
                        val tint = when (i % 3) {
                            0 -> warmGold
                            1 -> crimson
                            else -> frost
                        }
                        val pulse = (0.55f + 0.45f * sin(phase * 1.4f)).coerceIn(0f, 1f)
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(tint.copy(alpha = 0.22f * pulse), Color.Transparent),
                                center = Offset(cx, cy),
                                radius = r
                            ),
                            radius = r,
                            center = Offset(cx, cy)
                        )
                    }
                }
                FestivalAtmosphere.NYE_BOKEH_FIREWORKS -> {
                    val bursts = listOf(
                        Triple(0.24f, 0.22f, Color(0xFFF472B6)),
                        Triple(0.75f, 0.28f, Color(0xFF38BDF8)),
                        Triple(0.52f, 0.18f, Color(0xFFFBBF24))
                    )
                    bursts.forEachIndexed { idx, (bx, by, col) ->
                        val localP = (slowPhase + idx * 0.33f) % 1f
                        val spread = localP * w * 0.22f
                        val a = (1f - localP) * 0.45f
                        for (k in 0 until 8) {
                            val ang = k * (PI.toFloat() / 4f)
                            drawCircle(
                                color = col.copy(alpha = a),
                                radius = 14f,
                                center = Offset(bx * w + cos(ang) * spread, by * h + sin(ang) * spread)
                            )
                        }
                    }
                }
                FestivalAtmosphere.ANNIVERSARY_PRISMS -> {
                    prisms.filter { !it.popped }.forEach { b ->
                        val bx = b.x * w
                        val by = b.y * h + sin(slowPhase * 2f * PI.toFloat() + b.id) * 12f
                        drawCircle(
                            brush = Brush.sweepGradient(
                                colors = listOf(
                                    Color(0x4438BDF8),
                                    Color(0x44F472B6),
                                    Color(0x44FDE047),
                                    accentColor.copy(alpha = 0.35f),
                                    Color(0x4438BDF8)
                                ),
                                center = Offset(bx, by)
                            ),
                            radius = b.radius,
                            center = Offset(bx, by)
                        )
                        drawCircle(
                            color = Color.White.copy(alpha = 0.45f),
                            radius = b.radius,
                            center = Offset(bx, by),
                            style = Stroke(width = 1.6f)
                        )
                    }
                }
                FestivalAtmosphere.AUTO, FestivalAtmosphere.NONE -> Unit
            }
        }
    }
}
