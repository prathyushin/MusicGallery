package com.prathyushin.musicgallery

import com.prathyushin.musicgallery.data.LegalCatalogTrack
import com.prathyushin.musicgallery.data.OpenAlbumAssembler
import com.prathyushin.musicgallery.data.OpenAlbumRelease
import com.prathyushin.musicgallery.data.OpenMusicCatalog
import com.prathyushin.musicgallery.data.OriginalTrackVerifier
import com.prathyushin.musicgallery.data.TrackOriginalityTier
import com.prathyushin.musicgallery.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OpenAlbumAndOriginalTrackTest {

    @Test
    fun selectAllAlbumAudioFilesExtractsMultiTrackAlbumDeduplicatesFormatsAndFiltersNoise() {
        val archiveFilesJson = """
            {
              "result": [
                {"name": "02_Rain_On_Glass.mp3", "title": "Rain On Glass", "track": "2/2", "length": "215.0", "source": "original"},
                {"name": "01_Opening_Theme.mp3", "title": "Opening Theme", "track": "1/2", "length": "188.0", "source": "derivative"},
                {"name": "01_Opening_Theme.flac", "title": "Opening Theme", "track": "1/2", "length": "188.0", "source": "original"},
                {"name": "00_Short_Intro.mp3", "title": "Short Intro", "track": "0", "length": "3.0", "source": "original"},
                {"name": "03_Temple_Bhajan.mp3", "title": "Temple Bhajan", "track": "3", "length": "240.0", "source": "original"}
              ]
            }
        """.trimIndent()

        val tracks = OpenMusicCatalog.selectAllAlbumAudioFiles(
            identifier = "classic_ost_1998",
            metadataFilesJson = archiveFilesJson,
            fallbackArtist = "Cinema Orchestra",
            preferLossless = true
        )

        assertEquals("Should keep exactly 2 eligible full-length non-religious tracks", 2, tracks.size)
        assertEquals("Opening Theme", tracks[0].title)
        assertEquals("FLAC", tracks[0].formatBadge)
        assertEquals(1, tracks[0].trackNumber)
        assertEquals("Rain On Glass", tracks[1].title)
        assertEquals(2, tracks[1].trackNumber)

        val album = OpenAlbumRelease(
            albumId = "classic_ost_1998",
            title = "Classic Cinema OST",
            artist = "Cinema Orchestra",
            sourceBadge = "Internet Archive",
            licenseBadge = "CC-BY",
            artworkUrl = "https://archive.org/services/img/classic_ost_1998",
            tracks = tracks.mapIndexed { idx, f ->
                Track(
                    id = -(idx + 1L),
                    title = f.title,
                    artist = f.artist,
                    album = "Classic Cinema OST",
                    durationMs = f.durationMs
                )
            },
            isSoundtrack = true
        )
        assertTrue(OpenAlbumAssembler.formatAlbumSummary(album).startsWith("Soundtrack · 2 tracks"))
    }

    @Test
    fun originalTrackVerifierClustersDuplicatesAndPromotesCleanOriginal() {
        val slowedCopy = LegalCatalogTrack(
            id = "v1",
            provider = "Audius",
            title = "Aaradhike (Slowed + Reverb)",
            artist = "Sooraj Santosh",
            durationMs = 275_000L,
            streamUrl = "https://discoveryprovider.audius.co/v1/tracks/v1/stream",
            artworkUrl = "https://creatornode.audius.co/art/v1.jpg",
            playCount = 1_200L
        )
        val liveCopy = LegalCatalogTrack(
            id = "v2",
            provider = "Funkwhale",
            title = "Aradhike (Live Unplugged)",
            artist = "Sooraj Santhosh",
            durationMs = 240_000L,
            streamUrl = "https://open.audio/api/v1/listen/v2",
            artworkUrl = ""
        )
        val cleanOriginal = LegalCatalogTrack(
            id = "v3",
            provider = "Audius",
            title = "Aaradhike",
            artist = "Sooraj Santhosh",
            album = "Ambili",
            durationMs = 232_000L,
            streamUrl = "https://discoveryprovider.audius.co/v1/tracks/v3/stream",
            artworkUrl = "https://creatornode.audius.co/art/1000x1000.jpg",
            playCount = 64_000L,
            favoriteCount = 3_400L,
            repostCount = 650L
        )

        val clusters = OriginalTrackVerifier.clusterByOriginal(listOf(slowedCopy, liveCopy, cleanOriginal))
        assertEquals("All 3 uploads should collapse into 1 canonical song cluster", 1, clusters.size)

        val cluster = clusters.first()
        assertEquals("v3", cluster.primaryTrack.id)
        assertEquals(TrackOriginalityTier.VERIFIED_ORIGINAL, cluster.originalityTier)
        assertEquals(2, cluster.alternateCount)
        assertTrue(cluster.originalityScore >= 65)
    }

    @Test
    fun musicBrainzRecordingJsonParsesOfficialMetadataAndCoverArtUrl() {
        val sampleJson = """
            {
              "recordings": [
                {
                  "title": "Midnight Skyline",
                  "length": 214000,
                  "artist-credit": [
                    {"artist": {"name": "Neon Pulse"}}
                  ],
                  "releases": [
                    {"id": "11111111-2222-3333-4444-555555555555", "title": "Night Drive OST", "date": "2023-06-15"}
                  ]
                }
              ]
            }
        """.trimIndent()

        val meta = OriginalTrackVerifier.parseMusicBrainzRecordingJson(sampleJson)
        assertEquals("Midnight Skyline", meta?.officialTitle)
        assertEquals("Neon Pulse", meta?.officialArtist)
        assertEquals("Night Drive OST", meta?.releaseTitle)
        assertEquals(2023, meta?.releaseYear)
        assertEquals(214_000L, meta?.officialDurationMs)
        assertEquals(
            "https://coverartarchive.org/release/11111111-2222-3333-4444-555555555555/front-500",
            meta?.coverArtUrl
        )
    }
}
