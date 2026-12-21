package com.prathyushin.musicgallery.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MetaballMeltMathTest {

    @Test
    fun collapseProgressClampsCleanly() {
        assertEquals(0f, MetaballMeltMath.collapseProgress(-20f, 150f), 1e-4f)
        assertEquals(0f, MetaballMeltMath.collapseProgress(0f, 150f), 1e-4f)
        assertEquals(0.5f, MetaballMeltMath.collapseProgress(75f, 150f), 1e-4f)
        assertEquals(1f, MetaballMeltMath.collapseProgress(220f, 150f), 1e-4f)
        assertEquals(0f, MetaballMeltMath.collapseProgress(50f, 0f), 1e-4f)
    }

    @Test
    fun bridgeSmoothnessPeaksMidMeltAndTapersAtEndpoints() {
        val start = MetaballMeltMath.bridgeSmoothnessPx(0f, 40f)
        val mid = MetaballMeltMath.bridgeSmoothnessPx(0.5f, 40f)
        val end = MetaballMeltMath.bridgeSmoothnessPx(1f, 40f)

        assertTrue("Mid-melt k ($mid) should exceed expanded k ($start)", mid > start * 3f)
        assertTrue("Mid-melt k ($mid) should exceed collapsed k ($end)", mid > end * 3f)
        assertEquals(40f, mid, 0.5f)
    }

    @Test
    fun avatarRadiusShrinksMonotonicallyTowardPill() {
        val r0 = MetaballMeltMath.avatarRadiusPx(0f, 54f, 12f)
        val rMid = MetaballMeltMath.avatarRadiusPx(0.5f, 54f, 12f)
        val r1 = MetaballMeltMath.avatarRadiusPx(1f, 54f, 12f)

        assertEquals(54f, r0, 1e-4f)
        assertEquals(33f, rMid, 1e-4f)
        assertEquals(12f, r1, 1e-4f)
    }

    @Test
    fun snapTargetRespectsThresholdAndFlingVelocity() {
        assertEquals(0f, MetaballMeltMath.snapTarget(0.25f), 1e-4f)
        assertEquals(1f, MetaballMeltMath.snapTarget(0.55f), 1e-4f)
        assertEquals(1f, MetaballMeltMath.snapTarget(0.15f, velocityPxPerSec = 700f), 1e-4f)
        assertEquals(0f, MetaballMeltMath.snapTarget(0.85f, velocityPxPerSec = -700f), 1e-4f)
    }
}
