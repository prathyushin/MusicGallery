package com.prathyushin.musicgallery

import com.prathyushin.musicgallery.ui.lockscreen.LockScreenPlayerActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LockScreenPlayerTest {

    @Test
    fun formatLockScreenTime_formatsMinutesAndSecondsCleanly() {
        assertEquals("0:00", LockScreenPlayerActivity.formatLockScreenTime(0L))
        assertEquals("0:05", LockScreenPlayerActivity.formatLockScreenTime(5_000L))
        assertEquals("3:42", LockScreenPlayerActivity.formatLockScreenTime(222_000L))
        assertEquals("0:00", LockScreenPlayerActivity.formatLockScreenTime(-1000L))
    }

    @Test
    fun manifestDeclaresLockScreenPlayerActivitySecurely() {
        val manifestFile = listOf(
            File("app/src/main/AndroidManifest.xml"),
            File("src/main/AndroidManifest.xml")
        ).firstOrNull { it.exists() }
        assertTrue("AndroidManifest.xml must exist", manifestFile != null)
        val xml = manifestFile!!.readText()
        assertTrue(xml.contains("android:name=\".ui.lockscreen.LockScreenPlayerActivity\""))
        assertTrue(xml.contains("android:showWhenLocked=\"true\""))
        assertTrue(xml.contains("android:excludeFromRecents=\"true\""))
    }
}
