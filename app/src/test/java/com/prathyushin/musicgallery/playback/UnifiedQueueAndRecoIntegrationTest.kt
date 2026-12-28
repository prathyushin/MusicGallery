package com.prathyushin.musicgallery.playback

import android.database.sqlite.SQLiteDatabase
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.model.TrackSource
import com.prathyushin.musicgallery.radio.HybridEndlessQueueEngine
import com.prathyushin.musicgallery.recommendation.ondevice.Candidate
import com.prathyushin.musicgallery.recommendation.ondevice.Context
import com.prathyushin.musicgallery.recommendation.ondevice.ListeningEventCollector
import com.prathyushin.musicgallery.recommendation.ondevice.RecoDao
import com.prathyushin.musicgallery.recommendation.ondevice.RecommendationEngine
import com.prathyushin.musicgallery.recommendation.ondevice.Scorer
import com.prathyushin.musicgallery.recommendation.ondevice.Source
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UnifiedQueueAndRecoIntegrationTest {

    private lateinit var db: SQLiteDatabase
    private lateinit var dao: RecoDao
    private lateinit var engine: RecommendationEngine

    @Before
    fun setUp() {
        UnifiedQueueRepository.resetForTesting()
        UnifiedPlaybackCoordinator.resetForTesting()
        HybridEndlessQueueEngine.resetSessionFeedback()
        db = SQLiteDatabase.create(null)
        dao = RecoDao(db).also { it.ensureSchema() }
        engine = RecommendationEngine(dao, Scorer(now = { 1_700_000_000_000L }))
    }

    @After
    fun tearDown() {
        runCatching { db.close() }
        UnifiedQueueRepository.resetForTesting()
        UnifiedPlaybackCoordinator.resetForTesting()
    }

    private fun onlineTrack(
        id: Long,
        title: String,
        artist: String,
        provider: String = "AUDIUS"
    ): Track = Track(
        id = id,
        title = title,
        artist = artist,
        album = "Online Singles",
        durationMs = 210_000L,
        contentUri = "https://example.invalid/stream/$id.mp3",
        artworkUri = "https://example.invalid/art/$id.jpg",
        source = TrackSource.OpenCatalog(providerId = provider, remoteItemId = "remote_$id"),
        stableTrackKey = "${provider.lowercase()}:remote_$id"
    )

    @Test
    fun singleOnlineTrackCreatesValidQueueAndGuardsStaleAsyncCallbacks() {
        val songA = onlineTrack(-101L, "Midnight Rain", "Artist Alpha")
        val songB = onlineTrack(-102L, "Morning Sun", "Artist Beta")
        val staleCands = listOf(
            onlineTrack(-201L, "Stale Candidate 1", "Old Artist"),
            onlineTrack(-202L, "Stale Candidate 2", "Old Artist 2")
        )
        val freshCands = listOf(
            onlineTrack(-301L, "Fresh Candidate 1", "Artist Beta"),
            onlineTrack(-302L, "Fresh Candidate 2", "Artist Gamma")
        )

        val gen1 = UnifiedQueueRepository.setQueue(
            tracks = listOf(songA),
            activeIndex = 0,
            route = PlaybackRoute.MEDIA3_NATIVE
        )
        assertEquals(1, UnifiedQueueRepository.state.value.entries.size)
        assertEquals(songA.id, UnifiedQueueRepository.state.value.currentTrack?.id)

        // User switches to songB before gen1's async candidate fetch returns
        val gen2 = UnifiedQueueRepository.setQueue(
            tracks = listOf(songB),
            activeIndex = 0,
            route = PlaybackRoute.MEDIA3_NATIVE
        )
        assertTrue(gen2 > gen1)

        // Delayed gen1 callback must be rejected
        val rejected = UnifiedQueueRepository.appendRecommended(staleCands, expectedGeneration = gen1)
        assertTrue("Stale async refill must be rejected", rejected.isEmpty())
        assertEquals(listOf(songB.id), UnifiedQueueRepository.state.value.tracks.map { it.id })

        // Fresh gen2 callback must be accepted
        val accepted = UnifiedQueueRepository.appendRecommended(freshCands, expectedGeneration = gen2)
        assertEquals(2, accepted.size)
        assertEquals(
            listOf(songB.id, -301L, -302L),
            UnifiedQueueRepository.state.value.tracks.map { it.id }
        )
    }

    @Test
    fun manualQueueOperationsStayIndependentOfAutoRecommendedAndSurviveRerank() {
        val seed = onlineTrack(-1L, "Seed Song", "Seed Artist")
        val auto1 = onlineTrack(-2L, "Auto 1", "Auto Artist 1")
        val auto2 = onlineTrack(-3L, "Auto 2", "Auto Artist 2")
        val auto3 = onlineTrack(-4L, "Auto 3", "Auto Artist 3")
        val manualNext = onlineTrack(-5L, "Manual Play Next", "Manual Artist 1")
        val manualAdd = onlineTrack(-6L, "Manual Add To Queue", "Manual Artist 2")

        val gen = UnifiedQueueRepository.setQueue(listOf(seed), activeIndex = 0)
        UnifiedQueueRepository.appendRecommended(listOf(auto1, auto2, auto3), expectedGeneration = gen)

        // Play Next inserts at index 1; Add To Queue inserts ahead of AUTO_RECOMMENDED tail
        UnifiedQueueRepository.playNext(manualNext)
        UnifiedQueueRepository.addToQueue(manualAdd)

        assertEquals(
            listOf(seed.id, manualNext.id, manualAdd.id, auto1.id, auto2.id, auto3.id),
            UnifiedQueueRepository.state.value.tracks.map { it.id }
        )

        // Rerank auto tail reversing auto order — seed, manualNext, and manualAdd must stay pinned
        val reranked = UnifiedQueueRepository.rerankAutoTail(
            rankedOrder = listOf(auto3, auto2, auto1),
            expectedGeneration = gen
        )
        assertTrue(reranked)
        assertEquals(
            listOf(seed.id, manualNext.id, manualAdd.id, auto3.id, auto2.id, auto1.id),
            UnifiedQueueRepository.state.value.tracks.map { it.id }
        )
    }

    @Test
    fun queuePersistsAcrossNextPreviousAndSerializationIncludingUnfavoritedOnlineTracks() {
        val t1 = onlineTrack(-11L, "Track One", "Artist One")
        val t2 = onlineTrack(-12L, "Track Two", "Artist Two")
        val t3 = onlineTrack(-13L, "Track Three", "Artist Three")

        val gen = UnifiedQueueRepository.setQueue(listOf(t1), activeIndex = 0)
        UnifiedQueueRepository.appendRecommended(listOf(t2, t3), expectedGeneration = gen)

        // Empty candidate batch (source failure) must not destroy existing queue
        val emptyResult = UnifiedQueueRepository.appendRecommended(emptyList(), expectedGeneration = gen)
        assertTrue(emptyResult.isEmpty())
        assertEquals(3, UnifiedQueueRepository.state.value.entries.size)

        // Next & Previous preserve queue entries and move activeIndex accurately
        val next = UnifiedQueueRepository.stepNext()
        assertEquals(t2.id, next?.track?.id)
        assertEquals(1, UnifiedQueueRepository.state.value.activeIndex)

        val serialized = UnifiedQueueRepository.serializeState()
        val restored = UnifiedQueueRepository.deserializeState(serialized)
        assertNotNull(restored)
        assertEquals(1, restored!!.activeIndex)
        assertEquals(listOf(t1.id, t2.id, t3.id), restored.tracks.map { it.id })
        assertEquals("Track Two", restored.currentTrack?.title)
        assertTrue(restored.currentTrack!!.isRemoteStream)

        val prev = UnifiedQueueRepository.stepPrevious()
        assertEquals(t1.id, prev?.track?.id)
        assertEquals(0, UnifiedQueueRepository.state.value.activeIndex)
    }

    @Test
    fun realListeningEventsReachRecoDaoAndInfluenceNextRecommendationCycle() {
        val preferredArtist = "A. R. Rahman"
        val skippedArtist = "Generic Noise Artist"

        // Record 15 completed listens for preferredArtist and 5 early skips for skippedArtist
        for (i in 1..15) {
            val t = onlineTrack(-500L - i, "Melody $i", preferredArtist)
            val res = ListeningEventCollector.record(
                track = t,
                playedMs = 200_000L,
                durationMs = 210_000L,
                isCompleted = true,
                isEarlySkip = false,
                recoDao = dao,
                sessionId = "sess_pref_$i",
                hourOfDay = 19,
                nowMs = 1_700_000_000_000L - (100_000_000L + i * 1_000L)
            )
            assertTrue(res.recordedToRecoDao)
        }
        // Duplicate sessionId must be rejected by idempotency guard
        val dup = ListeningEventCollector.record(
            track = onlineTrack(-501L, "Melody 1", preferredArtist),
            playedMs = 200_000L,
            durationMs = 210_000L,
            isCompleted = true,
            isEarlySkip = false,
            recoDao = dao,
            sessionId = "sess_pref_1",
            hourOfDay = 19
        )
        assertFalse("Duplicate sessionId must not double-record", dup.recordedToRecoDao)

        for (i in 1..5) {
            val bad = onlineTrack(-600L - i, "Skip Song $i", skippedArtist)
            ListeningEventCollector.record(
                track = bad,
                playedMs = 5_000L,
                durationMs = 210_000L,
                isCompleted = false,
                isEarlySkip = true,
                recoDao = dao,
                sessionId = "sess_skip_$i",
                hourOfDay = 19,
                nowMs = 1_700_000_000_000L - (50_000_000L + i * 1_000L)
            )
        }

        assertTrue("RecoDao must contain real listening events", dao.totalEvents() >= 20)

        val candidatePreferred = onlineTrack(-701L, "New Soul Track", preferredArtist)
        val candidateSkipped = onlineTrack(-702L, "New Noise Track", skippedArtist)
        val ranked = engine.rankTracksForQueue(
            tracks = listOf(candidateSkipped, candidatePreferred),
            ctx = Context(hour = 19, dayEpoch = 19_675L),
            size = 2,
            onlineMix = 1.0
        )
        assertEquals(2, ranked.size)
        assertEquals(
            "Learned taste profile in RecoDao must rank preferredArtist ahead of skippedArtist",
            candidatePreferred.id,
            ranked.first().id
        )
    }

    @Test
    fun youtubeClientCandidatesReceiveRealQuotaShareInRecommendationEngine() {
        val cands = listOf(
            Candidate(id = "local:1", artist = "Local A", source = Source.LOCAL, isCached = true),
            Candidate(id = "local:2", artist = "Local B", source = Source.LOCAL, isCached = true),
            Candidate(id = "cc:1", artist = "CC Artist", source = Source.CC, catalogId = "audius"),
            Candidate(id = "yt:vid1", artist = "YT Artist 1", source = Source.YOUTUBE_CLIENT, catalogId = "youtube_music"),
            Candidate(id = "yt:vid2", artist = "YT Artist 2", source = Source.YOUTUBE_CLIENT, catalogId = "youtube_music")
        )
        val ranked = engine.rank(
            cands = cands,
            ctx = Context(hour = 18, dayEpoch = 100L),
            size = 5,
            onlineMix = 0.70
        )
        assertTrue(
            "YOUTUBE_CLIENT candidates must be selected when present",
            ranked.any { it.source == Source.YOUTUBE_CLIENT }
        )
    }
}
