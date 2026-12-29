package com.prathyushin.musicgallery.data

import com.prathyushin.musicgallery.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ElasticFuzzySearchEngineTest {

    private fun sampleTrack(id: Long, title: String, artist: String = "Imagine Dragons", album: String = "Evolve") =
        Track(
            id = id,
            title = title,
            artist = artist,
            album = album,
            durationMs = 204_000L
        )

    @Test
    fun `believer spelling mistakes and transpositions autocorrect cleanly`() {
        val corpus = listOf("Believer", "Thunder", "Shape of You", "Faded", "Malare")
        for (typo in listOf("beliver", "beleiver", "bliever", "believr", "beleevr")) {
            val fix = ElasticFuzzySearchEngine.findBestAutocorrect(typo, corpus)
            assertEquals("Expected '$typo' to autocorrect to Believer", "Believer", fix)
        }
    }

    @Test
    fun `first-letter typos resolve via keyboard proximity, phonetic skeleton, and n-grams`() {
        val corpus = listOf("Believer", "Kesariya", "Faded", "Malare", "Illuminati")
        assertEquals("Believer", ElasticFuzzySearchEngine.findBestAutocorrect("veliever", corpus))
        assertEquals("Believer", ElasticFuzzySearchEngine.findBestAutocorrect("neliever", corpus))
        assertEquals("Believer", ElasticFuzzySearchEngine.findBestAutocorrect("geliever", corpus))
        assertEquals("Faded", ElasticFuzzySearchEngine.findBestAutocorrect("phaded", corpus))
        assertEquals("Kesariya", ElasticFuzzySearchEngine.findBestAutocorrect("cesariya", corpus))
    }

    @Test
    fun `mid-title token typo matches multi-word track title`() {
        val tracks = listOf(
            sampleTrack(1L, "Imagine Dragons - Believer", "Imagine Dragons"),
            sampleTrack(2L, "Alan Walker - Faded", "Alan Walker"),
            sampleTrack(3L, "Arijit Singh - Kesariya", "Arijit Singh")
        )
        val hits = ElasticFuzzySearchEngine.searchTracks("veliever", tracks)
        assertTrue("Expected Believer track in fuzzy hits", hits.isNotEmpty())
        assertEquals(1L, hits.first().id)

        val midFix = ElasticFuzzySearchEngine.findBestAutocorrect("veliever", tracks.map { it.title })
        assertEquals("Imagine Dragons - Believer", midFix)
    }

    @Test
    fun `full library beyond 600 tracks is indexed without truncation`() {
        val filler = (1..749).map { idx ->
            sampleTrack(idx.toLong(), "Ambient Study Track $idx", "Studio Artist $idx")
        }
        val target = sampleTrack(750L, "Believer", "Imagine Dragons")
        val allTracks = filler + target

        val result = SmartSearchSuggestionEngine.suggestLocal(
            rawQuery = "veliever",
            section = SearchSection.ALL,
            localTracks = allTracks
        )
        assertEquals("Believer", result.didYouMean)
        assertTrue(
            "Expected local track #750 to appear in suggestions",
            result.suggestions.any { it.text.equals("Believer", ignoreCase = true) }
        )

        val localHits = ElasticFuzzySearchEngine.searchTracks("veliever", allTracks)
        assertNotNull(localHits.firstOrNull { it.id == 750L })
        assertEquals(750L, localHits.first().id)
    }

    @Test
    fun `phonetic artist typo resolves in SmartSearchSuggestionEngine`() {
        val result = SmartSearchSuggestionEngine.suggestLocal(
            rawQuery = "arjit",
            section = SearchSection.ALL
        )
        assertEquals("Arijit Singh", result.didYouMean)
    }
}
