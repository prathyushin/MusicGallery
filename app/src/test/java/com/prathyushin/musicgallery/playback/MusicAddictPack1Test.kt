package com.prathyushin.musicgallery.playback

import android.content.Context
import org.robolectric.RuntimeEnvironment
import com.prathyushin.musicgallery.data.LyricsOffsetStore
import com.prathyushin.musicgallery.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MusicAddictPack1Test {

    private fun sampleTrack(id: Long, title: String, uri: String) = Track(
        id = id,
        title = title,
        artist = "Test Artist",
        album = "Test Album",
        albumId = 1L,
        durationMs = 210_000L,
        contentUri = uri,
        artworkUri = null,
        folderPath = "/Music"
    )

    @Test
    fun lyricsOffsetStorePersistsClampsAndResetsPerTrack() {
        val context = RuntimeEnvironment.getApplication()
        val track = sampleTrack(101L, "Midnight Groove", "content://media/external/audio/media/101")

        assertEquals(0L, LyricsOffsetStore.getOffsetMs(context, track))

        assertEquals(-1500L, LyricsOffsetStore.setOffsetMs(context, track, -1500L))
        assertEquals(-1500L, LyricsOffsetStore.getOffsetMs(context, track))

        // Clamped to MAX_OFFSET_MS
        assertEquals(LyricsOffsetStore.MAX_OFFSET_MS, LyricsOffsetStore.setOffsetMs(context, track, 99_000L))
        assertEquals(LyricsOffsetStore.MAX_OFFSET_MS, LyricsOffsetStore.getOffsetMs(context, track))

        // Reset to 0 clears stored override
        assertEquals(0L, LyricsOffsetStore.setOffsetMs(context, track, 0L))
        assertEquals(0L, LyricsOffsetStore.getOffsetMs(context, track))
    }

    @Test
    fun offlineQueueGuardClassifiesAndSkipsOnlineTracksWhenOffline() {
        val local1 = sampleTrack(1L, "Local A", "content://media/external/audio/media/1")
        val yt1 = sampleTrack(2L, "YT Stream", "ytclient://watch?v=abc12345678")
        val open1 = sampleTrack(3L, "Audius Stream", "https://discovery.audius.co/v1/tracks/3/stream")
        val local2 = sampleTrack(4L, "Local B", "content://media/external/audio/media/4")

        assertTrue(OfflineQueueGuard.isTrackPlayableOffline(local1))
        assertFalse(OfflineQueueGuard.isTrackPlayableOffline(yt1))
        assertFalse(OfflineQueueGuard.isTrackPlayableOffline(open1))
        assertTrue(OfflineQueueGuard.isTrackPlayableOffline(local2))

        val mixedQueue = listOf(local1, yt1, open1, local2)
        // Forward from index 0 skips YT (1) and Open (2) and lands directly on Local B (3)
        assertEquals(3, OfflineQueueGuard.findNextOfflineTrackIndex(mixedQueue, currentIndex = 0, delta = +1))
        // Backward from index 3 skips Open (2) and YT (1) and lands directly on Local A (0)
        assertEquals(0, OfflineQueueGuard.findNextOfflineTrackIndex(mixedQueue, currentIndex = 3, delta = -1))
        // Forward from last local track finds none
        assertEquals(-1, OfflineQueueGuard.findNextOfflineTrackIndex(mixedQueue, currentIndex = 3, delta = +1))
    }
}
