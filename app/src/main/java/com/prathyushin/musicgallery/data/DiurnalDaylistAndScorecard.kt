package com.prathyushin.musicgallery.data

import java.util.Calendar
import kotlin.math.exp
import kotlin.math.ln

/**
 * 42-slot Diurnal Vibe Daylist synthesizer (`slot_id = day_bucket * 6 + time_of_day_bucket`,
 * covering every 4 hours across all 7 days of the week).
 */
data class DiurnalVibeSlot(
    val slotId: Int, // 0..41
    val centroidVecInt8: ByteArray,
    val centroidScale: Float,
    val topGenresJson: String,
    val generatedTitle: String,
    val updatedAtMs: Long
)

data class WeeklyMicroRecap(
    val rediscoveredTracksCount: Int,
    val lateNightBpmShift: Int,
    val topEraLabel: String,
    val curiosityMilestone: String?,
    val headline: String
)

/**
 * Strictly opt-in Listening Rhythm with automatic silent Rest Days (no anxiety countdowns).
 */
data class ListeningRhythmSummary(
    val optInEnabled: Boolean,
    val activeDaysThisWeek: Int,
    val silentRestDaysUsed: Int,
    val headline: String
)

object DiurnalDaylistEngine {
    fun slotIdFor(calendar: Calendar = Calendar.getInstance()): Int {
        val dayBucket = (calendar.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY).coerceIn(0, 6)
        val timeBucket = (calendar.get(Calendar.HOUR_OF_DAY) / 4).coerceIn(0, 5)
        return dayBucket * 6 + timeBucket
    }

    fun synthesizeVibeTitle(
        hourOfDay: Int,
        dayOfWeek: Int,
        avgEnergy: Float,
        topGenre: String,
        isRaining: Boolean = false
    ): String {
        val dayName = when (dayOfWeek.coerceIn(0, 6)) {
            0 -> "Sunday"
            1 -> "Monday"
            2 -> "Tuesday"
            3 -> "Wednesday"
            4 -> "Thursday"
            5 -> "Friday"
            else -> "Saturday"
        }
        val timePhrase = when (hourOfDay / 4) {
            0 -> "Midnight"
            1 -> "Early Morning"
            2 -> "Morning"
            3 -> "Afternoon"
            4 -> "Golden Hour"
            else -> "Late Night"
        }
        val weatherPrefix = if (isRaining) "Rainy " else ""
        val moodWord = when {
            avgEnergy >= 0.72f -> "High-Energy"
            avgEnergy <= 0.36f -> "Mellow"
            else -> "Smooth"
        }
        val genreWord = topGenre.ifBlank { if (avgEnergy <= 0.4f) "Drift" else "Groove" }
        return "$weatherPrefix$moodWord $dayName $timePhrase $genreWord".trim()
    }

    fun buildWeeklyMicroRecap(
        rediscoveredTracksCount: Int,
        lateNightBpmShift: Int,
        uniqueArtistsBridged: Int,
        avgEnergy: Float
    ): WeeklyMicroRecap {
        val era = when {
            avgEnergy >= 0.70f -> "High-Momentum Era"
            avgEnergy <= 0.38f -> "Warm Acoustic & Late-Night Era"
            else -> "Balanced Discovery Era"
        }
        val milestone = when {
            rediscoveredTracksCount >= 100 -> "100 local gems rediscovered"
            uniqueArtistsBridged >= 25 -> "25 artists bridged seamlessly"
            rediscoveredTracksCount >= 10 -> "$rediscoveredTracksCount forgotten library tracks rediscovered"
            else -> null
        }
        val headline = when {
            rediscoveredTracksCount > 0 ->
                "$rediscoveredTracksCount forgotten songs you rediscovered this week"
            lateNightBpmShift != 0 ->
                "Your late-night energy shifted ${if (lateNightBpmShift > 0) "+" else ""}$lateNightBpmShift BPM"
            else ->
                "Your listening flowed smoothly through $uniqueArtistsBridged artists"
        }
        return WeeklyMicroRecap(
            rediscoveredTracksCount = rediscoveredTracksCount,
            lateNightBpmShift = lateNightBpmShift,
            topEraLabel = era,
            curiosityMilestone = milestone,
            headline = headline
        )
    }

    fun computeOptInRhythm(
        optInEnabled: Boolean,
        activeDaysLast7: Int
    ): ListeningRhythmSummary {
        val active = activeDaysLast7.coerceIn(0, 7)
        val restDays = (7 - active).coerceAtMost(2)
        val headline = if (!optInEnabled) {
            "Listening Rhythm is off"
        } else {
            "$active listening ${if (active == 1) "day" else "days"} this week"
        }
        return ListeningRhythmSummary(
            optInEnabled = optInEnabled,
            activeDaysThisWeek = active,
            silentRestDaysUsed = restDays,
            headline = headline
        )
    }
}

/**
 * Recovering Difference Softmax Bandit + Causal Uplift Suppression notification gatekeeper:
 * - Suppresses reminders if user opened the app organically within the prior 18 hours
 * - Enforces hard local budget: max 2 reminders/week, silent during quiet hours
 * - Prevents consecutive reminders of the same category (MMR category diversity)
 * - Applies Yancey & Settles (KDD 2020) Recovering Novelty Decay to copy templates
 */
enum class ReminderCategory {
    DAYLIST_READY,
    WEEKLY_MICRO_RECAP,
    REDISCOVER_GEM
}

data class ReminderTemplate(
    val id: String,
    val category: ReminderCategory,
    val title: String,
    val body: String,
    val baseUtility: Double = 1.0,
    val lastUsedMs: Long = 0L
)

object HumaneReminderBandit {
    const val CAUSAL_UPLIFT_WINDOW_MS = 18L * 60L * 60L * 1000L
    const val MAX_REMINDERS_PER_WEEK = 2
    const val WEEK_MS = 7L * 24L * 60L * 60L * 1000L
    const val RECOVERY_HALF_LIFE_DAYS = 7.0

    fun shouldSendReminder(
        optInEnabled: Boolean,
        lastOrganicAppOpenMs: Long,
        recentReminderTimestampsMs: List<Long>,
        isQuietHours: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (!optInEnabled || isQuietHours) return false
        if (lastOrganicAppOpenMs > 0L && (nowMs - lastOrganicAppOpenMs) < CAUSAL_UPLIFT_WINDOW_MS) {
            return false // Causal Uplift Suppression
        }
        val sentThisWeek = recentReminderTimestampsMs.count { (nowMs - it) in 0L..WEEK_MS }
        return sentThisWeek < MAX_REMINDERS_PER_WEEK
    }

    /**
     * Selects the highest-novelty template whose category differs from `lastCategory`,
     * applying Recovering Novelty Decay: `effectiveScore = baseUtility * (1 - exp(-daysSinceUse / tau))`.
     */
    fun selectBestTemplate(
        templates: List<ReminderTemplate>,
        lastCategory: ReminderCategory?,
        nowMs: Long = System.currentTimeMillis()
    ): ReminderTemplate? {
        val diversePool = templates.filter { it.category != lastCategory }.ifEmpty { templates }
        if (diversePool.isEmpty()) return null

        val tau = RECOVERY_HALF_LIFE_DAYS / ln(2.0)
        return diversePool.maxByOrNull { t ->
            if (t.lastUsedMs <= 0L) {
                t.baseUtility
            } else {
                val daysSince = ((nowMs - t.lastUsedMs).coerceAtLeast(0L)).toDouble() / (24.0 * 3600.0 * 1000.0)
                val recoveryFactor = 1.0 - exp(-daysSince / tau)
                t.baseUtility * recoveryFactor
            }
        }
    }
}

/**
 * Balanced Two-Pillar Evaluation Scorecard & lightweight 1-tap Mood Check (at most once every 20 sessions).
 */
enum class MoodCheckRating(val wireName: String, val label: String) {
    YES("yes", "Yes"),
    MIXED("mixed", "Mixed"),
    OFF("off", "Off")
}

data class BalancedScorecardSnapshot(
    // Pillar 1: Algorithmic & Playback Health
    val earlySkipRateUnder10s: Double,     // Target < 0.2897
    val sessionCompletionRate: Double,
    val armSelectionEntropyBits: Double,   // Target >= 2.2 / 3.0
    val medianTimeToFirstFrameMs: Long,    // Target < 150 ms
    // Pillar 2: Humane Trust & Perceived Quality
    val moodMatchPositiveRate: Double,
    val snoozeOrExcludeRate: Double,
    val widgetOrDaylistShare: Double
) {
    val isEarlySkipHealthy: Boolean get() = earlySkipRateUnder10s < 0.2897
    val isEntropyHealthy: Boolean get() = armSelectionEntropyBits >= 2.2
    val isLatencyHealthy: Boolean get() = medianTimeToFirstFrameMs in 1L..150L
}

object MoodCheckScheduler {
    const val SESSIONS_BETWEEN_CHECKS = 20

    fun shouldPromptMoodCheck(completedSessionCount: Int, lastPromptedSession: Int): Boolean {
        if (completedSessionCount < SESSIONS_BETWEEN_CHECKS) return false
        return (completedSessionCount - lastPromptedSession) >= SESSIONS_BETWEEN_CHECKS
    }
}

/**
 * Enforces Hick's Law & humane frequency capping: at most 1 modal/banner prompt per session so
 * ColdStartVibePrompt, MoodCheckBanner, and WeeklyMicroRecapCard never stack back-to-back.
 */
class SessionPromptBudget(private val maxModalPromptsPerSession: Int = 1) {
    private var shownCount: Int = 0

    fun tryConsumePromptSlot(): Boolean {
        if (shownCount >= maxModalPromptsPerSession) return false
        shownCount += 1
        return true
    }

    fun resetForNewSession() {
        shownCount = 0
    }
}
