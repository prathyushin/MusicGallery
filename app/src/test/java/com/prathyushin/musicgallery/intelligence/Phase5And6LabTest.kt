package com.prathyushin.musicgallery.intelligence

import com.prathyushin.musicgallery.data.MusicGalleryDatabase
import com.prathyushin.musicgallery.data.NetworkRateLimiter
import com.prathyushin.musicgallery.data.ScrobbleQueueEngine
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.playback.TrackIdentity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Phase5And6LabTest {

    @Before
    fun setUp() {
        NetworkRateLimiter.reset()
        ScrobbleQueueEngine.clearQueue()
        ExperimentLabRegistry.clearForTesting()
    }

    private fun track(
        id: Long,
        title: String,
        artist: String,
        album: String = "Single",
        durationMs: Long = 220_000L
    ) = Track(
        id = id,
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        contentUri = "content://media/audio/$id"
    )

    @Test
    fun durableSqliteCanonicalEventsAreIdempotentAndWipeCleanly() {
        val db = MusicGalleryDatabase(RuntimeEnvironment.getApplication())
        val ev1 = CanonicalListeningEvent(
            eventId = "db-ev-1",
            trackIdentity = TrackIdentity("youtube_music", "vid123"),
            sourceId = "youtube_music",
            eventType = ListeningEventType.PLAY_COMPLETED,
            occurredAtEpochMs = 10_000L,
            sessionId = "sess-1",
            playbackPositionMs = 210_000L,
            durationMs = 210_000L,
            artistName = "Sushin Shyam",
            languageTag = "ml"
        )
        assertTrue(db.insertCanonicalEventIdempotent(ev1))
        assertFalse("Duplicate event_id must be ignored at SQLite layer", db.insertCanonicalEventIdempotent(ev1))

        val loaded = db.readCanonicalEvents(limit = 50)
        assertEquals(1, loaded.size)
        assertEquals("youtube_music:vid123", loaded.first().trackIdentity.stableKey)

        db.clearCanonicalEvents()
        assertTrue(db.readCanonicalEvents(limit = 50).isEmpty())
    }

    @Test
    fun atomicNetworkRateLimiterAllowsExactlyOneConcurrentCallerPerWindow() {
        val threads = 12
        val pool = Executors.newFixedThreadPool(threads)
        val startGate = CountDownLatch(1)
        val doneGate = CountDownLatch(threads)
        val allowedCount = AtomicInteger(0)

        repeat(threads) {
            pool.submit {
                startGate.await()
                if (NetworkRateLimiter.allowRequest("atomic_bucket", minIntervalMs = 5_000L, nowMs = 100_000L)) {
                    allowedCount.incrementAndGet()
                }
                doneGate.countDown()
            }
        }
        startGate.countDown()
        doneGate.await()
        pool.shutdown()

        assertEquals("Only 1 concurrent caller should pass the atomic rate limit", 1, allowedCount.get())
    }

    @Test
    fun scrobbleQueueDeduplicatesAndPreservesInFlightAdditions() {
        val t1 = track(1L, "Song A", "Artist A")
        val t2 = track(2L, "Song B", "Artist B")

        assertTrue(ScrobbleQueueEngine.enqueueIfQualified(t1, playedMs = 150_000L, nowEpochSec = 1_000L))
        assertFalse("Duplicate within 5s must be suppressed", ScrobbleQueueEngine.enqueueIfQualified(t1, playedMs = 150_000L, nowEpochSec = 1_002L))

        val inFlightBatch = ScrobbleQueueEngine.snapshotQueue()
        // New scrobble arrives while batch is in flight
        assertTrue(ScrobbleQueueEngine.enqueueIfQualified(t2, playedMs = 180_000L, nowEpochSec = 1_200L))
        ScrobbleQueueEngine.removeSubmittedItems(inFlightBatch)

        assertEquals(1, ScrobbleQueueEngine.pendingCount())
        assertEquals(2L, ScrobbleQueueEngine.snapshotQueue().first().trackId)
    }

    @Test
    fun knowledgeGraphClustersRemastersFindsCollaboratorsAndPlaylistDna() {
        val original = track(1L, "Vennila Chandanakinnam", "K. S. Chithra, Vidyasagar", album = "Azhakiya Ravanan")
        val slowed = track(2L, "Vennila Chandanakinnam (Slowed + Reverb)", "K. S. Chithra", album = "Edits")
        val albumMate = track(3L, "Pranayamani Thooval", "Vidyasagar feat. K. S. Chithra", album = "Azhakiya Ravanan")
        val indie = track(4L, "Kochi Rain", "Rex Vijayan", album = "Indie")

        val graph = MusicKnowledgeGraph(listOf(original, slowed, albumMate, indie))

        // Track -> Recording cluster picks clean original over slowed+reverb derivative
        val cluster = graph.resolveRecordingCluster(slowed)
        assertEquals(original.id, cluster.primaryTrack.id)
        assertEquals(1, cluster.alternateVersions.size)

        // Artist -> Collaborator weighted edge
        val collabs = graph.relatedCollaborators("Vidyasagar")
        assertTrue(collabs.any { it.collaborator == "k. s. chithra" && it.sharedTrackCount == 2 })

        // Track -> Album completion
        val missing = graph.missingAlbumTracks("Azhakiya Ravanan", alreadyPlayedIds = setOf(1L))
        assertEquals(listOf(3L), missing.map { it.id })

        // Playlist DNA
        val dna = graph.analyzePlaylistDna("Malayalam Night", listOf(original, slowed, albumMate, indie))
        assertEquals(4, dna.trackCount)
        assertEquals(3, dna.distinctRecordingCount) // original + slowed collapse to 1 recording
        assertTrue(dna.artistDiversityRatio > 0.5)
    }

    @Test
    fun experimentRegistryApprovesGoodModelAndRejectsRegressedCandidateWithRollback() = runBlocking {
        val pool = listOf(
            track(1L, "Malayalam Breeze", "Sushin Shyam", "Malayalam OST"),
            track(2L, "Malayalam Classic", "Vidyasagar", "Malayalam Hits"),
            track(3L, "Kochi Melody", "Rex Vijayan", "Malayalam Indie"),
            track(4L, "Random Noise", "Unknown Noise", "Noise"),
            track(5L, "Static Beep", "Beep Bot", "Noise")
        )
        val scenario = LabEvaluationScenario(
            personaId = "malayalam_fan",
            request = RecommendationRequest(
                requestId = "ab-1",
                sessionId = "s-ab",
                candidatePool = pool,
                artistAffinity = mapOf("sushin shyam" to 2.0, "vidyasagar" to 1.8),
                preferredLanguages = setOf("malayalam"),
                limit = 3
            ),
            relevantTrackIds = setOf(1L, 2L, 3L),
            evalK = 3
        )

        val baseline = StagedUnifiedRecommendationEngine("mg-unified-v1")
        val brokenCandidate = object : UnifiedRecommendationEngine {
            override suspend fun recommend(request: RecommendationRequest): RecommendationResult {
                // Intentionally ranks irrelevant tracks first
                val worst = request.candidatePool.sortedByDescending { it.id }.take(request.limit).map { t ->
                    RankedCandidate(
                        trackIdentity = TrackIdentity("local", t.id.toString()),
                        track = t,
                        score = 0.1,
                        breakdown = ScoreBreakdown(0.0, 0.0, 0.0, 0.1, 0.0, 0.0),
                        reasonCodes = listOf("BROKEN_TEST"),
                        confidence = 0.1
                    )
                }
                return RecommendationResult(worst, "mg-broken-v2")
            }
        }

        val rejected = ExperimentLabRegistry.compareAndGatePromotion(
            baselineEngine = baseline,
            baselineVersion = "mg-unified-v1",
            candidateEngine = brokenCandidate,
            candidateVersion = "mg-broken-v2",
            datasetVersion = "golden-v1",
            scenarios = listOf(scenario)
        )
        assertFalse("Regressed model must be rejected", rejected.approvedForRollout)
        assertEquals("mg-unified-v1", rejected.rollbackModelVersion)
        assertTrue(rejected.summaryReason.contains("Rejected"))

        val approved = ExperimentLabRegistry.compareAndGatePromotion(
            baselineEngine = baseline,
            baselineVersion = "mg-unified-v1",
            candidateEngine = StagedUnifiedRecommendationEngine("mg-unified-v1.1"),
            candidateVersion = "mg-unified-v1.1",
            datasetVersion = "golden-v1",
            scenarios = listOf(scenario)
        )
        assertTrue("Healthy model should be approved", approved.approvedForRollout)
        assertEquals(2, ExperimentLabRegistry.recentDecisions().size)
    }
}
