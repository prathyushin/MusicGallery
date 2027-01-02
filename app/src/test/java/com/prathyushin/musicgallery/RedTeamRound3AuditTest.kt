package com.prathyushin.musicgallery

import com.prathyushin.musicgallery.data.OfflineDownloadManager
import com.prathyushin.musicgallery.data.plugins.SandboxedJsPluginRuntime
import com.prathyushin.musicgallery.playback.LanTrackHttpServer
import com.prathyushin.musicgallery.webshield.JioSaavnDomBridge
import com.prathyushin.musicgallery.webshield.JioSaavnTrack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.net.InetAddress
import kotlin.io.path.createTempDirectory

/**
 * Defensive Red-Team Audit Round 3 regression suite.
 * Verifies root-cause fixes for:
 * 1. Unbounded artwork memory read (OOM DoS) & path traversal in OfflineDownloadManager.
 * 2. Open WebView origin load via unvalidated permaUrl in JioSaavnBridgeEngine.
 * 3. Missing LAN-peer check, HTTP method allowlist, and security headers in LanTrackHttpServer.
 * 4. Plugin HTTP bridge redirect-SSRF & dangerous header forwarding in SandboxedJsPluginRuntime.
 */
class RedTeamRound3AuditTest {

    @Test
    fun offlineArtwork_rejectsOversizedStreamWithoutUnboundedBuffering() {
        var bytesDelivered = 0
        val oversizedStream = object : InputStream() {
            override fun read(): Int = if (bytesDelivered++ < 5 * 1024 * 1024) 0x41 else -1
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                val remaining = (5 * 1024 * 1024) - bytesDelivered
                if (remaining <= 0) return -1
                val toCopy = minOf(len, remaining)
                b.fill(0x41, off, off + toCopy)
                bytesDelivered += toCopy
                return toCopy
            }
        }
        val result = OfflineDownloadManager.readBoundedArtworkBytes(
            oversizedStream,
            minBytes = 256,
            maxBytes = 4 * 1024 * 1024
        )
        assertNull("Oversized artwork stream must be rejected", result)
        assertTrue(
            "Reader must abort promptly once 4 MB ceiling is crossed (read=$bytesDelivered)",
            bytesDelivered <= (4 * 1024 * 1024) + 16_384
        )
    }

    @Test
    fun offlineArtwork_acceptsValidSizeAndRejectsTinyPayload() {
        val tiny = ByteArrayInputStream(ByteArray(100) { 1 })
        assertNull(OfflineDownloadManager.readBoundedArtworkBytes(tiny))

        val valid = ByteArrayInputStream(ByteArray(2048) { 7 })
        val out = OfflineDownloadManager.readBoundedArtworkBytes(valid)
        assertNotNull(out)
        assertEquals(2048, out!!.size)
    }

    @Test
    fun offlineArtwork_preventsPathTraversalInTaskId() {
        val tempRoot = createTempDirectory(prefix = "mg_art_test_").toFile()
        try {
            val artDir = File(tempRoot, "downloaded_art").apply { mkdirs() }
            val attacks = listOf(
                "../../etc/passwd",
                "../shared_prefs/secrets",
                "foo/bar\\baz..qux",
                "normal_task_123"
            )
            for (attack in attacks) {
                val resolved = OfflineDownloadManager.resolveSafeArtworkFile(artDir, attack)
                assertNotNull("Sanitized filename should resolve inside artDir for $attack", resolved)
                assertTrue(
                    "Resolved path must remain strictly inside artDir: ${resolved!!.canonicalPath}",
                    resolved.canonicalPath.startsWith(artDir.canonicalPath + File.separator)
                )
            }
            assertNull(OfflineDownloadManager.resolveSafeArtworkFile(artDir, "../../../"))
            assertNull(OfflineDownloadManager.resolveSafeArtworkFile(artDir, "   "))
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun jioSaavnBridge_enforcesStrictOriginAllowlistOnPermaUrl() {
        assertTrue(JioSaavnDomBridge.isAllowedJioSaavnUrl("https://www.jiosaavn.com/song/test/abc123"))
        assertTrue(JioSaavnDomBridge.isAllowedJioSaavnUrl("https://jiosaavn.com/song/test/abc123"))
        assertTrue(JioSaavnDomBridge.isAllowedJioSaavnUrl("https://www.saavn.com/s/song/english/test/abc123"))

        val maliciousUrls = listOf(
            "https://evil.com/song/abc",
            "https://jiosaavn.com.evil.com/song/abc",
            "https://eviljiosaavn.com/song/abc",
            "https://www.jiosaavn.com@evil.com/song/abc",
            "http://www.jiosaavn.com/song/abc",
            "javascript:alert(1)",
            "file:///etc/passwd",
            ""
        )
        for (bad in maliciousUrls) {
            assertFalse("Must reject $bad", JioSaavnDomBridge.isAllowedJioSaavnUrl(bad))
        }

        // Crafted JioSaavnTrack must ignore malicious permaUrl and fall back safely
        val crafted = JioSaavnTrack(
            songId = "abc123",
            title = "Test",
            artist = "Artist",
            permaUrl = "https://jiosaavn.com.evil.com/phish"
        )
        assertEquals("https://www.jiosaavn.com/song/-/abc123", crafted.watchUrl())

        // Attempting to poison the permaUrlCache with an off-origin URL must be rejected
        JioSaavnDomBridge.rememberPermaUrl("poison_id_1", "https://evil.com/steal")
        val fallbackTrack = JioSaavnTrack(songId = "poison_id_1", title = "T", artist = "A")
        assertEquals("https://www.jiosaavn.com/song/-/poison_id_1", JioSaavnDomBridge.buildSongUrl(fallbackTrack))

        // Valid JioSaavn permaUrl is cached and returned
        JioSaavnDomBridge.rememberPermaUrl("valid_id_1", "https://www.jiosaavn.com/song/ok/valid_id_1")
        val validTrack = JioSaavnTrack(songId = "valid_id_1", title = "T", artist = "A")
        assertEquals("https://www.jiosaavn.com/song/ok/valid_id_1", JioSaavnDomBridge.buildSongUrl(validTrack))
    }

    @Test
    fun lanTrackHttpServer_restrictsRemotePeersAndHttpMethods() {
        assertTrue(LanTrackHttpServer.isAllowedLanClient(InetAddress.getByName("127.0.0.1")))
        assertTrue(LanTrackHttpServer.isAllowedLanClient(InetAddress.getByName("192.168.1.42")))
        assertTrue(LanTrackHttpServer.isAllowedLanClient(InetAddress.getByName("10.0.0.8")))
        assertTrue(LanTrackHttpServer.isAllowedLanClient(InetAddress.getByName("169.254.10.20")))

        assertFalse(LanTrackHttpServer.isAllowedLanClient(InetAddress.getByName("8.8.8.8")))
        assertFalse(LanTrackHttpServer.isAllowedLanClient(InetAddress.getByName("1.1.1.1")))
        assertFalse(LanTrackHttpServer.isAllowedLanClient(InetAddress.getByName("93.184.216.34")))
        assertFalse(LanTrackHttpServer.isAllowedLanClient(null))

        assertTrue(LanTrackHttpServer.isAllowedHttpMethod("GET"))
        assertTrue(LanTrackHttpServer.isAllowedHttpMethod("HEAD"))
        assertFalse(LanTrackHttpServer.isAllowedHttpMethod("POST"))
        assertFalse(LanTrackHttpServer.isAllowedHttpMethod("PUT"))
        assertFalse(LanTrackHttpServer.isAllowedHttpMethod("DELETE"))
        assertFalse(LanTrackHttpServer.isAllowedHttpMethod("OPTIONS"))
        assertFalse(LanTrackHttpServer.isAllowedHttpMethod("TRACE"))
    }

    @Test
    fun sandboxedPluginRuntime_stripsDangerousHeadersAndBlocksSsrfUrls() {
        val rawHeaders = mapOf(
            "Host" to "internal.local",
            "Cookie" to "session=stolen",
            "Authorization" to "Bearer secret",
            "Proxy-Authorization" to "Basic abc",
            "X-Forwarded-For" to "127.0.0.1",
            "X-Injected\r\nEvil" to "1",
            "X-CRLF-Val" to "ok\r\nInjected: yes",
            "Accept-Language" to "en-US",
            "X-Plugin-Client" to "1.0"
        )
        val clean = SandboxedJsPluginRuntime.sanitizePluginHeaders(rawHeaders)
        assertEquals(mapOf("Accept-Language" to "en-US", "X-Plugin-Client" to "1.0"), clean)

        val ssrfUrls = listOf(
            "https://127.0.0.1/admin",
            "https://169.254.169.254/latest/meta-data/",
            "http://api.allowed.example/v1/search",
            "https://evil.example/v1/search"
        )
        for (badUrl in ssrfUrls) {
            val failed = runCatching {
                SandboxedJsPluginRuntime.executeAllowlistedHttpsGet(
                    url = badUrl,
                    allowedDomains = listOf("api.allowed.example"),
                    headers = emptyMap()
                )
            }.isFailure
            assertTrue("Expected blocked plugin fetch for $badUrl", failed)
        }
    }
}
