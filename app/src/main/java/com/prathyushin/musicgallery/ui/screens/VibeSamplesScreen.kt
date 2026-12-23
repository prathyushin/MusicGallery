package com.prathyushin.musicgallery.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prathyushin.musicgallery.playback.MusicHapticsController
import com.prathyushin.musicgallery.ui.LiquidColors
import com.prathyushin.musicgallery.ui.components.CalmSurfaceCard
import com.prathyushin.musicgallery.ui.components.WhyThisTrackPill

data class VibeSampleItem(
    val id: String,
    val title: String,
    val artist: String,
    val hookStartMs: Long,
    val durationMs: Long,
    val rationale: String,
    val isLocal: Boolean = true
)

/**
 * VerticalPager 15-second chorus preview feed ("Vibe Samples") that jumps straight to `hookStartMs`,
 * pairs celebratory haptics on saves, and inserts a humane SDT Session Checkpoint every 12 previews
 * ("Saved X songs — Launch a Radio Queue from them?") so browsing converts into intentional listening.
 */
@Composable
fun VibeSamplesScreen(
    samples: List<VibeSampleItem>,
    accentColor: Color,
    onPreviewSample: (VibeSampleItem) -> Unit,
    onSaveSample: (VibeSampleItem) -> Unit,
    onSnoozeSample: (VibeSampleItem) -> Unit,
    onLaunchQueueFromSaved: (List<VibeSampleItem>) -> Unit,
    onOpenRadioTuner: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val savedItems = remember { mutableStateListOf<VibeSampleItem>() }
    var checkpointDismissedAt by remember { mutableStateOf(-1) }

    val pagerState = rememberPagerState(pageCount = { samples.size.coerceAtLeast(1) })

    LaunchedEffect(pagerState.settledPage, samples) {
        val current = samples.getOrNull(pagerState.settledPage) ?: return@LaunchedEffect
        onPreviewSample(current)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        accentColor.copy(alpha = 0.22f),
                        if (LiquidColors.isLightMode) Color(0xFFF3F5FA) else Color(0xFF0C0E14)
                    )
                )
            )
    ) {
        if (samples.isEmpty()) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "No previews ready yet",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = LiquidColors.TextPrimary
                )
                Text(
                    text = "Play a few songs or connect to Wi-Fi to explore quick chorus previews.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LiquidColors.TextSecondary,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            VerticalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                val sample = samples[page]
                val isSaved = savedItems.any { it.id == sample.id }
                val showCheckpoint = page > 0 && (page % 12 == 0) && checkpointDismissedAt != page

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp, vertical = 96.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (showCheckpoint) {
                        CalmSurfaceCard(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(26.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Icon(Icons.Rounded.QueueMusic, null, tint = accentColor, modifier = Modifier.size(36.dp))
                                Text(
                                    text = if (savedItems.isNotEmpty()) {
                                        "Saved ${savedItems.size} ${if (savedItems.size == 1) "song" else "songs"} — Launch a Radio Queue?"
                                    } else {
                                        "Ready to dive into full songs?"
                                    },
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = LiquidColors.TextPrimary,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = "Take a natural break from previews and turn your favorites into a continuous listening session.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LiquidColors.TextSecondary,
                                    textAlign = TextAlign.Center
                                )
                                if (savedItems.isNotEmpty()) {
                                    Button(
                                        onClick = {
                                            MusicHapticsController.celebratePeakMoment(context)
                                            onLaunchQueueFromSaved(savedItems.toList())
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                                        shape = RoundedCornerShape(16.dp)
                                    ) {
                                        Text("Launch Radio Queue", color = Color.Black, fontWeight = FontWeight.Bold)
                                    }
                                }
                                Text(
                                    text = "Keep exploring previews",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = accentColor,
                                    modifier = Modifier
                                        .clickable { checkpointDismissedAt = page }
                                        .padding(8.dp)
                                )
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            WhyThisTrackPill(
                                rationale = sample.rationale,
                                accentColor = accentColor,
                                onClick = onOpenRadioTuner
                            )

                            Box(
                                modifier = Modifier
                                    .size(210.dp)
                                    .clip(RoundedCornerShape(32.dp))
                                    .background(accentColor.copy(alpha = 0.18f))
                                    .border(1.dp, accentColor.copy(alpha = 0.42f), RoundedCornerShape(32.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.PlayArrow,
                                    contentDescription = "Previewing chorus",
                                    tint = accentColor,
                                    modifier = Modifier.size(64.dp)
                                )
                            }

                            Text(
                                text = sample.title,
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                color = LiquidColors.TextPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = sample.artist,
                                style = MaterialTheme.typography.bodyMedium,
                                color = LiquidColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            Spacer(Modifier.height(8.dp))

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = {
                                        MusicHapticsController.rejectAction(view)
                                        onSnoozeSample(sample)
                                    },
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(CircleShape)
                                        .background(LiquidColors.GlassBorder.copy(alpha = 0.18f))
                                ) {
                                    Icon(Icons.Rounded.Snooze, "Snooze 30 days", tint = LiquidColors.TextPrimary)
                                }

                                IconButton(
                                    onClick = {
                                        if (!isSaved) {
                                            savedItems.add(sample)
                                            MusicHapticsController.celebratePeakMoment(context)
                                            onSaveSample(sample)
                                        }
                                    },
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(CircleShape)
                                        .background(if (isSaved) accentColor else accentColor.copy(alpha = 0.22f))
                                ) {
                                    Icon(
                                        if (isSaved) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                        contentDescription = "Save song",
                                        tint = if (isSaved) Color.Black else accentColor,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }

                                IconButton(
                                    onClick = {
                                        MusicHapticsController.confirmAction(view)
                                        onOpenRadioTuner()
                                    },
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(CircleShape)
                                        .background(LiquidColors.GlassBorder.copy(alpha = 0.18f))
                                ) {
                                    Icon(Icons.Rounded.Tune, "Radio Tuner", tint = LiquidColors.TextPrimary)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Top overlay bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = LiquidColors.TextPrimary)
            }
            Text(
                text = "Vibe Samples",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = 18.sp),
                color = LiquidColors.TextPrimary,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onOpenRadioTuner) {
                Icon(Icons.Rounded.Tune, "Radio Tuner", tint = accentColor)
            }
        }
    }
}
