package com.prathyushin.musicgallery.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prathyushin.musicgallery.playback.AudioOutputCategory
import com.prathyushin.musicgallery.playback.DetectedAudioOutput
import com.prathyushin.musicgallery.playback.DeviceAudioProfile
import com.prathyushin.musicgallery.ui.LiquidColors

fun AudioOutputCategory.icon(): ImageVector = when (this) {
    AudioOutputCategory.EARBUDS_HEADPHONES,
    AudioOutputCategory.WIRED_HEADPHONES -> Icons.Rounded.Headphones
    AudioOutputCategory.BLUETOOTH_SPEAKER -> Icons.Rounded.Speaker
    AudioOutputCategory.CAR_AUDIO -> Icons.Rounded.DirectionsCar
    AudioOutputCategory.USB_DAC -> Icons.Rounded.Usb
    AudioOutputCategory.PHONE_SPEAKER -> Icons.Rounded.VolumeUp
}

@Composable
fun AudioOutputPill(
    output: DetectedAudioOutput,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.12f))
            .border(0.75.dp, Color.White.copy(alpha = 0.20f), CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = output.category.icon(),
            contentDescription = output.displayName,
            tint = if (output.category.isExternal) accentColor else Color.White.copy(alpha = 0.85f),
            modifier = Modifier.size(15.dp)
        )
        Text(
            text = output.displayName,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = Color.White.copy(alpha = 0.92f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AudioOutputProfileSheet(
    output: DetectedAudioOutput,
    profile: DeviceAudioProfile,
    accentColor: Color,
    onDismiss: () -> Unit,
    onSelectCategory: (AudioOutputCategory) -> Unit,
    onSelectEqPreset: (String) -> Unit,
    onToggleAutoResume: (Boolean) -> Unit,
    onOpenCarMode: (() -> Unit)? = null
) {
    val onAccent = LiquidColors.contentOnAccent(accentColor)
    val eqPresets = listOf("Flat", "Bass Boost", "Pop", "Rock", "Jazz", "Classical", "Vocal")
    val taggableCategories = listOf(
        AudioOutputCategory.EARBUDS_HEADPHONES,
        AudioOutputCategory.BLUETOOTH_SPEAKER,
        AudioOutputCategory.CAR_AUDIO,
        AudioOutputCategory.WIRED_HEADPHONES,
        AudioOutputCategory.USB_DAC
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = LiquidColors.SurfaceElevated,
        contentColor = LiquidColors.TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = output.category.icon(),
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = output.displayName,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = LiquidColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${output.category.label} · ${output.vibeHint}",
                        style = MaterialTheme.typography.bodySmall,
                        color = LiquidColors.TextSecondary
                    )
                }
            }

            if (output.category == AudioOutputCategory.CAR_AUDIO && onOpenCarMode != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(accentColor)
                        .clickable {
                            onDismiss()
                            onOpenCarMode()
                        }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Rounded.DirectionsCar, null, tint = onAccent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Open Car Mode",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = onAccent
                    )
                }
            }

            // 1. Device Type Tagging (saved locally per device)
            if (output.category.isExternal) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Identify this device as",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = LiquidColors.TextPrimary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        taggableCategories.forEach { cat ->
                            val selected = output.category == cat
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (selected) accentColor else LiquidColors.Surface)
                                    .border(
                                        0.8.dp,
                                        if (selected) Color.Transparent else LiquidColors.TextSecondary.copy(alpha = 0.25f),
                                        CircleShape
                                    )
                                    .clickable { onSelectCategory(cat) }
                                    .padding(horizontal = 14.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = cat.label,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (selected) onAccent else LiquidColors.TextPrimary
                                )
                            }
                        }
                    }
                }
            }

            // 2. Per-Device Sound / EQ Profile Memory
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Saved Sound Profile for ${output.displayName}",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = LiquidColors.TextPrimary
                )
                val activeEq = profile.eqPresetName ?: output.category.defaultEqPreset
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    eqPresets.forEach { preset ->
                        val selected = activeEq.equals(preset, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (selected) accentColor else LiquidColors.Surface)
                                .border(
                                    0.8.dp,
                                    if (selected) Color.Transparent else LiquidColors.TextSecondary.copy(alpha = 0.25f),
                                    CircleShape
                                )
                                .clickable { onSelectEqPreset(preset) }
                                .padding(horizontal = 14.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = preset,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = if (selected) onAccent else LiquidColors.TextPrimary
                            )
                        }
                    }
                }
            }

            // 3. Per-Device Auto-Resume on Reconnect
            if (output.category.isExternal) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(LiquidColors.Surface)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Auto-resume on connect",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = LiquidColors.TextPrimary
                        )
                        Text(
                            text = "Resume paused music automatically when ${output.displayName} connects",
                            style = MaterialTheme.typography.labelSmall,
                            color = LiquidColors.TextSecondary
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Switch(
                        checked = profile.autoResumeOnConnect,
                        onCheckedChange = onToggleAutoResume,
                        colors = SwitchDefaults.colors(checkedTrackColor = accentColor)
                    )
                }
            }
        }
    }
}
