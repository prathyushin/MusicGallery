package com.prathyushin.musicgallery.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.prathyushin.musicgallery.MainActivity
import com.prathyushin.musicgallery.R
import java.util.Calendar

/**
 * Unified local notification delivery adapter for Music Gallery.
 *
 * - Registers independent Android notification channels (never touching Media3's
 *   `music_gallery_playback` channel).
 * - Uses a dedicated low-importance, silent channel (`mg_smart_suggestions_v2`) for all
 *   proactive smart suggestions so existing installs migrate away from the older
 *   default-importance `mg_listening_cues` channel.
 * - Proactive notifications can ONLY be delivered via [deliverReservedProactiveNotification],
 *   invoked exclusively by [NotificationCoordinator] after reservation in [NotificationEventLedger].
 */
object MusicGalleryNotificationCenter {
    private const val PREFS_NAME = "music_gallery_notification_center"
    private const val KEY_REDISCOVERY = "cat_rediscovery"
    private const val KEY_NEW_MUSIC = "cat_new_music"
    private const val KEY_RECS = "cat_recommendations"
    private const val KEY_WEATHER = "cat_weather_suggestions"
    private const val KEY_UPDATES = "cat_app_updates"
    private const val KEY_DOWNLOADS = "cat_downloads"
    private const val KEY_INSIGHTS = "cat_listening_insights"
    private const val KEY_ANNOUNCEMENTS = "cat_announcements"
    private const val KEY_QUIET_ENABLED = "quiet_hours_enabled"
    private const val KEY_QUIET_START = "quiet_start_hour"
    private const val KEY_QUIET_END = "quiet_end_hour"
    private const val KEY_HISTORY_PREFIX = "history_"
    private const val KEY_LAST_SCAN_NOTIF_MS = "last_library_scan_notif_ms"
    private const val KEY_LAST_SCAN_COUNT = "last_library_scan_count"

    const val EXTRA_NOTIF_ACTION = "mg_notif_deep_link_action"
    const val EXTRA_NOTIF_ACTION_KIND = "mg_notif_action_kind"
    const val EXTRA_NOTIF_TARGET_ID = "mg_notif_target_id"
    const val EXTRA_NOTIF_EVENT_ID = "mg_notif_event_id"
    const val EXTRA_NOTIF_CANDIDATE_KEY = "mg_notif_candidate_key"
    const val EXTRA_NOTIF_ID = "mg_notif_id"

    const val ACTION_PLAY_DAYLIST = "PLAY_DAYLIST"
    const val ACTION_RESUME_LAST = "RESUME_LAST"
    const val ACTION_SURPRISE_ME = "SURPRISE_ME"
    const val ACTION_OPEN_STATS = "OPEN_STATS"
    const val ACTION_OPEN_EXPLORE = "OPEN_EXPLORE"

    const val ACTION_NOTIF_DISMISSED = "com.prathyushin.musicgallery.ACTION_NOTIF_DISMISSED"
    const val ACTION_NOTIF_NOT_INTERESTED = "com.prathyushin.musicgallery.ACTION_NOTIF_NOT_INTERESTED"

    const val CHANNEL_SMART_SUGGESTIONS_ID = "mg_smart_suggestions_v2"
    private const val ID_DOWNLOAD = 6301
    private const val ID_LIBRARY_SCAN = 6302
    private const val LIBRARY_SCAN_DEDUPE_MS = 10L * 60L * 1000L

    fun loadPreferences(context: Context): NotificationPreferences {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val store = SessionStore(context.applicationContext)
        return NotificationPreferences(
            smartSuggestionsEnabled = store.isSmartRemindersEnabled(),
            rediscoveryEnabled = prefs.getBoolean(KEY_REDISCOVERY, true),
            newMusicEnabled = prefs.getBoolean(KEY_NEW_MUSIC, true),
            recommendationsEnabled = prefs.getBoolean(KEY_RECS, false),
            weatherSuggestionsEnabled = prefs.getBoolean(KEY_WEATHER, false),
            appUpdatesEnabled = prefs.getBoolean(KEY_UPDATES, true),
            downloadsEnabled = prefs.getBoolean(KEY_DOWNLOADS, true),
            listeningInsightsEnabled = prefs.getBoolean(KEY_INSIGHTS, true),
            announcementsEnabled = prefs.getBoolean(KEY_ANNOUNCEMENTS, true),
            quietHoursEnabled = prefs.getBoolean(KEY_QUIET_ENABLED, true),
            quietStartHour = prefs.getInt(KEY_QUIET_START, 22),
            quietEndHour = prefs.getInt(KEY_QUIET_END, 8),
            weeklyProactiveBudget = store.getSmartSuggestionsWeeklyBudget(),
            pausedUntilMs = store.getSmartSuggestionsPausedUntilMs()
        )
    }

    fun savePreferences(context: Context, prefsValue: NotificationPreferences) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_REDISCOVERY, prefsValue.rediscoveryEnabled)
            .putBoolean(KEY_NEW_MUSIC, prefsValue.newMusicEnabled)
            .putBoolean(KEY_RECS, prefsValue.recommendationsEnabled)
            .putBoolean(KEY_WEATHER, prefsValue.weatherSuggestionsEnabled)
            .putBoolean(KEY_UPDATES, prefsValue.appUpdatesEnabled)
            .putBoolean(KEY_DOWNLOADS, prefsValue.downloadsEnabled)
            .putBoolean(KEY_INSIGHTS, prefsValue.listeningInsightsEnabled)
            .putBoolean(KEY_ANNOUNCEMENTS, prefsValue.announcementsEnabled)
            .putBoolean(KEY_QUIET_ENABLED, prefsValue.quietHoursEnabled)
            .putInt(KEY_QUIET_START, prefsValue.quietStartHour.coerceIn(0, 23))
            .putInt(KEY_QUIET_END, prefsValue.quietEndHour.coerceIn(0, 23))
            .apply()
        val store = SessionStore(context.applicationContext)
        store.setSmartRemindersEnabled(prefsValue.smartSuggestionsEnabled)
        if (!prefsValue.smartSuggestionsEnabled) {
            store.saveDailyReminderHour(null)
        }
        store.setSmartSuggestionsWeeklyBudget(prefsValue.weeklyProactiveBudget)
        store.setSmartSuggestionsPausedUntilMs(prefsValue.pausedUntilMs)
    }

    fun cancelActiveSmartSuggestions(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        runCatching {
            manager.activeNotifications
                .filter { it.notification.channelId == CHANNEL_SMART_SUGGESTIONS_ID }
                .forEach { manager.cancel(it.tag, it.id) }
        }
    }

    fun ensureAllChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        // Create low-importance, silent Smart Listening Suggestions channel (v2)
        if (manager.getNotificationChannel(CHANNEL_SMART_SUGGESTIONS_ID) == null) {
            val smartChannel = NotificationChannel(
                CHANNEL_SMART_SUGGESTIONS_ID,
                "Smart listening suggestions",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Optional, low-frequency rediscovery and listening recaps calculated on this device"
                setSound(null, null)
                enableVibration(false)
                enableLights(false)
            }
            manager.createNotificationChannel(smartChannel)
        }

        // Create operational / update channels cleanly (deduplicated by channelId)
        val seenIds = mutableSetOf(CHANNEL_SMART_SUGGESTIONS_ID)
        NotificationCategory.entries.forEach { category ->
            if (!seenIds.add(category.channelId)) return@forEach
            if (manager.getNotificationChannel(category.channelId) == null) {
                val importance = when (category) {
                    NotificationCategory.DOWNLOADS,
                    NotificationCategory.APP_UPDATES -> NotificationManager.IMPORTANCE_DEFAULT
                    else -> NotificationManager.IMPORTANCE_LOW
                }
                val channel = NotificationChannel(
                    category.channelId,
                    category.channelName,
                    importance
                ).apply {
                    description = category.channelDescription
                    if (importance == NotificationManager.IMPORTANCE_LOW) {
                        setSound(null, null)
                        enableVibration(false)
                    }
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    /**
     * Operational/update delivery gate (downloads and app updates).
     * Proactive categories must go through [NotificationCoordinator].
     */
    fun canDeliver(
        context: Context,
        category: NotificationCategory,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (!hasNotificationPermission(context)) return false
        val prefs = loadPreferences(context)
        val history = loadDeliveryHistory(context, category)
        val localHour = Calendar.getInstance().apply { timeInMillis = nowMs }.get(Calendar.HOUR_OF_DAY)
        return NotificationPolicyEngine.evaluate(
            category = category,
            prefs = prefs,
            recentDeliveryTimestampsMs = history,
            nowMs = nowMs,
            localHour = localHour
        ) == NotificationBlockReason.ALLOWED
    }

    fun recordDelivery(
        context: Context,
        category: NotificationCategory,
        nowMs: Long = System.currentTimeMillis()
    ) {
        val existing = loadDeliveryHistory(context, category)
        val retentionCutoff = nowMs - (35L * 24L * 3600L * 1000L)
        val updated = (existing.filter { it >= retentionCutoff } + nowMs).takeLast(20)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_HISTORY_PREFIX + category.name, updated.joinToString(","))
            .apply()
    }

    private fun loadDeliveryHistory(context: Context, category: NotificationCategory): List<Long> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_HISTORY_PREFIX + category.name, "")
            .orEmpty()
        if (raw.isBlank()) return emptyList()
        return raw.split(",").mapNotNull { it.trim().toLongOrNull() }
    }

    fun notifyDownloadCompleted(context: Context, trackTitle: String, detail: String): Boolean {
        return postOperationalNotification(
            context = context,
            category = NotificationCategory.DOWNLOADS,
            notificationId = ID_DOWNLOAD,
            title = "Download complete",
            message = "$trackTitle · $detail"
        )
    }

    fun notifyDownloadFailed(context: Context, trackTitle: String, reason: String): Boolean {
        return postOperationalNotification(
            context = context,
            category = NotificationCategory.DOWNLOADS,
            notificationId = ID_DOWNLOAD,
            title = "Download failed",
            message = "Couldn't save $trackTitle ($reason)"
        )
    }

    fun notifyLibraryScanCompleted(context: Context, newTracksAdded: Int, totalTracks: Int): Boolean {
        if (newTracksAdded <= 0) return false
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val nowMs = System.currentTimeMillis()
        val lastScanMs = prefs.getLong(KEY_LAST_SCAN_NOTIF_MS, 0L)
        val lastCount = prefs.getInt(KEY_LAST_SCAN_COUNT, -1)
        if ((nowMs - lastScanMs) in 0L until LIBRARY_SCAN_DEDUPE_MS && lastCount == newTracksAdded) {
            return false
        }
        val noun = if (newTracksAdded == 1) "track" else "tracks"
        val posted = postOperationalNotification(
            context = context,
            category = NotificationCategory.DOWNLOADS,
            notificationId = ID_LIBRARY_SCAN,
            title = "Library updated",
            message = "Added $newTracksAdded new $noun ($totalTracks total in your library)."
        )
        if (posted) {
            prefs.edit()
                .putLong(KEY_LAST_SCAN_NOTIF_MS, nowMs)
                .putInt(KEY_LAST_SCAN_COUNT, newTracksAdded)
                .apply()
        }
        return posted
    }

    /**
     * Records an explicit OPENED transition when the user taps a proactive notification deep link.
     */
    fun recordNotificationOpened(context: Context, eventId: Long, candidateKey: String? = null) {
        val nowMs = System.currentTimeMillis()
        runCatching {
            val db = MusicGalleryDatabase(context.applicationContext)
            val ledger = NotificationEventLedger { db.writableDatabase }
            if (eventId > 0L) {
                ledger.recordStateTransition(eventId, NotificationEventState.OPENED, nowMs)
            } else if (!candidateKey.isNullOrBlank()) {
                ledger.recordStateTransitionByCandidate(candidateKey, NotificationEventState.OPENED, nowMs)
            }
        }
    }

    /**
     * Internal delivery boundary invoked ONLY by [NotificationCoordinator] after atomic
     * reservation in [NotificationEventLedger]. Not publicly callable to prevent policy bypasses.
     */
    internal fun deliverReservedProactiveNotification(
        context: Context,
        candidate: ProactiveNotificationCandidate,
        eventId: Long,
        notificationId: Int
    ): Boolean {
        if (!hasNotificationPermission(context)) return false
        ensureAllChannels(context)

        val contentIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_NOTIF_ACTION, candidate.actionPayload.legacyDeepLinkAction)
            putExtra(EXTRA_NOTIF_ACTION_KIND, candidate.actionPayload.actionKind)
            putExtra(EXTRA_NOTIF_TARGET_ID, candidate.actionPayload.targetId)
            putExtra(EXTRA_NOTIF_EVENT_ID, eventId)
            putExtra(EXTRA_NOTIF_CANDIDATE_KEY, candidate.candidateKey)
        }
        val contentPi = PendingIntent.getActivity(
            context,
            notificationId,
            contentIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val primaryActionPi = PendingIntent.getActivity(
            context,
            notificationId + 10_000,
            Intent(contentIntent),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dismissIntent = Intent(context, NotificationFeedbackReceiver::class.java).apply {
            action = ACTION_NOTIF_DISMISSED
            putExtra(EXTRA_NOTIF_EVENT_ID, eventId)
            putExtra(EXTRA_NOTIF_CANDIDATE_KEY, candidate.candidateKey)
            putExtra(EXTRA_NOTIF_ID, notificationId)
        }
        val dismissPi = PendingIntent.getBroadcast(
            context,
            notificationId + 20_000,
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notInterestedIntent = Intent(context, NotificationFeedbackReceiver::class.java).apply {
            action = ACTION_NOTIF_NOT_INTERESTED
            putExtra(EXTRA_NOTIF_EVENT_ID, eventId)
            putExtra(EXTRA_NOTIF_CANDIDATE_KEY, candidate.candidateKey)
            putExtra(EXTRA_NOTIF_ID, notificationId)
        }
        val notInterestedPi = PendingIntent.getBroadcast(
            context,
            notificationId + 30_000,
            notInterestedIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_SMART_SUGGESTIONS_ID)
            .setSmallIcon(R.drawable.ic_music_notification)
            .setContentTitle(candidate.title)
            .setContentText(candidate.message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(candidate.message))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setAutoCancel(true)
            .setContentIntent(contentPi)
            .setDeleteIntent(dismissPi)
            .addAction(R.drawable.ic_music_notification, candidate.actionLabel, primaryActionPi)
            .addAction(0, "Not for me", notInterestedPi)
            .build()

        return runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
            true
        }.getOrDefault(false)
    }

    private fun postOperationalNotification(
        context: Context,
        category: NotificationCategory,
        notificationId: Int,
        title: String,
        message: String
    ): Boolean {
        val nowMs = System.currentTimeMillis()
        if (!canDeliver(context, category, nowMs)) return false
        ensureAllChannels(context)

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val priority = when (category) {
            NotificationCategory.DOWNLOADS,
            NotificationCategory.APP_UPDATES -> NotificationCompat.PRIORITY_DEFAULT
            else -> NotificationCompat.PRIORITY_LOW
        }

        val notification = NotificationCompat.Builder(context, category.channelId)
            .setSmallIcon(R.drawable.ic_music_notification)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(priority)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        return runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
            recordDelivery(context, category, nowMs)
            true
        }.getOrDefault(false)
    }
}

/**
 * Non-exported internal BroadcastReceiver handling notification dismissal (`deleteIntent`)
 * and explicit "Not for me" feedback actions without opening the app UI.
 */
class NotificationFeedbackReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val eventId = intent.getLongExtra(MusicGalleryNotificationCenter.EXTRA_NOTIF_EVENT_ID, -1L)
        val candidateKey = intent.getStringExtra(MusicGalleryNotificationCenter.EXTRA_NOTIF_CANDIDATE_KEY).orEmpty()
        val notifId = intent.getIntExtra(MusicGalleryNotificationCenter.EXTRA_NOTIF_ID, -1)
        val nowMs = System.currentTimeMillis()

        val targetState = when (action) {
            MusicGalleryNotificationCenter.ACTION_NOTIF_DISMISSED -> NotificationEventState.DISMISSED
            MusicGalleryNotificationCenter.ACTION_NOTIF_NOT_INTERESTED -> {
                if (notifId > 0) {
                    runCatching { NotificationManagerCompat.from(context.applicationContext).cancel(notifId) }
                }
                NotificationEventState.NOT_INTERESTED
            }
            else -> return
        }

        runCatching {
            val db = MusicGalleryDatabase(context.applicationContext)
            val ledger = NotificationEventLedger { db.writableDatabase }
            if (eventId > 0L) {
                ledger.recordStateTransition(eventId, targetState, nowMs)
            } else if (candidateKey.isNotBlank()) {
                ledger.recordStateTransitionByCandidate(candidateKey, targetState, nowMs)
            }
        }
    }
}
