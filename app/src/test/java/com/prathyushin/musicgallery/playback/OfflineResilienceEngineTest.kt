package com.prathyushin.musicgallery.playback

import com.prathyushin.musicgallery.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineResilienceEngineTest {

    private val onlineHypeSeed = Track(
        id = -2_000_001L,
        title = "Illuminati Party Anthem",
        artist = "Sushin Shyam",
        album = "Aavesham",
        durationMs = 210_000L,
        contentUri = "jiosaavn://js_hype_1",
        stableTrackKey = "jiosaavn:js_hype_1"
    )

    private val localHypeMatch = Track(
        id = 101L,
        title = "Armadham Club Mix",
        artist = "Pranavam Sasi",
        album = "Aavesham",
        durationMs = 205_000L,
        contentUri = "content://media/external/audio/media/101",
        stableTrackKey = "local:101"
    )

    private val localSadBallad = Track(
        id = 102L,
        title = "Heartbreak Lullaby Sad Piano",
        artist = "Quiet Pianist",
        album = "Lonely Tears",
        durationMs = 240_000L,
        contentUri = "content://media/external/audio/media/102",
        stableTrackKey = "local:102"
    )

    private val ytOnlineTrack = Track(
        id = -1_000_001L,
        title = "Jaada Dance Beat",
        artist = "Sushin Shyam",
        album = "Aavesham",
        durationMs = 195_000L,
        contentUri = "ytclient://abc12345678",
        stableTrackKey = "youtube_music:abc12345678"
    )

    @Test
    fun midTrackStallTracker_allowsBufferedAudioThenFiresOnceWhenBufferRunsDryOffline() {
        val tracker = MidTrackStallTracker(offlineStallThresholdMs = 4_500L)

        // Car enters forest at t=1000ms, song still playing from buffer (40.0s -> 42.0s)
        assertFalse(tracker.onPoll("song1", currentSec = 40.0, isPlaying = true, isOnline = false, userPaused = false, nowMs = 1_000L))
        assertFalse(tracker.onPoll("song1", currentSec = 42.0, isPlaying = true, isOnline = false, userPaused = false, nowMs = 3_000L))

        // Buffer runs dry at 42.0s -> stalled for 3s (still below 4.5s threshold)
        assertFalse(tracker.onPoll("song1", currentSec = 42.0, isPlaying = false, isOnline = false, userPaused = false, nowMs = 6_000L))

        // Stalled for 5s while offline -> triggers failover exactly once!
        assertTrue(tracker.onPoll("song1", currentSec = 42.0, isPlaying = false, isOnline = false, userPaused = false, nowMs = 8_000L))

        // Subsequent polls for same track do not re-trigger
        assertFalse(tracker.onPoll("song1", currentSec = 42.0, isPlaying = false, isOnline = false, userPaused = false, nowMs = 10_000L))
    }

    @Test
    fun midTrackStallTracker_neverTriggersWhenUserPausedOrWhenOnline() {
        val tracker = MidTrackStallTracker(offlineStallThresholdMs = 4_500L)
        assertFalse(tracker.onPoll("song1", currentSec = 10.0, isPlaying = false, isOnline = false, userPaused = true, nowMs = 1_000L))
        assertFalse(tracker.onPoll("song1", currentSec = 10.0, isPlaying = false, isOnline = false, userPaused = true, nowMs = 20_000L))
        assertFalse(tracker.onPoll("song1", currentSec = 10.0, isPlaying = false, isOnline = true, userPaused = false, nowMs = 40_000L))
    }

    @Test
    fun findNextPlayableIndex_skipsOnlineTracksInDeadZoneAndLandsOnLocal() {
        val queue = listOf(onlineHypeSeed, ytOnlineTrack, localHypeMatch)
        // Offline: skips index 1 (ytOnlineTrack) and jumps directly to index 2 (localHypeMatch)
        assertEquals(2, OfflineResilienceEngine.findNextPlayableIndex(queue, startIndex = 0, delta = +1, isOnline = false))
        // Online: advances normally to index 1
        assertEquals(1, OfflineResilienceEngine.findNextPlayableIndex(queue, startIndex = 0, delta = +1, isOnline = true))
    }

    @Test
    fun buildOfflineFailoverPlan_tier1VibeLockedLocalMatchesCarEnergyAndBlocksSadWhiplash() {
        val plan = OfflineResilienceEngine.buildOfflineFailoverPlan(
            seed = onlineHypeSeed,
            localLibrary = listOf(localHypeMatch, localSadBallad),
            outputCategory = AudioOutputCategory.CAR_AUDIO
        )
        assertEquals(OfflineFallbackTier.VIBE_LOCKED_LOCAL, plan.tier)
        assertTrue(plan.tracks.any { it.id == localHypeMatch.id })
        assertFalse(plan.tracks.any { it.id == localSadBallad.id })
    }

    @Test
    fun buildOfflineFailoverPlan_tier2ClosestEnergyFallbackWhenNoStrictMatch() {
        val plan = OfflineResilienceEngine.buildOfflineFailoverPlan(
            seed = onlineHypeSeed,
            localLibrary = listOf(localSadBallad),
            outputCategory = AudioOutputCategory.CAR_AUDIO
        )
        assertEquals(OfflineFallbackTier.CLOSEST_ENERGY_LOCAL, plan.tier)
        assertEquals(listOf(localSadBallad), plan.tracks)
    }

    @Test
    fun buildOfflineFailoverPlan_tier3EmptyLocalLibraryPausesCleanly() {
        val plan = OfflineResilienceEngine.buildOfflineFailoverPlan(
            seed = onlineHypeSeed,
            localLibrary = emptyList(),
            outputCategory = AudioOutputCategory.CAR_AUDIO
        )
        assertEquals(OfflineFallbackTier.NO_LOCAL_TRACKS, plan.tier)
        assertTrue(plan.tracks.isEmpty())
    }
}
