package com.prathyushin.musicgallery.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.prathyushin.musicgallery.data.BottomNavConfig
import com.prathyushin.musicgallery.data.ExperienceMode
import com.prathyushin.musicgallery.data.LiquidNavStyle
import com.prathyushin.musicgallery.data.UiDesignStyle
import com.prathyushin.musicgallery.ui.LiquidColors
import com.prathyushin.musicgallery.ui.glassplayer.GlassPlayerBottomNav
import com.prathyushin.musicgallery.ui.motion.tactilePress
import com.prathyushin.musicgallery.ui.typography.LocalMusicGalleryType
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

enum class AppDestination { HOME, LIBRARY, DISCOVER, STATS, SEARCH }

fun destinationsForMode(mode: ExperienceMode): List<AppDestination> = when (mode) {
    ExperienceMode.PURE_PLAYER -> listOf(
        AppDestination.HOME,
        AppDestination.LIBRARY,
        AppDestination.SEARCH
    )
    ExperienceMode.AUDIOPHILE -> listOf(
        AppDestination.HOME,
        AppDestination.LIBRARY,
        AppDestination.STATS,
        AppDestination.SEARCH
    )
    ExperienceMode.FULL_STUDIO -> listOf(
        AppDestination.HOME,
        AppDestination.LIBRARY,
        AppDestination.DISCOVER,
        AppDestination.STATS,
        AppDestination.SEARCH
    )
}

/**
 * Single authoritative navigation destination resolver.
 * Visual style (`UiDesignStyle`) never overrides [ExperienceMode]:
 * `PURE_PLAYER` stays a clean 3-tab bar in every design style, while `AUDIOPHILE`
 * and `FULL_STUDIO` honor user-configured [BottomNavConfig] within the mode's allowed set.
 */
fun resolveNavigationDestinations(
    experienceMode: ExperienceMode,
    bottomNavConfig: BottomNavConfig = BottomNavConfig()
): List<AppDestination> {
    val allowed = destinationsForMode(experienceMode)
    if (experienceMode == ExperienceMode.PURE_PLAYER || !bottomNavConfig.isCustomized) return allowed
    val filtered = bottomNavConfig.destinations.distinct().filter { it in allowed }
    return if (filtered.size >= 3) filtered else allowed
}

fun labelForDestination(destination: AppDestination, uiDesignStyle: UiDesignStyle): String = when (destination) {
    AppDestination.HOME -> "Home"
    AppDestination.DISCOVER -> if (uiDesignStyle == UiDesignStyle.MUSIC_UI) "Browse" else "Explore"
    AppDestination.LIBRARY -> "Library"
    AppDestination.STATS -> "Stats"
    AppDestination.SEARCH -> "Search"
}

private data class NavGlassPalette(
    val isLight: Boolean,
    val accent: Color,
    val baseFill: Color,
    val frostTint: Brush,
    val sheen: Brush,
    val specularRim: Brush,
    val activePillFill: Color,
    val activePillRim: Brush,
    val selectedTint: Color,
    val inactiveTint: Color
)

@Composable
private fun rememberNavGlassPalette(accentColor: Color): NavGlassPalette {
    val isLight = LiquidColors.isLightMode
    val readableAccent = if (isLight) LiquidColors.readableAccent(accentColor) else accentColor
    return NavGlassPalette(
        isLight = isLight,
        accent = readableAccent,
        baseFill = if (isLight) Color(0xB8F4F8FC) else Color(0xAA0C141F),
        frostTint = Brush.verticalGradient(
            colors = if (isLight) {
                listOf(
                    Color.White.copy(alpha = 0.42f),
                    accentColor.copy(alpha = 0.06f),
                    Color.White.copy(alpha = 0.24f)
                )
            } else {
                listOf(
                    accentColor.copy(alpha = 0.09f),
                    Color.White.copy(alpha = 0.04f),
                    Color(0x18040A12)
                )
            }
        ),
        sheen = Brush.linearGradient(
            colors = if (isLight) {
                listOf(
                    Color.White.copy(alpha = 0.68f),
                    Color.White.copy(alpha = 0.24f),
                    Color.White.copy(alpha = 0.46f)
                )
            } else {
                listOf(
                    Color.White.copy(alpha = 0.16f),
                    Color.White.copy(alpha = 0.03f),
                    Color.White.copy(alpha = 0.10f)
                )
            }
        ),
        specularRim = Brush.linearGradient(
            colors = if (isLight) {
                listOf(
                    Color.White.copy(alpha = 0.92f),
                    Color(0x240F172A),
                    Color.White.copy(alpha = 0.80f)
                )
            } else {
                listOf(
                    Color.White.copy(alpha = 0.44f),
                    Color.White.copy(alpha = 0.10f),
                    Color.White.copy(alpha = 0.30f)
                )
            }
        ),
        activePillFill = if (isLight) Color(0x280F172A) else Color.White.copy(alpha = 0.17f),
        activePillRim = Brush.linearGradient(
            colors = if (isLight) {
                listOf(Color.White.copy(alpha = 0.90f), readableAccent.copy(alpha = 0.28f), Color.White.copy(alpha = 0.72f))
            } else {
                listOf(Color.White.copy(alpha = 0.56f), Color.White.copy(alpha = 0.12f), readableAccent.copy(alpha = 0.42f))
            }
        ),
        selectedTint = readableAccent,
        inactiveTint = if (isLight) Color(0xB30F172A) else Color.White.copy(alpha = 0.66f)
    )
}

@Composable
fun LiquidBottomNav(
    destination: AppDestination,
    accentColor: Color,
    experienceMode: ExperienceMode = ExperienceMode.FULL_STUDIO,
    uiDesignStyle: UiDesignStyle = UiDesignStyle.LIQUID_GLASS,
    bottomNavConfig: BottomNavConfig = BottomNavConfig(),
    onDestination: (AppDestination) -> Unit
) {
    if (uiDesignStyle == UiDesignStyle.GLASS_PLAYER) {
        GlassPlayerBottomNav(
            destination = destination,
            accentColor = accentColor,
            experienceMode = experienceMode,
            bottomNavConfig = bottomNavConfig,
            onDestination = onDestination
        )
        return
    }

    val iconMap = mapOf(
        AppDestination.HOME to Icons.Rounded.Home,
        AppDestination.LIBRARY to Icons.Rounded.LibraryMusic,
        AppDestination.DISCOVER to Icons.Rounded.Public,
        AppDestination.STATS to Icons.Rounded.BarChart,
        AppDestination.SEARCH to Icons.Rounded.Search
    )
    val visibleDestinations = resolveNavigationDestinations(experienceMode, bottomNavConfig)
    val hasDetachedSearch = AppDestination.SEARCH in visibleDestinations && visibleDestinations.size >= 3
    val capsuleDestinations = if (hasDetachedSearch) {
        visibleDestinations.filter { it != AppDestination.SEARCH }
    } else {
        visibleDestinations
    }

    val palette = rememberNavGlassPalette(accentColor)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { isTraversalGroup = true },
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        Box(modifier = Modifier.weight(1f)) {
            when (bottomNavConfig.navStyle) {
                LiquidNavStyle.GLASS_LENS -> GlassLensNavBar(
                    destinations = capsuleDestinations,
                    currentDestination = destination,
                    iconMap = iconMap,
                    uiDesignStyle = uiDesignStyle,
                    palette = palette,
                    onDestination = onDestination
                )
                LiquidNavStyle.HOP -> HopNavBar(
                    destinations = capsuleDestinations,
                    currentDestination = destination,
                    iconMap = iconMap,
                    uiDesignStyle = uiDesignStyle,
                    palette = palette,
                    onDestination = onDestination
                )
                LiquidNavStyle.LIQUID_NOTCH -> LiquidNotchNavBar(
                    destinations = capsuleDestinations,
                    currentDestination = destination,
                    iconMap = iconMap,
                    uiDesignStyle = uiDesignStyle,
                    palette = palette,
                    onDestination = onDestination
                )
                LiquidNavStyle.NAME_PILL -> NamePillNavBar(
                    destinations = capsuleDestinations,
                    currentDestination = destination,
                    iconMap = iconMap,
                    uiDesignStyle = uiDesignStyle,
                    palette = palette,
                    onDestination = onDestination
                )
            }
        }

        // Detached floating circular Liquid Glass Search orb
        if (hasDetachedSearch) {
            val isSearchSelected = destination == AppDestination.SEARCH
            val searchTint by animateColorAsState(
                targetValue = if (isSearchSelected) palette.selectedTint else palette.inactiveTint,
                animationSpec = tween(180),
                label = "searchOrbTint"
            )
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .shadow(
                        elevation = 16.dp,
                        shape = CircleShape,
                        ambientColor = Color.Black.copy(alpha = 0.45f),
                        spotColor = Color.Black.copy(alpha = 0.45f)
                    )
                    .clip(CircleShape)
                    .background(if (isSearchSelected) palette.activePillFill else palette.baseFill)
                    .background(palette.frostTint)
                    .background(palette.sheen)
                    .border(
                        width = 1.dp,
                        brush = if (isSearchSelected) {
                            Brush.linearGradient(
                                listOf(accentColor.copy(alpha = 0.85f), Color.White.copy(alpha = 0.45f))
                            )
                        } else {
                            palette.specularRim
                        },
                        shape = CircleShape
                    )
                    .semantics {
                        role = Role.Tab
                        selected = isSearchSelected
                    }
                    .tactilePress(pressedScale = 0.92f) { onDestination(AppDestination.SEARCH) },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = "Search",
                    tint = searchTint,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}

/**
 * 01 · Glass Lens:
 * Spring-animated frosted optical lens that glides fluidly from tab to tab
 * with subtle horizontal liquid stretch during motion.
 */
@Composable
private fun GlassLensNavBar(
    destinations: List<AppDestination>,
    currentDestination: AppDestination,
    iconMap: Map<AppDestination, ImageVector>,
    uiDesignStyle: UiDesignStyle,
    palette: NavGlassPalette,
    onDestination: (AppDestination) -> Unit
) {
    val activeIdx = destinations.indexOf(currentDestination)
    val hasActive = activeIdx >= 0
    val animatedIndex by animateFloatAsState(
        targetValue = if (hasActive) activeIdx.toFloat() else 0f,
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "glassLensIndex"
    )
    val lensAlpha by animateFloatAsState(
        targetValue = if (hasActive) 1f else 0f,
        animationSpec = tween(180),
        label = "glassLensAlpha"
    )
    val travelStretch = if (hasActive) abs(animatedIndex - activeIdx.toFloat()).coerceIn(0f, 1f) else 0f
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(58.dp)
            .shadow(
                elevation = 16.dp,
                shape = CircleShape,
                ambientColor = Color.Black.copy(alpha = 0.45f),
                spotColor = Color.Black.copy(alpha = 0.45f)
            )
            .clip(CircleShape)
            .background(palette.baseFill)
            .background(palette.frostTint)
            .background(palette.sheen)
            .border(1.dp, palette.specularRim, CircleShape)
            .padding(horizontal = 6.dp, vertical = 5.dp)
    ) {
        val count = destinations.size.coerceAtLeast(1)
        val slotWidth = maxWidth / count
        val lensWidth = (slotWidth * (0.94f + 0.14f * travelStretch)).coerceAtMost(maxWidth)
        val centerOffsetPx = with(density) {
            ((animatedIndex + 0.5f) * slotWidth.toPx() - lensWidth.toPx() / 2f)
                .coerceIn(0f, (maxWidth.toPx() - lensWidth.toPx()).coerceAtLeast(0f))
        }

        if (lensAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .offset { IntOffset(centerOffsetPx.roundToInt(), 0) }
                    .width(lensWidth)
                    .height(48.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(palette.activePillFill.copy(alpha = palette.activePillFill.alpha * lensAlpha))
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = (if (palette.isLight) 0.55f else 0.22f) * lensAlpha),
                                palette.accent.copy(alpha = 0.08f * lensAlpha),
                                Color.Transparent
                            )
                        )
                    )
                    .border(1.dp, palette.activePillRim, RoundedCornerShape(22.dp))
            )
        }

        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            destinations.forEach { item ->
                val isSelected = currentDestination == item
                val label = labelForDestination(item, uiDesignStyle)
                val tint by animateColorAsState(
                    targetValue = if (isSelected) palette.selectedTint else palette.inactiveTint,
                    animationSpec = tween(180),
                    label = "lensTint"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .semantics {
                            role = Role.Tab
                            selected = isSelected
                        }
                        .tactilePress(pressedScale = 0.92f) { onDestination(item) },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = iconMap.getValue(item),
                        contentDescription = label,
                        tint = tint,
                        modifier = Modifier.size(if (isSelected) 24.dp else 22.dp)
                    )
                }
            }
        }
    }
}

/**
 * 02 · Hop:
 * Frosted glass capsule with a sliding concave cradle dip along the top rim,
 * and a luminous accent orb that hops along a parabolic arc between tabs.
 */
@Composable
private fun HopNavBar(
    destinations: List<AppDestination>,
    currentDestination: AppDestination,
    iconMap: Map<AppDestination, ImageVector>,
    uiDesignStyle: UiDesignStyle,
    palette: NavGlassPalette,
    onDestination: (AppDestination) -> Unit
) {
    val activeIdx = destinations.indexOf(currentDestination)
    val hasActive = activeIdx >= 0
    val animatedIndex by animateFloatAsState(
        targetValue = if (hasActive) activeIdx.toFloat() else 0f,
        animationSpec = spring(
            dampingRatio = 0.68f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "hopIndex"
    )
    val hopArc = remember { Animatable(0f) }
    LaunchedEffect(activeIdx) {
        if (activeIdx >= 0) {
            hopArc.snapTo(0f)
            hopArc.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 360)
            )
        }
    }
    val arcLiftDp = (sin(hopArc.value * PI).toFloat() * 18f).dp
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(74.dp)
    ) {
        val count = destinations.size.coerceAtLeast(1)
        val barHeightDp = 58.dp
        val barTopOffsetDp = 16.dp
        val horizontalPadPx = with(density) { 8.dp.toPx() }
        val innerWidthPx = (with(density) { maxWidth.toPx() } - horizontalPadPx * 2f).coerceAtLeast(1f)
        val slotWidthPx = innerWidthPx / count
        val notchCenterX = horizontalPadPx + (animatedIndex + 0.5f) * slotWidthPx

        // Custom concave-cradle frosted glass bar
        Canvas(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(barHeightDp)
        ) {
            val path = buildNotchedCapsulePath(
                width = size.width,
                height = size.height,
                notchCenterX = notchCenterX,
                notchHalfWidth = if (hasActive) 28.dp.toPx() else 0f,
                notchDepth = if (hasActive) 13.dp.toPx() else 0f
            )
            drawPath(path = path, color = palette.baseFill)
            drawPath(path = path, brush = palette.frostTint)
            drawPath(path = path, brush = palette.sheen)
            drawPath(path = path, brush = palette.specularRim, style = Stroke(width = 1.1.dp.toPx()))
        }

        // Inactive icons inside bar
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(barHeightDp)
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            destinations.forEach { item ->
                val isSelected = currentDestination == item
                val label = labelForDestination(item, uiDesignStyle)
                val alpha by animateFloatAsState(
                    targetValue = if (isSelected) 0f else 1f,
                    animationSpec = tween(150),
                    label = "hopBaseIconAlpha"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .semantics {
                            role = Role.Tab
                            selected = isSelected
                        }
                        .tactilePress(pressedScale = 0.92f) { onDestination(item) },
                    contentAlignment = Alignment.Center
                ) {
                    if (alpha > 0.02f) {
                        Icon(
                            imageVector = iconMap.getValue(item),
                            contentDescription = label,
                            tint = palette.inactiveTint.copy(alpha = palette.inactiveTint.alpha * alpha),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }

        // Hopping luminous accent orb above the concave cradle
        if (hasActive) {
            val orbSizeDp = 42.dp
            val orbSizePx = with(density) { orbSizeDp.toPx() }
            val orbX = (notchCenterX - orbSizePx / 2f).roundToInt()
            val orbY = with(density) { (barTopOffsetDp - 14.dp - arcLiftDp).toPx().roundToInt() }
            val activeDest = destinations[activeIdx]

            Box(
                modifier = Modifier
                    .offset { IntOffset(orbX, orbY) }
                    .size(orbSizeDp)
                    .shadow(
                        elevation = 14.dp,
                        shape = CircleShape,
                        ambientColor = palette.accent.copy(alpha = 0.65f),
                        spotColor = palette.accent.copy(alpha = 0.75f)
                    )
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                palette.accent.copy(alpha = 0.96f),
                                palette.accent.copy(alpha = 0.76f)
                            )
                        )
                    )
                    .border(
                        width = 1.dp,
                        brush = Brush.linearGradient(
                            listOf(Color.White.copy(alpha = 0.85f), Color.White.copy(alpha = 0.18f))
                        ),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = iconMap.getValue(activeDest),
                    contentDescription = null,
                    tint = LiquidColors.contentOnAccent(palette.accent),
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

/**
 * 03 · Liquid Notch:
 * Frosted glass capsule with a smooth morphing liquid wave cutout on the top edge
 * and a floating frosted glass circular bubble nested cleanly inside the notch.
 */
@Composable
private fun LiquidNotchNavBar(
    destinations: List<AppDestination>,
    currentDestination: AppDestination,
    iconMap: Map<AppDestination, ImageVector>,
    uiDesignStyle: UiDesignStyle,
    palette: NavGlassPalette,
    onDestination: (AppDestination) -> Unit
) {
    val activeIdx = destinations.indexOf(currentDestination)
    val hasActive = activeIdx >= 0
    val animatedIndex by animateFloatAsState(
        targetValue = if (hasActive) activeIdx.toFloat() else 0f,
        animationSpec = spring(
            dampingRatio = 0.74f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "liquidNotchIndex"
    )
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(74.dp)
    ) {
        val count = destinations.size.coerceAtLeast(1)
        val barHeightDp = 58.dp
        val horizontalPadPx = with(density) { 8.dp.toPx() }
        val innerWidthPx = (with(density) { maxWidth.toPx() } - horizontalPadPx * 2f).coerceAtLeast(1f)
        val slotWidthPx = innerWidthPx / count
        val notchCenterX = horizontalPadPx + (animatedIndex + 0.5f) * slotWidthPx

        // Liquid wave-notched frosted glass bar
        Canvas(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(barHeightDp)
        ) {
            val path = buildNotchedCapsulePath(
                width = size.width,
                height = size.height,
                notchCenterX = notchCenterX,
                notchHalfWidth = if (hasActive) 34.dp.toPx() else 0f,
                notchDepth = if (hasActive) 22.dp.toPx() else 0f
            )
            drawPath(path = path, color = palette.baseFill)
            drawPath(path = path, brush = palette.frostTint)
            drawPath(path = path, brush = palette.sheen)
            drawPath(path = path, brush = palette.specularRim, style = Stroke(width = 1.1.dp.toPx()))
        }

        // Inactive icons in the bar
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(barHeightDp)
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            destinations.forEach { item ->
                val isSelected = currentDestination == item
                val label = labelForDestination(item, uiDesignStyle)
                val alpha by animateFloatAsState(
                    targetValue = if (isSelected) 0f else 1f,
                    animationSpec = tween(140),
                    label = "notchBaseIconAlpha"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .semantics {
                            role = Role.Tab
                            selected = isSelected
                        }
                        .tactilePress(pressedScale = 0.92f) { onDestination(item) },
                    contentAlignment = Alignment.Center
                ) {
                    if (alpha > 0.02f) {
                        Icon(
                            imageVector = iconMap.getValue(item),
                            contentDescription = label,
                            tint = palette.inactiveTint.copy(alpha = palette.inactiveTint.alpha * alpha),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }

        // Floating frosted glass bubble seated inside the concave liquid notch
        if (hasActive) {
            val bubbleSizeDp = 42.dp
            val bubbleSizePx = with(density) { bubbleSizeDp.toPx() }
            val bubbleX = (notchCenterX - bubbleSizePx / 2f).roundToInt()
            val bubbleY = with(density) { 4.dp.toPx().roundToInt() }
            val activeDest = destinations[activeIdx]

            Box(
                modifier = Modifier
                    .offset { IntOffset(bubbleX, bubbleY) }
                    .size(bubbleSizeDp)
                    .shadow(
                        elevation = 14.dp,
                        shape = CircleShape,
                        ambientColor = Color.Black.copy(alpha = 0.55f),
                        spotColor = Color.Black.copy(alpha = 0.55f)
                    )
                    .clip(CircleShape)
                    .background(palette.baseFill)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                palette.accent.copy(alpha = 0.24f),
                                Color.White.copy(alpha = 0.06f),
                                Color.Transparent
                            )
                        )
                    )
                    .border(1.dp, palette.activePillRim, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = iconMap.getValue(activeDest),
                    contentDescription = null,
                    tint = palette.selectedTint,
                    modifier = Modifier.size(21.dp)
                )
            }
        }
    }
}

/**
 * 04 · Name Pill:
 * Frosted glass capsule where the active tab smoothly expands into a luminous
 * frosted pill revealing its icon + label side-by-side while inactive tabs stay minimal.
 */
@Composable
private fun NamePillNavBar(
    destinations: List<AppDestination>,
    currentDestination: AppDestination,
    iconMap: Map<AppDestination, ImageVector>,
    uiDesignStyle: UiDesignStyle,
    palette: NavGlassPalette,
    onDestination: (AppDestination) -> Unit
) {
    val typeTokens = LocalMusicGalleryType.current

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(58.dp)
            .shadow(
                elevation = 16.dp,
                shape = CircleShape,
                ambientColor = Color.Black.copy(alpha = 0.45f),
                spotColor = Color.Black.copy(alpha = 0.45f)
            )
            .clip(CircleShape)
            .background(palette.baseFill)
            .background(palette.frostTint)
            .background(palette.sheen)
            .border(1.dp, palette.specularRim, CircleShape)
            .padding(horizontal = 6.dp, vertical = 5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            destinations.forEach { item ->
                val isSelected = currentDestination == item
                val label = labelForDestination(item, uiDesignStyle)
                val itemWeight by animateFloatAsState(
                    targetValue = if (isSelected) 2.1f else 1f,
                    animationSpec = spring(
                        dampingRatio = 0.78f,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    label = "namePillWeight"
                )
                val tint by animateColorAsState(
                    targetValue = if (isSelected) palette.selectedTint else palette.inactiveTint,
                    animationSpec = tween(180),
                    label = "namePillTint"
                )
                val pillModifier = if (isSelected) {
                    Modifier
                        .clip(CircleShape)
                        .background(palette.activePillFill)
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    palette.accent.copy(alpha = 0.14f),
                                    Color.White.copy(alpha = 0.06f),
                                    Color.Transparent
                                )
                            )
                        )
                        .border(1.dp, palette.activePillRim, CircleShape)
                } else {
                    Modifier.clip(CircleShape)
                }

                Row(
                    modifier = Modifier
                        .weight(itemWeight)
                        .heightIn(min = 50.dp)
                        .semantics(mergeDescendants = true) {
                            role = Role.Tab
                            selected = isSelected
                        }
                        .tactilePress(pressedScale = 0.94f) { onDestination(item) }
                        .then(pillModifier)
                        .padding(horizontal = if (isSelected) 12.dp else 4.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = iconMap.getValue(item),
                        contentDescription = if (isSelected) null else label,
                        tint = tint,
                        modifier = Modifier.size(21.dp)
                    )
                    AnimatedVisibility(
                        visible = isSelected,
                        enter = fadeIn(tween(180)) + expandHorizontally(
                            animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMedium)
                        ),
                        exit = fadeOut(tween(110)) + shrinkHorizontally(tween(140))
                    ) {
                        Text(
                            text = label,
                            style = typeTokens.navLabel.copy(fontWeight = FontWeight.SemiBold),
                            color = tint,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 6.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Builds a continuous rounded-capsule path with a smooth cubic-Bezier concave wave/notch
 * along the top edge centered at [notchCenterX].
 */
private fun buildNotchedCapsulePath(
    width: Float,
    height: Float,
    notchCenterX: Float,
    notchHalfWidth: Float,
    notchDepth: Float
): Path {
    val radius = (height / 2f).coerceAtMost(width / 2f)
    val clampedCenter = notchCenterX.coerceIn(radius + notchHalfWidth * 0.45f, (width - radius - notchHalfWidth * 0.45f).coerceAtLeast(radius))
    val notchStart = (clampedCenter - notchHalfWidth).coerceAtLeast(radius)
    val notchEnd = (clampedCenter + notchHalfWidth).coerceAtMost(width - radius)

    return Path().apply {
        // Start at top-left after left semicircle
        moveTo(radius, 0f)
        if (notchDepth > 1f && notchEnd > notchStart + 4f) {
            lineTo(notchStart, 0f)
            // Smooth liquid entry curve down into notch
            cubicTo(
                x1 = notchStart + (clampedCenter - notchStart) * 0.46f,
                y1 = 0f,
                x2 = clampedCenter - (clampedCenter - notchStart) * 0.48f,
                y2 = notchDepth,
                x3 = clampedCenter,
                y3 = notchDepth
            )
            // Smooth liquid exit curve back up to top edge
            cubicTo(
                x1 = clampedCenter + (notchEnd - clampedCenter) * 0.48f,
                y1 = notchDepth,
                x2 = notchEnd - (notchEnd - clampedCenter) * 0.46f,
                y2 = 0f,
                x3 = notchEnd,
                y3 = 0f
            )
        }
        lineTo(width - radius, 0f)
        // Right semicircle
        arcTo(
            rect = Rect(left = width - height, top = 0f, right = width, bottom = height),
            startAngleDegrees = -90f,
            sweepAngleDegrees = 180f,
            forceMoveTo = false
        )
        // Bottom edge
        lineTo(radius, height)
        // Left semicircle
        arcTo(
            rect = Rect(left = 0f, top = 0f, right = height, bottom = height),
            startAngleDegrees = 90f,
            sweepAngleDegrees = 180f,
            forceMoveTo = false
        )
        close()
    }
}
