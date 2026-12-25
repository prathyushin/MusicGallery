package com.prathyushin.musicgallery

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import com.prathyushin.musicgallery.data.AppCustomization
import com.prathyushin.musicgallery.data.HomeSection
import com.prathyushin.musicgallery.data.SessionStore
import com.prathyushin.musicgallery.playback.AudioStatsExtractor
import com.prathyushin.musicgallery.playback.PlaybackTelemetryBus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BitchordFeaturesTest {

    @OptIn(UnstableApi::class)
    @Test
    fun extractsFlacHiResAudioStatsAccurately() {
        val fmt = Format.Builder()
            .setSampleMimeType(MimeTypes.AUDIO_FLAC)
            .setSampleRate(96_000)
            .setAverageBitrate(2_840_000)
            .setChannelCount(2)
            .setPcmEncoding(C.ENCODING_PCM_24BIT)
            .build()

        val stats = AudioStatsExtractor.fromExoFormat(fmt)
        assertNotNull(stats)
        assertEquals("FLAC", stats!!.format)
        assertEquals("96.0 kHz", stats.sampleRate)
        assertEquals("2840 kbps", stats.bitrate)
        assertEquals("Stereo", stats.channels)
        assertEquals("24-bit", stats.bitDepth)
        assertEquals("FLAC · 24-bit · 96.0 kHz", stats.compactBadge)
    }

    @OptIn(UnstableApi::class)
    @Test
    fun extractsOpusAndVariableBitrateFallbackCleanly() {
        val opus = Format.Builder()
            .setSampleMimeType(MimeTypes.AUDIO_OPUS)
            .setSampleRate(48_000)
            .setPeakBitrate(137_000)
            .setChannelCount(2)
            .build()

        val stats = AudioStatsExtractor.fromExoFormat(opus)!!
        assertEquals("Opus", stats.format)
        assertEquals("48.0 kHz", stats.sampleRate)
        assertEquals("137 kbps", stats.bitrate)
        assertEquals("Stereo", stats.channels)
        assertNull(stats.bitDepth)

        val monoVbr = Format.Builder()
            .setSampleMimeType(MimeTypes.AUDIO_AAC)
            .setSampleRate(44_100)
            .setChannelCount(1)
            .build()
        val monoStats = AudioStatsExtractor.fromExoFormat(monoVbr)!!
        assertEquals("AAC", monoStats.format)
        assertEquals("44.1 kHz", monoStats.sampleRate)
        assertEquals("Variable", monoStats.bitrate)
        assertEquals("Mono", monoStats.channels)
    }

    @Test
    fun telemetryBusPublishesAndResetsAudioStats() {
        val stats = AudioStatsExtractor.fromExoFormat(null, MimeTypes.AUDIO_MPEG)
        assertNotNull(stats)
        PlaybackTelemetryBus.updateAudioStats(stats)
        assertEquals("MP3", PlaybackTelemetryBus.liveAudioStats.value?.format)

        PlaybackTelemetryBus.reset()
        assertNull(PlaybackTelemetryBus.liveAudioStats.value)
    }

    @Test
    fun sessionStorePersistsBluetoothAutoResumeAndAudioInfoPrefs() {
        val store = SessionStore(RuntimeEnvironment.getApplication())
        assertTrue(store.isBluetoothAutoResumeEnabled())
        assertTrue(store.isShowAudioInfoEnabled())
        assertFalse(store.wasPlayingBeforeBtDisconnect())

        store.setBluetoothAutoResumeEnabled(false)
        store.setShowAudioInfoEnabled(false)
        store.setWasPlayingBeforeBtDisconnect(true)

        assertFalse(store.isBluetoothAutoResumeEnabled())
        assertFalse(store.isShowAudioInfoEnabled())
        assertTrue(store.wasPlayingBeforeBtDisconnect())
    }

    @Test
    fun homeSectionOrderReordersAndPersists() {
        val store = SessionStore(RuntimeEnvironment.getApplication())
        val initial = AppCustomization()
        assertEquals(
            listOf(
                HomeSection.SMART_MIXES,
                HomeSection.TRENDING_ONLINE,
                HomeSection.QUICK_PICKS,
                HomeSection.ALBUMS_RAIL,
                HomeSection.RECENTLY_ADDED
            ),
            initial.normalizedHomeSectionOrder()
        )

        val reordered = initial
            .moveHomeSection(4, 0)
            .withSectionEnabled(HomeSection.ALBUMS_RAIL, false)
        assertEquals(HomeSection.RECENTLY_ADDED, reordered.normalizedHomeSectionOrder().first())
        assertFalse(reordered.showAlbumsRail)

        store.saveCustomization(reordered)
        val loaded = store.loadCustomization()
        assertEquals(reordered.normalizedHomeSectionOrder(), loaded.normalizedHomeSectionOrder())
        assertFalse(loaded.showAlbumsRail)
    }
}
