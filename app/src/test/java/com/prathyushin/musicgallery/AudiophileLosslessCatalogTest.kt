package com.prathyushin.musicgallery

import com.prathyushin.musicgallery.data.AudiophileCollection
import com.prathyushin.musicgallery.data.AudiophileLosslessCatalog
import com.prathyushin.musicgallery.data.InputSanitizer
import com.prathyushin.musicgallery.data.OpenMusicCatalog
import com.prathyushin.musicgallery.data.OpenMusicCategory
import com.prathyushin.musicgallery.data.RadioMusicCatalogClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudiophileLosslessCatalogTest {

    @Test
    fun archiveFlacQuery_24BitMasters_requires24BitFlacAndNotMp3() {
        val q = AudiophileLosslessCatalog.buildArchiveFlacQuery(
            collection = AudiophileCollection.MASTERS_24BIT,
            userQuery = "piano"
        )
        assertTrue(q.contains("""format:"24bit Flac""""))
        assertTrue(q.contains("title:(piano)"))
        assertFalse("Hi-Res query must never require MP3", q.contains("format:MP3"))
    }

    @Test
    fun openMusicCatalog_hiResFlacCategory_doesNotForceMp3() {
        val q = OpenMusicCatalog.buildCatalogQuery(OpenMusicCategory.HI_RES_FLAC, "jazz")
        assertTrue(q.contains("""format:"24bit Flac""""))
        assertFalse("HI_RES_FLAC category must not force format:MP3", q.contains("format:MP3"))
    }

    @Test
    fun detectAudiophileBadge_identifies24BitSampleRatesAndLosslessFormats() {
        assertEquals(
            "HI-RES 24-BIT / 192kHz FLAC",
            AudiophileLosslessCatalog.detectAudiophileBadge("01_symphony_24bit_192khz.flac")
        )
        assertEquals(
            "HI-RES 24-BIT / 96kHz FLAC",
            AudiophileLosslessCatalog.detectAudiophileBadge("track01_24-96.flac")
        )
        assertEquals(
            "HI-RES 24-BIT FLAC",
            AudiophileLosslessCatalog.detectAudiophileBadge("live_set.flac", "24bit Flac")
        )
        assertEquals(
            "FLAC · LOSSLESS",
            AudiophileLosslessCatalog.detectAudiophileBadge("02_acoustic.flac", "Flac")
        )
        assertEquals(
            "WAV · UNCOMPRESSED",
            AudiophileLosslessCatalog.detectAudiophileBadge("master.wav")
        )
    }

    @Test
    fun isLosslessFilename_acceptsLosslessAndRejectsLossy() {
        assertTrue(AudiophileLosslessCatalog.isLosslessFilename("track.flac"))
        assertTrue(AudiophileLosslessCatalog.isLosslessFilename("MASTER.WAV"))
        assertTrue(AudiophileLosslessCatalog.isLosslessFilename("song.alac"))
        assertTrue(AudiophileLosslessCatalog.isLosslessFilename("studio.aiff"))
        assertFalse(AudiophileLosslessCatalog.isLosslessFilename("song.mp3"))
        assertFalse(AudiophileLosslessCatalog.isLosslessFilename("stream.aac"))
    }

    @Test
    fun curatedLosslessFlacStations_areAllSafePublicHttpsStreams() {
        assertTrue(AudiophileLosslessCatalog.CURATED_LOSSLESS_FLAC_STATIONS.size >= 4)
        AudiophileLosslessCatalog.CURATED_LOSSLESS_FLAC_STATIONS.forEach { st ->
            assertTrue("Expected safe HTTPS URL: ${st.streamUrl}", InputSanitizer.isSafePublicHttpsUrl(st.streamUrl))
            assertTrue("Expected FLAC badge: ${st.licenseBadge}", st.licenseBadge.contains("FLAC"))
        }
    }

    @Test
    fun radioPlayableHttpsGuard_acceptsHttpsFlacAndRejectsCleartextAndPlaylistWrappers() {
        assertTrue(RadioMusicCatalogClient.isPlayableHttpsRadioUrl("https://stream.radioparadise.com/flac"))
        assertTrue(RadioMusicCatalogClient.isPlayableHttpsRadioUrl("https://stream.radioparadise.com/mellow-flac"))
        assertFalse(RadioMusicCatalogClient.isPlayableHttpsRadioUrl("http://127.0.0.1/stream.flac"))
        assertFalse(RadioMusicCatalogClient.isPlayableHttpsRadioUrl("https://example.org/playlist.pls"))
    }
}
