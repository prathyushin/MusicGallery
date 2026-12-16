package com.prathyushin.musicgallery.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OpenMusicCatalogTest {

    @Test
    fun parseSearchResponse_extractsOpenMusicItemsAndLicenses() {
        val sampleJson = """
            {
              "response": {
                "docs": [
                  {
                    "identifier": "chill-lofi-loop-01",
                    "title": "Midnight Rain Loop",
                    "creator": "OpenBeats Collective",
                    "licenseurl": "https://creativecommons.org/publicdomain/zero/1.0/",
                    "downloads": 12450
                  },
                  {
                    "identifier": "piano-etude-cc",
                    "title": ["Morning Etude"],
                    "creator": ["Clara Studio"],
                    "licenseurl": "https://creativecommons.org/licenses/by-sa/4.0/",
                    "downloads": 5100
                  }
                ]
              }
            }
        """.trimIndent()

        val items = OpenMusicCatalog.parseSearchResponse(sampleJson)
        assertEquals(2, items.size)
        assertEquals("Midnight Rain Loop", items[0].title)
        assertEquals("CC0", items[0].licenseBadge)
        assertEquals("https://archive.org/services/img/chill-lofi-loop-01", items[0].artworkUrl)
        assertEquals("Morning Etude", items[1].title)
        assertEquals("CC-BY-SA", items[1].licenseBadge)
    }

    @Test
    fun selectBestAudioFile_prefersShortOrStandardMp3AndEncodesSpaces() {
        val metadataJson = """
            {
              "result": [
                { "name": "cover.jpg", "source": "original" },
                { "name": "01 Short Beat Loop.mp3", "source": "original", "length": "01:45" },
                { "name": "02 Full Hour Mix.ogg", "source": "derivative", "length": "3800.0" }
              ]
            }
        """.trimIndent()

        val resolved = OpenMusicCatalog.selectBestAudioFile("chill-lofi-loop-01", metadataJson)
        assertNotNull(resolved)
        assertEquals("01 Short Beat Loop.mp3", resolved!!.fileName)
        assertEquals(
            "https://archive.org/download/chill-lofi-loop-01/01%20Short%20Beat%20Loop.mp3",
            resolved.streamUrl
        )
        assertEquals(105_000L, resolved.durationMs)
    }

    @Test
    fun deterministicStreamId_isAlwaysNegativeAndStable() {
        val id1 = OpenMusicCatalog.deterministicStreamId("sample-track-1")
        val id2 = OpenMusicCatalog.deterministicStreamId("sample-track-1")
        assertTrue(id1 < 0L)
        assertEquals(id1, id2)
    }

    @Test
    fun buildCatalogQuery_freeMusicArchiveTargetsFmaCollection() {
        val q = OpenMusicCatalog.buildCatalogQuery(OpenMusicCategory.FREE_MUSIC_ARCHIVE)
        assertTrue(q.contains("collection:freemusicarchive"))
        assertTrue(q.contains("format:MP3"))
        assertTrue(q.contains("creativecommons"))
    }

    @Test
    fun buildCatalogQuery_includesUserSearchWithinFma() {
        val q = OpenMusicCatalog.buildCatalogQuery(OpenMusicCategory.FREE_MUSIC_ARCHIVE, "ambient piano")
        assertTrue(q.contains("collection:freemusicarchive"))
        assertTrue(q.contains("title:(ambient piano)"))
    }
}
