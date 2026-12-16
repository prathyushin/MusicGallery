package com.prathyushin.musicgallery.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.robolectric.RuntimeEnvironment
import com.prathyushin.musicgallery.model.Track
import java.io.File
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NetworkAudioClientsTest {

    @Test
    fun normalizeServerUrl_addsHttpsAndStripsTrailingSlash() {
        assertEquals("https://music.example.com", SelfHostedMusicClient.normalizeServerUrl("music.example.com/"))
        assertEquals("http://192.168.1.50:4533", SelfHostedMusicClient.normalizeServerUrl("http://192.168.1.50:4533///"))
        assertEquals("", SelfHostedMusicClient.normalizeServerUrl("   "))
    }

    @Test
    fun subsonicAuthParams_generatesValidSaltedMd5Token() {
        val params = SelfHostedMusicClient.subsonicAuthParams("prathyush", "secret", "abc123")
        val expectedToken = SelfHostedMusicClient.md5Hex("secretabc123")
        assertTrue(params.contains("u=prathyush"))
        assertTrue(params.contains("t=$expectedToken"))
        assertTrue(params.contains("s=abc123"))
        assertTrue(params.contains("v=1.16.1"))
        assertTrue(params.contains("f=json"))
    }

    @Test
    fun parseRadioStationsJson_filtersInvalidAndConvertsToTrack() {
        val sampleJson = """
            [
              {
                "stationuuid": "uuid-1",
                "name": "Lofi Beats Radio",
                "url_resolved": "https://stream.example.org/lofi.mp3",
                "country": "India",
                "tags": "lofi,chill",
                "bitrate": 128,
                "favicon": "https://stream.example.org/icon.png"
              },
              {
                "stationuuid": "uuid-bad",
                "name": "Broken",
                "url_resolved": "ftp://invalid"
              }
            ]
        """.trimIndent()
        val stations = RadioBrowserClient.parseStationsJson(sampleJson)
        assertEquals(1, stations.size)
        val track = RadioBrowserClient.toTrack(stations.first())
        assertEquals("Lofi Beats Radio", track.title)
        assertEquals("India", track.artist)
        assertEquals("https://stream.example.org/lofi.mp3", track.contentUri)
        assertTrue(track.id < 0L)
    }

    @Test
    fun parseSubsonicSongsJson_buildsStreamAndCoverUrls() {
        val sampleJson = """
            {
              "subsonic-response": {
                "status": "ok",
                "randomSongs": {
                  "song": [
                    {
                      "id": "tr-42",
                      "title": "Midnight Drive",
                      "artist": "Synth Artist",
                      "album": "Neon Nights",
                      "duration": 215,
                      "coverArt": "al-9",
                      "bitRate": 320
                    }
                  ]
                }
              }
            }
        """.trimIndent()
        val tracks = SelfHostedMusicClient.parseSubsonicSongsJson(sampleJson, "https://navi.local", "u=a&t=b&s=c&f=json")
        assertEquals(1, tracks.size)
        assertEquals("Midnight Drive", tracks.first().title)
        assertEquals(215_000L, tracks.first().durationMs)
        assertTrue(tracks.first().contentUri!!.startsWith("https://navi.local/rest/stream.view?id=tr-42"))
        assertTrue(tracks.first().artworkUri!!.startsWith("https://navi.local/rest/getCoverArt.view?id=al-9"))
    }

    @Test
    fun parseJellyfinItemsJson_buildsUniversalAudioStreamUrl() {
        val sampleJson = """
            {
              "Items": [
                {
                  "Id": "jf-99",
                  "Name": "Ocean Rain",
                  "Artists": ["Ambient Lab"],
                  "Album": "Calm",
                  "RunTimeTicks": 1800000000
                }
              ]
            }
        """.trimIndent()
        val tracks = SelfHostedMusicClient.parseJellyfinItemsJson(sampleJson, "https://jf.local", "user1", "tok123")
        assertEquals(1, tracks.size)
        assertEquals("Ocean Rain", tracks.first().title)
        assertEquals("Ambient Lab", tracks.first().artist)
        assertEquals(180_000L, tracks.first().durationMs)
        assertTrue(tracks.first().contentUri!!.contains("/Audio/jf-99/universal"))
        assertTrue(tracks.first().contentUri!!.contains("api_key=tok123"))
    }

    @Test
    fun selfHostedOfflineCache_resolvesAndRemovesCachedTrack() {
        val ctx = RuntimeEnvironment.getApplication()
        val track = Track(
            id = -3_123_456L,
            title = "Cached Track",
            artist = "Indie Artist",
            album = "Navidrome",
            durationMs = 120_000L,
            contentUri = "https://navi.local/rest/stream.view?id=1",
            albumId = 1L,
            folderPath = "Self-Hosted",
            folderName = "Self-Hosted",
            filePath = "https://navi.local/rest/stream.view?id=1"
        )
        val cacheDir = File(ctx.filesDir, "self_hosted_cache").apply { mkdirs() }
        val audioFile = File(cacheDir, "track_3123456.audio")
        audioFile.writeBytes(ByteArray(2048) { 7 })
        SelfHostedOfflineCache.saveTrackMetadata(ctx, track)

        assertTrue(SelfHostedOfflineCache.isCached(ctx, track.id))
        assertTrue(SelfHostedOfflineCache.cacheSizeBytes(ctx) >= 2048L)
        val resolved = SelfHostedOfflineCache.cachedTrackOrOriginal(ctx, track)
        assertTrue(resolved.contentUri!!.startsWith("file://"))
        assertEquals(1, SelfHostedOfflineCache.loadCachedTracks(ctx).size)

        SelfHostedOfflineCache.removeCachedTrack(ctx, track.id)
        assertFalse(SelfHostedOfflineCache.isCached(ctx, track.id))
        assertEquals(0, SelfHostedOfflineCache.loadCachedTracks(ctx).size)
    }
}
