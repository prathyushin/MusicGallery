package com.prathyushin.musicgallery.podcast

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class YtPodcastLocalStoreTest {

    @Test
    fun parseLeadingIntroSegment_extractsOpeningIntroAndSponsorSegments() {
        val sampleJson = """
            [
              {"category":"intro","segment":[0.0,42.5]},
              {"category":"sponsor","segment":[1200.0,1265.0]}
            ]
        """.trimIndent()

        val seg = YtPodcastIntroSkipEngine.parseLeadingIntroSegment(sampleJson)
        assertNotNull(seg)
        assertEquals("intro", seg!!.category)
        assertEquals(42.5, seg.endSec, 0.01)
    }

    @Test
    fun parseLeadingIntroSegment_ignoresMidRollOnlySegments() {
        val midRollOnly = """
            [
              {"category":"sponsor","segment":[610.0,680.0]}
            ]
        """.trimIndent()
        assertNull(YtPodcastIntroSkipEngine.parseLeadingIntroSegment(midRollOnly))
    }

    @Test
    fun clampSkipSeconds_neverSkipsPastEndOfShortAudio() {
        assertEquals(45, YtPodcastIntroSkipEngine.clampSkipSeconds(45, durationSec = 1800))
        assertEquals(0, YtPodcastIntroSkipEngine.clampSkipSeconds(45, durationSec = 50))
        assertEquals(240, YtPodcastIntroSkipEngine.clampSkipSeconds(400, durationSec = 3600))
    }

    @Test
    fun rankSearchResults_prioritizesExactPersonOrAuthorMatch() {
        val shows = listOf(
            PodcastDirectoryItem("1", "Random Tech Talk", "Other Host", null, "https://a.com/rss", "Tech"),
            PodcastDirectoryItem("2", "The Deep Dive", "Karthik Surya", null, "https://b.com/rss", "Comedy"),
            PodcastDirectoryItem("3", "Morning Stories", "Someone Else", null, "https://c.com/rss", "Stories")
        )
        val ranked = PodcastDirectoryService.rankSearchResults("Karthik Surya", shows)
        assertEquals("2", ranked.first().id)
    }
}
