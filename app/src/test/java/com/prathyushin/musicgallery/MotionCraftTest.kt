package com.prathyushin.musicgallery

import android.provider.Settings
import androidx.compose.ui.unit.dp
import com.prathyushin.musicgallery.ui.motion.MotionCraft
import com.prathyushin.musicgallery.ui.motion.SmoothSignalFilter
import com.prathyushin.musicgallery.ui.motion.concentricInnerRadius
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
class MotionCraftTest {

    @Test
    fun motionCraft_enforcesAsymmetricTimingAndConcentricRadii() {
        assertTrue(
            "Exit transitions should be decisively faster than enter transitions",
            MotionCraft.EXIT_DURATION_MS < MotionCraft.ENTER_DURATION_MS
        )
        assertEquals(16.dp, concentricInnerRadius(outerRadius = 24.dp, padding = 8.dp))
        assertEquals(4.dp, concentricInnerRadius(outerRadius = 6.dp, padding = 10.dp))
    }

    @Test
    fun smoothSignalFilter_glidesTowardTargetAndClampsBounds() {
        val filter = SmoothSignalFilter(initialValue = 0f, smoothingFactor = 0.25f)
        val step1 = filter.step(1.0f)
        assertEquals(0.25f, step1, 0.001f)

        var last = step1
        repeat(30) {
            last = filter.step(1.0f)
        }
        assertTrue("Filter should converge smoothly toward target", last > 0.99f)

        // Out-of-bounds target is clamped cleanly
        filter.reset(0.5f)
        val clamped = filter.step(5.0f, min = 0f, max = 1f)
        assertTrue(clamped in 0.5f..1.0f)
    }

    @Test
    fun reducedMotion_readsSystemAnimatorDurationScale() {
        val ctx = RuntimeEnvironment.getApplication()
        Settings.Global.putFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1.0f)
        assertFalse(MotionCraft.isReducedMotionEnabled(ctx))

        Settings.Global.putFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0.0f)
        assertTrue(MotionCraft.isReducedMotionEnabled(ctx))
    }
}
