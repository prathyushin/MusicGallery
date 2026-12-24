package com.prathyushin.musicgallery

import com.prathyushin.musicgallery.radio.CanonicalTrackMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CanonicalTrackMatcherTest {

    private data class MockSong(
        val id: String,
        val title: String,
        val artist: String,
        val durationMs: Long
    )

    @Test
    fun matchesIndicAndEnglishSpellingVariantsWithNoisyTags() {
        val official = MockSong("1", "Aaradhike", "Sooraj Santhosh", 242_000L)
        val noisyUpload = MockSong(
            "2",
            "Aradhike (Official Video) [4K] | Ambili ft. Madhuvanthi",
            "Sooraj Santosh",
            244_000L
        )

        val sim = CanonicalTrackMatcher.similarityScore(
            official.title, official.artist, official.durationMs,
            noisyUpload.title, noisyUpload.artist, noisyUpload.durationMs
        )
        assertTrue("Expected high similarity for spelling variant, got $sim", sim >= 0.90f)
        assertEquals(
            CanonicalTrackMatcher.canonicalKey(official.title, official.artist),
            CanonicalTrackMatcher.canonicalKey(noisyUpload.title, noisyUpload.artist)
        )
    }

    @Test
    fun foldsInitialsAndPhoneticArtistSpellings() {
        val sim = CanonicalTrackMatcher.similarityScore(
            "Munbe Vaa", "A. R. Rahman", 358_000L,
            "Munbe Va (Full Song) [HD]", "AR Rehman", 360_000L
        )
        assertTrue("Expected A. R. Rahman / AR Rehman match, got $sim", sim >= 0.88f)
    }

    @Test
    fun deduplicatesInternetFeedPreferringCleanOriginalTitle() {
        val feed = listOf(
            MockSong("noisy", "Kesariya (Official Video) [4K] - Brahmastra", "Arijit Singh", 268_000L),
            MockSong("clean", "Kesaria", "Arijit Singh", 269_000L),
            MockSong("acoustic", "Kesariya (Acoustic)", "Arijit Singh", 240_000L),
            MockSong("other", "Blinding Lights", "The Weeknd", 200_000L)
        )

        val deduped = CanonicalTrackMatcher.deduplicatePreferOriginal(
            items = feed,
            titleOf = { it.title },
            artistOf = { it.artist },
            durationOf = { it.durationMs }
        )

        // Noisy + clean merge into clean; Acoustic stays separate because variantTag != null
        assertEquals(3, deduped.size)
        assertTrue(deduped.any { it.id == "clean" })
        assertTrue(deduped.none { it.id == "noisy" })
        assertTrue(deduped.any { it.id == "acoustic" })
    }

    @Test
    fun matchesInternetSongAgainstLocalLibraryCatalog() {
        val localLibrary = listOf(
            MockSong("local_1", "Blinding Lights", "The Weeknd", 200_000L),
            MockSong("local_2", "Aaradhike", "Sooraj Santhosh", 242_000L)
        )

        val hit = CanonicalTrackMatcher.matchToCatalog(
            queryTitle = "Blinding Lites (Official Audio)",
            queryArtist = "Weeknd",
            queryDurationMs = 202_000L,
            catalog = localLibrary,
            titleOf = { it.title },
            artistOf = { it.artist },
            durationOf = { it.durationMs }
        )
        assertNotNull(hit)
        assertEquals("local_1", hit!!.matchedItem.id)

        val miss = CanonicalTrackMatcher.matchToCatalog(
            queryTitle = "Completely Different Song",
            queryArtist = "Other Band",
            queryDurationMs = 180_000L,
            catalog = localLibrary,
            titleOf = { it.title },
            artistOf = { it.artist },
            durationOf = { it.durationMs }
        )
        assertNull(miss)
    }
}
