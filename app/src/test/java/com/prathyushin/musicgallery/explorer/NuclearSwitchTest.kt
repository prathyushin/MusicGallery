package com.prathyushin.musicgallery.explorer

import android.content.Context
import com.prathyushin.musicgallery.explorer.api.ExplorerFeatureFlags
import com.prathyushin.musicgallery.explorer.api.NuclearSwitch
import com.prathyushin.musicgallery.webshield.YtClientDomBridge
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NuclearSwitchTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        NuclearSwitch.runtimeOverrideForTesting = null
        ExplorerFeatureFlags.setRemoteKillSwitch(context, false)
        ExplorerFeatureFlags.setYoutubeExplorerEnabled(context, false)
    }

    @After
    fun tearDown() {
        NuclearSwitch.runtimeOverrideForTesting = null
        ExplorerFeatureFlags.setRemoteKillSwitch(context, false)
    }

    @Test
    fun productionDefault_isDisarmed() {
        assertFalse(
            "YT_CLIENT_NUCLEAR_OFF must remain false (DISARMED) until explicitly armed for release",
            NuclearSwitch.YT_CLIENT_NUCLEAR_OFF
        )
        assertFalse(NuclearSwitch.isArmed(context))
    }

    @Test
    fun whenArmed_blocksFeatureFlagsAndUserCannotReEnable() {
        // First enable locally while disarmed
        ExplorerFeatureFlags.setYoutubeExplorerEnabled(context, true)
        assertTrue(ExplorerFeatureFlags.isYoutubeExplorerEnabled(context))
        assertTrue(NuclearSwitch.isYtClientAllowed(context))

        // Arm the Nuclear Switch
        NuclearSwitch.runtimeOverrideForTesting = true

        assertTrue(NuclearSwitch.isArmed(context))
        assertFalse(NuclearSwitch.isYtClientAllowed(context, defaultEnabled = true))
        assertFalse(ExplorerFeatureFlags.isYoutubeExplorerEnabled(context, defaultEnabled = true))
        assertFalse(ExplorerFeatureFlags.syncFromPrefs(context, defaultEnabled = true))
        assertFalse(ExplorerFeatureFlags.youtubeEnabled.value)

        // Attempting to re-enable locally must be ignored
        ExplorerFeatureFlags.setYoutubeExplorerEnabled(context, true)
        assertFalse(ExplorerFeatureFlags.isYoutubeExplorerEnabled(context, defaultEnabled = true))
        assertFalse(ExplorerFeatureFlags.youtubeEnabled.value)
    }

    @Test
    fun whenArmed_allYtClientDomBridgeEntryPointsShortCircuitEmpty() = runBlocking {
        NuclearSwitch.runtimeOverrideForTesting = true

        val httpTracks = YtClientDomBridge.fetchCatalogViaHttp("Arijit Singh", "Trending")
        val catalogPage = YtClientDomBridge.fetchCatalogPage("Malayalam hits", "Malayalam")
        val podcastPage = YtClientDomBridge.fetchPodcastPage("tech", "Tech")
        val creatorEps = YtClientDomBridge.fetchCreatorPodcastEpisodes("Lex Fridman")
        val suggestions = YtClientDomBridge.fetchSearchSuggestions("Dua Lipa")
        val nextUp = YtClientDomBridge.fetchNextUpTracks("dQw4w9WgXcQ")

        assertTrue(httpTracks.isEmpty())
        assertTrue(catalogPage.tracks.isEmpty())
        assertNull(catalogPage.continuationToken)
        assertTrue(podcastPage.tracks.isEmpty())
        assertNull(podcastPage.continuationToken)
        assertTrue(creatorEps.isEmpty())
        assertTrue(suggestions.isEmpty())
        assertTrue(nextUp.isEmpty())
    }

    @Test
    fun whenDisarmed_localToggleAndRemoteKillSwitchWorkNormally() {
        assertFalse(NuclearSwitch.isArmed(context))

        ExplorerFeatureFlags.setYoutubeExplorerEnabled(context, true)
        assertTrue(ExplorerFeatureFlags.isYoutubeExplorerEnabled(context))
        assertTrue(ExplorerFeatureFlags.youtubeEnabled.value)
        assertTrue(NuclearSwitch.isYtClientAllowed(context))

        // Remote kill switch also arms NuclearSwitch for that context
        ExplorerFeatureFlags.setRemoteKillSwitch(context, true)
        assertTrue(NuclearSwitch.isArmed(context))
        assertFalse(ExplorerFeatureFlags.isYoutubeExplorerEnabled(context, defaultEnabled = true))
        assertFalse(ExplorerFeatureFlags.youtubeEnabled.value)

        // Disabling remote kill switch restores local preference
        ExplorerFeatureFlags.setRemoteKillSwitch(context, false)
        assertFalse(NuclearSwitch.isArmed(context))
        assertEquals(true, ExplorerFeatureFlags.isYoutubeExplorerEnabled(context))
    }
}
