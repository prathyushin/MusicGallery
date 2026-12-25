package com.prathyushin.musicgallery.playback

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamingPipelineEngineTest {

    @Test
    fun stage1SelectsIdOnlyQueueRespectingOnlineMixRatioOfflineFilterAndRefillThreshold() {
        val engine = StreamingPipelineEngine()
        val pool = (1..20).map { i ->
            PipelineCandidate(
                trackId = i.toLong(),
                artistKey = "local_$i",
                isOnlineOnly = false,
                recommendationScore = 0.50 + (i * 0.01),
                sources = listOf(TrackSourceOption("local", SourceTier.LOCAL_FILE, 320))
            )
        } + (101..120).map { i ->
            PipelineCandidate(
                trackId = i.toLong(),
                artistKey = "online_$i",
                isOnlineOnly = true,
                recommendationScore = 0.90 + ((i - 100) * 0.001),
                sources = listOf(TrackSourceOption("audius", SourceTier.CC_CATALOG, 192))
            )
        }

        // Online mix = 30% of 30 => max 9 online tracks, remaining 20 local
        val queueIds = engine.selectQueueCandidates(
            pool = pool,
            onlineMixRatio = 0.30f,
            queueSize = 30,
            networkProfile = NetworkProfile.WIFI
        )
        assertEquals(29, queueIds.size)
        val onlineSelected = queueIds.count { it >= 100L }
        assertEquals(9, onlineSelected)

        // Refill triggers when fewer than 10 upcoming tracks remain
        assertFalse(engine.needsRefill(activeIndex = 0))
        assertTrue(engine.needsRefill(activeIndex = 20)) // 8 remaining < 10

        // Offline filters pool strictly to local/cached tracks
        val offlineIds = engine.selectQueueCandidates(
            pool = pool,
            onlineMixRatio = 0.50f,
            queueSize = 30,
            networkProfile = NetworkProfile.OFFLINE
        )
        assertTrue(offlineIds.all { it < 100L })
    }

    @Test
    fun stage2OrdersSourcesByPriorityBitrateFailureRateAndBufferingLatency() {
        var now = 10_000L
        val health = SourceHealthTracker(clockMs = { now })
        val engine = StreamingPipelineEngine(healthTracker = health, clockMs = { now })

        // Same tier (CC_CATALOG): audius is fast & reliable, fma has failures & slow buffering
        repeat(5) { health.recordSuccess("audius", bufferingTimeMs = 200L) }
        repeat(2) { health.recordFailure("fma", bufferingTimeMs = 2500L) }
        health.recordSuccess("fma", bufferingTimeMs = 2200L)

        val options = listOf(
            TrackSourceOption("radio", SourceTier.RADIO_OTHER, 128),
            TrackSourceOption("fma", SourceTier.CC_CATALOG, 192),
            TrackSourceOption("audius", SourceTier.CC_CATALOG, 256),
            TrackSourceOption("subsonic", SourceTier.SUBSONIC_SERVER, 256),
            TrackSourceOption("cache", SourceTier.CACHED_FILE, 320),
            TrackSourceOption("local", SourceTier.LOCAL_FILE, 320)
        )

        val ordered = engine.selectOrderedSources(options, NetworkProfile.WIFI)
        assertEquals(
            listOf("local", "cache", "subsonic", "audius", "fma", "radio"),
            ordered.map { it.sourceId }
        )

        // Rolling 20-attempt window caps at 20
        repeat(25) { health.recordSuccess("audius", bufferingTimeMs = 150L) }
        assertEquals(20, health.metrics("audius").windowSize)
    }

    @Test
    fun stage3ComputesNetworkAdaptivePrefetchAndProtectsFinishedOrLikedCacheEntries() {
        val engine = StreamingPipelineEngine()
        val pool = (1..15).map { i ->
            PipelineCandidate(
                trackId = i.toLong(),
                artistKey = "a$i",
                isOnlineOnly = false,
                recommendationScore = 1.0 - i * 0.01,
                sources = listOf(TrackSourceOption("local", SourceTier.LOCAL_FILE, 320))
            )
        }
        engine.selectQueueCandidates(pool, queueSize = 15)

        // Wi-Fi past 50% resolves N+1 & N+2 and prebuffers 15s of N+1
        val wifiPlan = engine.computePrefetchPlan(activeIndex = 2, playbackProgressFraction = 0.55f, networkProfile = NetworkProfile.WIFI)
        assertEquals(listOf(4L, 5L), wifiPlan.trackIdsToResolve)
        assertEquals(4L, wifiPlan.trackIdToPrebuffer)
        assertEquals(15, wifiPlan.prebufferSeconds)
        assertEquals(320, wifiPlan.maxBitrateKbps)

        // Mobile data resolves only N+1, caps at 128 kbps, and does not prebuffer at 55% (< 65%)
        val mobilePlan = engine.computePrefetchPlan(activeIndex = 2, playbackProgressFraction = 0.55f, networkProfile = NetworkProfile.MOBILE_DATA)
        assertEquals(listOf(4L), mobilePlan.trackIdsToResolve)
        assertNull(mobilePlan.trackIdToPrebuffer)
        assertEquals(128, mobilePlan.maxBitrateKbps)

        // Offline resolves & prebuffers nothing
        val offlinePlan = engine.computePrefetchPlan(activeIndex = 2, playbackProgressFraction = 0.80f, networkProfile = NetworkProfile.OFFLINE)
        assertTrue(offlinePlan.trackIdsToResolve.isEmpty())
        assertNull(offlinePlan.trackIdToPrebuffer)

        // LRU cache retention evicts unprotected entries before finished/liked tracks
        val entries = listOf(
            CachedTrackEntry(1L, sizeBytes = 5_000_000L, lastAccessedEpochMs = 100L, finished = true, liked = false),
            CachedTrackEntry(2L, sizeBytes = 5_000_000L, lastAccessedEpochMs = 200L, finished = false, liked = true),
            CachedTrackEntry(3L, sizeBytes = 5_000_000L, lastAccessedEpochMs = 300L, finished = false, liked = false)
        )
        val evicted = TrackCacheRetentionPolicy.selectEvictionsForCap(entries, maxBytes = 10_000_000L)
        assertEquals(listOf(3L), evicted)
    }

    @Test
    fun stage4RetriesWithBackoffFailsOverMarks24hUnavailableAndTrips5MinCircuitBreaker() = runBlocking {
        var now = 1_000_000L
        val delays = mutableListOf<Long>()
        val health = SourceHealthTracker(clockMs = { now })
        val engine = StreamingPipelineEngine(
            healthTracker = health,
            clockMs = { now },
            delayFn = { ms -> delays += ms; now += ms }
        )

        val sources = listOf(
            TrackSourceOption("subsonic", SourceTier.SUBSONIC_SERVER, 256),
            TrackSourceOption("audius", SourceTier.CC_CATALOG, 192)
        )

        // First source fails twice (initial + 1s retry), then fails over to second source and succeeds
        val res = engine.resolveWithFailover(trackId = 77L, sources = sources) { opt ->
            if (opt.sourceId == "audius") "https://audius.example/77.mp3" else null
        }
        assertTrue(res is StageResolveResult.Resolved)
        val resolved = res as StageResolveResult.Resolved
        assertEquals("audius", resolved.source.sourceId)
        assertEquals(3, resolved.attemptsUsed)
        assertEquals(listOf(1_000L), delays)

        // 3rd consecutive failure on subsonic trips 5-minute unhealthy cooldown with quiet notice
        val notice = health.recordFailure("subsonic")
        assertNotNull(notice)
        assertFalse(health.isHealthy("subsonic"))
        now += SourceHealthTracker.UNHEALTHY_COOLDOWN_MS + 1L
        assertTrue(health.isHealthy("subsonic"))

        // When all sources fail, track is skipped and marked unavailable for 24h
        val skipped = engine.resolveWithFailover(trackId = 88L, sources = sources) { null }
        assertTrue(skipped is StageResolveResult.SkippedUnavailable)
        assertTrue(engine.isTrackUnavailable(88L))
        now += StreamingPipelineEngine.UNAVAILABLE_TRACK_TTL_MS + 1L
        assertFalse(engine.isTrackUnavailable(88L))
    }

    @Test
    fun stage5EnforcesRemoteSignalThresholdAndReranksTailAfterTwoConsecutiveSkips() {
        // Remote play signal: >= 30s OR >= 50% of track, whichever comes first
        assertFalse(StreamingPipelineEngine.isQualifyingRemotePlay(playedMs = 15_000L, trackDurationMs = 180_000L))
        assertTrue(StreamingPipelineEngine.isQualifyingRemotePlay(playedMs = 30_000L, trackDurationMs = 180_000L))
        assertTrue(StreamingPipelineEngine.isQualifyingRemotePlay(playedMs = 20_000L, trackDurationMs = 40_000L))

        val engine = StreamingPipelineEngine()
        val pool = listOf(
            PipelineCandidate(1L, "artist_a", true, 0.95, listOf(TrackSourceOption("audius", SourceTier.CC_CATALOG))),
            PipelineCandidate(2L, "artist_a", true, 0.90, listOf(TrackSourceOption("audius", SourceTier.CC_CATALOG))),
            PipelineCandidate(3L, "artist_a", true, 0.85, listOf(TrackSourceOption("audius", SourceTier.CC_CATALOG))),
            PipelineCandidate(4L, "artist_b", true, 0.70, listOf(TrackSourceOption("audius", SourceTier.CC_CATALOG)))
        )
        engine.selectQueueCandidates(pool, onlineMixRatio = 1.0f, queueSize = 10)
        assertEquals(listOf(1L, 2L, 3L, 4L), engine.currentQueueIds())

        // Skip 1 (5s played on 180s remote track -> not a qualifying signal)
        val sig1 = engine.recordPlaybackFeedback(1L, "audius", "artist_a", true, 5_000L, 180_000L, 120L, wasSkipped = true, activeIndex = 0)
        assertFalse(sig1)
        // Skip 2 triggers rerankTail -> artist_b (track 4) jumps ahead of skipped artist_a (track 3)
        val sig2 = engine.recordPlaybackFeedback(2L, "audius", "artist_a", true, 4_000L, 180_000L, 110L, wasSkipped = true, activeIndex = 1)
        assertFalse(sig2)
        assertEquals(listOf(1L, 2L, 4L, 3L), engine.currentQueueIds())
    }
}
