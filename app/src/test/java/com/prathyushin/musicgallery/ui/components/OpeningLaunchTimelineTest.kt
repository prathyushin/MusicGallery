package com.prathyushin.musicgallery.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OpeningLaunchTimelineTest {

    @Test
    fun timelineStartsWithSoundwaveAndEndsWithExitReveal() {
        val start = OpeningLaunchTimeline.evaluate(0f)
        assertEquals(0f, start.waveProgress, 0.001f)
        assertEquals(0f, start.treeProgress, 0.001f)
        assertEquals(0f, start.ringProgress, 0.001f)
        assertEquals(0f, start.scriptProgress, 0.001f)
        assertEquals(0f, start.exitProgress, 0.001f)

        val midTree = OpeningLaunchTimeline.evaluate(0.65f)
        assertTrue(midTree.treeProgress in 0.4f..0.7f)
        assertTrue(midTree.ringProgress in 0.3f..0.6f)
        assertEquals(0f, midTree.scriptProgress, 0.001f)

        val midScript = OpeningLaunchTimeline.evaluate(1.15f)
        assertEquals(1f, midScript.treeProgress, 0.001f)
        assertEquals(1f, midScript.ringProgress, 0.001f)
        assertTrue(midScript.scriptProgress in 0.4f..0.7f)
        assertEquals(0f, midScript.exitProgress, 0.001f)

        val end = OpeningLaunchTimeline.evaluate(OpeningLaunchTimeline.TOTAL_DURATION_MS / 1000f)
        assertEquals(1f, end.scriptProgress, 0.001f)
        assertEquals(1f, end.exitProgress, 0.001f)
    }
}
