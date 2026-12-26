package com.prathyushin.musicgallery.data

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.prathyushin.musicgallery.recommendation.ondevice.RecoDao
import java.util.Calendar
import java.util.TimeZone

enum class EngagementTriggerKind {
    WEEKLY_RECAP,
    RESUME_COLLECTION,
    REDISCOVER_GEMS
}

data class PlannedEngagementNotification(
    val kind: EngagementTriggerKind,
    val category: NotificationCategory,
    val candidateKey: String,
    val title: String,
    val message: String,
    val actionLabel: String,
    val deepLinkAction: String,
    val actionPayload: NotificationActionPayload,
    val confidenceScore: Float = 0.85f
) {
    fun toCoordinatorCandidate(hasPlayableDestination: Boolean = true): ProactiveNotificationCandidate =
        ProactiveNotificationCandidate(
            candidateKey = candidateKey,
            category = category,
            title = title,
            message = message,
            actionLabel = actionLabel,
            actionPayload = actionPayload,
            confidenceScore = confidenceScore,
            scoreBand = if (confidenceScore >= 0.85f) "HIGH" else "MEDIUM",
            hasPlayableDestination = hasPlayableDestination
        )
}

/**
 * Pure, offline-first smart notification planner for Music Gallery.
 *
 * Anti-annoyance contract (P0):
 * - No candidate / insufficient evidence -> returns `null` (NO_NOTIFICATION).
 * - Never falls back to a generic Daylist notification on an arbitrary timer.
 * - Never sends streak-loss or guilt-pressure notifications.
 */
object ListeningNotificationPlanner {

    const val MIN_GAP_BETWEEN_ENGAGEMENT_MS = 24L * 3600L * 1000L
    const val RECENT_PLAY_SUPPRESS_MS = 4L * 3600L * 1000L
    const val MIN_WEEKLY_RECAP_MINUTES = 30L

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

    /**
     * Generates a single high-confidence candidate from real local state, or returns `null`
     * (`NO_NOTIFICATION`) when nothing meets the bar.
     */
    fun planPrompt(
        localHour: Int,
        dayOfWeek: Int,
        lastCollectionTitle: String?,
        weeklyMinutes: Long,
        hoursSinceLastPlay: Long,
        weekBucketKey: String = ""
    ): PlannedEngagementNotification? {
        // 1. Sunday evening Weekly Listening Recap — only when substantial listening data exists
        if (dayOfWeek == Calendar.SUNDAY && localHour in 17..20 && weeklyMinutes >= MIN_WEEKLY_RECAP_MINUTES) {
            val recapKey = "weekly_recap:${weekBucketKey.ifBlank { "w" }}"
            return PlannedEngagementNotification(
                kind = EngagementTriggerKind.WEEKLY_RECAP,
                category = NotificationCategory.LISTENING_INSIGHTS,
                candidateKey = recapKey,
                title = "Your Music Gallery week",
                message = "Your listening recap is ready, with $weeklyMinutes minutes logged this week.",
                actionLabel = "View recap",
                deepLinkAction = MusicGalleryNotificationCenter.ACTION_OPEN_STATS,
                actionPayload = NotificationActionPayload.OpenWeeklyRecap(weekStartMs = 0L),
                confidenceScore = 0.90f
            )
        }

        // 2. Resume an interrupted collection if idle >= 18h with a real saved collection
        val cleanCollection = lastCollectionTitle?.trim().orEmpty()
        if (cleanCollection.isNotEmpty() && hoursSinceLastPlay >= 18L) {
            val colKey = "resume_collection:${cleanCollection.lowercase()}"
            return PlannedEngagementNotification(
                kind = EngagementTriggerKind.RESUME_COLLECTION,
                category = NotificationCategory.RECOMMENDATIONS,
                candidateKey = colKey,
                title = "Pick up where you left off",
                message = "\"$cleanCollection\" is ready to resume right where you paused.",
                actionLabel = "Resume",
                deepLinkAction = MusicGalleryNotificationCenter.ACTION_RESUME_LAST,
                actionPayload = NotificationActionPayload.OpenTrack(cleanCollection),
                confidenceScore = 0.82f
            )
        }

        // No unconditional Daylist fallback and no streak-loss nudges.
        return null
    }

    /**
     * Computes the next trigger timestamp (in millis) at [targetHour]:15 local time in [timeZone],
     * automatically pushing to tomorrow if today's window has already passed or falls in quiet hours.
     */
    fun computeNextTriggerAtMs(
        nowMs: Long,
        preferredHour: Int?,
        quietStartHour: Int = 22,
        quietEndHour: Int = 8,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        val rawHour = (preferredHour ?: 19).coerceIn(0, 23)
        val safeHour = if (NotificationPolicyEngine.isWithinQuietHours(rawHour, quietStartHour, quietEndHour)) {
            quietEndHour.coerceIn(8, 20)
        } else {
            rawHour
        }
        val cal = Calendar.getInstance(timeZone).apply {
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
 * Battery-friendly offline alarm scheduler for user-opted-in smart listening suggestions.
 * Uses inexact `AlarmManager.setAndAllowWhileIdle` (no exact-alarm permission needed).
 */
object ListeningNotificationScheduler {

    private const val REQUEST_CODE = 7401
    const val ACTION_FIRE_ENGAGEMENT = "com.prathyushin.musicgallery.ACTION_FIRE_LISTENING_CUE"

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
            quietEndHour = prefs.quietEndHour,
            timeZone = TimeZone.getDefault()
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
        when (intent?.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> {
                ListeningNotificationScheduler.scheduleNext(appContext)
                return
            }
            ListeningNotificationScheduler.ACTION_FIRE_ENGAGEMENT -> {
                // Proceed to coordinator-governed evaluation below.
            }
            else -> return
        }

        val store = SessionStore(appContext)
        if (!store.isSmartRemindersEnabled()) {
            ListeningNotificationScheduler.cancel(appContext)
            return
        }

        val nowMs = System.currentTimeMillis()
        val timeZone = TimeZone.getDefault()
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = nowMs }
        val localHour = cal.get(Calendar.HOUR_OF_DAY)
        val dayOfWeek = cal.get(Calendar.DAY_OF_WEEK)
        val weekBucketKey = "${cal.get(Calendar.YEAR)}-W${cal.get(Calendar.WEEK_OF_YEAR)}"
        val lastPlayAtMs = store.getLastActivePlayAtMs()

        val db = runCatching { MusicGalleryDatabase(appContext) }.getOrNull()
        val allEvents = runCatching { db?.getAllPlayEvents().orEmpty() }.getOrDefault(emptyList())
        val favoriteIds = runCatching { db?.getFavoriteIds().orEmpty() }.getOrDefault(emptySet())
        val prefs = MusicGalleryNotificationCenter.loadPreferences(appContext)
        val localTracks = NotificationCandidateGenerator.loadLocalPlayableTracks(appContext)

        val trackSignals = runCatching {
            if (db == null || localTracks.isEmpty()) {
                emptyMap()
            } else {
                val dao = RecoDao(db.writableDatabase)
                dao.ensureSchema()
                dao.signals(localTracks.map { it.stableKey }.distinct())
            }
        }.getOrDefault(emptyMap())

        val candidate = NotificationCandidateGenerator.selectBestP1Candidate(
            playableTracks = localTracks,
            favoriteTrackIds = favoriteIds,
            trackSignals = trackSignals,
            playEvents = allEvents,
            nowMs = nowMs,
            timeZone = timeZone,
            prefs = prefs
        )

        val coordinator = NotificationCoordinator.createDefault(appContext)
        val result = coordinator.evaluateAndDeliver(
            candidate = candidate,
            nowMs = nowMs,
            timeZone = timeZone
        )
        if (result is NotificationDeliveryResult.Sent) {
            store.saveLastEngagementNotifAtMs(nowMs)
        }

        // Re-arm next inexact reminder window if still enabled
        ListeningNotificationScheduler.scheduleNext(appContext)
    }
}
