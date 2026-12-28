package com.prathyushin.musicgallery.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class YoutubeOfficialCatalogClientTest {

    @Test
    fun parseIso8601DurationHandlesHoursMinutesSeconds() {
        assertEquals(237, YoutubeOfficialCatalogClient.parseIso8601DurationSec("PT3M57S"))
        assertEquals(3725, YoutubeOfficialCatalogClient.parseIso8601DurationSec("PT1H2M5S"))
        assertEquals(45, YoutubeOfficialCatalogClient.parseIso8601DurationSec("PT45S"))
        assertEquals(180, YoutubeOfficialCatalogClient.parseIso8601DurationSec("PT3M"))
        assertEquals(0, YoutubeOfficialCatalogClient.parseIso8601DurationSec(""))
        assertEquals(0, YoutubeOfficialCatalogClient.parseIso8601DurationSec("invalid"))
        assertEquals("3:57", YoutubeOfficialCatalogClient.formatDurationSec(237))
        assertEquals("1:02:05", YoutubeOfficialCatalogClient.formatDurationSec(3725))
    }

    @Test
    fun parseVideosResponseDecodesEntitiesCleansTopicAndSkipsShorts() {
        val json = """
            {
              "items": [
                {
                  "id": "dQw4w9WgXcQ",
                  "snippet": {
                    "title": "Malayalam &amp; Melody &#39;Hit&#39;",
                    "channelTitle": "Vidyasagar - Topic",
                    "thumbnails": { "high": { "url": "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg" } }
                  },
                  "contentDetails": { "duration": "PT4M12S" }
                },
                {
                  "id": "shortClip123",
                  "snippet": {
                    "title": "Promo Short",
                    "channelTitle": "Promo Channel"
                  },
                  "contentDetails": { "duration": "PT28S" }
                }
              ]
            }
        """.trimIndent()

        val tracks = YoutubeOfficialCatalogClient.parseVideosResponseJson(json)
        assertEquals(1, tracks.size)
        val first = tracks.first()
        assertEquals("dQw4w9WgXcQ", first.videoId)
        assertEquals("Malayalam & Melody 'Hit'", first.title)
        assertEquals("Vidyasagar", first.artist)
        assertEquals(252, first.durationSec)
        assertEquals("4:12", first.durationText)
    }

    @Test
    fun parseSearchAndVideoDurationsMergeCleanly() {
        val searchJson = """
            {
              "items": [
                {
                  "id": { "videoId": "abc12345678" },
                  "snippet": {
                    "title": "Koothara Breeze",
                    "channelTitle": "Sushin Shyam - Topic"
                  }
                }
              ]
            }
        """.trimIndent()
        val durationsJson = """
            {
              "items": [
                { "id": "abc12345678", "contentDetails": { "duration": "PT3M45S" } }
              ]
            }
        """.trimIndent()

        val searchTracks = YoutubeOfficialCatalogClient.parseSearchResponseJson(searchJson)
        val durations = YoutubeOfficialCatalogClient.parseVideoDurationsJson(durationsJson)
        assertEquals(1, searchTracks.size)
        assertEquals("Sushin Shyam", searchTracks.first().artist)
        assertTrue(searchTracks.first().artworkUrl.contains("abc12345678"))
        assertEquals(225, durations["abc12345678"])
    }
}
