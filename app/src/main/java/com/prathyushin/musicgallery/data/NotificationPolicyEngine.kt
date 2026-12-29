package com.prathyushin.musicgallery.data

import com.prathyushin.musicgallery.recommendation.policy.RecommendationPolicy
import java.util.Calendar
import java.util.TimeZone

/**
 * Carefully bounded notification categories for Music Gallery.
 *
 * Global proactive budget classification (P0 anti-annoyance contract):
 * - **Counts toward shared global proactive budget** (default 2 per rolling 7 days, hard ceiling 3,
 *   max 1 per local day, minimum 24-hour spacing):
 *   - [REDISCOVERY] (favourite back in rotation)
 *   - [NEW_MUSIC] (verified new-to-you catalog discovery)
 *   - [LISTENING_INSIGHTS] (meaningful weekly/monthly listening recap)
 *   - [RECOMMENDATIONS] (personal mix / daylist / resume suggestion)
 *   - [WEATHER_SUGGESTIONS] (optional weather-context mix)
 *   - [ANNOUNCEMENTS] (occasional product notices)
 * - **Separate conservative limit (does NOT consume smart-suggestion budget)**:
 *   - [APP_UPDATES] (governed by its own 2-per-7-days cap and explicit app-update preference)
 * - **Operational (does NOT consume proactive budget)**:
 *   - [DOWNLOADS] (user-requested download completion/failure; library-scan/import deduplicated)
 * - **Playback controls & Sleep Timer**:
 *   - Isolated on Media3 (`music_gallery_playback`) and `SleepTimerLiveUpdate`; never governed here.
 */
enum class NotificationCategory(
    val channelId: String,
    val channelName: String,
    val channelDescription: String,
    val maxPerWindow: Int,
    val windowMs: Long,
    val respectsQuietHours: Boolean,
    val countsTowardGlobalProactiveBudget: Boolean
) {
    REDISCOVERY(
        channelId = "mg_smart_suggestions_v2",
        channelName = "Smart listening suggestions",
        channelDescription = "Optional, low-frequency rediscovery and listening suggestions calculated on this device",
        maxPerWindow = 1,
        windowMs = 7L * 24L * 3600L * 1000L,
        respectsQuietHours = true,
        countsTowardGlobalProactiveBudget = true
    ),
    NEW_MUSIC(
        channelId = "mg_smart_suggestions_v2",
        channelName = "Smart listening suggestions",
        channelDescription = "Optional, low-frequency rediscovery and listening suggestions calculated on this device",
        maxPerWindow = 2,
        windowMs = 7L * 24L * 3600L * 1000L,
        respectsQuietHours = true,
        countsTowardGlobalProactiveBudget = true
    ),
    RECOMMENDATIONS(
        channelId = "mg_smart_suggestions_v2",
        channelName = "Smart listening suggestions",
        channelDescription = "Optional, low-frequency rediscovery and listening suggestions calculated on this device",
        maxPerWindow = 1,
        windowMs = 7L * 24L * 3600L * 1000L,
        respectsQuietHours = true,
        countsTowardGlobalProactiveBudget = true
    ),
    WEATHER_SUGGESTIONS(
        channelId = "mg_smart_suggestions_v2",
        channelName = "Smart listening suggestions",
        channelDescription = "Optional, low-frequency rediscovery and listening suggestions calculated on this device",
        maxPerWindow = 1,
        windowMs = 7L * 24L * 3600L * 1000L,
        respectsQuietHours = true,
        countsTowardGlobalProactiveBudget = true
    ),
    APP_UPDATES(
        channelId = "music_gallery_updates",
        channelName = "App updates",
        channelDescription = "New versions, security fixes, and important feature updates",
        maxPerWindow = 2,
        windowMs = 7L * 24L * 3600L * 1000L,
        respectsQuietHours = true,
        countsTowardGlobalProactiveBudget = false
    ),
    DOWNLOADS(
        channelId = "mg_downloads",
        channelName = "Download and library updates",
        channelDescription = "Immediate notifications when downloads complete, fail, or new library tracks are found",
        maxPerWindow = Int.MAX_VALUE,
        windowMs = 0L,
        respectsQuietHours = false,
        countsTowardGlobalProactiveBudget = false
    ),
    LISTENING_INSIGHTS(
        channelId = "mg_smart_suggestions_v2",
        channelName = "Smart listening suggestions",
        channelDescription = "Optional, low-frequency rediscovery and listening suggestions calculated on this device",
        maxPerWindow = 1,
        windowMs = 30L * 24L * 3600L * 1000L,
        respectsQuietHours = true,
        countsTowardGlobalProactiveBudget = true
    ),
    ANNOUNCEMENTS(
        channelId = "mg_announcements",
        channelName = "Announcements",
        channelDescription = "Occasional important news from Music Gallery",
        maxPerWindow = 1,
        windowMs = 14L * 24L * 3600L * 1000L,
        respectsQuietHours = true,
        countsTowardGlobalProactiveBudget = true
    )
}

/**
 * User-controlled notification preferences.
 * Proactive smart suggestions start OFF until the user explicitly opts in.
 */
data class NotificationPreferences(
    val smartSuggestionsEnabled: Boolean = false,
    val rediscoveryEnabled: Boolean = true,
    val newMusicEnabled: Boolean = true,
    val recommendationsEnabled: Boolean = false,
    val weatherSuggestionsEnabled: Boolean = false,
    val appUpdatesEnabled: Boolean = true,
    val downloadsEnabled: Boolean = true,
    val listeningInsightsEnabled: Boolean = true,
    val announcementsEnabled: Boolean = true,
    val quietHoursEnabled: Boolean = true,
    val quietStartHour: Int = 22,
    val quietEndHour: Int = 8,
    val weeklyProactiveBudget: Int = NotificationPolicyEngine.DEFAULT_GLOBAL_WEEKLY_BUDGET,
    val pausedUntilMs: Long = 0L
) {
    fun effectiveWeeklyBudget(): Int =
        weeklyProactiveBudget.coerceIn(1, NotificationPolicyEngine.HARD_MAX_GLOBAL_WEEKLY_BUDGET)

    fun isPaused(nowMs: Long): Boolean = pausedUntilMs > 0L && nowMs < pausedUntilMs

    fun isCategoryEnabled(category: NotificationCategory): Boolean = when (category) {
        NotificationCategory.REDISCOVERY -> rediscoveryEnabled
        NotificationCategory.NEW_MUSIC -> newMusicEnabled
        NotificationCategory.RECOMMENDATIONS -> recommendationsEnabled
        NotificationCategory.WEATHER_SUGGESTIONS -> weatherSuggestionsEnabled
        NotificationCategory.APP_UPDATES -> appUpdatesEnabled
        NotificationCategory.DOWNLOADS -> downloadsEnabled
        NotificationCategory.LISTENING_INSIGHTS -> listeningInsightsEnabled
        NotificationCategory.ANNOUNCEMENTS -> announcementsEnabled
    }
}

enum class NotificationBlockReason {
    ALLOWED,
    OPTED_OUT,
    PAUSED,
    PERMISSION_MISSING,
    ACTIVE_PLAYBACK,
    RECENT_LISTENING,
    PLAYBACK_STATE_UNCERTAIN,
    CATEGORY_DISABLED,
    QUIET_HOURS,
    FREQUENCY_CAP_REACHED,
    GLOBAL_BUDGET_REACHED,
    DAILY_SPACING,
    CANDIDATE_COOLDOWN,
    CATEGORY_PAUSED,
    NO_CANDIDATE,
    LOW_CONFIDENCE,
    POST_FAILED
}

/**
 * Immutable snapshot of local ledger history fed into [NotificationPolicyEngine.evaluateProactive].
 * Includes every delivered notification (POSTED, OPENED, DISMISSED, NOT_INTERESTED, MUTED)
 * plus any active non-stale RESERVED events so concurrent triggers cannot double-spend budget.
 */
data class ProactivePolicyLedgerSnapshot(
    val globalProactiveEventTimestampsMs: List<Long>,
    val categoryEventTimestampsMs: List<Long>,
    val candidateLastEventAtMs: Long?,
    val candidateExplicitNegativeAtMs: Long?,
    val recentCategoryNegativeTimestampsMs: List<Long>
) {
    companion object {
        val Empty = ProactivePolicyLedgerSnapshot(
            globalProactiveEventTimestampsMs = emptyList(),
            categoryEventTimestampsMs = emptyList(),
            candidateLastEventAtMs = null,
            candidateExplicitNegativeAtMs = null,
            recentCategoryNegativeTimestampsMs = emptyList()
        )
    }
}

/**
 * Pure, deterministic policy evaluator enforcing opt-in, global proactive budget,
 * 1-per-local-day & 24-hour spacing, category caps, candidate cooldowns, negative-feedback pauses,
 * and timezone-aware quiet hours.
 */
object NotificationPolicyEngine {

    /**
     * Blocks song-specific proactive recommendation notifications from restricted providers
     * (e.g. JioSaavn without explicit personalization authorization) without adding extra channels.
     */
    fun isSourceEligibleForSongRecommendation(sourceProviderId: String?): Boolean {
        return !RecommendationPolicy.isProviderSourceRestricted(sourceProviderId)
    }
    const val DEFAULT_GLOBAL_WEEKLY_BUDGET = 2
    const val HARD_MAX_GLOBAL_WEEKLY_BUDGET = 3
    const val GLOBAL_BUDGET_WINDOW_MS = 7L * 24L * 3600L * 1000L
    const val MIN_PROACTIVE_SPACING_MS = 24L * 3600L * 1000L
    const val CANDIDATE_COOLDOWN_MS = 7L * 24L * 3600L * 1000L
    const val REDISCOVERY_COOLDOWN_MS = 14L * 24L * 3600L * 1000L
    const val EXPLICIT_NEGATIVE_CANDIDATE_COOLDOWN_MS = 30L * 24L * 3600L * 1000L
    const val CATEGORY_NEGATIVE_PAUSE_WINDOW_MS = 7L * 24L * 3600L * 1000L
    const val CATEGORY_NEGATIVE_PAUSE_THRESHOLD = 2

    fun isWithinQuietHours(localHour: Int, startHour: Int, endHour: Int): Boolean {
        val h = localHour.coerceIn(0, 23)
        val s = startHour.coerceIn(0, 23)
        val e = endHour.coerceIn(0, 23)
        if (s == e) return false
        return if (s > e) {
            // Spans midnight (e.g. 22:00 -> 08:00)
            h >= s || h < e
        } else {
            // Same-day range (e.g. 13:00 -> 15:00)
            h in s until e
        }
    }

    fun isSameLocalDay(tsA: Long, tsB: Long, timeZone: TimeZone = TimeZone.getDefault()): Boolean {
        if (tsA <= 0L || tsB <= 0L) return false
        val calA = Calendar.getInstance(timeZone).apply { timeInMillis = tsA }
        val calB = Calendar.getInstance(timeZone).apply { timeInMillis = tsB }
        return calA.get(Calendar.ERA) == calB.get(Calendar.ERA) &&
            calA.get(Calendar.YEAR) == calB.get(Calendar.YEAR) &&
            calA.get(Calendar.DAY_OF_YEAR) == calB.get(Calendar.DAY_OF_YEAR)
    }

    /**
     * Category-level policy check (retained for operational/update paths & backward compatibility).
     */
    fun evaluate(
        category: NotificationCategory,
        prefs: NotificationPreferences,
        recentDeliveryTimestampsMs: List<Long>,
        nowMs: Long,
        localHour: Int
    ): NotificationBlockReason {
        if (!prefs.isCategoryEnabled(category)) {
            return NotificationBlockReason.CATEGORY_DISABLED
        }
        if (category.respectsQuietHours &&
            prefs.quietHoursEnabled &&
            isWithinQuietHours(localHour, prefs.quietStartHour, prefs.quietEndHour)
        ) {
            return NotificationBlockReason.QUIET_HOURS
        }
        if (category.windowMs > 0L && category.maxPerWindow < Int.MAX_VALUE) {
            val cutoff = nowMs - category.windowMs
            val recentCount = recentDeliveryTimestampsMs.count { ts -> ts in cutoff..nowMs }
            if (recentCount >= category.maxPerWindow) {
                return NotificationBlockReason.FREQUENCY_CAP_REACHED
            }
        }
        return NotificationBlockReason.ALLOWED
    }

    /**
     * Full P0 proactive policy evaluation enforcing master opt-in, pause, quiet hours,
     * category toggle, negative-feedback category pause, candidate cooldown,
     * global rolling 7-day budget (default 2, hard ceiling 3), max 1 per local day,
     * and minimum 24-hour spacing across all proactive categories.
     */
    fun evaluateProactive(
        category: NotificationCategory,
        prefs: NotificationPreferences,
        ledger: ProactivePolicyLedgerSnapshot,
        nowMs: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): NotificationBlockReason {
        if (category.countsTowardGlobalProactiveBudget) {
            if (!prefs.smartSuggestionsEnabled) {
                return NotificationBlockReason.OPTED_OUT
            }
            if (prefs.isPaused(nowMs)) {
                return NotificationBlockReason.PAUSED
            }
        }

        if (!prefs.isCategoryEnabled(category)) {
            return NotificationBlockReason.CATEGORY_DISABLED
        }

        val localHour = Calendar.getInstance(timeZone).apply { timeInMillis = nowMs }
            .get(Calendar.HOUR_OF_DAY)
        if (category.respectsQuietHours &&
            prefs.quietHoursEnabled &&
            isWithinQuietHours(localHour, prefs.quietStartHour, prefs.quietEndHour)
        ) {
            return NotificationBlockReason.QUIET_HOURS
        }

        // Explicit negative feedback on this exact candidate -> 30-day suppression
        val negCandidateAt = ledger.candidateExplicitNegativeAtMs
        if (negCandidateAt != null && negCandidateAt > 0L &&
            (nowMs - negCandidateAt) in 0L until EXPLICIT_NEGATIVE_CANDIDATE_COOLDOWN_MS
        ) {
            return NotificationBlockReason.CANDIDATE_COOLDOWN
        }

        // Two explicit negative signals in the same category within 7 days -> pause category for 7 days
        val negCutoff = nowMs - CATEGORY_NEGATIVE_PAUSE_WINDOW_MS
        val recentCategoryNegatives = ledger.recentCategoryNegativeTimestampsMs.count { ts ->
            ts in negCutoff..nowMs
        }
        if (recentCategoryNegatives >= CATEGORY_NEGATIVE_PAUSE_THRESHOLD) {
            return NotificationBlockReason.CATEGORY_PAUSED
        }

        // Candidate repeat cooldown (14 days for rediscovery, 7 days for other categories)
        val lastCandidateAt = ledger.candidateLastEventAtMs
        val cooldownMs = if (category == NotificationCategory.REDISCOVERY) {
            REDISCOVERY_COOLDOWN_MS
        } else {
            CANDIDATE_COOLDOWN_MS
        }
        if (lastCandidateAt != null && lastCandidateAt > 0L && (nowMs - lastCandidateAt) in 0L until cooldownMs) {
            return NotificationBlockReason.CANDIDATE_COOLDOWN
        }

        // Per-category rolling window cap
        if (category.windowMs > 0L && category.maxPerWindow < Int.MAX_VALUE) {
            val catCutoff = nowMs - category.windowMs
            val catCount = ledger.categoryEventTimestampsMs.count { ts -> ts in catCutoff..nowMs }
            if (catCount >= category.maxPerWindow) {
                return NotificationBlockReason.FREQUENCY_CAP_REACHED
            }
        }

        // Shared global proactive budget + 1/local-day + 24-hour minimum spacing
        if (category.countsTowardGlobalProactiveBudget) {
            val globalCutoff = nowMs - GLOBAL_BUDGET_WINDOW_MS
            val recentGlobal = ledger.globalProactiveEventTimestampsMs.filter { ts ->
                ts in globalCutoff..nowMs
            }
            if (recentGlobal.size >= prefs.effectiveWeeklyBudget()) {
                return NotificationBlockReason.GLOBAL_BUDGET_REACHED
            }
            val latestGlobal = recentGlobal.maxOrNull()
            if (latestGlobal != null) {
                if (isSameLocalDay(latestGlobal, nowMs, timeZone)) {
                    return NotificationBlockReason.DAILY_SPACING
                }
                if ((nowMs - latestGlobal) < MIN_PROACTIVE_SPACING_MS) {
                    return NotificationBlockReason.DAILY_SPACING
                }
            }
        }

        return NotificationBlockReason.ALLOWED
    }
}
