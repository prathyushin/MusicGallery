package com.prathyushin.musicgallery.intelligence

import com.prathyushin.musicgallery.data.MusicGalleryDatabase
import com.prathyushin.musicgallery.data.NotificationCategory
import com.prathyushin.musicgallery.data.NotificationEventLedger
import com.prathyushin.musicgallery.data.NotificationPreferences
import com.prathyushin.musicgallery.data.ReservationOutcome
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.playback.PlaybackCapabilities
import com.prathyushin.musicgallery.playback.PlaybackRoute
import com.prathyushin.musicgallery.playback.TrackIdentity
import com.prathyushin.musicgallery.playback.UnifiedPlaybackCoordinator
import com.prathyushin.musicgallery.radio.HybridEndlessQueueEngine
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
import java.util.TimeZone
import kotlin.math.ln

/**
 * Automated Music Laboratory suite (Unified Intelligence Architecture Blueprint §4 & §10).
 * Covers Events & Privacy, Synthetic Listener Personas, Ranking Metrics (Precision@K, NDCG@K,
 * Artist Diversity), Queue Simulation & Stale-Generation Guard, and Atomic Notification Ledger.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MusicLaboratoryTest {

    @Before
    fun setUp() {
        UnifiedPlaybackCoordinator.resetForTesting()
    }

    private fun sampleTrack(
        id: Long,
        title: String,
        artist: String,
        album: String = "Single",
        folder: String = "Music",
        uri: String = "content://media/audio/$id"
    ) = Track(
        id = id,
        title = title,
        artist = artist,
        album = album,
        durationMs = 210_000L,
        contentUri = uri,
        folderName = folder
    )

    // --- 1. EVENTS & PRIVACY LAB ---

    @Test
    fun eventCollectorIsIdempotentHandlesOutOfOrderAndRespectsOptOutAndReset() {
        val collector = ListeningEventCollector()
        val id1 = TrackIdentity("local", "101")
        val evLate = CanonicalListeningEvent(
            eventId = "ev-2",
            trackIdentity = id1,
            sourceId = "local",
            eventType = ListeningEventType.SAVE_LIKE,
            occurredAtEpochMs = 2_000L,
            sessionId = "s1",
            artistName = "Sushin Shyam"
        )
        val evEarly = CanonicalListeningEvent(
            eventId = "ev-1",
            trackIdentity = id1,
            sourceId = "local",
            eventType = ListeningEventType.PLAY_STARTED,
            occurredAtEpochMs = 1_000L,
            sessionId = "s1",
            artistName = "Sushin Shyam"
        )

        assertTrue(collector.record(evLate))
        assertFalse("Duplicate eventId must be rejected", collector.record(evLate))
        assertTrue(collector.record(evEarly))
        assertEquals(2, collector.eventCount())
        assertEquals(listOf("ev-1", "ev-2"), collector.snapshotEventsChronological().map { it.eventId })

        val affinity = collector.rebuildArtistAffinity()
        assertTrue((affinity["sushin shyam"] ?: 0.0) > 1.0)

        // Privacy opt-out blocks new ingestion
        collector.personalizationEnabled = false
        assertFalse(
            collector.record(
                evEarly.copy(eventId = "ev-3", artistName = "OptOut Artist")
            )
        )
        assertEquals(2, collector.eventCount())

        // History reset wipes raw events and derived affinity
        collector.clearHistory()
        assertEquals(0, collector.eventCount())
        assertTrue(collector.rebuildArtistAffinity().isEmpty())
    }

    @Test
    fun frequentSkipperPersonaDoesNotMislabelAccidentalOrNearEndSkipsAsDislike() {
        val accidentalSkip = CanonicalListeningEvent(
            eventId = "skip-acc",
            trackIdentity = TrackIdentity("local", "1"),
            sourceId = "local",
            eventType = ListeningEventType.SKIP,
            occurredAtEpochMs = 1000L,
            sessionId = "s1",
            playbackPositionMs = 1_800L, // <3s accidental tap
            durationMs = 200_000L,
            artistName = "Vidyasagar"
        )
        val nearEndSkip = accidentalSkip.copy(
            eventId = "skip-end",
            playbackPositionMs = 180_000L // 90% normal navigation
        )
        val explicitDislike = accidentalSkip.copy(
            eventId = "dislike-1",
            eventType = ListeningEventType.REMOVE_DISLIKE
        )

        assertEquals(0.0, ListeningEventCollector.interpretSignalWeight(accidentalSkip), 1e-6)
        assertEquals(0.0, ListeningEventCollector.interpretSignalWeight(nearEndSkip), 1e-6)
        assertTrue(ListeningEventCollector.interpretSignalWeight(explicitDislike) <= -1.0)
    }

    // --- 2. SYNTHETIC LISTENER & RANKING EVALUATION LAB ---

    @Test
    fun regionalMalayalamPersonaAchievesHighNdcgAndEnforcesArtistDiversityCap() = runBlocking {
        val engine = StagedUnifiedRecommendationEngine()
        val pool = listOf(
            sampleTrack(1, "Malayalam Breeze 1", "Sushin Shyam", "Malayalam OST"),
            sampleTrack(2, "Malayalam Breeze 2", "Sushin Shyam", "Malayalam OST"),
            sampleTrack(3, "Malayalam Breeze 3", "Sushin Shyam", "Malayalam OST"),
            sampleTrack(4, "Malayalam Melody", "Vidyasagar", "Malayalam Classic"),
            sampleTrack(5, "Kochi Rain", "Rex Vijayan", "Malayalam Indie"),
            sampleTrack(6, "Carnatic Raga", "K. S. Chithra", "Malayalam Devotional"),
            sampleTrack(7, "Generic EDM", "DJ Static", "Club Mix"),
            sampleTrack(8, "Heavy Metal", "Noise Core", "Loud"),
            sampleTrack(9, "Disliked Track", "Bad Artist", "Malayalam OST")
        )
        val result = engine.recommend(
            RecommendationRequest(
                requestId = "lab-ml-1",
                sessionId = "s-ml",
                candidatePool = pool,
                artistAffinity = mapOf("sushin shyam" to 2.5, "vidyasagar" to 1.8),
                dislikedKeys = setOf("local:9"),
                preferredLanguages = setOf("malayalam"),
                limit = 6,
                maxPerArtist = 2
            )
        )

        // Disliked track excluded
        assertTrue(result.candidates.none { it.track.id == 9L })
        // Artist diversity cap respected (max 2 for Sushin Shyam in top 6)
        val sushinCount = result.candidates.count { it.track.artist == "Sushin Shyam" }
        assertTrue("Expected <=2 tracks for Sushin Shyam, got $sushinCount", sushinCount <= 2)
        // Compute Precision@4 & NDCG@4 against Malayalam relevant set {1,2,3,4,5,6}
        val relevant = setOf(1L, 2L, 3L, 4L, 5L, 6L)
        val top4 = result.candidates.take(4).map { it.track.id }
        val precisionAt4 = top4.count { it in relevant }.toDouble() / 4.0
        val dcg = top4.mapIndexed { idx, id -> if (id in relevant) 1.0 / (ln((idx + 2).toDouble()) / ln(2.0)) else 0.0 }.sum()
        val idcg = (0 until 4).sumOf { idx -> 1.0 / (ln((idx + 2).toDouble()) / ln(2.0)) }
        val ndcgAt4 = dcg / idcg
        assertTrue("Precision@4 should be >= 0.75, got $precisionAt4", precisionAt4 >= 0.75)
        assertTrue("NDCG@4 should be >= 0.80, got $ndcgAt4", ndcgAt4 >= 0.80)
        // Explainability present on every ranked candidate
        assertTrue(result.candidates.all { it.reasonCodes.isNotEmpty() && it.confidence in 0.1..1.0 })
    }

    @Test
    fun coldStartPersonaReturnsUsefulDiverseCandidatesWithColdStartReason() = runBlocking {
        val engine = StagedUnifiedRecommendationEngine()
        val pool = (1L..8L).map { i ->
            sampleTrack(i, "Track $i", "Artist $i", "Album $i")
        }
        val result = engine.recommend(
            RecommendationRequest(
                requestId = "lab-cold-1",
                sessionId = "s-cold",
                candidatePool = pool,
                limit = 5
            )
        )
        assertEquals(5, result.candidates.size)
        assertTrue(result.candidates.all { "COLD_START_DISCOVERY" in it.reasonCodes })
    }

    // --- 3. QUEUE SIMULATION & CONCURRENCY LAB ---

    @Test
    fun coordinatorRejectsStaleGenerationQueueProposalAfterSourceSwitch() {
        val gen1 = UnifiedPlaybackCoordinator.beginRouteTransition(
            route = PlaybackRoute.YOUTUBE_VISIBLE_PLAYER,
            identity = TrackIdentity("youtube_music", "vidA"),
            capabilities = PlaybackCapabilities.YOUTUBE_VISIBLE_DEFAULT
        )
        // User switches to a local track before old queue proposal arrives
        val gen2 = UnifiedPlaybackCoordinator.beginRouteTransition(
            route = PlaybackRoute.MEDIA3_NATIVE,
            identity = TrackIdentity("local", "42"),
            capabilities = PlaybackCapabilities.MEDIA3_DEFAULT
        )
        assertTrue(gen2 > gen1)

        val staleProposal = QueueProposal(
            proposalId = "prop-stale",
            reasonCode = "ENDLESS_REFILL",
            tracks = listOf(sampleTrack(50, "Late Reco", "Artist X")),
            expectedGeneration = gen1
        )
        val decision = UnifiedPlaybackCoordinator.evaluateQueueProposal(staleProposal)
        assertTrue(decision is QueueProposalDecision.RejectedStaleGeneration)
        assertEquals(1L, UnifiedPlaybackCoordinator.diagnostics().staleCallbacksDropped)

        val freshProposal = staleProposal.copy(proposalId = "prop-fresh", expectedGeneration = gen2)
        val accepted = UnifiedPlaybackCoordinator.evaluateQueueProposal(freshProposal)
        assertTrue(accepted is QueueProposalDecision.Accepted)
    }

    @Test
    fun instantSeedQueueNeverLeavesOpenCatalogTrackInSingleItemQueue() {
        val seed = sampleTrack(
            id = -9001L,
            title = "Alif - Dabzee",
            artist = "Appuzbai",
            album = "Internet Archive",
            uri = "https://archive.org/download/alif/alif.mp3"
        )
        val siblings = listOf(
            sampleTrack(-9002L, "Malayalam Folk", "Artist B", "Internet Archive", uri = "https://archive.org/2.mp3"),
            sampleTrack(-9003L, "Kochi Melody", "Artist C", "Internet Archive", uri = "https://archive.org/3.mp3")
        )
        val localLibrary = listOf(
            sampleTrack(101L, "Local Chill 1", "Sushin Shyam"),
            sampleTrack(102L, "Local Chill 2", "Vidyasagar")
        )

        val queue = HybridEndlessQueueEngine.buildInstantSeedQueue(
            seed = seed,
            siblingTracks = siblings,
            offlineLibrary = localLibrary,
            maxUpcoming = 8
        )
        assertEquals(seed.id, queue.first().id)
        assertTrue("Queue must have >1 item immediately, got ${queue.size}", queue.size >= 4)
    }

    // --- 4. NOTIFICATION LAB (ATOMIC SLOT RACE & EXPIRY) ---

    @Test
    fun notificationProposalExpiryAndAtomicFinalSlotRace() {
        val expired = NotificationProposal(
            proposalId = "p-exp",
            category = NotificationCategory.RECOMMENDATIONS,
            dedupeKey = "reco:1",
            expiresAtEpochMs = 1_000L,
            reasonCode = "DAILY_PICK"
        )
        assertTrue(expired.isExpired(nowMs = 2_000L))
        assertFalse(expired.isExpired(nowMs = 500L))

        val context = RuntimeEnvironment.getApplication()
        val db = MusicGalleryDatabase(context)
        val ledger = NotificationEventLedger { db.writableDatabase }
        val prefs = NotificationPreferences(
            smartSuggestionsEnabled = true,
            recommendationsEnabled = true,
            appUpdatesEnabled = true,
            quietHoursEnabled = false,
            weeklyProactiveBudget = 1
        )
        val nowMs = 1_766_900_000_000L

        // Two different proactive categories race for the single remaining global budget slot
        val first = ledger.tryReserve(
            candidateKey = "reco:daily_pick:1",
            category = NotificationCategory.RECOMMENDATIONS,
            prefs = prefs,
            nowMs = nowMs,
            timeZone = TimeZone.getTimeZone("UTC")
        )
        val second = ledger.tryReserve(
            candidateKey = "rediscovery:old_fav:1",
            category = NotificationCategory.REDISCOVERY,
            prefs = prefs,
            nowMs = nowMs + 100L,
            timeZone = TimeZone.getTimeZone("UTC")
        )

        assertTrue("First proactive reservation should succeed", first is ReservationOutcome.Reserved)
        assertTrue("Second racing proactive category must be blocked by global budget", second is ReservationOutcome.Blocked)

        // Duplicate app update proposal with same candidateKey is atomically suppressed
        val upd1 = ledger.tryReserve(
            candidateKey = "app_update:610:release",
            category = NotificationCategory.APP_UPDATES,
            prefs = prefs,
            nowMs = nowMs + 200L,
            timeZone = TimeZone.getTimeZone("UTC")
        )
        val updDup = ledger.tryReserve(
            candidateKey = "app_update:610:release",
            category = NotificationCategory.APP_UPDATES,
            prefs = prefs,
            nowMs = nowMs + 300L,
            timeZone = TimeZone.getTimeZone("UTC")
        )
        assertTrue("First app update reservation should succeed", upd1 is ReservationOutcome.Reserved)
        assertTrue("Duplicate app update reservation must be blocked", updDup is ReservationOutcome.Blocked)
    }
}
