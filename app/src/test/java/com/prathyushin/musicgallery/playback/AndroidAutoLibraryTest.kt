package com.prathyushin.musicgallery.playback

import com.prathyushin.musicgallery.model.Playlist
import com.prathyushin.musicgallery.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AndroidAutoLibraryTest {

    private val sampleTracks = listOf(
        Track(
            id = 1L,
            title = "Midnight Rain",
            artist = "Kerala LoFi",
            album = "Monsoon Tapes",
            albumId = 101L,
            durationMs = 185_000L,
            contentUri = "content://media/external/audio/media/1"
        ),
        Track(
            id = 2L,
            title = "Electric Cobalt",
            artist = "Synth Drive",
            album = "Night Highway",
            albumId = 102L,
            durationMs = 210_000L,
            contentUri = "content://media/external/audio/media/2"
        ),
        Track(
            id = 3L,
            title = "Dawn Dew",
            artist = "Kerala LoFi",
            album = "Monsoon Tapes",
            albumId = 101L,
            durationMs = 160_000L,
            contentUri = "content://media/external/audio/media/3"
        )
    )

    private val samplePlaylists = listOf(
        Playlist(id = 10L, name = "Road Trip", createdAt = 1000L, trackIds = listOf(2L, 1L))
    )

    @Test
    fun rootExposesFourDriverSafeCategories() {
        val children = AndroidAutoLibraryBrowser.getChildren(
            parentId = AndroidAutoLibraryBrowser.ROOT_ID,
            tracks = sampleTracks,
            favoriteIds = setOf(2L),
            playlists = samplePlaylists
        )
        assertEquals(4, children.size)
        assertEquals(
            listOf(
                AndroidAutoLibraryBrowser.NODE_SONGS,
                AndroidAutoLibraryBrowser.NODE_FAVORITES,
                AndroidAutoLibraryBrowser.NODE_ALBUMS,
                AndroidAutoLibraryBrowser.NODE_PLAYLISTS
            ),
            children.map { it.mediaId }
        )
        assertTrue(children.all { it.mediaMetadata.isBrowsable == true })
    }

    @Test
    fun favoritesAndAlbumAndPlaylistDrillDownReturnPlayableTracks() {
        val favs = AndroidAutoLibraryBrowser.getChildren(
            parentId = AndroidAutoLibraryBrowser.NODE_FAVORITES,
            tracks = sampleTracks,
            favoriteIds = setOf(2L),
            playlists = samplePlaylists
        )
        assertEquals(1, favs.size)
        assertEquals("2", favs.first().mediaId)
        assertTrue(favs.first().mediaMetadata.isPlayable == true)

        val albumTracks = AndroidAutoLibraryBrowser.getChildren(
            parentId = "${AndroidAutoLibraryBrowser.PREFIX_ALBUM}101",
            tracks = sampleTracks,
            favoriteIds = emptySet(),
            playlists = samplePlaylists
        )
        assertEquals(2, albumTracks.size)

        val playlistTracks = AndroidAutoLibraryBrowser.getChildren(
            parentId = "${AndroidAutoLibraryBrowser.PREFIX_PLAYLIST}10",
            tracks = sampleTracks,
            favoriteIds = emptySet(),
            playlists = samplePlaylists
        )
        assertEquals(listOf("2", "1"), playlistTracks.map { it.mediaId })
    }

    @Test
    fun voiceSearchAndResolutionFindMatchingTracks() {
        val results = AndroidAutoLibraryBrowser.search("cobalt", sampleTracks)
        assertEquals(1, results.size)
        assertEquals("Electric Cobalt", results.first().mediaMetadata.title.toString())

        val resolved = AndroidAutoLibraryBrowser.resolvePlayableItems(
            requested = listOf(androidx.media3.common.MediaItem.Builder().setMediaId("3").build()),
            tracks = sampleTracks
        )
        assertEquals(1, resolved.size)
        assertNotNull(resolved.first().localConfiguration?.uri)
        assertEquals("Dawn Dew", resolved.first().mediaMetadata.title.toString())
    }
}
