package com.prathyushin.musicgallery.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prathyushin.musicgallery.ui.LiquidColors
import com.prathyushin.musicgallery.ui.motion.MotionCraft
import com.prathyushin.musicgallery.ui.motion.rememberReducedMotion
import kotlin.math.PI
import kotlin.math.sin

/**
 * Pure, unit-testable kinematics for the Profile Avatar -> Liquid Glass Island metaball melt.
 */
object MetaballMeltMath {

    /** Maps raw scroll offset (px) to normalized collapse progress in [0f, 1f]. */
    fun collapseProgress(scrollPx: Float, maxCollapsePx: Float): Float {
        if (maxCollapsePx <= 0f) return 0f
        return (scrollPx / maxCollapsePx).coerceIn(0f, 1f)
    }

    /**
     * Smooth-minimum radius `k` (in px) controlling the liquid "gooey" neck thickness.
     * Peaks mid-transition when the avatar kisses the Liquid Glass pill, then tapers cleanly
     * to a crisp edge at both fully-expanded (0f) and fully-melted (1f).
     */
    fun bridgeSmoothnessPx(progress: Float, maxK: Float): Float {
        val p = progress.coerceIn(0f, 1f)
        // Bell curve peaking near p = 0.52 where the blobs overlap
        val bell = sin(p * PI).toFloat().coerceAtLeast(0f)
        return maxK * (0.14f + 0.86f * bell)
    }

    /** Effective avatar radius shrinks organically as it flows into the top pill. */
    fun avatarRadiusPx(progress: Float, expandedRadiusPx: Float, collapsedRadiusPx: Float): Float {
        val p = progress.coerceIn(0f, 1f)
        val eased = p * p * (3f - 2f * p) // smoothstep
        return expandedRadiusPx + (collapsedRadiusPx - expandedRadiusPx) * eased
    }

    /** Vertical center of the avatar moving from below the pill into the pill's center. */
    fun avatarCenterYPx(progress: Float, startYPx: Float, targetYPx: Float): Float {
        val p = progress.coerceIn(0f, 1f)
        val eased = 1f - (1f - p) * (1f - p) // ease-out quad for magnetic pull into the island
        return startYPx + (targetYPx - startYPx) * eased
    }

    /** Snap decision when the user releases a scroll gesture inside the melt zone. */
    fun snapTarget(progress: Float, velocityPxPerSec: Float = 0f): Float {
        val p = progress.coerceIn(0f, 1f)
        return when {
            velocityPxPerSec > 450f -> 1f
            velocityPxPerSec < -450f -> 0f
            p >= 0.45f -> 1f
            else -> 0f
        }
    }
}

/**
 * AGSL fragment shader (Android 13+ / API 33+) computing an analytical polynomial smooth-minimum
 * metaball merge between a static translucent Liquid Glass island pill (accent-tinted) and a
 * scroll-driven circular profile avatar (sampled via BitmapShader with progressive melt blur).
 */
internal object LiquidMetaballShaderSource {

    const val METABALL_MELT_AGSL = """
        uniform float2 resolution;
        uniform float2 islandCenter;
        uniform float2 islandHalfSize;
        uniform float islandCornerRadius;
        uniform float2 avatarCenter;
        uniform float avatarRadius;
        uniform float meltSmoothK;
        uniform float meltProgress;
        uniform float hasPhoto;
        uniform float avatarTexSize;
        uniform half3 accentColor;
        uniform half3 glassBase;
        uniform float isLight;
        uniform shader avatarShader;

        float sdRoundedBox(float2 p, float2 b, float r) {
            float2 q = abs(p) - b + float2(r);
            return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
        }

        float sdCircle(float2 p, float r) {
            return length(p) - r;
        }

        // Returns (mergedSignedDistance, blendWeight where 0 = island, 1 = avatar)
        float2 sminWithBlend(float dIsland, float dAvatar, float k) {
            float safeK = max(k, 0.001);
            float h = clamp(0.5 + 0.5 * (dIsland - dAvatar) / safeK, 0.0, 1.0);
            float d = mix(dIsland, dAvatar, h) - safeK * h * (1.0 - h);
            return float2(d, h);
        }

        half3 sampleAvatar(float2 fragCoord, float blurPx) {
            float diam = max(avatarRadius * 2.0, 1.0);
            float2 uv = (fragCoord - avatarCenter) / diam + float2(0.5, 0.5);
            float2 texCoord = clamp(uv, float2(0.01), float2(0.99)) * avatarTexSize;
            if (blurPx < 0.35) {
                return avatarShader.eval(texCoord).rgb;
            }
            float stepPx = blurPx * (avatarTexSize / diam);
            half3 c = avatarShader.eval(texCoord).rgb * half(0.36);
            c += avatarShader.eval(clamp(texCoord + float2(stepPx, 0.0), float2(1.0), float2(avatarTexSize - 1.0))).rgb * half(0.16);
            c += avatarShader.eval(clamp(texCoord - float2(stepPx, 0.0), float2(1.0), float2(avatarTexSize - 1.0))).rgb * half(0.16);
            c += avatarShader.eval(clamp(texCoord + float2(0.0, stepPx), float2(1.0), float2(avatarTexSize - 1.0))).rgb * half(0.16);
            c += avatarShader.eval(clamp(texCoord - float2(0.0, stepPx), float2(1.0), float2(avatarTexSize - 1.0))).rgb * half(0.16);
            return c;
        }

        half4 main(float2 fragCoord) {
            float dIsland = sdRoundedBox(fragCoord - islandCenter, islandHalfSize, islandCornerRadius);
            float dAvatar = sdCircle(fragCoord - avatarCenter, max(avatarRadius, 1.0));
            float2 merged = sminWithBlend(dIsland, dAvatar, meltSmoothK);
            float d = merged.x;
            float avatarWeight = merged.y;

            // Pixel-crisp anti-aliased silhouette
            float silhouette = smoothstep(1.35, -1.15, d);
            if (silhouette <= 0.002) {
                return half4(0.0);
            }

            // Translucent Liquid Glass pill surface tinted with artwork accent
            float2 relIsland = (fragCoord - islandCenter) / max(islandHalfSize, float2(1.0));
            float topSheen = smoothstep(0.65, -0.95, relIsland.y);
            half accentMix = isLight > 0.5 ? half(0.20 + 0.12 * topSheen) : half(0.24 + 0.16 * topSheen);
            half3 liquidGlass = mix(glassBase, accentColor, accentMix);
            liquidGlass += half3(1.0) * half((isLight > 0.5 ? 0.14 : 0.09) * topSheen);
            float glassAlpha = isLight > 0.5 ? 0.78 : 0.72;

            // Avatar interior (photo or accent-tinted glass orb)
            half3 avatarRgb;
            float avatarAlpha;
            if (hasPhoto > 0.5) {
                float blurPx = meltProgress * meltProgress * 4.5;
                avatarRgb = sampleAvatar(fragCoord, blurPx);
                // Softly tint and dissolve the photo into the Liquid Glass pill near full merge
                float dissolve = smoothstep(0.58, 0.98, meltProgress);
                avatarRgb = mix(avatarRgb, liquidGlass, half(dissolve * 0.85));
                avatarAlpha = mix(0.98, glassAlpha, dissolve);
            } else {
                float radial = clamp(length(fragCoord - avatarCenter) / max(avatarRadius, 1.0), 0.0, 1.0);
                half3 orbCore = mix(accentColor, glassBase, half(0.45 + 0.35 * radial));
                avatarRgb = mix(orbCore, liquidGlass, half(smoothstep(0.55, 0.95, meltProgress)));
                avatarAlpha = mix(0.86, glassAlpha, smoothstep(0.55, 0.95, meltProgress));
            }

            // Blend seamlessly across the metaball neck
            float photoMask = smoothstep(0.18, 0.78, avatarWeight) * (1.0 - smoothstep(0.75, 0.98, meltProgress));
            half3 surfaceCol = mix(liquidGlass, avatarRgb, half(photoMask));
            float surfaceAlpha = mix(glassAlpha, avatarAlpha, photoMask);

            // Specular Liquid Glass rim highlight along the merged silhouette edge
            float rimBand = smoothstep(2.4, 0.25, abs(d));
            float topBias = clamp(0.65 - (fragCoord.y - islandCenter.y) / max(resolution.y * 0.55, 1.0), 0.18, 1.0);
            half rimStrength = half(rimBand * topBias * (isLight > 0.5 ? 0.55 : 0.42));
            half3 rimTint = mix(half3(1.0), accentColor, half(0.32));
            surfaceCol = mix(surfaceCol, rimTint, rimStrength);
            surfaceAlpha = max(surfaceAlpha, rimBand * 0.65);

            float outAlpha = clamp(silhouette * surfaceAlpha, 0.0, 1.0);
            return half4(surfaceCol * half(outAlpha), half(outAlpha));
        }
    """
}

/**
 * Scroll-driven Liquid Glass Metaball Header for the Profile screen:
 * - On Android 13+ (API 33+): GPU-accelerated AGSL RuntimeShader metaball merge into an
 *   accent-tinted translucent Liquid Glass top pill.
 * - On API 28–32 or when Reduced Motion is enabled: smooth Compose Canvas + graphicsLayer
 *   fallback into the exact same translucent Liquid Glass pill.
 */
@Composable
fun LiquidMetaballProfileHeader(
    progress: Float,
    avatarBitmap: Bitmap?,
    displayName: String,
    accentColor: Color,
    topInsetPadding: Dp,
    onAvatarClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val clampedProgress = progress.coerceIn(0f, 1f)
    val reducedMotion = rememberReducedMotion()
    val isLight = LiquidColors.isLightMode
    val density = LocalDensity.current

    val pillWidthDp = 156.dp
    val pillHeightDp = 34.dp
    val expandedAvatarDiameterDp = 108.dp
    val collapsedAvatarDiameterDp = 24.dp
    val headerHeightDp = topInsetPadding + 168.dp

    val pillCenterYD = topInsetPadding + 20.dp
    val avatarStartYD = topInsetPadding + 104.dp

    // Smoothly fade the compact pill label in once the avatar finishes melting into the pill
    val collapsedPillLabelAlpha by animateFloatAsState(
        targetValue = if (clampedProgress > 0.72f) 1f else 0f,
        animationSpec = MotionCraft.Springs.smooth(),
        label = "metaballPillLabelAlpha"
    )

    val dummyBitmap = remember {
        Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888).apply {
            eraseColor(android.graphics.Color.TRANSPARENT)
        }
    }

    val useAgsl = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !reducedMotion

    val runtimeShader = remember(useAgsl) {
        if (useAgsl && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { RuntimeShader(LiquidMetaballShaderSource.METABALL_MELT_AGSL) }.getOrNull()
        } else {
            null
        }
    }

    val bitmapShader = remember(avatarBitmap, dummyBitmap) {
        val bmp = avatarBitmap ?: dummyBitmap
        BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
    }

    val glassBaseColor = if (isLight) Color(0xFFEAF0F7) else Color(0xFF121824)
    val initialText = displayName.trim().firstOrNull()?.uppercaseChar()?.toString().orEmpty()

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(headerHeightDp)
    ) {
        if (runtimeShader != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width.coerceAtLeast(1f)
                val h = size.height.coerceAtLeast(1f)

                val islandW = with(density) { pillWidthDp.toPx() }
                val islandH = with(density) { pillHeightDp.toPx() }
                val islandCenterY = with(density) { pillCenterYD.toPx() }
                val avatarStartY = with(density) { avatarStartYD.toPx() }
                val expandedR = with(density) { (expandedAvatarDiameterDp / 2f).toPx() }
                val collapsedR = with(density) { (collapsedAvatarDiameterDp / 2f).toPx() }
                val maxK = with(density) { 38.dp.toPx() }

                val currentAvatarY = MetaballMeltMath.avatarCenterYPx(clampedProgress, avatarStartY, islandCenterY)
                val currentAvatarR = MetaballMeltMath.avatarRadiusPx(clampedProgress, expandedR, collapsedR)
                val smoothK = MetaballMeltMath.bridgeSmoothnessPx(clampedProgress, maxK)

                runtimeShader.setFloatUniform("resolution", w, h)
                runtimeShader.setFloatUniform("islandCenter", w * 0.5f, islandCenterY)
                runtimeShader.setFloatUniform("islandHalfSize", islandW * 0.5f, islandH * 0.5f)
                runtimeShader.setFloatUniform("islandCornerRadius", islandH * 0.5f)
                runtimeShader.setFloatUniform("avatarCenter", w * 0.5f, currentAvatarY)
                runtimeShader.setFloatUniform("avatarRadius", currentAvatarR)
                runtimeShader.setFloatUniform("meltSmoothK", smoothK)
                runtimeShader.setFloatUniform("meltProgress", clampedProgress)
                runtimeShader.setFloatUniform("hasPhoto", if (avatarBitmap != null) 1f else 0f)
                runtimeShader.setFloatUniform(
                    "avatarTexSize",
                    (avatarBitmap?.width ?: dummyBitmap.width).toFloat().coerceAtLeast(1f)
                )
                runtimeShader.setFloatUniform("accentColor", accentColor.red, accentColor.green, accentColor.blue)
                runtimeShader.setFloatUniform("glassBase", glassBaseColor.red, glassBaseColor.green, glassBaseColor.blue)
                runtimeShader.setFloatUniform("isLight", if (isLight) 1f else 0f)
                runtimeShader.setInputShader("avatarShader", bitmapShader)

                drawRect(brush = ShaderBrush(runtimeShader), size = size)
            }
        } else {
            // API 28-32 / Reduced-Motion smooth Liquid Glass fallback
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val islandW = with(density) { pillWidthDp.toPx() }
                val islandH = with(density) { pillHeightDp.toPx() }
                val islandCenterY = with(density) { pillCenterYD.toPx() }
                val topLeft = Offset((w - islandW) * 0.5f, islandCenterY - islandH * 0.5f)

                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            accentColor.copy(alpha = if (isLight) 0.30f else 0.34f),
                            glassBaseColor.copy(alpha = if (isLight) 0.80f else 0.74f)
                        ),
                        startY = topLeft.y,
                        endY = topLeft.y + islandH
                    ),
                    topLeft = topLeft,
                    size = Size(islandW, islandH),
                    cornerRadius = CornerRadius(islandH * 0.5f, islandH * 0.5f)
                )
                drawRoundRect(
                    color = Color.White.copy(alpha = if (isLight) 0.55f else 0.28f),
                    topLeft = topLeft,
                    size = Size(islandW, islandH),
                    cornerRadius = CornerRadius(islandH * 0.5f, islandH * 0.5f),
                    style = Stroke(width = 1.dp.toPx())
                )
            }

            // Fallback circular avatar morphing smoothly into the pill
            val avatarOffsetY = with(density) {
                val startPx = avatarStartYD.toPx()
                val targetPx = pillCenterYD.toPx()
                MetaballMeltMath.avatarCenterYPx(clampedProgress, startPx, targetPx) -
                    (expandedAvatarDiameterDp.toPx() * 0.5f)
            }
            val scale = 1f - 0.72f * clampedProgress
            val avatarAlpha = (1f - clampedProgress * 1.15f).coerceIn(0f, 1f)

            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .graphicsLayer {
                        translationY = avatarOffsetY
                        scaleX = scale
                        scaleY = scale
                        alpha = avatarAlpha
                    }
                    .size(expandedAvatarDiameterDp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.28f))
                    .border(1.2.dp, Color.White.copy(alpha = 0.35f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (avatarBitmap != null) {
                    Image(
                        bitmap = avatarBitmap.asImageBitmap(),
                        contentDescription = "Profile photo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        // Crisp monogram / person glyph when no custom photo is set (fades out cleanly as it melts)
        if (avatarBitmap == null) {
            val glyphAlpha = (1f - clampedProgress * 2.0f).coerceIn(0f, 1f)
            val glyphScale = (1f - clampedProgress * 0.45f).coerceIn(0.4f, 1f)
            val glyphTopPx = with(density) {
                val startPx = avatarStartYD.toPx()
                val targetPx = pillCenterYD.toPx()
                MetaballMeltMath.avatarCenterYPx(clampedProgress, startPx, targetPx) - 24.dp.toPx()
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .graphicsLayer {
                        translationY = glyphTopPx
                        scaleX = glyphScale
                        scaleY = glyphScale
                        alpha = glyphAlpha
                    }
                    .size(48.dp),
                contentAlignment = Alignment.Center
            ) {
                if (initialText.isNotEmpty()) {
                    Text(
                        text = initialText,
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 34.sp
                        ),
                        color = Color.White
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Person,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.90f),
                        modifier = Modifier.size(34.dp)
                    )
                }
            }
        }

        // Interactive tap target over the expanded avatar + subtle camera badge
        if (clampedProgress < 0.45f) {
            val badgeAlpha = (1f - clampedProgress * 2.4f).coerceIn(0f, 1f)
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = avatarStartYD - expandedAvatarDiameterDp / 2f)
                    .size(expandedAvatarDiameterDp)
                    .clip(CircleShape)
                    .semantics {
                        contentDescription = if (avatarBitmap != null) "Change profile photo" else "Set profile photo"
                        role = Role.Button
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onAvatarClick
                    )
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(3.dp)
                        .alpha(badgeAlpha)
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(accentColor)
                        .border(1.5.dp, LiquidColors.Background, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CameraAlt,
                        contentDescription = null,
                        tint = LiquidColors.contentOnAccent(accentColor),
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }

        // Compact Liquid Glass pill content once the avatar melts into the island
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = pillCenterYD - pillHeightDp / 2f)
                .width(pillWidthDp)
                .height(pillHeightDp)
                .padding(horizontal = 10.dp)
                .alpha(collapsedPillLabelAlpha),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (avatarBitmap != null) {
                Image(
                    bitmap = avatarBitmap.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .border(0.75.dp, Color.White.copy(alpha = 0.55f), CircleShape)
                )
                Spacer(Modifier.width(7.dp))
            }
            Text(
                text = displayName.trim().ifBlank { "Profile" },
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.1.sp
                ),
                color = if (isLight) Color(0xFF0B1020) else Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
