package com.prathyushin.musicgallery

import com.prathyushin.musicgallery.data.CoverArtCandidate
import com.prathyushin.musicgallery.data.CoverArtFetcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverArtFetcherTest {

    @Test
    fun buildCleanSearchQuery_stripsQuotesBitrateAndExtensions() {
        val q = CoverArtFetcher.buildCleanSearchQuery(
            title = "01 - \"Kiss Me\" (Official Video) [320kbps].mp3",
            artist = "Sixpence None The Richer"
        )
        assertEquals("Kiss Me Sixpence None The Richer", q)
    }

    @Test
    fun buildCleanSearchQuery_dropsUnknownArtist() {
        val q = CoverArtFetcher.buildCleanSearchQuery(
            title = "Naadan Vibe_HD.flac",
            artist = "<unknown>"
        )
        assertEquals("Naadan Vibe HD", q)
    }

    @Test
    fun parseItunesSearchJson_upgradesToHighResAndFiltersUnsafeUrls() {
        val sample = """
            {
              "resultCount": 2,
              "results": [
                {
                  "trackName": "In Da Club",
                  "artistName": "50 Cent",
                  "collectionName": "Get Rich or Die Tryin'",
                  "trackTimeMillis": 193466,
                  "artworkUrl100": "https://is1-ssl.mzstatic.com/image/thumb/Music/v4/100x100bb.jpg"
                },
                {
                  "trackName": "Bad",
                  "artistName": "Local",
                  "artworkUrl100": "http://127.0.0.1/evil.jpg"
                }
              ]
            }
        """.trimIndent()
        val parsed = CoverArtFetcher.parseItunesSearchJson(sample)
        assertEquals(1, parsed.size)
        assertTrue(parsed.first().artworkUrl.contains("600x600bb.jpg"))
        assertEquals("50 Cent", parsed.first().artist)
        assertEquals(193466L, parsed.first().durationMs)
    }

    @Test
    fun parseDeezerSearchJson_extractsHighResCoverXlAndDuration() {
        val sample = """
            {
              "data": [
                {
                  "title": "Malare",
                  "duration": 313,
                  "artist": { "name": "Vijay Yesudas" },
                  "album": {
                    "title": "Premam (Original Motion Picture Soundtrack)",
                    "cover_xl": "https://e-cdns-images.dzcdn.net/images/cover/abc123/1000x1000-000000-80-0-0.jpg",
                    "cover_big": "https://e-cdns-images.dzcdn.net/images/cover/abc123/500x500-000000-80-0-0.jpg"
                  }
                },
                {
                  "title": "Unsafe",
                  "duration": 180,
                  "artist": { "name": "Test" },
                  "album": {
                    "title": "Evil",
                    "cover_xl": "http://localhost/cover.jpg"
                  }
                }
              ]
            }
        """.trimIndent()
        val parsed = CoverArtFetcher.parseDeezerSearchJson(sample)
        assertEquals(1, parsed.size)
        assertEquals("Malare", parsed.first().title)
        assertEquals("Vijay Yesudas", parsed.first().artist)
        assertEquals("Deezer", parsed.first().source)
        assertEquals(313_000L, parsed.first().durationMs)
        assertTrue(parsed.first().artworkUrl.contains("1000x1000"))
    }

    @Test
    fun parseMusicBrainzSearchJson_buildsCoverArtArchiveUrl() {
        val sample = """
            {
              "recordings": [
                {
                  "title": "Blinding Lights",
                  "length": 200040,
                  "artist-credit": [
                    { "name": "The Weeknd" }
                  ],
                  "releases": [
                    { "id": "b1a2c3d4-e5f6-7890-abcd-ef1234567890", "title": "After Hours" }
                  ]
                }
              ]
            }
        """.trimIndent()
        val parsed = CoverArtFetcher.parseMusicBrainzSearchJson(sample)
        assertEquals(1, parsed.size)
        assertEquals(
            "https://coverartarchive.org/release/b1a2c3d4-e5f6-7890-abcd-ef1234567890/front-500",
            parsed.first().artworkUrl
        )
        assertEquals("The Weeknd", parsed.first().artist)
        assertEquals("After Hours", parsed.first().album)
        assertEquals("CoverArtArchive", parsed.first().source)
    }

    @Test
    fun rankCandidatesForTrack_prefersExactArtistAndAlbumMatchOverWrongCover() {
        val wrongCover = CoverArtCandidate(
            artworkUrl = "https://example.com/wrong.jpg",
            title = "Blinding Lights (8D Slowed Remix)",
            artist = "Random DJ",
            album = "TikTok Hits",
            source = "iTunes",
            durationMs = 240_000L
        )
        val exactCover = CoverArtCandidate(
            artworkUrl = "https://example.com/exact.jpg",
            title = "Blinding Lights",
            artist = "The Weeknd",
            album = "After Hours",
            source = "Deezer",
            durationMs = 200_000L
        )

        val ranked = CoverArtFetcher.rankCandidatesForTrack(
            candidates = listOf(wrongCover, exactCover),
            title = "01 - Blinding Lights [320kbps].mp3",
            artist = "The Weeknd",
            album = "After Hours",
            durationMs = 200_040L
        )

        assertEquals(2, ranked.size)
        assertEquals("https://example.com/exact.jpg", ranked.first().first.artworkUrl)
        assertTrue(ranked.first().second > 0.80f)
        assertTrue(ranked.first().second > ranked.last().second)
    }

    @Test
    fun parseBingImageHtml_extractsHighResUrlsAcrossWebsites() {
        val html = """
            <a m="{&quot;murl&quot;:&quot;https://images.example.com/posters/king.jpg&quot;,&quot;t&quot;:&quot;King&quot;}"></a>
            <a m="{&quot;murl&quot;:&quot;https://cdn.other.org/icon.svg&quot;}"></a>
            <a m="{&quot;murl&quot;:&quot;https://photos.site.net/cover2.webp&quot;}"></a>
        """.trimIndent()
        val parsed = CoverArtFetcher.parseBingImageHtml(html, query = "King poster", limit = 10)
        assertEquals(2, parsed.size)
        assertEquals("https://images.example.com/posters/king.jpg", parsed[0].artworkUrl)
        assertEquals("https://photos.site.net/cover2.webp", parsed[1].artworkUrl)
    }

    @Test
    fun parseDuckDuckGoImageJson_extractsUnfilteredWebPhotos() {
        val json = """
            {
              "results": [
                { "title": "Aavesham Still", "image": "https://cdn.movies.org/aavesham.jpg" },
                { "title": "Skip SVG", "image": "https://cdn.movies.org/logo.svg" }
              ]
            }
        """.trimIndent()
        val parsed = CoverArtFetcher.parseDuckDuckGoImageJson(json, query = "Aavesham", limit = 10)
        assertEquals(1, parsed.size)
        assertEquals("https://cdn.movies.org/aavesham.jpg", parsed[0].artworkUrl)
        assertEquals("Aavesham Still", parsed[0].title)
    }

    @Test
    fun extractImagesFromHtml_extractsOpenGraphAndRelativeImgUrls() {
        val html = """
            <html>
              <head>
                <meta property="og:image" content="https://cinema.example.com/hero.jpg" />
              </head>
              <body>
                <img src="/media/still-1.png" />
                <img src="/favicon.ico" />
              </body>
            </html>
        """.trimIndent()
        val extracted = CoverArtFetcher.extractImagesFromHtml(html, "https://cinema.example.com/film/1")
        assertEquals(2, extracted.size)
        assertEquals("https://cinema.example.com/hero.jpg", extracted[0].artworkUrl)
        assertEquals("https://cinema.example.com/media/still-1.png", extracted[1].artworkUrl)
    }
}
