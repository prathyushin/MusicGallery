package com.prathyushin.musicgallery.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.prathyushin.musicgallery.data.ExperienceMode
import com.prathyushin.musicgallery.ui.LiquidColors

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
    onDestination: (AppDestination) -> Unit
) {
    val iconMap = mapOf(
        AppDestination.HOME to Icons.Rounded.Home,
        AppDestination.LIBRARY to Icons.Rounded.LibraryMusic,
        AppDestination.DISCOVER to Icons.Rounded.Public,
        AppDestination.STATS to Icons.Rounded.BarChart,
        AppDestination.SEARCH to Icons.Rounded.Search
    )
    val visibleDestinations = destinationsForMode(experienceMode)
    val selectedContentTint = LiquidColors.contentOnAccent(accentColor)
    val barTint = if (LiquidColors.isLightMode) Color(0xEBFFFFFF) else Color(0xEB0B1822)

    LiquidGlassContainer(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(32.dp),
        tint = barTint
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
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(CircleShape)
                        .background(if (selected) accentColor else Color.Transparent)
                        .clickable { onDestination(item) },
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
