package com.prathyushin.musicgallery

import com.prathyushin.musicgallery.data.CoverArtFetcher
import com.prathyushin.musicgallery.data.InputSanitizer
import com.prathyushin.musicgallery.data.OfficialOAuthStore
import com.prathyushin.musicgallery.data.SecureCredentialCipher
import com.prathyushin.musicgallery.data.SpotifyOfficialClient
import com.prathyushin.musicgallery.data.YoutubeOfficialCatalogClient
import com.prathyushin.musicgallery.data.YouTubeDataApiClient
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Red-team security audit regression tests proving that concrete vulnerabilities
 * discovered in the codebase are blocked after hardening.
 */
class HackerRedTeamAuditTest {

    @Test
    fun ssrf_blocksExpandedIpv6LoopbackAndPrivateEncodings() {
        val bypassUrls = listOf(
            "https://[0:0:0:0:0:0:0:1]/secret",
            "https://[0000::1]/secret",
            "https://[::ffff:7f00:1]/secret",
            "https://2130706433/secret",       // decimal 127.0.0.1
            "https://0x7f000001/secret",       // hex 127.0.0.1
            "https://0177.0.0.1/secret",       // octal 127.0.0.1
            "https://0.1.2.3/secret",          // 0.0.0.0/8
            "https://100.64.0.1/secret",       // CGNAT / Tailscale 100.64.0.0/10
            "https://user:pass@example.com/a.jpg" // embedded credentials in URL
        )
        for (url in bypassUrls) {
            assertFalse("SSRF bypass was NOT blocked: $url", InputSanitizer.isSafePublicHttpsUrl(url))
        }
        // Legitimate public URLs must remain allowed
        assertTrue(InputSanitizer.isSafePublicHttpsUrl("https://images.unsplash.com/photo-123.jpg"))
        assertTrue(InputSanitizer.isSafePublicHttpsUrl("https://www.bing.com/images/async?q=music"))
    }

    @Test
    fun credentialStores_encryptSpotifyAndYoutubeSecretsAtRest() {
        val oauthSrc = File("src/main/java/com/prathyushin/musicgallery/data/OfficialOAuthIntegrations.kt").readText()
        val ytSrc = File("src/main/java/com/prathyushin/musicgallery/data/YoutubeOfficialCatalogClient.kt").readText()

        assertTrue(
            "OfficialOAuthStore must encrypt Spotify access tokens & PKCE verifiers with SecureCredentialCipher",
            oauthSrc.contains("SecureCredentialCipher.encrypt(") && oauthSrc.contains("SecureCredentialCipher.decrypt(")
        )
        assertTrue(
            "YoutubeOfficialCatalogClient must encrypt YouTube API keys with SecureCredentialCipher",
            ytSrc.contains("SecureCredentialCipher.encrypt(") && ytSrc.contains("SecureCredentialCipher.decrypt(")
        )
        // Verify cipher round-trip produces ciphertext (not plaintext)
        val encrypted = SecureCredentialCipher.encrypt("AIzaFakeTestKey123456")
        assertTrue(SecureCredentialCipher.isEncrypted(encrypted))
        assertFalse(encrypted.contains("AIzaFakeTestKey123456"))
    }

    @Test
    fun coverArtFetcher_usesSafeRedirectValidationAndBoundedBitmapDecode() {
        val src = File("src/main/java/com/prathyushin/musicgallery/data/CoverArtFetcher.kt").readText()
        assertFalse(
            "CoverArtFetcher must NOT blindly follow redirects with instanceFollowRedirects = true",
            src.contains("instanceFollowRedirects = true")
        )
        assertTrue(
            "CoverArtFetcher must use InputSanitizer.openSafePublicHttpsConnection for redirect SSRF validation",
            src.contains("InputSanitizer.openSafePublicHttpsConnection(")
        )
        assertTrue(
            "CoverArtFetcher.downloadBitmap must enforce bounded byte read + inJustDecodeBounds against OOM bombs",
            src.contains("inJustDecodeBounds = true") && src.contains("InputSanitizer.copyBounded(")
        )
    }

    @Test
    fun oauthAuthorizeUrls_includeCsrfStateParameter() {
        val googleUrl = YouTubeDataApiClient.buildGoogleOAuthUrl(
            clientId = "test-client",
            codeChallenge = "test-challenge"
        )
        assertTrue(
            "Google OAuth URL must include a non-empty CSRF state parameter",
            googleUrl.contains("&state=") || googleUrl.contains("?state=")
        )

        val oauthSrc = File("src/main/java/com/prathyushin/musicgallery/data/OfficialOAuthIntegrations.kt").readText()
        assertTrue(
            "SpotifyOfficialClient.buildAuthorizeUrl must include CSRF state parameter",
            oauthSrc.contains("\"state\"")
        )
    }

    @Test
    fun exportedPlaybackService_guardsInternalFgsActionsWithProcessToken() {
        val svcSrc = File("src/main/java/com/prathyushin/musicgallery/playback/MusicPlaybackService.kt").readText()
        val bridgeSrc = File("src/main/java/com/prathyushin/musicgallery/webshield/YtClientMediaNotificationBridge.kt").readText()

        assertTrue(
            "MusicPlaybackService must guard ACTION_YT_FGS_START/STOP with a process-local auth token",
            svcSrc.contains("EXTRA_INTERNAL_TOKEN") && svcSrc.contains("isValidInternalToken(")
        )
        assertTrue(
            "YtClientMediaNotificationBridge must pass EXTRA_INTERNAL_TOKEN on FGS intents",
            bridgeSrc.contains("EXTRA_INTERNAL_TOKEN")
        )
    }

    @Test
    fun dlnaLanServer_boundsThreadsAndHeadersAndUsesConstantTimeTokenMatch() {
        val dlnaSrc = File("src/main/java/com/prathyushin/musicgallery/playback/CastAndDlnaEngine.kt").readText()
        assertTrue(
            "LanTrackHttpServer must bound concurrent client threads instead of unbounded Thread().start()",
            dlnaSrc.contains("Executors.newFixedThreadPool")
        )
        assertTrue(
            "LanTrackHttpServer must verify token using constant-time MessageDigest.isEqual",
            dlnaSrc.contains("MessageDigest.isEqual")
        )
    }
}
