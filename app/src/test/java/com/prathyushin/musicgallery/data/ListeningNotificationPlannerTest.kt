package com.prathyushin.musicgallery.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class ListeningNotificationPlannerTest {

    @Test
    fun suppressesDuringQuietHoursRecentPlayAndCooldownWindow() {
        val now = 1_766_000_000_000L
        // Quiet hours (23:00 inside 22:00..08:00)
        assertTrue(
            ListeningNotificationPlanner.shouldSuppress(
                nowMs = now,
                localHour = 23,
                lastPlayAtMs = 0L,
                lastEngagementSentAtMs = 0L
            )
        )
        // Played 2 hours ago -> suppress
        assertTrue(
            ListeningNotificationPlanner.shouldSuppress(
                nowMs = now,
                localHour = 19,
                lastPlayAtMs = now - 2L * 3600L * 1000L,
                lastEngagementSentAtMs = 0L
            )
        )
        // Sent 10 hours ago -> suppress (18h cap)
        assertTrue(
            ListeningNotificationPlanner.shouldSuppress(
                nowMs = now,
                localHour = 19,
                lastPlayAtMs = now - 24L * 3600L * 1000L,
                lastEngagementSentAtMs = now - 10L * 3600L * 1000L
            )
        )
        // Daytime, idle 20h, last notif 24h ago -> allowed
        assertFalse(
            ListeningNotificationPlanner.shouldSuppress(
                nowMs = now,
                localHour = 19,
                lastPlayAtMs = now - 20L * 3600L * 1000L,
                lastEngagementSentAtMs = now - 24L * 3600L * 1000L
            )
        )
    }

    @Test
    fun plansContextualEngagementPromptsByRhythmAndTime() {
        val sundayRecap = ListeningNotificationPlanner.planPrompt(
            localHour = 19,
            dayOfWeek = Calendar.SUNDAY,
            userName = "Prathyush",
            lastCollectionTitle = "Late Night",
            currentStreakDays = 4,
            playedToday = false,
            weeklyMinutes = 145L,
            hoursSinceLastPlay = 20L,
            listeningFocus = ListeningFocus.BOTH
        )
        assertEquals(EngagementTriggerKind.WEEKLY_RECAP, sundayRecap.kind)
        assertEquals(MusicGalleryNotificationCenter.ACTION_OPEN_STATS, sundayRecap.deepLinkAction)

        val streakNudge = ListeningNotificationPlanner.planPrompt(
            localHour = 19,
            dayOfWeek = Calendar.WEDNESDAY,
            userName = "Prathyush",
            lastCollectionTitle = "Late Night",
            currentStreakDays = 3,
            playedToday = false,
            weeklyMinutes = 40L,
            hoursSinceLastPlay = 22L,
            listeningFocus = ListeningFocus.BOTH
        )
        assertEquals(EngagementTriggerKind.STREAK_RHYTHM, streakNudge.kind)
        assertEquals(MusicGalleryNotificationCenter.ACTION_SURPRISE_ME, streakNudge.deepLinkAction)

        val resume = ListeningNotificationPlanner.planPrompt(
            localHour = 14,
            dayOfWeek = Calendar.TUESDAY,
            userName = "",
            lastCollectionTitle = "Breezy Friday Afternoon",
            currentStreakDays = 0,
            playedToday = false,
            weeklyMinutes = 20L,
            hoursSinceLastPlay = 24L,
            listeningFocus = ListeningFocus.LOCAL_LIBRARY
        )
        assertEquals(EngagementTriggerKind.RESUME_COLLECTION, resume.kind)
        assertEquals(MusicGalleryNotificationCenter.ACTION_RESUME_LAST, resume.deepLinkAction)

        val daylist = ListeningNotificationPlanner.planPrompt(
            localHour = 9,
            dayOfWeek = Calendar.MONDAY,
            userName = "Prathyush",
            lastCollectionTitle = null,
            currentStreakDays = 1,
            playedToday = true,
            weeklyMinutes = 10L,
            hoursSinceLastPlay = 6L,
            listeningFocus = ListeningFocus.BOTH
        )
        assertEquals(EngagementTriggerKind.DAYLIST_READY, daylist.kind)
        assertTrue(daylist.title.contains("Morning Daylist"))
        assertEquals(MusicGalleryNotificationCenter.ACTION_PLAY_DAYLIST, daylist.deepLinkAction)
    }

    @Test
    fun nextTriggerAlwaysRespectsQuietHoursAndIsInFuture() {
        val now = 1_766_000_000_000L
        val next = ListeningNotificationPlanner.computeNextTriggerAtMs(
            nowMs = now,
            preferredHour = 23, // inside 22..8 quiet hours -> shifted to 8 AM
            quietStartHour = 22,
            quietEndHour = 8
        )
        assertTrue(next > now)
        val cal = Calendar.getInstance().apply { timeInMillis = next }
        assertEquals(8, cal.get(Calendar.HOUR_OF_DAY))
    }
}
