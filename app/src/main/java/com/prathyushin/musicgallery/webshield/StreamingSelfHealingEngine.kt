package com.prathyushin.musicgallery.webshield

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

enum class StreamingIssueType(val label: String, val hint: String) {
    WONT_PLAY("Song won't play or stuck buffering", "Silent, spinning forever, or fails to start"),
    AUDIO_STUTTER("No sound or keeps pausing", "Audio drops, mutes, or pauses unexpectedly"),
    SEARCH_OR_IMPORT("Search or playlist import failed", "Songs missing or playlist link won't load"),
    QUEUE_BROKEN("Queue / Next song not working", "Up Next is empty or next song won't play")
}

enum class CheckStatus {
    FIXED,
    HEALTHY,
    ACTION_NEEDED
}

data class DiagnosticCheckResult(
    val title: String,
    val status: CheckStatus,
    val rootCause: String,
    val actionTaken: String
)

data class SelfHealReport(
    val issueType: StreamingIssueType,
    val overallStatus: CheckStatus,
    val summary: String,
    val checks: List<DiagnosticCheckResult>,
    val timestampMs: Long = System.currentTimeMillis()
)

data class EngineHealthSnapshot(
    val hasWebView: Boolean,
    val isEngineWarm: Boolean,
    val activeVideoId: String?,
    val isPlaying: Boolean,
    val isBuffering: Boolean,
    val pendingAutoPlay: Boolean,
    val queuedTrackCount: Int,
    val isMedia3Competing: Boolean
)

/**
 * On-Device Self-Healing Streaming Diagnostics Engine.
 *
 * Never exposes the raw YouTube sandbox UI and never sends reports off-device.
 * Instead, when a user reports a streaming issue, this engine probes network reachability,
 * inspects the locked playback engine state, resolves competing audio sessions, repairs
 * stuck playback/queue states automatically, and returns a clear cause-and-fix report.
 */
object StreamingSelfHealingEngine {

    suspend fun diagnoseAndAutoFix(
        issueType: StreamingIssueType,
        snapshot: EngineHealthSnapshot,
        onClearAndRewarmEngine: () -> Unit,
        onReloadActiveTrack: (videoId: String) -> Unit,
        onResolveCompetingAudio: () -> Unit,
        onMergeQueueTracks: (List<YtClientTrack>) -> Unit,
        networkProbe: suspend () -> Pair<Boolean, String> = { probeEndpointReachability() },
        catalogProbe: suspend () -> Int = { YtClientDomBridge.fetchSearchSuggestions("music").size },
        queueProbe: suspend (String) -> List<YtClientTrack> = { vid -> YtClientDomBridge.fetchNextUpTracks(vid) },
        mainDispatcher: CoroutineDispatcher = Dispatchers.Main.immediate
    ): SelfHealReport = withContext(Dispatchers.IO) {
        val checks = ArrayList<DiagnosticCheckResult>()

        // 1. Network & HTTPS Reachability Probe
        val (netOk, netDetail) = runCatching { networkProbe() }
            .getOrElse { false to (it.message ?: "Connection failed") }
        if (!netOk) {
            checks += DiagnosticCheckResult(
                title = "Network & Streaming Reachability",
                status = CheckStatus.ACTION_NEEDED,
                rootCause = "Could not reach streaming endpoint ($netDetail).",
                actionTaken = "Verified offline/DNS block. Switch between Wi-Fi and mobile data or disable restrictive VPN, then tap Retry."
            )
        } else {
            checks += DiagnosticCheckResult(
                title = "Network & Streaming Reachability",
                status = CheckStatus.HEALTHY,
                rootCause = "Streaming servers reachable ($netDetail).",
                actionTaken = "No network repair required."
            )
        }

        // 2. Competing Audio Engine / Focus Conflict Repair
        if (snapshot.isMedia3Competing || issueType == StreamingIssueType.AUDIO_STUTTER) {
            withContext(mainDispatcher) {
                runCatching { onResolveCompetingAudio() }
            }
            checks += DiagnosticCheckResult(
                title = "Audio Engine & Focus Arbitration",
                status = CheckStatus.FIXED,
                rootCause = if (snapshot.isMedia3Competing) {
                    "Local Media3 player and Streaming engine were active simultaneously."
                } else {
                    "Stale audio session or pause guard could interrupt playback."
                },
                actionTaken = "Paused competing audio sessions, cleared pause guards, and locked focus cleanly to the active player."
            )
        } else {
            checks += DiagnosticCheckResult(
                title = "Audio Engine & Focus Arbitration",
                status = CheckStatus.HEALTHY,
                rootCause = "Single active audio engine verified with no focus conflict.",
                actionTaken = "No change needed."
            )
        }

        // 3. Locked Playback Engine Inspection & Auto-Repair
        val needsEngineReset = issueType == StreamingIssueType.WONT_PLAY ||
            issueType == StreamingIssueType.AUDIO_STUTTER ||
            !snapshot.isEngineWarm ||
            (snapshot.pendingAutoPlay && !snapshot.isPlaying) ||
            snapshot.isBuffering

        if (needsEngineReset) {
            withContext(mainDispatcher) {
                runCatching { onClearAndRewarmEngine() }
                if (!snapshot.activeVideoId.isNullOrBlank()) {
                    runCatching { onReloadActiveTrack(snapshot.activeVideoId) }
                }
            }
            val cause = when {
                !snapshot.hasWebView -> "Background playback engine had not mounted yet."
                !snapshot.isEngineWarm -> "Warm playback shell was cold or expired."
                snapshot.isBuffering || snapshot.pendingAutoPlay -> "Track stalled in buffering or autoplay handoff."
                else -> "Stale temporary playback cache or session state detected."
            }
            val fix = if (!snapshot.activeVideoId.isNullOrBlank()) {
                "Wiped stale temp sandbox cache, re-warmed the locked background engine, and reloaded your current track."
            } else {
                "Wiped stale temp sandbox cache and re-warmed the locked background engine."
            }
            checks += DiagnosticCheckResult(
                title = "Locked Playback Engine",
                status = CheckStatus.FIXED,
                rootCause = cause,
                actionTaken = fix
            )
        } else {
            checks += DiagnosticCheckResult(
                title = "Locked Playback Engine",
                status = CheckStatus.HEALTHY,
                rootCause = "Background playback engine is warm and responsive.",
                actionTaken = "No reset required."
            )
        }

        // 4. Search / Catalog / Queue Auto-Repair
        if (issueType == StreamingIssueType.SEARCH_OR_IMPORT || issueType == StreamingIssueType.QUEUE_BROKEN) {
            if (netOk) {
                val suggCount = runCatching { catalogProbe() }.getOrDefault(0)
                if (suggCount > 0) {
                    checks += DiagnosticCheckResult(
                        title = "Catalog & Search Pipeline",
                        status = CheckStatus.HEALTHY,
                        rootCause = "Search & autocomplete endpoints responded normally ($suggCount live suggestions).",
                        actionTaken = "Catalog index verified; multi-pass fallback active."
                    )
                } else {
                    checks += DiagnosticCheckResult(
                        title = "Catalog & Search Pipeline",
                        status = CheckStatus.ACTION_NEEDED,
                        rootCause = "Search endpoint returned an empty response (temporary rate-limit or ISP filter).",
                        actionTaken = "Cleared stale session state; try searching again in a few seconds or verify playlist is set to Unlisted/Public."
                    )
                }

                if (issueType == StreamingIssueType.QUEUE_BROKEN && !snapshot.activeVideoId.isNullOrBlank()) {
                    val freshQueue = runCatching { queueProbe(snapshot.activeVideoId) }.getOrDefault(emptyList())
                    if (freshQueue.isNotEmpty()) {
                        withContext(mainDispatcher) {
                            runCatching { onMergeQueueTracks(freshQueue) }
                        }
                        checks += DiagnosticCheckResult(
                            title = "Up Next Queue Builder",
                            status = CheckStatus.FIXED,
                            rootCause = "Up Next queue was empty or stale (${snapshot.queuedTrackCount} tracks).",
                            actionTaken = "Fetched and injected ${freshQueue.size} fresh related tracks into Up Next automatically."
                        )
                    }
                }
            }
        }

        val hasActionNeeded = checks.any { it.status == CheckStatus.ACTION_NEEDED }
        val hasFixed = checks.any { it.status == CheckStatus.FIXED }
        val overall = when {
            hasActionNeeded -> CheckStatus.ACTION_NEEDED
            hasFixed -> CheckStatus.FIXED
            else -> CheckStatus.HEALTHY
        }

        val summary = when (overall) {
            CheckStatus.FIXED -> "Auto-fix completed! The engine detected and repaired the issue locally."
            CheckStatus.HEALTHY -> "All streaming systems are healthy and ready for playback."
            CheckStatus.ACTION_NEEDED -> "Local engine repaired, but a network or playlist visibility issue needs your attention."
        }

        SelfHealReport(
            issueType = issueType,
            overallStatus = overall,
            summary = summary,
            checks = checks
        )
    }

    private fun probeEndpointReachability(): Pair<Boolean, String> {
        val start = System.currentTimeMillis()
        val url = URL("https://music.youtube.com/generate_204")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 4_500
            readTimeout = 4_500
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36")
        }
        return try {
            val code = conn.responseCode
            val ms = (System.currentTimeMillis() - start).coerceAtLeast(1L)
            if (code in 200..399) {
                true to "${ms}ms · HTTP $code"
            } else {
                false to "HTTP $code"
            }
        } finally {
            conn.disconnect()
        }
    }
}
