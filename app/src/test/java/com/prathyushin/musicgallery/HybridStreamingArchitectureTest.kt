package com.prathyushin.musicgallery

import android.net.Uri
import com.prathyushin.musicgallery.data.MusicGalleryDatabase
import com.prathyushin.musicgallery.data.SelfHostedMusicClient
import com.prathyushin.musicgallery.data.plugins.PluginManifest
import com.prathyushin.musicgallery.data.plugins.PluginSignatureVerifier
import com.prathyushin.musicgallery.data.sources.ResolvedStream
import com.prathyushin.musicgallery.data.sources.SoundCloudHlsClient
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.model.TrackSource
import com.prathyushin.musicgallery.playback.MgStreamUriResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.security.KeyPairGenerator
import java.security.Signature
import java.util.Base64

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HybridStreamingArchitectureTest {

    @Test
    fun trackSourceAndNormalizedMatchKeyLinkLocalAndStreamedCopies() {
        val streamed = Track(
            id = -6_000_000_123L,
            title = "Midnight City (Remastered)",
            artist = "M83",
            album = "Hurry Up, We're Dreaming",
            durationMs = 243_200L,
            contentUri = "mg-stream://opensubsonic/song-42?q=high",
            source = TrackSource.SelfHosted("https://music.local", "OPENSUBSONIC", "song-42"),
            stableTrackKey = "selfhosted:opensubsonic:song-42"
        )
        val localCopy = Track(
            id = 9182L,
            title = "Midnight City",
            artist = "M83",
            album = "Hurry Up, We're Dreaming",
            durationMs = 244_900L,
            contentUri = "content://media/external/audio/media/9182",
            filePath = "/storage/emulated/0/Music/midnight_city.flac"
        )

        assertTrue(streamed.isRemoteStream)
        assertFalse(localCopy.isRemoteStream)
        assertEquals("selfhosted:opensubsonic:song-42", streamed.resolvedStableKey())
        assertEquals(streamed.normalizedMatchKey(), localCopy.normalizedMatchKey())
    }

    @Test
    fun mgStreamUriResolverParsesModernAndLegacySchemes() {
        val modern = MgStreamUriResolver.parseStreamUri(
            Uri.parse("mg-stream://opensubsonic/track%2099?q=lossless")
        )
        assertNotNull(modern)
        assertEquals("opensubsonic", modern!!.provider)
        assertEquals("track 99", modern.itemId)
        assertEquals("lossless", modern.qualityTier)

        val pluginUri = MgStreamUriResolver.parseStreamUri(
            Uri.parse("mg-stream://plugin:community_radio/ep-7?q=high")
        )
        assertNotNull(pluginUri)
        assertEquals("plugin:community_radio", pluginUri!!.provider)
        assertEquals("ep-7", pluginUri.itemId)

        val legacy = MgStreamUriResolver.parseMgUri(Uri.parse("mg://audius/abc123"))
        assertEquals("audius" to "abc123", legacy)
    }

    @Test
    fun resolvedStreamHonorsTtlExpiryWithSafetyBuffer() {
        val now = 1_700_000_000_000L
        val fresh = ResolvedStream(uri = "https://cdn.example.com/a.flac", expiresAtEpochMs = now + 300_000L)
        val expiringSoon = ResolvedStream(uri = "https://cdn.example.com/b.flac", expiresAtEpochMs = now + 30_000L)
        assertFalse(fresh.isExpired(nowMs = now, safetyBufferMs = 60_000L))
        assertTrue(expiringSoon.isExpired(nowMs = now, safetyBufferMs = 60_000L))
    }

    @Test
    fun rsaPluginSignatureVerifierAcceptsValidAndRejectsTamperedManifests() {
        val keyPair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val pubPem = "-----BEGIN PUBLIC KEY-----\n" +
            Base64.getEncoder().encodeToString(keyPair.public.encoded) +
            "\n-----END PUBLIC KEY-----"

        val script = "var mgPlugin = { search: function(a){ return { tracks: [] }; } };"
        val hash = PluginSignatureVerifier.sha256Hex(script)

        val unsigned = PluginManifest(
            id = "open_demo",
            name = "Open Demo Catalog",
            version = "1.0.0",
            allowedDomains = listOf("api.example.org"),
            rsaPublicKeyPem = pubPem,
            scriptSha256 = hash,
            scriptSource = script
        )
        val sigBytes = Signature.getInstance("SHA256withRSA").run {
            initSign(keyPair.private)
            update(unsigned.canonicalSigningPayload().toByteArray(Charsets.UTF_8))
            sign()
        }
        val signed = unsigned.copy(rsaSignatureBase64 = Base64.getEncoder().encodeToString(sigBytes))

        val ok = PluginSignatureVerifier.verifyManifest(signed)
        assertTrue("Expected valid RSA signature: ${ok.reason}", ok.valid)

        // Tampering script breaks SHA-256 integrity
        val tamperedScript = signed.copy(scriptSource = "$script // injected")
        assertFalse(PluginSignatureVerifier.verifyManifest(tamperedScript).valid)

        // Tampering allowedDomains breaks RSA signature
        val tamperedDomains = signed.copy(allowedDomains = listOf("api.example.org", "evil.example.net"))
        assertFalse(PluginSignatureVerifier.verifyManifest(tamperedDomains).valid)

        // Domain allowlist enforcement
        assertTrue(PluginSignatureVerifier.isUrlAllowedForPlugin("https://api.example.org/v1/search", signed.allowedDomains))
        assertTrue(PluginSignatureVerifier.isUrlAllowedForPlugin("https://sub.api.example.org/stream", signed.allowedDomains))
        assertFalse(PluginSignatureVerifier.isUrlAllowedForPlugin("http://api.example.org/v1/search", signed.allowedDomains))
        assertFalse(PluginSignatureVerifier.isUrlAllowedForPlugin("https://evil.example.net/v1/search", signed.allowedDomains))
        assertFalse(PluginSignatureVerifier.isUrlAllowedForPlugin("https://127.0.0.1/admin", signed.allowedDomains))
    }

    @Test
    fun openSubsonicJellyfinAndSoundCloudParsersHandleRealPayloads() {
        val extJson = """
            {"subsonic-response":{"status":"ok","openSubsonicExtensions":[
              {"name":"transcodeOffset","versions":[1]},
              {"name":"songLyrics","versions":[1]}
            ]}}
        """.trimIndent()
        val exts = SelfHostedMusicClient.parseOpenSubsonicExtensionsJson(extJson)
        assertTrue("transcodeOffset" in exts)
        assertTrue("songLyrics" in exts)

        val jfUdp = """{"Id":"srv-1","Name":"Home Navidrome","Address":"http://192.168.1.40:4533"}"""
        val discovered = SelfHostedMusicClient.parseJellyfinDiscoveryJson(jfUdp)
        assertNotNull(discovered)
        assertEquals("Home Navidrome", discovered!!.name)
        assertEquals("http://192.168.1.40:4533", discovered.address)

        val scJson = """
            [{"id":9911,"title":"Monsoon Synth","duration":185000,"genre":"Ambient",
              "user":{"username":"KeralaModular"},"artwork_url":"https://i1.sndcdn.com/art-large.jpg"}]
        """.trimIndent()
        val scTracks = SoundCloudHlsClient.parseTracksJson(scJson)
        assertEquals(1, scTracks.size)
        assertEquals("open:soundcloud:9911", scTracks.first().resolvedStableKey())
        assertTrue(scTracks.first().contentUri!!.startsWith("mg-stream://soundcloud/9911"))
    }

    @Test
    fun databaseV5PersistsScrobbleOutboxAndCrossSourceTrackLinks() {
        val ctx = RuntimeEnvironment.getApplication()
        val db = MusicGalleryDatabase(ctx)

        val streamed = Track(
            id = -3_000_000_005L,
            title = "Kadaloram",
            artist = "Malayalam Indie",
            album = "Coastal",
            durationMs = 210_000L,
            contentUri = "mg-stream://opensubsonic/item-5?q=high",
            source = TrackSource.SelfHosted("https://navidrome.local", "OPENSUBSONIC", "item-5")
        )
        db.recordPlay(streamed, listenedMs = 180_000L)
        assertEquals(streamed.id, db.findLinkedTrackId(streamed.copy(id = 42L, contentUri = "content://local/42")))

        val counts = db.countPlayEventsBySourceType()
        assertEquals(1, counts["SELF_HOSTED"])

        val outboxId = db.enqueueScrobbleOutbox(
            provider = "opensubsonic",
            remoteItemId = "item-5",
            title = streamed.title,
            artist = streamed.artist,
            album = streamed.album,
            durationMs = streamed.durationMs,
            playedAtEpochSec = 1_760_000_000L
        )
        assertTrue(outboxId > 0L)
        val pending = db.getPendingScrobbleOutbox("opensubsonic")
        assertEquals(1, pending.size)
        db.markScrobbleOutboxSynced(listOf(outboxId))
        assertTrue(db.getPendingScrobbleOutbox("opensubsonic").isEmpty())
        db.close()
    }
}
