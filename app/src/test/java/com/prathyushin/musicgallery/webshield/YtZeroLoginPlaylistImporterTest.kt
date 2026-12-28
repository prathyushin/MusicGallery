package com.prathyushin.musicgallery.webshield

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class YtZeroLoginPlaylistImporterTest {

    @Test
    fun extractPlaylistIdHandlesAllUrlFormatsAndBareIds() {
        assertEquals(
            "PL1234567890abcdef",
            YtZeroLoginPlaylistImporter.extractPlaylistId(
                "https://music.youtube.com/playlist?list=PL1234567890abcdef&si=xyz987"
            )
        )
        assertEquals(
            "PLabcdef1234567890",
            YtZeroLoginPlaylistImporter.extractPlaylistId(
                "https://www.youtube.com/watch?v=dQw4w9WgXcQ&list=PLabcdef1234567890"
            )
        )
        assertEquals(
            "OLAK5uy_k9876543210xyz",
            YtZeroLoginPlaylistImporter.extractPlaylistId("OLAK5uy_k9876543210xyz")
        )
        assertNull(YtZeroLoginPlaylistImporter.extractPlaylistId("https://example.com/no-playlist"))
        assertNull(YtZeroLoginPlaylistImporter.extractPlaylistId("   "))
    }

    @Test
    fun parseBrowsePlaylistJsonExtractsTitleTracksAndContinuation() {
        val sampleJson = """
            {
              "header": {
                "musicDetailHeaderRenderer": {
                  "title": { "runs": [ { "text": "Malayalam Roadtrip" } ] }
                }
              },
              "contents": {
                "items": [
                  {
                    "musicResponsiveListItemRenderer": {
                      "playlistItemData": { "videoId": "malare12345" },
                      "flexColumns": [
                        { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [ { "text": "Malare" } ] } } },
                        { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [ { "text": "Vijay Yesudas · 5:14" } ] } } }
                      ],
                      "thumbnail": {
                        "musicThumbnailRenderer": {
                          "thumbnail": { "thumbnails": [ { "url": "https://lh3.googleusercontent.com/abc=w60-h60" } ] }
                        }
                      }
                    }
                  },
                  {
                    "playlistVideoRenderer": {
                      "videoId": "aaraadhike99",
                      "title": { "runs": [ { "text": "Aaradhike" } ] },
                      "shortBylineText": { "runs": [ { "text": "Sooraj Santhosh - Topic" } ] },
                      "lengthText": { "simpleText": "4:21" },
                      "thumbnail": { "thumbnails": [ { "url": "https://i.ytimg.com/vi/aaraadhike99/hqdefault.jpg" } ] }
                    }
                  }
                ],
                "continuations": [
                  { "nextContinuationData": { "continuation": "CONT_TOKEN_PAGE_2" } }
                ]
              }
            }
        """.trimIndent()

        val parsed = YtZeroLoginPlaylistImporter.parseBrowsePlaylistJson(sampleJson)
        assertEquals("Malayalam Roadtrip", parsed.title)
        assertEquals("CONT_TOKEN_PAGE_2", parsed.continuationToken)
        assertEquals(2, parsed.tracks.size)
        assertTrue(parsed.tracks.any { it.videoId == "malare12345" && it.title == "Malare" && it.durationSec == 314 })
        assertTrue(parsed.tracks.any { it.videoId == "aaraadhike99" && it.artist == "Sooraj Santhosh" && it.durationSec == 261 })
    }
}
