package com.prathyushin.musicgallery.data

/**
 * Carefully bounded notification categories for Music Gallery.
 * Playback controls live on their own Media3 channel (`music_gallery_playback`)
 * and remain active regardless of these settings.
 */
enum class NotificationCategory(
    val channelId: String,
    val channelName: String,
    val channelDescription: String,
    val maxPerWindow: Int,
    val windowMs: Long,
    val respectsQuietHours: Boolean
) {
    NEW_MUSIC(
        channelId = "mg_new_music",
        channelName = "New music and releases",
        channelDescription = "New additions and releases from artists in your open catalogs (max 2 per week)",
        maxPerWindow = 2,
        windowMs = 7L * 24L * 3600L * 1000L,
        respectsQuietHours = true
    ),
    RECOMMENDATIONS(
        channelId = "mg_recommendations",
        channelName = "Music recommendations",
        channelDescription = "Optional playlist and discovery suggestions (max 1 per week)",
        maxPerWindow = 1,
        windowMs = 7L * 24L * 3600L * 1000L,
        respectsQuietHours = true
    ),
    APP_UPDATES(
        channelId = "music_gallery_updates",
        channelName = "App updates",
        channelDescription = "New versions, security fixes, and important feature updates",
        maxPerWindow = 2,
        windowMs = 7L * 24L * 3600L * 1000L,
        respectsQuietHours = true
    ),
    DOWNLOADS(
        channelId = "mg_downloads",
        channelName = "Download and library updates",
        channelDescription = "Immediate notifications when downloads complete, fail, or new library tracks are found",
        maxPerWindow = Int.MAX_VALUE,
        windowMs = 0L,
        respectsQuietHours = false
    ),
    LISTENING_INSIGHTS(
        channelId = "mg_insights",
        channelName = "Listening insights",
        channelDescription = "Monthly listening summaries generated on-device (once per month)",
        maxPerWindow = 1,
        windowMs = 30L * 24L * 3600L * 1000L,
        respectsQuietHours = true
    ),
    ANNOUNCEMENTS(
        channelId = "mg_announcements",
        channelName = "Announcements",
        channelDescription = "Occasional important news from Music Gallery",
        maxPerWindow = 1,
        windowMs = 14L * 24L * 3600L * 1000L,
        respectsQuietHours = true
    )
}

/**
 * User-controlled notification preferences.
 * Defaults follow a quiet, utility-first baseline: downloads, updates, new music,
 * and monthly insights enabled; optional recommendations off by default; quiet hours on.
 */
data class NotificationPreferences(
    val newMusicEnabled: Boolean = true,
    val recommendationsEnabled: Boolean = false,
    val appUpdatesEnabled: Boolean = true,
    val downloadsEnabled: Boolean = true,
    val listeningInsightsEnabled: Boolean = true,
    val announcementsEnabled: Boolean = true,
    val quietHoursEnabled: Boolean = true,
    val quietStartHour: Int = 22,
    val quietEndHour: Int = 8
) {
    fun isCategoryEnabled(category: NotificationCategory): Boolean = when (category) {
        NotificationCategory.NEW_MUSIC -> newMusicEnabled
        NotificationCategory.RECOMMENDATIONS -> recommendationsEnabled
        NotificationCategory.APP_UPDATES -> appUpdatesEnabled
        NotificationCategory.DOWNLOADS -> downloadsEnabled
        NotificationCategory.LISTENING_INSIGHTS -> listeningInsightsEnabled
        NotificationCategory.ANNOUNCEMENTS -> announcementsEnabled
    }
}

enum class NotificationBlockReason {
    ALLOWED,
    CATEGORY_DISABLED,
    QUIET_HOURS,
    FREQUENCY_CAP_REACHED
}

/**
 * Pure, deterministic policy evaluator enforcing user category toggles,
 * rolling frequency caps, and quiet hours.
 */
object NotificationPolicyEngine {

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
}
