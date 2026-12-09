package com.prathyushin.musicgallery.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.prathyushin.musicgallery.ui.LiquidColors

@Composable
fun LiquidGlassContainer(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(26.dp),
    tint: Color = LiquidColors.GlassDarkFill,
    borderWidth: Dp = 1.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val specularBorder = Brush.verticalGradient(
        colors = listOf(
            LiquidColors.GlassHighlightTop,
            Color(0x18FFFFFF),
            LiquidColors.GlassHighlightBottom
        )
    )
    val innerSheen = Brush.verticalGradient(
        colors = listOf(
            Color(0x1AFFFFFF),
            Color(0x06FFFFFF),
            Color.Transparent
        )
    )

    Box(
        modifier = modifier
            .clip(shape)
            .background(tint)
            .background(innerSheen)
            .border(borderWidth, specularBorder, shape),
        content = content
    )
}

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
    val scale by transition.animateFloat(
        initialValue = 0.90f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            tween(7000, easing = FastOutSlowInEasing),
            RepeatMode.Reverse
        ),
        label = "auraScale"
    )
    val drift by transition.animateFloat(
        initialValue = -30f,
        targetValue = 36f,
        animationSpec = infiniteRepeatable(
            tween(9000, easing = LinearEasing),
            RepeatMode.Reverse
        ),
        label = "auraDrift"
    )

    Box(modifier.fillMaxSize().background(LiquidColors.Background)) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { translationX = drift }
        ) {
            Box(
                Modifier
                    .offset((-80).dp, (-90).dp)
                    .size(410.dp)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                    .blur(120.dp)
                    .background(
                        Brush.radialGradient(
                            listOf(primaryColor.copy(alpha = 0.36f), Color.Transparent)
                        ),
                        CircleShape
                    )
            )
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .offset(110.dp, 90.dp)
                    .size(360.dp)
                    .blur(120.dp)
                    .background(
                        Brush.radialGradient(
                            listOf(secondaryColor.copy(alpha = 0.24f), Color.Transparent)
                        ),
                        CircleShape
                    )
            )
        }
    }
}
