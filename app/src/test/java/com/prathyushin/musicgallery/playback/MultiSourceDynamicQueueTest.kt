package com.prathyushin.musicgallery.playback

import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.model.TrackSource
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class MultiSourceDynamicQueueTest {

    private fun yt(id: Long, title: String, artist: String) = Track(
        id = id, title = title, artist = artist, album = "Premam",
        durationMs = 240_000L, contentUri = "ytclient://yt_$id",
        stableTrackKey = "youtube_music:yt_$id"
    )

    private fun jioSaavn(id: Long, title: String, artist: String) = Track(
        id = id, title = title, artist = artist, album = "Hridayam",
        durationMs = 230_000L, contentUri = "jiosaavn://js_$id",
        stableTrackKey = "jiosaavn:js_$id"
    )

    private fun local(id: Long, title: String, artist: String) = Track(
        id = id, title = title, artist = artist, album = "Ambili",
        durationMs = 225_000L, contentUri = "content://media/external/audio/media/$id",
        source = TrackSource.LocalFile("content://media/external/audio/media/$id", "/Music/$title.flac"),
        stableTrackKey = "local:$id"
    )

    private fun openCatalog(id: Long, title: String, artist: String) = Track(
        id = id, title = title, artist = artist, album = "Audius Malayalam",
        durationMs = 215_000L, contentUri = "mg-stream://audius/$id",
        source = TrackSource.OpenCatalog("AUDIUS", "$id"),
        stableTrackKey = "open:audius:$id"
    )

    private fun selfHosted(id: Long, title: String, artist: String) = Track(
        id = id, title = title, artist = artist, album = "Home Navidrome",
        durationMs = 250_000L, contentUri = "mg-stream://opensubsonic/srv1/$id",
        source = TrackSource.SelfHosted("srv1", "OPENSUBSONIC", "$id"),
        stableTrackKey = "self_hosted:srv1:$id"
    )

    @Before
    fun setUp() {
        UnifiedQueueRepository.resetForTesting()
        UnifiedPlaybackCoordinator.resetForTesting()
    }

    @After
    fun tearDown() {
        UnifiedQueueRepository.resetForTesting()
        UnifiedPlaybackCoordinator.resetForTesting()
    }

    @Test
    fun scenarioA_fiveSourcesCoexistInOneUnifiedQueueAndRouteProperly() {
        val tracks = listOf(
            yt(-1, "Malare", "Vijay Yesudas"),
            jioSaavn(-2, "Darshana", "Hesham Abdul Wahab"),
            local(3, "Aaradhike", "Sooraj Santhosh"),
            openCatalog(-4, "Kerala Chill Melody", "Rex Vijayan"),
            selfHosted(-5, "Mazha Paadum", "KS Chithra")
        )
        UnifiedQueueRepository.setQueue(tracks, activeIndex = 0, route = PlaybackRoute.YOUTUBE_VISIBLE_PLAYER)

        val breakdown = VibeLockedMasterConductor.queueSourceBreakdown(UnifiedQueueRepository.state.value.tracks)
        assertEquals(1, breakdown["YT"])
        assertEquals(1, breakdown["JIOSAAVN"])
        assertEquals(1, breakdown["LOCAL"])
        assertEquals(1, breakdown["OPEN"])
        assertEquals(1, breakdown["SELF_HOSTED"])

        assertEquals(PlaybackRoute.YOUTUBE_VISIBLE_PLAYER, VibeLockedMasterConductor.routeForTrack(tracks[0]))
        assertEquals(PlaybackRoute.YOUTUBE_VISIBLE_PLAYER, VibeLockedMasterConductor.routeForTrack(tracks[1]))
        assertEquals(PlaybackRoute.MEDIA3_NATIVE, VibeLockedMasterConductor.routeForTrack(tracks[2]))
        assertEquals(PlaybackRoute.MEDIA3_NATIVE, VibeLockedMasterConductor.routeForTrack(tracks[3]))
        assertEquals(PlaybackRoute.MEDIA3_NATIVE, VibeLockedMasterConductor.routeForTrack(tracks[4]))
    }

    @Test
    fun scenarioB_tenYtTwoLocalRemainingJioSaavnZeroOpen() {
        val yt10 = (1..10).map { yt(-100L - it, "Malayalam Melody $it", "Vijay Yesudas") }
        val local2 = listOf(
            local(201, "Premam Flute", "Shaan Rahman"),
            local(202, "Kumbalangi Breeze", "Sushin Shyam")
        )
        val js3 = listOf(
            jioSaavn(-301, "Jeevamshamayi", "Harisankar"),
            jioSaavn(-302, "Pavizha Mazha", "K.S. Harisankar"),
            jioSaavn(-303, "Pularikalo", "Shreya Ghoshal")
        )
        val mixed = yt10 + local2 + js3
        UnifiedQueueRepository.setQueue(mixed, activeIndex = 0, route = PlaybackRoute.YOUTUBE_VISIBLE_PLAYER)

        val breakdown = VibeLockedMasterConductor.queueSourceBreakdown(UnifiedQueueRepository.state.value.tracks)
        assertEquals(10, breakdown["YT"])
        assertEquals(2, breakdown["LOCAL"])
        assertEquals(3, breakdown["JIOSAAVN"])
        assertEquals(null, breakdown["OPEN"])
        assertEquals(15, UnifiedQueueRepository.state.value.entries.size)

        // Step through boundary: YT[9] -> LOCAL[0] -> LOCAL[1] -> JIOSAAVN[0]
        UnifiedQueueRepository.selectIndex(9)
        assertEquals("YT", VibeLockedMasterConductor.sourceTagOf(UnifiedQueueRepository.state.value.currentTrack!!))
        val nextLocal1 = UnifiedQueueRepository.stepNext()!!.track
        assertEquals("LOCAL", VibeLockedMasterConductor.sourceTagOf(nextLocal1))
        val nextLocal2 = UnifiedQueueRepository.stepNext()!!.track
        assertEquals("LOCAL", VibeLockedMasterConductor.sourceTagOf(nextLocal2))
        val nextJs = UnifiedQueueRepository.stepNext()!!.track
        assertEquals("JIOSAAVN", VibeLockedMasterConductor.sourceTagOf(nextJs))
    }

    @Test
    fun scenarioC_pureOpenCatalogQueueWorksWithoutRequiringAnyOtherSource() {
        val seed = openCatalog(-500, "Sunset Chillwave", "Open Artist 1")
        val openPool = listOf(
            openCatalog(-501, "Evening LoFi Breeze", "Open Artist 2"),
            openCatalog(-502, "Dreamy Acoustic Vibe", "Open Artist 3"),
            openCatalog(-503, "Soft Soul Melody", "Open Artist 4")
        )
        val queue = VibeLockedMasterConductor.buildVibeLockedMixedQueue(
            seed = seed,
            localPool = emptyList(),
            openPool = openPool,
            ytPool = emptyList(),
            jioSaavnPool = emptyList(),
            selfHostedPool = emptyList(),
            limit = 10
        )
        assertTrue(queue.size >= 2)
        val breakdown = VibeLockedMasterConductor.queueSourceBreakdown(queue)
        assertEquals(queue.size, breakdown["OPEN"])
        assertEquals(1, breakdown.size)
    }
}
