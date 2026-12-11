package com.prathyushin.musicgallery.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.ui.LiquidColors
import com.prathyushin.musicgallery.ui.components.LiquidGlassContainer
import kotlinx.coroutines.delay

/**
 * Phase 4 "Crate Rush" — 60-second offline library trivia game generated strictly
 * from the user's own local music library.
 */
@Composable
fun CrateRushScreen(
    tracks: List<Track>,
    accentColor: Color,
    onPlayPreviewTrack: (Track, Long) -> Unit,
    onClose: () -> Unit
) {
    val eligible = remember(tracks) { tracks.distinctBy { it.title.trim().lowercase() } }
    var timeLeftSec by remember { mutableIntStateOf(60) }
    var score by remember { mutableIntStateOf(0) }
    var streak by remember { mutableIntStateOf(0) }
    var roundIndex by remember { mutableIntStateOf(0) }
    var finished by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf<String?>(null) }

    val currentRound = remember(eligible, roundIndex) {
        if (eligible.size < 4) null
        else {
            val shuffled = eligible.shuffled()
            val target = shuffled.first()
            val choices = (listOf(target) + shuffled.drop(1).take(3)).shuffled()
            target to choices
        }
    }

    LaunchedEffect(currentRound, finished) {
        if (!finished && currentRound != null) {
            val target = currentRound.first
            val startMs = (target.durationMs * 0.30).toLong().coerceAtLeast(10_000L)
            onPlayPreviewTrack(target, startMs)
        }
    }

    LaunchedEffect(finished) {
        if (!finished) {
            while (timeLeftSec > 0) {
                delay(1000L)
                timeLeftSec--
            }
            finished = true
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(LiquidColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "CRATE RUSH · 60S QUIZ",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp),
                    color = accentColor
                )
                Text(
                    text = "Name that track from your library",
                    style = MaterialTheme.typography.bodySmall,
                    color = LiquidColors.TextSecondary
                )
            }
            IconButton(onClick = onClose) {
                Icon(Icons.Rounded.Close, "Close Crate Rush", tint = LiquidColors.TextPrimary)
            }
        }

        Spacer(Modifier.height(16.dp))

        if (eligible.size < 4) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "Add at least 4 local songs to play Crate Rush.",
                    color = LiquidColors.TextSecondary,
                    textAlign = TextAlign.Center
                )
            }
            return
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            LiquidGlassContainer(modifier = Modifier.weight(1f), shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("TIME", style = MaterialTheme.typography.labelSmall, color = LiquidColors.TextSecondary)
                    Text("${timeLeftSec}s", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = accentColor)
                }
            }
            LiquidGlassContainer(modifier = Modifier.weight(1f), shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("SCORE", style = MaterialTheme.typography.labelSmall, color = LiquidColors.TextSecondary)
                    Text("$score", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = LiquidColors.TextPrimary)
                }
            }
            LiquidGlassContainer(modifier = Modifier.weight(1f), shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("STREAK", style = MaterialTheme.typography.labelSmall, color = LiquidColors.TextSecondary)
                    Text("${streak}x", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = LiquidColors.CrimsonGlow)
                }
            }
        }

        Spacer(Modifier.height(24.dp))

        if (finished) {
            LiquidGlassContainer(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
                opticalRefraction = true
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("ROUND COMPLETE", style = MaterialTheme.typography.labelMedium, color = accentColor)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "$score pts",
                        style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Bold),
                        color = LiquidColors.TextPrimary
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "You answered $roundIndex rounds from your offline collection.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = LiquidColors.TextSecondary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(20.dp))
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(accentColor)
                            .clickable {
                                timeLeftSec = 60
                                score = 0
                                streak = 0
                                roundIndex = 0
                                feedback = null
                                finished = false
                            }
                            .padding(horizontal = 24.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Replay, null, tint = Color.Black, modifier = Modifier.size(18.dp))
                        Text("Play Again", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                }
            }
        } else if (currentRound != null) {
            val (target, choices) = currentRound
            LiquidGlassContainer(
                modifier = Modifier.size(132.dp),
                shape = CircleShape,
                tint = accentColor.copy(alpha = 0.16f),
                opticalRefraction = true
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.MusicNote, null, tint = accentColor, modifier = Modifier.size(54.dp))
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = feedback ?: "Listen closely — which track is playing?",
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = if (feedback?.startsWith("✓") == true) accentColor else LiquidColors.TextSecondary,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(20.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                choices.forEach { choice ->
                    LiquidGlassContainer(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (choice.id == target.id) {
                                    streak++
                                    score += 100 + (streak - 1) * 25
                                    feedback = "✓ Correct! ${target.title}"
                                } else {
                                    streak = 0
                                    feedback = "✗ That was ${target.title} by ${target.artist}"
                                }
                                roundIndex++
                            },
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
                            Text(
                                text = choice.title,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = LiquidColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = choice.artist,
                                style = MaterialTheme.typography.bodySmall,
                                color = LiquidColors.TextSecondary,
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
