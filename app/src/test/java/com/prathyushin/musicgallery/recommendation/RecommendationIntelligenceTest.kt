package com.prathyushin.musicgallery.recommendation

import com.prathyushin.musicgallery.radio.AlgorithmConfig
import com.prathyushin.musicgallery.radio.IndexedTrack
import com.prathyushin.musicgallery.recommendation.evaluation.OfflineEvaluator
import com.prathyushin.musicgallery.recommendation.intelligence.AudioEmbeddingEngine
import com.prathyushin.musicgallery.recommendation.intelligence.AudioFeatureExtractor
import com.prathyushin.musicgallery.recommendation.listener.FeedbackInterpreter
import com.prathyushin.musicgallery.recommendation.listener.ListenerTasteModel
import com.prathyushin.musicgallery.recommendation.listener.ObservedInteractionType
import com.prathyushin.musicgallery.recommendation.listener.StructuredListeningEvent
import com.prathyushin.musicgallery.recommendation.policy.RecommendationPolicy
import com.prathyushin.musicgallery.recommendation.ranking.CandidatePool
import com.prathyushin.musicgallery.recommendation.ranking.HybridRecommendationEngine
import com.prathyushin.musicgallery.recommendation.ranking.MultiPoolCandidateRetriever
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Developer Acceptance Test Suite for the Music Gallery Recommendation Intelligence Spec.
 * Verifies audio DSP & versioned embeddings, duration & version-aware identity policy,
 * multi-interest taste separation, neutral playback-error handling, multi-pool retrieval,
 * hybrid sequence optimization, cold-start behavior, and leakage-free chronological evaluation.
 */
class RecommendationIntelligenceTest {

    private fun track(
        id: Long,
        artist: String,
        album: String = "album_$id",
        durationMs: Long = 210_000L,
        energy: Float = 0.5f,
        rmsDb: Float = -12f
    ) = IndexedTrack(
        id = id,
        contentKey = "key_$id:4096",
        mediaStoreId = id * 100L,
        durationMs = durationMs,
        artistNorm = artist.lowercase(),
        albumNorm = album.lowercase(),
        rmsDb = rmsDb,
        energyProxy = energy,
        indexedAt = 1_000L
    )

    private fun synthSineSlice(freqHz: Double, amplitude: Double, sampleRate: Int = 11_025, seconds: Double = 2.0): FloatArray {
        val count = (sampleRate * seconds).toInt()
        return FloatArray(count) { i ->
            (amplitude * sin(2.0 * PI * freqHz * i / sampleRate)).toFloat()
        }
    }

    private fun synthPercussiveSlice(sampleRate: Int = 11_025, seconds: Double = 2.0): FloatArray {
        val count = (sampleRate * seconds).toInt()
        val pulsePeriod = sampleRate / 4 // 4 beats per second
        return FloatArray(count) { i ->
            val phase = i % pulsePeriod
            val env = if (phase < pulsePeriod / 8) 1.0 - (phase.toDouble() / (pulsePeriod / 8)) else 0.05
            val carrier = sin(2.0 * PI * 3200.0 * i / sampleRate) * 0.7 + sin(2.0 * PI * 140.0 * i / sampleRate) * 0.3
            (env * carrier * 0.85).toFloat()
        }
    }

    @Test
    fun extractsRealDspFeaturesAndVersionedL2NormalizedEmbeddings() {
        val bassSlices = listOf(
            synthSineSlice(110.0, 0.45),
            synthSineSlice(120.0, 0.50),
            synthSineSlice(105.0, 0.40)
        )
        val brightPercussiveSlices = listOf(
            synthPercussiveSlice(),
            synthPercussiveSlice(),
            synthPercussiveSlice()
        )

        val bassFeatures = AudioFeatureExtractor.extractFromPcmSlices(bassSlices, sampleRateHz = 11_025)
        val brightFeatures = AudioFeatureExtractor.extractFromPcmSlices(brightPercussiveSlices, sampleRateHz = 11_025)

        assertNotNull(bassFeatures)
        assertNotNull(brightFeatures)
        assertTrue(bassFeatures!!.lowBandRatio!! > brightFeatures!!.lowBandRatio!!)
        assertTrue(brightFeatures.spectralCentroidProxy!! > bassFeatures.spectralCentroidProxy!!)
        assertTrue(brightFeatures.onsetRate!! > bassFeatures.onsetRate!!)

        val bassEmb = AudioEmbeddingEngine.buildEmbedding(bassFeatures)
        val brightEmb = AudioEmbeddingEngine.buildEmbedding(brightFeatures)

        assertEquals(AudioEmbeddingEngine.MODEL_VERSION, bassEmb.modelVersion)
        assertEquals(AudioEmbeddingEngine.EMBEDDING_DIM, bassEmb.dimension)

        // Verify L2 unit normalization
        val norm = sqrt(bassEmb.vector.fold(0.0) { acc, v -> acc + v * v })
        assertTrue("Embedding must be L2-normalized", abs(norm - 1.0) < 1e-4)

        // Self-similarity > cross-style similarity
        val selfSim = AudioEmbeddingEngine.safeCosineSimilarity(bassEmb, bassEmb)!!
        val crossSim = AudioEmbeddingEngine.safeCosineSimilarity(bassEmb, brightEmb)!!
        assertTrue("Self similarity ($selfSim) should exceed cross-style ($crossSim)", selfSim > crossSim)

        // Strictly reject incompatible model versions
        val legacyEmb = bassEmb.copy(modelVersion = 1)
        assertNull(
            "Incompatible model versions must never be silently compared",
            AudioEmbeddingEngine.safeCosineSimilarity(bassEmb, legacyEmb)
        )
    }

    @Test
    fun enforcesDurationPolicyAndVersionAwareDuplicateIdentity() {
        assertFalse(RecommendationPolicy.isDurationEligible(14_999L, durationIsVerified = true))
        assertFalse(RecommendationPolicy.isDurationEligible(200_000L, durationIsVerified = false))
        assertTrue(RecommendationPolicy.isDurationEligible(15_000L, durationIsVerified = true))

        val studio = RecommendationPolicy.versionAwareIdentityKey("Midnight Rain", "Artist X")
        val studioNoise = RecommendationPolicy.versionAwareIdentityKey("Midnight Rain (Official Audio)", "Artist X")
        val live = RecommendationPolicy.versionAwareIdentityKey("Midnight Rain (Live at Tokyo)", "Artist X")
        val acoustic = RecommendationPolicy.versionAwareIdentityKey("Midnight Rain - Acoustic", "Artist X")
        val remix = RecommendationPolicy.versionAwareIdentityKey("Midnight Rain (Club Remix)", "Artist X")

        assertEquals("Noise-only upload duplicates should collapse", studio, studioNoise)
        assertNotEquals("Live version must remain distinct from studio", studio, live)
        assertNotEquals("Acoustic version must remain distinct from studio", studio, acoustic)
        assertNotEquals("Remix version must remain distinct from studio", studio, remix)
        assertNotEquals("Live and acoustic must remain distinct", live, acoustic)
    }

    @Test
    fun feedbackInterpreterTreatsPlaybackErrorsAsStrictlyNeutral() {
        val errEvent = StructuredListeningEvent(
            trackId = 1L,
            artistNorm = "artist",
            interaction = ObservedInteractionType.PLAYBACK_ERROR,
            listenedMs = 0L,
            trackDurationMs = 200_000L,
            timestampMs = 1_000L
        )
        val dislikeEvent = errEvent.copy(interaction = ObservedInteractionType.EXPLICIT_DISLIKE)
        val earlySkip = errEvent.copy(interaction = ObservedInteractionType.SKIPPED, listenedMs = 5_000L)
        val lateSkip = errEvent.copy(interaction = ObservedInteractionType.SKIPPED, listenedMs = 120_000L)

        assertEquals(0.0f, FeedbackInterpreter.interpretWeight(errEvent), 1e-6f)
        assertTrue(FeedbackInterpreter.interpretWeight(dislikeEvent) < FeedbackInterpreter.interpretWeight(earlySkip))
        assertTrue(FeedbackInterpreter.interpretWeight(earlySkip) < FeedbackInterpreter.interpretWeight(lateSkip))
    }

    @Test
    fun listenerTasteModelPreservesMultipleDistinctInterestClusters() {
        val now = 100L * 86_400_000L
        val tAmbient1 = track(1, "AmbientA")
        val tAmbient2 = track(2, "AmbientB")
        val tMetal1 = track(3, "MetalA")
        val tMetal2 = track(4, "MetalB")

        val embeddings = mapOf(
            1L to AudioEmbeddingEngine.l2Normalize(floatArrayOf(1f, 0f, 0f, 0f)),
            2L to AudioEmbeddingEngine.l2Normalize(floatArrayOf(0.98f, 0.1f, 0f, 0f)),
            3L to AudioEmbeddingEngine.l2Normalize(floatArrayOf(0f, 0f, 1f, 0f)),
            4L to AudioEmbeddingEngine.l2Normalize(floatArrayOf(0f, 0f, 0.98f, 0.1f))
        )
        val events = listOf(1L, 2L, 3L, 4L).mapIndexed { i, id ->
            StructuredListeningEvent(
                trackId = id,
                artistNorm = if (id <= 2L) "ambient" else "metal",
                interaction = ObservedInteractionType.COMPLETED,
                listenedMs = 200_000L,
                trackDurationMs = 210_000L,
                timestampMs = now - (i + 1) * 86_400_000L
            )
        }

        val longTerm = ListenerTasteModel.buildLongTermProfile(
            events = events,
            embeddings = embeddings,
            tracksById = listOf(tAmbient1, tAmbient2, tMetal1, tMetal2).associateBy { it.id },
            nowMs = now
        )

        assertEquals(
            "Orthogonal ambient and metal tastes must stay in 2 separate clusters",
            2,
            longTerm.interestClusters.size
        )

        // When session is anchored on Metal, active cluster must select Metal, not average of Ambient+Metal
        val activeForMetal = ListenerTasteModel.selectActiveCluster(embeddings[3L], longTerm)
        assertNotNull(activeForMetal)
        val simToMetal = AudioEmbeddingEngine.cosineSimilarity(activeForMetal!!.centroid, embeddings[3L]!!)
        val simToAmbient = AudioEmbeddingEngine.cosineSimilarity(activeForMetal.centroid, embeddings[1L]!!)
        assertTrue("Active cluster should align with Metal ($simToMetal > $simToAmbient)", simToMetal > 0.9f && simToAmbient < 0.2f)
    }

    @Test
    fun coldStartProducesEligibleRecommendationsFromAudioContentWithoutHistory() {
        val seed = track(1, "SeedArtist", energy = 0.8f)
        val shortClip = track(2, "VoiceNote", durationMs = 8_000L, energy = 0.8f)
        val matching = track(3, "NewArtistA", energy = 0.82f)
        val mismatch = track(4, "NewArtistB", energy = 0.10f)

        val embeddings = mapOf(
            1L to AudioEmbeddingEngine.l2Normalize(floatArrayOf(1f, 0f, 0f, 0f)),
            3L to AudioEmbeddingEngine.l2Normalize(floatArrayOf(0.99f, 0.05f, 0f, 0f)),
            4L to AudioEmbeddingEngine.l2Normalize(floatArrayOf(0f, 0f, 0f, 1f))
        )

        val longTerm = ListenerTasteModel.buildLongTermProfile(emptyList(), embeddings)
        val shortTerm = ListenerTasteModel.buildShortTermProfile(emptyList(), embeddings)

        val retrieved = MultiPoolCandidateRetriever.retrieveCandidates(
            seed = seed,
            catalogue = listOf(shortClip, matching, mismatch),
            embeddings = embeddings,
            longTerm = longTerm,
            shortTerm = shortTerm
        )
        assertFalse("Sub-15s clip must be excluded by duration policy", retrieved.any { it.track.id == shortClip.id })
        assertTrue(retrieved.any { CandidatePool.ACOUSTIC_SIMILAR in it.pools })

        val ranked = HybridRecommendationEngine.rankAndSequence(
            seed = seed,
            candidates = retrieved,
            embeddings = embeddings,
            longTerm = longTerm,
            shortTerm = shortTerm,
            config = AlgorithmConfig(),
            limit = 5
        )
        assertEquals(matching.id, ranked.first().track.id)
    }

    @Test
    fun chronologicalEvaluationPreventsLeakageAndHybridBeatsBaseline() {
        val baseTs = 1_000_000_000L
        val day = 86_400_000L

        // Build 20 tracks: 10 in listener's true taste cluster (vec ~ [1,0,0,0]), 10 orthogonal ([0,0,1,0])
        val catalogue = (1L..20L).map { id ->
            track(id, "Artist_$id", energy = if (id <= 10L) 0.8f else 0.2f)
        }
        val embeddings = catalogue.associate { t ->
            val vec = if (t.id <= 10L) {
                AudioEmbeddingEngine.l2Normalize(floatArrayOf(1f, (t.id % 3) * 0.05f, 0f, 0f))
            } else {
                AudioEmbeddingEngine.l2Normalize(floatArrayOf(0f, 0f, 1f, (t.id % 3) * 0.05f))
            }
            t.id to vec
        }

        // Chronological events: listener completes tracks 1..6 earlier, then completes tracks 7..10 later
        val events = (1L..10L).mapIndexed { idx, id ->
            StructuredListeningEvent(
                trackId = id,
                artistNorm = "artist_$id",
                interaction = ObservedInteractionType.COMPLETED,
                listenedMs = 200_000L,
                trackDurationMs = 210_000L,
                timestampMs = baseTs + idx * day
            )
        }

        val split = OfflineEvaluator.chronologicalSplit(events, trainRatio = 0.60)
        assertTrue("No future timestamp may leak into train", split.trainEvents.all { it.timestampMs < split.splitTimestampMs })
        assertTrue("All test events must be >= split timestamp", split.testEvents.all { it.timestampMs >= split.splitTimestampMs })

        val trainTrackIds = split.trainEvents.map { it.trackId }.toSet()
        val testRelevantIds = split.testEvents.map { it.trackId }.toSet()

        val longTerm = ListenerTasteModel.buildLongTermProfile(
            events = split.trainEvents,
            embeddings = embeddings,
            tracksById = catalogue.associateBy { it.id },
            nowMs = split.splitTimestampMs
        )
        val shortTerm = ListenerTasteModel.buildShortTermProfile(
            events = split.trainEvents,
            embeddings = embeddings,
            nowMs = split.splitTimestampMs
        )

        val unseenCatalogue = catalogue.filter { it.id !in trainTrackIds }
        val seed = catalogue.first { it.id == split.trainEvents.last().trackId }
        val retrieved = MultiPoolCandidateRetriever.retrieveCandidates(
            seed = seed,
            catalogue = unseenCatalogue,
            embeddings = embeddings,
            longTerm = longTerm,
            shortTerm = shortTerm
        )
        val hybridRecs = HybridRecommendationEngine.rankAndSequence(
            seed = seed,
            candidates = retrieved,
            embeddings = embeddings,
            longTerm = longTerm,
            shortTerm = shortTerm,
            limit = 4
        ).map { it.track }

        val naiveBaselineRecs = unseenCatalogue.reversed().take(4)

        val hybridMetrics = OfflineEvaluator.evaluateRecommendations(
            recommendedTracks = hybridRecs,
            relevantTrackIds = testRelevantIds,
            alreadyConsumedIds = trainTrackIds,
            eligibleCatalogueSize = unseenCatalogue.size,
            k = 4
        )
        val baselineMetrics = OfflineEvaluator.evaluateRecommendations(
            recommendedTracks = naiveBaselineRecs,
            relevantTrackIds = testRelevantIds,
            alreadyConsumedIds = trainTrackIds,
            eligibleCatalogueSize = unseenCatalogue.size,
            k = 4
        )

        assertTrue(
            "Hybrid Recall@4 (${hybridMetrics.recallAtK}) must beat baseline (${baselineMetrics.recallAtK})",
            hybridMetrics.recallAtK > baselineMetrics.recallAtK
        )
        assertTrue(
            "Hybrid NDCG@4 (${hybridMetrics.ndcgAtK}) must beat baseline (${baselineMetrics.ndcgAtK})",
            hybridMetrics.ndcgAtK > baselineMetrics.ndcgAtK
        )
        assertEquals(1.0, hybridMetrics.noveltyRatio, 1e-6)
        assertEquals(1.0, hybridMetrics.artistDiversity, 1e-6)
    }
}
