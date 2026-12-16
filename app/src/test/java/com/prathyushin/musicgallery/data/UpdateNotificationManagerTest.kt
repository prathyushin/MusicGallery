package com.prathyushin.musicgallery.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UpdateNotificationManagerTest {

    @Test
    fun shouldNotify_deduplicatesSameAnnouncementAndRetriggersOnMessageChange() {
        val ctx = RuntimeEnvironment.getApplication()
        val initial = UpdatePromptState(
            latestVersionCode = 63,
            latestVersionName = "6.2.0 (Pre-Christmas)",
            isMandatory = false,
            title = "Big Pre-Christmas Update Coming Soon!",
            message = "Launching in pre-Christmas time. Exact date not confirmed yet.",
            releaseNotes = listOf("Pre-Christmas launch"),
            downloadUrl = "https://github.com/prathyushin/MusicGallery/releases"
        )

        assertTrue(UpdateNotificationManager.shouldNotify(ctx, initial))
        UpdateNotificationManager.markNotified(ctx, initial)
        assertFalse(UpdateNotificationManager.shouldNotify(ctx, initial))

        val updated = initial.copy(message = "Music Gallery v6.2.0 is live now!")
        assertNotEquals(
            UpdateNotificationManager.announcementFingerprint(initial),
            UpdateNotificationManager.announcementFingerprint(updated)
        )
        assertTrue(UpdateNotificationManager.shouldNotify(ctx, updated))
    }

    @Test
    fun formatPersonalizedTitle_prependsHeyUserNameWhenPresent() {
        assertEquals(
            "Hey Pratyush — Big Pre-Christmas Update Coming Soon!",
            UpdateNotificationManager.formatPersonalizedTitle("Pratyush", "Big Pre-Christmas Update Coming Soon!")
        )
        assertEquals(
            "Big Pre-Christmas Update Coming Soon!",
            UpdateNotificationManager.formatPersonalizedTitle("   ", "Big Pre-Christmas Update Coming Soon!")
        )
    }
}
