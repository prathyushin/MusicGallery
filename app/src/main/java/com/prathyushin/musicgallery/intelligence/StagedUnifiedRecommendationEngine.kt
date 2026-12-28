package com.prathyushin.musicgallery.intelligence

import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.playback.TrackIdentity
import com.prathyushin.musicgallery.radio.HybridEndlessQueueEngine

/**
 * Staged, explainable implementation of [UnifiedRecommendationEngine] (Blueprint §3).
 *
 * Stages:
 * 1. Candidate generation (accepts unified pool from local + open-catalog + permitted sources)
 * 2. Eligibility filtering (drops blank titles, live radio, seed track, explicit dislikes)
 * 3. Identity resolution (deduplicates via canonical [TrackIdentity] + composition fingerprint)
 * 4. Feature scoring (TasteFit, SessionFit, Similarity, Novelty, Freshness, -RepetitionPenalty)
 * 5. Re-ranking (artist diversity cap + controlled exploration slot)
 * 6. Explanation (structured reason codes + calibrated confidence)
 */
class StagedUnifiedRecommendationEngine(
    private val modelVersion: String = "mg-unified-v1"
) : UnifiedRecommendationEngine {

    override suspend fun recommend(request: RecommendationRequest): RecommendationResult {
        val seed = request.seedTrack
        val seedVibe = seed?.let { HybridEndlessQueueEngine.classifyTrackVibe(it) }
        val seedArtistNorm = seed?.artist?.trim()?.lowercase().orEmpty()
        val seedKey = seed?.let { resolveIdentity(it).stableKey }

        // Stages 1-3: Eligibility filtering + Identity resolution
        val seenKeys = HashSet<String>()
        val seenCompositions = HashSet<String>()
        if (seed != null) {
            seenKeys.add(seedKey.orEmpty())
            seenCompositions.add(HybridEndlessQueueEngine.canonicalCompositionKey(seed))
        }

        val eligible = ArrayList<Pair<TrackIdentity, Track>>()
        for (track in request.candidatePool) {
            if (track.title.isBlank()) continue
            if (HybridEndlessQueueEngine.isLiveRadioTrack(track)) continue
            val identity = resolveIdentity(track)
            if (identity.stableKey in request.dislikedKeys) continue
            if (!seenKeys.add(identity.stableKey)) continue
            val compKey = HybridEndlessQueueEngine.canonicalCompositionKey(track)
            if (compKey.isNotBlank() && !seenCompositions.add(compKey)) continue
            eligible += identity to track
        }

        // Stage 4: Feature scoring + Stage 6: Explanation
        val isColdStart = request.artistAffinity.isEmpty() && seed == null
        val scored = eligible.map { (identity, track) ->
            val artistNorm = track.artist.trim().lowercase()
            val rawAffinity = request.artistAffinity[artistNorm] ?: 0.0
            val tasteFit = (rawAffinity.coerceIn(-1.5, 3.0) / 3.0) * 0.40

            val trackText = "${track.title} ${track.artist} ${track.album} ${track.folderName}".lowercase()
            val langMatch = request.preferredLanguages.any { lang ->
                lang.isNotBlank() && trackText.contains(lang.lowercase())
            }
            val sessionFit = if (langMatch) 0.20 else 0.05

            val similarity = if (seedVibe != null) {
                val candVibe = HybridEndlessQueueEngine.classifyTrackVibe(track)
                val sameCluster = candVibe.cluster == seedVibe.cluster
                val sameArtist = seedArtistNorm.isNotBlank() && artistNorm == seedArtistNorm
                (if (sameCluster) 0.25 else 0.05) + (if (sameArtist) 0.10 else 0.0)
            } else {
                0.10
            }

            val isRecent = identity.stableKey in request.recentlyPlayedKeys
            val novelty = if (rawAffinity == 0.0 && !isRecent) 0.15 else 0.04
            val freshness = if (!isRecent) 0.15 else 0.0
            val repetitionPenalty = if (isRecent) 0.35 else 0.0

            val breakdown = ScoreBreakdown(
                tasteFit = tasteFit,
                sessionFit = sessionFit,
                similarity = similarity,
                novelty = novelty,
                freshness = freshness,
                repetitionPenalty = repetitionPenalty
            )

            val reasons = ArrayList<String>()
            if (isColdStart) reasons += "COLD_START_DISCOVERY"
            if (tasteFit >= 0.12) reasons += "ARTIST_AFFINITY"
            if (langMatch) reasons += "LANGUAGE_MATCH"
            if (similarity >= 0.25) reasons += "SESSION_VIBE_MATCH"
            if (novelty >= 0.15) reasons += "NOVELTY_EXPLORATION"
            if (freshness > 0.0) reasons += "NOT_PLAYED_RECENTLY"
            if (reasons.isEmpty()) reasons += "CATALOG_RELEVANCE"

            val confidence = (0.35 + (if (!isColdStart) 0.25 else 0.0) + (breakdown.total.coerceIn(0.0, 0.40)))
                .coerceIn(0.10, 0.99)

            RankedCandidate(
                trackIdentity = identity,
                track = track,
                score = breakdown.total,
                breakdown = breakdown,
                reasonCodes = reasons,
                confidence = confidence
            )
        }.sortedByDescending { it.score }

        // Stage 5: Re-ranking with artist diversity cap
        val maxPerArtist = request.maxPerArtist.coerceAtLeast(1)
        val artistCounts = HashMap<String, Int>()
        val finalRanked = ArrayList<RankedCandidate>(request.limit)
        val overflow = ArrayList<RankedCandidate>()

        for (cand in scored) {
            if (finalRanked.size >= request.limit) break
            val artistKey = cand.track.artist.trim().lowercase().ifBlank { "unknown_${cand.track.id}" }
            val count = artistCounts[artistKey] ?: 0
            if (count < maxPerArtist) {
                artistCounts[artistKey] = count + 1
                finalRanked += cand
            } else {
                overflow += cand
            }
        }
        // Only pull from overflow if pool was smaller than limit and still keep diversity priority
        if (finalRanked.size < request.limit && overflow.isNotEmpty()) {
            for (cand in overflow) {
                if (finalRanked.size >= request.limit) break
                finalRanked += cand.copy(reasonCodes = cand.reasonCodes + "POOL_BACKFILL")
            }
        }

        return RecommendationResult(
            candidates = finalRanked,
            modelVersion = modelVersion
        )
    }

    companion object {
        fun resolveIdentity(track: Track): TrackIdentity {
            val uri = track.contentUri.orEmpty()
            return when {
                track.stableTrackKey.contains(":") -> {
                    val idx = track.stableTrackKey.indexOf(':')
                    TrackIdentity(
                        sourceId = track.stableTrackKey.substring(0, idx),
                        remoteId = track.stableTrackKey.substring(idx + 1)
                    )
                }
                uri.startsWith("yt-sandbox://") -> TrackIdentity(
                    sourceId = "youtube_music",
                    remoteId = uri.removePrefix("yt-sandbox://")
                )
                uri.startsWith("http://") || uri.startsWith("https://") -> TrackIdentity(
                    sourceId = "open_catalog",
                    remoteId = track.id.toString()
                )
                else -> TrackIdentity(
                    sourceId = "local",
                    remoteId = track.id.toString()
                )
            }
        }
    }
}
