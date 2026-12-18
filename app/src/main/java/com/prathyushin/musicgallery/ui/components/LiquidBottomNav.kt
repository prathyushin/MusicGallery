package com.prathyushin.musicgallery.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.prathyushin.musicgallery.data.BottomNavConfig
import com.prathyushin.musicgallery.data.ExperienceMode
import com.prathyushin.musicgallery.data.UiDesignStyle
import com.prathyushin.musicgallery.ui.LiquidColors
import com.prathyushin.musicgallery.ui.glassplayer.GlassPlayerBottomNav
import com.prathyushin.musicgallery.ui.motion.tactilePress
import com.prathyushin.musicgallery.ui.typography.LocalMusicGalleryType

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

    val typeTokens = LocalMusicGalleryType.current
    val isLight = LiquidColors.isLightMode

    // Frosted translucent Liquid Glass surface (iOS / One UI / ColorOS style):
    // lets scrolling content softly show through underneath without harsh raw bleed
    val glassBaseFill = if (isLight) Color(0xB8F4F8FC) else Color(0xAA0C141F)
    val glassFrostTint = Brush.verticalGradient(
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
    )
    val glassSheen = Brush.linearGradient(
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
    )
    val specularRim = Brush.linearGradient(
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
    )
    val activeGlassPillFill = if (isLight) Color(0x260F172A) else Color.White.copy(alpha = 0.17f)
    val activeGlassPillRim = if (isLight) Color.White.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.26f)
    val selectedTint = if (isLight) LiquidColors.readableAccent(accentColor) else Color.White
    val inactiveTint = if (isLight) Color(0xB30F172A) else Color.White.copy(alpha = 0.66f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { isTraversalGroup = true },
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Main floating translucent Liquid Glass capsule
        Box(
            modifier = Modifier
                .weight(1f)
                .shadow(
                    elevation = 16.dp,
                    shape = CircleShape,
                    ambientColor = Color.Black.copy(alpha = 0.45f),
                    spotColor = Color.Black.copy(alpha = 0.45f)
                )
                .clip(CircleShape)
                .background(glassBaseFill)
                .background(glassFrostTint)
                .background(glassSheen)
                .border(1.dp, specularRim, CircleShape)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                capsuleDestinations.forEach { item ->
                    val icon = iconMap.getValue(item)
                    val label = labelForDestination(item, uiDesignStyle)
                    val isSelected = destination == item
                    val itemTint by animateColorAsState(
                        targetValue = if (isSelected) selectedTint else inactiveTint,
                        animationSpec = tween(180),
                        label = "navItemTint"
                    )
                    val pillModifier = if (isSelected) {
                        Modifier
                            .clip(CircleShape)
                            .background(activeGlassPillFill)
                            .border(0.75.dp, activeGlassPillRim, CircleShape)
                    } else {
                        Modifier.clip(CircleShape)
                    }

                    if (bottomNavConfig.iconOnly) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .semantics {
                                    role = Role.Tab
                                    selected = isSelected
                                }
                                .tactilePress(pressedScale = 0.94f) { onDestination(item) }
                                .then(pillModifier),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = label,
                                tint = itemTint,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 50.dp)
                                .semantics(mergeDescendants = true) {
                                    role = Role.Tab
                                    selected = isSelected
                                }
                                .tactilePress(pressedScale = 0.94f) { onDestination(item) }
                                .then(pillModifier)
                                .padding(vertical = 4.dp, horizontal = 2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = itemTint,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = label,
                                style = typeTokens.navLabel.copy(
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                ),
                                color = itemTint,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Detached floating circular Liquid Glass Search orb
        if (hasDetachedSearch) {
            val isSearchSelected = destination == AppDestination.SEARCH
            val searchTint by animateColorAsState(
                targetValue = if (isSearchSelected) selectedTint else inactiveTint,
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
                    .background(if (isSearchSelected) activeGlassPillFill else glassBaseFill)
                    .background(glassFrostTint)
                    .background(glassSheen)
                    .border(
                        width = 1.dp,
                        brush = if (isSearchSelected) {
                            Brush.linearGradient(listOf(accentColor.copy(alpha = 0.85f), Color.White.copy(alpha = 0.45f)))
                        } else {
                            specularRim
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
                    tint = if (isSearchSelected && !isLight) accentColor else searchTint,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}
