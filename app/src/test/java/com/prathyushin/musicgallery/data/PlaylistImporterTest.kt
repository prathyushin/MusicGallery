package com.prathyushin.musicgallery.data

import com.prathyushin.musicgallery.model.Track
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistImporterTest {

    @Test
    fun normalizeKeepsIndicVowelSigns() {
        listOf("പ്രണയം", "तुम ही हो", "காதல்").forEach {
            assertEquals(it, PlaylistImporter.normalizeText(it))
        }
    }

    @Test
    fun parsesExportifyAndTuneMyMusicCsvWithQuotesEscapesAndBom() {
        val csv = "\uFEFFTrack Name,Artist Name(s),Album Name\r\n" +
            "\"Hello, World (Remastered)\",\"A. R. Rahman; Shreya Ghoshal\",\"Best of \"\"2025\"\"\"\r\n" +
            "Midnight Rain,Taylor Swift,Midnights\n" +
            "   ,Empty Artist,Ignored\n"

        val rows = CsvPlaylistParser.parse(csv)
        assertEquals(2, rows.size)
        assertEquals("Hello, World (Remastered)", rows[0].title)
        assertEquals("A. R. Rahman", rows[0].artist)
        assertEquals("Best of \"2025\"", rows[0].album)
        assertEquals("Midnight Rain", rows[1].title)
        assertEquals("Taylor Swift", rows[1].artist)
        assertEquals("Midnights", rows[1].album)
    }

    @Test
    fun returnsEmptyWhenRequiredColumnsMissing() {
        val csv = "Genre,Year\nPop,2024\n"
        assertTrue(CsvPlaylistParser.parse(csv).isEmpty())
    }

    @Test
    fun normalizeStripsVersionNoiseAndPreservesUnicode() {
        assertEquals(
            "golden hour",
            PlaylistImporter.normalizeText("Golden Hour (Remastered 2024) [Official Audio]")
        )
        assertEquals(
            "kashmir",
            PlaylistImporter.normalizeText("Kashmir - Live at O2 Arena")
        )
        assertEquals(
            "മഴ",
            PlaylistImporter.normalizeText("മഴ (Acoustic)")
        )
    }

    @Test
    fun matchesLocalFirstThenOpenCatalogsThenUnmatchedWanted() = runBlocking {
        val localTrack = Track(
            id = 101L,
            title = "Sunset Drive",
            artist = "Kochi Beats",
            album = "Monsoon",
            durationMs = 210_000L
        )
        val catalogTrack = Track(
            id = -505L,
            title = "Open Sky",
            artist = "CC Collective",
            album = "Audius",
            durationMs = 190_000L,
            contentUri = "https://audius.example/stream/505"
        )

        val fakeCatalog = object : CatalogSearcher {
            override val providerName: String = "Audius"
            override suspend fun search(title: String, artist: String): ImportedCandidate? {
                return if (title.equals("Open Sky", ignoreCase = true)) {
                    ImportedCandidate(track = catalogTrack, provider = providerName, confidence = 0.92f)
                } else {
                    null
                }
            }
        }

        val importer = PlaylistImporter(
            localMatcher = { normTitle, _ -> if (normTitle.contains("sunset drive")) 101L else null },
            localTracksById = mapOf(101L to localTrack),
            catalogs = listOf(fakeCatalog)
        )

        val results = importer.import(
            listOf(
                ImportRow("Sunset Drive (Remastered)", "Kochi Beats", "Monsoon"),
                ImportRow("Open Sky", "CC Collective", null),
                ImportRow("Rare Unreleased Demo", "Unknown Indie", null)
            )
        )

        assertEquals(3, results.size)
        assertTrue(results[0] is MatchResult.Local)
        assertEquals(101L, (results[0] as MatchResult.Local).trackId)

        assertTrue(results[1] is MatchResult.Catalog)
        assertEquals("Audius", (results[1] as MatchResult.Catalog).hit.provider)
        assertEquals(-505L, (results[1] as MatchResult.Catalog).hit.track.id)

        assertTrue(results[2] is MatchResult.Unmatched)
        assertEquals("Rare Unreleased Demo", (results[2] as MatchResult.Unmatched).row.title)
    }

    @Test
    fun tasteSeederUsesWeakPriorRewardOfZeroPointTwoFive() {
        assertEquals(0.25f, PlaylistImportTasteSeeder.IMPORT_PRIOR_REWARD, 0.0001f)
    }
}
