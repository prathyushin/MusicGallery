package com.prathyushin.musicgallery.radio

import com.prathyushin.musicgallery.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HybridEndlessQueueEngineTest {

    private fun onlineTrack(
        id: Long,
        title: String,
        artist: String,
        album: String = "Lo-Fi",
        durationMs: Long = 200_000L
    ) = Track(
        id = id,
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        contentUri = "https://discoveryprovider.audius.co/v1/tracks/$id/stream?app_name=MusicGallery",
        folderName = "Audius"
    )

    private fun offlineTrack(
        id: Long,
        title: String,
        artist: String,
        album: String = "Local Album",
        durationMs: Long = 205_000L
    ) = Track(
        id = id,
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        contentUri = "content://media/external/audio/media/$id",
        folderName = "Music"
    )

    @Test
    fun detectsOnlineAndLiveRadioTracks() {
        val stream = onlineTrack(-101L, "Midnight Lo-Fi", "Kochi Beats")
        val local = offlineTrack(101L, "Local Song", "Local Artist")
        val radio = Track(
            id = -202L,
            title = "Club FM",
            artist = "India",
            album = "Live Radio",
            durationMs = 0L,
            contentUri = "https://radio.example/stream",
            folderName = "Live Radio"
        )

        assertTrue(HybridEndlessQueueEngine.isOnlineTrack(stream))
        assertFalse(HybridEndlessQueueEngine.isOnlineTrack(local))
        assertTrue(HybridEndlessQueueEngine.isLiveRadioTrack(radio))
        assertFalse(HybridEndlessQueueEngine.isLiveRadioTrack(stream))
    }

    @Test
    fun buildsModeAwareDiscoveryQueriesWithEndlessFallback() {
        val seed = onlineTrack(-1L, "Monsoon Rain", "Kochi LoFi", album = "Malayalam Chill")
        val deepDive = HybridEndlessQueueEngine.buildDiscoveryQueries(
            seed = seed,
            topArtistNames = listOf("A. R. Rahman"),
            config = AlgorithmConfig(radioMode = RadioEngineMode.ARTIST_DEEP_DIVE),
            pageIndex = 0
        )
        assertEquals("Kochi LoFi", deepDive.first())
        assertTrue(deepDive.last().isEmpty()) // Trending fallback always present

        val discovery = HybridEndlessQueueEngine.buildDiscoveryQueries(
            seed = seed,
            topArtistNames = listOf("A. R. Rahman"),
            config = AlgorithmConfig(radioMode = RadioEngineMode.DISCOVERY_EXPLORER),
            pageIndex = 2
        )
        assertEquals("Malayalam Chill", discovery.first())
        assertTrue(discovery.size >= 4)
    }

    @Test
    fun blendsOnlineTracksWithMatchingOfflineTracksAndSkipsUnrelatedOffline() {
        val seed = onlineTrack(-10L, "Rainy Lofi Beats", "Synthwave Lab", album = "Lofi Chill", durationMs = 190_000L)

        val onlinePool = listOf(
            onlineTrack(-11L, "Night Chill Study", "Artist A", album = "Lofi Chill", durationMs = 195_000L),
            onlineTrack(-12L, "Rainy Study Tape", "Artist B", album = "Lofi Chill", durationMs = 188_000L),
            onlineTrack(-13L, "Soft Lofi Breeze", "Artist C", album = "Chillhop", durationMs = 192_000L),
            onlineTrack(-14L, "Warm Cassette", "Artist D", album = "Lofi Chill", durationMs = 200_000L)
        )

        val offlinePool = listOf(
            // High match: matching vibe/album + favorite
            offlineTrack(1L, "Monsoon Lofi Drift", "Local Chill", album = "Lofi Chill", durationMs = 192_000L),
            // Unrelated offline track: completely different tokens & duration, not favorite/top artist
            offlineTrack(2L, "Heavy Death Metal Anthem", "Doom Screamer", album = "Dark Abyss", durationMs = 520_000L)
        )

        val blended = HybridEndlessQueueEngine.blendOnlineAndOffline(
            seed = seed,
            onlineCandidates = onlinePool,
            offlineLibrary = offlinePool,
            excludedIds = emptySet(),
            topArtistNames = listOf("Local Chill"),
            favoriteIds = setOf(1L),
            config = AlgorithmConfig(radioMode = RadioEngineMode.BALANCED, artistDiversityWindow = 3),
            batchSize = 5
        )

        assertEquals(5, blended.size)
        // Should contain matching offline track (id = 1)
        assertTrue(blended.any { it.id == 1L })
        // Should NOT include unrelated offline track (id = 2)
        assertFalse(blended.any { it.id == 2L })
        // First tracks should be online so online playback continues naturally
        assertTrue(HybridEndlessQueueEngine.isOnlineTrack(blended.first()))
    }

    @Test
    fun enforcesArtistDiversityAndExcludesAlreadyQueuedIds() {
        val seed = onlineTrack(-1L, "Dreamy Synth", "Artist X", album = "Synthwave")
        val onlinePool = listOf(
            onlineTrack(-2L, "Track 1", "Artist Y", album = "Synthwave"),
            onlineTrack(-3L, "Track 2", "Artist Y", album = "Synthwave"),
            onlineTrack(-4L, "Track 3", "Artist Z", album = "Synthwave"),
            onlineTrack(-5L, "Track 4", "Artist W", album = "Synthwave")
        )

        val result = HybridEndlessQueueEngine.blendOnlineAndOffline(
            seed = seed,
            onlineCandidates = onlinePool,
            offlineLibrary = emptyList(),
            excludedIds = setOf(-5L),
            config = AlgorithmConfig(artistDiversityWindow = 3),
            batchSize = 3
        )

        assertFalse(result.any { it.id == -5L })
        // Artist Y shouldn't appear back-to-back while Artist Z is available
        assertEquals(3, result.size)
        assertTrue(result[0].artist != result[1].artist)
    }

    @Test
    fun skipLearningPenalizesSkippedArtists() {
        val seed = onlineTrack(-1L, "Calm Piano", "Pianist A", album = "Ambient")
        val skipped = onlineTrack(-2L, "Calm Piano II", "Skipped Artist", album = "Ambient")
        val normal = onlineTrack(-3L, "Calm Piano III", "Fresh Artist", album = "Ambient")

        val skippedScore = HybridEndlessQueueEngine.scoreCandidate(
            seed = seed,
            candidate = skipped,
            topArtistNames = emptySet(),
            favoriteIds = emptySet(),
            skippedArtists = setOf("skipped artist"),
            config = AlgorithmConfig(skipLearningEnabled = true)
        )
        val normalScore = HybridEndlessQueueEngine.scoreCandidate(
            seed = seed,
            candidate = normal,
            topArtistNames = emptySet(),
            favoriteIds = emptySet(),
            skippedArtists = setOf("skipped artist"),
            config = AlgorithmConfig(skipLearningEnabled = true)
        )
        assertTrue(normalScore > skippedScore)
    }

    @org.junit.Test
    fun computeRotatedOffset_wrapsCleanlyForInfiniteJourneys() {
        val offsets = (0..40).map { HybridEndlessQueueEngine.computeRotatedOffset(it) }
        org.junit.Assert.assertTrue(offsets.all { it in 0 until 240 })
        org.junit.Assert.assertNotEquals(offsets[15], offsets[20])
        org.junit.Assert.assertEquals(offsets[0], offsets[16])
    }
}
