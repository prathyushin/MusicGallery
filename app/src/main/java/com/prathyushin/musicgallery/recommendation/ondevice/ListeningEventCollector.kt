package com.prathyushin.musicgallery.recommendation.ondevice

import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.playback.UnifiedPlaybackCoordinator
import com.prathyushin.musicgallery.radio.HybridEndlessQueueEngine
import com.prathyushin.musicgallery.radio.RadioEventType
import com.prathyushin.musicgallery.radio.SmartQueueDatabase
import com.prathyushin.musicgallery.podcast.PodcastIntelligenceEngine
import com.prathyushin.musicgallery.recommendation.policy.RecommendationPolicy
import java.util.Calendar

/**
 * Single production listening event collector uniting Media3, Native YT Client, and Web Sandbox
 * into `RecoDao`, `SmartQueueDatabase`, and `HybridEndlessQueueEngine`.
 *
 * Guarantees:
 * - Exactly-once logical event ingestion via `UnifiedPlaybackCoordinator.tryFinalizeSessionOnce`.
 * - Every qualified local AND online play/skip/replay reaches `RecoDao` so `RecommendationEngine`
 *   learns from real listening across all playback engines.
 * - Online tracks (`id < 0`) are upserted into `SmartQueueDatabase` rather than silently dropped.
 */
object ListeningEventCollector {

    private val defaultScorer = Scorer()

    data class RecordedSignalResult(
        val recordedToRecoDao: Boolean,
        val reward: Double,
        val stableTrackKey: String,
        val features: List<String>
    )

    fun record(
        track: Track,
        playedMs: Long,
        durationMs: Long,
        isCompleted: Boolean,
        isEarlySkip: Boolean,
        recoDao: RecoDao?,
        smartQueueDb: SmartQueueDatabase? = null,
        prevTrackKey: String? = null,
        isReplay: Boolean = false,
        sessionId: String? = null,
        hourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY),
        nowMs: Long = System.currentTimeMillis(),
        scorer: Scorer = defaultScorer
    ): RecordedSignalResult {
        val stableKey = track.resolvedStableKey()
        // Enforce Music vs Podcast domain separation: Podcasts use PodcastIntelligenceEngine exclusively
        if (PodcastIntelligenceEngine.isPodcastTrack(track)) {
            return RecordedSignalResult(false, 0.0, stableKey, emptyList())
        }
        // Enforce provider policy boundary: never ingest restricted provider content into ML/taste models
        if (!RecommendationPolicy.isTrackEligibleForPersonalization(track)) {
            return RecordedSignalResult(false, 0.0, stableKey, emptyList())
        }
        if (playedMs < 3_000L && !isEarlySkip) {
            return RecordedSignalResult(false, 0.0, stableKey, emptyList())
        }
        if (!sessionId.isNullOrBlank() &&
            !UnifiedPlaybackCoordinator.tryFinalizeSessionOnce(sessionId)
        ) {
            return RecordedSignalResult(false, 0.0, stableKey, emptyList())
        }

        val knownDurationMs = when {
            durationMs > 0L -> durationMs
            track.durationMs > 0L -> track.durationMs
            else -> 0L
        }
        val completion = when {
            knownDurationMs > 0L -> (playedMs.toFloat() / knownDurationMs.toFloat()).coerceIn(0f, 1f)
            isCompleted -> 1f
            else -> 0f
        }
        val isRemote = HybridEndlessQueueEngine.isOnlineTrack(track)
        val slot = slotOf(hourOfDay)
        val detectedLang = HybridEndlessQueueEngine.detectLanguageFamily(track)
        val candidate = track.toRecoCandidate(language = detectedLang)
        val features = candidate.features(slot)

        val reward = if (knownDurationMs > 0L || isCompleted || isEarlySkip) {
            scorer.reward(completion = completion, earlySkip = isEarlySkip, replay = isReplay)
        } else {
            // Unknown duration fallback without fabricating completion ratio
            (if (playedMs >= 60_000L) 0.45 else 0.15) + (if (isReplay) 0.4 else 0.0)
        }

        var wroteReco = false
        if (recoDao != null) {
            val event = PlayEvent(
                trackId = stableKey,
                ts = nowMs,
                completion = completion,
                earlySkip = isEarlySkip,
                replay = isReplay,
                slot = slot,
                features = features,
                prevTrackId = prevTrackKey,
                isRemote = isRemote,
                listenedMs = playedMs
            )
            // Always record skips for local tracks, and record qualified plays for all tracks;
            // for remote early skips, still nudge taste_vectors down slightly via explicit skip event
            // when listenedMs >= 3s so skip learning influences online ranking.
            if (Scorer.countsAsRealPlay(isRemote, completion, playedMs, isEarlySkip)) {
                recoDao.record(event, reward = reward)
                wroteReco = true
            } else if (isRemote && isEarlySkip && playedMs >= 3_000L) {
                recoDao.record(event.copy(isRemote = false), reward = reward)
                wroteReco = true
            }
        }

        if (smartQueueDb != null) {
            runCatching {
                val rowId = smartQueueDb.upsertTrackIdentity(
                    contentKey = stableKey,
                    mediaStoreId = track.id,
                    durationMs = knownDurationMs,
                    artist = track.artist,
                    album = track.album
                )
                val eventType = when {
                    isReplay -> RadioEventType.REPEAT
                    isEarlySkip -> RadioEventType.EARLY_SKIP
                    isCompleted || (knownDurationMs > 0L && completion >= 0.75f) || playedMs >= 60_000L -> RadioEventType.COMPLETE
                    playedMs >= 30_000L -> RadioEventType.PARTIAL
                    else -> null
                }
                if (eventType != null) {
                    smartQueueDb.recordPlaybackEvent(rowId, eventType, playedMs)
                }
            }
        }

        when {
            isEarlySkip -> HybridEndlessQueueEngine.recordEarlySkip(track)
            isCompleted || (knownDurationMs > 0L && completion >= 0.75f) -> HybridEndlessQueueEngine.recordCompletedTrack(track)
        }

        return RecordedSignalResult(
            recordedToRecoDao = wroteReco,
            reward = reward,
            stableTrackKey = stableKey,
            features = features
        )
    }
}
