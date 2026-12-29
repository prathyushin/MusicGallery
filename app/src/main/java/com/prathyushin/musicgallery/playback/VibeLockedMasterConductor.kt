package com.prathyushin.musicgallery.playback

import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.radio.HybridEndlessQueueEngine
import kotlin.math.abs

/**
 * Vibe-Locked Master Queue Conductor uniting Local library, Open Catalogs, YT Client,
 * and JioSaavn Brave-Shielded Sandbox into a single anti-whiplash queue with smooth DJ transitions.
 */
object VibeLockedMasterConductor {

    private const val MAX_SEED_ENERGY_DELTA = 0.24
    private const val MAX_STEP_ENERGY_DELTA = 0.22
    private const val MAX_SEED_BPM_DELTA = 28
    private const val MIN_QUEUE_QUALITY_SCORE = 0.48
    private const val MIN_CROSS_SOURCE_QUALITY_SCORE = 0.62

    fun isYtTrack(track: Track): Boolean {
        val uri = track.contentUri.orEmpty().trim()
        return uri.startsWith("ytclient://", ignoreCase = true) ||
            uri.startsWith("yt-sandbox://", ignoreCase = true) ||
            track.stableTrackKey?.startsWith("youtube_music:", ignoreCase = true) == true
    }

    fun isJioSaavnTrack(track: Track): Boolean {
        val uri = track.contentUri.orEmpty().trim()
        val key = track.stableTrackKey.orEmpty()
        return uri.startsWith("jiosaavn://", ignoreCase = true) ||
            key.startsWith("jiosaavn:", ignoreCase = true) ||
            key.startsWith("open:jiosaavn:", ignoreCase = true)
    }

    fun isSelfHostedTrack(track: Track): Boolean {
        if (track.source is com.prathyushin.musicgallery.model.TrackSource.SelfHosted) return true
        val key = track.stableTrackKey.orEmpty()
        val uri = track.contentUri.orEmpty()
        return key.startsWith("self_hosted:", ignoreCase = true) ||
            key.startsWith("opensubsonic:", ignoreCase = true) ||
            key.startsWith("jellyfin:", ignoreCase = true) ||
            uri.startsWith("mg-stream://opensubsonic/", ignoreCase = true) ||
            uri.startsWith("mg-stream://jellyfin/", ignoreCase = true)
    }

    /** Canonical source label across all 5 supported playback sources. */
    fun sourceTagOf(track: Track): String = when {
        isYtTrack(track) -> "YT"
        isJioSaavnTrack(track) -> "JIOSAAVN"
        isSelfHostedTrack(track) -> "SELF_HOSTED"
        HybridEndlessQueueEngine.isOnlineTrack(track) -> "OPEN"
        else -> "LOCAL"
    }

    /** Returns the per-source track counts inside any unified queue (e.g. YT=10, LOCAL=2, JIOSAAVN=5). */
    fun queueSourceBreakdown(queue: List<Track>): Map<String, Int> {
        val counts = LinkedHashMap<String, Int>()
        for (t in queue) {
            val tag = sourceTagOf(t)
            counts[tag] = (counts[tag] ?: 0) + 1
        }
        return counts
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
     * Hard Language & Identity Gate: ensures a Malayalam/Hindi/Tamil/Telugu/Kannada/Punjabi/English
     * seed track is NEVER followed by a jarring mismatched-language or unknown-language cross-source track.
     */
    fun passesLanguageGate(
        seed: Track,
        candidate: Track,
        seedSourceTag: String,
        candidateSourceTag: String
    ): Boolean {
        val sameArtist = seed.artist.isNotBlank() &&
            (seed.artist.equals(candidate.artist, ignoreCase = true) ||
                candidate.artist.contains(seed.artist, ignoreCase = true))
        if (sameArtist) return true
        val seedLang = HybridEndlessQueueEngine.detectLanguageFamily(seed)
        val candLang = HybridEndlessQueueEngine.detectLanguageFamily(candidate)
        if (seedLang != null && candLang != null && seedLang != candLang) {
            return false
        }
        // If seed has a known regional/language identity, never allow unknown-language tracks from other sources (e.g. random OpenCatalog)
        if (seedLang != null && candLang == null && candidateSourceTag != seedSourceTag) {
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
        selfHostedPool: List<Track> = emptyList(),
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

        val seedSourceTag = sourceTagOf(seed)

        fun scorePool(pool: List<Track>, tag: String): List<ScoredCandidate> {
            val out = ArrayList<ScoredCandidate>()
            for (cand in pool) {
                if (HybridEndlessQueueEngine.isLiveRadioTrack(cand)) continue
                if (com.prathyushin.musicgallery.podcast.PodcastIntelligenceEngine.isPodcastTrack(cand)) continue
                val key = cand.resolvedStableKey()
                if (key in seenKeys) continue
                val comp = HybridEndlessQueueEngine.canonicalCompositionKey(cand)
                if (comp.isNotBlank() && comp in seenCompositions) continue
                if (!passesHardVibeGate(seed, cand)) continue
                if (!passesLanguageGate(seed, cand, seedSourceTag, tag)) continue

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

                // Strict quality floor: reject weak/unrelated leftovers from ANY source
                val minFloor = if (tag == seedSourceTag) MIN_QUEUE_QUALITY_SCORE else MIN_CROSS_SOURCE_QUALITY_SCORE
                if (score < minFloor) {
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
        val selfHostedScored = scorePool(selfHostedPool, "SELF_HOSTED").toMutableList()

        val result = ArrayList<Track>(limit.coerceAtLeast(1))
        result += seed

        var lastEnergy = seedVibe.energy
        var lastSource = seedSourceTag

        val allPools = listOf(localScored, openScored, ytScored, jioSaavnScored, selfHostedScored)
        while (result.size < limit && allPools.any { it.isNotEmpty() }) {
            val candidates = allPools.mapNotNull { pool ->
                val smoothIdx = pool.indexOfFirst { abs(it.energy - lastEnergy) <= MAX_STEP_ENERGY_DELTA }
                val idx = if (smoothIdx >= 0) smoothIdx else 0
                pool.getOrNull(idx)?.let { cand -> Triple(pool, idx, cand) }
            }
            if (candidates.isEmpty()) break

            val chosen = candidates.maxByOrNull { (_, _, cand) ->
                val smoothBonus = if (abs(cand.energy - lastEnergy) <= MAX_STEP_ENERGY_DELTA) 0.16 else -0.28
                val cohesionBonus = if (cand.sourceTag == seedSourceTag) 0.10 else 0.0
                cand.score + smoothBonus + cohesionBonus
            } ?: break

            chosen.first.removeAt(chosen.second)
            result += chosen.third.track
            lastEnergy = chosen.third.energy
            lastSource = chosen.third.sourceTag
        }

        return result
    }
}
