package com.prathyushin.musicgallery

import com.prathyushin.musicgallery.data.CoverArtFetcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverArtFetcherTest {

    @Test
    fun buildCleanSearchQuery_stripsQuotesBitrateAndExtensions() {
        val q = CoverArtFetcher.buildCleanSearchQuery(
            title = "01 - \"Kiss Me\" (Official Video) [320kbps].mp3",
            artist = "Sixpence None The Richer"
        )
        assertEquals("Kiss Me Sixpence None The Richer", q)
    }

    @Test
    fun buildCleanSearchQuery_dropsUnknownArtist() {
        val q = CoverArtFetcher.buildCleanSearchQuery(
            title = "Naadan Vibe_HD.flac",
            artist = "<unknown>"
        )
        assertEquals("Naadan Vibe HD", q)
    }

    @Test
    fun parseItunesSearchJson_upgradesToHighResAndFiltersUnsafeUrls() {
        val sample = """
            {
              "resultCount": 2,
              "results": [
                {
                  "trackName": "In Da Club",
                  "artistName": "50 Cent",
                  "collectionName": "Get Rich or Die Tryin'",
                  "artworkUrl100": "https://is1-ssl.mzstatic.com/image/thumb/Music/v4/100x100bb.jpg"
                },
                {
                  "trackName": "Bad",
                  "artistName": "Local",
                  "artworkUrl100": "http://127.0.0.1/evil.jpg"
                }
              ]
            }
        """.trimIndent()
        val parsed = CoverArtFetcher.parseItunesSearchJson(sample)
        assertEquals(1, parsed.size)
        assertTrue(parsed.first().artworkUrl.contains("600x600bb.jpg"))
        assertEquals("50 Cent", parsed.first().artist)
    }
}
