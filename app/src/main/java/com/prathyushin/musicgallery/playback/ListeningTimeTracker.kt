package com.prathyushin.musicgallery.playback

/**
 * Result emitted when a real listening segment is ready to be recorded in Stats.
 */
data class ListeningFlush(
    val trackId: Long,
    val listenedMs: Long,
    val countsAsPlay: Boolean
)

/**
 * Accurate real-time listening time tracker.
 *
 * Counts ONLY actual elapsed playback time while [isPlaying] is `true`.
 * Tapping a song or pressing Next/Previous immediately does NOT log the track's full
 * duration — sub-threshold taps (< [MIN_LOGGABLE_MS]) are ignored completely, and
 * partial listens record the exact milliseconds actually heard.
 */
class ListeningTimeTracker(
    private val minLoggableMs: Long = MIN_LOGGABLE_MS,
    private val minPlayCountMs: Long = MIN_PLAY_COUNT_MS,
    private val maxTickDeltaMs: Long = MAX_TICK_DELTA_MS
) {
    private var activeTrackId: Long? = null
    private var activeTrackDurationMs: Long = 0L
    private var currentlyPlaying: Boolean = false
    private var lastTickRealtimeMs: Long? = null
    private var unFlushedMs: Long = 0L
    private var sessionTotalMs: Long = 0L
    private var playAlreadyCountedForSession: Boolean = false

    val currentAccumulatedSessionMs: Long
        get() = sessionTotalMs

    /**
     * Call whenever playback state (`isPlaying`) or the active track changes.
     * Returns a [ListeningFlush] if the previous track accumulated at least [minLoggableMs].
     */
    @Synchronized
    fun onPlaybackStateChanged(
        trackId: Long?,
        trackDurationMs: Long,
        isPlaying: Boolean,
        nowRealtimeMs: Long
    ): ListeningFlush? {
        advanceClock(nowRealtimeMs)

        val trackChanged = trackId != activeTrackId
        val emitted = if (trackChanged) {
            drainFlushLocked()
        } else {
            null
        }

        if (trackChanged) {
            activeTrackId = trackId
            activeTrackDurationMs = trackDurationMs.coerceAtLeast(0L)
            unFlushedMs = 0L
            sessionTotalMs = 0L
            playAlreadyCountedForSession = false
        } else if (trackDurationMs > 0L && activeTrackDurationMs <= 0L) {
            activeTrackDurationMs = trackDurationMs
        }

        currentlyPlaying = isPlaying && activeTrackId != null
        lastTickRealtimeMs = if (currentlyPlaying) nowRealtimeMs else null
        return emitted
    }

    /**
     * Periodic tick (e.g. every 250ms–1000ms while playing) to accumulate real listening time.
     */
    @Synchronized
    fun onTick(nowRealtimeMs: Long) {
        advanceClock(nowRealtimeMs)
    }

    /**
     * Flushes any accumulated listening time for the active track (e.g. on app pause/stop or dispose)
     * without resetting the session's play-count deduplication flag if the same track resumes.
     */
    @Synchronized
    fun flush(nowRealtimeMs: Long): ListeningFlush? {
        advanceClock(nowRealtimeMs)
        return drainFlushLocked()
    }

    private fun advanceClock(nowRealtimeMs: Long) {
        if (!currentlyPlaying || activeTrackId == null) {
            lastTickRealtimeMs = null
            return
        }
        val prev = lastTickRealtimeMs
        if (prev != null && nowRealtimeMs > prev) {
            val delta = (nowRealtimeMs - prev).coerceIn(0L, maxTickDeltaMs)
            unFlushedMs += delta
            sessionTotalMs += delta
        }
        lastTickRealtimeMs = nowRealtimeMs
    }

    private fun drainFlushLocked(): ListeningFlush? {
        val id = activeTrackId ?: return null
        val ms = unFlushedMs
        if (ms < minLoggableMs) {
            return null
        }
        unFlushedMs = 0L
        val playThreshold = computePlayCountThreshold(activeTrackDurationMs)
        val shouldCountPlay = !playAlreadyCountedForSession && sessionTotalMs >= playThreshold
        if (shouldCountPlay) {
            playAlreadyCountedForSession = true
        }
        return ListeningFlush(
            trackId = id,
            listenedMs = ms,
            countsAsPlay = shouldCountPlay
        )
    }

    private fun computePlayCountThreshold(trackDurationMs: Long): Long {
        if (trackDurationMs in 1L until (minPlayCountMs * 2L)) {
            return (trackDurationMs / 2L).coerceAtLeast(minLoggableMs)
        }
        return minPlayCountMs
    }

    companion object {
        const val MIN_LOGGABLE_MS = 5_000L
        const val MIN_PLAY_COUNT_MS = 15_000L
        const val MAX_TICK_DELTA_MS = 5_000L
    }
}
