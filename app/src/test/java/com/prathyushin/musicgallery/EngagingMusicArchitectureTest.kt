package com.prathyushin.musicgallery

import com.prathyushin.musicgallery.data.BalancedScorecardSnapshot
import com.prathyushin.musicgallery.data.DiurnalDaylistEngine
import com.prathyushin.musicgallery.data.HumaneReminderBandit
import com.prathyushin.musicgallery.data.MoodCheckScheduler
import com.prathyushin.musicgallery.data.ReminderCategory
import com.prathyushin.musicgallery.data.ReminderTemplate
import com.prathyushin.musicgallery.data.SessionPromptBudget
import com.prathyushin.musicgallery.radio.AudioOutputRoute
import com.prathyushin.musicgallery.radio.BanditContextInput
import com.prathyushin.musicgallery.radio.FreshShuffleEngine
import com.prathyushin.musicgallery.radio.Int8VectorQuantizer
import com.prathyushin.musicgallery.radio.MultiObjectiveQueueRanker
import com.prathyushin.musicgallery.radio.OnDeviceLinUcbBandit
import com.prathyushin.musicgallery.radio.PlaybackRewardInput
import com.prathyushin.musicgallery.radio.RadioTunerMode
import com.prathyushin.musicgallery.radio.RankerCandidate
import com.prathyushin.musicgallery.radio.RewardShapingEngine
import com.prathyushin.musicgallery.radio.ShuffleAlgorithmMode
import com.prathyushin.musicgallery.radio.StrategyArm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class EngagingMusicArchitectureTest {

    @Test
    fun continuousSkipLatencyCurveMatchesSpecificationPoints() {
        val dur = 210_000L // 3m 30s
        assertEquals(-1.0f, RewardShapingEngine.computeBaseReward(2_000L, dur), 0.001f)
        assertEquals(-0.754f, RewardShapingEngine.computeBaseReward(10_000L, dur), 0.01f)
        assertEquals(-0.587f, RewardShapingEngine.computeBaseReward(30_000L, dur), 0.01f)
        assertEquals(0.023f, RewardShapingEngine.computeBaseReward(75_000L, dur), 0.01f)
        assertEquals(0.971f, RewardShapingEngine.computeBaseReward(210_000L, dur), 0.01f)

        val withSeekBack = RewardShapingEngine.compute(
            PlaybackRewardInput(listenDurationMs = dur, trackDurationMs = dur, seekBackCount = 1)
        )
        assertEquals(1.221f, withSeekBack.totalReward, 0.01f)

        val withReplay = RewardShapingEngine.compute(
            PlaybackRewardInput(listenDurationMs = dur, trackDurationMs = dur, immediateReplayCount = 1)
        )
        assertEquals(1.421f, withReplay.totalReward, 0.01f)

        // Unattended 5+ track discount scales base reward by 0.5x
        val unattended = RewardShapingEngine.compute(
            PlaybackRewardInput(listenDurationMs = dur, trackDurationMs = dur, unattendedConsecutiveTracks = 5)
        )
        assertTrue(unattended.wasDiscountedUnattended)
        assertEquals(0.971f * 0.5f, unattended.baseReward, 0.01f)

        // Exclude from Taste never updates model
        val excluded = RewardShapingEngine.compute(
            PlaybackRewardInput(listenDurationMs = dur, trackDurationMs = dur, excludedFromTaste = true)
        )
        assertFalse(excluded.shouldUpdateModel)
    }

    @Test
    fun symmetricInt8QuantizationPreservesCosineSimilarity() {
        val rng = Random(42)
        val a = Int8VectorQuantizer.projectTo128(FloatArray(128) { rng.nextFloat() * 2f - 1f })
        val b = Int8VectorQuantizer.projectTo128(FloatArray(128) { rng.nextFloat() * 2f - 1f })

        val qa = Int8VectorQuantizer.quantize(a)
        val qb = Int8VectorQuantizer.quantize(b)
        assertEquals(128, qa.data.size)

        var exactDot = 0f
        for (i in 0 until 128) exactDot += a[i] * b[i]
        val quantizedCos = Int8VectorQuantizer.cosineSimilarity(qa.data, qb.data)
        assertTrue("Cosine error too high: ${abs(exactDot - quantizedCos)}", abs(exactDot - quantizedCos) < 0.01f)
    }

    @Test
    fun linUcbBanditMaintainsHealthyEntropyStateSizeAndRoundTrip() {
        val bandit = OnDeviceLinUcbBandit(d = 12, k = 8)
        assertEquals(1.0f, bandit.currentAlpha(), 0.001f)

        val rng = Random(7)
        repeat(120) { step ->
            val ctx = BanditContextInput(
                hourOfDay = step % 24,
                dayOfWeek = step % 7,
                isRaining = (step % 5 == 0),
                outputRoute = AudioOutputRoute.entries[step % 3],
                sessionEnergyEma = rng.nextFloat(),
                noveltyPref = (step % 3 - 1).toFloat()
            ).toUnitVector()
            val scored = bandit.scoreArms(ctx, eligibleArms = StrategyArm.ALL_ARM_IDS)
            val chosenArm = scored.first().first
            val syntheticReward = if (chosenArm == (step % 8)) 0.8f else 0.1f
            bandit.update(chosenArm, ctx, syntheticReward)
        }

        assertEquals(0.6f, bandit.currentAlpha(), 0.001f)
        assertTrue("Entropy should stay healthy (>= 2.2 bits)", bandit.computeArmSelectionEntropy() >= 2.2)

        val snaps = bandit.exportSnapshots()
        assertEquals(8, snaps.size)
        val totalBytes = snaps.sumOf { it.aInvBlob.size + it.bVecBlob.size }
        assertEquals(4_992, totalBytes) // 4.875 KB exact FP32 state

        val restored = OnDeviceLinUcbBandit(d = 12, k = 8).apply { restoreSnapshots(snaps) }
        val testCtx = BanditContextInput(hourOfDay = 21, dayOfWeek = 5).toUnitVector()
        assertEquals(
            bandit.scoreArms(testCtx, eligibleArms = StrategyArm.ALL_ARM_IDS).first().first,
            restored.scoreArms(testCtx, eligibleArms = StrategyArm.ALL_ARM_IDS).first().first
        )
    }

    @Test
    fun freshShuffleAvoidsEarlyRepeatsWithoutDroppingOrInjectingTracks() {
        val now = 1_700_000_000_000L
        val items = (1..20).map { "track_$it" }
        val lastPlayed = mapOf(
            "track_1" to (now - 1_000_000L),
            "track_2" to (now - 2_000_000L),
            "track_3" to (now - 3_000_000L)
        )

        val shuffled = FreshShuffleEngine.shuffle(
            items = items,
            trackIdSelector = { it },
            lastPlayedByTrackId = lastPlayed,
            nowMs = now,
            mode = ShuffleAlgorithmMode.FRESH_SHUFFLE,
            random = Random(123)
        )

        assertEquals(items.toSet(), shuffled.toSet())
        assertEquals(items.size, shuffled.size)

        val freshPenalty = FreshShuffleEngine.scoreRecencyPenalty(shuffled, { it }, lastPlayed, now)
        val worstCasePenalty = FreshShuffleEngine.scoreRecencyPenalty(items, { it }, lastPlayed, now)
        assertTrue("Fresh shuffle should reduce recency penalty", freshPenalty < worstCasePenalty)
    }

    @Test
    fun multiObjectiveRankerEnforcesSnoozeHarmonicAndMmrDiversity() {
        val now = 1_700_000_000_000L
        val vec = Int8VectorQuantizer.quantize(Int8VectorQuantizer.projectTo128(FloatArray(16) { 0.5f })).data
        val candidates = listOf(
            RankerCandidate("t1", "artist_a", "alb_1", vec, 120f, 5, 0.9f, 0.8f, true, 0L),
            RankerCandidate("t2", "artist_a", "alb_1", vec, 121f, 5, 0.88f, 0.78f, true, 0L),
            RankerCandidate("t3", "artist_b", "alb_2", vec, 122f, 6, 0.85f, 0.75f, false, 0L, sourceArm = StrategyArm.HARMONIC_SONIC_MATCH),
            RankerCandidate("t4", "artist_c", "alb_3", vec, 118f, 17, 0.82f, 0.70f, true, 0L),
            RankerCandidate("snoozed", "artist_z", "alb_z", vec, 120f, 5, 1.4f, 1.0f, true, 0L, snoozedUntilMs = now + 10_000L)
        )

        val ranked = MultiObjectiveQueueRanker.rankQueue(
            candidates = candidates,
            sessionCentroidInt8 = vec,
            tunerMode = RadioTunerMode.BLEND,
            nowMs = now,
            limit = 4
        )

        assertFalse("Snoozed track must be excluded", ranked.any { it.candidate.trackId == "snoozed" })
        assertEquals(4, ranked.size)
        // Artist A shouldn't win both slot 0 and slot 1 due to MMR artist demotion
        assertNotEquals(ranked[0].candidate.artistKey, ranked[1].candidate.artistKey)
        // Camelot distance check: 5 (6A) to 6 (7A) is 1, and 5 (6A) to 17 (6B) is 1
        assertEquals(1, MultiObjectiveQueueRanker.camelotDistance(5, 6))
        assertEquals(1, MultiObjectiveQueueRanker.camelotDistance(5, 17))
    }

    @Test
    fun humaneReminderBanditEnforcesUpliftBudgetDiversityAndMoodCheckCadence() {
        val now = 1_700_000_000_000L
        // Causal uplift suppression within 18 hours
        assertFalse(
            HumaneReminderBandit.shouldSendReminder(
                optInEnabled = true,
                lastOrganicAppOpenMs = now - 5L * 3600L * 1000L,
                recentReminderTimestampsMs = emptyList(),
                isQuietHours = false,
                nowMs = now
            )
        )
        // Weekly cap of 2 enforced
        assertFalse(
            HumaneReminderBandit.shouldSendReminder(
                optInEnabled = true,
                lastOrganicAppOpenMs = now - 24L * 3600L * 1000L,
                recentReminderTimestampsMs = listOf(now - 2L * 86_400_000L, now - 4L * 86_400_000L),
                isQuietHours = false,
                nowMs = now
            )
        )
        // Allowed when opted in, outside 18h, under cap, not quiet hours
        assertTrue(
            HumaneReminderBandit.shouldSendReminder(
                optInEnabled = true,
                lastOrganicAppOpenMs = now - 24L * 3600L * 1000L,
                recentReminderTimestampsMs = listOf(now - 3L * 86_400_000L),
                isQuietHours = false,
                nowMs = now
            )
        )

        // Category diversity + recovering novelty decay
        val templates = listOf(
            ReminderTemplate("a", ReminderCategory.DAYLIST_READY, "Daylist", "Ready", 1.0, now - 86_400_000L),
            ReminderTemplate("b", ReminderCategory.WEEKLY_MICRO_RECAP, "Recap", "Ready", 1.0, 0L)
        )
        val picked = HumaneReminderBandit.selectBestTemplate(templates, ReminderCategory.DAYLIST_READY, now)
        assertEquals("b", picked?.id)

        // Mood check every 20 sessions
        assertFalse(MoodCheckScheduler.shouldPromptMoodCheck(19, 0))
        assertTrue(MoodCheckScheduler.shouldPromptMoodCheck(20, 0))
        assertFalse(MoodCheckScheduler.shouldPromptMoodCheck(25, 20))
        assertTrue(MoodCheckScheduler.shouldPromptMoodCheck(40, 20))

        // Diurnal title synthesis & Scorecard health flags
        val title = DiurnalDaylistEngine.synthesizeVibeTitle(17, 2, 0.30f, "Lo-Fi", isRaining = true)
        assertTrue(title.contains("Rainy") && title.contains("Golden Hour"))

        val scorecard = BalancedScorecardSnapshot(
            earlySkipRateUnder10s = 0.18,
            sessionCompletionRate = 0.78,
            armSelectionEntropyBits = 2.65,
            medianTimeToFirstFrameMs = 92L,
            moodMatchPositiveRate = 0.88,
            snoozeOrExcludeRate = 0.03,
            widgetOrDaylistShare = 0.24
        )
        assertTrue(scorecard.isEarlySkipHealthy && scorecard.isEntropyHealthy && scorecard.isLatencyHealthy)
    }

    @Test
    fun vibeSamplesPreviewUses15SecondWindowInsteadOfFullDuration() {
        val fullPreview = RewardShapingEngine.compute(
            PlaybackRewardInput(
                listenDurationMs = 15_000L,
                trackDurationMs = 210_000L,
                isPreviewClip = true,
                previewWindowMs = 15_000L
            )
        )
        assertEquals(0.971f, fullPreview.baseReward, 0.01f)

        val quickSwipe = RewardShapingEngine.compute(
            PlaybackRewardInput(
                listenDurationMs = 2_500L,
                trackDurationMs = 210_000L,
                isPreviewClip = true,
                previewWindowMs = 15_000L
            )
        )
        assertEquals(-0.534f, quickSwipe.baseReward, 0.02f)
    }

    @Test
    fun discountedLinUcbAdaptsAfterTasteFlipAndInt8GuardsZeroVectors() {
        val discounted = OnDeviceLinUcbBandit(d = 12, k = 8, discountGamma = 0.98f)
        val ctx = BanditContextInput(hourOfDay = 20, dayOfWeek = 4).toUnitVector()

        // First 80 steps: arm 0 is strongly rewarded, arm 3 is disliked
        repeat(80) {
            discounted.update(0, ctx, 1.0f)
            discounted.update(3, ctx, -0.8f)
        }
        assertEquals(0, discounted.scoreArms(ctx, alpha = 0.1f, eligibleArms = setOf(0, 3)).first().first)

        // Taste flips: next 100 steps arm 3 is loved, arm 0 is skipped
        repeat(100) {
            discounted.update(0, ctx, -0.9f)
            discounted.update(3, ctx, 1.0f)
        }
        assertEquals(3, discounted.scoreArms(ctx, alpha = 0.1f, eligibleArms = setOf(0, 3)).first().first)

        // Zero vector guard in Int8VectorQuantizer
        val zeroQ = Int8VectorQuantizer.quantize(FloatArray(128))
        assertFalse(zeroQ.scale.isNaN())
        assertEquals(0f, Int8VectorQuantizer.cosineSimilarity(zeroQ.data, zeroQ.data), 0.0001f)

        // SessionPromptBudget prevents stacked modals/banners
        val budget = SessionPromptBudget(maxModalPromptsPerSession = 1)
        assertTrue(budget.tryConsumePromptSlot())
        assertFalse(budget.tryConsumePromptSlot())
        budget.resetForNewSession()
        assertTrue(budget.tryConsumePromptSlot())
    }
}
