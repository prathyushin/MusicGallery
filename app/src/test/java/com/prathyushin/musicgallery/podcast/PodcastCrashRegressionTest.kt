package com.prathyushin.musicgallery.podcast

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PodcastCrashRegressionTest {

    @Test
    fun `fetchLeadingIntroSegment caches null result without ConcurrentHashMap NPE`() = runBlocking {
        // Previously crashed with java.lang.NullPointerException at YtPodcastLocalStore.kt:292
        // whenever SponsorBlock returned 404 or offline/null for a YouTube podcast episode.
        val first = YtPodcastIntroSkipEngine.fetchLeadingIntroSegment("nonexistent_podcast_vid_99999")
        assertNull(first)
        // Second call must hit the null-safe cache cleanly as well
        val second = YtPodcastIntroSkipEngine.fetchLeadingIntroSegment("nonexistent_podcast_vid_99999")
        assertNull(second)
    }

    @Test
    fun `resolveIntroSkipSeconds returns 0 safely when no intro segment exists`() = runBlocking {
        val skipSec = YtPodcastIntroSkipEngine.resolveIntroSkipSeconds(
            videoId = "nonexistent_podcast_vid_88888",
            mode = IntroSkipMode.SMART_AUTO,
            durationSec = 3600
        )
        assertEquals(0, skipSec)
    }

    @Test
    fun `parseLeadingIntroSegment handles valid and empty payloads cleanly`() {
        assertNull(YtPodcastIntroSkipEngine.parseLeadingIntroSegment(""))
        assertNull(YtPodcastIntroSkipEngine.parseLeadingIntroSegment("[]"))
        val parsed = YtPodcastIntroSkipEngine.parseLeadingIntroSegment(
            """[{"category":"intro","segment":[0.0,42.5]}]"""
        )
        assertEquals(42.5, parsed?.endSec ?: 0.0, 0.01)
    }
}
