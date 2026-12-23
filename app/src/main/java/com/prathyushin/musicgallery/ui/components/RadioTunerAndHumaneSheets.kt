package com.prathyushin.musicgallery.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prathyushin.musicgallery.data.ListeningRhythmSummary
import com.prathyushin.musicgallery.data.MoodCheckRating
import com.prathyushin.musicgallery.data.WeeklyMicroRecap
import com.prathyushin.musicgallery.playback.MusicHapticsController
import com.prathyushin.musicgallery.radio.RadioTunerMode
import com.prathyushin.musicgallery.radio.ShuffleAlgorithmMode
import com.prathyushin.musicgallery.ui.LiquidColors

/**
 * Interactive Radio Tuner & Humane Controls Bottom Sheet:
 * - Familiar / Blend / Discovery dial with tactile detents
 * - Fresh Shuffle (Default) vs Pure Random Shuffle
 * - Explicit opt-in "Extend with Hybrid Radio" + Wi-Fi-only guard
 * - 30-day Track Snooze & Exclude from Taste controls
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RadioTunerBottomSheet(
    tunerMode: RadioTunerMode,
    shuffleMode: ShuffleAlgorithmMode,
    extendWithHybridRadio: Boolean,
    wifiOnlyHybrid: Boolean,
    currentTrackTitle: String?,
    currentTrackTasteExcluded: Boolean,
    accentColor: Color,
    onSelectTunerMode: (RadioTunerMode) -> Unit,
    onSelectShuffleMode: (ShuffleAlgorithmMode) -> Unit,
    onToggleExtendHybrid: (Boolean) -> Unit,
    onToggleWifiOnlyHybrid: (Boolean) -> Unit,
    onSnoozeCurrentTrack: (() -> Unit)? = null,
    onToggleExcludeCurrentTrack: ((Boolean) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = if (LiquidColors.isLightMode) Color(0xFFF6F7FA) else Color(0xFF151821)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Rounded.Tune, null, tint = accentColor, modifier = Modifier.size(22.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Radio Tuner",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = LiquidColors.TextPrimary
                    )
                    Text(
                        text = "Steer how familiar or adventurous your queue feels",
                        style = MaterialTheme.typography.bodySmall,
                        color = LiquidColors.TextSecondary
                    )
                }
            }

            // 3-stop Radio Tuner dial (Familiar / Blend / Discovery)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RadioTunerMode.entries.forEach { mode ->
                    val selected = mode == tunerMode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                if (selected) accentColor.copy(alpha = 0.20f)
                                else LiquidColors.GlassBorder.copy(alpha = 0.14f)
                            )
                            .border(
                                width = if (selected) 1.2.dp else 0.75.dp,
                                color = if (selected) accentColor else LiquidColors.GlassBorder,
                                shape = RoundedCornerShape(16.dp)
                            )
                            .clickable {
                                MusicHapticsController.scrubDetent(context, 0.45f)
                                onSelectTunerMode(mode)
                            }
                            .padding(vertical = 12.dp, horizontal = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = mode.label,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (selected) LiquidColors.TextPrimary else LiquidColors.TextSecondary,
                            maxLines = 1
                        )
                    }
                }
            }
            Text(
                text = tunerMode.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = LiquidColors.TextSecondary
            )

            // Shuffle style toggle (Fresh Shuffle vs Pure Random)
            CalmSurfaceCard(shape = RoundedCornerShape(18.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "Fresh Shuffle",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = LiquidColors.TextPrimary
                        )
                        Text(
                            text = "Fewer repeats from the last 3 days — always stays inside your playlist",
                            style = MaterialTheme.typography.bodySmall,
                            color = LiquidColors.TextSecondary
                        )
                    }
                    Switch(
                        checked = shuffleMode == ShuffleAlgorithmMode.FRESH_SHUFFLE,
                        onCheckedChange = { fresh ->
                            MusicHapticsController.confirmAction(view)
                            onSelectShuffleMode(
                                if (fresh) ShuffleAlgorithmMode.FRESH_SHUFFLE else ShuffleAlgorithmMode.PURE_RANDOM
                            )
                        }
                    )
                }
            }

            // Explicit opt-in Hybrid Radio + Wi-Fi guard
            CalmSurfaceCard(shape = RoundedCornerShape(18.dp)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Radio, null, tint = accentColor, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "Extend with Hybrid Radio",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = LiquidColors.TextPrimary
                            )
                            Text(
                                text = "Optionally blend matching online tracks after your queue finishes",
                                style = MaterialTheme.typography.bodySmall,
                                color = LiquidColors.TextSecondary
                            )
                        }
                        Switch(
                            checked = extendWithHybridRadio,
                            onCheckedChange = {
                                MusicHapticsController.confirmAction(view)
                                onToggleExtendHybrid(it)
                            }
                        )
                    }
                    if (extendWithHybridRadio) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = "Wi-Fi only",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = LiquidColors.TextPrimary
                                )
                                Text(
                                    text = "Never stream discovery tracks on mobile data",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LiquidColors.TextSecondary
                                )
                            }
                            Switch(
                                checked = wifiOnlyHybrid,
                                onCheckedChange = onToggleWifiOnlyHybrid
                            )
                        }
                    }
                }
            }

            // Current track agency controls (Snooze 30 days + Exclude from Taste)
            if (currentTrackTitle != null && (onSnoozeCurrentTrack != null || onToggleExcludeCurrentTrack != null)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (onSnoozeCurrentTrack != null) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(LiquidColors.GlassBorder.copy(alpha = 0.14f))
                                .clickable {
                                    MusicHapticsController.rejectAction(view)
                                    onSnoozeCurrentTrack()
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
                        ) {
                            Icon(Icons.Rounded.Snooze, null, tint = accentColor, modifier = Modifier.size(16.dp))
                            Text(
                                text = "Snooze 30 days",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = LiquidColors.TextPrimary,
                                maxLines = 1
                            )
                        }
                    }
                    if (onToggleExcludeCurrentTrack != null) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (currentTrackTasteExcluded) accentColor.copy(alpha = 0.20f)
                                    else LiquidColors.GlassBorder.copy(alpha = 0.14f)
                                )
                                .clickable {
                                    MusicHapticsController.confirmAction(view)
                                    onToggleExcludeCurrentTrack(!currentTrackTasteExcluded)
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
                        ) {
                            Icon(Icons.Rounded.VisibilityOff, null, tint = accentColor, modifier = Modifier.size(16.dp))
                            Text(
                                text = if (currentTrackTasteExcluded) "Excluded from Taste" else "Exclude from Taste",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = LiquidColors.TextPrimary,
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
 * 1-tap "Why this song?" rationale pill for algorithmic transparency.
 */
@Composable
fun WhyThisTrackPill(
    rationale: String,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(accentColor.copy(alpha = 0.14f))
            .border(0.75.dp, accentColor.copy(alpha = 0.35f), CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(Icons.Rounded.Info, null, tint = accentColor, modifier = Modifier.size(14.dp))
        Text(
            text = rationale,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium, fontSize = 11.5.sp),
            color = LiquidColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Day-1 Cold-Start skippable 3-chip "Pick a Starting Vibe" prompt on Home (Hick's Law).
 */
@Composable
fun ColdStartVibePrompt(
    accentColor: Color,
    onPickVibe: (RadioTunerMode) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    CalmSurfaceCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Pick a starting vibe",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = LiquidColors.TextPrimary,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Rounded.Close, "Skip", tint = LiquidColors.TextSecondary, modifier = Modifier.size(16.dp))
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RadioTunerMode.entries.forEach { mode ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(accentColor.copy(alpha = 0.14f))
                            .border(0.75.dp, accentColor.copy(alpha = 0.32f), RoundedCornerShape(14.dp))
                            .clickable { onPickVibe(mode) }
                            .padding(vertical = 10.dp, horizontal = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = mode.label,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = LiquidColors.TextPrimary,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

/**
 * Lightweight, dismissible 1-tap Mood Check triggered at most once every 20 sessions
 * (Meta UTIS perception alignment).
 */
@Composable
fun MoodCheckBanner(
    accentColor: Color,
    onRate: (MoodCheckRating) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    CalmSurfaceCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Did this queue fit your mood?",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = LiquidColors.TextPrimary,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismiss, modifier = Modifier.size(26.dp)) {
                    Icon(Icons.Rounded.Close, "Dismiss", tint = LiquidColors.TextSecondary, modifier = Modifier.size(16.dp))
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MoodCheckRating.entries.forEach { rating ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(accentColor.copy(alpha = 0.14f))
                            .clickable {
                                MusicHapticsController.confirmAction(view)
                                onRate(rating)
                            }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = rating.label,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = LiquidColors.TextPrimary
                        )
                    }
                }
            }
        }
    }
}

/**
 * Compact Weekly Micro-Recap & Opt-In Listening Rhythm card for Stats / Home.
 */
@Composable
fun WeeklyMicroRecapCard(
    recap: WeeklyMicroRecap,
    rhythm: ListeningRhythmSummary,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    CalmSurfaceCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.GraphicEq, null, tint = accentColor, modifier = Modifier.size(18.dp))
                Text(
                    text = recap.topEraLabel,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = accentColor
                )
            }
            Text(
                text = recap.headline,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = LiquidColors.TextPrimary
            )
            recap.curiosityMilestone?.let { milestone ->
                Text(
                    text = milestone,
                    style = MaterialTheme.typography.bodySmall,
                    color = LiquidColors.TextSecondary
                )
            }
            if (rhythm.optInEnabled) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${rhythm.headline} · Quiet rest days protected",
                    style = MaterialTheme.typography.labelSmall,
                    color = LiquidColors.TextSecondary
                )
            }
        }
    }
}
