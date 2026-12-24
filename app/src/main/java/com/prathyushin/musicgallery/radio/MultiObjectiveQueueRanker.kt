package com.prathyushin.musicgallery.radio

import kotlin.math.abs

/**
 * Predictive-coding Radio Tuner dial (Cheung et al. uncertainty-surprise corridor).
 */
enum class RadioTunerMode(val tau: Float, val label: String, val subtitle: String) {
    FAMILIAR(-1f, "Familiar", "Comfort favorites you already love"),
    BLEND(0f, "Blend", "Two favorites, then one smoothly bridged discovery"),
    DISCOVERY(1f, "Discovery", "Fresh finds anchored by a familiar track every few songs")
}

data class RankerCandidate(
    val trackId: String,
    val artistKey: String,
    val albumKey: String,
    val embeddingInt8: ByteArray?,
    val bpm: Float?,
    val camelotKey: Int?, // 0..23 (0..11 = 1A..12A, 12..23 = 1B..12B)
    val userAffinityEma: Float, // [-1, +1.5]
    val delightScore: Float,    // [0, 1] from explicit likes, chorus seek-backs, queue adds
    val isFamiliar: Boolean,
    val lastPlayedMs: Long,
    val snoozedUntilMs: Long = 0L,
    val tasteExcluded: Boolean = false,
    val sourceArm: StrategyArm = StrategyArm.COMFORT_FAVORITES,
    val canonicalKey: String = ""
)

data class RankedQueueItem(
    val candidate: RankerCandidate,
    val baseScore: Float,
    val finalScore: Float,
    val rationale: String
)

/**
 * Multi-Objective RadioQueueRanker implementing:
 * - Separate Engagement (`u_complete`) vs Satisfaction (`s_delight`) scoring
 * - Session sonic centroid similarity (`sim_sonic`) steering away from recently skipped tracks
 * - Harmonic & tempo compatibility (`compat_harmonic`: BPM within ±12% & Camelot distance <= 1)
 * - Predictive-coding uncertainty-surprise modulation (`M_surprise` via Radio Tuner dial)
 * - 4-dimension multiplicative MMR diversity demotion over an 8-track sliding window
 */
object MultiObjectiveQueueRanker {
    const val MMR_WINDOW_SIZE = 8
    const val SAME_DAY_MS = 24L * 60L * 60L * 1000L

    // Tunable hyperparameters from architecture spec
    const val W_COMPLETE = 0.30f
    const val W_DELIGHT = 0.24f
    const val W_SONIC = 0.22f
    const val W_HARMONIC = 0.12f
    const val W_SURPRISE = 0.12f

    // 4-dimension multiplicative MMR weights
    const val MMR_W_ARTIST = 0.85f
    const val MMR_W_ALBUM = 0.65f
    const val MMR_W_SONIC_CLONE = 0.35f
    const val MMR_W_SAME_DAY = 0.70f

    /**
     * Camelot wheel distance (0..6). Keys 0..11 are minor (1A..12A), 12..23 are major (1B..12B).
     * Distance <= 1 means exact match, ±1 hour on the same ring, or relative major/minor switch.
     */
    fun camelotDistance(keyA: Int?, keyB: Int?): Int {
        if (keyA == null || keyB == null) return 6
        val a = ((keyA % 24) + 24) % 24
        val b = ((keyB % 24) + 24) % 24
        val ringA = a / 12
        val ringB = b / 12
        val hourA = a % 12
        val hourB = b % 12
        val rawHourDiff = abs(hourA - hourB)
        val hourDist = minOf(rawHourDiff, 12 - rawHourDiff)
        return hourDist + if (ringA == ringB) 0 else 1
    }

    fun harmonicCompatibility(
        bpmA: Float?,
        keyA: Int?,
        bpmB: Float?,
        keyB: Int?
    ): Float {
        var score = 0f
        if (bpmA != null && bpmB != null && bpmA > 0f && bpmB > 0f) {
            val ratioDiff = abs(bpmA - bpmB) / bpmB
            if (ratioDiff <= 0.12f) {
                score += 0.55f * (1f - (ratioDiff / 0.12f))
            }
        }
        val keyDist = camelotDistance(keyA, keyB)
        if (keyDist <= 1) {
            score += if (keyDist == 0) 0.45f else 0.32f
        }
        return score.coerceIn(0f, 1f)
    }

    /**
     * Operationalizes Cheung et al. asymmetric sweet spots based on Radio Tuner mode and slot index:
     * - FAMILIAR: rewards comfort anchors
     * - BLEND: alternates 2 familiar + 1 sonically bridged unfamiliar (Sweet Spot 1)
     * - DISCOVERY: rewards discoveries while inserting a comfort anchor every 4th slot (Sweet Spot 2)
     */
    fun surpriseModulation(
        isFamiliar: Boolean,
        mode: RadioTunerMode,
        slotIndex: Int
    ): Float = when (mode) {
        RadioTunerMode.FAMILIAR -> if (isFamiliar) 1.0f else 0.15f
        RadioTunerMode.BLEND -> {
            val wantsDiscovery = (slotIndex % 3) == 2
            if (wantsDiscovery) {
                if (!isFamiliar) 1.0f else 0.35f
            } else {
                if (isFamiliar) 0.95f else 0.30f
            }
        }
        RadioTunerMode.DISCOVERY -> {
            val wantsAnchor = (slotIndex % 4) == 3
            if (wantsAnchor) {
                if (isFamiliar) 1.0f else 0.25f
            } else {
                if (!isFamiliar) 1.0f else 0.25f
            }
        }
    }

    /**
     * Instagram-style 4-dimension multiplicative MMR penalty factor in [0.01, 1.0].
     */
    fun mmrMultiplier(
        candidate: RankerCandidate,
        recentWindow: List<RankerCandidate>,
        nowMs: Long
    ): Float {
        var maxArtistSim = 0f
        var maxAlbumSim = 0f
        var maxCloneSim = 0f
        var maxSameDaySim = 0f

        val windowSize = recentWindow.size
        recentWindow.forEachIndexed { idx, recent ->
            val distanceFromLatest = windowSize - idx // 1 = most recent
            if (candidate.artistKey.isNotBlank() && candidate.artistKey == recent.artistKey && distanceFromLatest <= 5) {
                val decay = (6 - distanceFromLatest) / 5f
                if (decay > maxArtistSim) maxArtistSim = decay
            }
            if (candidate.albumKey.isNotBlank() && candidate.albumKey == recent.albumKey) {
                val decay = (MMR_WINDOW_SIZE + 1 - distanceFromLatest).coerceAtLeast(1) / MMR_WINDOW_SIZE.toFloat()
                if (decay > maxAlbumSim) maxAlbumSim = decay
            }
            if (candidate.embeddingInt8 != null && recent.embeddingInt8 != null) {
                val cos = Int8VectorQuantizer.cosineSimilarity(candidate.embeddingInt8, recent.embeddingInt8)
                if (cos > 0.92f) {
                    val excess = ((cos - 0.92f) / 0.08f).coerceIn(0f, 1f)
                    if (excess > maxCloneSim) maxCloneSim = excess
                }
            }
        }

        if (candidate.lastPlayedMs > 0L && (nowMs - candidate.lastPlayedMs) in 0L until SAME_DAY_MS) {
            val recency = 1f - ((nowMs - candidate.lastPlayedMs).toFloat() / SAME_DAY_MS.toFloat())
            maxSameDaySim = recency.coerceIn(0f, 1f)
        }

        val factor = (1f - MMR_W_ARTIST * maxArtistSim) *
            (1f - MMR_W_ALBUM * maxAlbumSim) *
            (1f - MMR_W_SONIC_CLONE * maxCloneSim) *
            (1f - MMR_W_SAME_DAY * maxSameDaySim)

        return factor.coerceIn(0.01f, 1.0f)
    }

    fun rankQueue(
        candidates: List<RankerCandidate>,
        sessionCentroidInt8: ByteArray?,
        skippedCentroidInt8: ByteArray? = null,
        recentHistory: List<RankerCandidate> = emptyList(),
        tunerMode: RadioTunerMode = RadioTunerMode.BLEND,
        nowMs: Long = System.currentTimeMillis(),
        limit: Int = 30
    ): List<RankedQueueItem> {
        if (candidates.isEmpty() || limit <= 0) return emptyList()

        // Filter out actively snoozed tracks (SDT Autonomy) and unify spelling duplicates by canonicalKey
        val recentCanonicalKeys = recentHistory
            .mapNotNull { it.canonicalKey.takeIf(String::isNotBlank) }
            .toSet()
        val eligible = candidates
            .filter { it.snoozedUntilMs <= nowMs }
            .filterNot { it.canonicalKey.isNotBlank() && it.canonicalKey in recentCanonicalKeys }
            .distinctBy { it.canonicalKey.ifBlank { it.trackId } }
            .toMutableList()

        val selected = mutableListOf<RankedQueueItem>()
        val window = recentHistory.takeLast(MMR_WINDOW_SIZE).toMutableList()

        for (slot in 0 until minOf(limit, eligible.size)) {
            val prevTrack = window.lastOrNull()
            var bestIdx = -1
            var bestFinal = Float.NEGATIVE_INFINITY
            var bestBase = 0f
            var bestHarmonic = 0f

            for (i in eligible.indices) {
                val c = eligible[i]
                val uComplete = ((c.userAffinityEma + 1f) / 2.5f).coerceIn(0f, 1f)
                val sDelight = c.delightScore.coerceIn(0f, 1f)

                val posSonic = if (c.embeddingInt8 != null && sessionCentroidInt8 != null) {
                    ((Int8VectorQuantizer.cosineSimilarity(c.embeddingInt8, sessionCentroidInt8) + 1f) * 0.5f)
                } else 0.5f

                val skipRepulsion = if (c.embeddingInt8 != null && skippedCentroidInt8 != null) {
                    val simSkip = Int8VectorQuantizer.cosineSimilarity(c.embeddingInt8, skippedCentroidInt8)
                    if (simSkip > 0.80f) (simSkip - 0.80f) * 1.5f else 0f
                } else 0f

                val simSonic = (posSonic - skipRepulsion).coerceIn(0f, 1f)
                val harmonic = harmonicCompatibility(c.bpm, c.camelotKey, prevTrack?.bpm, prevTrack?.camelotKey)
                val surprise = surpriseModulation(c.isFamiliar, tunerMode, slot)

                val base = (W_COMPLETE * uComplete) +
                    (W_DELIGHT * sDelight) +
                    (W_SONIC * simSonic) +
                    (W_HARMONIC * harmonic) +
                    (W_SURPRISE * surprise)

                val mmr = mmrMultiplier(c, window, nowMs)
                val finalScore = base * mmr

                if (finalScore > bestFinal) {
                    bestFinal = finalScore
                    bestBase = base
                    bestHarmonic = harmonic
                    bestIdx = i
                }
            }

            if (bestIdx < 0) break
            val winner = eligible.removeAt(bestIdx)
            val rationale = buildRationale(winner, bestHarmonic, tunerMode)
            selected += RankedQueueItem(
                candidate = winner,
                baseScore = bestBase,
                finalScore = bestFinal,
                rationale = rationale
            )
            window.add(winner)
            if (window.size > MMR_WINDOW_SIZE) window.removeAt(0)
        }

        return selected
    }

    private fun buildRationale(
        winner: RankerCandidate,
        harmonicScore: Float,
        mode: RadioTunerMode
    ): String = when {
        harmonicScore >= 0.70f -> "Smooth tempo & key transition"
        winner.delightScore >= 0.65f -> "A favorite you replay often"
        !winner.isFamiliar && mode != RadioTunerMode.FAMILIAR -> "Fresh discovery bridged to your vibe"
        else -> winner.sourceArm.displayLabel
    }
}
