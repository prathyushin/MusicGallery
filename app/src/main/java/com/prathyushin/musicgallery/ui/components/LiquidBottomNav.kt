package com.prathyushin.musicgallery.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.prathyushin.musicgallery.ui.glassplayer.GlassPlayerBottomNav
import com.prathyushin.musicgallery.ui.LiquidColors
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
    val isGalleryStudio = uiDesignStyle == UiDesignStyle.GALLERY_STUDIO
    val isMusicUi = uiDesignStyle == UiDesignStyle.MUSIC_UI
    val visibleDestinations = resolveNavigationDestinations(experienceMode, bottomNavConfig)
    val typeTokens = LocalMusicGalleryType.current
    val selectedContentTint = LiquidColors.contentOnAccent(accentColor)
    val barTint = when {
        isGalleryStudio && !LiquidColors.isLightMode -> Color(0xEB151519)
        LiquidColors.isLightMode -> Color(0xEBFFFFFF)
        else -> Color(0xEB0B1822)
    }

    LiquidGlassContainer(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { isTraversalGroup = true },
        shape = RoundedCornerShape(32.dp),
        tint = barTint,
        opticalRefraction = isMusicUi
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            visibleDestinations.forEach { item ->
                val icon = iconMap.getValue(item)
                val label = labelForDestination(item, uiDesignStyle)
                val isSelected = destination == item
                val useSoftPillHighlight = isGalleryStudio || isMusicUi
                val activeBg = when {
                    !isSelected -> Color.Transparent
                    useSoftPillHighlight -> accentColor.copy(alpha = 0.16f)
                    else -> accentColor
                }
                val activeTint = when {
                    !isSelected -> LiquidColors.TextSecondary
                    useSoftPillHighlight -> LiquidColors.readableAccent(accentColor)
                    else -> selectedContentTint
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
                            .clip(CircleShape)
                            .background(activeBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = label,
                            tint = activeTint,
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
                            .clip(CircleShape)
                            .background(activeBg)
                            .padding(vertical = 4.dp, horizontal = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = activeTint,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = label,
                            style = typeTokens.navLabel.copy(
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                            ),
                            color = activeTint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
