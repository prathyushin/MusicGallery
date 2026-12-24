package com.prathyushin.musicgallery.radio

import kotlin.math.exp

/**
 * Continuous Skip-Latency Reward Shaping Engine.
 *
 * Separates visceral sub-3-second rejections (`-1.0`) from smooth partial-to-full listening
 * progression (`2 / (1 + e^(-6.5 * (p - 0.35))) - 1`), layers capped high-intent micro-interaction
 * rewards (chorus seek-backs, immediate replays, queue-next adds, explicit likes), discounts
 * unattended background playback (0.5x when screen stays off >= 5 consecutive tracks with zero
 * transport events), and respects explicit `excludedFromTaste` opt-outs.
 */
data class PlaybackRewardInput(
    val listenDurationMs: Long,
    val trackDurationMs: Long,
    val seekBackCount: Int = 0,
    val immediateReplayCount: Int = 0,
    val queuedNext: Boolean = false,
    val explicitLike: Int = 0, // -1 = dislike/snooze, 0 = none, +1 = like
    val unattendedConsecutiveTracks: Int = 0,
    val excludedFromTaste: Boolean = false,
    val isPreviewClip: Boolean = false,
    val previewWindowMs: Long = 15_000L
)

data class ComputedRewardResult(
    val baseReward: Float,
    val totalReward: Float,
    val completionFraction: Float,
    val wasDiscountedUnattended: Boolean,
    val shouldUpdateModel: Boolean
)

object RewardShapingEngine {
    const val VISCERAL_SKIP_MS = 3_000L
    const val MIN_DURATION_FOR_VISCERAL_MS = 30_000L
    const val UNATTENDED_TRACK_THRESHOLD = 5
    const val UNATTENDED_DISCOUNT_FACTOR = 0.5f

    const val MIN_TOTAL_REWARD = -1.0f
    const val MAX_TOTAL_REWARD = 1.5f

    fun computeBaseReward(listenDurationMs: Long, trackDurationMs: Long): Float {
        if (trackDurationMs <= 0L) return 0f
        if (listenDurationMs < VISCERAL_SKIP_MS && trackDurationMs > MIN_DURATION_FOR_VISCERAL_MS) {
            return -1.0f
        }
        val p = (listenDurationMs.toDouble() / trackDurationMs.toDouble()).coerceIn(0.0, 1.0)
        val logistic = 2.0 / (1.0 + exp(-6.5 * (p - 0.35))) - 1.0
        return logistic.toFloat().coerceIn(-1.0f, 1.0f)
    }

    fun compute(input: PlaybackRewardInput): ComputedRewardResult {
        // For 15-second Vibe Samples previews, evaluate against the preview window so a full
        // 15s chorus listen scores +0.971 instead of being penalized as an early skip of a 210s track.
        val effectiveDurationMs = if (input.isPreviewClip) {
            input.previewWindowMs.coerceAtLeast(1_000L)
        } else {
            input.trackDurationMs
        }
        val completion = if (effectiveDurationMs > 0L) {
            (input.listenDurationMs.toFloat() / effectiveDurationMs.toFloat()).coerceIn(0f, 1f)
        } else 0f

        val rawBase = computeBaseReward(input.listenDurationMs, effectiveDurationMs)
        val unattended = input.unattendedConsecutiveTracks >= UNATTENDED_TRACK_THRESHOLD
        val effectiveBase = if (unattended) rawBase * UNATTENDED_DISCOUNT_FACTOR else rawBase

        val seekBonus = 0.25f * input.seekBackCount.coerceIn(0, 3)
        val replayBonus = 0.45f * input.immediateReplayCount.coerceIn(0, 2)
        val queueBonus = if (input.queuedNext) 0.35f else 0f
        val likeBonus = when {
            input.explicitLike > 0 -> 0.60f
            input.explicitLike < 0 -> -0.60f
            else -> 0f
        }

        val total = (effectiveBase + seekBonus + replayBonus + queueBonus + likeBonus)
            .coerceIn(MIN_TOTAL_REWARD, MAX_TOTAL_REWARD)

        return ComputedRewardResult(
            baseReward = effectiveBase,
            totalReward = total,
            completionFraction = completion,
            wasDiscountedUnattended = unattended,
            shouldUpdateModel = !input.excludedFromTaste
        )
    }
}
