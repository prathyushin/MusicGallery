package com.prathyushin.musicgallery

import com.prathyushin.musicgallery.data.LegalCatalogTrack
import com.prathyushin.musicgallery.data.OpenMusicCatalog
import com.prathyushin.musicgallery.data.OpenMusicCategory
import com.prathyushin.musicgallery.playback.ListeningTimeTracker
import com.prathyushin.musicgallery.playback.LocalAndStreamDataSourceFactory
import com.prathyushin.musicgallery.ui.screens.OpenMusicQuickFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RealDeviceBugFixesTest {

    @Test
    fun localMediaSchemesBypassHttpDataSource() {
        assertTrue(LocalAndStreamDataSourceFactory.isLocalMediaScheme("content"))
        assertTrue(LocalAndStreamDataSourceFactory.isLocalMediaScheme("CONTENT"))
        assertTrue(LocalAndStreamDataSourceFactory.isLocalMediaScheme("file"))
        assertTrue(LocalAndStreamDataSourceFactory.isLocalMediaScheme("android.resource"))
        assertTrue(LocalAndStreamDataSourceFactory.isLocalMediaScheme("asset"))
        assertTrue(LocalAndStreamDataSourceFactory.isLocalMediaScheme(null))
        assertTrue(LocalAndStreamDataSourceFactory.isLocalMediaScheme(""))

        assertFalse(LocalAndStreamDataSourceFactory.isLocalMediaScheme("http"))
        assertFalse(LocalAndStreamDataSourceFactory.isLocalMediaScheme("https"))
        assertFalse(LocalAndStreamDataSourceFactory.isLocalMediaScheme("mg"))
    }

    @Test
    fun rapidTapAndSkipDoesNotLogTrackDuration() {
        val tracker = ListeningTimeTracker()
        // User taps a 3-minute track (180,000 ms) at t = 1000
        assertNull(tracker.onPlaybackStateChanged(trackId = 101L, trackDurationMs = 180_000L, isPlaying = true, nowRealtimeMs = 1_000L))
        // 2 seconds pass, user taps Next to track 102
        tracker.onTick(3_000L)
        val flush = tracker.onPlaybackStateChanged(trackId = 102L, trackDurationMs = 210_000L, isPlaying = true, nowRealtimeMs = 3_000L)
        // Sub-5-second skip must NOT log 3 minutes or even a play event
        assertNull(flush)
    }

    @Test
    fun partialListenRecordsExactElapsedTimeNotFullTrackLength() {
        val tracker = ListeningTimeTracker()
        var now = 10_000L
        assertNull(tracker.onPlaybackStateChanged(trackId = 201L, trackDurationMs = 210_000L, isPlaying = true, nowRealtimeMs = now))

        // Simulate 45 seconds of real playback in 1s ticks
        repeat(45) {
            now += 1_000L
            tracker.onTick(now)
        }

        // User skips to next song at 45s
        val flush = tracker.onPlaybackStateChanged(trackId = 202L, trackDurationMs = 190_000L, isPlaying = true, nowRealtimeMs = now)
        assertNotNull(flush)
        assertEquals(201L, flush!!.trackId)
        assertEquals(45_000L, flush.listenedMs)
        assertTrue(flush.countsAsPlay)
    }

    @Test
    fun pausedTimeDoesNotAccumulateIntoListeningStats() {
        val tracker = ListeningTimeTracker()
        var now = 1_000L
        tracker.onPlaybackStateChanged(trackId = 301L, trackDurationMs = 200_000L, isPlaying = true, nowRealtimeMs = now)

        // Listen 10 seconds
        repeat(10) {
            now += 1_000L
            tracker.onTick(now)
        }
        // Pause for 5 minutes (300 seconds)
        tracker.onPlaybackStateChanged(trackId = 301L, trackDurationMs = 200_000L, isPlaying = false, nowRealtimeMs = now)
        now += 300_000L
        tracker.onTick(now)

        // Resume and listen 10 more seconds
        tracker.onPlaybackStateChanged(trackId = 301L, trackDurationMs = 200_000L, isPlaying = true, nowRealtimeMs = now)
        repeat(10) {
            now += 1_000L
            tracker.onTick(now)
        }

        val flush = tracker.flush(now)
        assertNotNull(flush)
        assertEquals(20_000L, flush!!.listenedMs)
        assertTrue(flush.countsAsPlay)
    }

    @Test
    fun openMusicIncludesIndianLanguagesAndGlobalGenres() {
        val labels = OpenMusicQuickFilter.entries.map { it.label }.toSet()
        assertTrue("Malayalam" in labels)
        assertTrue("Hindi" in labels)
        assertTrue("Tamil" in labels)
        assertTrue("Telugu" in labels)
        assertTrue("English" in labels)
        assertTrue("Hip Hop" in labels)
        assertTrue("Jazz" in labels)

        val malayalamQuery = OpenMusicCatalog.buildCatalogQuery(OpenMusicCategory.MALAYALAM)
        assertTrue(malayalamQuery.contains("malayalam"))

        val userQuery = OpenMusicCatalog.buildCatalogQuery(OpenMusicCategory.POP_VOCAL, "Malayalam")
        assertTrue(userQuery.contains("Malayalam"))
    }

    @Test
    fun catalogTracksPreserveArtworkAndStreamUri() {
        val song = LegalCatalogTrack(
            id = "aud-1",
            provider = "Audius",
            title = "Ariyathe Ninayathe",
            artist = "Vineeth Sreenivasan",
            durationMs = 278_000L,
            streamUrl = "https://api.audius.co/v1/tracks/aud-1/stream?app_name=MusicGallery",
            artworkUrl = "https://art.example.org/cover.jpg"
        )
        val track = song.toTrack()
        assertEquals("https://art.example.org/cover.jpg", track.artworkUri)
        assertEquals("https://api.audius.co/v1/tracks/aud-1/stream?app_name=MusicGallery", track.contentUri)
        assertEquals(278_000L, track.durationMs)
    }
}
