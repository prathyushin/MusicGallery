package com.prathyushin.musicgallery.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.ui.LiquidColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

data class SonicRadarNode(
    val track: Track,
    val matchLabel: String,
    val angleDeg: Float,
    val ringFraction: Float
)

object SonicRadarPlanner {
    private val ORBIT_SLOTS = listOf(
        Triple(-42f, 0.72f, "98% match"),
        Triple(165f, 0.64f, "94% match"),
        Triple(44f, 0.80f, "91% match"),
        Triple(215f, 0.84f, "88% match")
    )

    fun pickOrbitingNodes(
        tracks: List<Track>,
        favorites: Set<Long>,
        recentIds: Set<Long>
    ): List<SonicRadarNode> {
        if (tracks.isEmpty()) return emptyList()
        val ranked = tracks
            .distinctBy { it.artist.lowercase().ifBlank { it.id.toString() } }
            .ifEmpty { tracks }
            .sortedByDescending { t ->
                (if (t.id in favorites) 40 else 0) +
                    (if (t.id in recentIds) 25 else 0) +
                    (if (t.durationMs in 120_000L..360_000L) 10 else 0)
            }
            .take(ORBIT_SLOTS.size)

        return ranked.mapIndexed { idx, track ->
            val (angle, ring, label) = ORBIT_SLOTS[idx]
            SonicRadarNode(
                track = track,
                matchLabel = label,
                angleDeg = angle,
                ringFraction = ring
            )
        }
    }
}

/**
 * Sky-Glass Sonic Radar discovery card with concentric sonar rings, orbiting track nodes,
 * frosted track preview strip, and a tactile Slide-to-Listen pill CTA.
 */
@Composable
fun SonicRadarCard(
    tracks: List<Track>,
    favorites: Set<Long>,
    recentIds: Set<Long>,
    accentColor: Color,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onStartRadarMix: (List<Track>) -> Unit,
    modifier: Modifier = Modifier
) {
    val nodes = remember(tracks, favorites, recentIds) {
        SonicRadarPlanner.pickOrbitingNodes(tracks, favorites, recentIds)
    }
    if (nodes.isEmpty()) return

    var selectedIndex by remember(nodes.size) { mutableIntStateOf(0) }
    val safeIndex = selectedIndex.coerceIn(0, nodes.lastIndex)
    val activeNode = nodes[safeIndex]
    val radarQueue = remember(nodes) { nodes.map { it.track } }

    val isLight = LiquidColors.isLightMode
    val cardGradient = if (isLight) {
        listOf(Color(0xFFE7F3FF), Color(0xFFF6FAFF))
    } else {
        listOf(Color(0xFF0E1D2D), Color(0xFF09131E))
    }
    val ringTint = if (isLight) Color(0xFF2B84F6) else accentColor
    val borderTint = if (isLight) Color(0x220F172A) else Color(0x28CBE9FD)

    val pulseTransition = rememberInfiniteTransition(label = "sonic_radar_pulse")
    val sonarPulse by pulseTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sonar_wave"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(Brush.verticalGradient(cardGradient))
            .border(1.dp, borderTint, RoundedCornerShape(28.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Compact header row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(ringTint.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Radar,
                        contentDescription = null,
                        tint = ringTint,
                        modifier = Modifier.size(17.dp)
                    )
                }
                Column {
                    Text(
                        text = "Sonic Radar",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = LiquidColors.TextPrimary
                    )
                    Text(
                        text = "Tap an orbiting track or slide to tune in",
                        style = MaterialTheme.typography.labelSmall,
                        color = LiquidColors.TextSecondary
                    )
                }
            }
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(ringTint.copy(alpha = 0.14f))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "${nodes.size} nearby",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = ringTint
                )
            }
        }

        // Concentric Glass Radar Field with Orbiting Track Nodes
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(212.dp),
            contentAlignment = Alignment.Center
        ) {
            val density = LocalDensity.current
            val widthPx = with(density) { maxWidth.toPx() }
            val heightPx = with(density) { maxHeight.toPx() }
            val maxR = (minOf(widthPx, heightPx) / 2f) * 0.90f
            val center = Offset(widthPx / 2f, heightPx / 2f)

            Canvas(modifier = Modifier.fillMaxSize()) {
                // Soft sky/accent radial glow at center
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            ringTint.copy(alpha = if (isLight) 0.22f else 0.28f),
                            ringTint.copy(alpha = if (isLight) 0.06f else 0.08f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = maxR * 1.05f
                    ),
                    radius = maxR * 1.05f,
                    center = center
                )

                // 3 crisp concentric glass rings
                listOf(0.40f, 0.70f, 0.98f).forEachIndexed { idx, frac ->
                    drawCircle(
                        color = ringTint.copy(alpha = if (isLight) (0.20f - idx * 0.04f) else (0.24f - idx * 0.05f)),
                        radius = maxR * frac,
                        center = center,
                        style = Stroke(width = 1.1.dp.toPx())
                    )
                }

                // Expanding sonar wave ring
                val pulseR = maxR * (0.18f + 0.82f * sonarPulse)
                val pulseAlpha = (1f - sonarPulse) * (if (isLight) 0.28f else 0.34f)
                drawCircle(
                    color = ringTint.copy(alpha = pulseAlpha),
                    radius = pulseR,
                    center = center,
                    style = Stroke(width = 1.6.dp.toPx())
                )

                // Center glowing beacon dot
                drawCircle(
                    color = ringTint.copy(alpha = 0.24f),
                    radius = 18.dp.toPx(),
                    center = center
                )
                drawCircle(
                    color = ringTint,
                    radius = 7.dp.toPx(),
                    center = center
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.85f),
                    radius = 2.8.dp.toPx(),
                    center = Offset(center.x - 1.5.dp.toPx(), center.y - 1.5.dp.toPx())
                )
            }

            // Orbiting circular artwork nodes
            nodes.forEachIndexed { idx, node ->
                val isSelected = idx == safeIndex
                val rad = node.angleDeg * PI / 180.0
                val orbitR = maxR * node.ringFraction
                val dx = (cos(rad) * orbitR).roundToInt()
                val dy = (sin(rad) * orbitR).roundToInt()
                val nodeScale by animateFloatAsState(
                    targetValue = if (isSelected) 1.12f else 0.94f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    label = "radar_node_scale_$idx"
                )

                Column(
                    modifier = Modifier
                        .offset { IntOffset(dx, dy) }
                        .graphicsLayer {
                            scaleX = nodeScale
                            scaleY = nodeScale
                        }
                        .clickable { selectedIndex = idx },
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (isSelected) ringTint else LiquidColors.GlassDarkFill)
                            .border(0.75.dp, borderTint, CircleShape)
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = node.matchLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = if (isSelected) Color.White else LiquidColors.TextPrimary
                        )
                    }
                    Spacer(Modifier.height(3.dp))
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(if (isLight) Color.White else Color(0xFF142436))
                            .border(
                                width = if (isSelected) 2.2.dp else 1.2.dp,
                                color = if (isSelected) ringTint else Color.White.copy(alpha = 0.65f),
                                shape = CircleShape
                            )
                            .padding(2.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        TrackArtwork(
                            track = node.track,
                            size = 44.dp,
                            cornerRadius = 22.dp
                        )
                    }
                }
            }
        }

        // Floating Frosted Selected-Track Preview Card
        val isFav = activeNode.track.id in favorites
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(if (isLight) Color.White.copy(alpha = 0.86f) else Color.White.copy(alpha = 0.06f))
                .border(0.75.dp, borderTint, RoundedCornerShape(20.dp))
                .clickable { onPlayTrack(activeNode.track, radarQueue) }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TrackArtwork(
                track = activeNode.track,
                size = 46.dp,
                cornerRadius = 13.dp
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = activeNode.track.title,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = LiquidColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${activeNode.track.artist} · ${activeNode.matchLabel}",
                    style = MaterialTheme.typography.labelSmall,
                    color = LiquidColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable { onToggleFavorite(activeNode.track.id) },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = "Favorite",
                    tint = if (isFav) Color(0xFFF43F5E) else LiquidColors.TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(ringTint)
                    .clickable { onPlayTrack(activeNode.track, radarQueue) },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Play selected radar track",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        // Signature Slide-to-Listen Pill CTA (inspired by the sleek arrow slider pill)
        SlideToListenPill(
            label = "Slide to Tune In",
            onActivate = { onStartRadarMix(radarQueue) }
        )
    }
}

@Composable
fun SlideToListenPill(
    label: String,
    onActivate: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val isLight = LiquidColors.isLightMode
    val pillBg = if (isLight) Color(0xFF0E141B) else Color(0xFFF4F7FB)
    val pillText = if (isLight) Color.White else Color(0xFF0A141E)
    val knobBg = if (isLight) Color.White else Color(0xFF0E1722)
    val knobIcon = if (isLight) Color(0xFF0E141B) else Color.White

    var dragPx by remember { mutableFloatStateOf(0f) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(CircleShape)
            .background(pillBg)
            .clickable {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onActivate()
            },
        contentAlignment = Alignment.CenterStart
    ) {
        val density = LocalDensity.current
        val pillWidthPx = with(density) { maxWidth.toPx() }
        val knobSizeDp = 42.dp
        val insetPx = with(density) { 5.dp.toPx() }
        val knobSizePx = with(density) { knobSizeDp.toPx() }
        val maxTravel = (pillWidthPx - knobSizePx - insetPx * 2f).coerceAtLeast(1f)

        val animatedOffset by animateFloatAsState(
            targetValue = dragPx.coerceIn(0f, maxTravel),
            animationSpec = spring(
                dampingRatio = 0.82f,
                stiffness = 380f
            ),
            label = "slide_pill_offset"
        )
        val travelFraction = (animatedOffset / maxTravel).coerceIn(0f, 1f)

        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.2.sp
                ),
                color = pillText.copy(alpha = (1f - travelFraction * 0.65f).coerceIn(0.3f, 1f))
            )
        }

        Box(
            modifier = Modifier
                .padding(start = 5.dp)
                .offset { IntOffset(animatedOffset.roundToInt(), 0) }
                .size(knobSizeDp)
                .clip(CircleShape)
                .background(knobBg)
                .pointerInput(maxTravel) {
                    detectHorizontalDragGestures(
                        onHorizontalDrag = { _, delta ->
                            dragPx = (dragPx + delta).coerceIn(0f, maxTravel)
                        },
                        onDragEnd = {
                            if (dragPx >= maxTravel * 0.55f) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onActivate()
                            }
                            dragPx = 0f
                        },
                        onDragCancel = { dragPx = 0f }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = label,
                tint = knobIcon,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
