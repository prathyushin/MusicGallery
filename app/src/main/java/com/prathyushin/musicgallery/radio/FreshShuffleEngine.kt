package com.prathyushin.musicgallery.radio

import kotlin.math.ln
import kotlin.random.Random

/**
 * Spotify Engineering's November 2025 "Fewer Repeats" Fresh Shuffle engine.
 *
 * Generates 16 independent Fisher-Yates random permutations of the user's chosen playlist/library,
 * penalizes each sequence by `sum_{k=0}^{L-1} recencyPenalty(track_k) / log2(k + 2)` whenever
 * tracks played across the app in the past 72 hours appear early, and selects the freshest
 * permutation. Strictly stays 100% inside the chosen playlist/library (zero silent injections).
 */
enum class ShuffleAlgorithmMode {
    FRESH_SHUFFLE,
    PURE_RANDOM
}

object FreshShuffleEngine {
    const val CANDIDATE_PERMUTATIONS = 16
    const val RECENCY_WINDOW_MS = 72L * 60L * 60L * 1000L

    fun <T> shuffle(
        items: List<T>,
        trackIdSelector: (T) -> String,
        lastPlayedByTrackId: Map<String, Long>,
        nowMs: Long = System.currentTimeMillis(),
        mode: ShuffleAlgorithmMode = ShuffleAlgorithmMode.FRESH_SHUFFLE,
        pinnedFirstIndex: Int? = null,
        random: Random = Random.Default
    ): List<T> {
        if (items.size <= 1) return items

        val pinnedItem = pinnedFirstIndex?.takeIf { it in items.indices }?.let { items[it] }
        val pool = if (pinnedFirstIndex != null && pinnedFirstIndex in items.indices) {
            items.filterIndexed { idx, _ -> idx != pinnedFirstIndex }
        } else {
            items
        }
        if (pool.size <= 1) return if (pinnedItem != null) listOf(pinnedItem) + pool else pool

        if (mode == ShuffleAlgorithmMode.PURE_RANDOM) {
            val shuffled = fisherYates(pool, random)
            return if (pinnedItem != null) listOf(pinnedItem) + shuffled else shuffled
        }

        var bestPermutation: List<T> = pool
        var lowestPenalty = Double.POSITIVE_INFINITY

        repeat(CANDIDATE_PERMUTATIONS) {
            val candidate = fisherYates(pool, random)
            val penalty = scoreRecencyPenalty(candidate, trackIdSelector, lastPlayedByTrackId, nowMs)
            if (penalty < lowestPenalty) {
                lowestPenalty = penalty
                bestPermutation = candidate
            }
        }

        return if (pinnedItem != null) listOf(pinnedItem) + bestPermutation else bestPermutation
    }

    internal fun <T> scoreRecencyPenalty(
        sequence: List<T>,
        trackIdSelector: (T) -> String,
        lastPlayedByTrackId: Map<String, Long>,
        nowMs: Long
    ): Double {
        var penalty = 0.0
        val ln2 = ln(2.0)
        for (k in sequence.indices) {
            val lastPlayed = lastPlayedByTrackId[trackIdSelector(sequence[k])] ?: continue
            val ageMs = (nowMs - lastPlayed).coerceAtLeast(0L)
            if (ageMs < RECENCY_WINDOW_MS) {
                // Smooth recency weight: 1.0 if just played, decaying to 0.0 at 72 hours
                val recencyWeight = 1.0 - (ageMs.toDouble() / RECENCY_WINDOW_MS.toDouble())
                val positionDiscount = ln((k + 2).toDouble()) / ln2
                penalty += recencyWeight / positionDiscount
            }
        }
        return penalty
    }

    private fun <T> fisherYates(source: List<T>, random: Random): List<T> {
        val list = source.toMutableList()
        for (i in list.lastIndex downTo 1) {
            val j = random.nextInt(i + 1)
            val tmp = list[i]
            list[i] = list[j]
            list[j] = tmp
        }
        return list
    }
}
