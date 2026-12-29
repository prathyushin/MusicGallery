package com.prathyushin.musicgallery.playback

import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.radio.HybridEndlessQueueEngine
import kotlin.math.abs

/**
 * Vibe-Locked Master Queue Conductor uniting Local library, Open Catalogs, YT Client,
 * and JioSaavn Brave-Shielded Sandbox into a single anti-whiplash queue with smooth DJ transitions.
 */
object VibeLockedMasterConductor {

    private const val MAX_SEED_ENERGY_DELTA = 0.26
    private const val MAX_STEP_ENERGY_DELTA = 0.24
    private const val MAX_SEED_BPM_DELTA = 32
    private const val MIN_CROSS_SOURCE_QUALITY_SCORE = 0.45

    fun isYtTrack(track: Track): Boolean {
        val uri = track.contentUri.orEmpty().trim()
        return uri.startsWith("ytclient://", ignoreCase = true) ||
            uri.startsWith("yt-sandbox://", ignoreCase = true) ||
            track.stableTrackKey?.startsWith("youtube_music:", ignoreCase = true) == true
    }

    fun isJioSaavnTrack(track: Track): Boolean {
        val uri = track.contentUri.orEmpty().trim()
        return uri.startsWith("jiosaavn://", ignoreCase = true) ||
            track.stableTrackKey?.startsWith("jiosaavn:", ignoreCase = true) == true
    }

    fun routeForTrack(track: Track): PlaybackRoute =
        if (isYtTrack(track) || isJioSaavnTrack(track)) PlaybackRoute.YOUTUBE_VISIBLE_PLAYER else PlaybackRoute.MEDIA3_NATIVE

    /**
     * Hard Anti-Whiplash Gate applied uniformly across Local, Open, YT, and JioSaavn candidates.
     * Prevents jarring transitions like High-Energy / Hype -> Sad Ballad or Ambient Sleep.
     */
    fun passesHardVibeGate(seed: Track, candidate: Track): Boolean {
        val seedVibe = HybridEndlessQueueEngine.classifyTrackVibe(seed)
        val candVibe = HybridEndlessQueueEngine.classifyTrackVibe(candidate)

        if (HybridEndlessQueueEngine.isHardMoodClash(seedVibe.cluster, candVibe.cluster)) {
            return false
        }

        val energyDiff = abs(candVibe.energy - seedVibe.energy)
        val bpmDiff = abs(candVibe.estimatedBpm - seedVibe.estimatedBpm)
        val sameCluster = seedVibe.cluster == candVibe.cluster
        val sameArtist = seed.artist.isNotBlank() &&
            seed.artist.equals(candidate.artist, ignoreCase = true)

        if (!sameCluster && !sameArtist) {
            if (energyDiff > MAX_SEED_ENERGY_DELTA) return false
            if (bpmDiff > MAX_SEED_BPM_DELTA) return false
        } else if (energyDiff > 0.34) {
            return false
        }

        return true
    }

    /**
     * Builds a single vibe-locked mixed queue from Local, Open Catalog, YT, and JioSaavn pools.
     * - Never forces a mismatched song into a high-energy session.
     * - Enforces hard anti-whiplash filtering across all 4 sources.
     * - Greedily orders tracks for smooth consecutive energy transitions.
     */
    fun buildVibeLockedMixedQueue(
        seed: Track,
        localPool: List<Track>,
        openPool: List<Track>,
        ytPool: List<Track>,
        jioSaavnPool: List<Track> = emptyList(),
        favoriteIds: Set<Long> = emptySet(),
        topArtistNames: List<String> = emptyList(),
        outputCategory: AudioOutputCategory = AudioOutputCategory.PHONE_SPEAKER,
        limit: Int = 24
    ): List<Track> {
        val seedVibe = HybridEndlessQueueEngine.classifyTrackVibe(seed)
        val seedLang = HybridEndlessQueueEngine.detectLanguageFamily(seed)
        val seedArtistLower = seed.artist.trim().lowercase()
        val topArtistsLower = topArtistNames.map { it.trim().lowercase() }.filter { it.isNotBlank() }.toSet()

        val seenKeys = HashSet<String>()
        seenKeys += seed.resolvedStableKey()
        val seenCompositions = HashSet<String>()
        HybridEndlessQueueEngine.canonicalCompositionKey(seed).takeIf { it.isNotBlank() }?.let {
            seenCompositions += it
        }

        data class ScoredCandidate(
            val track: Track,
            val sourceTag: String, // "LOCAL", "OPEN", "YT", "JIOSAAVN"
            val energy: Double,
            val score: Double
        )

        val seedSourceTag = when {
            isYtTrack(seed) -> "YT"
            isJioSaavnTrack(seed) -> "JIOSAAVN"
            HybridEndlessQueueEngine.isOnlineTrack(seed) -> "OPEN"
            else -> "LOCAL"
        }

        fun scorePool(pool: List<Track>, tag: String): List<ScoredCandidate> {
            val out = ArrayList<ScoredCandidate>()
            for (cand in pool) {
                if (HybridEndlessQueueEngine.isLiveRadioTrack(cand)) continue
                val key = cand.resolvedStableKey()
                if (key in seenKeys) continue
                val comp = HybridEndlessQueueEngine.canonicalCompositionKey(cand)
                if (comp.isNotBlank() && comp in seenCompositions) continue
                if (!passesHardVibeGate(seed, cand)) continue

                val candVibe = HybridEndlessQueueEngine.classifyTrackVibe(cand)
                val candLang = HybridEndlessQueueEngine.detectLanguageFamily(cand)
                val candArtistLower = cand.artist.trim().lowercase()

                var score = 0.0
                val energySim = (1.0 - abs(candVibe.energy - seedVibe.energy) / 0.40).coerceIn(0.0, 1.0)
                score += energySim * 0.55
                if (candVibe.cluster == seedVibe.cluster) score += 0.35

                if (seedLang != null && candLang != null) {
                    if (seedLang == candLang) score += 0.35 else score -= 0.18
                }

                if (seedArtistLower.isNotBlank() && candArtistLower.contains(seedArtistLower)) {
                    score += 0.25
                }
                if (cand.id in favoriteIds) score += 0.18
                if (candArtistLower in topArtistsLower) score += 0.14

                if (HybridEndlessQueueEngine.isDerivativeEdit(cand)) score -= 0.30
                score += SmartAudioOutputEngine.outputVibeAffinityBoost(cand, outputCategory)

                // Quality floor: cross-source inserts must genuinely match the vibe
                if (tag != seedSourceTag && tag != "YT" && tag != "JIOSAAVN" && score < MIN_CROSS_SOURCE_QUALITY_SCORE) {
                    continue
                }

                seenKeys += key
                if (comp.isNotBlank()) seenCompositions += comp
                out += ScoredCandidate(cand, tag, candVibe.energy, score)
            }
            return out.sortedByDescending { it.score }
        }

        val localScored = scorePool(localPool, "LOCAL").toMutableList()
        val openScored = scorePool(openPool, "OPEN").toMutableList()
        val ytScored = scorePool(ytPool, "YT").toMutableList()
        val jioSaavnScored = scorePool(jioSaavnPool, "JIOSAAVN").toMutableList()

        val result = ArrayList<Track>(limit.coerceAtLeast(1))
        result += seed

        var lastEnergy = seedVibe.energy
        var lastSource = seedSourceTag

        val allPools = listOf(localScored, openScored, ytScored, jioSaavnScored)
        while (result.size < limit && allPools.any { it.isNotEmpty() }) {
            val candidates = allPools.mapNotNull { pool ->
                val smoothIdx = pool.indexOfFirst { abs(it.energy - lastEnergy) <= MAX_STEP_ENERGY_DELTA }
                val idx = if (smoothIdx >= 0) smoothIdx else 0
                pool.getOrNull(idx)?.let { cand -> Triple(pool, idx, cand) }
            }
            if (candidates.isEmpty()) break

            val chosen = candidates.maxByOrNull { (_, _, cand) ->
                val smoothBonus = if (abs(cand.energy - lastEnergy) <= MAX_STEP_ENERGY_DELTA) 0.15 else -0.25
                val varietyBonus = if (cand.sourceTag != lastSource) 0.12 else 0.0
                cand.score + smoothBonus + varietyBonus
            } ?: break

            chosen.first.removeAt(chosen.second)
            result += chosen.third.track
            lastEnergy = chosen.third.energy
            lastSource = chosen.third.sourceTag
        }

        return result
    }
}
