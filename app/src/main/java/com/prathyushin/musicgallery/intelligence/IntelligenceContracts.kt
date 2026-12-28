package com.prathyushin.musicgallery.intelligence

import com.prathyushin.musicgallery.data.NotificationCategory
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.playback.PlaybackRoute
import com.prathyushin.musicgallery.playback.TrackIdentity
import java.util.Collections

/**
 * Canonical source-neutral listening event types (Unified Intelligence Blueprint §2).
 * Separates explicit user feedback from passive/ambiguous playback behaviour.
 */
enum class ListeningEventType(val isExplicitFeedback: Boolean) {
    PLAY_STARTED(false),
    PLAY_COMPLETED(false),
    SKIP(false),
    SEEK(false),
    REPLAY(false),
    SAVE_LIKE(true),
    REMOVE_DISLIKE(true),
    SEARCH(false),
    ARTIST_OPEN(false),
    PLAYLIST_ADD(true),
    PLAYLIST_IMPORT(false)
}

/**
 * Snapshot of listening context attached to canonical events and recommendation requests.
 */
data class ListeningContext(
    val timeOfDayBucket: String = "any",
    val activityMode: String = "general",
    val networkAvailable: Boolean = true,
    val activeRoute: PlaybackRoute? = null
)

/**
 * Immutable canonical listening event envelope (Blueprint §2).
 * Source adapters emit this contract so downstream intelligence stays provider-independent.
 */
data class CanonicalListeningEvent(
    val eventId: String,
    val trackIdentity: TrackIdentity,
    val sourceId: String,
    val eventType: ListeningEventType,
    val occurredAtEpochMs: Long,
    val sessionId: String,
    val playbackPositionMs: Long? = null,
    val durationMs: Long? = null,
    val artistName: String = "",
    val languageTag: String = "",
    val contextSnapshot: ListeningContext? = null,
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION: Int = 1
    }
}

/**
 * Idempotent, privacy-controlled event collector (Blueprint §2 & §8).
 * - Deduplicates by [CanonicalListeningEvent.eventId].
 * - Preserves immutable raw events in a bounded buffer.
 * - Supports out-of-order ingestion, opt-out, full history reset, and deterministic profile rebuild.
 * - Never misinterprets accidental (<3s) or near-end (>=85%) skips as explicit dislikes.
 */
class ListeningEventCollector(
    private val maxRetainedEvents: Int = 2_000
) {
    @Volatile
    var personalizationEnabled: Boolean = true

    private val seenEventIds = LinkedHashSet<String>()
    private val rawEvents = ArrayList<CanonicalListeningEvent>()

    @Synchronized
    fun record(event: CanonicalListeningEvent): Boolean {
        if (!personalizationEnabled) return false
        val id = event.eventId.trim()
        if (id.isEmpty() || id in seenEventIds) return false
        seenEventIds.add(id)
        rawEvents.add(event)
        while (rawEvents.size > maxRetainedEvents) {
            val removed = rawEvents.removeAt(0)
            seenEventIds.remove(removed.eventId)
        }
        return true
    }

    @Synchronized
    fun snapshotEventsChronological(): List<CanonicalListeningEvent> {
        return rawEvents.sortedBy { it.occurredAtEpochMs }
    }

    @Synchronized
    fun eventCount(): Int = rawEvents.size

    @Synchronized
    fun clearHistory() {
        rawEvents.clear()
        seenEventIds.clear()
    }

    /**
     * Rebuilds artist affinity strictly from retained canonical events (Blueprint §8: derived data
     * is rebuildable from retained events, and explicit feedback outweighs ambiguous skips).
     */
    @Synchronized
    fun rebuildArtistAffinity(): Map<String, Double> {
        val scores = LinkedHashMap<String, Double>()
        for (ev in rawEvents.sortedBy { it.occurredAtEpochMs }) {
            val artist = ev.artistName.trim().lowercase()
            if (artist.isEmpty()) continue
            val delta = interpretSignalWeight(ev)
            if (delta != 0.0) {
                scores[artist] = (scores[artist] ?: 0.0) + delta
            }
        }
        return Collections.unmodifiableMap(scores)
    }

    companion object {
        /**
         * Context-aware signal interpretation (Blueprint §2 example):
         * - Explicit SAVE_LIKE / PLAYLIST_ADD -> strong positive
         * - Explicit REMOVE_DISLIKE -> strong negative
         * - SKIP < 3s (accidental tap) or >= 85% (normal navigation near end) -> neutral (0.0)
         * - SKIP between 3s and 30% -> mild negative (-0.20), never as harsh as explicit dislike
         */
        fun interpretSignalWeight(event: CanonicalListeningEvent): Double {
            return when (event.eventType) {
                ListeningEventType.SAVE_LIKE -> 1.25
                ListeningEventType.PLAYLIST_ADD -> 1.00
                ListeningEventType.REPLAY -> 0.90
                ListeningEventType.PLAY_COMPLETED -> 0.75
                ListeningEventType.PLAY_STARTED -> 0.10
                ListeningEventType.ARTIST_OPEN -> 0.35
                ListeningEventType.SEARCH -> 0.25
                ListeningEventType.PLAYLIST_IMPORT -> 0.30
                ListeningEventType.SEEK -> 0.0
                ListeningEventType.REMOVE_DISLIKE -> -1.20
                ListeningEventType.SKIP -> {
                    val pos = event.playbackPositionMs ?: return 0.0
                    val dur = event.durationMs ?: 0L
                    if (pos < 3_000L) return 0.0 // Accidental tap
                    if (dur > 0L) {
                        val ratio = pos.toDouble() / dur.toDouble()
                        when {
                            ratio >= 0.85 -> 0.0 // Normal end-of-track navigation
                            ratio < 0.30 -> -0.20
                            else -> -0.05
                        }
                    } else {
                        if (pos < 15_000L) -0.15 else 0.0
                    }
                }
            }
        }
    }
}

/**
 * Versioned recommendation contract (Blueprint §3 & §10).
 */
data class RecommendationRequest(
    val requestId: String,
    val sessionId: String,
    val seedTrack: Track? = null,
    val candidatePool: List<Track>,
    val artistAffinity: Map<String, Double> = emptyMap(),
    val recentlyPlayedKeys: Set<String> = emptySet(),
    val dislikedKeys: Set<String> = emptySet(),
    val preferredLanguages: Set<String> = emptySet(),
    val context: ListeningContext = ListeningContext(),
    val limit: Int = 10,
    val maxPerArtist: Int = 2,
    val modelVersion: String = "mg-unified-v1"
)

data class ScoreBreakdown(
    val tasteFit: Double,
    val sessionFit: Double,
    val similarity: Double,
    val novelty: Double,
    val freshness: Double,
    val repetitionPenalty: Double
) {
    val total: Double
        get() = tasteFit + sessionFit + similarity + novelty + freshness - repetitionPenalty
}

data class RankedCandidate(
    val trackIdentity: TrackIdentity,
    val track: Track,
    val score: Double,
    val breakdown: ScoreBreakdown,
    val reasonCodes: List<String>,
    val confidence: Double
)

data class RecommendationResult(
    val candidates: List<RankedCandidate>,
    val modelVersion: String,
    val generatedAtEpochMs: Long = System.currentTimeMillis()
)

interface UnifiedRecommendationEngine {
    suspend fun recommend(request: RecommendationRequest): RecommendationResult
}

/**
 * Explicit queue proposal contract (Blueprint §3 & §6).
 * Queue Intelligence produces proposals; UnifiedPlaybackCoordinator validates generation & commits.
 */
enum class QueueProposalMode {
    REPLACE,
    APPEND,
    INSERT_NEXT
}

data class QueueProposal(
    val proposalId: String,
    val reasonCode: String,
    val tracks: List<Track>,
    val mode: QueueProposalMode = QueueProposalMode.APPEND,
    val expectedGeneration: Long
)

sealed class QueueProposalDecision {
    data class Accepted(val proposalId: String, val committedCount: Int) : QueueProposalDecision()
    data class RejectedStaleGeneration(val expected: Long, val current: Long) : QueueProposalDecision()
    data object RejectedEmpty : QueueProposalDecision()
}

/**
 * Unified notification proposal contract (Blueprint §5 & §10).
 */
data class NotificationProposal(
    val proposalId: String,
    val category: NotificationCategory,
    val dedupeKey: String,
    val expiresAtEpochMs: Long,
    val reasonCode: String,
    val priority: Int = 0
) {
    fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean = nowMs > expiresAtEpochMs
}
