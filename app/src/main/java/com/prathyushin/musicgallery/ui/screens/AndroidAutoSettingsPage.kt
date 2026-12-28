package com.prathyushin.musicgallery.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.prathyushin.musicgallery.ui.LiquidColors

/**
 * Dedicated Android Auto (Car) & Official Phone Settings disclosure page.
 *
 * Replaces the legacy in-app Notifications menu:
 * - Guides direct-APK users through the 1-time Android Auto "Unknown sources" unlock.
 * - Discloses exactly what works in the car (Local Library, Radio, Podcasts, Voice, Streaming queue).
 * - Routes Notifications & Battery reliability directly to Android's official system settings
 *   with clear disclosures so users can keep car, lock-screen, and Bluetooth playback uninterrupted.
 */
@Composable
internal fun AndroidAutoSettingsPage(
    accentColor: Color,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val isPlayInstall = remember(context) { isPlayStoreInstall(context) }
    var hasAudioPerm by remember(context) { mutableStateOf(hasLocalAudioPermission(context)) }
    val audioPermName = if (Build.VERSION.SDK_INT >= 33) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    val audioPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasAudioPerm = granted
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(LiquidColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 48.dp)
    ) {
        item {
            SettingsPageTopBar(
                title = "Android Auto (Car)",
                subtitle = if (isPlayInstall) {
                    "USB & Wireless ready · Car setup & system disclosures"
                } else {
                    "APK install · 1-time car setup & system disclosures"
                },
                onBack = onBack
            )
        }

        // Section 1: 1-Time Car Setup & Status
        item {
            SettingsGroupCard("Car Setup & Status", accentColor) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatusChip(
                        text = if (isPlayInstall) "Play Store Build" else "Direct APK Build",
                        color = if (isPlayInstall) Color(0xFF10B981) else Color(0xFFF59E0B),
                        modifier = Modifier.weight(1f)
                    )
                    StatusChip(
                        text = if (hasAudioPerm) "Local Audio Ready" else "Audio Perm Needed",
                        color = if (hasAudioPerm) Color(0xFF10B981) else Color(0xFFF59E0B),
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(Modifier.height(10.dp))

                Text(
                    text = if (isPlayInstall) {
                        "Installed from Google Play — plug in USB or connect Wireless Android Auto and Music Gallery appears automatically on your car screen."
                    } else {
                        "Because this build was installed from a direct APK (outside Google Play), Android Auto hides it by default until you unlock Unknown sources once:"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = LiquidColors.TextSecondary
                )

                if (!isPlayInstall) {
                    Spacer(Modifier.height(8.dp))
                    SetupStepRow("1", "Open Android Auto settings on your phone using the button below.")
                    SetupStepRow("2", "Scroll down to Version and tap it 10 times to enable Developer mode.")
                    SetupStepRow("3", "Tap the 3-dot menu (⋮) → Developer settings → turn on Unknown sources.")
                    SetupStepRow("4", "Reconnect USB or Wireless Android Auto — Music Gallery will appear in your car launcher.")
                }

                Spacer(Modifier.height(12.dp))

                ActionShortcutButton(
                    icon = Icons.Rounded.DirectionsCar,
                    title = "Open Android Auto Settings",
                    subtitle = "Launch phone Android Auto settings directly",
                    accentColor = accentColor,
                    onClick = { openAndroidAutoSettings(context) }
                )

                if (!hasAudioPerm) {
                    Spacer(Modifier.height(8.dp))
                    ActionShortcutButton(
                        icon = Icons.Rounded.CheckCircle,
                        title = "Grant Local Music Permission",
                        subtitle = "Required so on-device songs appear in your car (Radio & Podcasts still work online)",
                        accentColor = Color(0xFFF59E0B),
                        onClick = { audioPermLauncher.launch(audioPermName) }
                    )
                }
            }
        }

        // Section 2: Effective Use & Feature Disclosures
        item {
            SettingsGroupCard("What Works in Your Car", accentColor) {
                DisclosureBullet(
                    title = "Local Library, Live Radio & Podcasts",
                    detail = "Browse local songs, albums, artists, playlists, live radio stations, and podcasts with -15s / +30s skip and playback speed controls."
                )
                Spacer(Modifier.height(8.dp))
                DisclosureBullet(
                    title = "Streaming & Imported Playlists",
                    detail = "Start any Streaming World track or imported playlist on your phone and control play/pause, skipping, cover art, and metadata from your car screen or steering wheel."
                )
                Spacer(Modifier.height(8.dp))
                DisclosureBullet(
                    title = "Hands-Free Voice Search",
                    detail = "Use Google Assistant in the car — say \"Hey Google, play [song or artist] on Music Gallery\" without touching your phone."
                )
            }
        }

        // Section 3: Phone Official Settings (Notifications & Battery Disclosure)
        item {
            SettingsGroupCard("Phone Official Settings", accentColor) {
                Row(
                    verticalAlignment = Alignment.Top,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Notifications are managed directly in your phone's official Android settings instead of a duplicate in-app menu. Keep Media Playback notifications enabled so lock-screen, Bluetooth, and Android Auto controls stay visible.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LiquidColors.TextSecondary
                    )
                }

                Spacer(Modifier.height(12.dp))

                ActionShortcutButton(
                    icon = Icons.Rounded.Notifications,
                    title = "Phone Notification Settings",
                    subtitle = "Manage all Music Gallery notification channels in Android Settings",
                    accentColor = Color(0xFF6366F1),
                    onClick = { openSystemNotificationSettings(context) }
                )

                Spacer(Modifier.height(10.dp))

                Text(
                    text = "Tip for uninterrupted drives: If your phone pauses audio when the screen locks, open App Info below → Battery → select Unrestricted.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LiquidColors.TextSecondary
                )

                Spacer(Modifier.height(8.dp))

                ActionShortcutButton(
                    icon = Icons.Rounded.BatteryChargingFull,
                    title = "Battery & App Info Settings",
                    subtitle = "Set Battery to Unrestricted for reliable car & background playback",
                    accentColor = Color(0xFF10B981),
                    onClick = { openAppDetailsSettings(context) }
                )
            }
        }
    }
}

@Composable
private fun StatusChip(
    text: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = color
        )
    }
}

@Composable
private fun SetupStepRow(
    number: String,
    text: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .padding(top = 1.dp)
                .size(20.dp)
                .clip(CircleShape)
                .background(LiquidColors.GlassDarkFill),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = number,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = LiquidColors.TextPrimary
            )
        }
        Spacer(Modifier.width(10.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = LiquidColors.TextPrimary,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun DisclosureBullet(
    title: String,
    detail: String
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            color = LiquidColors.TextPrimary
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = detail,
            style = MaterialTheme.typography.bodySmall,
            color = LiquidColors.TextSecondary
        )
    }
}

@Composable
private fun ActionShortcutButton(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accentColor: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(accentColor.copy(alpha = 0.12f))
            .border(1.dp, accentColor.copy(alpha = 0.30f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accentColor,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = LiquidColors.TextPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = LiquidColors.TextSecondary
            )
        }
        Spacer(Modifier.width(8.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
            contentDescription = null,
            tint = accentColor,
            modifier = Modifier.size(18.dp)
        )
    }
}

internal fun isPlayStoreInstall(context: Context): Boolean {
    return runCatching {
        val installer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            context.packageManager.getInstallSourceInfo(context.packageName).installingPackageName
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getInstallerPackageName(context.packageName)
        }
        installer == "com.android.vending"
    }.getOrDefault(false)
}

internal fun hasLocalAudioPermission(context: Context): Boolean {
    val perm = if (Build.VERSION.SDK_INT >= 33) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }
    return ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
}

private fun openAndroidAutoSettings(context: Context) {
    val launchIntent = context.packageManager
        .getLaunchIntentForPackage("com.google.android.projection.gearhead")
    val target = launchIntent ?: Intent(Settings.ACTION_SETTINGS)
    target.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(target) }
}

private fun openSystemNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val opened = runCatching { context.startActivity(intent); true }.getOrDefault(false)
    if (!opened) {
        openAppDetailsSettings(context)
    }
}

private fun openAppDetailsSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.fromParts("package", context.packageName, null)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}
