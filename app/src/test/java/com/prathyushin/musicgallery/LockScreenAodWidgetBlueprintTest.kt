package com.prathyushin.musicgallery

import com.prathyushin.musicgallery.aod.AodPlayerActivity
import com.prathyushin.musicgallery.aod.MusicStandByDreamService
import com.prathyushin.musicgallery.playback.SleepTimerLiveUpdate
import com.prathyushin.musicgallery.widget.WidgetBitmapBudget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

class LockScreenAodWidgetBlueprintTest {

    @Test
    fun widgetBitmapBudget_enforcesAndroid17MemoryFormulaAndRgb565Cap() {
        // 1080x2400 screen -> 6 * 1080 * 2400 = 15,552,000 bytes
        assertEquals(15_552_000L, WidgetBitmapBudget.calculateWidgetMemoryCapBytes(1080, 2400))

        // Per-image cap stays bounded well under Binder IPC ceiling (~1.1 MiB)
        val perImg = WidgetBitmapBudget.perImageCapBytes(15_552_000L, 2)
        assertTrue("Per-image cap must stay <= 550 KiB when 2 images present", perImg <= 550_000L)

        // Huge requested canvas shrinks cleanly inside RGB_565 memory cap
        val (w, h) = WidgetBitmapBudget.computeSafeDimensions(
            desiredWidthPx = 2000,
            desiredHeightPx = 2000,
            scaleFactor = 0.75f,
            bytesPerPixel = WidgetBitmapBudget.BYTES_PER_PIXEL_RGB565,
            maxBytesForImage = 900_000L
        )
        val totalBytes = w.toLong() * h.toLong() * WidgetBitmapBudget.BYTES_PER_PIXEL_RGB565
        assertTrue("Rendered RGB_565 canvas ($totalBytes B) must not exceed 900 KB cap", totalBytes <= 905_000L)
    }

    @Test
    fun sleepTimerLiveUpdate_shortCriticalTextFits96dpChipAndProgressScales() {
        val samples = listOf(5_000L, 45_000L, 60_000L, 12 * 60_000L, 90 * 60_000L)
        samples.forEach { ms ->
            val chip = SleepTimerLiveUpdate.formatShortCriticalText(ms)
            assertTrue("Chip '$chip' must be < 7 chars for 96dp Live Update pill", chip.length < 7)
        }
        assertEquals("12m", SleepTimerLiveUpdate.formatShortCriticalText(12 * 60_000L))
        assertEquals("15s", SleepTimerLiveUpdate.formatShortCriticalText(15_000L))

        val (cur, max) = SleepTimerLiveUpdate.computeProgressUnits(600_000L, 150_000L)
        assertEquals(1000, max)
        assertEquals(750, cur)
    }

    @Test
    fun aodAndStandByPixelShift_staysWithinSafeBurnInMargins() {
        for (tick in 0..24) {
            val (ax, ay) = AodPlayerActivity.pixelShiftForMinute(tick)
            assertTrue("AOD X shift $ax must stay within +/-16dp", abs(ax) <= 16)
            assertTrue("AOD Y shift $ay must stay within +/-36dp", abs(ay) <= 36)

            val (sx, sy) = MusicStandByDreamService.driftOffsetForStep(tick)
            assertTrue("StandBy X drift $sx must stay within +/-12dp", abs(sx) <= 12)
            assertTrue("StandBy Y drift $sy must stay within +/-12dp", abs(sy) <= 12)
        }
    }

    @Test
    fun manifestDeclaresAllFourBlueprintSurfacesAndAvoidsUseFullScreenIntent() {
        val manifestFile = listOf(
            File("app/src/main/AndroidManifest.xml"),
            File("src/main/AndroidManifest.xml")
        ).firstOrNull { it.exists() }
        assertTrue("AndroidManifest.xml must exist", manifestFile != null)
        val xml = manifestFile!!.readText()

        // Tier 3 Play-policy compliance: NEVER declare USE_FULL_SCREEN_INTENT
        assertFalse("Must never declare USE_FULL_SCREEN_INTENT", xml.contains("USE_FULL_SCREEN_INTENT"))

        // Phase 1: MediaButtonReceiver for cold-kill playback resumption
        assertTrue(xml.contains("androidx.media3.session.MediaButtonReceiver"))

        // Phase 2: All 7 widget providers + shared WidgetConfigActivity
        assertTrue(xml.contains(".widget.WidgetConfigActivity"))
        assertTrue(xml.contains(".widget.MusicWidgetCompactProvider"))
        assertTrue(xml.contains(".widget.MusicWidgetCardProvider"))
        assertTrue(xml.contains(".widget.MusicWidgetMinimalProvider"))
        assertTrue(xml.contains(".widget.MusicWidgetCassetteProvider"))
        assertTrue(xml.contains(".widget.MusicWidgetLyricsProvider"))
        assertTrue(xml.contains(".widget.MusicWidgetAmbientProvider"))
        assertTrue(xml.contains(".widget.MusicWidgetStudioProvider"))

        // Phase 4: StandBy DreamService, AodPlayerActivity, and POST_PROMOTED_NOTIFICATIONS
        assertTrue(xml.contains("android.permission.POST_PROMOTED_NOTIFICATIONS"))
        assertTrue(xml.contains(".aod.MusicStandByDreamService"))
        assertTrue(xml.contains("android.permission.BIND_DREAM_SERVICE"))
        assertTrue(xml.contains(".aod.AodPlayerActivity"))
    }
}
