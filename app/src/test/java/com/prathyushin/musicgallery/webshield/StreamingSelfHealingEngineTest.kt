package com.prathyushin.musicgallery.webshield

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StreamingSelfHealingEngineTest {

    @Test
    fun stalledPlaybackAndCompetingAudioAreAutoRepairedLocally() = runBlocking {
        var rewarmed = false
        var reloadedId: String? = null
        var audioResolved = false

        val report = StreamingSelfHealingEngine.diagnoseAndAutoFix(
            issueType = StreamingIssueType.WONT_PLAY,
            snapshot = EngineHealthSnapshot(
                hasWebView = true,
                isEngineWarm = false,
                activeVideoId = "malare12345",
                isPlaying = false,
                isBuffering = true,
                pendingAutoPlay = true,
                queuedTrackCount = 5,
                isMedia3Competing = true
            ),
            onClearAndRewarmEngine = { rewarmed = true },
            onReloadActiveTrack = { reloadedId = it },
            onResolveCompetingAudio = { audioResolved = true },
            onMergeQueueTracks = {},
            networkProbe = { true to "42ms · HTTP 204" },
            catalogProbe = { 6 },
            mainDispatcher = Dispatchers.Unconfined
        )

        assertEquals(CheckStatus.FIXED, report.overallStatus)
        assertTrue(rewarmed)
        assertEquals("malare12345", reloadedId)
        assertTrue(audioResolved)
        assertTrue(report.checks.any { it.title == "Locked Playback Engine" && it.status == CheckStatus.FIXED })
    }

    @Test
    fun offlineNetworkIsDiagnosedClearlyAsActionNeeded() = runBlocking {
        val report = StreamingSelfHealingEngine.diagnoseAndAutoFix(
            issueType = StreamingIssueType.SEARCH_OR_IMPORT,
            snapshot = EngineHealthSnapshot(
                hasWebView = true,
                isEngineWarm = true,
                activeVideoId = null,
                isPlaying = false,
                isBuffering = false,
                pendingAutoPlay = false,
                queuedTrackCount = 0,
                isMedia3Competing = false
            ),
            onClearAndRewarmEngine = {},
            onReloadActiveTrack = {},
            onResolveCompetingAudio = {},
            onMergeQueueTracks = {},
            networkProbe = { false to "UnknownHostException" },
            mainDispatcher = Dispatchers.Unconfined
        )

        assertEquals(CheckStatus.ACTION_NEEDED, report.overallStatus)
        assertTrue(report.checks.any { it.status == CheckStatus.ACTION_NEEDED && it.rootCause.contains("UnknownHostException") })
    }

    @Test
    fun brokenQueueAutomaticallyFetchesAndInjectsRelatedTracks() = runBlocking {
        var injectedCount = 0
        val report = StreamingSelfHealingEngine.diagnoseAndAutoFix(
            issueType = StreamingIssueType.QUEUE_BROKEN,
            snapshot = EngineHealthSnapshot(
                hasWebView = true,
                isEngineWarm = true,
                activeVideoId = "seedTrack123",
                isPlaying = true,
                isBuffering = false,
                pendingAutoPlay = false,
                queuedTrackCount = 1,
                isMedia3Competing = false
            ),
            onClearAndRewarmEngine = {},
            onReloadActiveTrack = {},
            onResolveCompetingAudio = {},
            onMergeQueueTracks = { injectedCount = it.size },
            networkProbe = { true to "35ms · HTTP 204" },
            catalogProbe = { 5 },
            queueProbe = {
                listOf(
                    YtClientTrack("nextTrack001", "Next Song 1", "Artist A", ""),
                    YtClientTrack("nextTrack002", "Next Song 2", "Artist B", "")
                )
            },
            mainDispatcher = Dispatchers.Unconfined
        )

        assertEquals(CheckStatus.FIXED, report.overallStatus)
        assertEquals(2, injectedCount)
        assertTrue(report.checks.any { it.title == "Up Next Queue Builder" && it.status == CheckStatus.FIXED })
    }
}
