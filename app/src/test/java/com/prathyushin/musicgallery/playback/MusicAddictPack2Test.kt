package com.prathyushin.musicgallery.playback

import com.prathyushin.musicgallery.data.LongTrackBookmarkStore
import com.prathyushin.musicgallery.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MusicAddictPack2Test {

    private fun track(id: Long, title: String, artist: String = "Imagine Dragons", durationMs: Long = 210_000L) =
        Track(
            id = id,
            title = title,
            artist = artist,
            album = "Test Album",
            durationMs = durationMs
        )

    @Before
    fun resetQueue() {
        UnifiedQueueRepository.clearUndoHistory()
    }

    @Test
    fun `clearUpcomingQueue and removeItem can be undone cleanly`() {
        val q = listOf(
            track(1L, "Believer"),
            track(2L, "Thunder"),
            track(3L, "Bones"),
            track(4L, "Enemy")
        )
        UnifiedQueueRepository.setQueue(q, activeIndex = 1)
        UnifiedQueueRepository.clearUndoHistory()

        assertTrue(UnifiedQueueRepository.clearUpcoming())
        assertEquals(2, UnifiedQueueRepository.state.value.entries.size)
        assertTrue(UnifiedQueueRepository.canUndoQueue.value)

        val restored = UnifiedQueueRepository.undoLastChange()
        assertNotNull(restored)
        assertEquals(4, restored!!.entries.size)
        assertEquals(1, restored.activeIndex)
        assertEquals("Enemy", restored.tracks.last().title)

        // Removing a single track is also undoable
        assertTrue(UnifiedQueueRepository.removeItem(2))
        assertEquals(3, UnifiedQueueRepository.state.value.entries.size)
        val restored2 = UnifiedQueueRepository.undoLastChange()
        assertNotNull(restored2)
        assertEquals(4, restored2!!.entries.size)
        assertEquals("Bones", restored2.tracks[2].title)
    }

    @Test
    fun `deduplicateQueue removes cross-source title+artist duplicates while keeping active track`() {
        val localBeliever = track(10L, "Believer", "Imagine Dragons")
        val streamedBeliever = track(-99L, "Believer (Official Audio)", "Imagine Dragons")
        val thunder = track(20L, "Thunder", "Imagine Dragons")

        UnifiedQueueRepository.setQueue(listOf(localBeliever, thunder), activeIndex = 0)
        UnifiedQueueRepository.addToQueue(streamedBeliever)
        UnifiedQueueRepository.clearUndoHistory()

        assertEquals(3, UnifiedQueueRepository.state.value.entries.size)
        val removed = UnifiedQueueRepository.deduplicateQueue()
        assertEquals(1, removed)
        assertEquals(2, UnifiedQueueRepository.state.value.entries.size)
        assertEquals(10L, UnifiedQueueRepository.state.value.currentTrack?.id)

        // Deduplication itself is undoable
        val undone = UnifiedQueueRepository.undoLastChange()
        assertNotNull(undone)
        assertEquals(3, undone!!.entries.size)
    }

    @Test
    fun `remaining queue duration accounts for current playback position`() {
        val q = listOf(
            track(1L, "Track 1", durationMs = 4 * 60_000L), // 4m (1m already played -> 3m left)
            track(2L, "Track 2", durationMs = 25 * 60_000L), // 25m
            track(3L, "Track 3", durationMs = 46 * 60_000L)  // 46m -> total 74m = 1h 14m left
        )
        val remMs = QueueHealthHelper.computeRemainingDurationMs(q, activeIndex = 0, currentPositionMs = 60_000L)
        assertEquals(74 * 60_000L, remMs)
        assertEquals("1h 14m left", QueueHealthHelper.formatRemainingDuration(remMs))
        assertEquals("<1m left", QueueHealthHelper.formatRemainingDuration(30_000L))
    }

    @Test
    fun `long track bookmark saves and auto-clears near completion while ignoring short songs`() {
        val ctx = RuntimeEnvironment.getApplication()
        val shortDur = 3 * 60_000L + 30_000L
        LongTrackBookmarkStore.savePositionIfLong(ctx, "short_1", 90_000L, shortDur)
        assertFalse(LongTrackBookmarkStore.isLongTrack(shortDur))
        assertEquals(0L, LongTrackBookmarkStore.getBookmarkMs(ctx, "short_1", shortDur))

        val mixDur = 45 * 60_000L
        val resumeAt = 24 * 60_000L + 18_000L // 24:18
        LongTrackBookmarkStore.savePositionIfLong(ctx, "mix_45", resumeAt, mixDur)
        assertEquals(resumeAt, LongTrackBookmarkStore.getBookmarkMs(ctx, "mix_45", mixDur))

        // Reaching 96% completion clears the bookmark so replay starts at 0:00
        LongTrackBookmarkStore.savePositionIfLong(ctx, "mix_45", (mixDur * 0.96).toLong(), mixDur)
        assertEquals(0L, LongTrackBookmarkStore.getBookmarkMs(ctx, "mix_45", mixDur))
    }
}
