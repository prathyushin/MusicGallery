package com.prathyushin.musicgallery.ui.glassplayer

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prathyushin.musicgallery.data.BottomNavConfig
import com.prathyushin.musicgallery.data.ExperienceMode
import com.prathyushin.musicgallery.data.UiDesignStyle
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.ui.LiquidColors
import com.prathyushin.musicgallery.ui.components.AppDestination
import com.prathyushin.musicgallery.ui.components.TrackArtwork
import com.prathyushin.musicgallery.ui.components.labelForDestination
import com.prathyushin.musicgallery.ui.components.resolveNavigationDestinations
import com.prathyushin.musicgallery.ui.motion.rememberReducedMotion
import com.prathyushin.musicgallery.ui.motion.tactilePress
import com.prathyushin.musicgallery.ui.typography.LocalMusicGalleryType
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Floating pill navigation bar for `Glass_player` featuring a gliding, specular
 * glass selection pill that smoothly springs between destinations while strictly
 * honoring [ExperienceMode] and [BottomNavConfig].
 */
@Composable
fun GlassPlayerBottomNav(
    destination: AppDestination,
    accentColor: Color,
    experienceMode: ExperienceMode,
    bottomNavConfig: BottomNavConfig,
    onDestination: (AppDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    val visibleDestinations = resolveNavigationDestinations(experienceMode, bottomNavConfig)
    val selectedIndex = visibleDestinations.indexOf(destination).coerceAtLeast(0)
    val reducedMotion = rememberReducedMotion()
    val haptics = LocalHapticFeedback.current
    val typeTokens = LocalMusicGalleryType.current

    val animatedIndex by animateFloatAsState(
        targetValue = selectedIndex.toFloat(),
        animationSpec = if (reducedMotion) tween(0) else GlassPlayerTokens.pillTravelSpring(),
        label = "glassPillPosition"
    )
    val travelDelta = abs(animatedIndex - selectedIndex.toFloat()).coerceIn(0f, 1f)

    val isLight = LiquidColors.isLightMode
    val barBg = if (isLight) Color(0xECF7F7FA) else Color(0xE8141418)
    val barBorder = if (isLight) {
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.9f), Color(0x22000000)))
    } else {
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.24f), Color.White.copy(alpha = 0.06f)))
    }
    val pillFill = if (isLight) {
        Color.Black.copy(alpha = 0.08f + travelDelta * 0.05f)
    } else {
        Color.White.copy(alpha = 0.14f + travelDelta * 0.08f)
    }
    val pillRim = if (isLight) Color.White.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.28f)
    val activeTint = if (isLight) GlassPlayerTokens.SignatureAccent else accentColor

    val iconMap = mapOf(
        AppDestination.HOME to Icons.Rounded.Home,
        AppDestination.LIBRARY to Icons.Rounded.LibraryMusic,
        AppDestination.DISCOVER to Icons.Rounded.Public,
        AppDestination.STATS to Icons.Rounded.BarChart,
        AppDestination.SEARCH to Icons.Rounded.Search
    )

    val barHeight = if (bottomNavConfig.iconOnly) 58.dp else 62.dp

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 7.dp)
            .shadow(
                elevation = if (isLight) 14.dp else 20.dp,
                shape = CircleShape,
                ambientColor = Color.Black.copy(alpha = 0.35f),
                spotColor = Color.Black.copy(alpha = 0.35f)
            )
            .clip(CircleShape)
            .background(barBg)
            .border(width = 1.dp, brush = barBorder, shape = CircleShape)
            .padding(GlassPlayerTokens.PillInset)
            .height(barHeight - GlassPlayerTokens.PillInset * 2)
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val count = visibleDestinations.size.coerceAtLeast(1)
            val tabWidth = maxWidth / count

            // Gliding Glass Selection Pill with subtle travel stretch
            Box(
                modifier = Modifier
                    .width(tabWidth)
                    .fillMaxHeight()
                    .offset {
                        IntOffset(x = (animatedIndex * tabWidth.toPx()).roundToInt(), y = 0)
                    }
                    .graphicsLayer {
                        scaleX = 1f + travelDelta * 0.08f
                        scaleY = 1f + travelDelta * 0.06f
                    }
                    .clip(CircleShape)
                    .background(pillFill)
                    .border(
                        width = 0.85.dp,
                        color = pillRim.copy(alpha = if (isLight) 0.75f else 0.22f + travelDelta * 0.22f),
                        shape = CircleShape
                    )
            )

            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                visibleDestinations.forEach { item ->
                    val selected = item == destination
                    val label = labelForDestination(item, UiDesignStyle.GLASS_PLAYER)
                    val icon = iconMap.getValue(item)
                    val tint by animateColorAsState(
                        targetValue = if (selected) activeTint else GlassPlayerTokens.secondaryTextColor(),
                        animationSpec = tween(180),
                        label = "glassTabTint"
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                if (!selected) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onDestination(item)
                                }
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = label,
                            tint = tint,
                            modifier = Modifier.size(if (bottomNavConfig.iconOnly) 23.dp else 21.dp)
                        )
                        if (!bottomNavConfig.iconOnly) {
                            Spacer(Modifier.height(1.dp))
                            Text(
                                text = label,
                                style = typeTokens.navLabel.copy(
                                    fontSize = 10.sp,
                                    letterSpacing = 0.35.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                ),
                                color = tint,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 56dp floating capsule mini-player for `Glass_player`.
 * Features 40dp artwork with 8dp concentric corners, horizontal swipe-to-skip with
 * rubber-band physics, 40dp transport targets separated by 8dp, and hairline progress.
 */
@Composable
fun GlassPlayerMiniPlayer(
    track: Track,
    playing: Boolean,
    progress: Float,
    accentColor: Color,
    onOpen: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isLight = LiquidColors.isLightMode
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val dragOffset = remember { Animatable(0f) }
    val typeTokens = LocalMusicGalleryType.current

    val pillBg = if (isLight) Color(0xF2F7F7FA) else Color(0xEB18181D)
    val pillBorder = if (isLight) Color(0x18000000) else Color.White.copy(alpha = 0.16f)
    val primaryText = if (isLight) Color(0xFF0A0A0D) else Color.White

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 7.dp)
            .graphicsLayer { translationX = dragOffset.value }
            .shadow(
                elevation = if (isLight) 12.dp else 18.dp,
                shape = CircleShape,
                ambientColor = Color.Black.copy(alpha = 0.32f),
                spotColor = Color.Black.copy(alpha = 0.32f)
            )
            .clip(CircleShape)
            .background(pillBg)
            .border(0.85.dp, pillBorder, CircleShape)
            .pointerInput(track.id) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        val moved = dragOffset.value
                        scope.launch {
                            if (moved < -110f) {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onNext()
                            } else if (moved > 110f) {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onPrevious()
                            }
                            dragOffset.animateTo(0f, GlassPlayerTokens.pillTravelSpring())
                        }
                    },
                    onDragCancel = {
                        scope.launch { dragOffset.animateTo(0f, GlassPlayerTokens.pillTravelSpring()) }
                    },
                    onHorizontalDrag = { _, dragAmount ->
                        scope.launch {
                            dragOffset.snapTo((dragOffset.value + dragAmount * 0.55f).coerceIn(-160f, 160f))
                        }
                    }
                )
            }
            .clickable(onClick = onOpen)
            .height(GlassPlayerTokens.MiniPlayerHeight)
    ) {
        // Subtle hairline progress glow along bottom inner edge
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth(progress.coerceIn(0f, 1f))
                .height(2.dp)
                .background(accentColor.copy(alpha = 0.78f))
        )

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    horizontal = GlassPlayerTokens.MiniPlayerHorizontalPadding,
                    vertical = GlassPlayerTokens.MiniPlayerVerticalPadding
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(GlassPlayerTokens.MiniPlayerArtSize)
                    .clip(RoundedCornerShape(GlassPlayerTokens.ThumbnailRadius))
                    .border(
                        0.5.dp,
                        if (isLight) Color(0x18000000) else Color.White.copy(alpha = 0.16f),
                        RoundedCornerShape(GlassPlayerTokens.ThumbnailRadius)
                    )
            ) {
                TrackArtwork(
                    track = track,
                    size = GlassPlayerTokens.MiniPlayerArtSize,
                    cornerRadius = GlassPlayerTokens.ThumbnailRadius
                )
            }

            Spacer(Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = track.title,
                    style = typeTokens.trackTitleRow.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = primaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = track.artist,
                    style = typeTokens.artistSubtitle.copy(fontSize = 12.sp),
                    color = GlassPlayerTokens.secondaryTextColor(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.width(8.dp))

            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .tactilePress(pressedScale = 0.88f) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onPlayPause()
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (playing) "Pause" else "Play",
                    tint = primaryText,
                    modifier = Modifier.size(28.dp)
                )
            }

            Spacer(Modifier.width(8.dp))

            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .tactilePress(pressedScale = 0.88f) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onNext()
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = "Next track",
                    tint = primaryText,
                    modifier = Modifier.size(26.dp)
                )
            }
        }
    }
}


/**
 * Unified scroll-collapsing floating bottom chrome for `Glass_player`.
 * - Expanded state: Capsule mini-player + detached circular Search pill stacked above
 *   the gliding glass selection tab bar.
 * - Collapsed state (when scrolled down into a tracklist or feed): Morphs into a single
 *   compact floating row with [Left Tab Circle] + [Center Mini-Player Pill] + [Right Search Circle].
 */
@Composable
fun GlassPlayerFloatingChrome(
    destination: AppDestination,
    currentTrack: Track?,
    playing: Boolean,
    progress: Float,
    accentColor: Color,
    experienceMode: ExperienceMode,
    bottomNavConfig: BottomNavConfig,
    isCollapsed: Boolean,
    onExpandChrome: () -> Unit,
    onDestination: (AppDestination) -> Unit,
    onOpenPlayer: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isLight = LiquidColors.isLightMode
    val circleBg = if (isLight) Color(0xF2F7F7FA) else Color(0xEB18181D)
    val circleBorder = if (isLight) Color(0x18000000) else Color.White.copy(alpha = 0.16f)
    val iconTint = if (isLight) Color(0xFF0A0A0D) else Color.White

    val activeIcon = when (destination) {
        AppDestination.HOME -> Icons.Rounded.Home
        AppDestination.LIBRARY -> Icons.Rounded.LibraryMusic
        AppDestination.DISCOVER -> Icons.Rounded.Public
        AppDestination.STATS -> Icons.Rounded.BarChart
        AppDestination.SEARCH -> Icons.Rounded.Search
    }

    val compactRow = isCollapsed && currentTrack != null

    AnimatedContent(
        targetState = compactRow,
        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
        modifier = modifier.fillMaxWidth(),
        label = "glassFloatingChromeMode"
    ) { collapsed ->
        if (collapsed && currentTrack != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Left circular active-tab pill (tap to expand full nav bar)
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .shadow(14.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.30f))
                        .clip(CircleShape)
                        .background(circleBg)
                        .border(0.85.dp, circleBorder, CircleShape)
                        .tactilePress(pressedScale = 0.90f, onClick = onExpandChrome),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = activeIcon,
                        contentDescription = "Expand navigation",
                        tint = iconTint,
                        modifier = Modifier.size(22.dp)
                    )
                }

                // Center compact capsule mini-player
                GlassPlayerMiniPlayer(
                    track = currentTrack,
                    playing = playing,
                    progress = progress,
                    accentColor = accentColor,
                    onOpen = onOpenPlayer,
                    onPlayPause = onPlayPause,
                    onNext = onNext,
                    onPrevious = onPrevious,
                    modifier = Modifier.weight(1f)
                )

                // Right circular Search pill
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .shadow(14.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.30f))
                        .clip(CircleShape)
                        .background(circleBg)
                        .border(0.85.dp, circleBorder, CircleShape)
                        .tactilePress(pressedScale = 0.90f) {
                            onExpandChrome()
                            onDestination(AppDestination.SEARCH)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = "Search",
                        tint = iconTint,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (currentTrack != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GlassPlayerMiniPlayer(
                            track = currentTrack,
                            playing = playing,
                            progress = progress,
                            accentColor = accentColor,
                            onOpen = onOpenPlayer,
                            onPlayPause = onPlayPause,
                            onNext = onNext,
                            onPrevious = onPrevious,
                            modifier = Modifier.weight(1f)
                        )
                        Box(
                            modifier = Modifier
                                .size(GlassPlayerTokens.MiniPlayerHeight)
                                .shadow(14.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.30f))
                                .clip(CircleShape)
                                .background(circleBg)
                                .border(0.85.dp, circleBorder, CircleShape)
                                .tactilePress(pressedScale = 0.90f) { onDestination(AppDestination.SEARCH) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = "Search",
                                tint = iconTint,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
                GlassPlayerBottomNav(
                    destination = destination,
                    accentColor = accentColor,
                    experienceMode = experienceMode,
                    bottomNavConfig = bottomNavConfig,
                    onDestination = onDestination
                )
            }
        }
    }
}
