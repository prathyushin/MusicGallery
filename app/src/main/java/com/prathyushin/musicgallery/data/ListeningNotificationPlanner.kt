package com.prathyushin.musicgallery.data

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.util.Calendar

enum class EngagementTriggerKind {
    DAYLIST_READY,
    RESUME_COLLECTION,
    STREAK_RHYTHM,
    WEEKLY_RECAP,
    REDISCOVER_GEMS
}

data class PlannedEngagementNotification(
    val kind: EngagementTriggerKind,
    val title: String,
    val message: String,
    val actionLabel: String,
    val deepLinkAction: String
)

/**
 * Pure, offline-first smart engagement notification planner for Music Gallery.
 * Chooses one timely, personal, high-value prompt based on listening rhythm,
 * time of day, and saved context — strictly respecting quiet hours and anti-spam caps.
 */
object ListeningNotificationPlanner {

    const val MIN_GAP_BETWEEN_ENGAGEMENT_MS = 18L * 3600L * 1000L
    const val RECENT_PLAY_SUPPRESS_MS = 4L * 3600L * 1000L

    fun shouldSuppress(
        nowMs: Long,
        localHour: Int,
        lastPlayAtMs: Long,
        lastEngagementSentAtMs: Long,
        quietHoursEnabled: Boolean = true,
        quietStartHour: Int = 22,
        quietEndHour: Int = 8
    ): Boolean {
        if (quietHoursEnabled && NotificationPolicyEngine.isWithinQuietHours(localHour, quietStartHour, quietEndHour)) {
            return true
        }
        if (lastPlayAtMs > 0L && (nowMs - lastPlayAtMs) in 0L until RECENT_PLAY_SUPPRESS_MS) {
            return true
        }
        if (lastEngagementSentAtMs > 0L && (nowMs - lastEngagementSentAtMs) in 0L until MIN_GAP_BETWEEN_ENGAGEMENT_MS) {
            return true
        }
        return false
    }

    fun planPrompt(
        localHour: Int,
        dayOfWeek: Int,
        userName: String,
        lastCollectionTitle: String?,
        currentStreakDays: Int,
        playedToday: Boolean,
        weeklyMinutes: Long,
        hoursSinceLastPlay: Long,
        listeningFocus: ListeningFocus
    ): PlannedEngagementNotification {
        val cleanName = userName.trim()
        val nameSuffix = if (cleanName.isNotEmpty()) ", $cleanName" else ""

        // 1. Sunday evening Weekly Recap gift (when listener logged >= 15 min)
        if (dayOfWeek == Calendar.SUNDAY && localHour in 17..20 && weeklyMinutes >= 15L) {
            return PlannedEngagementNotification(
                kind = EngagementTriggerKind.WEEKLY_RECAP,
                title = "Your Weekly Listening Recap is ready$nameSuffix",
                message = "You logged $weeklyMinutes min this week. Tap to explore your top tracks and goal progress.",
                actionLabel = "View Recap",
                deepLinkAction = MusicGalleryNotificationCenter.ACTION_OPEN_STATS
            )
        }

        // 2. Gentle streak rhythm nudge in the evening if they haven't listened today
        if (currentStreakDays >= 2 && !playedToday && localHour in 18..21) {
            return PlannedEngagementNotification(
                kind = EngagementTriggerKind.STREAK_RHYTHM,
                title = "Keep your ${currentStreakDays}-day rhythm going$nameSuffix",
                message = "One quick track keeps your listening streak alive. Tap to start a fresh mix.",
                actionLabel = "Play Mix",
                deepLinkAction = MusicGalleryNotificationCenter.ACTION_SURPRISE_ME
            )
        }

        // 3. Pick up where you left off if idle >= 18h with a saved collection
        if (!lastCollectionTitle.isNullOrBlank() && hoursSinceLastPlay >= 18L) {
            return PlannedEngagementNotification(
                kind = EngagementTriggerKind.RESUME_COLLECTION,
                title = "Pick up where you left off",
                message = "Continue \"$lastCollectionTitle\" right where you paused.",
                actionLabel = "Resume",
                deepLinkAction = MusicGalleryNotificationCenter.ACTION_RESUME_LAST
            )
        }

        // 4. Open Music discovery prompt for Explore-focused listeners
        if (listeningFocus == ListeningFocus.DISCOVER_OPEN_MUSIC) {
            return PlannedEngagementNotification(
                kind = EngagementTriggerKind.REDISCOVER_GEMS,
                title = "Fresh open-catalog finds waiting$nameSuffix",
                message = "Zero-ad indie tracks and live radio stations ready to stream offline-friendly.",
                actionLabel = "Explore",
                deepLinkAction = MusicGalleryNotificationCenter.ACTION_OPEN_EXPLORE
            )
        }

        // 5. Time-of-day Daylist ready (classic daily music cue)
        val slotLabel = when (localHour) {
            in 8..11 -> "Morning"
            in 12..16 -> "Afternoon"
            in 17..20 -> "Evening"
            else -> "Late-Night"
        }
        return PlannedEngagementNotification(
            kind = EngagementTriggerKind.DAYLIST_READY,
            title = "Your $slotLabel Daylist is ready$nameSuffix",
            message = "Freshly tuned to your ${slotLabel.lowercase()} vibe from your library. Tap to press play.",
            actionLabel = "Play Now",
            deepLinkAction = MusicGalleryNotificationCenter.ACTION_PLAY_DAYLIST
        )
    }

    /**
     * Computes the next trigger timestamp (in millis) at [targetHour]:15 local time,
     * automatically pushing to tomorrow if today's window has already passed or falls in quiet hours.
     */
    fun computeNextTriggerAtMs(
        nowMs: Long,
        preferredHour: Int?,
        quietStartHour: Int = 22,
        quietEndHour: Int = 8
    ): Long {
        val rawHour = (preferredHour ?: 19).coerceIn(0, 23)
        val safeHour = if (NotificationPolicyEngine.isWithinQuietHours(rawHour, quietStartHour, quietEndHour)) {
            quietEndHour.coerceIn(8, 20)
        } else {
            rawHour
        }
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, safeHour)
            set(Calendar.MINUTE, 15)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (cal.timeInMillis <= nowMs + 15L * 60L * 1000L) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return cal.timeInMillis
    }
}

/**
 * Battery-friendly offline alarm scheduler for daily smart listening notifications.
 * Uses inexact `AlarmManager.setAndAllowWhileIdle` (no exact-alarm permission needed).
 */
object ListeningNotificationScheduler {

    private const val REQUEST_CODE = 7401
    private const val ACTION_FIRE_ENGAGEMENT = "com.prathyushin.musicgallery.ACTION_FIRE_LISTENING_CUE"

    fun scheduleNext(context: Context, preferredHour: Int? = null) {
        val appContext = context.applicationContext
        val store = SessionStore(appContext)
        if (!store.isSmartRemindersEnabled()) {
            cancel(appContext)
            return
        }
        val targetHour = preferredHour ?: store.getDailyReminderHour() ?: 19
        val prefs = MusicGalleryNotificationCenter.loadPreferences(appContext)
        val triggerAtMs = ListeningNotificationPlanner.computeNextTriggerAtMs(
            nowMs = System.currentTimeMillis(),
            preferredHour = targetHour,
            quietStartHour = prefs.quietStartHour,
            quietEndHour = prefs.quietEndHour
        )
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pendingIntent = buildPendingIntent(appContext)
        runCatching {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pendingIntent)
        }
    }

    fun cancel(context: Context) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        runCatching {
            alarmManager.cancel(buildPendingIntent(appContext))
        }
    }

    private fun buildPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, ListeningReminderReceiver::class.java).apply {
            action = ACTION_FIRE_ENGAGEMENT
        }
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

class ListeningReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val appContext = context.applicationContext
        val action = intent?.action.orEmpty()
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            ListeningNotificationScheduler.scheduleNext(appContext)
            return
        }

        val store = SessionStore(appContext)
        if (!store.isSmartRemindersEnabled()) return

        val nowMs = System.currentTimeMillis()
        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        val localHour = cal.get(Calendar.HOUR_OF_DAY)
        val dayOfWeek = cal.get(Calendar.DAY_OF_WEEK)
        val prefs = MusicGalleryNotificationCenter.loadPreferences(appContext)
        val lastPlayAtMs = store.getLastActivePlayAtMs()
        val lastEngagementMs = store.getLastEngagementNotifAtMs()

        val suppressed = ListeningNotificationPlanner.shouldSuppress(
            nowMs = nowMs,
            localHour = localHour,
            lastPlayAtMs = lastPlayAtMs,
            lastEngagementSentAtMs = lastEngagementMs,
            quietHoursEnabled = prefs.quietHoursEnabled,
            quietStartHour = prefs.quietStartHour,
            quietEndHour = prefs.quietEndHour
        )

        if (!suppressed) {
            val db = runCatching { MusicGalleryDatabase(appContext) }.getOrNull()
            val allEvents = runCatching { db?.getAllPlayEvents().orEmpty() }.getOrDefault(emptyList())
            val weekCutoff = nowMs - (7L * 24L * 3600L * 1000L)
            val weeklyMinutes = allEvents
                .filter { it.playedAt >= weekCutoff }
                .sumOf { it.durationMs.coerceAtLeast(0L) } / 60_000L
            val streaks = RecapEngine.computeStreaksAndBadges(allEvents, nowMs = nowMs)
            val startOfToday = Calendar.getInstance().apply {
                timeInMillis = nowMs
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            val playedToday = lastPlayAtMs >= startOfToday || allEvents.any { it.playedAt >= startOfToday }
            val hoursSinceLastPlay = if (lastPlayAtMs > 0L) ((nowMs - lastPlayAtMs) / 3_600_000L).coerceAtLeast(0L) else 24L

            val planned = ListeningNotificationPlanner.planPrompt(
                localHour = localHour,
                dayOfWeek = dayOfWeek,
                userName = store.getUserName(),
                lastCollectionTitle = store.getLastCollection()?.first,
                currentStreakDays = streaks.currentStreakDays,
                playedToday = playedToday,
                weeklyMinutes = weeklyMinutes,
                hoursSinceLastPlay = hoursSinceLastPlay,
                listeningFocus = store.getListeningFocus()
            )
            val sent = MusicGalleryNotificationCenter.postSmartEngagementNotification(
                context = appContext,
                title = planned.title,
                message = planned.message,
                actionLabel = planned.actionLabel,
                deepLinkAction = planned.deepLinkAction
            )
            if (sent) {
                store.saveLastEngagementNotifAtMs(nowMs)
            }
        }

        // Always arm the next day's reminder
        ListeningNotificationScheduler.scheduleNext(appContext)
    }
}
