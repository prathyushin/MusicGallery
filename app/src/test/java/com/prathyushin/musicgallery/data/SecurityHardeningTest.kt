package com.prathyushin.musicgallery.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SecurityHardeningTest {

    @Test
    fun secureCredentialCipher_encryptsAndDecryptsRoundTrip() {
        val secret = "s3cr3t-Navidrome-Pass!@#"
        val encrypted = SecureCredentialCipher.encrypt(secret)
        assertTrue(SecureCredentialCipher.isEncrypted(encrypted))
        assertFalse(encrypted.contains(secret))
        assertEquals(secret, SecureCredentialCipher.decrypt(encrypted))
    }

    @Test
    fun secureCredentialCipher_migratesLegacyPlaintextGracefully() {
        assertEquals("legacyPass", SecureCredentialCipher.decrypt("legacyPass"))
        assertEquals("", SecureCredentialCipher.decrypt(""))
    }

    @Test
    fun inputSanitizer_blocksDangerousSchemesAndMalformedUrls() {
        assertTrue(InputSanitizer.validateServerUrl("javascript:alert(1)").isFailure)
        assertTrue(InputSanitizer.validateServerUrl("file:///etc/passwd").isFailure)
        assertTrue(InputSanitizer.validateServerUrl("content://media/external").isFailure)
        assertTrue(InputSanitizer.validateServerUrl("https://bad host.com").isFailure)
        assertTrue(InputSanitizer.validateServerUrl("").isFailure)

        assertEquals(
            "https://music.example.com",
            InputSanitizer.validateServerUrl("music.example.com///").getOrThrow()
        )
        assertEquals(
            "http://192.168.1.25:4533",
            InputSanitizer.validateServerUrl("http://192.168.1.25:4533/").getOrThrow()
        )
    }

    @Test
    fun inputSanitizer_sanitizesControlCharsAndBoundsLength() {
        val clean = InputSanitizer.sanitizeSearchQuery("  lofi\u0000\n\tbeats  ", maxLength = 20)
        assertEquals("lofi beats", clean)
        assertEquals(10, InputSanitizer.sanitizeSearchQuery("a".repeat(50), maxLength = 10).length)
    }

    @Test
    fun networkRateLimiter_enforcesMinimumInterval() {
        NetworkRateLimiter.reset()
        assertTrue(NetworkRateLimiter.allowRequest("radio", minIntervalMs = 500L, nowMs = 1_000L))
        assertFalse(NetworkRateLimiter.allowRequest("radio", minIntervalMs = 500L, nowMs = 1_200L))
        assertTrue(NetworkRateLimiter.allowRequest("radio", minIntervalMs = 500L, nowMs = 1_500L))
    }
}
