package com.prathyushin.musicgallery.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateCheckerTest {

    @Test
    fun returnsNullWhenAlreadyOnLatestVersion() {
        val manifest = RemoteVersionManifest(
            latestVersionCode = 60,
            latestVersionName = "6.0.0",
            minSupportedVersionCode = 60,
            forceUpdate = false,
            title = "Music Gallery new version is out",
            message = "Update now",
            releaseNotes = emptyList(),
            downloadUrl = "https://github.com/prathyushin/MusicGallery/releases/latest"
        )
        assertNull(AppUpdateChecker.evaluateUpdate(currentVersionCode = 60, manifest = manifest))
    }

    @Test
    fun returnsOptionalUpdateWhenNewerVersionExistsAboveMinSupported() {
        val manifest = RemoteVersionManifest(
            latestVersionCode = 70,
            latestVersionName = "7.0.0",
            minSupportedVersionCode = 60,
            forceUpdate = false,
            title = "Music Gallery v7.0 is out",
            message = "Please update now.",
            releaseNotes = listOf("New spatial audio"),
            downloadUrl = "https://github.com/prathyushin/MusicGallery/releases/latest"
        )
        val prompt = AppUpdateChecker.evaluateUpdate(currentVersionCode = 60, manifest = manifest)
        assertNotNull(prompt)
        assertFalse(prompt!!.isMandatory)
        assertEquals("7.0.0", prompt.latestVersionName)
    }

    @Test
    fun enforcesMandatoryUpdateWhenBelowMinSupportedVersion() {
        val manifest = RemoteVersionManifest(
            latestVersionCode = 80,
            latestVersionName = "8.0.0",
            minSupportedVersionCode = 70,
            forceUpdate = false,
            title = "Music Gallery v8.0 is out",
            message = "Your version is outdated. Please update now.",
            releaseNotes = listOf("Major core upgrade"),
            downloadUrl = "https://github.com/prathyushin/MusicGallery/releases/latest"
        )
        val prompt = AppUpdateChecker.evaluateUpdate(currentVersionCode = 60, manifest = manifest)
        assertNotNull(prompt)
        assertTrue(prompt!!.isMandatory)
    }
}
