package com.prathyushin.musicgallery.data

import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.ui.components.SonicRadarPlanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class SecurityAuditHardeningTest {

    @Test
    fun updateDownloadUrlAllowlistAcceptsOfficialRepoAndBlocksArbitraryHosts() {
        assertTrue(
            InputSanitizer.isAllowedUpdateDownloadUrl(
                "https://github.com/prathyushin/MusicGallery/releases/latest"
            )
        )
        assertTrue(
            InputSanitizer.isAllowedUpdateDownloadUrl(
                "https://objects.githubusercontent.com/github-production-release-asset/123"
            )
        )
        assertFalse(InputSanitizer.isAllowedUpdateDownloadUrl("http://github.com/prathyushin/MusicGallery/releases"))
        assertFalse(InputSanitizer.isAllowedUpdateDownloadUrl("https://evil.example.com/MusicGallery.apk"))
        assertFalse(InputSanitizer.isAllowedUpdateDownloadUrl("https://github.com/otheruser/otherrepo/releases"))
        assertFalse(InputSanitizer.isAllowedUpdateDownloadUrl("javascript:alert(1)"))
    }

    @Test
    fun copyBoundedCopiesWithinCapAndThrowsWhenExceeded() {
        val payload = ByteArray(1024) { 7 }
        val out = ByteArrayOutputStream()
        val copied = InputSanitizer.copyBounded(ByteArrayInputStream(payload), out, maxBytes = 2048L)
        assertEquals(1024L, copied)
        assertEquals(1024, out.size())

        var threw = false
        try {
            InputSanitizer.copyBounded(ByteArrayInputStream(payload), ByteArrayOutputStream(), maxBytes = 512L)
        } catch (_: IllegalArgumentException) {
            threw = true
        }
        assertTrue("copyBounded should reject streams exceeding maxBytes", threw)
    }

    @Test
    fun openSafePublicHttpsConnectionRejectsPrivateAndLoopbackUrlsImmediately() {
        listOf(
            "http://127.0.0.1:8080/feed.xml",
            "https://localhost/secret",
            "https://192.168.1.1/admin",
            "https://10.0.0.1/internal",
            "file:///etc/passwd"
        ).forEach { badUrl ->
            var blocked = false
            try {
                InputSanitizer.openSafePublicHttpsConnection(badUrl)
            } catch (_: IllegalArgumentException) {
                blocked = true
            }
            assertTrue("Expected SSRF guard to block $badUrl", blocked)
        }
    }

    @Test
    fun sonicRadarPlannerSelectsDistinctOrbitingTracksPrioritizingFavorites() {
        val tracks = listOf(
            Track(id = 1L, title = "Dawn", artist = "Artist A", album = "Alb", durationMs = 200_000L),
            Track(id = 2L, title = "Dusk", artist = "Artist B", album = "Alb", durationMs = 210_000L),
            Track(id = 3L, title = "Echo", artist = "Artist C", album = "Alb", durationMs = 190_000L),
            Track(id = 4L, title = "Pulse", artist = "Artist D", album = "Alb", durationMs = 220_000L),
            Track(id = 5L, title = "Drift", artist = "Artist E", album = "Alb", durationMs = 180_000L)
        )
        val nodes = SonicRadarPlanner.pickOrbitingNodes(
            tracks = tracks,
            favorites = setOf(4L),
            recentIds = setOf(2L)
        )
        assertEquals(4, nodes.size)
        assertEquals(4L, nodes.first().track.id)
        assertEquals("98% match", nodes.first().matchLabel)
    }
}
