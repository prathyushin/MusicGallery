package com.prathyushin.musicgallery.recommendation.listener

import com.prathyushin.musicgallery.radio.IndexedTrack
import com.prathyushin.musicgallery.radio.PlaybackEventRecord
import com.prathyushin.musicgallery.radio.RadioEventType
import com.prathyushin.musicgallery.recommendation.intelligence.AudioEmbeddingEngine
import kotlin.math.exp
import kotlin.math.ln

/**
 * Observed listening actions kept strictly separate from inferred preference interpretations
 * (Spec Section 6).
 */
enum class ObservedInteractionType {
    TRACK_STARTED,
    PROGRESS_25,
    PROGRESS_50,
    PROGRESS_75,
    COMPLETED,
    SKIPPED,
    REPLAYED,
    FAVORITED,
    PLAYLIST_ADDED,
    PLAYLIST_REMOVED,
    EXPLICIT_DISLIKE,
    SEARCH_SELECTED,
    PLAYBACK_ERROR
}

data class StructuredListeningEvent(
    val trackId: Long,
    val artistNorm: String,
    val interaction: ObservedInteractionType,
    val listenedMs: Long,
    val trackDurationMs: Long,
    val timestampMs: Long,
    val sessionId: String = "default",
    val surface: String = "library"
) {
    val completionRatio: Float
        get() = if (trackDurationMs > 0L) {
            (listenedMs.toFloat() / trackDurationMs.toFloat()).coerceIn(0f, 1.5f)
        } else {
            0f
        }
}

/**
 * Interprets observed interactions into calibrated preference weights without conflating
 * skips or operational playback errors with explicit dislikes.
 */
object FeedbackInterpreter {

    fun interpretWeight(event: StructuredListeningEvent): Float {
        return when (event.interaction) {
            ObservedInteractionType.PLAYBACK_ERROR -> 0.0f // Operational failure: never treat as dislike
            ObservedInteractionType.TRACK_STARTED -> 0.05f
            ObservedInteractionType.PROGRESS_25 -> 0.15f
            ObservedInteractionType.PROGRESS_50 -> 0.35f
            ObservedInteractionType.PROGRESS_75 -> 0.60f
            ObservedInteractionType.COMPLETED -> 0.80f
            ObservedInteractionType.REPLAYED -> 1.15f
            ObservedInteractionType.FAVORITED -> 1.25f
            ObservedInteractionType.PLAYLIST_ADDED -> 1.00f
            ObservedInteractionType.PLAYLIST_REMOVED -> -0.30f
            ObservedInteractionType.SEARCH_SELECTED -> 0.45f
            ObservedInteractionType.EXPLICIT_DISLIKE -> -1.20f
            ObservedInteractionType.SKIPPED -> {
                // Ambiguous negative evidence scaled by how early the skip occurred
                val ratio = event.completionRatio
                when {
                    ratio < 0.10f -> -0.35f
                    ratio < 0.30f -> -0.18f
                    else -> -0.05f
                }
            }
        }
    }

    fun fromRadioEvent(
        event: PlaybackEventRecord,
        track: IndexedTrack?
    ): StructuredListeningEvent {
        val interaction = when (event.eventType) {
            RadioEventType.COMPLETE -> ObservedInteractionType.COMPLETED
            RadioEventType.REPEAT -> ObservedInteractionType.REPLAYED
            RadioEventType.QUEUE_ADD -> ObservedInteractionType.PLAYLIST_ADDED
            RadioEventType.PARTIAL -> ObservedInteractionType.PROGRESS_50
            RadioEventType.EARLY_SKIP -> ObservedInteractionType.SKIPPED
        }
        return StructuredListeningEvent(
            trackId = event.trackId,
            artistNorm = track?.artistNorm.orEmpty(),
            interaction = interaction,
            listenedMs = event.msPlayed,
            trackDurationMs = track?.durationMs ?: 0L,
            timestampMs = event.ts,
            surface = "smart_radio"
        )
    }
}

data class TasteCluster(
    val clusterId: Int,
    val centroid: FloatArray,
    val topArtists: Set<String>,
    val weight: Float
)

data class LongTermTasteProfile(
    val artistAffinity: Map<String, Float> = emptyMap(),
    val trackAffinity: Map<Long, Float> = emptyMap(),
    val interestClusters: List<TasteCluster> = emptyList(),
    val globalCentroid: FloatArray? = null
)

data class ShortTermTasteProfile(
    val recentTrackIds: List<Long> = emptyList(),
    val recentArtists: List<String> = emptyList(),
    val sequenceVector: FloatArray? = null,
    val recentSkipTrackIds: Set<Long> = emptySet(),
    val recentPositiveTrackIds: Set<Long> = emptySet(),
    val sessionStartMs: Long = 0L,
    val sessionContextVersion: Int = 1
)

/**
 * Privacy-first local listener taste model (Spec Sections 5 & 7):
 * - Separates slow-decaying Long-Term Taste from fast-decaying Short-Term Session Taste.
 * - Maintains up to [MAX_INTEREST_CLUSTERS] independent multi-interest clusters U = {U1..Uk}
 *   so distinct moods never average out into one muddled vector.
 * - Predicts the next-track representation from recent sequence + active interest cluster.
 */
object ListenerTasteModel {

    private const val MS_PER_DAY = 86_400_000.0
    private const val LONG_TERM_HALF_LIFE_DAYS = 30.0
    private const val SHORT_TERM_HALF_LIFE_DAYS = 1.5
    private const val MAX_INTEREST_CLUSTERS = 4
    private const val CLUSTER_ASSIGN_THRESHOLD = 0.72f

    fun buildLongTermProfile(
        events: List<StructuredListeningEvent>,
        embeddings: Map<Long, FloatArray>,
        favoriteTrackIds: Set<Long> = emptySet(),
        tracksById: Map<Long, IndexedTrack> = emptyMap(),
        nowMs: Long = System.currentTimeMillis()
    ): LongTermTasteProfile {
        val lambdaLong = ln(2.0) / LONG_TERM_HALF_LIFE_DAYS
        val artistScores = mutableMapOf<String, Float>()
        val trackScores = mutableMapOf<Long, Float>()

        for (ev in events) {
            if (ev.timestampMs > nowMs) continue // Strict chronological guard
            val ageDays = ((nowMs - ev.timestampMs).coerceAtLeast(0L) / MS_PER_DAY)
            val decay = exp(-lambdaLong * ageDays).toFloat()
            val w = FeedbackInterpreter.interpretWeight(ev) * decay
            if (w == 0f) continue
            trackScores[ev.trackId] = (trackScores[ev.trackId] ?: 0f) + w
            if (ev.artistNorm.isNotBlank()) {
                artistScores[ev.artistNorm] = (artistScores[ev.artistNorm] ?: 0f) + w
            }
        }

        // Fold explicit favorites into enduring long-term preferences
        for (favId in favoriteTrackIds) {
            trackScores[favId] = (trackScores[favId] ?: 0f) + 0.9f
            val artist = tracksById[favId]?.artistNorm.orEmpty()
            if (artist.isNotBlank()) {
                artistScores[artist] = (artistScores[artist] ?: 0f) + 0.6f
            }
        }

        // Multi-interest clustering over positive tracks with embeddings
        val positiveWeighted = trackScores.entries
            .filter { it.value > 0.10f && embeddings[it.key] != null }
            .sortedByDescending { it.value }

        val clusters = buildMultiInterestClusters(positiveWeighted, embeddings, tracksById)
        val globalCentroid = computeWeightedCentroid(positiveWeighted, embeddings)

        return LongTermTasteProfile(
            artistAffinity = artistScores,
            trackAffinity = trackScores,
            interestClusters = clusters,
            globalCentroid = globalCentroid
        )
    }

    fun buildShortTermProfile(
        events: List<StructuredListeningEvent>,
        embeddings: Map<Long, FloatArray>,
        nowMs: Long = System.currentTimeMillis(),
        maxRecentWindow: Int = 12
    ): ShortTermTasteProfile {
        val lambdaShort = ln(2.0) / SHORT_TERM_HALF_LIFE_DAYS
        val recent = events
            .filter { it.timestampMs <= nowMs }
            .sortedByDescending { it.timestampMs }
            .take(maxRecentWindow)

        if (recent.isEmpty()) return ShortTermTasteProfile(sessionStartMs = nowMs)

        val recentTrackIds = recent.map { it.trackId }.distinct()
        val recentArtists = recent.mapNotNull { it.artistNorm.takeIf(String::isNotBlank) }.distinct()
        val skipIds = recent
            .filter { it.interaction == ObservedInteractionType.SKIPPED || it.interaction == ObservedInteractionType.EXPLICIT_DISLIKE }
            .map { it.trackId }
            .toSet()
        val posIds = recent
            .filter { FeedbackInterpreter.interpretWeight(it) > 0.25f }
            .map { it.trackId }
            .toSet()

        var dim = 0
        val accum = mutableListOf<Pair<FloatArray, Float>>()
        recent.forEachIndexed { idx, ev ->
            val vec = embeddings[ev.trackId] ?: return@forEachIndexed
            val baseW = FeedbackInterpreter.interpretWeight(ev)
            if (baseW <= 0f) return@forEachIndexed
            val ageDays = ((nowMs - ev.timestampMs).coerceAtLeast(0L) / MS_PER_DAY)
            val recencyDecay = exp(-lambdaShort * ageDays).toFloat() * exp(-0.18 * idx).toFloat()
            val w = baseW * recencyDecay
            if (dim == 0) dim = vec.size
            if (vec.size == dim && w > 0f) {
                accum += vec to w
            }
        }

        val seqVec = if (dim > 0 && accum.isNotEmpty()) {
            val sum = FloatArray(dim)
            for ((v, w) in accum) {
                for (i in 0 until dim) sum[i] += v[i] * w
            }
            AudioEmbeddingEngine.l2Normalize(sum)
        } else {
            null
        }

        return ShortTermTasteProfile(
            recentTrackIds = recentTrackIds,
            recentArtists = recentArtists,
            sequenceVector = seqVec,
            recentSkipTrackIds = skipIds,
            recentPositiveTrackIds = posIds,
            sessionStartMs = recent.minOf { it.timestampMs }
        )
    }

    /**
     * Predicts the next-track target vector by blending the current session trajectory with
     * the closest matching long-term interest cluster (Spec Section 7).
     */
    fun predictNextEmbedding(
        shortTerm: ShortTermTasteProfile,
        longTerm: LongTermTasteProfile,
        seedEmbedding: FloatArray? = null,
        sessionWeight: Float = 0.65f
    ): FloatArray? {
        val anchor = shortTerm.sequenceVector ?: seedEmbedding
        val activeCluster = selectActiveCluster(anchor, longTerm)?.centroid ?: longTerm.globalCentroid

        return when {
            anchor != null && activeCluster != null && anchor.size == activeCluster.size -> {
                val wS = sessionWeight.coerceIn(0f, 1f)
                val wL = 1f - wS
                val blended = FloatArray(anchor.size) { i -> anchor[i] * wS + activeCluster[i] * wL }
                AudioEmbeddingEngine.l2Normalize(blended)
            }
            anchor != null -> anchor
            else -> activeCluster
        }
    }

    fun selectActiveCluster(
        sessionAnchor: FloatArray?,
        longTerm: LongTermTasteProfile
    ): TasteCluster? {
        if (longTerm.interestClusters.isEmpty()) return null
        if (sessionAnchor == null) return longTerm.interestClusters.maxByOrNull { it.weight }
        return longTerm.interestClusters.maxByOrNull { cluster ->
            AudioEmbeddingEngine.cosineSimilarity(sessionAnchor, cluster.centroid)
        }
    }

    private fun buildMultiInterestClusters(
        weightedTracks: List<Map.Entry<Long, Float>>,
        embeddings: Map<Long, FloatArray>,
        tracksById: Map<Long, IndexedTrack>
    ): List<TasteCluster> {
        if (weightedTracks.isEmpty()) return emptyList()

        class MutableCluster(
            val sumVec: FloatArray,
            var totalWeight: Float,
            val artists: MutableSet<String>
        ) {
            fun centroid(): FloatArray = AudioEmbeddingEngine.l2Normalize(sumVec)
        }

        val clusters = mutableListOf<MutableCluster>()
        for ((trackId, weight) in weightedTracks) {
            val vec = embeddings[trackId] ?: continue
            val artist = tracksById[trackId]?.artistNorm.orEmpty()

            var bestIdx = -1
            var bestSim = -1f
            for (i in clusters.indices) {
                val sim = AudioEmbeddingEngine.cosineSimilarity(vec, clusters[i].centroid())
                if (sim > bestSim) {
                    bestSim = sim
                    bestIdx = i
                }
            }

            if (bestIdx >= 0 && (bestSim >= CLUSTER_ASSIGN_THRESHOLD || clusters.size >= MAX_INTEREST_CLUSTERS)) {
                val c = clusters[bestIdx]
                for (d in vec.indices) c.sumVec[d] += vec[d] * weight
                c.totalWeight += weight
                if (artist.isNotBlank()) c.artists.add(artist)
            } else {
                val initVec = FloatArray(vec.size) { vec[it] * weight }
                val artists = mutableSetOf<String>()
                if (artist.isNotBlank()) artists.add(artist)
                clusters += MutableCluster(initVec, weight, artists)
            }
        }

        return clusters
            .sortedByDescending { it.totalWeight }
            .mapIndexed { idx, c ->
                TasteCluster(
                    clusterId = idx,
                    centroid = c.centroid(),
                    topArtists = c.artists.take(8).toSet(),
                    weight = c.totalWeight
                )
            }
    }

    private fun computeWeightedCentroid(
        weightedTracks: List<Map.Entry<Long, Float>>,
        embeddings: Map<Long, FloatArray>
    ): FloatArray? {
        val firstVec = weightedTracks.firstNotNullOfOrNull { embeddings[it.key] } ?: return null
        val sum = FloatArray(firstVec.size)
        var any = false
        for ((id, w) in weightedTracks) {
            val v = embeddings[id] ?: continue
            if (v.size != sum.size) continue
            for (i in sum.indices) sum[i] += v[i] * w
            any = true
        }
        return if (any) AudioEmbeddingEngine.l2Normalize(sum) else null
    }
}
