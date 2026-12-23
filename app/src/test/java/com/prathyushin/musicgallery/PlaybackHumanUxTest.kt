package com.prathyushin.musicgallery

import com.prathyushin.musicgallery.playback.PREVIOUS_RESTART_THRESHOLD_MS
import com.prathyushin.musicgallery.playback.clampSeekTarget
import com.prathyushin.musicgallery.playback.shouldRestartOnPrevious
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackHumanUxTest {

    @Test
    fun previousTrack_restartsCurrentSongAfterThreeSecondsAndJumpsBackBefore() {
        // First 3 seconds with a previous track -> jump back to previous song
        assertFalse(shouldRestartOnPrevious(positionMs = 0L, hasPreviousTrack = true))
        assertFalse(shouldRestartOnPrevious(positionMs = 2_500L, hasPreviousTrack = true))
        assertFalse(shouldRestartOnPrevious(positionMs = PREVIOUS_RESTART_THRESHOLD_MS, hasPreviousTrack = true))

        // Past 3 seconds -> restart current song at 0:00 (Apple Music / Spotify UX)
        assertTrue(shouldRestartOnPrevious(positionMs = PREVIOUS_RESTART_THRESHOLD_MS + 1L, hasPreviousTrack = true))
        assertTrue(shouldRestartOnPrevious(positionMs = 120_000L, hasPreviousTrack = true))

        // First track in queue always restarts instead of no-oping
        assertTrue(shouldRestartOnPrevious(positionMs = 500L, hasPreviousTrack = false))
    }

    @Test
    fun seekTarget_clampsCleanlyWithinTrackDuration() {
        assertEquals(0L, clampSeekTarget(-10_000L, durationMs = 180_000L))
        assertEquals(45_000L, clampSeekTarget(45_000L, durationMs = 180_000L))
        assertEquals(180_000L, clampSeekTarget(210_000L, durationMs = 180_000L))

        // Live stream / unknown duration (0) only clamps negative values
        assertEquals(0L, clampSeekTarget(-500L, durationMs = 0L))
        assertEquals(95_000L, clampSeekTarget(95_000L, durationMs = 0L))
    }
}
