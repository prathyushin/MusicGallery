package com.prathyushin.musicgallery.ui.components

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.prathyushin.musicgallery.data.GlassShaderPreset
import com.prathyushin.musicgallery.ui.LiquidColors
import kotlin.math.hypot

/**
 * Optical Liquid Glass AGSL shader (Android 13+ / API 33+):
 * Adds convex-squircle edge refraction, subtle chromatic rim dispersion (0.018),
 * and +14% luma-preserving vibrancy saturation boost with an outer edge guard.
 */
private const val LIQUID_GLASS_AGSL = """
    uniform shader composable;
    uniform float2 size;
    half4 main(float2 fragCoord) {
        if (size.x <= 1.0 || size.y <= 1.0) {
            return composable.eval(fragCoord);
        }
        float2 uv = fragCoord / size;
        float2 centered = uv * 2.0 - 1.0;
        float dist = length(centered);
        float edgeZone = smoothstep(0.68, 0.98, dist);
        float edgeGuard = 1.0 - smoothstep(0.95, 1.0, dist);
        float refractAmt = edgeZone * edgeGuard * 3.2;
        float2 dir = dist > 0.001 ? normalize(centered) : float2(0.0);
        float2 samplePos = clamp(fragCoord - dir * refractAmt, float2(0.5), size - float2(0.5));
        float2 disp = dir * (edgeZone * edgeGuard * 0.9);
        half r = composable.eval(clamp(samplePos + disp, float2(0.5), size - float2(0.5))).r;
        half g = composable.eval(samplePos).g;
        half b = composable.eval(clamp(samplePos - disp, float2(0.5), size - float2(0.5))).b;
        half a = composable.eval(samplePos).a;
        half luma = dot(half3(r, g, b), half3(0.299, 0.587, 0.114));
        half3 boosted = clamp(mix(half3(luma), half3(r, g, b), 1.14), 0.0, 1.0);
        half rimGlow = half(edgeZone * edgeGuard * 0.07);
        return half4(clamp(boosted + rimGlow, 0.0, 1.0), a);
    }
"""

/**
 * Press-to-grow physical elasticity modifier (1.0x -> 1.06x) matching tactile Liquid Glass controls.
 */
fun Modifier.liquidGlassPressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 1.06f
): Modifier = composed {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "liquidGlassPressScale"
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

val LocalGlassIntensity = compositionLocalOf { 0.72f }

fun concentricInnerRadius(outerRadius: Dp, padding: Dp): Dp = (outerRadius - padding).coerceAtLeast(4.dp)

@Composable
fun LiquidGlassContainer(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    tint: Color = LiquidColors.GlassDarkFill,
    borderWidth: Dp = 1.dp,
    opticalRefraction: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    val isLight = LiquidColors.isLightMode
    val glassIntensity = LocalGlassIntensity.current.coerceIn(0.25f, 1.0f)
    val effectiveTint = tint.copy(alpha = (tint.alpha * (1.22f - 0.36f * glassIntensity)).coerceIn(0.25f, 0.96f))
    val specularBorder = Brush.linearGradient(
        colors = if (isLight) {
            listOf(
                Color(0xF2FFFFFF),
                Color(0x220F172A),
                Color(0xCCFFFFFF)
            )
        } else {
            listOf(
                Color.White.copy(alpha = 0.40f),
                Color.White.copy(alpha = 0.08f),
                Color.White.copy(alpha = 0.24f)
            )
        }
    )
    val innerSheen = Brush.verticalGradient(
        colors = if (isLight) {
            listOf(
                Color(0x66FFFFFF),
                Color(0x14FFFFFF),
                Color.Transparent
            )
        } else {
            listOf(
                Color(0x1ACBE9FD),
                Color(0x06B8D0DE),
                Color.Transparent
            )
        }
    )

    // Pure Compose specular glass rendering (avoids Android 13+/14+ GPU RenderEffect
    // hardware-layer vertical bleed artifacts across LazyColumns and bottom bars).
    val refractionSheen = if (opticalRefraction) {
        Brush.verticalGradient(
            colors = if (isLight) {
                listOf(Color(0x55FFFFFF), Color(0x18FFFFFF), Color(0x28FFFFFF))
            } else {
                listOf(Color(0x22FFFFFF), Color(0x06FFFFFF), Color(0x14CBE9FD))
            }
        )
    } else {
        innerSheen
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(effectiveTint)
            .background(refractionSheen)
            .border(borderWidth, specularBorder, shape),
        content = content
    )
}

/**
 * Smooth atmospheric gradient backdrop adapting cleanly between
 * Dark Mode (Black Pearl + Slate Blue) and White Mode (Pearl Ice + airy pastel sky/lavender wash).
 */
@Composable
fun LiquidAuraBackground(
    palette: ArtworkPalette,
    preset: GlassShaderPreset = GlassShaderPreset.LIQUID_AURA,
    audioEnergy: Float = 0f,
    modifier: Modifier = Modifier
) {
    if (preset != GlassShaderPreset.LIQUID_AURA) {
        AnimatedLiquidShaderBackground(
            preset = preset,
            palette = palette,
            audioEnergy = audioEnergy,
            modifier = modifier
        )
        return
    }
    val isLight = LiquidColors.isLightMode
    val primaryColor by animateColorAsState(
        targetValue = palette.primaryGlow,
        animationSpec = tween(700),
        label = "primaryGlow"
    )
    val secondaryColor by animateColorAsState(
        targetValue = palette.secondaryGlow,
        animationSpec = tween(700),
        label = "secondaryGlow"
    )
    val baseBg by animateColorAsState(
        targetValue = LiquidColors.Background,
        animationSpec = tween(550),
        label = "baseBg"
    )
    val midBg by animateColorAsState(
        targetValue = if (isLight) Color(0xFFEDF3FA) else Color(0xFF081824),
        animationSpec = tween(550),
        label = "midBg"
    )

    val transition = rememberInfiniteTransition(label = "liquidAura")
    val drift by transition.animateFloat(
        initialValue = -0.035f,
        targetValue = 0.035f,
        animationSpec = infiniteRepeatable(
            tween(12000, easing = FastOutSlowInEasing),
            RepeatMode.Reverse
        ),
        label = "auraDrift"
    )
    val pulse by transition.animateFloat(
        initialValue = 0.95f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(
            tween(9500, easing = LinearEasing),
            RepeatMode.Reverse
        ),
        label = "auraPulse"
    )

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(baseBg, midBg, baseBg)
                )
            )
    ) {
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return@Canvas

        val primaryAlpha = if (isLight) 0.13f else 0.22f
        val secondaryAlpha = if (isLight) 0.10f else 0.16f

        val topCenter = Offset(w * (0.14f + drift), h * 0.08f)
        val topRadius = (maxOf(w, h) * 0.64f * pulse).coerceAtLeast(1f)
        drawCircle(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.0f to primaryColor.copy(alpha = primaryAlpha),
                    0.45f to primaryColor.copy(alpha = primaryAlpha * 0.35f),
                    1.0f to Color.Transparent
                ),
                center = topCenter,
                radius = topRadius
            ),
            radius = topRadius,
            center = topCenter
        )

        val midCenter = Offset(w * (0.08f - drift), h * 0.56f)
        val midRadius = (maxOf(w, h) * 0.48f).coerceAtLeast(1f)
        val midTint = if (isLight) Color(0xFF818CF8) else LiquidColors.SlateSteel
        drawCircle(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.0f to midTint.copy(alpha = if (isLight) 0.09f else 0.22f),
                    0.55f to midTint.copy(alpha = if (isLight) 0.03f else 0.06f),
                    1.0f to Color.Transparent
                ),
                center = midCenter,
                radius = midRadius
            ),
            radius = midRadius,
            center = midCenter
        )

        val bottomCenter = Offset(w * (0.88f - drift), h * 0.88f)
        val bottomRadius = (maxOf(w, h) * 0.54f).coerceAtLeast(1f)
        drawCircle(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.0f to secondaryColor.copy(alpha = secondaryAlpha),
                    0.50f to secondaryColor.copy(alpha = secondaryAlpha * 0.32f),
                    1.0f to Color.Transparent
                ),
                center = bottomCenter,
                radius = bottomRadius
            ),
            radius = bottomRadius,
            center = bottomCenter
        )
    }
}

/**
 * Smooth full-screen circular spreading wave when switching between White Mode and Dark Mode.
 * Expands gracefully from the top-right toggle origin across the entire viewport.
 */
@Composable
fun ThemeSpreadTransitionOverlay(
    isLightMode: Boolean,
    transitionNonce: Int,
    modifier: Modifier = Modifier
) {
    if (transitionNonce <= 0) return

    val progress = remember { Animatable(1f) }
    LaunchedEffect(transitionNonce) {
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 560, easing = FastOutSlowInEasing)
        )
    }

    val p = progress.value
    if (p >= 0.999f) return

    val waveColor = if (isLightMode) Color(0xFFF4F7FB) else Color(0xFF04141E)
    val rimColor = if (isLightMode) Color(0xFF3781FC) else Color(0xFF64DBE8)

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return@Canvas

        val origin = Offset(w * 0.82f, h * 0.07f)
        val maxRadius = hypot(w.toDouble(), h.toDouble()).toFloat() * 1.15f
        val currentRadius = (maxRadius * p).coerceAtLeast(1f)
        val fadeOut = (1f - ((p - 0.55f).coerceAtLeast(0f) / 0.45f)).coerceIn(0f, 1f)

        drawCircle(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.0f to waveColor.copy(alpha = 0.0f),
                    0.68f to waveColor.copy(alpha = 0.52f * fadeOut),
                    0.92f to rimColor.copy(alpha = 0.28f * fadeOut),
                    1.0f to Color.Transparent
                ),
                center = origin,
                radius = currentRadius
            ),
            radius = currentRadius,
            center = origin
        )
    }
}

/**
 * Calm, high-legibility solid elevated surface for inner reading, form, and settings pages.
 * Reserves refractive [LiquidGlassContainer] strictly for floating chrome and hero surfaces.
 */
@Composable
fun CalmSurfaceCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    content: @Composable BoxScope.() -> Unit
) {
    val isLight = LiquidColors.isLightMode
    val surfaceFill = if (isLight) LiquidColors.SurfaceElevated else Color(0xFF15181F)
    val hairlineBorder = if (isLight) {
        LiquidColors.GlassBorder.copy(alpha = 0.65f)
    } else {
        Color.White.copy(alpha = 0.07f)
    }
    Box(
        modifier = modifier
            .clip(shape)
            .background(surfaceFill)
            .border(0.75.dp, hairlineBorder, shape),
        content = content
    )
}
