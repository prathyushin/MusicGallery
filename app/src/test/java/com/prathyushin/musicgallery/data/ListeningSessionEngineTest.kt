package com.prathyushin.musicgallery.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ListeningSessionEngineTest {

    @Test
    fun meaningfulSessionRequiresTwoTracksOrFiveMinutes() {
        assertFalse(ListeningSessionEngine.isMeaningfulSession(tracksPlayed = 1, minutesListened = 3))
        assertTrue(ListeningSessionEngine.isMeaningfulSession(tracksPlayed = 2, minutesListened = 2))
        assertTrue(ListeningSessionEngine.isMeaningfulSession(tracksPlayed = 1, minutesListened = 5))
    }

    @Test
    fun weeklyGoalProgressAndLibraryExploredClampSafely() {
        assertEquals(0.5f, ListeningSessionEngine.weeklyGoalProgress(90L, 180), 0.001f)
        assertEquals(1.0f, ListeningSessionEngine.weeklyGoalProgress(400L, 180), 0.001f)
        assertEquals(0, ListeningSessionEngine.libraryExploredPercent(5, 0))
        assertEquals(50, ListeningSessionEngine.libraryExploredPercent(25, 50))
        assertEquals(100, ListeningSessionEngine.libraryExploredPercent(60, 50))
    }

    @Test
    fun homePrimaryActionPrioritizesContextAndReducesFrictionToFirstPlay() {
        val emptyLib = ListeningSessionEngine.resolveHomePrimaryAction(
            focus = ListeningFocus.BOTH,
            lastCollection = null,
            daylistTitle = null,
            daylistCount = 0,
            localTrackCount = 0,
            recentTrack = null
        )
        assertEquals(PrimaryActionKind.DISCOVER_OPEN_MUSIC, emptyLib.kind)

        val resume = ListeningSessionEngine.resolveHomePrimaryAction(
            focus = ListeningFocus.LOCAL_LIBRARY,
            lastCollection = "Late Night Mix" to "Playlist",
            daylistTitle = "Breezy Afternoon",
            daylistCount = 20,
            localTrackCount = 120,
            recentTrack = null
        )
        assertEquals(PrimaryActionKind.RESUME_LAST, resume.kind)
        assertEquals("Late Night Mix", resume.title)

        val daylist = ListeningSessionEngine.resolveHomePrimaryAction(
            focus = ListeningFocus.BOTH,
            lastCollection = null,
            daylistTitle = "Breezy Afternoon",
            daylistCount = 20,
            localTrackCount = 120,
            recentTrack = null
        )
        assertEquals(PrimaryActionKind.PLAY_DAYLIST, daylist.kind)
    }

    @Test
    fun streakGraceDaysBridgeSingleMissedDayWithoutResetting() {
        val dayMs = 86_400_000L
        val nowMs = 1_766_000_000_000L
        // Active today, missed yesterday, active 2 days ago and 3 days ago
        val events = listOf(
            MusicGalleryDatabase.PlayEventRow(trackId = 1L, artist = "Artist A", durationMs = 200_000L, playedAt = nowMs),
            MusicGalleryDatabase.PlayEventRow(trackId = 2L, artist = "Artist B", durationMs = 200_000L, playedAt = nowMs - 2 * dayMs),
            MusicGalleryDatabase.PlayEventRow(trackId = 3L, artist = "Artist C", durationMs = 200_000L, playedAt = nowMs - 3 * dayMs)
        )
        val result = RecapEngine.computeStreaksAndBadges(events, nowMs = nowMs)
        assertEquals(3, result.currentStreakDays)
        assertEquals(1, result.graceDaysUsed)
        assertEquals(1, result.graceDaysRemaining)
        assertEquals(3, result.uniqueTracksPlayed)
    }
}
