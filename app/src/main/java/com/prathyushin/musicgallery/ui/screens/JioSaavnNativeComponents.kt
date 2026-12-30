package com.prathyushin.musicgallery.ui.screens

import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.playback.MidTrackStallTracker
import com.prathyushin.musicgallery.playback.OfflineResilienceEngine
import com.prathyushin.musicgallery.ui.LiquidColors
import com.prathyushin.musicgallery.ui.components.CalmSurfaceCard
import com.prathyushin.musicgallery.ui.motion.tactilePress
import com.prathyushin.musicgallery.webshield.AdBlockFilterEngine
import com.prathyushin.musicgallery.webshield.CosmeticAndScriptletShield
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.prathyushin.musicgallery.webshield.BackgroundAudioWebView
import com.prathyushin.musicgallery.webshield.HardenedSandboxWebViewClient
import com.prathyushin.musicgallery.webshield.JioSaavnDomBridge
import com.prathyushin.musicgallery.webshield.JioSaavnExploreFeed
import com.prathyushin.musicgallery.webshield.JioSaavnPlaybackState
import com.prathyushin.musicgallery.webshield.JioSaavnPlaylist
import com.prathyushin.musicgallery.webshield.JioSaavnTrack
import com.prathyushin.musicgallery.webshield.ShieldSessionStats
import com.prathyushin.musicgallery.webshield.WebSandboxHardener
import com.prathyushin.musicgallery.webshield.YtClientExternalControlBus
import com.prathyushin.musicgallery.webshield.YtClientMediaNotificationBridge
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

private val JioSaavnTeal = Color(0xFF2BC5B4)

/**
 * Isolated Brave-Shielded JioSaavn Sandbox controller lifted to app root so playback survives
 * tab switches and pipelines seamlessly into MusicGallery's main media streaming, Explore,
 * Vibe-Locked Master Queue, Notification Shade, Lock Screen, Widgets, Stats & Algorithm.
 */
class JioSaavnController {
    val filterEngine: AdBlockFilterEngine get() = AdBlockFilterEngine.shared
    val stats = ShieldSessionStats()

    var tracks by mutableStateOf<List<JioSaavnTrack>>(emptyList())
    var exploreFeed by mutableStateOf(JioSaavnExploreFeed())
    var loading by mutableStateOf(false)
    var blockedCount by mutableIntStateOf(0)
    var playbackState by mutableStateOf(JioSaavnPlaybackState())
    var likedSongIds by mutableStateOf<Set<String>>(emptySet())
    var infoTrack by mutableStateOf<JioSaavnTrack?>(null)
    var showShieldInfo by mutableStateOf(false)
    var pendingAutoPlay by mutableStateOf(false)

    var catalogActive by mutableStateOf(false)
    var catalogSearchQuery by mutableStateOf("")
    var catalogQuickFilter by mutableStateOf("Trending")
    var catalogRefreshNonce by mutableIntStateOf(0)

    // System integration callbacks (wired from MainActivity identically to YtClientController)
    var onTrackActivated: ((JioSaavnTrack) -> Unit)? = null
    var onListeningTimeDelta: ((JioSaavnTrack, Long) -> Unit)? = null
    var onTrackCompletedOrSwitched: ((JioSaavnTrack, Long, Long, Boolean, Boolean) -> Unit)? = null
    var onToggleFavoriteTrack: ((Track) -> Unit)? = null
    var isFavoriteTrackProvider: ((Long) -> Boolean)? = null
    var onRequestNextFromConductor: ((Boolean) -> Boolean)? = null
    var onRequestPreviousFromConductor: (() -> Boolean)? = null
    var onOfflineBufferStalled: ((JioSaavnTrack, Long) -> Unit)? = null
    var onRelatedTracksFetched: ((JioSaavnTrack, List<JioSaavnTrack>) -> Unit)? = null

    internal var playbackWebView: WebView? = null
    internal var webViewAttachVersion by mutableIntStateOf(0)
    internal var currentTrackAccumulatedPlayMs: Long = 0L
    internal var currentTrackUnflushedMs: Long = 0L
    @Volatile internal var stateEpoch: Long = 0L
    @Volatile internal var userPausedAtMs: Long = 0L
    @Volatile internal var playbackEngineWarm: Boolean = false
    @Volatile internal var playbackStartedAtMs: Long = 0L
    @Volatile internal var stallFallbackAttemptedForId: String? = null

    val isActive: Boolean
        get() = playbackState.currentTrack != null

    val currentAsTrack: Track?
        get() = playbackState.currentTrack?.toTrack(liveDurationSec = playbackState.durationSec)

    val queueAsTracks: List<Track>
        get() = tracks.map { it.toTrack() }

    fun mergeTracks(incoming: List<JioSaavnTrack>, prioritizeIncoming: Boolean = false) {
        if (incoming.isEmpty()) return
        val byId = LinkedHashMap<String, JioSaavnTrack>()
        if (prioritizeIncoming) {
            incoming.forEach { byId[it.songId] = it }
            tracks.forEach { byId.putIfAbsent(it.songId, it) }
        } else {
            tracks.forEach { byId[it.songId] = it }
            incoming.forEach { byId.putIfAbsent(it.songId, it) }
        }
        tracks = byId.values.take(250)
    }

    private fun finalizePreviousTrackIfAny(completedNaturally: Boolean) {
        val prev = playbackState.currentTrack ?: return
        val totalPlayed = currentTrackAccumulatedPlayMs
        val unflushed = currentTrackUnflushedMs
        if (unflushed >= 3_000L) {
            onListeningTimeDelta?.invoke(prev, unflushed)
            currentTrackUnflushedMs = 0L
        }
        val durMs = (playbackState.durationSec * 1000.0).toLong()
            .coerceAtLeast(prev.durationSec * 1000L)
        val isEarlySkip = !completedNaturally && totalPlayed in 1L..19_999L
        val isCompleted = completedNaturally || (durMs > 0L && totalPlayed >= (durMs * 0.75).toLong()) || totalPlayed >= 90_000L
        if (totalPlayed >= 3_000L) {
            onTrackCompletedOrSwitched?.invoke(prev, totalPlayed, durMs, isCompleted, isEarlySkip)
        }
        currentTrackAccumulatedPlayMs = 0L
        currentTrackUnflushedMs = 0L
    }

    fun playTrack(track: JioSaavnTrack) {
        val current = playbackState.currentTrack
        if (current?.songId == track.songId) {
            togglePlayPause()
            return
        }
        stateEpoch++
        userPausedAtMs = 0L
        finalizePreviousTrackIfAny(completedNaturally = false)
        playbackWebView?.evaluateJavascript(JioSaavnDomBridge.buildPauseJs(), null)
        if (tracks.none { it.songId == track.songId }) {
            tracks = listOf(track) + tracks
        }
        pendingAutoPlay = true
        stallFallbackAttemptedForId = null
        playbackStartedAtMs = System.currentTimeMillis()
        playbackState = JioSaavnPlaybackState(
            currentTrack = track,
            isPlaying = false,
            isBuffering = true,
            currentSec = 0.0,
            durationSec = track.durationSec.toDouble()
        )
        onTrackActivated?.invoke(track)
        runCatching { playbackWebView?.onResume() }
        playbackWebView?.loadUrl(JioSaavnDomBridge.buildSongUrl(track))
    }

    fun playQueueAt(index: Int) {
        val target = tracks.getOrNull(index) ?: return
        if (playbackState.currentTrack?.songId == target.songId) {
            if (!playbackState.isPlaying && !playbackState.isBuffering) {
                resume()
            }
            return
        }
        playTrack(target)
    }

    fun pause() {
        stateEpoch++
        userPausedAtMs = System.currentTimeMillis()
        pendingAutoPlay = false
        playbackWebView?.evaluateJavascript(JioSaavnDomBridge.buildPauseJs(), null)
        if (playbackState.isPlaying || playbackState.isBuffering) {
            playbackState = playbackState.copy(isPlaying = false, isBuffering = false)
        }
    }

    fun resume() {
        stateEpoch++
        userPausedAtMs = 0L
        pendingAutoPlay = true
        runCatching { playbackWebView?.onResume() }
        playbackWebView?.evaluateJavascript(JioSaavnDomBridge.buildPlayJs(), null)
    }

    fun togglePlayPause() {
        if (playbackState.isPlaying) pause() else resume()
    }

    fun seekTo(positionMs: Long) {
        val targetSec = (positionMs.coerceAtLeast(0L) / 1000.0)
        playbackWebView?.evaluateJavascript(JioSaavnDomBridge.buildSeekToJs(targetSec), null)
        playbackState = playbackState.copy(currentSec = targetSec)
    }

    fun playNext(completedNaturally: Boolean = false) {
        val cur = playbackState.currentTrack ?: return
        if (completedNaturally) {
            finalizePreviousTrackIfAny(completedNaturally = true)
            playbackState = playbackState.copy(currentTrack = null)
        }
        if (onRequestNextFromConductor?.invoke(completedNaturally) == true) {
            return
        }
        val list = tracks
        if (list.isEmpty()) return
        val idx = list.indexOfFirst { it.songId == cur.songId }
        val next = list[(idx + 1) % list.size]
        playTrack(next)
    }

    fun playPrevious() {
        val cur = playbackState.currentTrack ?: return
        if (playbackState.currentSec > 3.5) {
            seekTo(0L)
            return
        }
        if (onRequestPreviousFromConductor?.invoke() == true) {
            return
        }
        val list = tracks
        if (list.isEmpty()) return
        val idx = list.indexOfFirst { it.songId == cur.songId }
        val prevIdx = if (idx <= 0) list.lastIndex else idx - 1
        playTrack(list[prevIdx])
    }

    fun stopPlayback() {
        stateEpoch++
        userPausedAtMs = 0L
        finalizePreviousTrackIfAny(completedNaturally = false)
        pendingAutoPlay = false
        playbackWebView?.evaluateJavascript(JioSaavnDomBridge.buildPauseJs(), null)
        playbackWebView?.loadUrl("about:blank")
        playbackState = JioSaavnPlaybackState()
    }

    fun toggleLike(songId: String) {
        likedSongIds = if (songId in likedSongIds) likedSongIds - songId else likedSongIds + songId
        val matched = tracks.firstOrNull { it.songId == songId }
            ?: playbackState.currentTrack?.takeIf { it.songId == songId }
        if (matched != null) {
            onToggleFavoriteTrack?.invoke(matched.toTrack())
        }
    }

    fun clearSession() {
        WebSandboxHardener.wipeSandboxSession(playbackWebView)
        playbackEngineWarm = false
        stats.reset()
        blockedCount = 0
    }

    fun release() {
        finalizePreviousTrackIfAny(completedNaturally = false)
        runCatching { playbackWebView?.stopLoading(); playbackWebView?.destroy() }
        playbackWebView = null
        playbackEngineWarm = false
    }
}

@Composable
fun rememberJioSaavnController(): JioSaavnController {
    val controller = remember { JioSaavnController() }
    DisposableEffect(Unit) {
        onDispose { controller.release() }
    }
    return controller
}

/**
 * Isolated 1x1dp Brave-Shielded JioSaavn Web Sandbox engine mounted at app root alongside
 * YT Client so both sandboxes pipeline independently into MusicGallery's main streaming system.
 */
@Composable
fun JioSaavnHiddenEngines(
    controller: JioSaavnController,
    active: Boolean = controller.catalogActive,
    searchQuery: String = controller.catalogSearchQuery,
    quickFilterLabel: String = controller.catalogQuickFilter,
    isActiveEngine: Boolean = false
) {
    val context = LocalContext.current

    val mediaBridge = remember(context) {
        YtClientMediaNotificationBridge(
            context = context,
            onPlay = { controller.resume() },
            onPause = { controller.pause() },
            onTogglePlayPause = { controller.togglePlayPause() },
            onNext = { controller.playNext() },
            onPrevious = { controller.playPrevious() },
            onSeekTo = { posMs -> controller.seekTo(posMs) },
            onStop = { controller.stopPlayback() }
        )
    }

    val currentIsActiveEngine by rememberUpdatedState(isActiveEngine)

    DisposableEffect(mediaBridge, controller) {
        YtClientExternalControlBus.jioSaavnListener = object : YtClientExternalControlBus.Listener {
            override fun isYtPlaybackActive(): Boolean = currentIsActiveEngine && controller.isActive
            override fun onPause() = controller.pause()
            override fun onTogglePlayPause() = controller.togglePlayPause()
            override fun onNext() = controller.playNext()
            override fun onPrevious() = controller.playPrevious()
            override fun onToggleFavorite() {
                controller.playbackState.currentTrack?.let { controller.toggleLike(it.songId) }
            }
        }
        onDispose {
            YtClientExternalControlBus.jioSaavnListener = null
            mediaBridge.release()
        }
    }

    LaunchedEffect(isActiveEngine, controller.playbackState.currentTrack?.songId) {
        if (!isActiveEngine || controller.playbackState.currentTrack == null) {
            mediaBridge.clear()
        }
    }

    // Fetch Top Charts, Top Hits, Curated Playlists & Search Results
    LaunchedEffect(active, searchQuery, quickFilterLabel, controller.catalogRefreshNonce) {
        if (!active) return@LaunchedEffect
        controller.loading = true
        try {
            val feed = JioSaavnDomBridge.fetchExploreFeed(quickFilterLabel)
            val searchTracks = if (searchQuery.isNotBlank()) {
                JioSaavnDomBridge.fetchSearchTracks(searchQuery, quickFilterLabel)
            } else if (feed.topHits.size < 8) {
                JioSaavnDomBridge.fetchSearchTracks("", quickFilterLabel)
            } else {
                emptyList()
            }
            val searchPlaylists = if (searchQuery.isNotBlank()) {
                JioSaavnDomBridge.fetchSearchPlaylists(searchQuery, quickFilterLabel)
            } else {
                emptyList()
            }
            controller.exploreFeed = feed.copy(
                editorialPlaylists = (searchPlaylists + feed.editorialPlaylists).distinctBy { it.playlistId }
            )
            val merged = (searchTracks + feed.topHits).filter { it.songId.isNotBlank() }.distinctBy { it.songId }
            if (merged.isNotEmpty()) {
                controller.mergeTracks(merged, prioritizeIncoming = searchQuery.isNotBlank())
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            // Keep existing JioSaavn feed safely
        } finally {
            controller.loading = false
        }
    }

    // Auto-populate JioSaavn Up Next radio queue & Vibe-Locked Master Queue whenever a new song starts
    LaunchedEffect(controller.playbackState.currentTrack?.songId) {
        val activeTrack = controller.playbackState.currentTrack ?: return@LaunchedEffect
        if (!OfflineResilienceEngine.isOnlineNow(context)) return@LaunchedEffect
        try {
        val directRelated = JioSaavnDomBridge.fetchNextUpTracks(activeTrack.songId)
            .filter { it.songId != activeTrack.songId }
        val enriched = if (directRelated.size >= 6) {
            directRelated
        } else {
            val primaryArtist = activeTrack.artist
                .split(",", "&", "feat.", "ft.", "·", "|")
                .firstOrNull { it.trim().length >= 2 }
                ?.trim()
                .orEmpty()
            val albumHint = activeTrack.album
                .takeIf { it.isNotBlank() && !it.equals("JioSaavn", ignoreCase = true) && !it.equals("Single", ignoreCase = true) }
                .orEmpty()
            val fallbackQuery = when {
                primaryArtist.isNotBlank() && albumHint.isNotBlank() && !albumHint.equals(activeTrack.title, ignoreCase = true) ->
                    "$primaryArtist $albumHint"
                primaryArtist.isNotBlank() -> primaryArtist
                albumHint.isNotBlank() -> albumHint
                else -> activeTrack.title
            }
            val artistFallback = if (fallbackQuery.isNotBlank()) {
                JioSaavnDomBridge.fetchSearchTracks(query = fallbackQuery, quickFilterLabel = "")
                    .filter { it.songId != activeTrack.songId }
            } else {
                emptyList()
            }
            (directRelated + artistFallback).distinctBy { it.songId }.take(24)
        }
        if (enriched.isNotEmpty()) {
            controller.mergeTracks(enriched, prioritizeIncoming = false)
            controller.onRelatedTracksFetched?.invoke(activeTrack, enriched)
        }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            // Non-fatal: keep existing queue
        }
    }

    // Live 650ms playback polling + Stats/Algorithm flush + LockScreen/Notification/Widget sync
    LaunchedEffect(controller.playbackState.currentTrack?.songId) {
        val activeTrack = controller.playbackState.currentTrack ?: return@LaunchedEffect
        val stallTracker = MidTrackStallTracker()
        var lastTickAt = System.currentTimeMillis()
        while (controller.playbackState.currentTrack?.songId == activeTrack.songId) {
            delay(650L)
            val now = System.currentTimeMillis()
            val delta = (now - lastTickAt).coerceIn(0L, 2_000L)
            lastTickAt = now
            val wv = controller.playbackWebView ?: continue
            val pollEpoch = controller.stateEpoch
            val js = JioSaavnDomBridge.buildPlaybackStateJs(autoPlayIfIdle = controller.pendingAutoPlay)
            wv.evaluateJavascript(js) { raw ->
                if (controller.stateEpoch != pollEpoch ||
                    controller.playbackState.currentTrack?.songId != activeTrack.songId
                ) {
                    return@evaluateJavascript
                }
                val parsed = JioSaavnDomBridge.parsePlaybackStateJson(raw, activeTrack)
                val recentlyPaused = controller.userPausedAtMs > 0L &&
                    (System.currentTimeMillis() - controller.userPausedAtMs) < 1_500L
                val updated = if (recentlyPaused && parsed.isPlaying) {
                    parsed.copy(isPlaying = false)
                } else {
                    parsed
                }
                if (updated.isPlaying) {
                    controller.pendingAutoPlay = false
                    controller.currentTrackAccumulatedPlayMs += delta
                    controller.currentTrackUnflushedMs += delta
                    if (controller.currentTrackUnflushedMs >= 10_000L) {
                        val flushMs = controller.currentTrackUnflushedMs
                        controller.currentTrackUnflushedMs = 0L
                        controller.onListeningTimeDelta?.invoke(activeTrack, flushMs)
                    }
                }
                controller.playbackState = updated

                if (currentIsActiveEngine) {
                    val trackId = activeTrack.stableTrackId()
                    val isFav = controller.isFavoriteTrackProvider?.invoke(trackId)
                        ?: (activeTrack.songId in controller.likedSongIds)
                    val curIdx = controller.tracks.indexOfFirst { it.songId == activeTrack.songId }
                    val upNext = if (curIdx >= 0) {
                        controller.tracks.drop(curIdx + 1).take(3).map { it.title }
                    } else emptyList()
                    mediaBridge.update(
                        track = activeTrack.toMediaBridgeTrack(),
                        isPlaying = updated.isPlaying,
                        isBuffering = updated.isBuffering,
                        positionMs = (updated.currentSec * 1000.0).toLong(),
                        durationMs = (updated.durationSec * 1000.0).toLong(),
                        isFavorite = isFav,
                        upNextTitles = upNext,
                        keepForegroundAlive = controller.pendingAutoPlay || controller.userPausedAtMs == 0L
                    )
                }

                // Forest / dead-zone mid-track buffer exhaustion watchdog
                if (currentIsActiveEngine && stallTracker.onPoll(
                        trackKey = activeTrack.songId,
                        currentSec = updated.currentSec,
                        isPlaying = updated.isPlaying,
                        isOnline = OfflineResilienceEngine.isOnlineNow(context),
                        userPaused = controller.userPausedAtMs > 0L
                    )
                ) {
                    controller.onOfflineBufferStalled?.invoke(activeTrack, (updated.currentSec * 1000.0).toLong())
                    return@evaluateJavascript
                }

                // 6-second silent-stall watchdog: resume WebView & reload canonical song URL once if stuck
                val elapsedSinceStart = System.currentTimeMillis() - controller.playbackStartedAtMs
                if (OfflineResilienceEngine.isOnlineNow(context) &&
                    controller.pendingAutoPlay &&
                    !updated.isPlaying &&
                    updated.currentSec < 0.5 &&
                    elapsedSinceStart > 6_000L &&
                    controller.stallFallbackAttemptedForId != activeTrack.songId
                ) {
                    controller.stallFallbackAttemptedForId = activeTrack.songId
                    runCatching { wv.onResume() }
                    wv.loadUrl(JioSaavnDomBridge.buildSongUrl(activeTrack))
                }

                // Natural track completion -> Vibe-Locked Master Queue advance
                if (!updated.isPlaying && !updated.isBuffering &&
                    updated.durationSec > 15.0 &&
                    updated.currentSec >= (updated.durationSec - 1.5) &&
                    controller.currentTrackAccumulatedPlayMs > 5_000L
                ) {
                    controller.playNext(completedNaturally = true)
                }
            }
        }
    }

    // Resolve canonical JioSaavn perma_url when a track came from UnifiedQueue without one
    LaunchedEffect(controller.playbackState.currentTrack?.songId, controller.webViewAttachVersion) {
        val activeTrack = controller.playbackState.currentTrack ?: return@LaunchedEffect
        if (activeTrack.permaUrl.startsWith("https://", ignoreCase = true)) return@LaunchedEffect
        val resolved = runCatching { JioSaavnDomBridge.fetchSongPermaUrl(activeTrack.songId) }.getOrNull()
        if (!resolved.isNullOrBlank() &&
            controller.playbackState.currentTrack?.songId == activeTrack.songId &&
            !controller.playbackState.isPlaying
        ) {
            runCatching { controller.playbackWebView?.onResume() }
            controller.playbackWebView?.loadUrl(resolved)
        }
    }

    // Thermal optimization + background audio guard:
    // Keep Chromium alive while JioSaavn is playing, buffering, or transitioning tracks;
    // only pause Chromium timers/compositor when inactive or explicitly paused by the user.
    val jioShouldStayAlive = (isActiveEngine || controller.pendingAutoPlay) &&
        controller.playbackState.currentTrack != null &&
        (controller.playbackState.isPlaying ||
            controller.playbackState.isBuffering ||
            controller.pendingAutoPlay ||
            controller.userPausedAtMs == 0L)
    LaunchedEffect(jioShouldStayAlive, controller.webViewAttachVersion) {
        val wv = controller.playbackWebView ?: return@LaunchedEffect
        (wv as? BackgroundAudioWebView)?.allowBackgroundPlayback = jioShouldStayAlive
        runCatching {
            if (jioShouldStayAlive) wv.onResume() else wv.onPause()
        }
    }

    // Re-assert background audio keep-alive on Activity ON_PAUSE / ON_STOP (screen-off or Back/Home)
    val jioLifecycleOwner = LocalLifecycleOwner.current
    val latestJioShouldStayAlive by rememberUpdatedState(jioShouldStayAlive)
    DisposableEffect(jioLifecycleOwner, controller) {
        val observer = LifecycleEventObserver { _, event ->
            if ((event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) &&
                latestJioShouldStayAlive &&
                controller.userPausedAtMs == 0L
            ) {
                val wv = controller.playbackWebView ?: return@LifecycleEventObserver
                (wv as? BackgroundAudioWebView)?.keepAliveForBackgroundAudio()
                wv.postDelayed({
                    if (latestJioShouldStayAlive && controller.userPausedAtMs == 0L) {
                        (wv as? BackgroundAudioWebView)?.keepAliveForBackgroundAudio()
                        runCatching { wv.evaluateJavascript(JioSaavnDomBridge.buildPlayJs(), null) }
                    }
                }, 350L)
                wv.postDelayed({
                    if (latestJioShouldStayAlive && controller.userPausedAtMs == 0L) {
                        (wv as? BackgroundAudioWebView)?.keepAliveForBackgroundAudio()
                        runCatching { wv.evaluateJavascript(JioSaavnDomBridge.buildPlayJs(), null) }
                    }
                }, 1100L)
            }
        }
        jioLifecycleOwner.lifecycle.addObserver(observer)
        onDispose { jioLifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Lazy mount: only spin up Chromium WebView when a JioSaavn track is actually playing.
    // Uses a real offscreen desktop viewport (390x640dp, alpha 0.01f) and desktop UA so JioSaavn
    // serves its full HTML5 web player instead of the mobile "Open in App" interstitial.
    if (controller.playbackState.currentTrack != null) {
        Box(
            modifier = Modifier
                .offset(x = (-10000).dp, y = (-10000).dp)
                .size(width = 390.dp, height = 640.dp)
                .alpha(0.01f)
        ) {
            AndroidView(
                factory = { ctx ->
                    runCatching {
                    BackgroundAudioWebView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        setBackgroundColor(android.graphics.Color.TRANSPARENT)
                        isFocusable = false
                        isFocusableInTouchMode = false
                        isClickable = false
                        isLongClickable = false
                        importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                        WebSandboxHardener.applySandboxSettings(this)
                        settings.userAgentString = JioSaavnDomBridge.DESKTOP_WEB_USER_AGENT
                        settings.mediaPlaybackRequiresUserGesture = false
                        runCatching {
                            android.webkit.CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                        }
                        runCatching {
                            if (androidx.webkit.WebViewFeature.isFeatureSupported(androidx.webkit.WebViewFeature.DOCUMENT_START_SCRIPT)) {
                                androidx.webkit.WebViewCompat.addDocumentStartJavaScript(
                                    this,
                                    JioSaavnDomBridge.buildAudioHookScript(),
                                    setOf("https://www.jiosaavn.com", "https://jiosaavn.com")
                                )
                            }
                        }
                        webChromeClient = WebChromeClient()
                        webViewClient = HardenedSandboxWebViewClient(
                            filterEngine = controller.filterEngine,
                            stats = controller.stats,
                            isShieldEnabled = { true },
                            customSelectorsProvider = { CosmeticAndScriptletShield.JIOSAAVN_COSMETIC_SELECTORS },
                            onStatsChanged = { controller.blockedCount = controller.stats.totalBlocked() },
                            onLoadingChanged = { busy ->
                                if (!busy) {
                                    val loadedUrl = url.orEmpty()
                                    if (loadedUrl.contains("jiosaavn.com", ignoreCase = true)) {
                                        controller.playbackEngineWarm = true
                                        if (controller.pendingAutoPlay) {
                                            postDelayed({
                                                if (controller.pendingAutoPlay) {
                                                    evaluateJavascript(
                                                        JioSaavnDomBridge.buildPlaybackStateJs(autoPlayIfIdle = true),
                                                        null
                                                    )
                                                }
                                            }, 350L)
                                        }
                                    }
                                }
                            }
                        )
                        controller.playbackWebView = this
                        controller.webViewAttachVersion += 1
                        runCatching { onResume() }
                        val pending = controller.playbackState.currentTrack
                        if (pending != null) {
                            loadUrl(JioSaavnDomBridge.buildSongUrl(pending))
                        } else {
                            loadUrl("https://www.jiosaavn.com")
                        }
                    }
                    }.getOrElse { android.view.View(ctx) }
                },
                modifier = Modifier.fillMaxSize()
            )
        }
    }

    // Track info dialog
    controller.infoTrack?.let { track ->
        AlertDialog(
            onDismissRequest = { controller.infoTrack = null },
            containerColor = Color(0xFF15181F),
            title = {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = LiquidColors.TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Artist: ${track.artist}", style = MaterialTheme.typography.bodySmall, color = LiquidColors.TextSecondary)
                    Text("Album: ${track.album}", style = MaterialTheme.typography.bodySmall, color = LiquidColors.TextSecondary)
                    if (track.durationText.isNotBlank()) {
                        Text("Duration: ${track.durationText}", style = MaterialTheme.typography.bodySmall, color = LiquidColors.TextSecondary)
                    }
                    Text(
                        "Source: JioSaavn · Protected by built-in Ad & Tracker Shield (${controller.blockedCount} blocked this session).",
                        style = MaterialTheme.typography.bodySmall,
                        color = LiquidColors.TextSecondary
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { controller.infoTrack = null }) {
                    Text("Close")
                }
            }
        )
    }

    // Shield status dialog
    if (controller.showShieldInfo) {
        AlertDialog(
            onDismissRequest = { controller.showShieldInfo = false },
            containerColor = Color(0xFF15181F),
            title = {
                Text(
                    text = "JioSaavn Brave Shield",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = LiquidColors.TextPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Protected audio stream running with built-in network, tracker, pop-up & ad shield.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LiquidColors.TextSecondary
                    )
                    Text(
                        "Blocked this session: ${controller.blockedCount} (Network: ${controller.stats.networkBlocked.get()}, Trackers: ${controller.stats.trackersStripped.get()}, Cosmetic passes: ${controller.stats.cosmeticPasses.get()})",
                        style = MaterialTheme.typography.bodySmall,
                        color = JioSaavnTeal
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { controller.showShieldInfo = false }) {
                    Text("Done")
                }
            }
        )
    }
}

@Composable
fun JioSaavnStatusHeader(
    blockedCount: Int,
    accentColor: Color,
    onShieldClick: () -> Unit,
    onRefreshClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Surface(
            onClick = onShieldClick,
            shape = RoundedCornerShape(999.dp),
            color = JioSaavnTeal.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, JioSaavnTeal.copy(alpha = 0.35f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = JioSaavnTeal,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = if (blockedCount > 0) "JioSaavn Shield · $blockedCount blocked" else "JioSaavn Brave Shield Active",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = LiquidColors.TextPrimary
                )
            }
        }
        IconButton(onClick = onRefreshClick) {
            Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = "Refresh JioSaavn",
                tint = accentColor
            )
        }
    }
}

@Composable
fun JioSaavnPlaylistShelf(
    title: String,
    subtitle: String,
    playlists: List<JioSaavnPlaylist>,
    accentColor: Color,
    onSelectPlaylist: (JioSaavnPlaylist) -> Unit
) {
    if (playlists.isEmpty()) return
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = LiquidColors.TextPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = LiquidColors.TextSecondary
            )
        }
        Spacer(Modifier.height(10.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            itemsIndexed(playlists.filter { it.playlistId.isNotBlank() }.distinctBy { it.playlistId }.take(15), key = { idx, p -> "${title}_${idx}_${p.playlistId}" }) { _, playlist ->
                CalmSurfaceCard(
                    modifier = Modifier
                        .width(148.dp)
                        .tactilePress { onSelectPlaylist(playlist) }
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(124.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(JioSaavnTeal.copy(alpha = 0.25f), accentColor.copy(alpha = 0.18f))
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (playlist.artworkUrl.isNotBlank()) {
                                AsyncImage(
                                    model = playlist.artworkUrl,
                                    contentDescription = playlist.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.LibraryMusic,
                                    contentDescription = null,
                                    tint = JioSaavnTeal,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = playlist.title,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = LiquidColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val meta = playlist.subtitle.ifBlank {
                            if (playlist.songCount > 0) "${playlist.songCount} songs" else "JioSaavn"
                        }
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.labelSmall,
                            color = LiquidColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun JioSaavnTrackRowCard(
    track: JioSaavnTrack,
    isSelected: Boolean,
    isPlaying: Boolean,
    isLiked: Boolean,
    accentColor: Color,
    onPlayClick: () -> Unit,
    onLikeClick: () -> Unit,
    onInfoClick: () -> Unit
) {
    CalmSurfaceCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .tactilePress { onPlayClick() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(JioSaavnTeal.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                if (track.artworkUrl.isNotBlank()) {
                    AsyncImage(
                        model = track.artworkUrl,
                        contentDescription = track.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                if (isSelected) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.45f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold
                    ),
                    color = if (isSelected) JioSaavnTeal else LiquidColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                val subtitle = buildString {
                    append(track.artist)
                    if (track.durationText.isNotBlank()) {
                        append(" · ")
                        append(track.durationText)
                    }
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = LiquidColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onLikeClick) {
                Icon(
                    imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = "Like",
                    tint = if (isLiked) Color(0xFFFF4D6D) else LiquidColors.TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(onClick = onInfoClick) {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = "Info",
                    tint = LiquidColors.TextSecondary,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JioSaavnPlaylistDetailSheet(
    playlist: JioSaavnPlaylist,
    tracks: List<JioSaavnTrack>,
    loading: Boolean,
    playingSongId: String?,
    isPlaying: Boolean,
    accentColor: Color,
    onDismiss: () -> Unit,
    onPlayTrack: (JioSaavnTrack) -> Unit,
    onPlayAll: (List<JioSaavnTrack>) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF14171E)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(JioSaavnTeal.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                ) {
                    if (playlist.artworkUrl.isNotBlank()) {
                        AsyncImage(
                            model = playlist.artworkUrl,
                            contentDescription = playlist.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.LibraryMusic,
                            contentDescription = null,
                            tint = JioSaavnTeal,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = playlist.title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = LiquidColors.TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = playlist.subtitle.ifBlank { "JioSaavn · ${tracks.size} songs" },
                        style = MaterialTheme.typography.bodySmall,
                        color = LiquidColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (tracks.isNotEmpty()) {
                    Button(
                        onClick = { onPlayAll(tracks) },
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = JioSaavnTeal, contentColor = Color.Black),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Play All", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            if (loading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = JioSaavnTeal)
                }
            } else if (tracks.isEmpty()) {
                Text(
                    text = "No tracks loaded for this playlist.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = LiquidColors.TextSecondary,
                    modifier = Modifier.padding(vertical = 24.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(380.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(tracks.filter { it.songId.isNotBlank() }.distinctBy { it.songId }, key = { "js_pl_tr_${it.songId}" }) { tr ->
                        val active = playingSongId == tr.songId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onPlayTrack(tr) }
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(JioSaavnTeal.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (tr.artworkUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = tr.artworkUrl,
                                        contentDescription = tr.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tr.title,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (active) JioSaavnTeal else LiquidColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = tr.artist,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LiquidColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Surface(
                                shape = CircleShape,
                                color = if (active) JioSaavnTeal else Color.White.copy(alpha = 0.08f)
                            ) {
                                Icon(
                                    imageVector = if (active && isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    tint = if (active) Color.Black else LiquidColors.TextPrimary,
                                    modifier = Modifier
                                        .padding(6.dp)
                                        .size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
