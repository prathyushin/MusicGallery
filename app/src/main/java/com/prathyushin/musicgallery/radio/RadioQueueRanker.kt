package com.prathyushin.musicgallery.radio

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sqrt

object RadioQueueRanker {
    private const val DECAY_HALF_LIFE_DAYS = 14.0
    private const val MS_PER_DAY = 86_400_000.0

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

        val seedVec = embeddings[seed.id]
        val eventBoostByTrack = computeTimeDecayedEngagement(
            events = events,
            nowMs = nowMs,
            includeSkips = config.skipLearningEnabled
        )
        val playCounts = events.groupingBy { it.trackId }.eachCount()

        val mode = config.radioMode
        val scored = pool.map { candidate ->
            val candVec = embeddings[candidate.id]
            val simScore = if (seedVec != null && candVec != null && seedVec.size == candVec.size) {
                val cosine = cosineSimilarity(seedVec, candVec).coerceIn(-1f, 1f)
                val normalizedCosine = (cosine + 1f) / 2f
                mode.acousticWeight * normalizedCosine + mode.metadataWeight * fallbackSimilarity(seed, candidate)
            } else {
                fallbackSimilarity(seed, candidate)
            }

            val historyBoost = (eventBoostByTrack[candidate.id] ?: 0f).coerceIn(-0.4f, 0.35f)
            val plays = playCounts[candidate.id] ?: 0
            val discoveryBonus = when {
                mode.discoveryBoost <= 0f -> 0f
                plays == 0 -> mode.discoveryBoost
                plays == 1 -> mode.discoveryBoost * 0.5f
                plays >= 6 -> -mode.discoveryBoost * 0.35f
                else -> 0f
            }
            val sessionPenalty = if (config.skipLearningEnabled) {
                (sessionPenalties[candidate.id] ?: 0f).coerceIn(0f, 1f)
            } else {
                0f
            }
            val artistFocusBonus = if (
                mode == RadioEngineMode.ARTIST_DEEP_DIVE &&
                seed.artistNorm.isNotBlank() &&
                candidate.artistNorm == seed.artistNorm
            ) 0.18f else 0f
            val favoriteBonus = if (mode.discoveryBoost < 0.15f && candidate.mediaStoreId in favoriteIds) 0.08f else 0f
            val totalScore = simScore + historyBoost + discoveryBonus + artistFocusBonus + favoriteBonus - sessionPenalty
            candidate to totalScore
        }.sortedByDescending { it.second }

        val diverse = enforceArtistDiversity(
            seed = seed,
            ranked = scored,
            limit = limit,
            windowSize = config.artistDiversityWindow.coerceIn(1, 10)
        )
        return if (config.smoothEnergyTransitions && diverse.size > 4) {
            smoothEnergyTransitions(seed, diverse)
        } else {
            diverse
        }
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

    private fun smoothEnergyTransitions(
        seed: IndexedTrack,
        queue: List<IndexedTrack>
    ): List<IndexedTrack> {
        // Keep the top 2 strongest matches anchored first, then chain remaining tracks by nearest energy/loudness
        val anchorCount = 2.coerceAtMost(queue.size)
        val result = queue.take(anchorCount).toMutableList()
        val remaining = queue.drop(anchorCount).toMutableList()
        var current = result.lastOrNull() ?: seed

        while (remaining.isNotEmpty()) {
            val curEnergy = current.energyProxy ?: 0.5f
            val curRms = current.rmsDb ?: -13f
            var bestIdx = 0
            var bestDist = Float.MAX_VALUE
            // Look ahead within the next 6 candidates so overall rank relevance stays high
            val lookahead = remaining.size.coerceAtMost(6)
            for (i in 0 until lookahead) {
                val cand = remaining[i]
                val eDiff = abs((cand.energyProxy ?: 0.5f) - curEnergy)
                val rDiff = abs((cand.rmsDb ?: -13f) - curRms) / 30f
                val dist = eDiff * 0.7f + rDiff * 0.3f + (i * 0.03f)
                if (dist < bestDist) {
                    bestDist = dist
                    bestIdx = i
                }
            }
            val next = remaining.removeAt(bestIdx)
            result += next
            current = next
        }
        return result
    }

    private fun fallbackSimilarity(seed: IndexedTrack, candidate: IndexedTrack): Float {
        var score = 0f
        if (seed.artistNorm.isNotBlank() && seed.artistNorm == candidate.artistNorm) {
            score += 0.25f
        }
        if (seed.albumNorm.isNotBlank() && seed.albumNorm == candidate.albumNorm) {
            score += 0.15f
        }
        val maxDur = maxOf(seed.durationMs, candidate.durationMs).coerceAtLeast(1L).toFloat()
        val durCloseness = 1f - (abs(seed.durationMs - candidate.durationMs) / maxDur).coerceIn(0f, 1f)
        score += 0.25f * durCloseness

        if (seed.energyProxy != null && candidate.energyProxy != null) {
            val energyCloseness = 1f - abs(seed.energyProxy - candidate.energyProxy).coerceIn(0f, 1f)
            score += 0.20f * energyCloseness
        } else {
            score += 0.10f
        }

        if (seed.rmsDb != null && candidate.rmsDb != null) {
            val rmsCloseness = 1f - (abs(seed.rmsDb - candidate.rmsDb) / 30f).coerceIn(0f, 1f)
            score += 0.15f * rmsCloseness
        } else {
            score += 0.075f
        }
        return score
    }

    private fun computeTimeDecayedEngagement(
        events: List<PlaybackEventRecord>,
        nowMs: Long,
        includeSkips: Boolean
    ): Map<Long, Float> {
        val scores = mutableMapOf<Long, Float>()
        for (event in events) {
            if (!includeSkips && event.eventType == RadioEventType.EARLY_SKIP) continue
            val ageDays = ((nowMs - event.ts).coerceAtLeast(0L) / MS_PER_DAY)
            val decay = exp(-ageDays / DECAY_HALF_LIFE_DAYS).toFloat()
            val baseWeight = when (event.eventType) {
                RadioEventType.COMPLETE -> 0.12f
                RadioEventType.REPEAT -> 0.18f
                RadioEventType.QUEUE_ADD -> 0.10f
                RadioEventType.EARLY_SKIP -> -0.20f
            }
            scores[event.trackId] = (scores[event.trackId] ?: 0f) + (baseWeight * decay)
        }
        return scores
    }

    private fun enforceArtistDiversity(
        seed: IndexedTrack,
        ranked: List<Pair<IndexedTrack, Float>>,
        limit: Int,
        windowSize: Int
    ): List<IndexedTrack> {
        if (windowSize <= 1) return ranked.take(limit).map { it.first }
        val remaining = ranked.map { it.first }.toMutableList()
        val result = mutableListOf<IndexedTrack>()
        val recentArtists = ArrayDeque<String>()
        if (seed.artistNorm.isNotBlank()) {
            recentArtists.addLast(seed.artistNorm)
        }

        while (result.size < limit && remaining.isNotEmpty()) {
            val idx = remaining.indexOfFirst { track ->
                track.artistNorm.isBlank() || track.artistNorm !in recentArtists
            }
            val chosen = if (idx >= 0) remaining.removeAt(idx) else remaining.removeAt(0)
            result += chosen
            if (chosen.artistNorm.isNotBlank()) {
                recentArtists.addLast(chosen.artistNorm)
                while (recentArtists.size >= windowSize) {
                    recentArtists.removeFirst()
                }
            }
        }
        return result
    }

    internal fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
        var dot = 0.0
        var normA = 0.0
        var normB = 0.0
        for (i in a.indices) {
            dot += a[i] * b[i]
            normA += a[i] * a[i]
            normB += b[i] * b[i]
        }
        val denom = sqrt(normA) * sqrt(normB)
        return if (denom > 1e-8) (dot / denom).toFloat() else 0f
    }
}
