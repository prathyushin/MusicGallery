package com.prathyushin.musicgallery.playback

import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.radio.HybridEndlessQueueEngine
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class QueueVibeAndLanguageCohesionTest {

    private fun ytTrack(id: Long, title: String, artist: String, album: String = ""): Track = Track(
        id = id,
        title = title,
        artist = artist,
        album = album,
        durationMs = 240_000L,
        contentUri = "ytclient://vid_$id",
        stableTrackKey = "youtube_music:vid_$id"
    )

    private fun openTrack(id: Long, title: String, artist: String, album: String = "Audius"): Track = Track(
        id = id,
        title = title,
        artist = artist,
        album = album,
        durationMs = 210_000L,
        contentUri = "mg-stream://audius/$id",
        stableTrackKey = "open:audius:$id"
    )

    @Before
    fun setUp() {
        UnifiedQueueRepository.resetForTesting()
        UnifiedPlaybackCoordinator.resetForTesting()
    }

    @After
    fun tearDown() {
        UnifiedQueueRepository.resetForTesting()
        UnifiedPlaybackCoordinator.resetForTesting()
    }

    @Test
    fun detectLanguageFamily_identifiesRomanizedMalayalamHindiTamilAndEnglish() {
        assertEquals("malayalam", HybridEndlessQueueEngine.detectLanguageFamily(ytTrack(-1, "Malare", "Vijay Yesudas", "Premam")))
        assertEquals("hindi", HybridEndlessQueueEngine.detectLanguageFamily(ytTrack(-2, "Tum Hi Ho", "Arijit Singh", "Aashiqui 2")))
        assertEquals("tamil", HybridEndlessQueueEngine.detectLanguageFamily(ytTrack(-3, "Why This Kolaveri Di", "Anirudh Ravichander", "3")))
        assertEquals("english", HybridEndlessQueueEngine.detectLanguageFamily(ytTrack(-4, "Espresso", "Sabrina Carpenter", "Short n' Sweet")))
    }

    @Test
    fun malayalamMelodySeed_blocksMismatchedLanguageAndHypeTracksFromQueue() {
        val seed = ytTrack(-10, "Malare", "Vijay Yesudas", "Premam")
        val goodMl1 = ytTrack(-11, "Aaradhike", "Sooraj Santhosh", "Ambili")
        val goodMl2 = ytTrack(-12, "Darshana", "Hesham Abdul Wahab", "Hridayam")
        val badEnglishOpen = openTrack(-20, "Midnight Synth Wave", "Unknown Indie Producer", "Audius")
        val badHindi = ytTrack(-21, "Tum Hi Ho", "Arijit Singh", "Aashiqui 2")
        val badHypeTrap = ytTrack(-22, "Rage Drill Trap Phonk", "DJ Hype", "Gym Workout")
        val badEnglishPop = ytTrack(-23, "Blinding Lights", "The Weeknd", "After Hours")

        val queue = VibeLockedMasterConductor.buildVibeLockedMixedQueue(
            seed = seed,
            localPool = emptyList(),
            openPool = listOf(badEnglishOpen),
            ytPool = listOf(badHindi, badHypeTrap, badEnglishPop, goodMl1, goodMl2),
            limit = 10
        )

        assertEquals(seed.id, queue.first().id)
        val upcoming = queue.drop(1)
        assertEquals(2, upcoming.size)
        assertTrue(upcoming.all { it.id == goodMl1.id || it.id == goodMl2.id })
        assertFalse(upcoming.any { it.id == badEnglishOpen.id || it.id == badHindi.id || it.id == badHypeTrap.id || it.id == badEnglishPop.id })
    }

    @Test
    fun replaceAutoTailPreservingManual_upgradesQueueWithLiveRelatedTracks() {
        val seed = ytTrack(-100, "Malare", "Vijay Yesudas", "Premam")
        val oldWeakAuto = ytTrack(-101, "Old Leftover", "Sushin Shyam", "Old")
        val userManualPick = ytTrack(-102, "Darshana", "Hesham Abdul Wahab", "Hridayam")
        val freshRelated1 = ytTrack(-103, "Aaradhike", "Sooraj Santhosh", "Ambili")
        val freshRelated2 = ytTrack(-104, "Jeevamshamayi", "Shreya Ghoshal, Harisankar", "Theevandi")

        val gen = UnifiedQueueRepository.setQueue(
            tracks = listOf(seed, oldWeakAuto),
            activeIndex = 0,
            route = PlaybackRoute.YOUTUBE_VISIBLE_PLAYER,
            seedOrigin = QueueOrigin.SEED,
            upcomingOrigin = QueueOrigin.AUTO_RECOMMENDED
        )
        UnifiedQueueRepository.playNext(userManualPick)

        val replaced = UnifiedQueueRepository.replaceAutoTailPreservingManual(
            upcomingTracks = listOf(freshRelated1, freshRelated2),
            expectedGeneration = gen
        )

        assertEquals(2, replaced)
        val entries = UnifiedQueueRepository.state.value.entries
        assertEquals(4, entries.size)
        assertEquals(seed.id, entries[0].track.id)
        assertEquals(userManualPick.id, entries[1].track.id)
        assertEquals(QueueOrigin.MANUAL, entries[1].origin)
        assertEquals(freshRelated1.id, entries[2].track.id)
        assertEquals(freshRelated2.id, entries[3].track.id)
    }
}
