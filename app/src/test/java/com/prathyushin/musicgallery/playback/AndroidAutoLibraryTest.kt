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
    fun rootExposesFourSpotifyStyleDriverTabs() {
        val children = AndroidAutoLibraryBrowser.getChildren(
            parentId = AndroidAutoLibraryBrowser.ROOT_ID,
            tracks = sampleTracks,
            favoriteIds = setOf(2L),
            playlists = samplePlaylists
        )
        assertEquals(4, children.size)
        assertEquals(
            listOf(
                AndroidAutoLibraryBrowser.NODE_HOME,
                AndroidAutoLibraryBrowser.NODE_LIBRARY,
                AndroidAutoLibraryBrowser.NODE_STREAMING,
                AndroidAutoLibraryBrowser.NODE_FAVORITES
            ),
            children.map { it.mediaId }
        )
        assertTrue(children.all { it.mediaMetadata.isBrowsable == true })

        val libraryChildren = AndroidAutoLibraryBrowser.getChildren(
            parentId = AndroidAutoLibraryBrowser.NODE_LIBRARY,
            tracks = sampleTracks,
            favoriteIds = setOf(2L),
            playlists = samplePlaylists
        )
        assertEquals(
            listOf(
                AndroidAutoLibraryBrowser.NODE_SONGS,
                AndroidAutoLibraryBrowser.NODE_ALBUMS,
                AndroidAutoLibraryBrowser.NODE_PLAYLISTS,
                AndroidAutoLibraryBrowser.NODE_ARTISTS
            ),
            libraryChildren.map { it.mediaId }
        )
    }

    @Test
    fun favoritesAlbumPlaylistAndContextQueueExpansionWorkLikeSpotify() {
        val favs = AndroidAutoLibraryBrowser.getChildren(
            parentId = AndroidAutoLibraryBrowser.NODE_FAVORITES,
            tracks = sampleTracks,
            favoriteIds = setOf(2L),
            playlists = samplePlaylists
        )
        // Includes "Shuffle Favorites" action + the liked track
        assertEquals(2, favs.size)
        assertEquals(AndroidAutoLibraryBrowser.ACTION_SHUFFLE_FAVORITES, favs[0].mediaId)
        assertEquals("2", favs[1].mediaId)
        assertTrue(favs[1].mediaMetadata.isPlayable == true)

        val albumTracks = AndroidAutoLibraryBrowser.getChildren(
            parentId = "${AndroidAutoLibraryBrowser.PREFIX_ALBUM}101",
            tracks = sampleTracks,
            favoriteIds = emptySet(),
            playlists = samplePlaylists
        )
        assertEquals(2, albumTracks.size)

        // Tapping the 2nd song in an album loads the entire album queue starting at index 1
        val (albumQueue, startIdx, shuffle) = AndroidAutoLibraryBrowser.buildContextQueue(
            requested = listOf(albumTracks[1]),
            tracks = sampleTracks,
            favoriteIds = emptySet(),
            playlists = samplePlaylists
        )
        assertEquals(2, albumQueue.size)
        assertEquals(1, startIdx)
        assertEquals(false, shuffle)

        // Tapping Shuffle All returns full shuffled queue with shuffle enabled
        val shuffleAction = androidx.media3.common.MediaItem.Builder()
            .setMediaId(AndroidAutoLibraryBrowser.ACTION_SHUFFLE_ALL)
            .build()
        val (shuffledQueue, _, shuffleEnabled) = AndroidAutoLibraryBrowser.buildContextQueue(
            requested = listOf(shuffleAction),
            tracks = sampleTracks,
            favoriteIds = setOf(2L),
            playlists = samplePlaylists
        )
        assertEquals(3, shuffledQueue.size)
        assertTrue(shuffleEnabled)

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

    @Test
    fun homeAndStreamingExposePodcastsWithEpisodeControlPrefix() {
        val homeChildren = AndroidAutoLibraryBrowser.getChildren(
            parentId = AndroidAutoLibraryBrowser.NODE_HOME,
            tracks = sampleTracks,
            favoriteIds = setOf(2L),
            playlists = samplePlaylists
        )
        assertTrue(homeChildren.any { it.mediaId == AndroidAutoLibraryBrowser.NODE_STREAM_PODCASTS })

        val streamingChildren = AndroidAutoLibraryBrowser.getChildren(
            parentId = AndroidAutoLibraryBrowser.NODE_STREAMING,
            tracks = sampleTracks,
            favoriteIds = setOf(2L),
            playlists = samplePlaylists
        )
        assertTrue(streamingChildren.any { it.mediaId == AndroidAutoLibraryBrowser.NODE_STREAM_PODCASTS })
        assertTrue(streamingChildren.any { it.mediaId == AndroidAutoLibraryBrowser.NODE_STREAM_RADIO })

        assertTrue(AndroidAutoLibraryBrowser.isAsyncStreamingNode(AndroidAutoLibraryBrowser.NODE_STREAM_PODCASTS))
        assertTrue(AndroidAutoLibraryBrowser.isAsyncStreamingNode("${AndroidAutoLibraryBrowser.PREFIX_PODCAST_SHOW}https://example.com/feed.xml"))

        val ep = com.prathyushin.musicgallery.model.PodcastEpisode(
            id = "ep42",
            showId = "show1",
            title = "Sound Design Deep Dive",
            audioUrl = "https://example.com/ep42.mp3"
        )
        val item = with(AndroidAutoLibraryBrowser) {
            ep.toPlayablePodcastMediaItem(showTitle = "Audio Craft", audioUrl = "https://example.com/ep42.mp3")
        }
        assertEquals("episode:ep42", item.mediaId)
        assertTrue(item.mediaMetadata.isPlayable == true)
    }
}
