package com.prathyushin.musicgallery

import com.prathyushin.musicgallery.data.FunkwhaleCatalogClient
import com.prathyushin.musicgallery.data.ListenBrainzOfficialClient
import com.prathyushin.musicgallery.data.SomaFmCatalogClient
import com.prathyushin.musicgallery.data.SpotifyOfficialClient
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.radio.AlgorithmConfig
import com.prathyushin.musicgallery.radio.HybridEndlessQueueEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AlgorithmAndCatalogsUpgradeTest {

    @Test
    fun somaFmAndFunkwhaleParseOfficialJsonCatalogs() {
        val somaJson = """
            {
              "channels": [
                {
                  "id": "groovesalad",
                  "title": "Groove Salad",
                  "description": "A nicely chilled plate of ambient/downtempo beats and grooves.",
                  "dj": "Rusty Hodge",
                  "genre": "ambient|electronica",
                  "xlimage": "https://api.somafm.com/logos/512/groovesalad512.png"
                }
              ]
            }
        """.trimIndent()
        val soma = SomaFmCatalogClient.parseChannelsJson(somaJson)
        assertEquals(1, soma.size)
        assertEquals("Groove Salad", soma.first().title)
        assertEquals("https://ice2.somafm.com/groovesalad-128-mp3", soma.first().streamUrl)

        val fwJson = """
            {
              "results": [
                {
                  "id": 9001,
                  "title": "Monsoon Drift",
                  "listen_url": "/api/v1/listen/9001/",
                  "license": "CC-BY-4.0",
                  "artist": { "name": "Open Audio Collective" },
                  "album": {
                    "title": "Rainy Sessions",
                    "cover": { "urls": { "medium_square_crop": "/media/cover.jpg" } }
                  },
                  "uploads": [ { "duration": 212 } ]
                }
              ]
            }
        """.trimIndent()
        val fw = FunkwhaleCatalogClient.parseTracksJson(fwJson, "https://open.audio")
        assertEquals(1, fw.size)
        assertEquals("Monsoon Drift", fw.first().title)
        assertEquals("https://open.audio/api/v1/listen/9001/", fw.first().streamUrl)
        assertEquals("https://open.audio/media/cover.jpg", fw.first().artworkUrl)
    }

    @Test
    fun spotifyOfficialPkceAndListenBrainzParsersWork() {
        val verifier = SpotifyOfficialClient.generatePkceVerifier()
        val challenge = SpotifyOfficialClient.computePkceChallengeS256(verifier)
        assertTrue(verifier.length >= 43)
        assertTrue(challenge.isNotBlank() && !challenge.contains("="))

        val authUrl = SpotifyOfficialClient.buildAuthorizeUrl("my_client_123", challenge)
        assertTrue(authUrl.startsWith("https://accounts.spotify.com/authorize"))
        assertTrue(authUrl.contains("code_challenge_method=S256"))
        assertTrue(authUrl.contains("client_id=my_client_123"))

        val lbJson = """
            {
              "payload": {
                "mbids": [
                  { "artist_name": "Tycho" },
                  { "artist_name": "Bonobo" },
                  { "artist_name": "Tycho" }
                ]
              }
            }
        """.trimIndent()
        val lbArtists = ListenBrainzOfficialClient.parseRecommendationsJson(lbJson)
        assertEquals(listOf("Tycho", "Bonobo"), lbArtists)
    }

    @Test
    fun upgradedAlgorithmPreservesLanguageAffinityCircadianVibeAndSessionMomentum() {
        HybridEndlessQueueEngine.resetSessionFeedback()
        val cfg = AlgorithmConfig()

        val malayalamSeed = Track(
            id = -10L,
            title = "മഴപ്പാട്ട് Rain Melody",
            artist = "Kerala Acoustic",
            album = "Malayalam Chill",
            durationMs = 200_000L,
            contentUri = "https://example.com/1.mp3"
        )
        val malayalamCand = Track(
            id = -11L,
            title = "കാവ്യ Evening Song",
            artist = "Kochi Indie",
            album = "Malayalam Indie",
            durationMs = 205_000L,
            contentUri = "https://example.com/2.mp3"
        )
        val unrelatedCand = Track(
            id = -12L,
            title = "Heavy Thrash",
            artist = "Iron Noise",
            album = "Punjabi Bhangra",
            durationMs = 205_000L,
            contentUri = "https://example.com/3.mp3"
        )

        assertEquals("malayalam", HybridEndlessQueueEngine.detectLanguageFamily(malayalamSeed))
        val scoreMatch = HybridEndlessQueueEngine.scoreCandidate(
            malayalamSeed, malayalamCand, emptySet(), emptySet(), emptySet(), cfg, hourOfDay = 20
        )
        val scoreOther = HybridEndlessQueueEngine.scoreCandidate(
            malayalamSeed, unrelatedCand, emptySet(), emptySet(), emptySet(), cfg, hourOfDay = 20
        )
        assertTrue("Expected Malayalam candidate ($scoreMatch) > mismatched ($scoreOther)", scoreMatch > scoreOther)

        // Circadian late-night check: lofi/ambient beats upbeat morning
        val nightBonus = HybridEndlessQueueEngine.circadianVibeBonus(setOf("lofi", "ambient", "night"), hourOfDay = 23)
        val dayBonus = HybridEndlessQueueEngine.circadianVibeBonus(setOf("lofi", "ambient", "night"), hourOfDay = 13)
        assertTrue("Expected late night bonus ($nightBonus) > midday ($dayBonus)", nightBonus > dayBonus)

        // Session momentum: early skip penalizes artist immediately, completion boosts artist
        HybridEndlessQueueEngine.recordEarlySkip(malayalamCand)
        val afterSkip = HybridEndlessQueueEngine.scoreCandidate(
            malayalamSeed, malayalamCand, emptySet(), emptySet(), emptySet(), cfg, hourOfDay = 20
        )
        assertTrue("Expected early skip to lower score ($afterSkip < $scoreMatch)", afterSkip < scoreMatch)

        HybridEndlessQueueEngine.recordCompletedTrack(malayalamCand)
        val afterComplete = HybridEndlessQueueEngine.scoreCandidate(
            malayalamSeed, malayalamCand, emptySet(), emptySet(), emptySet(), cfg, hourOfDay = 20
        )
        assertTrue("Expected completion to raise score ($afterComplete > $afterSkip)", afterComplete > afterSkip)

        // Cross-source deduplication in blendOnlineAndOffline
        val dupLocal = malayalamCand.copy(id = 500L, contentUri = "content://media/external/audio/media/500")
        val blended = HybridEndlessQueueEngine.blendOnlineAndOffline(
            seed = malayalamSeed,
            onlineCandidates = listOf(malayalamCand, unrelatedCand),
            offlineLibrary = listOf(dupLocal),
            excludedIds = emptySet(),
            config = cfg,
            batchSize = 5
        )
        val keys = blended.map { it.normalizedMatchKey() }
        assertEquals("Duplicate song across online + local should be deduplicated", keys.size, keys.toSet().size)
        assertNotEquals(0, blended.size)
        HybridEndlessQueueEngine.resetSessionFeedback()
    }
}
