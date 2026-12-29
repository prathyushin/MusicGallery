package com.prathyushin.musicgallery.webshield

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ExploreSearchJioSaavnRegressionTest {

    @Test
    fun jioSaavnBridgeUsesDesktopUaAndHooksDetachedAudioInstances() {
        assertFalse(
            "Desktop WebView UA must not advertise Mobile so JioSaavn serves the HTML5 web player",
            JioSaavnDomBridge.DESKTOP_WEB_USER_AGENT.contains("Mobile", ignoreCase = true)
        )
        assertTrue(
            "Desktop UA should present Chrome desktop",
            JioSaavnDomBridge.DESKTOP_WEB_USER_AGENT.contains("Chrome/")
        )

        val hook = JioSaavnDomBridge.buildAudioHookScript()
        assertTrue("Hook should intercept HTMLMediaElement.prototype.play", hook.contains("HTMLMediaElement.prototype.play"))
        assertTrue("Hook should intercept window.Audio constructor", hook.contains("window.Audio"))
        assertTrue("Hook should track active audio reference", hook.contains("window.__mgActiveAudio"))

        val pollJs = JioSaavnDomBridge.buildPlaybackStateJs(autoPlayIfIdle = true)
        assertTrue("Poll script should inspect window.__mgActiveAudio", pollJs.contains("window.__mgActiveAudio"))
        assertTrue("Poll script should inspect window.__mgAudioList", pollJs.contains("window.__mgAudioList"))

        val playJs = JioSaavnDomBridge.buildPlayJs()
        val pauseJs = JioSaavnDomBridge.buildPauseJs()
        val seekJs = JioSaavnDomBridge.buildSeekToJs(42.0)
        assertTrue("Play JS should control __mgActiveAudio", playJs.contains("window.__mgActiveAudio"))
        assertTrue("Pause JS should pause __mgActiveAudio and __mgAudioList", pauseJs.contains("window.__mgActiveAudio") && pauseJs.contains("window.__mgAudioList"))
        assertTrue("Seek JS should seek __mgActiveAudio", seekJs.contains("window.__mgActiveAudio") && seekJs.contains("42.0"))
    }

    @Test
    fun searchScreenClearsJioSaavnAndPrioritizesLocalAndStreamingWorld() {
        val searchFile = File("src/main/java/com/prathyushin/musicgallery/ui/screens/SearchScreen.kt")
            .takeIf { it.exists() }
            ?: File("app/src/main/java/com/prathyushin/musicgallery/ui/screens/SearchScreen.kt")
        assertTrue("SearchScreen.kt must exist", searchFile.exists())
        val content = searchFile.readText()

        assertTrue(
            "SearchScreen must clear jioSaavnHits on new/short queries",
            content.split("jioSaavnHits = emptyList()").size >= 3
        )

        val localIdx = content.indexOf("LOCAL LIBRARY (\${localResults.size})")
        val ytIdx = content.indexOf("STREAMING WORLD (\${ytStreamHits.size})")
        val jioIdx = content.indexOf("JIOSAAVN (")
        assertTrue("All 3 section headers should exist", localIdx > 0 && ytIdx > 0 && jioIdx > 0)
        assertTrue("LOCAL LIBRARY must appear before JIOSAAVN", localIdx < jioIdx)
        assertTrue("STREAMING WORLD must appear before JIOSAAVN", ytIdx < jioIdx)
        assertTrue("JioSaavn results in unified Search should be capped to 6", content.contains(".take(6)"))
    }

    @Test
    fun openMusicScreenHasNoUnsafeDoubleBangAndBranchesCleanly() {
        val exploreFile = File("src/main/java/com/prathyushin/musicgallery/ui/screens/OpenMusicScreen.kt")
            .takeIf { it.exists() }
            ?: File("app/src/main/java/com/prathyushin/musicgallery/ui/screens/OpenMusicScreen.kt")
        assertTrue("OpenMusicScreen.kt must exist", exploreFile.exists())
        val content = exploreFile.readText()

        assertFalse("OpenMusicScreen must not contain unsafe !! assertions", content.contains("!!"))
        assertTrue(
            "YT_CLIENT branch should be else-if after JIO_SAAVN",
            content.contains("} else if (selectedProvider == OpenCatalogProvider.YT_CLIENT) {")
        )
        assertTrue(
            "Unified interleaved keys should be index-salted",
            content.contains("unified_jio_\${i}_\${jioItem.songId}")
        )
    }
}
