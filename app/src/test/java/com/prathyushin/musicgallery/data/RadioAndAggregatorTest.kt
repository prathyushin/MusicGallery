package com.prathyushin.musicgallery.data

import com.prathyushin.musicgallery.playback.LocalAndStreamDataSourceFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RadioAndAggregatorTest {

    @Test
    fun rejectsCleartextHttpAndPlaylistWrappersInRadioUrls() {
        assertFalse(RadioMusicCatalogClient.isPlayableHttpsRadioUrl("http://stream.example.com/radio"))
        assertFalse(RadioMusicCatalogClient.isPlayableHttpsRadioUrl("https://stream.example.com/listen.pls"))
        assertFalse(RadioMusicCatalogClient.isPlayableHttpsRadioUrl("https://stream.example.com/listen.m3u"))
        assertFalse(RadioMusicCatalogClient.isPlayableHttpsRadioUrl("https://127.0.0.1/radio"))

        assertTrue(RadioMusicCatalogClient.isPlayableHttpsRadioUrl("https://ice2.somafm.com/groovesalad-128-mp3"))
        assertTrue(RadioMusicCatalogClient.isPlayableHttpsRadioUrl("https://stream.radioparadise.com/aac-320"))
        assertTrue(RadioMusicCatalogClient.isPlayableHttpsRadioUrl("https://live.example.com/stream.m3u8"))
    }

    @Test
    fun curatedHttpsRadioStationsAreAllPlayableHttps() {
        assertTrue(RadioMusicCatalogClient.CURATED_HTTPS_STATIONS.size >= 8)
        RadioMusicCatalogClient.CURATED_HTTPS_STATIONS.forEach { station ->
            assertTrue(
                "Curated station must be playable HTTPS: ${station.streamUrl}",
                RadioMusicCatalogClient.isPlayableHttpsRadioUrl(station.streamUrl)
            )
            assertEquals("Live Radio", station.provider)
        }
    }

    @Test
    fun liveRadioBypassDetectsUnboundedStreamsAndNotStaticTracks() {
        assertTrue(LocalAndStreamDataSourceFactory.isLikelyLiveRadioUrl("https://ice2.somafm.com/groovesalad-128-mp3"))
        assertTrue(LocalAndStreamDataSourceFactory.isLikelyLiveRadioUrl("https://stream.radioparadise.com/aac-320"))
        assertTrue(LocalAndStreamDataSourceFactory.isLikelyLiveRadioUrl("https://example.com/live/channel.m3u8"))

        assertFalse(LocalAndStreamDataSourceFactory.isLikelyLiveRadioUrl("https://archive.org/download/id/song.mp3"))
        assertFalse(LocalAndStreamDataSourceFactory.isLikelyLiveRadioUrl("https://discoveryprovider.audius.co/v1/tracks/abc/stream?app_name=MusicGallery"))
    }

    @Test
    fun megaAggregatorInterleavesAndDeduplicatesAcrossProviders() {
        val audius = listOf(
            LegalCatalogTrack(id = "a1", provider = "Audius", title = "Sunset Drive", artist = "Kochi Beats", streamUrl = "https://a.example/1", durationMs = 180_000L),
            LegalCatalogTrack(id = "a2", provider = "Audius", title = "Monsoon Tape", artist = "Wave Lab", streamUrl = "https://a.example/2", durationMs = 195_000L)
        )
        val ccmixter = listOf(
            LegalCatalogTrack(id = "c1", provider = "ccMixter", title = "Sunset Drive", artist = "Kochi Beats", streamUrl = "https://c.example/dup", durationMs = 180_000L),
            LegalCatalogTrack(id = "c2", provider = "ccMixter", title = "Acoustic Breeze", artist = "Indie Folk", streamUrl = "https://c.example/2", durationMs = 210_000L)
        )
        val openverse = listOf(
            LegalCatalogTrack(id = "o1", provider = "Openverse", title = "Midnight Piano", artist = "CC Artist", streamUrl = "https://o.example/1", durationMs = 200_000L)
        )

        val merged = FreeMusicMegaAggregator.interleaveDeduplicated(listOf(audius, ccmixter, openverse))
        assertEquals(4, merged.size) // 5 total minus 1 duplicate ("Sunset Drive" by "Kochi Beats")
        assertEquals("Audius", merged[0].provider)
        assertEquals("Openverse", merged[1].provider)
        assertEquals("Audius", merged[2].provider)
        assertEquals("ccMixter", merged[3].provider)
    }
}
