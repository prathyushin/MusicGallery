package com.prathyushin.musicgallery.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class YoutubeSandboxBridgeTest {

    @Test
    fun sandboxTrack_usesDeterministicNegativeIdAndSandboxUri() {
        val t1 = YoutubeSandboxBridge.buildSandboxTrack("dQw4w9WgXcQ", "Never Gonna Give You Up", "Rick Astley")
        val t2 = YoutubeSandboxBridge.buildSandboxTrack("dQw4w9WgXcQ", "Never Gonna Give You Up", "Rick Astley")

        assertTrue(t1.id < 0L)
        assertEquals(t1.id, t2.id)
        assertTrue(YoutubeSandboxBridge.isSandboxTrack(t1))
        assertEquals("dQw4w9WgXcQ", YoutubeSandboxBridge.extractVideoIdFromUri(t1.contentUri))
        assertTrue(LibraryAudioFilter.isStreamTrack(t1.id, t1.contentUri))
        assertFalse(YoutubeSandboxBridge.isSandboxUri("https://example.com/song.mp3"))
        assertNull(YoutubeSandboxBridge.extractVideoIdFromUri("content://media/123"))
    }

    @Test
    fun parsePlaylistsJson_extractsPlaylistsAndCounts() {
        val json = """
            {
              "items": [
                {
                  "id": "PL12345",
                  "snippet": {
                    "title": "Late Night Drive &amp; Vibes",
                    "description": "Chill synthwave",
                    "thumbnails": {
                      "high": { "url": "https://i.ytimg.com/vi/abc/hqdefault.jpg" }
                    }
                  },
                  "contentDetails": { "itemCount": 24 }
                }
              ]
            }
        """.trimIndent()

        val playlists = YoutubeSandboxBridge.parsePlaylistsJson(json)
        assertEquals(1, playlists.size)
        assertEquals("PL12345", playlists[0].id)
        assertEquals("Late Night Drive & Vibes", playlists[0].title)
        assertEquals(24, playlists[0].itemCount)
        assertEquals("https://i.ytimg.com/vi/abc/hqdefault.jpg", playlists[0].thumbnailUrl)
    }

    @Test
    fun parsePlaylistItemsJson_skipsDeletedAndCleansTopicArtist() {
        val json = """
            {
              "items": [
                {
                  "snippet": {
                    "title": "Illuminati",
                    "videoOwnerChannelTitle": "Sushin Shyam - Topic",
                    "resourceId": { "videoId": "tOM-nWPcR4U" },
                    "thumbnails": { "medium": { "url": "https://i.ytimg.com/vi/tOM-nWPcR4U/mqdefault.jpg" } }
                  }
                },
                {
                  "snippet": {
                    "title": "Deleted video",
                    "resourceId": { "videoId": "deleted12345" }
                  }
                }
              ]
            }
        """.trimIndent()

        val items = YoutubeSandboxBridge.parsePlaylistItemsJson(json)
        assertEquals(1, items.size)
        assertEquals("tOM-nWPcR4U", items[0].videoId)
        assertEquals("Illuminati", items[0].title)
        assertEquals("Sushin Shyam", items[0].artist)
    }
}
