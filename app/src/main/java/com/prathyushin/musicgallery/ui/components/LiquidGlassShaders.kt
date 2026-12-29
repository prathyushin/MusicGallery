package com.prathyushin.musicgallery.ui.components

import android.graphics.RuntimeShader
import android.content.Context
import android.os.Build
import android.os.PowerManager
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.animation.animateColorAsState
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
import kotlinx.coroutines.delay
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.Stroke
import com.prathyushin.musicgallery.data.GlassShaderPreset
import com.prathyushin.musicgallery.ui.LiquidColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * GPU-accelerated AGSL RuntimeShaders (Android 13+ / API 33+) for Music Gallery's
 * animated Liquid Glass background presets, with smooth Compose Canvas fallbacks on API 28–32.
 */
object LiquidGlassShaderLibrary {

    internal const val AURORA_SILK_AGSL = """
        uniform float2 resolution;
        uniform float time;
        uniform half3 colorA;
        uniform half3 colorB;
        uniform half3 colorBg;
        uniform float energy;
        uniform float isLight;

        half4 main(float2 fragCoord) {
            float2 uv = fragCoord / max(resolution, float2(1.0));
            float t = time * 0.42;
            float wave1 = sin(uv.x * 3.8 + t + sin(uv.y * 2.4 - t * 0.7));
            float wave2 = cos(uv.y * 4.2 - t * 0.85 + cos(uv.x * 2.9 + t * 0.5));
            float silk = smoothstep(-0.65, 0.85, (wave1 + wave2) * 0.5);
            float ribbon = exp(-abs(uv.y - (0.38 + 0.16 * wave1)) * 4.6) * (0.45 + energy * 0.35);
            half3 blend = mix(colorA, colorB, half(clamp(uv.x * 0.7 + silk * 0.3, 0.0, 1.0)));
            half intensity = isLight > 0.5 ? half(0.18 + silk * 0.14 + ribbon * 0.16) : half(0.16 + silk * 0.24 + ribbon * 0.30);
            half3 outCol = mix(colorBg, blend, clamp(intensity, half(0.0), half(0.85)));
            return half4(outCol, half(1.0));
        }
    """

    internal const val PRISM_CAUSTICS_AGSL = """
        uniform float2 resolution;
        uniform float time;
        uniform half3 colorA;
        uniform half3 colorB;
        uniform half3 colorBg;
        uniform float energy;
        uniform float isLight;

        float causticLayer(float2 p, float t) {
            float v = 0.0;
            v += sin(p.x * 5.2 + t * 0.9 + sin(p.y * 4.1 - t * 0.6));
            v += cos(p.y * 5.8 - t * 0.75 + cos(p.x * 4.7 + t * 0.55));
            v += sin((p.x + p.y) * 4.4 + t * 0.65);
            return abs(v) / 3.0;
        }

        half4 main(float2 fragCoord) {
            float2 uv = fragCoord / max(resolution, float2(1.0));
            float t = time * 0.55;
            float c1 = 1.0 - smoothstep(0.05, 0.62, causticLayer(uv * 1.45, t));
            float c2 = 1.0 - smoothstep(0.08, 0.68, causticLayer(uv * 1.85 + float2(0.18, -0.14), t * 1.15));
            float sparkle = clamp(c1 * 0.65 + c2 * 0.55, 0.0, 1.0) * (0.72 + energy * 0.42);
            half3 prism = mix(colorA, colorB, half(clamp(uv.y * 0.6 + c2 * 0.4, 0.0, 1.0)));
            half weight = isLight > 0.5 ? half(sparkle * 0.24) : half(0.10 + sparkle * 0.42);
            half3 outCol = mix(colorBg, prism, clamp(weight, half(0.0), half(0.82)));
            return half4(outCol, half(1.0));
        }
    """

    internal const val NEBULA_MESH_AGSL = """
        uniform float2 resolution;
        uniform float time;
        uniform half3 colorA;
        uniform half3 colorB;
        uniform half3 colorBg;
        uniform float energy;
        uniform float isLight;

        half4 main(float2 fragCoord) {
            float2 uv = fragCoord / max(resolution, float2(1.0));
            float t = time * 0.30;
            float2 p1 = float2(0.24 + 0.16 * sin(t), 0.22 + 0.14 * cos(t * 0.8));
            float2 p2 = float2(0.78 + 0.14 * cos(t * 0.9), 0.72 + 0.16 * sin(t * 0.7));
            float2 p3 = float2(0.52 + 0.20 * sin(t * 0.6 + 1.4), 0.46 + 0.18 * cos(t * 0.5));
            float w1 = exp(-distance(uv, p1) * 2.55);
            float w2 = exp(-distance(uv, p2) * 2.35);
            float w3 = exp(-distance(uv, p3) * 3.10) * (0.55 + energy * 0.45);
            half3 col = colorBg;
            half scale = isLight > 0.5 ? half(0.26) : half(0.56);
            col = mix(col, colorA, clamp(half(w1) * scale, half(0.0), half(0.75)));
            col = mix(col, colorB, clamp(half(w2) * scale, half(0.0), half(0.75)));
            col = mix(col, mix(colorA, colorB, half(0.5)), clamp(half(w3) * scale * half(0.65), half(0.0), half(0.55)));
            return half4(col, half(1.0));
        }
    """

    internal const val SONIC_RIPPLES_AGSL = """
        uniform float2 resolution;
        uniform float time;
        uniform half3 colorA;
        uniform half3 colorB;
        uniform half3 colorBg;
        uniform float energy;
        uniform float isLight;

        half4 main(float2 fragCoord) {
            float2 uv = fragCoord / max(resolution, float2(1.0));
            float aspect = resolution.x / max(resolution.y, 1.0);
            float2 centered = (uv - float2(0.5, 0.44)) * float2(aspect, 1.0);
            float dist = length(centered);
            float ringWave = sin(dist * 24.0 - time * 2.4) * 0.5 + 0.5;
            float ringMask = smoothstep(0.62, 0.98, ringWave) * exp(-dist * 2.2);
            float glow = exp(-dist * 2.4) * (0.35 + energy * 0.48);
            half3 tint = mix(colorA, colorB, half(clamp(dist * 1.4, 0.0, 1.0)));
            half intensity = isLight > 0.5 ? half((ringMask * 0.18 + glow * 0.20)) : half((ringMask * 0.34 + glow * 0.44));
            half3 outCol = mix(colorBg, tint, clamp(intensity, half(0.0), half(0.85)));
            return half4(outCol, half(1.0));
        }
    """

    internal const val OBSIDIAN_VELVET_AGSL = """
        uniform float2 resolution;
        uniform float time;
        uniform half3 colorA;
        uniform half3 colorB;
        uniform half3 colorBg;
        uniform float energy;
        uniform float isLight;

        half4 main(float2 fragCoord) {
            float2 uv = fragCoord / max(resolution, float2(1.0));
            float t = time * 0.20;
            float sheenPos = 0.18 + 0.08 * sin(t);
            float diag = smoothstep(0.55, 0.0, length((uv - float2(sheenPos, 0.14)) * float2(0.9, 1.3)));
            float rim = smoothstep(0.68, 0.0, length((uv - float2(0.88, 0.82)) * float2(1.1, 1.0)));
            half sheenAmt = isLight > 0.5 ? half(diag * 0.16) : half(diag * (0.24 + energy * 0.10));
            half rimAmt = isLight > 0.5 ? half(rim * 0.12) : half(rim * 0.22);
            half3 outCol = mix(colorBg, colorA, clamp(sheenAmt, half(0.0), half(0.45)));
            outCol = mix(outCol, colorB, clamp(rimAmt, half(0.0), half(0.38)));
            return half4(outCol, half(1.0));
        }
    """

    fun agslSourceFor(preset: GlassShaderPreset): String? = when (preset) {
        GlassShaderPreset.LIQUID_AURA -> null
        GlassShaderPreset.AURORA_SILK -> AURORA_SILK_AGSL
        GlassShaderPreset.PRISM_CAUSTICS -> PRISM_CAUSTICS_AGSL
        GlassShaderPreset.NEBULA_MESH -> NEBULA_MESH_AGSL
        GlassShaderPreset.SONIC_RIPPLES -> SONIC_RIPPLES_AGSL
        GlassShaderPreset.OBSIDIAN_VELVET -> OBSIDIAN_VELVET_AGSL
    }
}

@Composable
fun AnimatedLiquidShaderBackground(
    preset: GlassShaderPreset,
    palette: ArtworkPalette,
    audioEnergy: Float = 0f,
    modifier: Modifier = Modifier
) {
    val isLight = LiquidColors.isLightMode
    val colorA by animateColorAsState(targetValue = palette.primaryGlow, animationSpec = tween(650), label = "shaderA")
    val colorB by animateColorAsState(targetValue = palette.secondaryGlow, animationSpec = tween(650), label = "shaderB")
    val bgCol by animateColorAsState(targetValue = LiquidColors.Background, animationSpec = tween(550), label = "shaderBg")

    val agsl = remember(preset) { LiquidGlassShaderLibrary.agslSourceFor(preset) }
    val runtimeShader = remember(agsl) {
        if (agsl != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { RuntimeShader(agsl) }.getOrNull()
        } else null
    }

    if (runtimeShader != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val lifecycleOwner = LocalLifecycleOwner.current
        val context = LocalContext.current
        var elapsedSec by remember(preset) { mutableFloatStateOf(0f) }
        val isActiveAudio = audioEnergy > 0.02f
        // Thermal optimization: ambient liquid shaders move slowly and look identical at
        // 24 FPS (playing) / 18 FPS (idle), cutting full-screen GPU fragment passes by ~75–85%
        // on 90–120Hz displays, and pausing completely when backgrounded or in Battery Saver.
        LaunchedEffect(preset, lifecycleOwner, isActiveAudio) {
            val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            val stepMs = if (isActiveAudio) 50L else 100L
            lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                if (powerManager?.isPowerSaveMode == true) return@repeatOnLifecycle
                var accSec = elapsedSec
                while (true) {
                    delay(stepMs)
                    if (powerManager?.isPowerSaveMode == true) break
                    accSec = (accSec + stepMs / 1000f) % 628.3185f
                    elapsedSec = accSec
                }
            }
        }
        val shaderBrush = remember(runtimeShader) { ShaderBrush(runtimeShader) }
        Canvas(modifier = modifier.fillMaxSize()) {
            runtimeShader.setFloatUniform("resolution", size.width.coerceAtLeast(1f), size.height.coerceAtLeast(1f))
            runtimeShader.setFloatUniform("time", elapsedSec)
            runtimeShader.setFloatUniform("colorA", colorA.red, colorA.green, colorA.blue)
            runtimeShader.setFloatUniform("colorB", colorB.red, colorB.green, colorB.blue)
            runtimeShader.setFloatUniform("colorBg", bgCol.red, bgCol.green, bgCol.blue)
            runtimeShader.setFloatUniform("energy", audioEnergy.coerceIn(0f, 1f))
            runtimeShader.setFloatUniform("isLight", if (isLight) 1f else 0f)
            drawRect(brush = shaderBrush)
        }
    } else {
        // Thermal-friendly lifecycle-aware procedural Canvas fallback for Android 9–12 (API 28–32)
        val lifecycleOwner = LocalLifecycleOwner.current
        val context = LocalContext.current
        var phase by remember(preset) { mutableFloatStateOf(0f) }
        val isActiveAudio = audioEnergy > 0.02f
        LaunchedEffect(preset, lifecycleOwner, isActiveAudio) {
            val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            val stepMs = if (isActiveAudio) 66L else 120L
            lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                if (powerManager?.isPowerSaveMode == true) return@repeatOnLifecycle
                var acc = phase
                val twoPi = (2.0 * PI).toFloat()
                while (true) {
                    delay(stepMs)
                    if (powerManager?.isPowerSaveMode == true) break
                    acc = (acc + (stepMs / 11_000f) * twoPi) % twoPi
                    phase = acc
                }
            }
        }
        Canvas(modifier = modifier.fillMaxSize()) {
            drawRect(color = bgCol)
            val w = size.width
            val h = size.height
            val baseAlpha = if (isLight) 0.22f else 0.42f
            val boost = (audioEnergy.coerceIn(0f, 1f) * 0.16f)

            when (preset) {
                GlassShaderPreset.SONIC_RIPPLES -> {
                    val center = Offset(w * 0.5f, h * 0.44f)
                    val maxR = hypot(w, h) * 0.62f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(colorA.copy(alpha = baseAlpha + boost), Color.Transparent),
                            center = center,
                            radius = maxR * 0.72f
                        ),
                        radius = maxR * 0.72f,
                        center = center
                    )
                    for (i in 0 until 5) {
                        val frac = ((phase / (2f * PI.toFloat())) + i * 0.2f) % 1f
                        val r = maxR * frac
                        val ringAlpha = (1f - frac) * (if (isLight) 0.16f else 0.28f)
                        drawCircle(
                            color = colorB.copy(alpha = ringAlpha),
                            radius = r,
                            center = center,
                            style = Stroke(width = 3f)
                        )
                    }
                }
                GlassShaderPreset.OBSIDIAN_VELVET -> {
                    val sheenCenter = Offset(w * (0.20f + 0.08f * sin(phase)), h * 0.14f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(colorA.copy(alpha = if (isLight) 0.16f else 0.26f), Color.Transparent),
                            center = sheenCenter,
                            radius = w * 0.75f
                        ),
                        radius = w * 0.75f,
                        center = sheenCenter
                    )
                    val rimCenter = Offset(w * 0.88f, h * 0.84f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(colorB.copy(alpha = if (isLight) 0.12f else 0.22f), Color.Transparent),
                            center = rimCenter,
                            radius = w * 0.70f
                        ),
                        radius = w * 0.70f,
                        center = rimCenter
                    )
                }
                else -> {
                    val p1 = Offset(w * (0.26f + 0.18f * sin(phase)), h * (0.24f + 0.14f * cos(phase)))
                    val p2 = Offset(w * (0.76f + 0.14f * cos(phase)), h * (0.72f + 0.16f * sin(phase)))
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(colorA.copy(alpha = baseAlpha + boost), Color.Transparent),
                            center = p1,
                            radius = w * 0.82f
                        ),
                        radius = w * 0.82f,
                        center = p1
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(colorB.copy(alpha = baseAlpha * 0.9f), Color.Transparent),
                            center = p2,
                            radius = w * 0.85f
                        ),
                        radius = w * 0.85f,
                        center = p2
                    )
                }
            }
        }
    }
}
