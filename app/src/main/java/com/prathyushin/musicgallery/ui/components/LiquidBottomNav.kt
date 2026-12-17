package com.prathyushin.musicgallery.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.prathyushin.musicgallery.data.ExperienceMode
import com.prathyushin.musicgallery.data.UiDesignStyle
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

@Composable
fun LiquidBottomNav(
    destination: AppDestination,
    accentColor: Color,
    experienceMode: ExperienceMode = ExperienceMode.FULL_STUDIO,
    uiDesignStyle: UiDesignStyle = UiDesignStyle.LIQUID_GLASS,
    onDestination: (AppDestination) -> Unit
) {
    val iconMap = mapOf(
        AppDestination.HOME to Icons.Rounded.Home,
        AppDestination.LIBRARY to Icons.Rounded.LibraryMusic,
        AppDestination.DISCOVER to Icons.Rounded.Public,
        AppDestination.STATS to Icons.Rounded.BarChart,
        AppDestination.SEARCH to Icons.Rounded.Search
    )
    val isGalleryStudio = uiDesignStyle == UiDesignStyle.GALLERY_STUDIO
    val isMusicUi = uiDesignStyle == UiDesignStyle.MUSIC_UI
    val visibleDestinations = if (isGalleryStudio || isMusicUi) {
        listOf(AppDestination.HOME, AppDestination.DISCOVER, AppDestination.LIBRARY, AppDestination.SEARCH)
    } else {
        destinationsForMode(experienceMode)
    }
    val labelMap = mapOf(
        AppDestination.HOME to "Home",
        AppDestination.DISCOVER to if (isMusicUi) "Browse" else "Explore",
        AppDestination.LIBRARY to "Library",
        AppDestination.STATS to "Stats",
        AppDestination.SEARCH to "Search"
    )
    val typeTokens = LocalMusicGalleryType.current
    val selectedContentTint = LiquidColors.contentOnAccent(accentColor)
    val barTint = when {
        isGalleryStudio && !LiquidColors.isLightMode -> Color(0xEB151519)
        LiquidColors.isLightMode -> Color(0xEBFFFFFF)
        else -> Color(0xEB0B1822)
    }

    LiquidGlassContainer(
        modifier = Modifier.fillMaxWidth(),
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
                val selected = destination == item
                if (isGalleryStudio || isMusicUi) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .tactilePress(pressedScale = 0.94f) { onDestination(item) }
                            .clip(CircleShape)
                            .background(if (selected) accentColor.copy(alpha = 0.16f) else Color.Transparent),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = labelMap[item] ?: item.name,
                            tint = if (selected) LiquidColors.readableAccent(accentColor) else LiquidColors.TextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = labelMap[item] ?: item.name,
                            style = typeTokens.navLabel.copy(
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                            ),
                            color = if (selected) LiquidColors.readableAccent(accentColor) else LiquidColors.TextSecondary,
                            maxLines = 1
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .tactilePress(pressedScale = 0.94f) { onDestination(item) }
                            .clip(CircleShape)
                            .background(if (selected) accentColor else Color.Transparent),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = item.name,
                            tint = if (selected) selectedContentTint else LiquidColors.TextSecondary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }
    }
}
