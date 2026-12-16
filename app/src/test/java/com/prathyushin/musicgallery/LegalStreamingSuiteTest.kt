package com.prathyushin.musicgallery

import android.net.Uri
import org.robolectric.RuntimeEnvironment
import com.prathyushin.musicgallery.data.AppCustomization
import com.prathyushin.musicgallery.data.AudioTechnicalInfo
import com.prathyushin.musicgallery.data.AudiusCatalogClient
import com.prathyushin.musicgallery.data.SessionStore
import com.prathyushin.musicgallery.data.UiDesignStyle
import com.prathyushin.musicgallery.ui.screens.GalleryStudioPlayerHelpers
import com.prathyushin.musicgallery.data.CcMixterCatalogClient
import com.prathyushin.musicgallery.data.CommercialRemotesStore
import com.prathyushin.musicgallery.data.FederatedPodClient
import com.prathyushin.musicgallery.data.IndicSearchDatabase
import com.prathyushin.musicgallery.data.InputSanitizer
import com.prathyushin.musicgallery.data.JamendoCatalogClient
import com.prathyushin.musicgallery.data.LegalCatalogCredStore
import com.prathyushin.musicgallery.data.LibriVoxCatalogClient
import com.prathyushin.musicgallery.data.LicensingReportStore
import com.prathyushin.musicgallery.data.LyricsParser
import com.prathyushin.musicgallery.data.MusopenCommonsClient
import com.prathyushin.musicgallery.data.OpenMusicCatalog
import com.prathyushin.musicgallery.data.OpenMusicCategory
import com.prathyushin.musicgallery.data.PodcastIndexClient
import com.prathyushin.musicgallery.data.RadioGenre
import com.prathyushin.musicgallery.data.SoloistConfig
import com.prathyushin.musicgallery.data.WebVideoCompanionHelper
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.playback.DualAudioCacheManager
import com.prathyushin.musicgallery.playback.MgStreamUriResolver
import com.prathyushin.musicgallery.playback.PlaybackTelemetryBus
import com.prathyushin.musicgallery.radio.AlgorithmConfig
import com.prathyushin.musicgallery.radio.IndexedTrack
import com.prathyushin.musicgallery.radio.RadioEngineMode
import com.prathyushin.musicgallery.radio.RadioQueueRanker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LegalStreamingSuiteTest {

    @Test
    fun mgUri_roundTripAndValidation() {
        val uriStr = MgStreamUriResolver.buildMgUri("RadioBrowser", "abc-123-uuid")
        assertEquals("mg://radiobrowser/abc-123-uuid", uriStr)
        val parsed = MgStreamUriResolver.parseMgUri(Uri.parse(uriStr))
        assertEquals("radiobrowser" to "abc-123-uuid", parsed)
        assertNull(MgStreamUriResolver.parseMgUri(Uri.parse("https://example.com/song.mp3")))
        assertNull(MgStreamUriResolver.parseMgUri(Uri.parse("mg://audius/")))
    }

    @Test
    fun dualCache_enforcesLicenseGate() {
        assertTrue(DualAudioCacheManager.isPersistentDownloadPermitted("archive", "CC-BY", true))
        assertTrue(DualAudioCacheManager.isPersistentDownloadPermitted("librivox", "Public Domain", true))
        assertFalse(DualAudioCacheManager.isPersistentDownloadPermitted("jamendo", "CC-BY", audiodownloadAllowed = false))
        assertFalse(DualAudioCacheManager.isPersistentDownloadPermitted("radiobrowser", "Live", true))
        assertFalse(DualAudioCacheManager.isPersistentDownloadPermitted("spotify", "Commercial", true))
        assertFalse(DualAudioCacheManager.isPersistentDownloadPermitted("youtube", "Commercial", true))
    }

    @Test
    fun ssrfPublicHttpsValidation_blocksPrivateHosts() {
        assertTrue(InputSanitizer.isSafePublicHttpsUrl("https://api.audius.co/v1/tracks"))
        assertFalse(InputSanitizer.isSafePublicHttpsUrl("http://api.audius.co/v1/tracks"))
        assertFalse(InputSanitizer.isSafePublicHttpsUrl("https://localhost:8080/stream"))
        assertFalse(InputSanitizer.isSafePublicHttpsUrl("https://127.0.0.1/stream"))
        assertFalse(InputSanitizer.isSafePublicHttpsUrl("https://192.168.1.10/stream"))
        assertFalse(InputSanitizer.isSafePublicHttpsUrl("https://10.0.0.5/stream"))
        assertFalse(InputSanitizer.isSafePublicHttpsUrl("https://172.16.0.5/stream"))
    }

    @Test
    fun indicSearchDatabase_indexesAndSearchesMalayalamAndLatin() {
        val ctx = RuntimeEnvironment.getApplication()
        val db = IndicSearchDatabase(ctx)
        val tracks = listOf(
            Track(id = 101L, title = "പ്രണയം മഴ", artist = "K.J. Yesudas", album = "Malayalam Classics", albumId = 1L, durationMs = 220_000L),
            Track(id = 102L, title = "Raga Bhairavi", artist = "Ravi Shankar", album = "Hindustani", albumId = 2L, durationMs = 300_000L)
        )
        db.indexTracks(tracks)

        val malayalamHits = db.searchTrackIds("പ്രണയം")
        assertTrue(101L in malayalamHits)

        val artistHits = db.searchTrackIds("Yesudas")
        assertTrue(101L in artistHits)

        val ragaHits = db.searchTrackIds("Bhairavi")
        assertTrue(102L in ragaHits)

        assertEquals("\"malayalam\"* AND \"song\"*", IndicSearchDatabase.buildFtsPrefixQuery("malayalam* \"song\""))
    }

    @Test
    fun audiusAndJamendoParsers_handleValidAndRestrictedTracks() {
        val audiusJson = """
            {"data":[
              {"id":"a1","title":"Neon Monsoon","duration":185,"is_streamable":true,"is_downloadable":false,"user":{"name":"Asha"},"artwork":{"480x480":"https://cdn.audius.co/a1.jpg"}},
              {"id":"a2","title":"Blocked","duration":120,"is_streamable":false,"user":{"name":"X"}}
            ]}
        """.trimIndent()
        val audiusTracks = AudiusCatalogClient.parseTracksJson(audiusJson, "https://discoveryprovider.audius.co")
        assertEquals(1, audiusTracks.size)
        assertEquals("a1", audiusTracks[0].id)
        assertFalse(audiusTracks[0].downloadAllowed)

        val jamendoJson = """
            {"results":[
              {"id":"j1","name":"Kochi Rain","artist_name":"Venu","album_name":"Monsoon","duration":200,"audio":"https://mp3d.jamendo.com/j1.mp3","audiodownload_allowed":false,"license_ccurl":"https://creativecommons.org/licenses/by-nc/3.0/"}
            ]}
        """.trimIndent()
        val jamendoTracks = JamendoCatalogClient.parseTracksJson(jamendoJson)
        assertEquals(1, jamendoTracks.size)
        assertFalse(jamendoTracks[0].downloadAllowed)
        assertEquals("CC BY-NC", jamendoTracks[0].licenseBadge)
    }

    @Test
    fun ccmixterMusopenLibriVoxPodcastAndPeerTubeParsers_workCleanly() {
        val ccJson = """[{"upload_id":"c1","upload_name":"Lofi Stems","user_real_name":"Kiran","license_name":"CC-BY","files":[{"download_url":"https://ccmixter.org/content/c1.mp3"}]}]"""
        assertEquals(1, CcMixterCatalogClient.parseResponse(ccJson).size)

        val musopenJson = """
            {"query":{"pages":{
              "20":{"index":2,"title":"File:Chopin_Nocturne.ogg","imageinfo":[{"url":"https://upload.wikimedia.org/chopin2.ogg"}]},
              "10":{"index":1,"title":"File:Bach_Prelude.ogg","imageinfo":[{"url":"https://upload.wikimedia.org/bach1.ogg"}]}
            }}}
        """.trimIndent()
        val musopen = MusopenCommonsClient.parseResponse(musopenJson)
        assertEquals(2, musopen.size)
        assertEquals("Bach_Prelude", musopen[0].title)
        assertTrue(musopen[0].attributionText.contains("musopen.org"))

        // LibriVox dynamic-key single-ID object quirk
        val librivoxJson = """
            {"books":{"472":{"id":"472","title":"Gitanjali","authors":[{"first_name":"Rabindranath","last_name":"Tagore"}],"sections":[{"listen_url":"https://archive.org/download/gitanjali_01.mp3"}]}}}
        """.trimIndent()
        val books = LibriVoxCatalogClient.parseResponse(librivoxJson, "gitanjali")
        assertEquals(1, books.size)
        assertEquals("Rabindranath Tagore", books[0].artist)

        val piHeaders = PodcastIndexClient.computeAuthHeaders("key", "secret", 1700000000L)
        assertEquals(40, piHeaders["Authorization"]?.length)
        val piFeeds = """{"feeds":[{"id":"1","title":"Open Feed","url":"https://example.com/rss.xml","locked":0},{"id":"2","title":"Locked Feed","url":"https://example.com/locked.xml","locked":1}]}"""
        assertEquals(1, PodcastIndexClient.parseFeedsJson(piFeeds).size)
        val chapters = PodcastIndexClient.parseJsonChapters("""{"chapters":[{"startTime":12.5,"title":"Intro"}]}""")
        assertEquals("Intro", chapters[0].title)

        val ptJson = """{"data":[{"uuid":"pt1","name":"Live Concert","duration":300,"streamingPlaylists":[{"playlistUrl":"https://peertube.example/hls/pt1.m3u8"}],"channel":{"displayName":"Indie Stage"}}]}"""
        val pt = FederatedPodClient.parsePeerTubeVideos(ptJson, "https://peertube.example")
        assertEquals(1, pt.size)
        assertTrue(pt[0].streamUrl.endsWith(".m3u8"))
    }

    @Test
    fun lyricsWordSync_and_commercialRemotesHelpers() {
        val rawLrc = "[00:10.00]<00:10.00>Hello <00:10.50>world"
        val enhanced = LyricsParser.parseWordSynced(rawLrc)
        assertEquals(1, enhanced.size)
        assertEquals("Hello world", enhanced[0].text)
        assertEquals(2, enhanced[0].words.size)

        assertEquals("dQw4w9WgXcQ", WebVideoCompanionHelper.extractVideoId("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", WebVideoCompanionHelper.extractVideoId("https://youtu.be/dQw4w9WgXcQ"))
        assertTrue(WebVideoCompanionHelper.buildIFrameHtml("dQw4w9WgXcQ").contains("strict-origin-when-cross-origin"))

        val oldCfg = SoloistConfig("http://192.168.1.5:8765", "abc", savedAtEpochMs = 1L)
        assertTrue(oldCfg.isTokenExpiringSoon(nowMs = 90L * 24L * 3600L * 1000L))
    }

    @Test
    fun storesAndCatalogCategories_present() {
        val ctx = RuntimeEnvironment.getApplication()
        val reportStore = LicensingReportStore(ctx)
        reportStore.hideItem("ARCHIVE:bad_item")
        assertTrue(reportStore.isHidden("ARCHIVE:bad_item"))
        reportStore.unhideAll()
        assertFalse(reportStore.isHidden("ARCHIVE:bad_item"))

        val credStore = LegalCatalogCredStore(ctx)
        credStore.saveJamendoClientId("my_jamendo_id")
        assertEquals("my_jamendo_id", credStore.getJamendoClientId())

        val remoteStore = CommercialRemotesStore(ctx)
        remoteStore.saveSoloistConfig("http://192.168.1.20:8765", "secret_key")
        assertEquals("secret_key", remoteStore.loadSoloistConfig().apiKey)

        assertTrue(OpenMusicCategory.entries.contains(OpenMusicCategory.CARNATIC_CLASSICAL))
        assertTrue(OpenMusicCategory.entries.contains(OpenMusicCategory.HINDUSTANI_CLASSICAL))
        assertTrue(RadioGenre.entries.contains(RadioGenre.MALAYALAM))
        assertTrue(RadioGenre.entries.contains(RadioGenre.ALL_INDIA_RADIO))
        assertNotNull(OpenMusicCatalog.buildCatalogQuery(OpenMusicCategory.CARNATIC_CLASSICAL))
    }

    @Test
    fun coreSynchronization_telemetryBus_userAgent_and_favoriteRadioBoost() {
        assertTrue(AppVersion.USER_AGENT.contains(AppVersion.NAME))

        PlaybackTelemetryBus.updatePeakAmplitude(0.72f)
        PlaybackTelemetryBus.updateIcyTitle("  AIR Kochi Live  ")
        assertEquals(0.72f, PlaybackTelemetryBus.livePeakAmplitude.value, 0.001f)
        assertEquals("AIR Kochi Live", PlaybackTelemetryBus.liveIcyTitle.value)
        PlaybackTelemetryBus.reset()
        assertEquals(0f, PlaybackTelemetryBus.livePeakAmplitude.value, 0.001f)
        assertNull(PlaybackTelemetryBus.liveIcyTitle.value)

        val seed = IndexedTrack(1L, "k1", 10L, 200_000L, "artist a", "album 1", -12f, 0.5f, 1L)
        val c1 = IndexedTrack(2L, "k2", 20L, 200_000L, "artist b", "album 2", -12f, 0.5f, 1L)
        val c2 = IndexedTrack(3L, "k3", 30L, 200_000L, "artist c", "album 3", -12f, 0.5f, 1L)
        val ranked = RadioQueueRanker.rankRadioQueue(
            seed = seed,
            candidates = listOf(c1, c2),
            embeddings = emptyMap(),
            events = emptyList(),
            sessionPenalties = emptyMap(),
            nowMs = 1_000_000L,
            limit = 5,
            config = AlgorithmConfig(radioMode = RadioEngineMode.BALANCED),
            favoriteIds = setOf(30L)
        )
        assertEquals(30L, ranked.first().mediaStoreId)
    }

    @Test
    fun galleryStudioDesignStyle_persistsAndFormatsQualityAndOutput() {
        val ctx = RuntimeEnvironment.getApplication()
        val store = SessionStore(ctx)
        store.saveCustomization(AppCustomization(uiDesignStyle = UiDesignStyle.GALLERY_STUDIO))
        assertEquals(UiDesignStyle.GALLERY_STUDIO, store.loadCustomization().uiDesignStyle)

        val hiRes = AudioTechnicalInfo("FLAC (Lossless)", "audio/flac", 2840, 96_000, 2, 10_000L, "/a.flac")
        assertEquals("Hi-Res Lossless", GalleryStudioPlayerHelpers.formatQualityChip(hiRes))
        assertTrue(GalleryStudioPlayerHelpers.formatStatsForNerds(hiRes).contains("96 kHz"))

        val cdLossless = AudioTechnicalInfo("FLAC (Lossless)", "audio/flac", 980, 44_100, 2, 10_000L, "/b.flac")
        assertEquals("Lossless", GalleryStudioPlayerHelpers.formatQualityChip(cdLossless))

        val mp3 = AudioTechnicalInfo("MP3", "audio/mpeg", 320, 44_100, 2, 5_000L, "/c.mp3")
        assertEquals("High Quality · 320 kbps", GalleryStudioPlayerHelpers.formatQualityChip(mp3))

        val (outLabel, _) = GalleryStudioPlayerHelpers.resolveOutputDeviceLabel(ctx, "Pratyush")
        assertTrue(outLabel.isNotBlank())
    }
}
