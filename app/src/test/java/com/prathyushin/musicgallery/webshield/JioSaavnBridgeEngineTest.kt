package com.prathyushin.musicgallery.webshield

import android.content.Context
import com.prathyushin.musicgallery.explorer.api.ExplorerFeatureFlags
import com.prathyushin.musicgallery.explorer.api.NuclearSwitch
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.playback.VibeLockedMasterConductor
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class JioSaavnBridgeEngineTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        NuclearSwitch.runtimeOverrideForTesting = null
        ExplorerFeatureFlags.setRemoteKillSwitch(context, false)
    }

    @After
    fun tearDown() {
        NuclearSwitch.runtimeOverrideForTesting = null
        ExplorerFeatureFlags.setRemoteKillSwitch(context, false)
    }

    @Test
    fun nuclearSwitchArmed_killsAllJioSaavnFlagsAndNetworkCalls() = runBlocking {
        ExplorerFeatureFlags.setJioSaavnExplorerEnabled(context, true)
        assertTrue(NuclearSwitch.isJioSaavnAllowed(context))

        NuclearSwitch.runtimeOverrideForTesting = true

        assertFalse(NuclearSwitch.isJioSaavnAllowed(context, defaultEnabled = true))
        assertFalse(ExplorerFeatureFlags.isJioSaavnExplorerEnabled(context, defaultEnabled = true))
        ExplorerFeatureFlags.setJioSaavnExplorerEnabled(context, true)
        assertFalse(ExplorerFeatureFlags.jioSaavnEnabled.value)

        val feed = JioSaavnDomBridge.fetchExploreFeed("Malayalam")
        assertTrue(feed.topCharts.isEmpty())
        assertTrue(feed.topHits.isEmpty())
        assertTrue(feed.editorialPlaylists.isEmpty())
        assertTrue(JioSaavnDomBridge.fetchSearchTracks("Arijit Singh").isEmpty())
        assertTrue(JioSaavnDomBridge.fetchSearchPlaylists("Malayalam hits").isEmpty())
        assertTrue(JioSaavnDomBridge.fetchPlaylistTracks("12345").isEmpty())
        assertTrue(JioSaavnDomBridge.fetchNextUpTracks("abc123").isEmpty())
        assertTrue(JioSaavnDomBridge.fetchSearchSuggestions("Aavesham").isEmpty())
    }

    @Test
    fun parseLaunchDataJson_extractsTopChartsEditorialPlaylistsAndTopHits() {
        val sampleJson = """
            {
              "charts": [
                {
                  "id": "chart_ml_1",
                  "title": "Malayalam Top 50",
                  "subtitle": "JioSaavn Charts",
                  "image": "http://c.saavncdn.com/editorial/ml_150x150.jpg",
                  "count": "50",
                  "perma_url": "https://www.jiosaavn.com/featured/malayalam-top-50/chart_ml_1"
                }
              ],
              "top_playlists": [
                {
                  "id": "pl_101",
                  "title": "Kochi &amp; Chill",
                  "subtitle": "Editorial Mix",
                  "image": "https://c.saavncdn.com/editorial/kochi_150x150.jpg",
                  "more_info": { "song_count": "28" },
                  "perma_url": "https://www.jiosaavn.com/featured/kochi-chill/pl_101"
                }
              ],
              "new_trending": [
                {
                  "id": "song_99",
                  "type": "song",
                  "title": "Illuminati &quot;Aavesham&quot;",
                  "subtitle": "Sushin Shyam - Aavesham",
                  "language": "malayalam",
                  "image": "https://c.saavncdn.com/123/aavesham_150x150.jpg",
                  "perma_url": "https://www.jiosaavn.com/song/illuminati/song_99",
                  "more_info": {
                    "album": "Aavesham",
                    "duration": "215",
                    "artistMap": {
                      "primary_artists": [
                        { "name": "Sushin Shyam" },
                        { "name": "Dabzee" }
                      ]
                    }
                  }
                }
              ]
            }
        """.trimIndent()

        val feed = JioSaavnDomBridge.parseLaunchDataJson(sampleJson)
        assertEquals(1, feed.topCharts.size)
        assertEquals("Malayalam Top 50", feed.topCharts.first().title)
        assertEquals("https://c.saavncdn.com/editorial/ml_500x500.jpg", feed.topCharts.first().artworkUrl)

        assertEquals(1, feed.editorialPlaylists.size)
        assertEquals("Kochi & Chill", feed.editorialPlaylists.first().title)
        assertEquals(28, feed.editorialPlaylists.first().songCount)

        assertEquals(1, feed.topHits.size)
        val hit = feed.topHits.first()
        assertEquals("Illuminati \"Aavesham\"", hit.title)
        assertEquals("Sushin Shyam, Dabzee", hit.artist)
        assertEquals("3:35", hit.durationText)
        assertEquals("https://c.saavncdn.com/123/aavesham_500x500.jpg", hit.artworkUrl)
    }

    @Test
    fun vibeLockedMasterConductor_interleavesJioSaavnWithYtAndLocalWhileBlockingWhiplash() {
        val seed = JioSaavnTrack(
            songId = "js_hype_1",
            title = "Illuminati Party Anthem",
            artist = "Sushin Shyam",
            album = "Aavesham",
            durationSec = 210,
            language = "malayalam"
        ).toTrack()

        val ytMatch = Track(
            id = -101L,
            title = "Armadham Club Mix",
            artist = "Pranavam Sasi",
            album = "Aavesham",
            durationMs = 200_000L,
            contentUri = "ytclient://abc12345678",
            stableTrackKey = "youtube_music:abc12345678"
        )

        val jioMatch = JioSaavnTrack(
            songId = "js_hype_2",
            title = "Jaada Dance Beat",
            artist = "Sushin Shyam",
            album = "Aavesham",
            durationSec = 195,
            language = "malayalam"
        ).toTrack()

        val sadWhiplash = JioSaavnTrack(
            songId = "js_sad_1",
            title = "Heartbreak Lullaby Sad Piano",
            artist = "Sleep Pianist",
            album = "Quiet Tears",
            durationSec = 240,
            language = "english"
        ).toTrack()

        assertTrue(VibeLockedMasterConductor.isJioSaavnTrack(seed))
        val mixed = VibeLockedMasterConductor.buildVibeLockedMixedQueue(
            seed = seed,
            localPool = emptyList(),
            openPool = emptyList(),
            ytPool = listOf(ytMatch),
            jioSaavnPool = listOf(jioMatch, sadWhiplash),
            limit = 10
        )

        assertEquals(seed.id, mixed.first().id)
        assertTrue(mixed.any { it.id == ytMatch.id })
        assertTrue(mixed.any { it.id == jioMatch.id })
        assertFalse(mixed.any { it.id == sadWhiplash.id })
    }

    @Test
    fun braveShieldIncludesJioSaavnCosmeticSelectors() {
        val selectors = CosmeticAndScriptletShield.selectorsForHost("www.jiosaavn.com")
        assertTrue(selectors.contains(".c-banner--pro"))
        assertTrue(selectors.contains("[data-testid=\"pro-banner\"]"))
    }
}
