package com.prathyushin.musicgallery

import com.prathyushin.musicgallery.data.JspfPlaylistResolver
import com.prathyushin.musicgallery.data.LyricsParser
import com.prathyushin.musicgallery.data.YouTubeChapterParser
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.radio.HybridEndlessQueueEngine
import com.prathyushin.musicgallery.recommendation.policy.RecommendationPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class StartupAndCrashGuardTest {

    @Test
    fun fixedRegexesWorkCleanlyWithBracketsBracesAndParens() {
        assertEquals(
            "midnight rain",
            Track.normalizeIdentityToken("Midnight Rain [Official Audio] (Remastered)")
        )
        assertEquals(
            "golden hour",
            JspfPlaylistResolver.normalizeForMatch("Golden Hour [Lyrics] (Live)")
        )
        val recKey = RecommendationPolicy.versionAwareIdentityKey(
            title = "Blinding Lights [Official Video] (HD)",
            artist = "The Weeknd"
        )
        assertTrue(recKey.contains("blinding lights"))

        val track = Track(
            id = 42L,
            title = "Starlight [Deluxe] {2026 Remaster} (Live)",
            artist = "Muse",
            album = "Black Holes",
            durationMs = 240_000L
        )
        assertEquals("starlight", HybridEndlessQueueEngine.canonicalCompositionKey(track))

        val chapters = YouTubeChapterParser.parseChapters(
            """
            [00:00] Intro
            (02:15) Main Theme
            Track 3 - [05:30]
            """.trimIndent()
        )
        assertEquals(3, chapters.size)

        val lyrics = LyricsParser.parse("[00:12.50]Hello world\n[01:05.00]Second line")
        assertEquals(2, lyrics.size)
        assertEquals("Hello world", lyrics[0].text)
    }

    @Test
    fun allAppRegexPatternsAreAndroidIcuSafe() {
        val srcDir = listOf(
            File("src/main/java"),
            File("app/src/main/java")
        ).firstOrNull { it.exists() }
            ?: return

        val badPatterns = mutableListOf<String>()
        val rawBracketInsideClass = Regex("""\[\^\]\]""")

        srcDir.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .forEach { file ->
                val text = file.readText()
                if (rawBracketInsideClass.containsMatchIn(text)) {
                    badPatterns += "${file.name}: contains unescaped [^]] Android ICU regex hazard"
                }
            }

        assertTrue("Found Android ICU regex hazards: $badPatterns", badPatterns.isEmpty())
    }

    @Test
    fun splashEmptyDrawableIsNotAnEmptyVector() {
        val drawable = listOf(
            File("src/main/res/drawable/mg_splash_empty.xml"),
            File("app/src/main/res/drawable/mg_splash_empty.xml")
        ).firstOrNull { it.exists() }
            ?: return

        val xml = drawable.readText()
        assertFalse(
            "mg_splash_empty.xml must not be an empty <vector> without <path>",
            xml.contains("<vector") && !xml.contains("<path")
        )
    }
}
