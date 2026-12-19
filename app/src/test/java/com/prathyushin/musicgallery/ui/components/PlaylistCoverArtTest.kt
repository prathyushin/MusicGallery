package com.prathyushin.musicgallery.ui.components

import com.prathyushin.musicgallery.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistCoverArtTest {

    private fun track(id: Long, albumId: Long, album: String, artworkUri: String? = null) = Track(
        id = id,
        title = "Song $id",
        artist = "Artist $id",
        album = album,
        durationMs = 180_000L,
        artworkUri = artworkUri,
        albumId = albumId
    )

    @Test
    fun selectDistinctCoverTracks_deduplicatesByAlbumIdAndCapsAtMax() {
        val tracks = listOf(
            track(1, 10, "Album A"),
            track(2, 10, "Album A"),
            track(3, 20, "Album B"),
            track(4, 30, "Album C"),
            track(5, 30, "Album C"),
            track(6, 40, "Album D"),
            track(7, 50, "Album E")
        )

        val selected = selectDistinctCoverTracks(tracks, maxCount = 4)
        assertEquals(4, selected.size)
        assertEquals(listOf(10L, 20L, 30L, 40L), selected.map { it.albumId })
    }

    @Test
    fun selectDistinctCoverTracks_handlesEmptyAndZeroAlbumIds() {
        assertTrue(selectDistinctCoverTracks(emptyList()).isEmpty())

        val streamTracks = listOf(
            track(1, 0L, "Party Vibes", "https://example.com/a.jpg"),
            track(2, 0L, "Party Vibes", "https://example.com/a.jpg"),
            track(3, 0L, "Saturday Vibes", "https://example.com/b.jpg")
        )
        val selected = selectDistinctCoverTracks(streamTracks, maxCount = 4)
        assertEquals(2, selected.size)
        assertEquals(listOf(1L, 3L), selected.map { it.id })
    }
}
