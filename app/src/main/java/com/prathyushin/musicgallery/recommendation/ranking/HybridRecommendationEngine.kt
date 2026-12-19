package com.prathyushin.musicgallery.recommendation.ranking

import com.prathyushin.musicgallery.radio.AlgorithmConfig
import com.prathyushin.musicgallery.radio.IndexedTrack
import com.prathyushin.musicgallery.radio.RadioEngineMode
import com.prathyushin.musicgallery.recommendation.intelligence.AudioEmbeddingEngine
import com.prathyushin.musicgallery.recommendation.listener.ListenerTasteModel
import com.prathyushin.musicgallery.recommendation.listener.LongTermTasteProfile
import com.prathyushin.musicgallery.recommendation.listener.ShortTermTasteProfile
import com.prathyushin.musicgallery.recommendation.policy.RecommendationPolicy
import kotlin.math.abs
import kotlin.math.pow

enum class CandidatePool {
    ACOUSTIC_SIMILAR,
    SESSION_SEQUENTIAL,
    MULTI_INTEREST_CLUSTER,
    FAMILIAR_FAVORITES,
    DISCOVERY_UNFAMILIAR
}

data class RetrievedCandidate(
    val track: IndexedTrack,
    val pools: Set<CandidatePool>,
    val retrievalScore: Float
)

data class RankedRecommendation(
    val track: IndexedTrack,
    val finalScore: Float,
    val sourcePools: Set<CandidatePool>
)

/**
 * Multi-pool candidate retriever (Stage 1), strictly separated from final ranking (Stage 2)
 * so retrieval recall and ranking precision can be tested independently (Spec Sections 2 & 8).
 */
object MultiPoolCandidateRetriever {

    fun retrieveCandidates(
        seed: IndexedTrack?,
        catalogue: List<IndexedTrack>,
        embeddings: Map<Long, FloatArray>,
        longTerm: LongTermTasteProfile,
        shortTerm: ShortTermTasteProfile,
        favoriteMediaIds: Set<Long> = emptySet(),
        playCounts: Map<Long, Int> = emptyMap(),
        maxPerPool: Int = 40
    ): List<RetrievedCandidate> {
        val eligible = catalogue.filter { cand ->
            RecommendationPolicy.isDurationEligible(cand.durationMs, durationIsVerified = true) &&
                (seed == null || (cand.id != seed.id && cand.contentKey != seed.contentKey))
        }
        if (eligible.isEmpty()) return emptyList()

        val poolMap = linkedMapOf<Long, MutableSet<CandidatePool>>()
        val scoreMap = mutableMapOf<Long, Float>()
        val trackById = eligible.associateBy { it.id }

        fun addPool(pool: CandidatePool, items: List<Pair<IndexedTrack, Float>>) {
            items.sortedByDescending { it.second }.take(maxPerPool).forEach { (track, sc) ->
                poolMap.getOrPut(track.id) { linkedSetOf() }.add(pool)
                val prev = scoreMap[track.id] ?: Float.NEGATIVE_INFINITY
                if (sc > prev) scoreMap[track.id] = sc
            }
        }

        // Pool 1: Acoustic similarity to seed
        val seedVec = seed?.let { embeddings[it.id] }
        if (seed != null) {
            addPool(
                CandidatePool.ACOUSTIC_SIMILAR,
                eligible.map { cand ->
                    val vec = embeddings[cand.id]
                    val sim = if (seedVec != null && vec != null && seedVec.size == vec.size) {
                        (AudioEmbeddingEngine.cosineSimilarity(seedVec, vec) + 1f) / 2f
                    } else {
                        fallbackAcousticScore(seed, cand)
                    }
                    cand to sim
                }
            )
        }

        // Pool 2: Session-sequential next-track prediction
        val predictedNext = ListenerTasteModel.predictNextEmbedding(shortTerm, longTerm, seedVec)
        if (predictedNext != null) {
            addPool(
                CandidatePool.SESSION_SEQUENTIAL,
                eligible.mapNotNull { cand ->
                    val vec = embeddings[cand.id] ?: return@mapNotNull null
                    if (vec.size != predictedNext.size) return@mapNotNull null
                    cand to ((AudioEmbeddingEngine.cosineSimilarity(predictedNext, vec) + 1f) / 2f)
                }
            )
        }

        // Pool 3: Active Multi-Interest cluster match
        val activeCluster = ListenerTasteModel.selectActiveCluster(shortTerm.sequenceVector ?: seedVec, longTerm)
        if (activeCluster != null) {
            addPool(
                CandidatePool.MULTI_INTEREST_CLUSTER,
                eligible.mapNotNull { cand ->
                    val vec = embeddings[cand.id]
                    val sim = when {
                        vec != null && vec.size == activeCluster.centroid.size ->
                            (AudioEmbeddingEngine.cosineSimilarity(activeCluster.centroid, vec) + 1f) / 2f
                        cand.artistNorm.isNotBlank() && cand.artistNorm in activeCluster.topArtists -> 0.78f
                        else -> null
                    }
                    sim?.let { cand to it }
                }
            )
        }

        // Pool 4: Familiar previously enjoyed / favorited tracks
        addPool(
            CandidatePool.FAMILIAR_FAVORITES,
            eligible.mapNotNull { cand ->
                val aff = longTerm.trackAffinity[cand.id] ?: 0f
                val fav = if (cand.mediaStoreId in favoriteMediaIds) 0.5f else 0f
                val total = aff + fav
                if (total > 0.1f) cand to total else null
            }
        )

        // Pool 5: Discovery — unfamiliar/low-play artists with acoustic or cluster relevance
        addPool(
            CandidatePool.DISCOVERY_UNFAMILIAR,
            eligible.mapNotNull { cand ->
                val plays = playCounts[cand.id] ?: 0
                if (plays > 1) return@mapNotNull null
                val artistAff = longTerm.artistAffinity[cand.artistNorm] ?: 0f
                val unfamiliarBonus = if (artistAff <= 0.1f) 0.30f else 0.12f
                val targetVec = predictedNext ?: seedVec
                val vec = embeddings[cand.id]
                val contentSim = if (targetVec != null && vec != null && targetVec.size == vec.size) {
                    (AudioEmbeddingEngine.cosineSimilarity(targetVec, vec) + 1f) / 2f
                } else {
                    0.50f
                }
                cand to (contentSim * 0.70f + unfamiliarBonus)
            }
        )

        return poolMap.entries.mapNotNull { (id, pools) ->
            val track = trackById[id] ?: return@mapNotNull null
            RetrievedCandidate(track = track, pools = pools, retrievalScore = scoreMap[id] ?: 0f)
        }
    }

    private fun fallbackAcousticScore(seed: IndexedTrack, cand: IndexedTrack): Float {
        var score = 0f
        if (seed.artistNorm.isNotBlank() && seed.artistNorm == cand.artistNorm) score += 0.25f
        if (seed.albumNorm.isNotBlank() && seed.albumNorm == cand.albumNorm) score += 0.15f
        if (seed.energyProxy != null && cand.energyProxy != null) {
            score += 0.35f * (1f - abs(seed.energyProxy - cand.energyProxy).coerceIn(0f, 1f))
        } else {
            score += 0.175f
        }
        if (seed.rmsDb != null && cand.rmsDb != null) {
            score += 0.25f * (1f - (abs(seed.rmsDb - cand.rmsDb) / 30f).coerceIn(0f, 1f))
        } else {
            score += 0.125f
        }
        return score
    }
}

/**
 * Multi-stage Hybrid Ranking & Queue Sequence Optimizer (Spec Sections 9 & 10).
 *
 * Implements:
 * - Multi-feature relevance scoring (acoustic, session, interest cluster, historical, discovery, quality)
 * - Queue Sequence Objective: Q(π) = Σ γ^(k-1) R(u, π_k) + α Σ T(π_{k-1}, π_k) - β Σ D(π_k)
 * - Controlled discovery balance & artist diversity window
 */
object HybridRecommendationEngine {

    fun rankAndSequence(
        seed: IndexedTrack?,
        candidates: List<RetrievedCandidate>,
        embeddings: Map<Long, FloatArray>,
        longTerm: LongTermTasteProfile,
        shortTerm: ShortTermTasteProfile,
        sessionPenalties: Map<Long, Float> = emptyMap(),
        playCounts: Map<Long, Int> = emptyMap(),
        favoriteMediaIds: Set<Long> = emptySet(),
        config: AlgorithmConfig = AlgorithmConfig(),
        limit: Int = 30
    ): List<RankedRecommendation> {
        if (candidates.isEmpty() || limit <= 0) return emptyList()

        val mode = config.radioMode
        val seedVec = seed?.let { embeddings[it.id] }
        val predictedNext = ListenerTasteModel.predictNextEmbedding(shortTerm, longTerm, seedVec)
        val activeCluster = ListenerTasteModel.selectActiveCluster(shortTerm.sequenceVector ?: seedVec, longTerm)

        val scored = candidates.map { item ->
            val cand = item.track
            val candVec = embeddings[cand.id]

            // 1. Acoustic relevance
            val acousticRel = if (seedVec != null && candVec != null && seedVec.size == candVec.size) {
                (AudioEmbeddingEngine.cosineSimilarity(seedVec, candVec) + 1f) / 2f
            } else {
                item.retrievalScore.coerceIn(0f, 1f)
            }

            // 2. Session relevance
            val sessionRel = if (predictedNext != null && candVec != null && predictedNext.size == candVec.size) {
                (AudioEmbeddingEngine.cosineSimilarity(predictedNext, candVec) + 1f) / 2f
            } else {
                acousticRel
            }

            // 3. Multi-interest cluster match
            val clusterRel = when {
                activeCluster != null && candVec != null && candVec.size == activeCluster.centroid.size ->
                    (AudioEmbeddingEngine.cosineSimilarity(activeCluster.centroid, candVec) + 1f) / 2f
                activeCluster != null && cand.artistNorm in activeCluster.topArtists -> 0.75f
                else -> 0.50f
            }

            // 4. Historical & behavioural relevance
            val histTrack = (longTerm.trackAffinity[cand.id] ?: 0f).coerceIn(-0.4f, 0.35f)
            val histArtist = ((longTerm.artistAffinity[cand.artistNorm] ?: 0f) * 0.15f).coerceIn(-0.15f, 0.20f)
            val favoriteBonus = if (mode.discoveryBoost < 0.15f && cand.mediaStoreId in favoriteMediaIds) 0.08f else 0f

            // 5. Discovery relevance (controlled exploration of unfamiliar tracks/artists)
            val plays = playCounts[cand.id] ?: 0
            val discoveryBonus = when {
                mode.discoveryBoost <= 0f -> 0f
                plays == 0 -> mode.discoveryBoost
                plays == 1 -> mode.discoveryBoost * 0.5f
                plays >= 6 -> -mode.discoveryBoost * 0.35f
                else -> 0f
            }

            // 6. Session skip penalty & artist focus
            val skipPenalty = if (config.skipLearningEnabled) {
                val explicit = (sessionPenalties[cand.id] ?: 0f).coerceIn(0f, 1f)
                val recentSkip = if (cand.id in shortTerm.recentSkipTrackIds) 0.25f else 0f
                (explicit + recentSkip).coerceAtMost(1.0f)
            } else 0f

            val artistFocus = if (
                mode == RadioEngineMode.ARTIST_DEEP_DIVE &&
                seed != null &&
                seed.artistNorm.isNotBlank() &&
                cand.artistNorm == seed.artistNorm
            ) 0.18f else 0f

            // 7. Quality confidence (boost tracks with real extracted acoustic features)
            val qualityBonus = if (candVec != null && cand.energyProxy != null) 0.04f else 0f

            val relevance = (mode.acousticWeight * 0.55f * acousticRel) +
                (mode.acousticWeight * 0.45f * sessionRel) +
                (mode.metadataWeight * clusterRel) +
                histTrack + histArtist + favoriteBonus + discoveryBonus + artistFocus + qualityBonus - skipPenalty

            RankedRecommendation(
                track = cand,
                finalScore = relevance,
                sourcePools = item.pools
            )
        }.sortedByDescending { it.finalScore }

        return optimizeQueueSequence(
            seed = seed,
            ranked = scored,
            embeddings = embeddings,
            limit = limit,
            artistWindow = config.artistDiversityWindow.coerceIn(1, 10),
            smoothTransitions = config.smoothEnergyTransitions
        )
    }

    /**
     * Greedy beam optimizer for Q(π) = Σ γ^(k-1) R(u, π_k) + α Σ T(π_{k-1}, π_k) - β Σ D(π_k).
     */
    private fun optimizeQueueSequence(
        seed: IndexedTrack?,
        ranked: List<RankedRecommendation>,
        embeddings: Map<Long, FloatArray>,
        limit: Int,
        artistWindow: Int,
        smoothTransitions: Boolean
    ): List<RankedRecommendation> {
        val remaining = ranked.toMutableList()
        val chosen = ArrayList<RankedRecommendation>(limit.coerceAtMost(ranked.size))
        val recentArtists = ArrayDeque<String>()
        if (seed != null && seed.artistNorm.isNotBlank()) recentArtists.addLast(seed.artistNorm)

        val gamma = 0.96
        val alpha = if (smoothTransitions) 0.18f else 0.05f
        val beta = 10.0f // Strictly avoid repeating an artist inside the diversity window when alternatives exist

        var prevTrack = seed
        var position = 0
        while (chosen.size < limit && remaining.isNotEmpty()) {
            val lookahead = remaining.size.coerceAtMost(16)
            val posDiscount = gamma.pow(position).toFloat()
            var bestIdx = 0
            var bestObjective = Float.NEGATIVE_INFINITY

            for (i in 0 until lookahead) {
                val cand = remaining[i]
                val rScore = posDiscount * cand.finalScore
                val tScore = if (prevTrack != null) {
                    transitionCompatibility(prevTrack, cand.track, embeddings)
                } else 0f
                val repPenalty = if (
                    artistWindow > 1 &&
                    cand.track.artistNorm.isNotBlank() &&
                    cand.track.artistNorm in recentArtists
                ) 1.0f else 0f

                val objective = rScore + alpha * tScore - beta * repPenalty
                if (objective > bestObjective) {
                    bestObjective = objective
                    bestIdx = i
                }
            }

            val picked = remaining.removeAt(bestIdx)
            chosen.add(picked)
            prevTrack = picked.track
            if (picked.track.artistNorm.isNotBlank()) {
                recentArtists.addLast(picked.track.artistNorm)
                while (recentArtists.size >= artistWindow) recentArtists.removeFirst()
            }
            position++
        }
        return chosen
    }

    private fun transitionCompatibility(
        prev: IndexedTrack,
        next: IndexedTrack,
        embeddings: Map<Long, FloatArray>
    ): Float {
        val prevVec = embeddings[prev.id]
        val nextVec = embeddings[next.id]
        val embSim = if (prevVec != null && nextVec != null && prevVec.size == nextVec.size) {
            (AudioEmbeddingEngine.cosineSimilarity(prevVec, nextVec) + 1f) / 2f
        } else 0.5f

        val energySmooth = if (prev.energyProxy != null && next.energyProxy != null) {
            1f - abs(prev.energyProxy - next.energyProxy).coerceIn(0f, 1f)
        } else 0.5f

        val rmsSmooth = if (prev.rmsDb != null && next.rmsDb != null) {
            1f - (abs(prev.rmsDb - next.rmsDb) / 30f).coerceIn(0f, 1f)
        } else 0.5f

        return 0.50f * embSim + 0.30f * energySmooth + 0.20f * rmsSmooth
    }
}
