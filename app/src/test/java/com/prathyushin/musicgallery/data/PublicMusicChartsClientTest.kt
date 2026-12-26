package com.prathyushin.musicgallery.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class PublicMusicChartsClientTest {

    @Test
    fun parseItunesRssJson_extractsEntriesAndUpgradesArtwork() {
        val json = """
            {
              "feed": {
                "entry": [
                  {
                    "im:name": { "label": "Illuminati (From Aavesham)" },
                    "im:artist": { "label": "Sushin Shyam & Dabzee" },
                    "im:collection": { "im:name": { "label": "Aavesham" } },
                    "category": { "attributes": { "label": "Malayalam" } },
                    "im:image": [
                      { "label": "https://is1-ssl.mzstatic.com/image/thumb/60x60bb.jpg" },
                      { "label": "https://is1-ssl.mzstatic.com/image/thumb/170x170bb.jpg" }
                    ],
                    "link": [
                      { "attributes": { "rel": "alternate", "type": "text/html", "href": "https://music.apple.com/in/album/1" } },
                      { "attributes": { "rel": "enclosure", "type": "audio/x-m4a", "href": "https://audio-ssl.itunes.apple.com/preview.m4a" } }
                    ]
                  }
                ]
              }
            }
        """.trimIndent()

        val entries = PublicMusicChartsClient.parseItunesRssJson(json, limit = 10)
        assertEquals(1, entries.size)
        val first = entries.first()
        assertEquals(1, first.rank)
        assertEquals("Illuminati (From Aavesham)", first.title)
        assertEquals("Sushin Shyam & Dabzee", first.artist)
        assertEquals("Aavesham", first.album)
        assertEquals("Malayalam", first.genre)
        assertTrue(first.artworkUrl.contains("600x600bb"))
        assertEquals("https://audio-ssl.itunes.apple.com/preview.m4a", first.previewUrl)
    }

    @Test
    fun parseDeezerChartJson_extractsGlobalTracks() {
        val json = """
            {
              "data": [
                {
                  "title": "Blinding Lights",
                  "preview": "https://cdns-preview.dzcdn.net/stream/preview.mp3",
                  "artist": { "name": "The Weeknd" },
                  "album": {
                    "title": "After Hours",
                    "cover_xl": "https://e-cdns-images.dzcdn.net/images/cover/1000x1000.jpg"
                  }
                }
              ]
            }
        """.trimIndent()

        val entries = PublicMusicChartsClient.parseDeezerChartJson(json, limit = 10)
        assertEquals(1, entries.size)
        assertEquals("Blinding Lights", entries[0].title)
        assertEquals("The Weeknd", entries[0].artist)
        assertEquals("After Hours", entries[0].album)
        assertEquals("https://e-cdns-images.dzcdn.net/images/cover/1000x1000.jpg", entries[0].artworkUrl)
        assertEquals("https://cdns-preview.dzcdn.net/stream/preview.mp3", entries[0].previewUrl)
    }

    @Test
    fun scoreChartMatch_ranksExactMatchHigherThanUnrelatedTrack() {
        val entry = PublicChartEntry(
            rank = 1,
            title = "Illuminati (From Aavesham)",
            artist = "Sushin Shyam"
        )
        val exactScore = PublicMusicChartsClient.scoreChartMatch(
            entry = entry,
            candidateTitle = "Illuminati",
            candidateArtist = "Sushin Shyam"
        )
        val unrelatedScore = PublicMusicChartsClient.scoreChartMatch(
            entry = entry,
            candidateTitle = "Midnight Rain Lo-Fi",
            candidateArtist = "Chillhop Beats"
        )
        assertTrue("Exact match should score >= 0.85, was $exactScore", exactScore >= 0.85)
        assertTrue("Unrelated match should score < 0.2, was $unrelatedScore", unrelatedScore < 0.2)
    }

    @Test
    fun malformedJson_returnsEmptySafely() {
        assertTrue(PublicMusicChartsClient.parseItunesRssJson("{not-json}").isEmpty())
        assertTrue(PublicMusicChartsClient.parseDeezerChartJson("").isEmpty())
    }
}
