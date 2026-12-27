package com.prathyushin.musicgallery.playback

import android.content.Context
import org.robolectric.RuntimeEnvironment
import com.prathyushin.musicgallery.data.ActivePlaybackSignal
import com.prathyushin.musicgallery.data.MusicGalleryDatabase
import com.prathyushin.musicgallery.data.PlaybackActivityState
import com.prathyushin.musicgallery.data.YoutubeSandboxBridge
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.model.TrackSource
import com.prathyushin.musicgallery.recommendation.ondevice.Source
import com.prathyushin.musicgallery.recommendation.ondevice.toRecoCandidate
import com.prathyushin.musicgallery.webshield.YtClientTrack
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Audit Lab regression suite (L2, L3, L4, L5, L6) verifying P0/P1 invariants from
 * `Music_Gallery_YouTube_Client_Integration_Strategy_Audit.pdf`.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class YoutubeAuditHardeningTest {

    @Before
    fun setUp() {
        UnifiedPlaybackCoordinator.resetForTesting()
        ActivePlaybackSignal.resetForTesting()
    }

    @After
    fun tearDown() {
        UnifiedPlaybackCoordinator.resetForTesting()
        ActivePlaybackSignal.resetForTesting()
    }

    // L2: State machine & monotonic generation token
    @Test
    fun l2_staleGenerationCallbackCannotOverwriteNewerRoute() {
        val gen1 = UnifiedPlaybackCoordinator.beginRouteTransition(
            route = PlaybackRoute.YOUTUBE_VISIBLE_PLAYER,
            identity = TrackIdentity.forYouTube("vid_old_111"),
            capabilities = PlaybackCapabilities.YOUTUBE_VISIBLE_DEFAULT
        )
        val gen2 = UnifiedPlaybackCoordinator.beginRouteTransition(
            route = PlaybackRoute.MEDIA3_NATIVE,
            identity = TrackIdentity.forLocal("local_42"),
            capabilities = PlaybackCapabilities.MEDIA3_DEFAULT
        )

        val acceptedStale = UnifiedPlaybackCoordinator.publishState(
            route = PlaybackRoute.YOUTUBE_VISIBLE_PLAYER,
            identity = TrackIdentity.forYouTube("vid_old_111"),
            state = UnifiedPlaybackState.PLAYING,
            positionMs = 12_000L,
            durationMs = 0L,
            capabilities = PlaybackCapabilities.YOUTUBE_VISIBLE_DEFAULT,
            generation = gen1
        )
        assertFalse("Stale callback must be rejected", acceptedStale)
        assertEquals(1L, UnifiedPlaybackCoordinator.diagnostics().staleCallbacksDropped)
        assertEquals(PlaybackRoute.MEDIA3_NATIVE, UnifiedPlaybackCoordinator.snapshot.value.activeRoute)
        assertEquals("local:local_42", UnifiedPlaybackCoordinator.snapshot.value.activeTrackKey)

        val acceptedFresh = UnifiedPlaybackCoordinator.publishState(
            route = PlaybackRoute.MEDIA3_NATIVE,
            identity = TrackIdentity.forLocal("local_42"),
            state = UnifiedPlaybackState.PLAYING,
            positionMs = 5_000L,
            durationMs = 200_000L,
            capabilities = PlaybackCapabilities.MEDIA3_DEFAULT,
            generation = gen2
        )
        assertTrue(acceptedFresh)
        assertEquals(UnifiedPlaybackState.PLAYING, UnifiedPlaybackCoordinator.snapshot.value.state)
    }

    // L3: Canonical identity resilience against Java 32-bit String.hashCode() collisions
    @Test
    fun l3_canonicalIdentityRemainsDistinctOnJavaHashCollision() {
        // Classic Java 32-bit hashCode collision: "Aa".hashCode() == "BB".hashCode() == 2112
        val idA = TrackIdentity.forYouTube("Aa123456")
        val idB = TrackIdentity.forYouTube("BB123456")
        assertEquals("Aa123456".hashCode(), "BB123456".hashCode())
        assertNotEquals(idA.stableKey, idB.stableKey)
        assertEquals("youtube_music:Aa123456", idA.stableKey)
        assertEquals("youtube_music:BB123456", idB.stableKey)

        val tA = YoutubeSandboxBridge.buildSandboxTrack("Aa123456", "Song A", "Artist A")
        val tB = YoutubeSandboxBridge.buildSandboxTrack("BB123456", "Song B", "Artist B")
        assertNotEquals(tA.stableTrackKey, tB.stableTrackKey)
    }

    // F-10: Unknown duration stays 0L / null instead of fabricated 210s
    @Test
    fun f10_unknownDurationIsNeverFabricatedAs210Seconds() {
        val ytTrack = YtClientTrack(
            videoId = "tOM-nWPcR4U",
            title = "Illuminati",
            artist = "Sushin Shyam",
            artworkUrl = "",
            durationSec = 0
        )
        val mapped = ytTrack.toTrack(liveDurationSec = 0.0)
        assertEquals(0L, mapped.durationMs)
        assertEquals("youtube_music:tOM-nWPcR4U", mapped.stableTrackKey)

        val sandboxTrack = YoutubeSandboxBridge.buildSandboxTrack("tOM-nWPcR4U", "Illuminati", "Sushin Shyam")
        assertEquals(0L, sandboxTrack.durationMs)

        val gen = UnifiedPlaybackCoordinator.beginRouteTransition(
            route = PlaybackRoute.YOUTUBE_VISIBLE_PLAYER,
            identity = TrackIdentity.forYouTube("tOM-nWPcR4U"),
            capabilities = PlaybackCapabilities.YOUTUBE_VISIBLE_DEFAULT
        )
        UnifiedPlaybackCoordinator.publishState(
            route = PlaybackRoute.YOUTUBE_VISIBLE_PLAYER,
            identity = TrackIdentity.forYouTube("tOM-nWPcR4U"),
            state = UnifiedPlaybackState.PLAYING,
            positionMs = 15_000L,
            durationMs = 0L,
            capabilities = PlaybackCapabilities.YOUTUBE_VISIBLE_DEFAULT,
            generation = gen
        )
        assertNull(UnifiedPlaybackCoordinator.snapshot.value.durationMs)
    }

    // L4: Logical listening session aggregation (6 x 10s chunks == 1 qualified play, 60s total) & idempotency
    @Test
    fun l4_tenSecondChunksAggregateIntoOneQualifiedWeeklyPlay() {
        val context = RuntimeEnvironment.getApplication()
        val db = MusicGalleryDatabase(context)
        val track = YoutubeSandboxBridge.buildSandboxTrack("dQw4w9WgXcQ", "Test Song", "Test Artist")

        // Record six 10-second chunks (each individually < 15s MIN_PLAY_COUNT_MS)
        repeat(6) {
            db.recordPlay(track, 10_000L)
        }

        val stats = db.getWeeklyStats(mapOf(track.id to track))
        assertEquals("60 seconds should equal 1 minute played", 1L, stats.minutesPlayed)
        assertEquals("Six 10s chunks in one session must count as 1 qualified play", 1, stats.tracksPlayed)
        assertEquals(1, stats.topArtists.firstOrNull { it.artist == "Test Artist" }?.playCount)

        // Exactly-once session finalization
        assertTrue(UnifiedPlaybackCoordinator.tryFinalizeSessionOnce("sess_001"))
        assertFalse(UnifiedPlaybackCoordinator.tryFinalizeSessionOnce("sess_001"))
        assertEquals(1L, UnifiedPlaybackCoordinator.diagnostics().duplicateSessionFinalizations)
    }

    // L5: YouTube source never maps to Creative Commons (Source.CC)
    @Test
    fun l5_youtubeTracksMapToYoutubeClientSourceNeverCC() {
        val ytClientTrack = YtClientTrack(
            videoId = "abc123XYZ00",
            title = "Demo",
            artist = "Demo Artist",
            artworkUrl = ""
        ).toTrack()
        val sandboxTrack = YoutubeSandboxBridge.buildSandboxTrack("abc123XYZ00", "Demo", "Demo Artist")
        val openverseTrack = Track(
            id = -100L,
            title = "CC Track",
            artist = "Indie Artist",
            album = "Openverse",
            albumId = -1L,
            durationMs = 180_000L,
            filePath = "",
            folderName = "Openverse",
            year = 2025,
            artworkUri = null,
            contentUri = "https://cdn.example.org/track.mp3",
            source = TrackSource.OpenCatalog(providerId = "OPENVERSE", remoteItemId = "ov_1")
        )

        assertEquals(Source.YOUTUBE_CLIENT, ytClientTrack.toRecoCandidate().source)
        assertEquals(Source.YOUTUBE_CLIENT, sandboxTrack.toRecoCandidate().source)
        assertEquals(Source.CC, openverseTrack.toRecoCandidate().source)
    }

    // L6: Multi-backend ActivePlaybackSignal blocks proactive notifications when YT is active
    @Test
    fun l6_multiBackendActivePlaybackSignalSuppressesProactiveNotifications() {
        val now = 1_700_000_000_000L
        assertEquals(PlaybackActivityState.STOPPED, ActivePlaybackSignal.evaluateState(now, 0L))

        ActivePlaybackSignal.updateForBackend("yt_client", true, now)
        assertTrue(ActivePlaybackSignal.isActivelyPlaying())
        assertEquals(PlaybackActivityState.PLAYING, ActivePlaybackSignal.evaluateState(now + 1000L, 0L))

        // Stopping media3 must NOT clear active yt_client state
        ActivePlaybackSignal.updateForBackend("media3", false, now + 2000L)
        assertTrue(ActivePlaybackSignal.isActivelyPlaying())
        assertEquals(PlaybackActivityState.PLAYING, ActivePlaybackSignal.evaluateState(now + 3000L, 0L))

        // Stopping yt_client returns to STOPPED
        ActivePlaybackSignal.updateForBackend("yt_client", false, now + 4000L)
        assertFalse(ActivePlaybackSignal.isActivelyPlaying())
        assertEquals(PlaybackActivityState.STOPPED, ActivePlaybackSignal.evaluateState(now + 5000L, 0L))
    }
}
