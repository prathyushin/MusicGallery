package com.prathyushin.musicgallery.ui.screens

import android.Manifest
import android.content.Intent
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
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PlayArrow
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.prathyushin.musicgallery.data.ListeningNotificationScheduler
import com.prathyushin.musicgallery.data.MusicGalleryNotificationCenter
import com.prathyushin.musicgallery.data.NotificationPreferences
import com.prathyushin.musicgallery.data.SessionStore
import com.prathyushin.musicgallery.ui.LiquidColors
import com.prathyushin.musicgallery.ui.components.CalmSurfaceCard

/**
 * Dedicated Notification Settings page for Music Gallery's Listening Companion (P1).
 *
 * - Explicit master opt-in (OFF by default) with plain-language on-device explanation.
 * - Contextual Android 13+ POST_NOTIFICATIONS request only when user enables Smart Suggestions.
 * - Category switches, Very Quiet (1/week) vs Occasional (2/week) frequency, Quiet Hours,
 *   7-day Pause, and a direct shortcut to Android's system notification channel settings.
 */
@Composable
internal fun NotificationSettingsPage(
    accentColor: Color,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val store = remember(context) { SessionStore(context.applicationContext) }
    var prefs by remember { mutableStateOf(MusicGalleryNotificationCenter.loadPreferences(context)) }
    var hasPermission by remember {
        mutableStateOf(MusicGalleryNotificationCenter.hasNotificationPermission(context))
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
        if (granted && prefs.smartSuggestionsEnabled) {
            ListeningNotificationScheduler.scheduleNext(context)
        } else if (!granted) {
            ListeningNotificationScheduler.cancel(context)
        }
    }

    fun persistPrefs(updated: NotificationPreferences) {
        prefs = updated
        MusicGalleryNotificationCenter.savePreferences(context, updated)
    }

    val nowMs = System.currentTimeMillis()
    val isPaused = prefs.isPaused(nowMs)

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
                title = "Notifications",
                subtitle = "Quiet by default · Calculated on this device",
                onBack = onBack
            )
        }

        // Section 1: Master Opt-In
        item {
            SettingsGroupCard("Smart Listening Suggestions", accentColor) {
                Text(
                    text = "Music Gallery can occasionally surface a track worth rediscovering or a meaningful listening recap. These suggestions are calculated on this device and are optional. You choose the categories and quiet hours.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LiquidColors.TextSecondary
                )
                Spacer(Modifier.height(6.dp))
                ToggleRow(
                    label = "Enable smart suggestions",
                    checked = prefs.smartSuggestionsEnabled,
                    onCheckedChange = { enabled ->
                        val updated = prefs.copy(
                            smartSuggestionsEnabled = enabled,
                            pausedUntilMs = if (enabled) 0L else prefs.pausedUntilMs
                        )
                        persistPrefs(updated)
                        if (enabled) {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                !MusicGalleryNotificationCenter.hasNotificationPermission(context)
                            ) {
                                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                ListeningNotificationScheduler.scheduleNext(context)
                            }
                        } else {
                            ListeningNotificationScheduler.cancel(context)
                            MusicGalleryNotificationCenter.cancelActiveSmartSuggestions(context)
                        }
                    }
                )
                Text(
                    text = if (prefs.smartSuggestionsEnabled) {
                        if (isPaused) "Paused for 7 days · No background alarms scheduled"
                        else "On · Up to ${prefs.weeklyProactiveBudget}/week during active hours"
                    } else {
                        "Off · No background suggestion alarms scheduled"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (prefs.smartSuggestionsEnabled) accentColor else LiquidColors.TextSecondary
                )
                if (prefs.smartSuggestionsEnabled && !hasPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Android notification permission is currently off. Tap Open Android notification channels below if you want to allow them.",
                        style = MaterialTheme.typography.labelSmall,
                        color = accentColor
                    )
                }
            }
        }

        // Section 2 & 3: Categories, Frequency & Quiet Hours (only shown when master toggle is ON)
        if (prefs.smartSuggestionsEnabled) {
        item {
            SettingsGroupCard("Suggestion Categories & Frequency", accentColor) {
                ToggleRow(
                    label = "Rediscover favourites",
                    checked = prefs.rediscoveryEnabled,
                    onCheckedChange = { persistPrefs(prefs.copy(rediscoveryEnabled = it)) }
                )
                ToggleRow(
                    label = "Weekly listening recap",
                    checked = prefs.listeningInsightsEnabled,
                    onCheckedChange = { persistPrefs(prefs.copy(listeningInsightsEnabled = it)) }
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Maximum frequency",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = LiquidColors.TextPrimary
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FrequencyOptionPill(
                        label = "Very quiet (1/week)",
                        selected = prefs.weeklyProactiveBudget == 1,
                        accentColor = accentColor,
                        modifier = Modifier.weight(1f),
                        onClick = { persistPrefs(prefs.copy(weeklyProactiveBudget = 1)) }
                    )
                    FrequencyOptionPill(
                        label = "Occasional (2/week)",
                        selected = prefs.weeklyProactiveBudget != 1,
                        accentColor = accentColor,
                        modifier = Modifier.weight(1f),
                        onClick = { persistPrefs(prefs.copy(weeklyProactiveBudget = 2)) }
                    )
                }
                Spacer(Modifier.height(8.dp))
                CalmSurfaceCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .clickable {
                            val nextPausedUntil = if (isPaused) {
                                0L
                            } else {
                                System.currentTimeMillis() + 7L * 24L * 3600L * 1000L
                            }
                            persistPrefs(prefs.copy(pausedUntilMs = nextPausedUntil))
                            if (nextPausedUntil > 0L) {
                                ListeningNotificationScheduler.cancel(context)
                            } else if (prefs.smartSuggestionsEnabled) {
                                ListeningNotificationScheduler.scheduleNext(context)
                            }
                        },
                    shape = CircleShape
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.NotificationsOff,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (isPaused) "Resume suggestions now" else "Pause suggestions for 7 days",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = accentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Section 3: Quiet Hours
        item {
            SettingsGroupCard("Quiet Hours", accentColor) {
                ToggleRow(
                    label = "Respect quiet hours",
                    checked = prefs.quietHoursEnabled,
                    onCheckedChange = { persistPrefs(prefs.copy(quietHoursEnabled = it)) }
                )
                AboutMetaRow(
                    "Quiet Window",
                    "${formatHourLabel(prefs.quietStartHour)} – ${formatHourLabel(prefs.quietEndHour)}"
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FrequencyOptionPill(
                        label = "22:00 – 08:00",
                        selected = prefs.quietStartHour == 22 && prefs.quietEndHour == 8,
                        accentColor = accentColor,
                        modifier = Modifier.weight(1f),
                        onClick = { persistPrefs(prefs.copy(quietStartHour = 22, quietEndHour = 8)) }
                    )
                    FrequencyOptionPill(
                        label = "21:00 – 09:00",
                        selected = prefs.quietStartHour == 21 && prefs.quietEndHour == 9,
                        accentColor = accentColor,
                        modifier = Modifier.weight(1f),
                        onClick = { persistPrefs(prefs.copy(quietStartHour = 21, quietEndHour = 9)) }
                    )
                }
            }
        }

        }

        // Section 4: Operational Notices & Android Channel Settings
        item {
            SettingsGroupCard("Downloads, Updates & System Channels", accentColor) {
                ToggleRow(
                    label = "Download & library updates",
                    checked = prefs.downloadsEnabled,
                    onCheckedChange = { persistPrefs(prefs.copy(downloadsEnabled = it)) }
                )
                ToggleRow(
                    label = "App updates",
                    checked = prefs.appUpdatesEnabled,
                    onCheckedChange = { persistPrefs(prefs.copy(appUpdatesEnabled = it)) }
                )
                Spacer(Modifier.height(8.dp))
                CalmSurfaceCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .clickable {
                            val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            runCatching { context.startActivity(intent) }
                        },
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Open Android notification channels",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = LiquidColors.TextPrimary
                        )
                        Icon(
                            imageVector = Icons.Rounded.OpenInNew,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FrequencyOptionPill(
    label: String,
    selected: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(38.dp)
            .clip(CircleShape)
            .background(if (selected) accentColor.copy(alpha = 0.18f) else LiquidColors.SurfaceElevated)
            .border(
                width = 0.85.dp,
                color = if (selected) accentColor.copy(alpha = 0.55f) else LiquidColors.GlassBorder,
                shape = CircleShape
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = if (selected) accentColor else LiquidColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun formatHourLabel(hour: Int): String = "%02d:00".format(hour.coerceIn(0, 23))
