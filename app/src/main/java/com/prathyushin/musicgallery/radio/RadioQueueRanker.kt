package com.prathyushin.musicgallery.radio

import com.prathyushin.musicgallery.recommendation.intelligence.AudioEmbeddingEngine
import com.prathyushin.musicgallery.recommendation.listener.FeedbackInterpreter
import com.prathyushin.musicgallery.recommendation.listener.ListenerTasteModel
import com.prathyushin.musicgallery.recommendation.ranking.HybridRecommendationEngine
import com.prathyushin.musicgallery.recommendation.ranking.MultiPoolCandidateRetriever
import kotlin.math.abs

object RadioQueueRanker {

    fun rankRadioQueue(
        seed: IndexedTrack,
        candidates: List<IndexedTrack>,
        embeddings: Map<Long, FloatArray>,
        events: List<PlaybackEventRecord>,
        sessionPenalties: Map<Long, Float>,
        nowMs: Long,
        limit: Int = 30,
        config: AlgorithmConfig = AlgorithmConfig(),
        favoriteIds: Set<Long> = emptySet()
    ): List<IndexedTrack> {
        val pool = candidates.filter { it.id != seed.id && it.contentKey != seed.contentKey }
        if (pool.isEmpty() || limit <= 0) return emptyList()

        val tracksById = (candidates + seed).associateBy { it.id }
        val filteredEvents = if (config.skipLearningEnabled) {
            events
        } else {
            events.filter { it.eventType != RadioEventType.EARLY_SKIP }
        }
        val structuredEvents = filteredEvents.map { ev ->
            FeedbackInterpreter.fromRadioEvent(ev, tracksById[ev.trackId])
        }

        // Map mediaStoreId favorites to IndexedTrack IDs for LongTermTasteProfile
        val favoriteIndexedIds = candidates
            .filter { it.mediaStoreId in favoriteIds }
            .map { it.id }
            .toSet()

        val longTerm = ListenerTasteModel.buildLongTermProfile(
            events = structuredEvents,
            embeddings = embeddings,
            favoriteTrackIds = favoriteIndexedIds,
            tracksById = tracksById,
            nowMs = nowMs
        )
        val shortTerm = ListenerTasteModel.buildShortTermProfile(
            events = structuredEvents,
            embeddings = embeddings,
            nowMs = nowMs
        )
        val playCounts = events.groupingBy { it.trackId }.eachCount()

        val retrieved = MultiPoolCandidateRetriever.retrieveCandidates(
            seed = seed,
            catalogue = pool,
            embeddings = embeddings,
            longTerm = longTerm,
            shortTerm = shortTerm,
            favoriteMediaIds = favoriteIds,
            playCounts = playCounts,
            maxPerPool = maxOf(limit * 2, 40)
        )
        if (retrieved.isEmpty()) return emptyList()

        return HybridRecommendationEngine.rankAndSequence(
            seed = seed,
            candidates = retrieved,
            embeddings = embeddings,
            longTerm = longTerm,
            shortTerm = shortTerm,
            sessionPenalties = sessionPenalties,
            playCounts = playCounts,
            favoriteMediaIds = favoriteIds,
            config = config,
            limit = limit
        ).map { it.track }
    }

    fun applyEarlySkipPenalty(
        skippedTrack: IndexedTrack,
        allTracks: List<IndexedTrack>,
        embeddings: Map<Long, FloatArray>,
        currentPenalties: MutableMap<Long, Float>
    ) {
        currentPenalties[skippedTrack.id] = ((currentPenalties[skippedTrack.id] ?: 0f) + 0.85f).coerceAtMost(1.0f)
        val skippedVec = embeddings[skippedTrack.id]

        for (other in allTracks) {
            if (other.id == skippedTrack.id) continue
            val sameArtist = other.artistNorm.isNotBlank() && other.artistNorm == skippedTrack.artistNorm
            val closeEnergy = if (skippedTrack.energyProxy != null && other.energyProxy != null) {
                abs(skippedTrack.energyProxy - other.energyProxy) < 0.08f
            } else false
            val closeEmbedding = if (skippedVec != null && embeddings[other.id] != null) {
                cosineSimilarity(skippedVec, embeddings[other.id]!!) > 0.85f
            } else false

            if (sameArtist || closeEnergy || closeEmbedding) {
                currentPenalties[other.id] = ((currentPenalties[other.id] ?: 0f) + 0.35f).coerceAtMost(0.85f)
            }
        }
    }

    internal fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
        return AudioEmbeddingEngine.cosineSimilarity(a, b)
    }
}
