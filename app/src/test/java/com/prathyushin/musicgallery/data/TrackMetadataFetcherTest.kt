package com.prathyushin.musicgallery.data

import com.prathyushin.musicgallery.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackMetadataFetcherTest {

    @Test
    fun detectsUnknownArtistsAndAlbums() {
        assertTrue(TrackMetadataFetcher.isUnknownArtist(""))
        assertTrue(TrackMetadataFetcher.isUnknownArtist("Unknown Artist"))
        assertTrue(TrackMetadataFetcher.isUnknownArtist("<unknown>"))
        assertTrue(TrackMetadataFetcher.isUnknownArtist("Various Artists"))
        assertFalse(TrackMetadataFetcher.isUnknownArtist("A. R. Rahman"))

        assertTrue(TrackMetadataFetcher.isUnknownAlbum("Download"))
        assertTrue(TrackMetadataFetcher.isUnknownAlbum("WhatsApp Audio"))
        assertTrue(TrackMetadataFetcher.isUnknownAlbum("<unknown>"))
        assertFalse(TrackMetadataFetcher.isUnknownAlbum("Roja (Original Motion Picture Soundtrack)"))
    }

    @Test
    fun cleansNoisyFilenamesIntoSearchQuery() {
        val cleaned = TrackMetadataFetcher.buildCleanTitleQuery(
            title = "04 - Uyire (Official Music Video) [320kbps].mp3"
        )
        assertEquals("Uyire", cleaned)

        val fromPath = TrackMetadataFetcher.buildCleanTitleQuery(
            title = "",
            filePath = "/storage/emulated/0/Download/01_Blinding_Lights_(Official Audio).m4a"
        )
        assertEquals("Blinding Lights", fromPath)
    }

    @Test
    fun parsesItunesMetadataJsonUsingMiniJsonParser() {
        val sampleJson = """
            {
              "resultCount": 2,
              "results": [
                {
                  "trackName": "Munbe Vaa",
                  "artistName": "A. R. Rahman, Shreya Ghoshal & Naresh Iyer",
                  "collectionName": "Sillunu Oru Kaadhal (Original Motion Picture Soundtrack)",
                  "releaseDate": "2006-08-18T07:00:00Z",
                  "primaryGenreName": "Soundtrack",
                  "trackTimeMillis": 359000,
                  "artworkUrl100": "https://is1-ssl.mzstatic.com/image/thumb/Music/100x100bb.jpg"
                },
                {
                  "trackName": "Ignored Unknown",
                  "artistName": "Unknown Artist",
                  "collectionName": "Random"
                }
              ]
            }
        """.trimIndent()

        val parsed = TrackMetadataFetcher.parseItunesMetadataJson(sampleJson)
        assertEquals(1, parsed.size)
        val first = parsed.first()
        assertEquals("Munbe Vaa", first.title)
        assertEquals("A. R. Rahman, Shreya Ghoshal & Naresh Iyer", first.artist)
        assertEquals("Sillunu Oru Kaadhal (Original Motion Picture Soundtrack)", first.album)
        assertEquals(2006, first.year)
        assertEquals("Soundtrack", first.genre)
        assertEquals(359000L, first.durationMs)
        assertTrue(first.artworkUrl.endsWith("600x600bb.jpg"))
    }

    @Test
    fun picksBestCandidateByTitleAndDuration() {
        val candidates = listOf(
            OnlineTrackMetadata(
                title = "Munbe Vaa (Lo-Fi Remix)",
                artist = "Random DJ",
                album = "Lo-Fi Beats",
                year = 2023,
                durationMs = 150_000L
            ),
            OnlineTrackMetadata(
                title = "Munbe Vaa",
                artist = "A. R. Rahman & Shreya Ghoshal",
                album = "Sillunu Oru Kaadhal",
                year = 2006,
                durationMs = 358_000L
            )
        )
        val best = TrackMetadataFetcher.pickBestCandidate(
            trackTitle = "Munbe Vaa",
            durationMs = 359_000L,
            candidates = candidates
        )
        assertNotNull(best)
        assertEquals("A. R. Rahman & Shreya Ghoshal", best!!.artist)
        assertEquals(2006, best.year)
    }

    @Test
    fun rejectsUnrelatedCandidate() {
        val unrelated = listOf(
            OnlineTrackMetadata(
                title = "Completely Different Song",
                artist = "Some Artist",
                album = "Other Album",
                year = 2020,
                durationMs = 200_000L
            )
        )
        val best = TrackMetadataFetcher.pickBestCandidate(
            trackTitle = "Kaantha Njanum Varunnunde",
            durationMs = 240_000L,
            candidates = unrelated
        )
        assertNull(best)
    }

    @Test
    fun mergeMetadataFillsMissingFieldsWithoutOverwritingValidOnes() {
        val trackMissingArtist = Track(
            id = 42L,
            title = "Munbe Vaa",
            artist = "Unknown Artist",
            album = "Download",
            durationMs = 359_000L,
            year = 0
        )
        val candidate = OnlineTrackMetadata(
            title = "Munbe Vaa (From Sillunu Oru Kaadhal)",
            artist = "A. R. Rahman & Shreya Ghoshal",
            album = "Sillunu Oru Kaadhal",
            year = 2006
        )

        val merged = TrackMetadataFetcher.mergeMetadata(trackMissingArtist, candidate)
        assertNotNull(merged)
        assertEquals("Munbe Vaa", merged!!.title)
        assertEquals("A. R. Rahman & Shreya Ghoshal", merged.artist)
        assertEquals("Sillunu Oru Kaadhal", merged.album)
        assertEquals(2006, merged.year)

        // Already-complete track should not be overwritten
        val completeTrack = Track(
            id = 43L,
            title = "Munbe Vaa",
            artist = "A. R. Rahman",
            album = "Sillunu Oru Kaadhal",
            durationMs = 359_000L,
            year = 2006
        )
        assertNull(TrackMetadataFetcher.mergeMetadata(completeTrack, candidate))
    }

    @Test
    fun liveRadioTracksAreExcludedFromEnrichment() {
        val radio = Track(
            id = 99L,
            title = "Chill Beats FM",
            artist = "Unknown Artist",
            album = "Live Radio",
            durationMs = 0L,
            folderName = "Live Radio"
        )
        assertFalse(TrackMetadataFetcher.needsMetadataEnrichment(radio))
    }
}
