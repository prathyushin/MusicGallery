package com.prathyushin.musicgallery

import com.prathyushin.musicgallery.data.CrossCatalogOriginalMatcher
import com.prathyushin.musicgallery.data.LegalCatalogTrack
import com.prathyushin.musicgallery.data.OnlineFeedFreshnessEngine
import com.prathyushin.musicgallery.data.PlaylistMatchKind
import com.prathyushin.musicgallery.data.StreamQualityAndPrefetchEngine
import com.prathyushin.musicgallery.data.StreamQualitySettings
import com.prathyushin.musicgallery.data.StreamQualityTier
import com.prathyushin.musicgallery.data.YouTubeChapterParser
import com.prathyushin.musicgallery.data.YouTubeDataApiClient
import com.prathyushin.musicgallery.data.YouTubePlaylistItem
import com.prathyushin.musicgallery.data.YouTubePlaylistMatcher
import com.prathyushin.musicgallery.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class YouTubeStreamingEnhancementsTest {

    @Test
    fun youtubeDataApiParsersAndOAuthUrlWorkCleanly() {
        val verifier = YouTubeDataApiClient.generatePkceVerifier()
        val challenge = YouTubeDataApiClient.computePkceChallengeS256(verifier)
        val oauthUrl = YouTubeDataApiClient.buildGoogleOAuthUrl("client-123.apps.googleusercontent.com", challenge)
        assertTrue(oauthUrl.startsWith("https://accounts.google.com/o/oauth2/v2/auth"))
        assertTrue(oauthUrl.contains("youtube.readonly"))
        assertTrue(oauthUrl.contains("code_challenge_method=S256"))

        val searchJson = """
            {
              "items": [
                {
                  "id": { "videoId": "dQw4w9WgXcQ" },
                  "snippet": {
                    "title": "A. R. Rahman - Ramayana Theme (Official Video)",
                    "channelTitle": "Sony Music India",
                    "description": "00:00 Intro\n01:45 Main Theme",
                    "thumbnails": { "high": { "url": "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg" } }
                  }
                }
              ]
            }
        """.trimIndent()
        val results = YouTubeDataApiClient.parseSearchJson(searchJson)
        assertEquals(1, results.size)
        assertEquals("dQw4w9WgXcQ", results.first().videoId)
        assertEquals("Sony Music India", results.first().channelTitle)

        val playlistsJson = """
            {
              "items": [
                {
                  "id": "PL_MY_FAVS_01",
                  "snippet": { "title": "Late Night Drive" },
                  "contentDetails": { "itemCount": 18 }
                }
              ]
            }
        """.trimIndent()
        val playlists = YouTubeDataApiClient.parsePlaylistsJson(playlistsJson)
        assertEquals(1, playlists.size)
        assertEquals("Late Night Drive", playlists.first().title)
        assertEquals(18, playlists.first().itemCount)

        val playlistItemsJson = """
            {
              "items": [
                {
                  "snippet": {
                    "title": "Tycho - Awake (Official Video)",
                    "videoOwnerChannelTitle": "Tycho - Topic",
                    "resourceId": { "videoId": "Z6ih1aKeETk" }
                  }
                },
                {
                  "snippet": {
                    "title": "Deleted video",
                    "resourceId": { "videoId": "12345678901" }
                  }
                }
              ]
            }
        """.trimIndent()
        val items = YouTubeDataApiClient.parsePlaylistItemsJson(playlistItemsJson)
        assertEquals(1, items.size)
        assertEquals("Z6ih1aKeETk", items.first().videoId)
    }

    @Test
    fun chapterParserExtractsTimestampsAndBuildsSeekJs() {
        val desc = """
            Live Concert Setlist:
            00:00 - Opening Overture
            04:32 Monsoon Rain
            1:02:10 Grand Finale Encore
            Bonus Track - 1:15:00
        """.trimIndent()

        val chapters = YouTubeChapterParser.parseChapters(desc)
        assertEquals(4, chapters.size)
        assertEquals(0, chapters[0].timestampSec)
        assertEquals("Opening Overture", chapters[0].title)
        assertEquals(272, chapters[1].timestampSec)
        assertEquals("4:32", chapters[1].formattedTime)
        assertEquals(3730, chapters[2].timestampSec)
        assertEquals("1:02:10", chapters[2].formattedTime)
        assertEquals(4500, chapters[3].timestampSec)

        val js = YouTubeChapterParser.buildIFrameSeekJs(272)
        assertTrue(js.contains("seekTo"))
        assertTrue(js.contains("[272,true]"))
    }

    @Test
    fun playlistMatcherPrioritizesLocalThenOnlineThenYouTubeHandoff() {
        val localTrack = Track(
            id = 10L,
            title = "Awake",
            artist = "Tycho",
            album = "Awake",
            durationMs = 283_000L
        )
        val onlineTrack = Track(
            id = -20L,
            title = "Monsoon Drift",
            artist = "Kerala Acoustic",
            album = "Audius",
            durationMs = 210_000L,
            contentUri = "https://example.com/monsoon.mp3"
        )
        val imported = listOf(
            YouTubePlaylistItem("Z6ih1aKeETk", "Tycho - Awake (Official Video)", "Tycho - Topic"),
            YouTubePlaylistItem("abcdefghijk", "Kerala Acoustic - Monsoon Drift [Official Audio]", "Kerala Acoustic"),
            YouTubePlaylistItem("zyxwvutsrq9", "Unreleased Rare Studio Jam", "Unknown Channel")
        )

        val matches = YouTubePlaylistMatcher.matchImportedItems(imported, listOf(localTrack), listOf(onlineTrack))
        assertEquals(3, matches.size)
        assertEquals(PlaylistMatchKind.MATCHED_LOCAL, matches[0].kind)
        assertEquals(localTrack.id, matches[0].matchedTrack?.id)
        assertEquals(PlaylistMatchKind.MATCHED_ONLINE, matches[1].kind)
        assertEquals(onlineTrack.id, matches[1].matchedTrack?.id)
        assertEquals(PlaylistMatchKind.YOUTUBE_HANDOFF, matches[2].kind)
        assertNull(matches[2].matchedTrack)
        assertEquals("https://music.youtube.com/watch?v=zyxwvutsrq9", matches[2].youtubeMusicUrl)
    }

    @Test
    fun streamQualityAppliesNetworkAwareCapsToSubsonicJellyfinAndJamendo() {
        val settings = StreamQualitySettings(
            wifiQuality = StreamQualityTier.LOSSLESS_FLAC,
            cellularQuality = StreamQualityTier.DATA_SAVER_128K
        )
        assertEquals(
            StreamQualityTier.LOSSLESS_FLAC,
            StreamQualityAndPrefetchEngine.resolveActiveQualityTier(settings, isUnmeteredWifi = true)
        )
        assertEquals(
            StreamQualityTier.DATA_SAVER_128K,
            StreamQualityAndPrefetchEngine.resolveActiveQualityTier(settings, isUnmeteredWifi = false)
        )

        val subsonicUrl = "https://navidrome.example.com/rest/stream?id=42&u=me&v=1.16.1"
        val cappedSubsonic = StreamQualityAndPrefetchEngine.applyQualityCapToUrl(subsonicUrl, StreamQualityTier.DATA_SAVER_128K)
        assertTrue(cappedSubsonic.contains("maxBitRate=128"))

        val jellyfinUrl = "https://jf.example.com/Audio/99/universal?UserId=1"
        val cappedJf = StreamQualityAndPrefetchEngine.applyQualityCapToUrl(jellyfinUrl, StreamQualityTier.BALANCED_192K)
        assertTrue(cappedJf.contains("maxStreamingBitrate=192000"))

        val jamendoUrl = "https://prod-1.storage.jamendo.com/download/track/1/audio?audioformat=flac"
        val cappedJamendo = StreamQualityAndPrefetchEngine.applyQualityCapToUrl(jamendoUrl, StreamQualityTier.DATA_SAVER_128K)
        assertTrue(cappedJamendo.contains("audioformat=mp32"))
        val wifiJamendo = StreamQualityAndPrefetchEngine.applyQualityCapToUrl(jamendoUrl, StreamQualityTier.LOSSLESS_FLAC)
        assertTrue(wifiJamendo.contains("audioformat=flac"))
    }

    @Test
    fun crossCatalogOriginalMatcherPrefersLocalLosslessAndCleanOriginalsOverSpam() {
        val spamTrack = Track(
            id = -500L,
            title = "Ramayana Theme [Slowed + Reverb] 8D Audio",
            artist = "DJ LoFi Uploader",
            album = "Viral Reels",
            durationMs = 260_000L,
            contentUri = "https://example.com/spam.mp3"
        )
        val localLossless = Track(
            id = 77L,
            title = "Ramayana Theme",
            artist = "A. R. Rahman",
            album = "Ramayana OST",
            durationMs = 240_000L,
            filePath = "/storage/emulated/0/Music/ramayana_theme.flac"
        )
        val cleanOnline = Track(
            id = -501L,
            title = "Ramayana Theme (Original)",
            artist = "A. R. Rahman",
            album = "Jamendo Soundtrack",
            durationMs = 240_000L,
            contentUri = "https://example.com/clean.mp3"
        )
        val anotherSpam = Track(
            id = -502L,
            title = "Ramayana Theme Bass Boosted Ringtone",
            artist = "DJ Knockoff",
            album = "Bass Boosted",
            durationMs = 190_000L,
            contentUri = "https://example.com/spam2.mp3"
        )

        val cleanQuery = CrossCatalogOriginalMatcher.buildCleanSearchQuery(spamTrack)
        assertFalse(cleanQuery.lowercase().contains("slowed"))
        assertFalse(cleanQuery.lowercase().contains("8d"))

        val ranked = CrossCatalogOriginalMatcher.rankCleanOriginals(
            target = spamTrack,
            localLibrary = listOf(localLossless),
            onlineCandidates = listOf(anotherSpam, cleanOnline)
        )
        assertNotNull(ranked.firstOrNull())
        assertEquals(localLossless.id, ranked.first().track.id)
        assertEquals("Local Lossless", ranked.first().sourceBadge)
        assertTrue(ranked.any { it.track.id == cleanOnline.id && it.score > (ranked.firstOrNull { r -> r.track.id == anotherSpam.id }?.score ?: 0.0) })
    }

    @Test
    fun onlineFeedFreshnessRotatesUnseenTracksToTopAndSteersByLikes() {
        val t1 = LegalCatalogTrack(id = "1", provider = "audius", title = "Song One", artist = "Artist A", album = "Album", streamUrl = "https://example.com/1.mp3", durationMs = 180_000L, licenseBadge = "CC-BY", downloadAllowed = true)
        val t2 = LegalCatalogTrack(id = "2", provider = "audius", title = "Song Two", artist = "Artist B", album = "Album", streamUrl = "https://example.com/2.mp3", durationMs = 180_000L, licenseBadge = "CC-BY", downloadAllowed = true)
        val t3 = LegalCatalogTrack(id = "3", provider = "audius", title = "Song Three", artist = "Liked Artist", album = "Album", streamUrl = "https://example.com/3.mp3", durationMs = 180_000L, licenseBadge = "CC-BY", downloadAllowed = true)
        val t4 = LegalCatalogTrack(id = "4", provider = "audius", title = "Song Four", artist = "Artist D", album = "Album", streamUrl = "https://example.com/4.mp3", durationMs = 180_000L, licenseBadge = "CC-BY", downloadAllowed = true)

        val seenKeys = setOf(
            OnlineFeedFreshnessEngine.canonicalKey(t1),
            OnlineFeedFreshnessEngine.canonicalKey(t2)
        )

        val ordered = OnlineFeedFreshnessEngine.orderFreshFeedPure(
            candidates = listOf(t1, t2, t3, t4),
            seenOrPlayedKeys = seenKeys,
            likedArtistsLower = setOf("liked artist"),
            likedTokensLower = emptySet(),
            seedNonce = 42L
        )

        // Unseen tracks (t3, t4) MUST come ahead of already-seen tracks (t1, t2)
        val topTwoIds = ordered.take(2).map { it.id }.toSet()
        assertEquals(setOf("3", "4"), topTwoIds)
        // Seen tracks (t1, t2) are rotated to the bottom, never stuck at #1 and #2
        assertFalse(ordered.first().id == "1" || ordered.first().id == "2")
    }
}
