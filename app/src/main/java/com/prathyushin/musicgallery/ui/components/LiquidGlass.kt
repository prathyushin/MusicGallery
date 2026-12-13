package com.prathyushin.musicgallery.ui.components

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.animation.animateColorAsState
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
import com.prathyushin.musicgallery.ui.LiquidColors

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

@Composable
fun LiquidGlassContainer(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    tint: Color = LiquidColors.GlassDarkFill,
    borderWidth: Dp = 1.dp,
    opticalRefraction: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    val specularBorder = Brush.verticalGradient(
        colors = listOf(
            LiquidColors.GlassHighlightTop,
            Color(0x12FFFFFF),
            LiquidColors.GlassHighlightBottom
        )
    )
    val innerSheen = Brush.verticalGradient(
        colors = listOf(
            Color(0x10FFFFFF),
            Color(0x04FFFFFF),
            Color.Transparent
        )
    )

    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    val runtimeShader = remember(opticalRefraction) {
        if (opticalRefraction && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { RuntimeShader(LIQUID_GLASS_AGSL) }.getOrNull()
        } else null
    }

    val opticalModifier = if (
        opticalRefraction &&
        runtimeShader != null &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        boxSize.width > 0 &&
        boxSize.height > 0
    ) {
        Modifier.graphicsLayer {
            renderEffect = runCatching {
                runtimeShader.setFloatUniform("size", boxSize.width.toFloat(), boxSize.height.toFloat())
                RenderEffect.createRuntimeShaderEffect(runtimeShader, "composable")
                    .asComposeRenderEffect()
            }.getOrNull()
        }
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .onSizeChanged { boxSize = it }
            .then(opticalModifier)
            .clip(shape)
            .background(tint)
            .background(innerSheen)
            .border(borderWidth, specularBorder, shape),
        content = content
    )
}

/**
 * Clean, artifact-free ambient gradient backdrop using full-bleed radial Canvas brushes.
 * Eliminates the rectangular Modifier.blur() clipping box while keeping foreground text razor-sharp.
 */
@Composable
fun LiquidAuraBackground(
    palette: ArtworkPalette,
    modifier: Modifier = Modifier
) {
    val primaryColor by animateColorAsState(
        targetValue = palette.primaryGlow,
        animationSpec = tween(900),
        label = "primaryGlow"
    )
    val secondaryColor by animateColorAsState(
        targetValue = palette.secondaryGlow,
        animationSpec = tween(900),
        label = "secondaryGlow"
    )
    val transition = rememberInfiniteTransition(label = "liquidAura")
    val drift by transition.animateFloat(
        initialValue = -0.04f,
        targetValue = 0.04f,
        animationSpec = infiniteRepeatable(
            tween(11000, easing = FastOutSlowInEasing),
            RepeatMode.Reverse
        ),
        label = "auraDrift"
    )
    val pulse by transition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            tween(9000, easing = LinearEasing),
            RepeatMode.Reverse
        ),
        label = "auraPulse"
    )

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(LiquidColors.Background)
    ) {
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return@Canvas

        // Subtle top-left ambient wash (smoothly feathered to transparent, zero hard edges)
        val topCenter = Offset(w * (0.18f + drift), h * 0.06f)
        val topRadius = (maxOf(w, h) * 0.62f * pulse).coerceAtLeast(1f)
        drawCircle(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.0f to primaryColor.copy(alpha = 0.16f),
                    0.45f to primaryColor.copy(alpha = 0.06f),
                    1.0f to Color.Transparent
                ),
                center = topCenter,
                radius = topRadius
            ),
            radius = topRadius,
            center = topCenter
        )

        // Subtle bottom-right ambient wash
        val bottomCenter = Offset(w * (0.86f - drift), h * 0.88f)
        val bottomRadius = (maxOf(w, h) * 0.56f).coerceAtLeast(1f)
        drawCircle(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.0f to secondaryColor.copy(alpha = 0.12f),
                    0.50f to secondaryColor.copy(alpha = 0.04f),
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
