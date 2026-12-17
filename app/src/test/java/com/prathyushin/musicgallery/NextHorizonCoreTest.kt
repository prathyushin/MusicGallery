package com.prathyushin.musicgallery

import com.prathyushin.musicgallery.data.CulturalArchivesEngine
import com.prathyushin.musicgallery.playback.AuracastBroadcastManager
import com.prathyushin.musicgallery.playback.AutoEqEngine
import com.prathyushin.musicgallery.playback.AutoEqFilterType
import com.prathyushin.musicgallery.playback.BitPerfectUsbDacEngine
import com.prathyushin.musicgallery.playback.MusicHapticsEngine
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
class NextHorizonCoreTest {

    @Test
    fun autoEq_parsesParametricEqProjectsBandsAndPersistsRouteBinding() {
        val raw = """
            Preamp: -5.2 dB
            Filter 1: ON LSC Fc 105 Hz Gain 4.5 dB Q 0.71
            Filter 2: ON PK Fc 1000 Hz Gain -2.0 dB Q 1.50
            Filter 3: OFF PK Fc 4000 Hz Gain 8.0 dB Q 2.00
            Filter 4: ON HSC Fc 10000 Hz Gain 2.5 dB Q 0.71
        """.trimIndent()

        val profile = AutoEqEngine.parseParametricEq(raw, id = "test_iem", name = "Test IEM", source = "crinacle")
        assertEquals(-5.2f, profile.preampDb, 0.01f)
        assertEquals(4, profile.bands.size)
        assertEquals(AutoEqFilterType.LSC, profile.bands[0].type)
        assertFalse(profile.bands[2].enabled)

        val projected = AutoEqEngine.projectToHardwareBandsMb(
            profile = profile,
            centerFreqsHz = listOf(60, 230, 910, 3600, 14000),
            minMb = -1500,
            maxMb = 1500
        )
        assertEquals(5, projected.size)
        assertTrue("Sub-bass shelf should boost 60 Hz relative to 910 Hz dip", projected[0] > projected[2])

        val ctx = RuntimeEnvironment.getApplication()
        AutoEqEngine.bindProfileToRoute(ctx, "bt_hd600", "sennheiser_hd600")
        assertEquals("sennheiser_hd600", AutoEqEngine.getBoundProfileId(ctx, "bt_hd600"))
    }

    @Test
    fun bitPerfectUsbDacEngine_handlesDisconnectedUsbGracefully() {
        val ctx = RuntimeEnvironment.getApplication()
        val engine = BitPerfectUsbDacEngine(ctx)
        val state = engine.setBitPerfectEnabled(true)
        assertTrue(state.isApiSupported)
        assertFalse(state.usbDacConnected)
        assertFalse(state.bitPerfectEnabled)
    }

    @Test
    fun auracastBauV10_encodesAndParsesPublicAndPrivateSessions() {
        val privateQr = AuracastBroadcastManager.buildAuracastQrPayload(
            broadcastName = "Living Room Hi-Fi",
            broadcastCode = "MG2026",
            broadcastIdHex = "1F2E3D",
            highQualityAudio = true
        )
        assertTrue(privateQr.startsWith("BLUETOOTH:UUID:184F;"))
        assertTrue(privateQr.contains("BI:1F2E3D;"))
        assertTrue(privateQr.contains("HQ:1;"))
        assertTrue(privateQr.contains("BC:"))
        assertTrue(privateQr.endsWith(";;"))

        val decodedPrivate = AuracastBroadcastManager.parseBauUri(privateQr)
        assertNotNull(decodedPrivate)
        assertEquals("Living Room Hi-Fi", decodedPrivate?.broadcastName)
        assertEquals("1F2E3D", decodedPrivate?.broadcastIdHex)
        assertEquals("MG2026", decodedPrivate?.broadcastCode)
        assertTrue(decodedPrivate?.highQualityAudio == true)

        val publicQr = AuracastBroadcastManager.buildAuracastQrPayload(
            broadcastName = "Open Studio",
            broadcastCode = null,
            broadcastIdHex = "00AABB"
        )
        assertFalse(publicQr.contains("BC:"))
        val decodedPublic = AuracastBroadcastManager.parseBauUri(publicQr)
        assertEquals("Open Studio", decodedPublic?.broadcastName)
        assertNull(decodedPublic?.broadcastCode)
    }

    @Test
    fun culturalArchives_parsesWikipediaNationalJukeboxAndImslp() {
        val wikiJson = """
            {
              "title": "A. R. Rahman",
              "description": "Indian music composer",
              "extract": "Allah Rakha Rahman is an Indian music composer, record producer, singer, and songwriter.",
              "thumbnail": { "source": "https://upload.wikimedia.org/sample.jpg" },
              "content_urls": { "mobile": { "page": "https://en.m.wikipedia.org/wiki/A._R._Rahman" } }
            }
        """.trimIndent()
        val note = CulturalArchivesEngine.parseWikipediaSummaryJson(wikiJson)
        assertNotNull(note)
        assertEquals("A. R. Rahman", note?.title)
        assertEquals("Indian music composer", note?.subtitle)
        assertTrue(note?.canonicalUrl?.startsWith("https://") == true)

        val locJson = """
            {
              "results": [
                {
                  "id": "jukebox-1",
                  "title": "Rhapsody Acoustic 1918",
                  "date": "1918-05-12",
                  "contributor": ["Victor Orchestra"],
                  "url": "https://www.loc.gov/item/jukebox-1/"
                },
                {
                  "id": "jukebox-2",
                  "title": "Later Recording 1925",
                  "date": "1925-03-01",
                  "contributor": ["Studio Ensemble"],
                  "url": "https://www.loc.gov/item/jukebox-2/"
                }
              ]
            }
        """.trimIndent()
        val pdOnly = CulturalArchivesEngine.parseNationalJukeboxJson(locJson, publicDomainOnly = true)
        assertEquals(1, pdOnly.size)
        assertEquals("Rhapsody Acoustic 1918", pdOnly.first().title)
        assertEquals(1918, pdOnly.first().year)
        assertTrue(pdOnly.first().isPublicDomainPre1923)

        val imslpJson = """
            ["Moonlight Sonata", ["Piano Sonata No.14, Op.27 No.2 (Beethoven, Ludwig van)"], [""], ["https://imslp.org/wiki/Piano_Sonata_No.14,_Op.27_No.2_(Beethoven,_Ludwig_van)"]]
        """.trimIndent()
        val scores = CulturalArchivesEngine.parseImslpOpenSearchJson(imslpJson)
        assertEquals(1, scores.size)
        assertTrue(scores.first().url.startsWith("https://imslp.org/"))
    }

    @Test
    fun musicHaptics_pwlePulseDoesNotThrowWhenDisabledOrUnsupported() {
        val ctx = RuntimeEnvironment.getApplication()
        val haptics = MusicHapticsEngine()
        haptics.setEnabled(false)
        haptics.pulseBeatEnvelope(ctx, intensity = 0.8f, sharpness = 0.5f)
        assertFalse(MusicHapticsEngine.isPwleSupported()) // Robolectric @Config(sdk = [34])
    }
}
