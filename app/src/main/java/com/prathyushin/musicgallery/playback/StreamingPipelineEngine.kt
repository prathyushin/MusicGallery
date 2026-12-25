package com.prathyushin.musicgallery.playback

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.model.TrackSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.min

/**
 * Five-stage streaming pipeline state machine:
 *
 * IDLE -> SELECT -> RESOLVE -> BUFFER -> PLAY -> (FEEDBACK) -> SELECT
 *                     |          |
 *                     +-> FAILOVER (next source) -> RESOLVE
 *                     +-> SKIP (after retries)   -> SELECT
 */
enum class PipelineStage {
    IDLE,
    SELECT,
    RESOLVE,
    BUFFER,
    PLAY,
    FAILOVER,
    SKIP,
    FEEDBACK
}

enum class NetworkProfile(
    val maxBitrateKbps: Int,
    val resolveLookaheadCount: Int,
    val prefetchLeadSeconds: Int,
    val prefetchTriggerProgress: Float
) {
    WIFI(
        maxBitrateKbps = 320,
        resolveLookaheadCount = 2,   // Resolve N+1 and N+2 while N plays
        prefetchLeadSeconds = 15,    // Download first 10-20s of N+1 once N > 50%
        prefetchTriggerProgress = 0.50f
    ),
    MOBILE_DATA(
        maxBitrateKbps = 128,
        resolveLookaheadCount = 1,   // Only next track on cellular
        prefetchLeadSeconds = 10,
        prefetchTriggerProgress = 0.65f
    ),
    OFFLINE(
        maxBitrateKbps = 0,
        resolveLookaheadCount = 0,
        prefetchLeadSeconds = 0,
        prefetchTriggerProgress = 1.0f
    );

    companion object {
        fun detect(context: Context): NetworkProfile {
            return runCatching {
                val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                    ?: return OFFLINE
                val active = cm.activeNetwork ?: return OFFLINE
                val caps = cm.getNetworkCapabilities(active) ?: return OFFLINE
                if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return OFFLINE
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
                ) {
                    WIFI
                } else {
                    MOBILE_DATA
                }
            }.getOrDefault(WIFI)
        }
    }
}

/**
 * Strict source priority order per track:
 * local file > cached file > user's Subsonic server > CC catalogs > radio/other
 */
enum class SourceTier(val priorityRank: Int) {
    LOCAL_FILE(0),
    CACHED_FILE(1),
    SUBSONIC_SERVER(2),
    CC_CATALOG(3),
    RADIO_OTHER(4)
}

data class TrackSourceOption(
    val sourceId: String,
    val tier: SourceTier,
    val bitrateKbps: Int = 192,
    val uriHint: String = ""
)

data class PipelineCandidate(
    val trackId: Long,
    val artistKey: String,
    val isOnlineOnly: Boolean,
    val recommendationScore: Double,
    val sources: List<TrackSourceOption>
)

data class PrefetchPlan(
    val trackIdsToResolve: List<Long>,
    val trackIdToPrebuffer: Long?,
    val prebufferSeconds: Int,
    val maxBitrateKbps: Int
)

data class PipelineSnapshot(
    val stage: PipelineStage = PipelineStage.IDLE,
    val activeTrackId: Long? = null,
    val activeSourceId: String? = null,
    val queueSize: Int = 0,
    val upcomingRemaining: Int = 0,
    val consecutiveSkips: Int = 0,
    val quietNotice: String? = null
)

data class SourceAttempt(
    val success: Boolean,
    val bufferingTimeMs: Long,
    val timestampMs: Long
)

data class SourceHealthMetrics(
    val sourceId: String,
    val windowSize: Int,
    val failureRate: Double,
    val avgBufferingMs: Long,
    val consecutiveFailures: Int,
    val isUnhealthy: Boolean,
    val isRateLimited: Boolean
)

/**
 * Rolling 20-attempt source health tracker with:
 * - 3 consecutive failures -> mark unhealthy for 5 minutes + emit quiet notice
 * - Rate-limit cooldown tracking
 * - Average buffering time tracking so slow sources sink in priority order
 */
class SourceHealthTracker(
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private val lock = Any()
    private val windows = HashMap<String, ArrayDeque<SourceAttempt>>()
    private val consecutiveFailures = HashMap<String, Int>()
    private val unhealthyUntilMs = HashMap<String, Long>()
    private val rateLimitedUntilMs = HashMap<String, Long>()

    fun recordSuccess(sourceId: String, bufferingTimeMs: Long = 0L) {
        val now = clockMs()
        synchronized(lock) {
            appendAttempt(sourceId, SourceAttempt(success = true, bufferingTimeMs = bufferingTimeMs.coerceAtLeast(0L), timestampMs = now))
            consecutiveFailures[sourceId] = 0
            unhealthyUntilMs.remove(sourceId)
        }
    }

    /**
     * Records a failure for [sourceId]. Returns a quiet notice string if this failure
     * triggered the 3-in-a-row 5-minute unhealthy cooldown, or null otherwise.
     */
    fun recordFailure(sourceId: String, bufferingTimeMs: Long = 0L): String? {
        val now = clockMs()
        synchronized(lock) {
            appendAttempt(sourceId, SourceAttempt(success = false, bufferingTimeMs = bufferingTimeMs.coerceAtLeast(0L), timestampMs = now))
            val streak = (consecutiveFailures[sourceId] ?: 0) + 1
            consecutiveFailures[sourceId] = streak
            if (streak >= CONSECUTIVE_FAILURE_THRESHOLD) {
                unhealthyUntilMs[sourceId] = now + UNHEALTHY_COOLDOWN_MS
                return "Paused $sourceId for 5 min after repeated errors — using backup source"
            }
            return null
        }
    }

    fun markRateLimited(sourceId: String, cooldownMs: Long = 60_000L) {
        val now = clockMs()
        synchronized(lock) {
            rateLimitedUntilMs[sourceId] = now + cooldownMs.coerceAtLeast(1_000L)
        }
    }

    fun isHealthy(sourceId: String): Boolean {
        val now = clockMs()
        synchronized(lock) {
            val until = unhealthyUntilMs[sourceId] ?: return true
            if (now >= until) {
                unhealthyUntilMs.remove(sourceId)
                consecutiveFailures[sourceId] = 0
                return true
            }
            return false
        }
    }

    fun isRateLimited(sourceId: String): Boolean {
        val now = clockMs()
        synchronized(lock) {
            val until = rateLimitedUntilMs[sourceId] ?: return false
            if (now >= until) {
                rateLimitedUntilMs.remove(sourceId)
                return false
            }
            return true
        }
    }

    fun metrics(sourceId: String): SourceHealthMetrics {
        val now = clockMs()
        synchronized(lock) {
            val w = windows[sourceId]
            val total = w?.size ?: 0
            val failures = w?.count { !it.success } ?: 0
            val failureRate = if (total == 0) 0.0 else failures.toDouble() / total.toDouble()
            val avgBuf = if (total == 0) 0L else (w!!.sumOf { it.bufferingTimeMs } / total)
            val unhealthy = (unhealthyUntilMs[sourceId] ?: 0L) > now
            val limited = (rateLimitedUntilMs[sourceId] ?: 0L) > now
            return SourceHealthMetrics(
                sourceId = sourceId,
                windowSize = total,
                failureRate = failureRate,
                avgBufferingMs = avgBuf,
                consecutiveFailures = consecutiveFailures[sourceId] ?: 0,
                isUnhealthy = unhealthy,
                isRateLimited = limited
            )
        }
    }

    private fun appendAttempt(sourceId: String, attempt: SourceAttempt) {
        val q = windows.getOrPut(sourceId) { ArrayDeque(ROLLING_WINDOW_SIZE) }
        if (q.size >= ROLLING_WINDOW_SIZE) {
            q.removeFirst()
        }
        q.addLast(attempt)
    }

    companion object {
        const val ROLLING_WINDOW_SIZE = 20
        const val CONSECUTIVE_FAILURE_THRESHOLD = 3
        const val UNHEALTHY_COOLDOWN_MS = 5L * 60L * 1000L
    }
}

/**
 * Cache retention & LRU eviction policy for Stage 3:
 * Keep tracks the user finished or liked; evict by LRU within the user's size cap.
 */
data class CachedTrackEntry(
    val trackId: Long,
    val sizeBytes: Long,
    val lastAccessedEpochMs: Long,
    val finished: Boolean,
    val liked: Boolean
) {
    val isProtected: Boolean get() = finished || liked
}

object TrackCacheRetentionPolicy {
    fun shouldRetainInCache(finished: Boolean, liked: Boolean): Boolean = finished || liked

    /**
     * Returns the list of [CachedTrackEntry] IDs to evict so total cache size stays <= [maxBytes].
     * Evicts unprotected (unfinished & unliked) entries by LRU first, then oldest protected entries
     * only if still above the user's size cap.
     */
    fun selectEvictionsForCap(entries: List<CachedTrackEntry>, maxBytes: Long): List<Long> {
        val cap = maxBytes.coerceAtLeast(0L)
        var total = entries.sumOf { it.sizeBytes.coerceAtLeast(0L) }
        if (total <= cap) return emptyList()

        val ordered = entries.sortedWith(
            compareBy<CachedTrackEntry> { it.isProtected }
                .thenBy { it.lastAccessedEpochMs }
        )
        val evicted = mutableListOf<Long>()
        for (entry in ordered) {
            if (total <= cap) break
            evicted += entry.trackId
            total -= entry.sizeBytes.coerceAtLeast(0L)
        }
        return evicted
    }
}

/**
 * Result of Stage 4 resolve + failover execution for a single track ID.
 */
sealed interface StageResolveResult {
    data class Resolved(
        val trackId: Long,
        val source: TrackSourceOption,
        val resolvedUrl: String,
        val attemptsUsed: Int
    ) : StageResolveResult

    data class SkippedUnavailable(
        val trackId: Long,
        val unavailableUntilMs: Long,
        val quietNotice: String?
    ) : StageResolveResult
}

/**
 * Complete 5-Stage Streaming Pipeline Coordinator.
 *
 * The queue stores ONLY track IDs; every downstream stage (source selection, late URL resolution,
 * prefetching, failover, and feedback learning) resolves from those track IDs.
 */
class StreamingPipelineEngine(
    val healthTracker: SourceHealthTracker = SourceHealthTracker(),
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val delayFn: suspend (Long) -> Unit = { ms -> delay(ms) }
) {
    private val _snapshot = MutableStateFlow(PipelineSnapshot())
    val snapshot: StateFlow<PipelineSnapshot> = _snapshot.asStateFlow()

    // ID-only playback queue
    private val queueTrackIds = ArrayList<Long>()
    private var currentIndex: Int = -1

    // 24h unavailable track blacklist
    private val unavailableUntilMs = ConcurrentHashMap<Long, Long>()

    // Track metadata index for tail re-ranking
    private val candidateIndex = ConcurrentHashMap<Long, PipelineCandidate>()

    private var consecutiveSkips: Int = 0
    private val recentSkippedArtistKeys = ArrayDeque<String>()

    fun currentQueueIds(): List<Long> = synchronized(queueTrackIds) { queueTrackIds.toList() }

    fun isTrackUnavailable(trackId: Long): Boolean {
        val until = unavailableUntilMs[trackId] ?: return false
        if (clockMs() >= until) {
            unavailableUntilMs.remove(trackId)
            return false
        }
        return true
    }

    fun markTrackUnavailable(trackId: Long, durationMs: Long = UNAVAILABLE_TRACK_TTL_MS): Long {
        val until = clockMs() + durationMs
        unavailableUntilMs[trackId] = until
        return until
    }

    /**
     * Stage 1: Candidate selection & ID-only queue assembly.
     * - Filters offline pool to local/cached tracks only.
     * - Filters out tracks marked unavailable within the last 24h.
     * - Respects [onlineMixRatio] (0.0..1.0) cap on online-only slots.
     * - Takes top [queueSize] (default 30) IDs.
     */
    fun selectQueueCandidates(
        pool: List<PipelineCandidate>,
        onlineMixRatio: Float = 0.4f,
        queueSize: Int = DEFAULT_QUEUE_SIZE,
        networkProfile: NetworkProfile = NetworkProfile.WIFI,
        replaceQueue: Boolean = true
    ): List<Long> {
        transition(PipelineStage.SELECT)
        val safeCap = queueSize.coerceIn(1, 200)
        val ratio = if (networkProfile == NetworkProfile.OFFLINE) 0f else onlineMixRatio.coerceIn(0f, 1f)
        val maxOnlineSlots = (safeCap * ratio).toInt()

        val eligible = pool
            .filterNot { isTrackUnavailable(it.trackId) }
            .filter { cand ->
                if (networkProfile == NetworkProfile.OFFLINE) {
                    cand.sources.any { it.tier == SourceTier.LOCAL_FILE || it.tier == SourceTier.CACHED_FILE }
                } else {
                    cand.sources.isNotEmpty()
                }
            }
            .sortedByDescending { it.recommendationScore }

        val selectedIds = ArrayList<Long>(safeCap)
        val seen = HashSet<Long>()
        var onlineCount = 0

        for (cand in eligible) {
            if (selectedIds.size >= safeCap) break
            if (!seen.add(cand.trackId)) continue
            if (cand.isOnlineOnly) {
                if (onlineCount >= maxOnlineSlots) continue
                onlineCount++
            }
            candidateIndex[cand.trackId] = cand
            selectedIds += cand.trackId
        }

        // If local pool was smaller than safeCap and online tracks are allowed, keep within onlineMixRatio
        synchronized(queueTrackIds) {
            if (replaceQueue) {
                queueTrackIds.clear()
                queueTrackIds.addAll(selectedIds)
                currentIndex = if (queueTrackIds.isEmpty()) -1 else 0
            } else {
                val existing = queueTrackIds.toHashSet()
                for (id in selectedIds) {
                    if (existing.add(id)) queueTrackIds.add(id)
                }
            }
        }
        updateQueueStats()
        return selectedIds
    }

    /**
     * Returns true when fewer than 10 upcoming tracks remain so the caller refills the queue.
     */
    fun needsRefill(activeIndex: Int = currentIndex): Boolean {
        val remaining = upcomingCount(activeIndex)
        return remaining < REFILL_THRESHOLD
    }

    fun upcomingCount(activeIndex: Int = currentIndex): Int = synchronized(queueTrackIds) {
        if (queueTrackIds.isEmpty()) return 0
        val idx = activeIndex.coerceAtLeast(0)
        (queueTrackIds.size - 1 - idx).coerceAtLeast(0)
    }

    /**
     * Stage 2: Source selection per track.
     * Orders candidate sources by:
     * 1. Priority tier: LOCAL_FILE > CACHED_FILE > SUBSONIC_SERVER > CC_CATALOG > RADIO_OTHER
     * 2. Healthy & not rate-limited only
     * 3. Within same tier: lower recent failure rate, lower avg buffering time, higher bitrate (capped by network)
     */
    fun selectOrderedSources(
        options: List<TrackSourceOption>,
        networkProfile: NetworkProfile = NetworkProfile.WIFI
    ): List<TrackSourceOption> {
        val filtered = options.filter { opt ->
            val offlineAllowed = opt.tier == SourceTier.LOCAL_FILE || opt.tier == SourceTier.CACHED_FILE
            if (networkProfile == NetworkProfile.OFFLINE && !offlineAllowed) return@filter false
            healthTracker.isHealthy(opt.sourceId) && !healthTracker.isRateLimited(opt.sourceId)
        }

        return filtered.sortedWith(
            compareBy<TrackSourceOption> { it.tier.priorityRank }
                .thenByDescending { opt ->
                    val m = healthTracker.metrics(opt.sourceId)
                    val effectiveBitrate = if (networkProfile.maxBitrateKbps > 0 && opt.tier.priorityRank >= 2) {
                        min(opt.bitrateKbps, networkProfile.maxBitrateKbps)
                    } else {
                        opt.bitrateKbps
                    }
                    // Higher bitrate boosts score; recent failures & slow buffering push source down
                    val bitrateScore = (effectiveBitrate / 320.0).coerceIn(0.0, 1.5)
                    val reliabilityScore = 1.0 - m.failureRate
                    val latencyPenalty = (m.avgBufferingMs / 4_000.0).coerceIn(0.0, 1.0)
                    (reliabilityScore * 2.0) + bitrateScore - latencyPenalty
                }
        )
    }

    /**
     * Stage 3: Late resolution & prefetch window calculation adapted to network profile.
     * - While track N plays: resolve N+1 and N+2 on Wi-Fi (or N+1 on mobile data).
     * - Start prebuffering first 10-20s of N+1 once N is past 50% (65% on mobile data).
     * - Offline: 0 remote resolves, 0 remote prefetches.
     */
    fun computePrefetchPlan(
        activeIndex: Int,
        playbackProgressFraction: Float,
        networkProfile: NetworkProfile
    ): PrefetchPlan {
        if (networkProfile == NetworkProfile.OFFLINE) {
            return PrefetchPlan(
                trackIdsToResolve = emptyList(),
                trackIdToPrebuffer = null,
                prebufferSeconds = 0,
                maxBitrateKbps = 0
            )
        }
        val idsSnapshot = currentQueueIds()
        val toResolve = buildList {
            for (offset in 1..networkProfile.resolveLookaheadCount) {
                val idx = activeIndex + offset
                if (idx in idsSnapshot.indices) add(idsSnapshot[idx])
            }
        }
        val nextId = idsSnapshot.getOrNull(activeIndex + 1)
        val shouldPrebuffer = nextId != null && playbackProgressFraction >= networkProfile.prefetchTriggerProgress
        return PrefetchPlan(
            trackIdsToResolve = toResolve,
            trackIdToPrebuffer = if (shouldPrebuffer) nextId else null,
            prebufferSeconds = if (shouldPrebuffer) networkProfile.prefetchLeadSeconds else 0,
            maxBitrateKbps = networkProfile.maxBitrateKbps
        )
    }

    /**
     * Stage 4: Resolve with retry (once, 1s backoff) + failover to next source + 24h unavailable skip.
     * Never blocks the player on a failing source.
     */
    suspend fun resolveWithFailover(
        trackId: Long,
        sources: List<TrackSourceOption>,
        networkProfile: NetworkProfile = NetworkProfile.WIFI,
        resolver: suspend (TrackSourceOption) -> String?
    ): StageResolveResult {
        val ordered = selectOrderedSources(sources, networkProfile)
        var lastNotice: String? = null
        var totalAttempts = 0

        for ((sourceIdx, source) in ordered.withIndex()) {
            if (sourceIdx > 0) {
                transition(PipelineStage.FAILOVER, trackId = trackId, sourceId = source.sourceId)
            }
            transition(PipelineStage.RESOLVE, trackId = trackId, sourceId = source.sourceId)

            // Try initial attempt + 1 retry with 1s backoff
            for (attempt in 0..1) {
                if (attempt == 1) {
                    delayFn(RETRY_BACKOFF_MS)
                }
                totalAttempts++
                val startMs = clockMs()
                val resolvedUrl = runCatching { resolver(source) }.getOrNull()?.takeIf { it.isNotBlank() }
                val elapsedMs = (clockMs() - startMs).coerceAtLeast(0L)
                if (resolvedUrl != null) {
                    healthTracker.recordSuccess(source.sourceId, bufferingTimeMs = elapsedMs)
                    transition(PipelineStage.BUFFER, trackId = trackId, sourceId = source.sourceId, notice = lastNotice)
                    return StageResolveResult.Resolved(
                        trackId = trackId,
                        source = source,
                        resolvedUrl = resolvedUrl,
                        attemptsUsed = totalAttempts
                    )
                } else {
                    val notice = healthTracker.recordFailure(source.sourceId, bufferingTimeMs = elapsedMs)
                    if (notice != null) lastNotice = notice
                    if (!healthTracker.isHealthy(source.sourceId)) {
                        // Source just tripped 3-failure circuit breaker; fail over immediately
                        break
                    }
                }
            }
        }

        // All sources failed: mark track unavailable for 24h and skip cleanly
        val until = markTrackUnavailable(trackId)
        transition(PipelineStage.SKIP, trackId = trackId, sourceId = null, notice = lastNotice)
        transition(PipelineStage.SELECT, trackId = null, sourceId = null, notice = lastNotice)
        return StageResolveResult.SkippedUnavailable(
            trackId = trackId,
            unavailableUntilMs = until,
            quietNotice = lastNotice
        )
    }

    /**
     * Marks playback active (BUFFER -> PLAY).
     */
    fun onPlaybackStarted(trackId: Long, sourceId: String, bufferingTimeMs: Long = 0L) {
        healthTracker.recordSuccess(sourceId, bufferingTimeMs = bufferingTimeMs)
        transition(PipelineStage.PLAY, trackId = trackId, sourceId = sourceId)
    }

    /**
     * Stage 5: Feedback loop.
     * - Remote plays count as taste signal ONLY after >= 30s OR >= 50% of track (whichever comes first).
     * - Updates source health from buffering time / outcome.
     * - If user skips 2+ tracks in a row, runs [rerankTail] on upcoming queue IDs.
     *
     * Returns true if the play qualifies as a taste-training signal.
     */
    fun recordPlaybackFeedback(
        trackId: Long,
        sourceId: String,
        artistKey: String,
        isRemoteStream: Boolean,
        playedMs: Long,
        trackDurationMs: Long,
        bufferingTimeMs: Long,
        wasSkipped: Boolean,
        activeIndex: Int = currentIndex
    ): Boolean {
        transition(PipelineStage.FEEDBACK, trackId = trackId, sourceId = sourceId)
        healthTracker.recordSuccess(sourceId, bufferingTimeMs = bufferingTimeMs)

        val qualifiesAsSignal = if (!isRemoteStream) {
            !wasSkipped || playedMs >= 15_000L
        } else {
            isQualifyingRemotePlay(playedMs = playedMs, trackDurationMs = trackDurationMs)
        }

        if (wasSkipped && !qualifiesAsSignal) {
            consecutiveSkips++
            if (artistKey.isNotBlank()) {
                if (recentSkippedArtistKeys.size >= 5) recentSkippedArtistKeys.removeFirst()
                recentSkippedArtistKeys.addLast(artistKey.lowercase())
            }
            if (consecutiveSkips >= RERANK_SKIP_STREAK_THRESHOLD) {
                rerankTail(activeIndex = activeIndex, skippedArtists = recentSkippedArtistKeys.toSet())
            }
        } else if (qualifiesAsSignal) {
            consecutiveSkips = 0
            recentSkippedArtistKeys.clear()
        }

        transition(PipelineStage.SELECT, trackId = trackId, sourceId = sourceId)
        return qualifiesAsSignal
    }

    /**
     * Re-ranks upcoming queue IDs after 2+ consecutive skips, pushing tracks from recently
     * skipped artists down and surfacing fresh alternatives higher.
     */
    fun rerankTail(activeIndex: Int, skippedArtists: Set<String>): List<Long> = synchronized(queueTrackIds) {
        val tailStart = (activeIndex + 1).coerceIn(0, queueTrackIds.size)
        if (tailStart >= queueTrackIds.size) return queueTrackIds.toList()
        val head = queueTrackIds.subList(0, tailStart).toList()
        val tail = queueTrackIds.subList(tailStart, queueTrackIds.size).toList()
        val normalizedSkipped = skippedArtists.map { it.lowercase() }.toSet()

        val rerankedTail = tail.sortedByDescending { id ->
            val cand = candidateIndex[id]
            val base = cand?.recommendationScore ?: 0.5
            val penalty = if (cand != null && cand.artistKey.lowercase() in normalizedSkipped) -0.6 else 0.0
            base + penalty
        }

        queueTrackIds.clear()
        queueTrackIds.addAll(head)
        queueTrackIds.addAll(rerankedTail)
        updateQueueStats()
        queueTrackIds.toList()
    }

    private fun transition(
        stage: PipelineStage,
        trackId: Long? = _snapshot.value.activeTrackId,
        sourceId: String? = _snapshot.value.activeSourceId,
        notice: String? = _snapshot.value.quietNotice
    ) {
        _snapshot.value = PipelineSnapshot(
            stage = stage,
            activeTrackId = trackId,
            activeSourceId = sourceId,
            queueSize = synchronized(queueTrackIds) { queueTrackIds.size },
            upcomingRemaining = upcomingCount(currentIndex),
            consecutiveSkips = consecutiveSkips,
            quietNotice = notice
        )
    }

    private fun updateQueueStats() {
        val cur = _snapshot.value
        _snapshot.value = cur.copy(
            queueSize = synchronized(queueTrackIds) { queueTrackIds.size },
            upcomingRemaining = upcomingCount(currentIndex),
            consecutiveSkips = consecutiveSkips
        )
    }

    companion object {
        const val DEFAULT_QUEUE_SIZE = 30
        const val REFILL_THRESHOLD = 10
        const val RETRY_BACKOFF_MS = 1_000L
        const val UNAVAILABLE_TRACK_TTL_MS = 24L * 60L * 60L * 1000L
        const val REMOTE_SIGNAL_MIN_MS = 30_000L
        const val REMOTE_SIGNAL_MIN_FRACTION = 0.50
        const val RERANK_SKIP_STREAK_THRESHOLD = 2

        /**
         * Remote plays count as taste signal only after ~30 seconds OR 50% of the track,
         * whichever comes first. Prevents skipped streams from polluting taste vectors.
         */
        fun isQualifyingRemotePlay(playedMs: Long, trackDurationMs: Long): Boolean {
            if (playedMs <= 0L) return false
            if (playedMs >= REMOTE_SIGNAL_MIN_MS) return true
            if (trackDurationMs > 0L) {
                val halfDuration = (trackDurationMs * REMOTE_SIGNAL_MIN_FRACTION).toLong()
                if (playedMs >= halfDuration) return true
            }
            return false
        }

        /**
         * Maps a [Track] to its ordered [TrackSourceOption] list based on source type and cache presence.
         */
        fun sourceOptionsForTrack(
            track: Track,
            hasLocalCachedCopy: Boolean = false
        ): List<TrackSourceOption> {
            val out = mutableListOf<TrackSourceOption>()
            val resolved = track.resolvedSource()
            when (resolved) {
                is TrackSource.LocalFile -> {
                    out += TrackSourceOption(
                        sourceId = "local",
                        tier = SourceTier.LOCAL_FILE,
                        bitrateKbps = 320,
                        uriHint = track.contentUri.orEmpty()
                    )
                }
                is TrackSource.SelfHosted -> {
                    if (hasLocalCachedCopy) {
                        out += TrackSourceOption(
                            sourceId = "cache",
                            tier = SourceTier.CACHED_FILE,
                            bitrateKbps = 320,
                            uriHint = track.contentUri.orEmpty()
                        )
                    }
                    out += TrackSourceOption(
                        sourceId = "subsonic:${resolved.serverId}",
                        tier = SourceTier.SUBSONIC_SERVER,
                        bitrateKbps = 256,
                        uriHint = track.contentUri.orEmpty()
                    )
                }
                is TrackSource.OpenCatalog -> {
                    if (hasLocalCachedCopy) {
                        out += TrackSourceOption(
                            sourceId = "cache",
                            tier = SourceTier.CACHED_FILE,
                            bitrateKbps = 320,
                            uriHint = track.contentUri.orEmpty()
                        )
                    }
                    val provider = resolved.providerId.lowercase()
                    val tier = if (provider.contains("radio")) SourceTier.RADIO_OTHER else SourceTier.CC_CATALOG
                    out += TrackSourceOption(
                        sourceId = provider.ifBlank { "open_catalog" },
                        tier = tier,
                        bitrateKbps = if (tier == SourceTier.CC_CATALOG) 192 else 128,
                        uriHint = track.contentUri.orEmpty()
                    )
                }
                is TrackSource.PluginStream -> {
                    if (hasLocalCachedCopy) {
                        out += TrackSourceOption(
                            sourceId = "cache",
                            tier = SourceTier.CACHED_FILE,
                            bitrateKbps = 320,
                            uriHint = track.contentUri.orEmpty()
                        )
                    }
                    out += TrackSourceOption(
                        sourceId = "plugin:${resolved.pluginId}",
                        tier = SourceTier.RADIO_OTHER,
                        bitrateKbps = 192,
                        uriHint = track.contentUri.orEmpty()
                    )
                }
                is TrackSource.PodcastEpisodeSource -> {
                    if (hasLocalCachedCopy) {
                        out += TrackSourceOption(
                            sourceId = "cache",
                            tier = SourceTier.CACHED_FILE,
                            bitrateKbps = 320,
                            uriHint = track.contentUri.orEmpty()
                        )
                    }
                    out += TrackSourceOption(
                        sourceId = "podcast",
                        tier = SourceTier.RADIO_OTHER,
                        bitrateKbps = 128,
                        uriHint = track.contentUri.orEmpty()
                    )
                }
            }
            return out
        }
    }
}

/**
 * Process-wide singleton runtime so `MgStreamUriResolver`, `MusicPlaybackService`,
 * and UI layers share live source health metrics, 5-min unhealthy notices, and 24h skip state.
 */
object StreamingPipelineRuntime {
    val engine: StreamingPipelineEngine = StreamingPipelineEngine()
}
