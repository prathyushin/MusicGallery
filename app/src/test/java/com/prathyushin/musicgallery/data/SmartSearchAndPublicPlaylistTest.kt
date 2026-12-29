package com.prathyushin.musicgallery.data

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
class SmartSearchAndPublicPlaylistTest {

    @Test
    fun typingDue_autocorrectsToDuaLipaWithSuggestions() {
        val result = SmartSearchSuggestionEngine.suggestLocal(
            rawQuery = "due",
            section = SearchSection.MUSIC
        )
        assertEquals("Dua Lipa", result.didYouMean)
        assertTrue(result.suggestions.any { it.text.contains("Dua Lipa", ignoreCase = true) })
    }

    @Test
    fun typingEspreso_autocorrectsToEspresso() {
        val result = SmartSearchSuggestionEngine.suggestLocal(
            rawQuery = "espreso",
            section = SearchSection.ALL
        )
        assertEquals("Espresso", result.didYouMean)
        assertTrue(result.suggestions.any { it.text.contains("Espresso", ignoreCase = true) })
    }

    @Test
    fun albumAndPlaylistSections_fuzzyMatchLocalAlbumsAndPlaylists() {
        val localTracks = listOf(
            Track(id = 1L, title = "Illuminati", artist = "Sushin Shyam", album = "Aavesham", durationMs = 212_000L)
        )
        val albumRes = SmartSearchSuggestionEngine.suggestLocal(
            rawQuery = "Avesham",
            section = SearchSection.ALBUM,
            localTracks = localTracks,
            localAlbums = listOf("Aavesham", "After Hours")
        )
        assertEquals("Aavesham", albumRes.didYouMean)
        assertTrue(albumRes.suggestions.any { it.text == "Aavesham" })

        val playlistRes = SmartSearchSuggestionEngine.suggestLocal(
            rawQuery = "Late Nite",
            section = SearchSection.PLAYLIST,
            localPlaylists = listOf("Late Night Drive", "Morning Coffee")
        )
        assertTrue(playlistRes.suggestions.any { it.text == "Late Night Drive" && it.kind == SuggestionKind.LOCAL_PLAYLIST })
    }

    @Test
    fun podcastSection_autocorrectsPodcastTypos() {
        val res = SmartSearchSuggestionEngine.suggestLocal(
            rawQuery = "joe rogen",
            section = SearchSection.PODCAST,
            podcastTitles = listOf("Joe Rogan Experience", "Huberman Lab")
        )
        assertEquals("Joe Rogan Experience", res.didYouMean)
        assertTrue(res.suggestions.any { it.text == "Joe Rogan Experience" })
    }

    @Test
    fun parseGoogleSuggestJson_extractsUniqueCompletions() {
        val raw = """["due",["dua lipa","dua lipa levitating","dua lipa houdini","dua lipa"]]"""
        val parsed = SmartSearchSuggestionEngine.parseGoogleSuggestJson(raw)
        assertEquals(listOf("dua lipa", "dua lipa levitating", "dua lipa houdini"), parsed)
    }

    @Test
    fun publicPlaylistParsers_extractPlaylistsAndFilterShortTracks() {
        val deezerJson = """
            {
              "data": [
                {
                  "id": 908622995,
                  "title": "India Top Hits",
                  "nb_tracks": 40,
                  "picture_xl": "https://cdn.example/pl.jpg",
                  "tracklist": "https://api.deezer.com/playlist/908622995/tracks",
                  "user": { "name": "Editorial India" }
                }
              ]
            }
        """.trimIndent()
        val playlists = PublicPlaylistCatalogClient.parseDeezerPlaylistsJson(deezerJson, limit = 10, tag = "India")
        assertEquals(1, playlists.size)
        assertEquals("India Top Hits", playlists[0].title)
        assertEquals("Editorial India", playlists[0].curator)
        assertEquals(40, playlists[0].trackCount)

        val tracksJson = """
            {
              "data": [
                {
                  "title": "Short Jingle",
                  "duration": 25,
                  "artist": { "name": "Clip" },
                  "album": { "title": "Clips", "cover_xl": "https://cdn.example/c.jpg" }
                },
                {
                  "title": "Espresso",
                  "duration": 175,
                  "preview": "https://cdn.example/espresso.mp3",
                  "artist": { "name": "Sabrina Carpenter" },
                  "album": { "title": "Short n Sweet", "cover_xl": "https://cdn.example/e.jpg" }
                }
              ]
            }
        """.trimIndent()
        val tracks = PublicPlaylistCatalogClient.parseDeezerPlaylistTracksJson(tracksJson, limit = 10)
        assertEquals("Short <60s clips must be filtered out", 1, tracks.size)
        assertEquals("Espresso", tracks[0].title)
        assertEquals(175_000L, tracks[0].durationMs)

        val audiusJson = """
            {
              "data": [
                {
                  "id": "aud123",
                  "playlist_name": "Indie Night Drive",
                  "track_count": 18,
                  "user": { "name": "CrateCurator" },
                  "artwork": { "480x480": "https://cdn.example/aud.jpg" }
                }
              ]
            }
        """.trimIndent()
        val audiusPlaylists = PublicPlaylistCatalogClient.parseAudiusPlaylistsJson(audiusJson, limit = 10)
        assertEquals(1, audiusPlaylists.size)
        assertEquals("Indie Night Drive", audiusPlaylists[0].title)
        assertNotNull(audiusPlaylists[0].tracksEndpoint)
    }
}
