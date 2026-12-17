package com.prathyushin.musicgallery.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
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
 * Unified local notification manager for Music Gallery.
 *
 * - Registers independent Android notification channels per category (never touching
 *   Media3's `music_gallery_playback` channel so playback controls stay reliable).
 * - Enforces user preferences, strict rolling frequency caps, and quiet hours via
 *   [NotificationPolicyEngine].
 * - Zero cloud push spam, zero fabricated release alerts.
 */
object MusicGalleryNotificationCenter {
    private const val PREFS_NAME = "music_gallery_notification_center"
    private const val KEY_NEW_MUSIC = "cat_new_music"
    private const val KEY_RECS = "cat_recommendations"
    private const val KEY_UPDATES = "cat_app_updates"
    private const val KEY_DOWNLOADS = "cat_downloads"
    private const val KEY_INSIGHTS = "cat_listening_insights"
    private const val KEY_ANNOUNCEMENTS = "cat_announcements"
    private const val KEY_QUIET_ENABLED = "quiet_hours_enabled"
    private const val KEY_QUIET_START = "quiet_start_hour"
    private const val KEY_QUIET_END = "quiet_end_hour"
    private const val KEY_HISTORY_PREFIX = "history_"

    private const val ID_DOWNLOAD = 6301
    private const val ID_LIBRARY_SCAN = 6302
    private const val ID_MONTHLY_RECAP = 6303

    fun loadPreferences(context: Context): NotificationPreferences {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return NotificationPreferences(
            newMusicEnabled = prefs.getBoolean(KEY_NEW_MUSIC, true),
            recommendationsEnabled = prefs.getBoolean(KEY_RECS, false),
            appUpdatesEnabled = prefs.getBoolean(KEY_UPDATES, true),
            downloadsEnabled = prefs.getBoolean(KEY_DOWNLOADS, true),
            listeningInsightsEnabled = prefs.getBoolean(KEY_INSIGHTS, true),
            announcementsEnabled = prefs.getBoolean(KEY_ANNOUNCEMENTS, true),
            quietHoursEnabled = prefs.getBoolean(KEY_QUIET_ENABLED, true),
            quietStartHour = prefs.getInt(KEY_QUIET_START, 22),
            quietEndHour = prefs.getInt(KEY_QUIET_END, 8)
        )
    }

    fun savePreferences(context: Context, prefsValue: NotificationPreferences) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_NEW_MUSIC, prefsValue.newMusicEnabled)
            .putBoolean(KEY_RECS, prefsValue.recommendationsEnabled)
            .putBoolean(KEY_UPDATES, prefsValue.appUpdatesEnabled)
            .putBoolean(KEY_DOWNLOADS, prefsValue.downloadsEnabled)
            .putBoolean(KEY_INSIGHTS, prefsValue.listeningInsightsEnabled)
            .putBoolean(KEY_ANNOUNCEMENTS, prefsValue.announcementsEnabled)
            .putBoolean(KEY_QUIET_ENABLED, prefsValue.quietHoursEnabled)
            .putInt(KEY_QUIET_START, prefsValue.quietStartHour.coerceIn(0, 23))
            .putInt(KEY_QUIET_END, prefsValue.quietEndHour.coerceIn(0, 23))
            .apply()
    }

    fun ensureAllChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        NotificationCategory.entries.forEach { category ->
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
        return postNotification(
            context = context,
            category = NotificationCategory.DOWNLOADS,
            notificationId = ID_DOWNLOAD,
            title = "Download complete",
            message = "$trackTitle · $detail"
        )
    }

    fun notifyDownloadFailed(context: Context, trackTitle: String, reason: String): Boolean {
        return postNotification(
            context = context,
            category = NotificationCategory.DOWNLOADS,
            notificationId = ID_DOWNLOAD,
            title = "Download failed",
            message = "Couldn't save $trackTitle ($reason)"
        )
    }

    fun notifyLibraryScanCompleted(context: Context, newTracksAdded: Int, totalTracks: Int): Boolean {
        if (newTracksAdded <= 0) return false
        val noun = if (newTracksAdded == 1) "track" else "tracks"
        return postNotification(
            context = context,
            category = NotificationCategory.DOWNLOADS,
            notificationId = ID_LIBRARY_SCAN,
            title = "Library updated",
            message = "Added $newTracksAdded new $noun ($totalTracks total in your library)."
        )
    }

    fun notifyMonthlyRecapReady(
        context: Context,
        monthLabel: String,
        minutesPlayed: Long,
        topArtist: String?
    ): Boolean {
        if (minutesPlayed < 15L) return false
        val artistPart = topArtist?.takeIf { it.isNotBlank() }?.let { " Top artist: $it." }.orEmpty()
        return postNotification(
            context = context,
            category = NotificationCategory.LISTENING_INSIGHTS,
            notificationId = ID_MONTHLY_RECAP,
            title = "$monthLabel listening summary ready",
            message = "You listened for $minutesPlayed minutes.$artistPart"
        )
    }

    private fun postNotification(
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
