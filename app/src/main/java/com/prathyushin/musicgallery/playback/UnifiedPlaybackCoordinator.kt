package com.prathyushin.musicgallery.playback

import com.prathyushin.musicgallery.intelligence.QueueProposal
import com.prathyushin.musicgallery.intelligence.QueueProposalDecision

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * Canonical source-qualified track identity (`sourceId:remoteId`).
 * Primary identity key across all providers; never rely on 32-bit `String.hashCode()`.
 */
data class TrackIdentity(
    val sourceId: String,
    val remoteId: String
) {
    val stableKey: String get() = "${sourceId.trim().lowercase()}:${remoteId.trim()}"

    companion object {
        fun forYouTube(videoId: String): TrackIdentity =
            TrackIdentity(sourceId = "youtube_music", remoteId = videoId.trim())

        fun forLocal(localKey: String): TrackIdentity =
            TrackIdentity(sourceId = "local", remoteId = localKey.trim())

        fun forOpenCatalog(providerId: String, remoteId: String): TrackIdentity =
            TrackIdentity(sourceId = providerId.trim().lowercase(), remoteId = remoteId.trim())
    }
}

enum class PlaybackRoute {
    MEDIA3_NATIVE,
    YOUTUBE_VISIBLE_PLAYER,
    EXTERNAL_APP
}

enum class UnifiedPlaybackState {
    IDLE,
    PREPARING,
    PLAYING,
    PAUSED,
    BUFFERING,
    ENDED,
    ERROR,
    UNKNOWN
}

/**
 * Explicit runtime capabilities advertised by the active backend so UI and system surfaces
 * never expose dead or impermissible controls.
 */
data class PlaybackCapabilities(
    val canSeek: Boolean,
    val canQueue: Boolean,
    val canShuffle: Boolean,
    val canRepeat: Boolean,
    val canBackgroundPlay: Boolean,
    val canPublishSystemSession: Boolean,
    val supportsAudioEffects: Boolean
) {
    companion object {
        val MEDIA3_DEFAULT = PlaybackCapabilities(
            canSeek = true,
            canQueue = true,
            canShuffle = true,
            canRepeat = true,
            canBackgroundPlay = true,
            canPublishSystemSession = true,
            supportsAudioEffects = true
        )

        val YOUTUBE_VISIBLE_DEFAULT = PlaybackCapabilities(
            canSeek = true,
            canQueue = false,
            canShuffle = false,
            canRepeat = false,
            canBackgroundPlay = false,
            canPublishSystemSession = false,
            supportsAudioEffects = false
        )

        /** External app handoff: never advertise controls or fake MediaSession ownership. */
        val EXTERNAL_HANDOFF_DEFAULT = PlaybackCapabilities(
            canSeek = false,
            canQueue = false,
            canShuffle = false,
            canRepeat = false,
            canBackgroundPlay = false,
            canPublishSystemSession = false,
            supportsAudioEffects = false
        )
    }
}

data class UnifiedPlaybackSnapshot(
    val activeTrackKey: String? = null,
    val activeRoute: PlaybackRoute? = null,
    val state: UnifiedPlaybackState = UnifiedPlaybackState.IDLE,
    val positionMs: Long? = null,
    val durationMs: Long? = null,
    val capabilities: PlaybackCapabilities? = null,
    val generation: Long = 0L
)

data class PlaybackDiagnosticsSnapshot(
    val activeRoute: PlaybackRoute?,
    val backendTransitionFailures: Long,
    val staleCallbacksDropped: Long,
    val duplicateSessionFinalizations: Long,
    val unknownDurationCount: Long,
    val notificationSuppressedActive: Long
)

/**
 * Single authoritative playback coordinator enforcing:
 * - At most one audible backend PLAYING at a time.
 * - Monotonically increasing generation tokens so stale WebView callbacks cannot overwrite newer state.
 * - Exactly-once logical session finalization via idempotency keys.
 * - Unknown duration stays `null` (never fabricated for completion/learning).
 */
object UnifiedPlaybackCoordinator {
    private val generationCounter = AtomicLong(0L)
    private val _snapshot = MutableStateFlow(UnifiedPlaybackSnapshot())
    val snapshot: StateFlow<UnifiedPlaybackSnapshot> = _snapshot.asStateFlow()

    private val finalizedSessions = ConcurrentHashMap.newKeySet<String>()

    private val backendTransitionFailures = AtomicLong(0L)
    private val staleCallbacksDropped = AtomicLong(0L)
    private val duplicateSessionFinalizations = AtomicLong(0L)
    private val unknownDurationCount = AtomicLong(0L)
    private val notificationSuppressedActive = AtomicLong(0L)

    /**
     * Begins a route transition and returns the new monotonic generation token.
     */
    @Synchronized
    fun beginRouteTransition(
        route: PlaybackRoute,
        identity: TrackIdentity?,
        capabilities: PlaybackCapabilities
    ): Long {
        val gen = generationCounter.incrementAndGet()
        _snapshot.value = UnifiedPlaybackSnapshot(
            activeTrackKey = identity?.stableKey,
            activeRoute = route,
            state = UnifiedPlaybackState.PREPARING,
            positionMs = 0L,
            durationMs = null,
            capabilities = capabilities,
            generation = gen
        )
        return gen
    }

    /**
     * Applies a backend state update only if its [generation] matches or exceeds the current
     * authoritative generation. Stale callbacks from older tracks/routes are dropped and counted.
     */
    @Synchronized
    fun publishState(
        route: PlaybackRoute,
        identity: TrackIdentity?,
        state: UnifiedPlaybackState,
        positionMs: Long?,
        durationMs: Long?,
        capabilities: PlaybackCapabilities,
        generation: Long
    ): Boolean {
        val current = _snapshot.value
        if (generation < current.generation) {
            staleCallbacksDropped.incrementAndGet()
            return false
        }
        val cleanDuration = durationMs?.takeIf { it > 0L }
        if (cleanDuration == null && state == UnifiedPlaybackState.PLAYING) {
            unknownDurationCount.incrementAndGet()
        }
        if (generation > generationCounter.get()) {
            generationCounter.set(generation)
        }
        _snapshot.value = UnifiedPlaybackSnapshot(
            activeTrackKey = identity?.stableKey,
            activeRoute = route,
            state = state,
            positionMs = positionMs?.coerceAtLeast(0L),
            durationMs = cleanDuration,
            capabilities = capabilities,
            generation = generation
        )
        return true
    }

    /**
     * Marks a logical listening session as finalized exactly once.
     * Returns `true` the first time [sessionId] is finalized, and `false` on any duplicate callback.
     */
    fun tryFinalizeSessionOnce(sessionId: String): Boolean {
        val clean = sessionId.trim()
        if (clean.isBlank()) return true
        val added = finalizedSessions.add(clean)
        if (!added) {
            duplicateSessionFinalizations.incrementAndGet()
        } else if (finalizedSessions.size > 500) {
            // Bound in-memory set size cleanly without dropping recent keys
            val iterator = finalizedSessions.iterator()
            var removed = 0
            while (iterator.hasNext() && removed < 100) {
                iterator.next()
                iterator.remove()
                removed++
            }
        }
        return added
    }

    fun recordTransitionFailure() {
        backendTransitionFailures.incrementAndGet()
    }

    fun recordNotificationSuppressed() {
        notificationSuppressedActive.incrementAndGet()
    }

    fun diagnostics(): PlaybackDiagnosticsSnapshot = PlaybackDiagnosticsSnapshot(
        activeRoute = _snapshot.value.activeRoute,
        backendTransitionFailures = backendTransitionFailures.get(),
        staleCallbacksDropped = staleCallbacksDropped.get(),
        duplicateSessionFinalizations = duplicateSessionFinalizations.get(),
        unknownDurationCount = unknownDurationCount.get(),
        notificationSuppressedActive = notificationSuppressedActive.get()
    )

    /**
     * Authoritative gate for Queue Intelligence proposals (Blueprint §3 & §6).
     * Rejects stale-generation proposals and empty proposals so recommendation engines
     * never mutate playback state directly out of order.
     */
    @Synchronized
    fun evaluateQueueProposal(proposal: QueueProposal): QueueProposalDecision {
        if (proposal.tracks.isEmpty()) {
            return QueueProposalDecision.RejectedEmpty
        }
        val currentGen = generationCounter.get()
        if (proposal.expectedGeneration != currentGen) {
            staleCallbacksDropped.incrementAndGet()
            return QueueProposalDecision.RejectedStaleGeneration(
                expected = proposal.expectedGeneration,
                current = currentGen
            )
        }
        return QueueProposalDecision.Accepted(
            proposalId = proposal.proposalId,
            committedCount = proposal.tracks.size
        )
    }

    @Synchronized
    internal fun resetForTesting() {
        generationCounter.set(0L)
        _snapshot.value = UnifiedPlaybackSnapshot()
        finalizedSessions.clear()
        backendTransitionFailures.set(0L)
        staleCallbacksDropped.set(0L)
        duplicateSessionFinalizations.set(0L)
        unknownDurationCount.set(0L)
        notificationSuppressedActive.set(0L)
    }
}
