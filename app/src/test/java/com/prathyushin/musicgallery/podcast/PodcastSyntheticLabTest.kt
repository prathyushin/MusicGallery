package com.prathyushin.musicgallery.podcast

import android.content.Context
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.model.TrackSource
import com.prathyushin.musicgallery.recommendation.ondevice.ListeningEventCollector
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PodcastSyntheticLabTest {

    private lateinit var context: Context

    private val syntheticCatalog = listOf(
        PodcastCandidate("ep_ml_tech_1", "Malayalam AI & Startup Deep Dive", "Kerala Tech Talk", listOf("malayalam", "tech"), "ml", 4200, isYtPodcast = true),
        PodcastCandidate("ep_ml_tech_2", "Kerala Software Engineers Unplugged", "Mallu Dev Show", listOf("malayalam", "tech"), "ml", 3800, isYtPodcast = true),
        PodcastCandidate("ep_ml_tech_3", "AI Coding Interview Full Episode", "Kerala Tech Talk", listOf("malayalam", "tech"), "ml", 3600, isYtPodcast = true),
        PodcastCandidate("ep_ml_tech_4", "System Design in Malayalam", "Kerala Tech Talk", listOf("malayalam", "tech"), "ml", 4100, isYtPodcast = true),
        PodcastCandidate("ep_com_1", "Daily 10-Min Standup Roast", "Quick Laughs FM", listOf("comedy"), "en", 620, isYtPodcast = true),
        PodcastCandidate("ep_com_2", "Morning News & Banter Briefing", "Fast News Comedy", listOf("comedy", "news"), "en", 780, isYtPodcast = true),
        PodcastCandidate("ep_news_1", "World Tech & Geopolitics Daily", "Daily 15 News", listOf("news"), "en", 900, isYtPodcast = true),
        PodcastCandidate("ep_sci_1", "Midnight Cosmos & Neuroscience", "Night Lab Radio", listOf("science"), "en", 2600, isYtPodcast = true),
        PodcastCandidate("ep_sto_1", "Late Night Mystery Thriller Story", "Dark Tales Audio", listOf("stories"), "en", 2400, isYtPodcast = true),
        PodcastCandidate("ep_sto_2", "Unsolved Science Mystery Interview", "Night Lab Radio", listOf("science", "stories"), "en", 2800, isYtPodcast = true)
    )

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        PodcastIntelligenceEngine.resetForTesting()
        context.getSharedPreferences("mg_podcast_intelligence_v1", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @After
    fun tearDown() {
        PodcastIntelligenceEngine.resetForTesting()
    }

    @Test
    fun domainIsolation_podcastsNeverEnterMusicListeningEventCollector() {
        val rssPodcast = Track(
            id = -501L,
            title = "AI Futures Episode 42",
            artist = "Lex Show",
            album = "Podcast",
            durationMs = 3_600_000L,
            contentUri = "https://feeds.example.com/ep42.mp3",
            source = TrackSource.PodcastEpisodeSource("https://feeds.example.com/rss", "https://feeds.example.com/ep42.mp3"),
            stableTrackKey = "podcast:ep42"
        )
        PodcastIntelligenceEngine.registerPodcastVideoId("ytPodVid999", context)
        val ytPodcastAsTrack = Track(
            id = -502L,
            title = "Malayalam Founder Interview",
            artist = "Kerala Tech Talk",
            album = "YouTube",
            durationMs = 3_200_000L,
            contentUri = "https://music.youtube.com/watch?v=ytPodVid999",
            stableTrackKey = "yt:ytPodVid999"
        )
        val musicTrack = Track(
            id = 101L,
            title = "Malare",
            artist = "Vijay Yesudas",
            album = "Premam",
            durationMs = 315_000L,
            contentUri = "content://media/external/audio/media/101",
            source = TrackSource.LocalFile("content://media/external/audio/media/101", "/Music/malare.mp3"),
            stableTrackKey = "local:101"
        )

        assertEquals(MediaDomain.PODCAST, PodcastIntelligenceEngine.classifyDomain(rssPodcast))
        assertEquals(MediaDomain.PODCAST, PodcastIntelligenceEngine.classifyDomain(ytPodcastAsTrack))
        assertEquals(MediaDomain.MUSIC, PodcastIntelligenceEngine.classifyDomain(musicTrack))

        val rssResult = ListeningEventCollector.record(
            track = rssPodcast,
            playedMs = 1_800_000L,
            durationMs = 3_600_000L,
            isCompleted = true,
            isEarlySkip = false,
            recoDao = null,
            smartQueueDb = null,
            sessionId = "pod_sess_1"
        )
        val ytPodResult = ListeningEventCollector.record(
            track = ytPodcastAsTrack,
            playedMs = 1_500_000L,
            durationMs = 3_200_000L,
            isCompleted = true,
            isEarlySkip = false,
            recoDao = null,
            smartQueueDb = null,
            sessionId = "pod_sess_2"
        )
        assertFalse(rssResult.recordedToRecoDao)
        assertTrue(rssResult.features.isEmpty())
        assertFalse(ytPodResult.recordedToRecoDao)
        assertTrue(ytPodResult.features.isEmpty())
    }

    @Test
    fun dedicatedPodcastRecentlyPlayed_persistsAndTracksProgressSeparately() {
        val now = 1_800_000_000_000L
        PodcastIntelligenceEngine.recordEpisodeStarted(
            context = context,
            episodeId = "ep_ml_tech_1",
            title = "Malayalam AI & Startup Deep Dive",
            creator = "Kerala Tech Talk",
            durationMs = 4_200_000L,
            isYtPodcast = true,
            nowMs = now
        )
        PodcastIntelligenceEngine.recordListeningEvent(
            context = context,
            event = PodcastListeningEvent(
                episodeId = "ep_ml_tech_1",
                title = "Malayalam AI & Startup Deep Dive",
                creator = "Kerala Tech Talk",
                topicTags = listOf("malayalam", "tech"),
                language = "ml",
                durationMs = 4_200_000L,
                playedMs = 2_100_000L,
                positionMs = 2_100_000L,
                isCompleted = false,
                isEarlySkip = false,
                timestampMs = now + 10_000L,
                isYtPodcast = true
            )
        )

        // Simulate cold restart by resetting in-memory caches and loading from SharedPreferences
        PodcastIntelligenceEngine.resetForTesting()
        val restored = PodcastIntelligenceEngine.getRecentlyPlayedPodcasts(context)
        assertEquals(1, restored.size)
        assertEquals("ep_ml_tech_1", restored[0].episodeId)
        assertEquals(0.5f, restored[0].progressFraction, 0.01f)
        assertTrue(PodcastIntelligenceEngine.isKnownPodcastId("ep_ml_tech_1"))
    }

    @Test
    fun syntheticPersonas_convergeToDistinctFingerprints_andLiftPersonalizedFeed() {
        val now = 1_800_000_000_000L

        // Persona A: Malayalam Tech Deep-Dive Commuter (long-form, skips short comedy)
        listOf(
            PodcastListeningEvent("hist_a1", "Malayalam AI Deep Dive", "Kerala Tech Talk", listOf("malayalam", "tech"), "ml", 4_000_000L, 3_900_000L, 3_900_000L, true, false, timestampMs = now - 86_400_000L, hourOfDay = 8),
            PodcastListeningEvent("hist_a2", "Kerala Cloud Engineering", "Mallu Dev Show", listOf("malayalam", "tech"), "ml", 3_600_000L, 3_500_000L, 3_500_000L, true, false, timestampMs = now - 43_200_000L, hourOfDay = 9),
            PodcastListeningEvent("hist_a3", "Quick Comedy Roast", "Quick Laughs FM", listOf("comedy"), "en", 600_000L, 45_000L, 45_000L, false, true, timestampMs = now - 20_000_000L, hourOfDay = 8)
        ).forEach { PodcastIntelligenceEngine.recordListeningEvent(context, it) }

        val fpA = PodcastIntelligenceEngine.buildFingerprint(context, nowMs = now)
        assertEquals(PodcastDurationBucket.LONG_FORM_OVER_50M, fpA.preferredDurationBucket)
        assertTrue("malayalam" in fpA.topTopics && "tech" in fpA.topTopics)

        val rankedForA = PodcastIntelligenceEngine.rankEpisodes(
            candidates = syntheticCatalog,
            fingerprint = fpA,
            currentHourOfDay = 8,
            maxPerCreator = 2
        )
        val top3A = rankedForA.take(3)
        assertTrue(top3A.all { "tech" in it.candidate.topicTags && "malayalam" in it.candidate.topicTags })
        // Diversity cap: Kerala Tech Talk appears at most twice in top 3
        assertTrue(top3A.count { it.candidate.creator == "Kerala Tech Talk" } <= 2)

        // Persona B: Short-Form Comedy & News Listener
        PodcastIntelligenceEngine.resetForTesting()
        context.getSharedPreferences("mg_podcast_intelligence_v1", Context.MODE_PRIVATE).edit().clear().commit()
        listOf(
            PodcastListeningEvent("hist_b1", "Morning Comedy Briefing", "Quick Laughs FM", listOf("comedy", "news"), "en", 700_000L, 690_000L, 690_000L, true, false, timestampMs = now - 86_400_000L, hourOfDay = 7),
            PodcastListeningEvent("hist_b2", "Daily 15 News Headlines", "Daily 15 News", listOf("news"), "en", 850_000L, 840_000L, 840_000L, true, false, timestampMs = now - 30_000_000L, hourOfDay = 8),
            PodcastListeningEvent("hist_b3", "Long AI System Design", "Kerala Tech Talk", listOf("malayalam", "tech"), "ml", 4_200_000L, 60_000L, 60_000L, false, true, timestampMs = now - 10_000_000L, hourOfDay = 8)
        ).forEach { PodcastIntelligenceEngine.recordListeningEvent(context, it) }

        val fpB = PodcastIntelligenceEngine.buildFingerprint(context, nowMs = now)
        assertEquals(PodcastDurationBucket.SHORT_UNDER_20M, fpB.preferredDurationBucket)
        assertNotEquals(fpA.fingerprintId, fpB.fingerprintId)

        val rankedForB = PodcastIntelligenceEngine.rankEpisodes(
            candidates = syntheticCatalog,
            fingerprint = fpB,
            currentHourOfDay = 8
        )
        val top3B = rankedForB.take(3)
        assertTrue(top3B.all { "comedy" in it.candidate.topicTags || "news" in it.candidate.topicTags })
    }

    @Test
    fun personalizedPodcastSearch_blendsQueryRelevanceWithFingerprint() {
        val now = 1_800_000_000_000L
        PodcastIntelligenceEngine.recordListeningEvent(
            context,
            PodcastListeningEvent(
                episodeId = "hist_sci_1",
                title = "Neuroscience & Sleep",
                creator = "Night Lab Radio",
                topicTags = listOf("science", "stories"),
                language = "en",
                durationMs = 2_700_000L,
                playedMs = 2_650_000L,
                positionMs = 2_650_000L,
                isCompleted = true,
                isEarlySkip = false,
                timestampMs = now - 10_000L,
                hourOfDay = 23
            )
        )
        val fpNight = PodcastIntelligenceEngine.buildFingerprint(context, nowMs = now)

        val results = PodcastIntelligenceEngine.rankSearchResults(
            query = "interview",
            candidates = syntheticCatalog,
            fingerprint = fpNight
        )
        assertTrue(results.isNotEmpty())
        assertEquals("ep_sto_2", results.first().candidate.episodeId)
    }
}
