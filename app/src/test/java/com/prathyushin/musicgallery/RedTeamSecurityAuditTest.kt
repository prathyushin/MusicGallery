package com.prathyushin.musicgallery

import com.prathyushin.musicgallery.data.InputSanitizer
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class RedTeamSecurityAuditTest {

    @Test
    fun boundedImportReader_blocksOversizedPayload() {
        val ok = ByteArrayInputStream("{\"tracks\":[]}".toByteArray())
        assertTrue(InputSanitizer.readBoundedUtf8(ok, maxBytes = 1024).contains("tracks"))

        val attackPayload = ByteArrayInputStream(ByteArray(2048) { 'A'.code.toByte() })
        val result = runCatching { InputSanitizer.readBoundedUtf8(attackPayload, maxBytes = 1024) }
        assertTrue("Oversized import must be rejected", result.isFailure)
    }

    @Test
    fun logRedactor_stripsTokensPasswordsEmailsAndDevicePaths() {
        val raw = "HTTP failed Authorization: Bearer supersecret123 " +
            "url=https://api.example.com?token=abc999&password=myPass123 " +
            "user=prathyush@example.com file=/storage/emulated/0/Music/private.flac " +
            "pat=github_pat_FAKE_TOKEN_123456"
        val cleaned = InputSanitizer.redactSensitiveForLogs(raw)
        assertFalse(cleaned.contains("supersecret123"))
        assertFalse(cleaned.contains("abc999"))
        assertFalse(cleaned.contains("myPass123"))
        assertFalse(cleaned.contains("prathyush@example.com"))
        assertFalse(cleaned.contains("private.flac"))
        assertFalse(cleaned.contains("github_pat_FAKE_TOKEN_123456"))
        assertTrue(cleaned.contains("[REDACTED]"))
        assertTrue(cleaned.contains("[REDACTED_EMAIL]"))
    }

    @Test
    fun webEmbedAllowlist_blocksXssFileAndPhishingRedirects() {
        assertTrue(InputSanitizer.isAllowedWebEmbedUrl("https://www.youtube-nocookie.com/embed/dQw4w9WgXcQ"))
        assertFalse(InputSanitizer.isAllowedWebEmbedUrl("javascript:alert(1)"))
        assertFalse(InputSanitizer.isAllowedWebEmbedUrl("file:///etc/passwd"))
        assertFalse(InputSanitizer.isAllowedWebEmbedUrl("http://www.youtube.com/watch?v=123"))
        assertFalse(InputSanitizer.isAllowedWebEmbedUrl("https://evil-phishing.example.com/youtube.com"))
    }

    @Test
    fun ssrfGuard_blocksPrivateAndLoopbackTargets() {
        assertFalse(InputSanitizer.isSafePublicHttpsUrl("https://127.0.0.1/admin"))
        assertFalse(InputSanitizer.isSafePublicHttpsUrl("https://169.254.169.254/latest/meta-data/"))
        assertFalse(InputSanitizer.isSafePublicHttpsUrl("https://192.168.1.1/config"))
        assertFalse(InputSanitizer.isSafePublicHttpsUrl("https://10.0.0.5/secret"))
        assertFalse(InputSanitizer.isSafePublicHttpsUrl("http://api.openverse.org/v1/audio/"))
        assertTrue(InputSanitizer.isSafePublicHttpsUrl("https://api.openverse.org/v1/audio/"))
        // IPv6 loopback, link-local, unique-local, IPv4-mapped, and trailing-dot localhost
        assertFalse(InputSanitizer.isSafePublicHttpsUrl("https://[::1]/admin"))
        assertFalse(InputSanitizer.isSafePublicHttpsUrl("https://[fe80::1]/meta"))
        assertFalse(InputSanitizer.isSafePublicHttpsUrl("https://[fd00::1]/internal"))
        assertFalse(InputSanitizer.isSafePublicHttpsUrl("https://[::ffff:127.0.0.1]/"))
        assertFalse(InputSanitizer.isSafePublicHttpsUrl("https://localhost./"))
    }

    @Test
    fun credentialCipher_roundTripsEncryptedWithoutPlaintextLeak() {
        val secret = "super-secret-navidrome-token-99"
        val encrypted = com.prathyushin.musicgallery.data.SecureCredentialCipher.encrypt(secret)
        assertTrue(com.prathyushin.musicgallery.data.SecureCredentialCipher.isEncrypted(encrypted))
        assertFalse(encrypted.contains(secret))
        org.junit.Assert.assertEquals(secret, com.prathyushin.musicgallery.data.SecureCredentialCipher.decrypt(encrypted))
    }

    @Test
    fun appFunctionsDeepLink_sanitizesAuracastRoomName() {
        val cmd = com.prathyushin.musicgallery.platform.AppFunctionsBridge.parseDeepLink(
            "musicgallery://action/auracast?name=Party%0A%0D" + "A".repeat(120)
        ) as com.prathyushin.musicgallery.platform.AppFunctionCommand.StartAuracast
        assertTrue(cmd.roomName.length <= 48)
        assertFalse(cmd.roomName.contains("\n"))
        assertFalse(cmd.roomName.contains("\r"))
    }
}
