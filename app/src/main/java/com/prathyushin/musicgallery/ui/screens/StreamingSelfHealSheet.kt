package com.prathyushin.musicgallery.ui.screens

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.prathyushin.musicgallery.ui.LiquidColors
import com.prathyushin.musicgallery.webshield.CheckStatus
import com.prathyushin.musicgallery.webshield.SelfHealReport
import com.prathyushin.musicgallery.webshield.StreamingIssueType
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StreamingSelfHealSheet(
    accentColor: Color,
    onDismiss: () -> Unit,
    onRunSelfHeal: suspend (StreamingIssueType) -> SelfHealReport
) {
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedIssue by remember { mutableStateOf(StreamingIssueType.WONT_PLAY) }
    var running by remember { mutableStateOf(false) }
    var report by remember { mutableStateOf<SelfHealReport?>(null) }

    fun triggerHeal(issue: StreamingIssueType) {
        if (running) return
        selectedIssue = issue
        running = true
        scope.launch {
            report = onRunSelfHeal(issue)
            running = false
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = LiquidColors.SurfaceElevated
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Report & Auto-Fix Streaming",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = LiquidColors.TextPrimary
                    )
                    Text(
                        text = "On-device self-healing engine · 100% private",
                        style = MaterialTheme.typography.labelSmall,
                        color = accentColor
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = LiquidColors.TextSecondary)
                }
            }

            Text(
                text = "Select what went wrong. The playback engine will inspect the exact root cause and automatically repair it locally on your device.",
                style = MaterialTheme.typography.bodySmall,
                color = LiquidColors.TextSecondary
            )

            // Issue Type Selector
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                StreamingIssueType.entries.forEach { issue ->
                    val isSelected = issue == selectedIssue
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(15.dp))
                            .background(if (isSelected) accentColor.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.05f))
                            .border(
                                width = if (isSelected) 1.dp else 0.7.dp,
                                color = if (isSelected) accentColor.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.10f),
                                shape = RoundedCornerShape(15.dp)
                            )
                            .clickable(enabled = !running) { selectedIssue = issue }
                            .padding(horizontal = 13.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(if (isSelected) accentColor else Color.White.copy(alpha = 0.10f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Build,
                                contentDescription = null,
                                tint = if (isSelected) Color.White else LiquidColors.TextSecondary,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = issue.label,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = LiquidColors.TextPrimary
                            )
                            Text(
                                text = issue.hint,
                                style = MaterialTheme.typography.labelSmall,
                                color = LiquidColors.TextSecondary
                            )
                        }
                    }
                }
            }

            // Run Auto-Diagnose & Fix Button
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (!running) accentColor else accentColor.copy(alpha = 0.45f))
                    .clickable(enabled = !running) { triggerHeal(selectedIssue) }
                    .padding(vertical = 13.dp),
                contentAlignment = Alignment.Center
            ) {
                if (running) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Text(
                            text = "Diagnosing root cause & repairing…",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = Color.White
                        )
                    }
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.AutoFixHigh, null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Text(
                            text = "Diagnose & Auto-Fix Now",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = Color.White
                        )
                    }
                }
            }

            // Live Diagnosis & Resolution Report
            report?.let { res ->
                val bannerColor = when (res.overallStatus) {
                    CheckStatus.FIXED, CheckStatus.HEALTHY -> Color(0xFF10B981)
                    CheckStatus.ACTION_NEEDED -> Color(0xFFF59E0B)
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(bannerColor.copy(alpha = 0.13f))
                        .border(0.8.dp, bannerColor.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (res.overallStatus == CheckStatus.ACTION_NEEDED) {
                                Icons.Rounded.Warning
                            } else {
                                Icons.Rounded.CheckCircle
                            },
                            contentDescription = null,
                            tint = bannerColor,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = res.summary,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = LiquidColors.TextPrimary
                        )
                    }

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(res.checks, key = { it.title }) { chk ->
                            val badgeColor = when (chk.status) {
                                CheckStatus.FIXED -> Color(0xFF10B981)
                                CheckStatus.HEALTHY -> Color(0xFF0EA5E9)
                                CheckStatus.ACTION_NEEDED -> Color(0xFFF59E0B)
                            }
                            val badgeLabel = when (chk.status) {
                                CheckStatus.FIXED -> "FIXED"
                                CheckStatus.HEALTHY -> "OK"
                                CheckStatus.ACTION_NEEDED -> "CHECK"
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color.Black.copy(alpha = 0.18f))
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = chk.title,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = LiquidColors.TextPrimary
                                    )
                                    Text(
                                        text = badgeLabel,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = badgeColor
                                    )
                                }
                                Text(
                                    text = "Cause: ${chk.rootCause}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LiquidColors.TextSecondary
                                )
                                Text(
                                    text = "Action: ${chk.actionTaken}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LiquidColors.TextPrimary.copy(alpha = 0.9f)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(6.dp))
        }
    }
}
