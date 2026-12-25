package com.prathyushin.musicgallery.data

import com.prathyushin.musicgallery.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HybridLibraryPlatformTest {

    private fun localTrack(
        id: Long,
        title: String,
        artist: String,
        folderName: String = "Music"
    ) = Track(
        id = id,
        title = title,
        artist = artist,
        album = "Local Album",
        durationMs = 210_000L,
        contentUri = "content://media/external/audio/media/$id",
        folderName = folderName,
        filePath = "/storage/emulated/0/$folderName/$title.flac"
    )

    private fun streamTrack(
        id: Long,
        title: String,
        artist: String
    ) = Track(
        id = id,
        title = title,
        artist = artist,
        album = "Audius",
        durationMs = 210_000L,
        contentUri = "https://discoveryprovider.audius.co/v1/tracks/$id/stream",
        folderName = "Audius"
    )

    @Test
    fun `classifyOrigin distinguishes Local, Downloaded, and Streamed tracks`() {
        val local = localTrack(1L, "Midnight", "Nova")
        val downloaded = localTrack(2L, "Horizon", "Echo", folderName = "MusicGallery")
        val streamed = streamTrack(-10L, "Starlight", "Pulse")

        assertEquals(LibraryOrigin.LOCAL, HybridLibraryManager.classifyOrigin(local))
        assertEquals(LibraryOrigin.DOWNLOADED, HybridLibraryManager.classifyOrigin(downloaded))
        assertEquals(LibraryOrigin.STREAMED, HybridLibraryManager.classifyOrigin(streamed))
        assertEquals(
            LibraryOrigin.DOWNLOADED,
            HybridLibraryManager.classifyOrigin(streamed, downloadedTrackIds = setOf(-10L))
        )
    }

    @Test
    fun `mergeUnifiedLibrary combines offline and streamed tracks while deduplicating overlaps`() {
        val local = localTrack(1L, "Midnight City", "M83")
        val downloaded = localTrack(2L, "Solar Drift", "Lumen", folderName = "MusicGallery")
        val duplicateStream = streamTrack(-101L, "Midnight City!", "M83")
        val uniqueStream = streamTrack(-102L, "Neon Skyline", "Vektor")

        val merged = HybridLibraryManager.mergeUnifiedLibrary(
            localTracks = listOf(local, downloaded),
            streamedTracks = listOf(duplicateStream, uniqueStream)
        )

        assertEquals(3, merged.size)
        assertTrue(merged.any { it.track.id == 1L && it.origin == LibraryOrigin.LOCAL })
        assertTrue(merged.any { it.track.id == 2L && it.origin == LibraryOrigin.DOWNLOADED })
        assertTrue(merged.any { it.track.id == -102L && it.origin == LibraryOrigin.STREAMED })
        assertFalse(merged.any { it.track.id == -101L })
    }

    @Test
    fun `resolvePreferredQueue prefers local copy over stream and falls back to stream when absent`() {
        val local = localTrack(10L, "Ocean Eyes", "Billie Eilish")
        val matchingStream = streamTrack(-50L, "Ocean Eyes", "Billie Eilish")
        val streamOnly = streamTrack(-51L, "Cloud Nine", "Audius Artist")

        val (resolved, upgradedCount) = HybridLibraryManager.resolvePreferredQueue(
            queue = listOf(matchingStream, streamOnly),
            localLibrary = listOf(local)
        )

        assertEquals(1, upgradedCount)
        assertEquals(10L, resolved[0].id)
        assertEquals(-51L, resolved[1].id)
    }

    @Test
    fun `filterByOrigin filters unified entries accurately`() {
        val entries = HybridLibraryManager.mergeUnifiedLibrary(
            localTracks = listOf(
                localTrack(1L, "Local Song", "Artist A"),
                localTrack(2L, "Offline Saved", "Artist B", folderName = "MusicGallery")
            ),
            streamedTracks = listOf(
                streamTrack(-3L, "Online Gem", "Artist C")
            )
        )

        assertEquals(3, HybridLibraryManager.filterByOrigin(entries, LibraryOriginFilter.ALL).size)
        assertEquals(1, HybridLibraryManager.filterByOrigin(entries, LibraryOriginFilter.LOCAL).size)
        assertEquals(1, HybridLibraryManager.filterByOrigin(entries, LibraryOriginFilter.DOWNLOADED).size)
        assertEquals(1, HybridLibraryManager.filterByOrigin(entries, LibraryOriginFilter.STREAMED).size)
    }

    @Test
    fun `recommendedPrefetchCount caches aggressively on Wi-Fi and conservatively on cellular`() {
        assertEquals(3, HybridLibraryManager.recommendedPrefetchCount(isUnmeteredWifi = true))
        assertEquals(1, HybridLibraryManager.recommendedPrefetchCount(isUnmeteredWifi = false))
    }
}
