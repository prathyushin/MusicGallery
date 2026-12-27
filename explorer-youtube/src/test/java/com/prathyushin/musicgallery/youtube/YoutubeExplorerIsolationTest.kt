package com.prathyushin.musicgallery.youtube

import android.content.Context
import com.prathyushin.musicgallery.explorer.api.ExplorerFeatureFlags
import com.prathyushin.musicgallery.youtube.data.YoutubeCatalogRepository
import com.prathyushin.musicgallery.youtube.data.YoutubeTempCache
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class YoutubeExplorerIsolationTest {

    @Test
    fun featureFlag_defaultsOff_andRemoteKillSwitchOverridesLocal() {
        val context: Context = RuntimeEnvironment.getApplication()
        ExplorerFeatureFlags.setRemoteKillSwitch(context, false)
        ExplorerFeatureFlags.setYoutubeExplorerEnabled(context, false)

        assertFalse("YouTube Explorer must default to OFF", ExplorerFeatureFlags.isYoutubeExplorerEnabled(context))

        ExplorerFeatureFlags.setYoutubeExplorerEnabled(context, true)
        assertTrue(ExplorerFeatureFlags.isYoutubeExplorerEnabled(context))

        ExplorerFeatureFlags.setRemoteKillSwitch(context, true)
        assertFalse("Remote kill switch must override local enabled flag", ExplorerFeatureFlags.isYoutubeExplorerEnabled(context))
    }

    @Test
    fun tempCache_usesIsolatedDirectoryAndClearsCleanly() {
        val context: Context = RuntimeEnvironment.getApplication()
        val dir = YoutubeFeature.tempCacheDirectory(context)
        assertEquals("youtube_explorer_temp", dir.name)

        YoutubeTempCache.writeCachedSearchJson(context, "lofi beats", """{"items":[]}""")
        assertEquals("""{"items":[]}""", YoutubeTempCache.readCachedSearchJson(context, "lofi beats"))

        val freed = YoutubeFeature.clearTempCache(context)
        assertTrue(freed > 0L)
        assertEquals(0, YoutubeTempCache.stats(context).fileCount)
    }

    @Test
    fun officialSearchJson_parsesTracksAndDecodesEntities() {
        val sample = """
            {
              "items": [
                {
                  "id": { "videoId": "abc123XYZ" },
                  "snippet": {
                    "title": "Daft Punk &amp; Pharrell &#39;Live&#39;",
                    "channelTitle": "Official Artist",
                    "thumbnails": {
                      "high": { "url": "https://i.ytimg.com/vi/abc123XYZ/hqdefault.jpg" }
                    }
                  }
                }
              ]
            }
        """.trimIndent()
        val items = YoutubeCatalogRepository.parseOfficialSearchJson(sample)
        assertEquals(1, items.size)
        assertEquals("abc123XYZ", items[0].videoId)
        assertEquals("Daft Punk & Pharrell 'Live'", items[0].title)
        assertEquals("https://music.youtube.com/watch?v=abc123XYZ", items[0].musicWatchUrl)
    }
}
