package com.prathyushin.musicgallery

import com.prathyushin.musicgallery.data.NotificationBlockReason
import com.prathyushin.musicgallery.data.NotificationCategory
import com.prathyushin.musicgallery.data.NotificationPolicyEngine
import com.prathyushin.musicgallery.data.NotificationPreferences
import com.prathyushin.musicgallery.playback.MusicPlaybackService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationPolicyEngineTest {

    @Test
    fun disabledCategoryIsBlocked() {
        val prefs = NotificationPreferences(recommendationsEnabled = false)
        val result = NotificationPolicyEngine.evaluate(
            category = NotificationCategory.RECOMMENDATIONS,
            prefs = prefs,
            recentDeliveryTimestampsMs = emptyList(),
            nowMs = 1_000_000L,
            localHour = 14
        )
        assertEquals(NotificationBlockReason.CATEGORY_DISABLED, result)
    }

    @Test
    fun quietHoursBlockNonUrgentCategoriesButAllowDownloads() {
        val prefs = NotificationPreferences(quietHoursEnabled = true, quietStartHour = 22, quietEndHour = 8)
        assertTrue(NotificationPolicyEngine.isWithinQuietHours(23, 22, 8))
        assertTrue(NotificationPolicyEngine.isWithinQuietHours(3, 22, 8))
        assertFalse(NotificationPolicyEngine.isWithinQuietHours(10, 22, 8))

        val discoveryAtNight = NotificationPolicyEngine.evaluate(
            category = NotificationCategory.NEW_MUSIC,
            prefs = prefs,
            recentDeliveryTimestampsMs = emptyList(),
            nowMs = 1_000_000L,
            localHour = 23
        )
        assertEquals(NotificationBlockReason.QUIET_HOURS, discoveryAtNight)

        val downloadAtNight = NotificationPolicyEngine.evaluate(
            category = NotificationCategory.DOWNLOADS,
            prefs = prefs,
            recentDeliveryTimestampsMs = emptyList(),
            nowMs = 1_000_000L,
            localHour = 23
        )
        assertEquals(NotificationBlockReason.ALLOWED, downloadAtNight)
    }

    @Test
    fun rollingWeeklyAndMonthlyCapsAreEnforced() {
        val prefs = NotificationPreferences(
            newMusicEnabled = true,
            listeningInsightsEnabled = true,
            quietHoursEnabled = false
        )
        val dayMs = 24L * 3600L * 1000L
        val now = 100L * dayMs

        // New music capped at 2 per 7 days
        val twoRecent = listOf(now - 2 * dayMs, now - 4 * dayMs)
        assertEquals(
            NotificationBlockReason.FREQUENCY_CAP_REACHED,
            NotificationPolicyEngine.evaluate(NotificationCategory.NEW_MUSIC, prefs, twoRecent, now, 12)
        )
        // Once one ages past 7 days, allowed again
        val oneRecentOneOld = listOf(now - 2 * dayMs, now - 9 * dayMs)
        assertEquals(
            NotificationBlockReason.ALLOWED,
            NotificationPolicyEngine.evaluate(NotificationCategory.NEW_MUSIC, prefs, oneRecentOneOld, now, 12)
        )

        // Monthly listening recap capped at 1 per 30 days
        assertEquals(
            NotificationBlockReason.FREQUENCY_CAP_REACHED,
            NotificationPolicyEngine.evaluate(
                NotificationCategory.LISTENING_INSIGHTS,
                prefs,
                listOf(now - 10 * dayMs),
                now,
                12
            )
        )
        assertEquals(
            NotificationBlockReason.ALLOWED,
            NotificationPolicyEngine.evaluate(
                NotificationCategory.LISTENING_INSIGHTS,
                prefs,
                listOf(now - 32 * dayMs),
                now,
                12
            )
        )
    }

    @Test
    fun playbackChannelRemainsSeparateFromAllCategoryChannels() {
        NotificationCategory.entries.forEach { cat ->
            assertNotEquals(MusicPlaybackService.CHANNEL_ID, cat.channelId)
        }
    }
}
