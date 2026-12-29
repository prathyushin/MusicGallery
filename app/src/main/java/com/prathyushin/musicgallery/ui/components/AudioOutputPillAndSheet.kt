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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.playback.AudioOutputCategory
import com.prathyushin.musicgallery.playback.CastAndDlnaEngine
import com.prathyushin.musicgallery.playback.CastDevice
import com.prathyushin.musicgallery.playback.CastProtocol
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

private fun CastProtocol.icon(): ImageVector = when (this) {
    CastProtocol.DLNA_UPNP -> Icons.Rounded.Tv
    CastProtocol.CHROMECAST_SYSTEM_ROUTE -> Icons.Rounded.Cast
    CastProtocol.EXTERNAL_SPEAKER_BT -> Icons.Rounded.Speaker
}

@Composable
fun AudioOutputPill(
    output: DetectedAudioOutput,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val castState by CastAndDlnaEngine.state.collectAsState()
    val activeCast = castState.activeDevice
    val pillIcon = if (activeCast != null) Icons.Rounded.CastConnected else output.category.icon()
    val pillLabel = if (activeCast != null) "Cast · ${activeCast.name}" else output.displayName
    val isHighlighted = activeCast != null || output.category.isExternal

    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(if (activeCast != null) accentColor.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.12f))
            .border(
                0.75.dp,
                if (activeCast != null) accentColor.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.20f),
                CircleShape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = pillIcon,
            contentDescription = pillLabel,
            tint = if (isHighlighted) accentColor else Color.White.copy(alpha = 0.85f),
            modifier = Modifier.size(15.dp)
        )
        Text(
            text = pillLabel,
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
    onOpenCarMode: (() -> Unit)? = null,
    currentTrack: Track? = null
) {
    val context = LocalContext.current
    val castState by CastAndDlnaEngine.state.collectAsState()
    val onAccent = LiquidColors.contentOnAccent(accentColor)
    val eqPresets = listOf("Flat", "Bass Boost", "Pop", "Rock", "Jazz", "Classical", "Vocal")
    val taggableCategories = listOf(
        AudioOutputCategory.EARBUDS_HEADPHONES,
        AudioOutputCategory.BLUETOOTH_SPEAKER,
        AudioOutputCategory.CAR_AUDIO,
        AudioOutputCategory.WIRED_HEADPHONES,
        AudioOutputCategory.USB_DAC
    )

    LaunchedEffect(Unit) {
        CastAndDlnaEngine.scanDevices(context)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = LiquidColors.SurfaceElevated,
        contentColor = LiquidColors.TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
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
                        imageVector = if (castState.activeDevice != null) Icons.Rounded.CastConnected else output.category.icon(),
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = castState.activeDevice?.name ?: output.displayName,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = LiquidColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = castState.activeDevice?.let {
                            "Casting via ${it.protocol.label}"
                        } ?: "${output.category.label} · ${output.vibeHint}",
                        style = MaterialTheme.typography.bodySmall,
                        color = LiquidColors.TextSecondary
                    )
                }
            }

            // 0. Cast to Speaker / TV (Chromecast, DLNA/UPnP, External Speakers)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(LiquidColors.Surface)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Cast & Wireless Speakers",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = LiquidColors.TextPrimary
                        )
                        Text(
                            text = "Chromecast, DLNA / UPnP TVs & external speakers",
                            style = MaterialTheme.typography.labelSmall,
                            color = LiquidColors.TextSecondary
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(accentColor.copy(alpha = 0.16f))
                                .clickable { CastAndDlnaEngine.openSystemCastSettings(context) }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Cast,
                                    contentDescription = "System Cast",
                                    tint = accentColor,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Chromecast",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = accentColor
                                )
                            }
                        }
                        IconButton(
                            onClick = { CastAndDlnaEngine.scanDevices(context) },
                            modifier = Modifier.size(32.dp)
                        ) {
                            if (castState.isScanning) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = accentColor
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Scan for DLNA and external speakers",
                                    tint = LiquidColors.TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // Active remote session controls
                castState.activeDevice?.let { active ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(accentColor.copy(alpha = 0.12f))
                            .border(0.8.dp, accentColor.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Connected to ${active.name}",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                    color = LiquidColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (castState.remoteTrackTitle.isNotBlank()) {
                                    Text(
                                        text = castState.remoteTrackTitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LiquidColors.TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (active.protocol == CastProtocol.DLNA_UPNP) {
                                    IconButton(
                                        onClick = { CastAndDlnaEngine.toggleRemotePlayPause() },
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (castState.isRemotePlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                            contentDescription = if (castState.isRemotePlaying) "Pause cast" else "Resume cast",
                                            tint = accentColor
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { CastAndDlnaEngine.stopCasting() },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Stop,
                                        contentDescription = "Disconnect cast",
                                        tint = LiquidColors.TextPrimary
                                    )
                                }
                            }
                        }

                        if (active.protocol == CastProtocol.DLNA_UPNP && active.supportsVolume) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.VolumeUp,
                                    contentDescription = null,
                                    tint = LiquidColors.TextSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Slider(
                                    value = castState.remoteVolumePercent / 100f,
                                    onValueChange = { frac ->
                                        CastAndDlnaEngine.setRemoteVolume((frac * 100).toInt())
                                    },
                                    modifier = Modifier.weight(1f),
                                    colors = SliderDefaults.colors(
                                        thumbColor = accentColor,
                                        activeTrackColor = accentColor
                                    )
                                )
                                Text(
                                    text = "${castState.remoteVolumePercent}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LiquidColors.TextSecondary
                                )
                            }
                        }
                    }
                }

                // Discovered devices list
                if (castState.discoveredDevices.isEmpty() && !castState.isScanning) {
                    Text(
                        text = "No DLNA speakers found on Wi-Fi yet. Tap Refresh to scan your LAN or tap Chromecast to open Android Cast.",
                        style = MaterialTheme.typography.labelSmall,
                        color = LiquidColors.TextSecondary
                    )
                } else {
                    castState.discoveredDevices.forEach { device ->
                        CastDeviceRow(
                            device = device,
                            isActive = castState.activeDevice?.id == device.id,
                            accentColor = accentColor,
                            onClick = {
                                if (currentTrack != null) {
                                    CastAndDlnaEngine.castTrack(context, device, currentTrack)
                                } else {
                                    CastAndDlnaEngine.openSystemCastSettings(context)
                                }
                            }
                        )
                    }
                }

                castState.lastError?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFFF8A80)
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

@Composable
private fun CastDeviceRow(
    device: CastDevice,
    isActive: Boolean,
    accentColor: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (isActive) accentColor.copy(alpha = 0.14f) else LiquidColors.SurfaceElevated)
            .border(
                0.8.dp,
                if (isActive) accentColor.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.08f),
                RoundedCornerShape(14.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = if (isActive) Icons.Rounded.CastConnected else device.protocol.icon(),
            contentDescription = device.protocol.label,
            tint = if (isActive) accentColor else LiquidColors.TextPrimary,
            modifier = Modifier.size(20.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = device.name,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = if (isActive) accentColor else LiquidColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val detail = listOfNotNull(
                device.protocol.label,
                device.modelName.takeIf { it.isNotBlank() },
                device.hostAddress.takeIf { it.isNotBlank() }
            ).joinToString(" · ")
            Text(
                text = detail,
                style = MaterialTheme.typography.labelSmall,
                color = LiquidColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = if (isActive) "Active" else "Cast",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = if (isActive) accentColor else LiquidColors.TextSecondary
        )
    }
}
