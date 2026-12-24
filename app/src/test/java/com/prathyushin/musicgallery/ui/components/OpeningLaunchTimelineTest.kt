package com.prathyushin.musicgallery.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OpeningLaunchTimelineTest {

    @Test
    fun timelineStartsCleanWhiteThenGrowsTrunkBranchesWordmarkAndFades() {
        // 0.00s: completely clean white canvas
        val start = OpeningLaunchTimeline.evaluate(0f)
        assertEquals(0f, start.trunkProgress, 0.001f)
        assertEquals(0f, start.lowerRightBranch, 0.001f)
        assertEquals(0f, start.midLeftBranch, 0.001f)
        assertEquals(0f, start.musicWordProgress, 0.001f)
        assertEquals(0f, start.galleryWordProgress, 0.001f)
        assertEquals(0f, start.exitProgress, 0.001f)
        assertFalse(start.treeComplete)
        assertFalse(start.wordmarkComplete)

        // 0.45s: trunk is rising and lower branches have started, upper crown hasn't started yet
        val earlyTree = OpeningLaunchTimeline.evaluate(0.45f)
        assertTrue(earlyTree.trunkProgress > earlyTree.lowerRightBranch)
        assertTrue(earlyTree.lowerRightBranch > 0f)
        assertEquals(0f, earlyTree.upperRightBranch, 0.001f)
        assertEquals(0f, earlyTree.topLeftCrown, 0.001f)
        assertEquals(0f, earlyTree.musicWordProgress, 0.001f)

        // 1.25s: tree is complete; "Music" is actively writing while "Gallery" waits for pen-lift
        val midMusic = OpeningLaunchTimeline.evaluate(1.25f)
        assertTrue(midMusic.treeComplete)
        assertTrue(midMusic.musicWordProgress in 0.4f..0.75f)
        assertEquals(0f, midMusic.galleryWordProgress, 0.001f)
        assertEquals(0f, midMusic.exitProgress, 0.001f)

        // 1.65s: "Music" finished, "Gallery" actively writing
        val midGallery = OpeningLaunchTimeline.evaluate(1.65f)
        assertEquals(1f, midGallery.musicWordProgress, 0.001f)
        assertTrue(midGallery.galleryWordProgress in 0.35f..0.65f)
        assertEquals(0f, midGallery.exitProgress, 0.001f)

        // 1.98s: calm hold of complete composition before exit fade
        val hold = OpeningLaunchTimeline.evaluate(1.98f)
        assertTrue(hold.treeComplete)
        assertTrue(hold.wordmarkComplete)
        assertEquals(0f, hold.exitProgress, 0.001f)

        // End of timeline: fully faded out cleanly
        val end = OpeningLaunchTimeline.evaluate(OpeningLaunchTimeline.TOTAL_DURATION_MS / 1000f)
        assertEquals(1f, end.exitProgress, 0.001f)
    }

    @Test
    fun easingCurvesAreStrictlyMonotonicWithZeroBounce() {
        var prevCubic = 0f
        var prevQuart = 0f
        var prevSine = 0f
        for (i in 0..100) {
            val t = i / 100f
            val c = OpeningLaunchTimeline.easeOutCubic(t)
            val q = OpeningLaunchTimeline.easeOutQuart(t)
            val s = OpeningLaunchTimeline.easeInOutSine(t)
            assertTrue("easeOutCubic must stay in [0,1] without bounce", c in prevCubic..1.0001f)
            assertTrue("easeOutQuart must stay in [0,1] without bounce", q in prevQuart..1.0001f)
            assertTrue("easeInOutSine must stay in [0,1] without bounce", s in prevSine..1.0001f)
            prevCubic = c
            prevQuart = q
            prevSine = s
        }
    }

    @Test
    fun coldLaunchGatePlaysOnlyOncePerProcess() {
        OpeningLaunchGate.resetForTesting()
        assertTrue(OpeningLaunchGate.consumeColdLaunch())
        assertFalse(OpeningLaunchGate.consumeColdLaunch())
        assertFalse(OpeningLaunchGate.consumeColdLaunch())
    }
}
