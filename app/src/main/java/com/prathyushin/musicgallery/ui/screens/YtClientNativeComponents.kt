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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.playback.MidTrackStallTracker
import com.prathyushin.musicgallery.playback.OfflineResilienceEngine
import com.prathyushin.musicgallery.webshield.YtClientExternalControlBus
import com.prathyushin.musicgallery.webshield.YtClientMediaNotificationBridge
import coil.compose.AsyncImage
import com.prathyushin.musicgallery.ui.components.CalmSurfaceCard
import com.prathyushin.musicgallery.ui.LiquidColors
import com.prathyushin.musicgallery.ui.motion.tactilePress
import com.prathyushin.musicgallery.webshield.AdBlockFilterEngine
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.prathyushin.musicgallery.webshield.BackgroundAudioWebView
import com.prathyushin.musicgallery.webshield.HardenedSandboxWebViewClient
import com.prathyushin.musicgallery.webshield.ShieldSessionStats
import com.prathyushin.musicgallery.webshield.WebSandboxHardener
import com.prathyushin.musicgallery.webshield.YtClientDomBridge
import com.prathyushin.musicgallery.webshield.YtClientTrack
import com.prathyushin.musicgallery.webshield.YtPlaybackState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/**
 * State holder uniting MusicGallery's native Liquid Glass YT Client cards & mini-player
 * with the hidden Brave-Shielded official web engine.
 */
class YtClientController {
    val filterEngine: AdBlockFilterEngine get() = AdBlockFilterEngine.shared
    val stats = ShieldSessionStats()

    var tracks by mutableStateOf<List<YtClientTrack>>(emptyList())
    var loading by mutableStateOf(false)
    var blockedCount by mutableIntStateOf(0)
    var playbackState by mutableStateOf(YtPlaybackState())
    var likedVideoIds by mutableStateOf<Set<String>>(emptySet())
    var infoTrack by mutableStateOf<YtClientTrack?>(null)
    var showShieldInfo by mutableStateOf(false)
    var pendingAutoPlay by mutableStateOf(false)

    // Catalog search parameters kept on the controller so root-mounted engines can load seamlessly
    var catalogActive by mutableStateOf(false)
    var catalogSearchQuery by mutableStateOf("")
    var catalogQuickFilter by mutableStateOf("Trending")
    var catalogRefreshNonce by mutableIntStateOf(0)
    var sandboxSyncedTracks by mutableStateOf<List<YtClientTrack>>(emptyList())

    // System integration callbacks (wired from MainActivity)
    var onTrackActivated: ((YtClientTrack) -> Unit)? = null
    var onListeningTimeDelta: ((YtClientTrack, Long) -> Unit)? = null
    var onTrackCompletedOrSwitched: ((YtClientTrack, Long, Long, Boolean, Boolean) -> Unit)? = null
    var onToggleFavoriteTrack: ((Track) -> Unit)? = null
    var isFavoriteTrackProvider: ((Long) -> Boolean)? = null
    var onRequestNextFromConductor: ((Boolean) -> Boolean)? = null
    var onRequestPreviousFromConductor: (() -> Boolean)? = null
    var onRelatedTracksFetched: ((YtClientTrack, List<YtClientTrack>) -> Unit)? = null
    var onOfflineBufferStalled: ((YtClientTrack, Long) -> Unit)? = null

    internal var playbackWebView: WebView? = null
    internal var lastCatalogUrl: String = ""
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

    fun mergeTracks(incoming: List<YtClientTrack>, prioritizeIncoming: Boolean = false) {
        if (incoming.isEmpty()) return
        val existing = tracks
        val byId = LinkedHashMap<String, YtClientTrack>()
        fun putBetter(item: YtClientTrack) {
            val prev = byId[item.videoId]
            if (prev == null) {
                byId[item.videoId] = item
            } else {
                val betterTitle = if (!YtClientDomBridge.isGenericPlaceholderTitle(item.title)) item.title else prev.title
                val betterArtist = if (!YtClientDomBridge.isGenericPlaceholderTitle(item.artist)) item.artist else prev.artist
                val betterArt = item.artworkUrl.ifBlank { prev.artworkUrl }
                val betterDur = if (item.durationSec > 0) item.durationSec else prev.durationSec
                val betterDurTxt = item.durationText.ifBlank { prev.durationText }
                byId[item.videoId] = prev.copy(
                    title = betterTitle,
                    artist = betterArtist,
                    artworkUrl = betterArt,
                    durationSec = betterDur,
                    durationText = betterDurTxt
                )
            }
        }
        if (prioritizeIncoming) {
            incoming.forEach(::putBetter)
            existing.forEach(::putBetter)
        } else {
            existing.forEach(::putBetter)
            incoming.forEach(::putBetter)
        }
        tracks = byId.values.take(250)
    }

    fun syncFromSandbox(newTracks: List<YtClientTrack>, prioritizeFirst: Boolean = false) {
        val valid = newTracks.filter { it.videoId.length >= 8 && !YtClientDomBridge.isGenericPlaceholderTitle(it.title) }
        if (valid.isEmpty()) return
        val mergedSandbox = LinkedHashMap<String, YtClientTrack>()
        if (prioritizeFirst) {
            valid.forEach { mergedSandbox[it.videoId] = it }
            sandboxSyncedTracks.forEach { mergedSandbox.putIfAbsent(it.videoId, it) }
        } else {
            sandboxSyncedTracks.forEach { mergedSandbox[it.videoId] = it }
            valid.forEach { mergedSandbox.putIfAbsent(it.videoId, it) }
        }
        sandboxSyncedTracks = mergedSandbox.values.take(40)
        mergeTracks(valid, prioritizeIncoming = prioritizeFirst)
    }

    fun loadCatalog(query: String, quickFilterLabel: String, force: Boolean = false) {
        catalogSearchQuery = query
        catalogQuickFilter = quickFilterLabel
        val url = YtClientDomBridge.buildSearchUrl(query, quickFilterLabel)
        if (!force && url == lastCatalogUrl && tracks.size > sandboxSyncedTracks.size) return
        lastCatalogUrl = url
        loading = true
        if (force) {
            catalogRefreshNonce += 1
        }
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

    fun playTrack(track: YtClientTrack) {
        val current = playbackState.currentTrack
        if (current?.videoId == track.videoId) {
            togglePlayPause()
            return
        }
        stateEpoch++
        userPausedAtMs = 0L
        finalizePreviousTrackIfAny(completedNaturally = false)
        // Silence any currently playing media immediately before navigating to the next track
        playbackWebView?.evaluateJavascript(YtClientDomBridge.buildPauseJs(), null)
        // Ensure the track is present in the queue list if started from Home/Stats/Favorites
        if (tracks.none { it.videoId == track.videoId }) {
            tracks = listOf(track) + tracks
        }
        pendingAutoPlay = true
        playbackStartedAtMs = System.currentTimeMillis()
        stallFallbackAttemptedForId = null
        playbackState = YtPlaybackState(
            currentTrack = track,
            isPlaying = false,
            isBuffering = true,
            currentSec = 0.0,
            durationSec = track.durationSec.toDouble()
        )
        onTrackActivated?.invoke(track)
        val wv = playbackWebView
        if (wv != null && playbackEngineWarm) {
            val epochAtStart = stateEpoch
            wv.evaluateJavascript(YtClientDomBridge.buildLoadVideoByIdJs(track.videoId)) { raw ->
                if (stateEpoch != epochAtStart || playbackState.currentTrack?.videoId != track.videoId) return@evaluateJavascript
                val ok = raw?.contains("loaded", ignoreCase = true) == true
                if (!ok) {
                    wv.loadUrl(YtClientDomBridge.buildWatchUrl(track.videoId))
                }
            }
        } else {
            wv?.loadUrl(YtClientDomBridge.buildWatchUrl(track.videoId))
        }
    }

    fun playQueueAt(index: Int) {
        val target = tracks.getOrNull(index) ?: return
        if (playbackState.currentTrack?.videoId == target.videoId) {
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
        playbackWebView?.evaluateJavascript(YtClientDomBridge.buildPauseJs(), null)
        if (playbackState.isPlaying || playbackState.isBuffering) {
            playbackState = playbackState.copy(isPlaying = false, isBuffering = false)
        }
    }

    fun resume() {
        stateEpoch++
        userPausedAtMs = 0L
        pendingAutoPlay = true
        playbackWebView?.evaluateJavascript(YtClientDomBridge.buildPlayJs(), null)
    }

    fun togglePlayPause() {
        if (playbackState.isPlaying) {
            pause()
        } else {
            resume()
        }
    }

    fun seekTo(positionMs: Long) {
        val targetSec = (positionMs.coerceAtLeast(0L) / 1000.0)
        playbackWebView?.evaluateJavascript(YtClientDomBridge.buildSeekToJs(targetSec), null)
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
        val idx = list.indexOfFirst { it.videoId == cur.videoId }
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
        val idx = list.indexOfFirst { it.videoId == cur.videoId }
        val prevIdx = if (idx <= 0) list.lastIndex else idx - 1
        playTrack(list[prevIdx])
    }

    fun stopPlayback() {
        stateEpoch++
        userPausedAtMs = 0L
        finalizePreviousTrackIfAny(completedNaturally = false)
        pendingAutoPlay = false
        playbackWebView?.evaluateJavascript(YtClientDomBridge.buildPauseJs(), null)
        playbackWebView?.loadUrl("about:blank")
        playbackState = YtPlaybackState()
    }

    fun toggleLike(videoId: String) {
        likedVideoIds = if (videoId in likedVideoIds) {
            likedVideoIds - videoId
        } else {
            likedVideoIds + videoId
        }
        val matched = tracks.firstOrNull { it.videoId == videoId }
            ?: playbackState.currentTrack?.takeIf { it.videoId == videoId }
        if (matched != null) {
            onToggleFavoriteTrack?.invoke(matched.toTrack())
        }
    }

    fun clearSession() {
        WebSandboxHardener.wipeSandboxSession(playbackWebView)
        playbackEngineWarm = false
        stats.reset()
        blockedCount = 0
        lastCatalogUrl = ""
    }

    fun release() {
        finalizePreviousTrackIfAny(completedNaturally = false)
        runCatching { playbackWebView?.stopLoading(); playbackWebView?.destroy() }
        playbackWebView = null
        playbackEngineWarm = false
    }
}

@Composable
fun rememberYtClientController(): YtClientController {
    val controller = remember { YtClientController() }
    DisposableEffect(Unit) {
        onDispose { controller.release() }
    }
    return controller
}

/**
 * Hidden 1x1dp Brave-Shielded official web engines (catalog + audio playback) so the user
 * sees ONLY MusicGallery's native Liquid Glass UI while audio & search stay 100% shielded.
 */
@Composable
fun YtClientHiddenEngines(
    controller: YtClientController,
    active: Boolean = controller.catalogActive,
    searchQuery: String = controller.catalogSearchQuery,
    quickFilterLabel: String = controller.catalogQuickFilter,
    isActiveEngine: Boolean = true
) {
    val context = LocalContext.current

    // System MediaSession + Notification.MediaStyle + Lock Screen + Home Screen Widgets bridge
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
        YtClientExternalControlBus.listener = object : YtClientExternalControlBus.Listener {
            override fun isYtPlaybackActive(): Boolean = currentIsActiveEngine && controller.isActive
            override fun onPause() = controller.pause()
            override fun onTogglePlayPause() = controller.togglePlayPause()
            override fun onNext() = controller.playNext()
            override fun onPrevious() = controller.playPrevious()
            override fun onToggleFavorite() {
                controller.playbackState.currentTrack?.let { controller.toggleLike(it.videoId) }
            }
        }
        onDispose {
            YtClientExternalControlBus.listener = null
            mediaBridge.release()
        }
    }

    // Clear YT notification & media session whenever Media3 takes over or YT stops
    LaunchedEffect(isActiveEngine, controller.playbackState.currentTrack?.videoId) {
        if (!isActiveEngine || controller.playbackState.currentTrack == null) {
            mediaBridge.clear()
        }
    }

    // Pure JSON catalog discovery whenever Streaming World is active or search/filter/refresh changes
    LaunchedEffect(active, searchQuery, quickFilterLabel, controller.catalogRefreshNonce) {
        if (!active) return@LaunchedEffect
        controller.loadCatalog(searchQuery, quickFilterLabel)
        try {
            val fetched = YtClientDomBridge.fetchCatalogViaHttp(searchQuery, quickFilterLabel)
            if (fetched.isNotEmpty()) {
                val sandboxFirst = if (searchQuery.isBlank()) controller.sandboxSyncedTracks else emptyList()
                val combined = LinkedHashMap<String, YtClientTrack>()
                sandboxFirst.filter { it.videoId.isNotBlank() }.forEach { combined[it.videoId] = it }
                fetched.filter { it.videoId.isNotBlank() }.forEach { combined.putIfAbsent(it.videoId, it) }
                controller.tracks = combined.values.take(250)
            } else if (controller.sandboxSyncedTracks.isNotEmpty()) {
                controller.mergeTracks(controller.sandboxSyncedTracks, prioritizeIncoming = false)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            // Keep existing YT tracks safely
        } finally {
            controller.loading = false
        }
    }

    // Auto-populate Up Next radio queue via pure JSON whenever a new track starts playing
    LaunchedEffect(controller.playbackState.currentTrack?.videoId) {
        val activeTrack = controller.playbackState.currentTrack ?: return@LaunchedEffect
        if (!OfflineResilienceEngine.isOnlineNow(context)) return@LaunchedEffect
        try {
            val related = YtClientDomBridge.fetchNextUpTracks(activeTrack.videoId)
            if (related.isNotEmpty()) {
                controller.mergeTracks(related, prioritizeIncoming = false)
                controller.onRelatedTracksFetched?.invoke(activeTrack, related)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            // Non-fatal
        }
    }

    // Live playback polling + Stats/Algorithm listening-time flush + Notification/LockScreen/Widget sync
    LaunchedEffect(controller.playbackState.currentTrack?.videoId) {
        val activeTrack = controller.playbackState.currentTrack ?: return@LaunchedEffect
        val stallTracker = MidTrackStallTracker()
        var lastTickAt = System.currentTimeMillis()
        while (controller.playbackState.currentTrack?.videoId == activeTrack.videoId) {
            delay(650L)
            val now = System.currentTimeMillis()
            val delta = (now - lastTickAt).coerceIn(0L, 2_000L)
            lastTickAt = now
            val wv = controller.playbackWebView ?: continue
            val pollEpoch = controller.stateEpoch
            val js = YtClientDomBridge.buildPlaybackStateJs(
                autoPlayIfIdle = controller.pendingAutoPlay,
                expectedVideoId = activeTrack.videoId
            )
            wv.evaluateJavascript(js) { raw ->
                // Discard stale async polls that raced with a pause(), resume(), or playTrack() switch
                if (controller.stateEpoch != pollEpoch ||
                    controller.playbackState.currentTrack?.videoId != activeTrack.videoId
                ) {
                    return@evaluateJavascript
                }
                val parsed = YtClientDomBridge.parsePlaybackStateJson(raw, activeTrack)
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
                    // Flush listening time every 10s so Stats & Recaps stay live
                    if (controller.currentTrackUnflushedMs >= 10_000L) {
                        val flushMs = controller.currentTrackUnflushedMs
                        controller.currentTrackUnflushedMs = 0L
                        controller.onListeningTimeDelta?.invoke(activeTrack, flushMs)
                    }
                }
                controller.playbackState = updated

                // Sync Lock Screen, Notification Shade & Home Screen Widgets
                if (isActiveEngine) {
                    val trackId = activeTrack.stableTrackId()
                    val isFav = controller.isFavoriteTrackProvider?.invoke(trackId)
                        ?: (activeTrack.videoId in controller.likedVideoIds)
                    val curIdx = controller.tracks.indexOfFirst { it.videoId == activeTrack.videoId }
                    val upNext = if (curIdx >= 0) {
                        controller.tracks.drop(curIdx + 1).take(3).map { it.title }
                    } else emptyList()
                    mediaBridge.update(
                        track = activeTrack,
                        isPlaying = updated.isPlaying,
                        isBuffering = updated.isBuffering,
                        positionMs = (updated.currentSec * 1000.0).toLong(),
                        durationMs = (updated.durationSec * 1000.0).toLong(),
                        isFavorite = isFav,
                        upNextTitles = upNext,
                        keepForegroundAlive = controller.pendingAutoPlay || controller.userPausedAtMs == 0L
                    )
                }

                val isOnlineNow = OfflineResilienceEngine.isOnlineNow(context)
                // Forest / dead-zone mid-track buffer exhaustion watchdog
                if (currentIsActiveEngine && stallTracker.onPoll(
                        trackKey = activeTrack.videoId,
                        currentSec = updated.currentSec,
                        isPlaying = updated.isPlaying,
                        isOnline = isOnlineNow,
                        userPaused = controller.userPausedAtMs > 0L
                    )
                ) {
                    controller.onOfflineBufferStalled?.invoke(activeTrack, (updated.currentSec * 1000.0).toLong())
                    return@evaluateJavascript
                }

                // 6-second silent-stall watchdog (only when online — never hammer dead-zone reloads)
                val elapsedSinceStart = System.currentTimeMillis() - controller.playbackStartedAtMs
                if (isOnlineNow &&
                    controller.pendingAutoPlay &&
                    !updated.isPlaying &&
                    updated.currentSec < 0.5 &&
                    elapsedSinceStart > 6_000L &&
                    controller.stallFallbackAttemptedForId != activeTrack.videoId
                ) {
                    controller.stallFallbackAttemptedForId = activeTrack.videoId
                    wv.loadUrl(YtClientDomBridge.buildWatchUrl(activeTrack.videoId))
                }

                // Auto-advance to next song when track finishes naturally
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

    // Thermal optimization + background audio guard:
    // Keep Chromium alive while YT Client is playing, buffering, or transitioning tracks;
    // only pause Chromium timers/compositor when inactive or explicitly paused by the user.
    val ytShouldStayAlive = isActiveEngine &&
        controller.playbackState.currentTrack != null &&
        (controller.playbackState.isPlaying ||
            controller.playbackState.isBuffering ||
            controller.pendingAutoPlay ||
            controller.userPausedAtMs == 0L)
    LaunchedEffect(ytShouldStayAlive, controller.playbackWebView) {
        val wv = controller.playbackWebView ?: return@LaunchedEffect
        (wv as? BackgroundAudioWebView)?.allowBackgroundPlayback = ytShouldStayAlive
        runCatching {
            if (ytShouldStayAlive) wv.onResume() else wv.onPause()
        }
    }

    // Re-assert background audio keep-alive on Activity ON_PAUSE / ON_STOP (screen-off or Back/Home)
    val ytLifecycleOwner = LocalLifecycleOwner.current
    val latestYtShouldStayAlive by rememberUpdatedState(ytShouldStayAlive)
    DisposableEffect(ytLifecycleOwner, controller) {
        val observer = LifecycleEventObserver { _, event ->
            if ((event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) &&
                latestYtShouldStayAlive &&
                controller.userPausedAtMs == 0L
            ) {
                val wv = controller.playbackWebView ?: return@LifecycleEventObserver
                (wv as? BackgroundAudioWebView)?.keepAliveForBackgroundAudio()
                wv.postDelayed({
                    if (latestYtShouldStayAlive && controller.userPausedAtMs == 0L) {
                        (wv as? BackgroundAudioWebView)?.keepAliveForBackgroundAudio()
                        runCatching { wv.evaluateJavascript(YtClientDomBridge.buildPlayJs(), null) }
                    }
                }, 350L)
                wv.postDelayed({
                    if (latestYtShouldStayAlive && controller.userPausedAtMs == 0L) {
                        (wv as? BackgroundAudioWebView)?.keepAliveForBackgroundAudio()
                        runCatching { wv.evaluateJavascript(YtClientDomBridge.buildPlayJs(), null) }
                    }
                }, 1100L)
            }
        }
        ytLifecycleOwner.lifecycle.addObserver(observer)
        onDispose { ytLifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Lazy mount: only spin up Chromium WebView when a YT track is actually playing (saves RAM & heat during browsing/local playback)
    if (controller.playbackState.currentTrack != null) {
        Box(
            modifier = Modifier
                .offset(x = (-10000).dp, y = (-10000).dp)
                .size(1.dp)
                .alpha(0f)
        ) {
            AndroidView(
                factory = { ctx ->
                    runCatching {
                    BackgroundAudioWebView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(240, 240)
                        setBackgroundColor(android.graphics.Color.TRANSPARENT)
                        isFocusable = false
                        isFocusableInTouchMode = false
                        isClickable = false
                        isLongClickable = false
                        importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                        WebSandboxHardener.applySandboxSettings(this)
                        settings.mediaPlaybackRequiresUserGesture = false
                        webChromeClient = WebChromeClient()
                        webViewClient = HardenedSandboxWebViewClient(
                            filterEngine = controller.filterEngine,
                            stats = controller.stats,
                            isShieldEnabled = { true },
                            onStatsChanged = { controller.blockedCount = controller.stats.totalBlocked() },
                            onLoadingChanged = { busy ->
                                if (!busy) {
                                    val loadedUrl = url.orEmpty()
                                    if (loadedUrl.contains("youtube.com", ignoreCase = true)) {
                                        controller.playbackEngineWarm = true
                                    }
                                }
                            }
                        )
                        controller.playbackWebView = this
                        val pending = controller.playbackState.currentTrack
                        if (pending != null) {
                            loadUrl(YtClientDomBridge.buildWatchUrl(pending.videoId))
                        } else {
                            loadUrl("https://music.youtube.com")
                        }
                    }
                    }.getOrElse { android.view.View(ctx) }
                },
                modifier = Modifier.size(1.dp)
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
                    if (track.durationText.isNotBlank()) {
                        Text("Duration: ${track.durationText}", style = MaterialTheme.typography.bodySmall, color = LiquidColors.TextSecondary)
                    }
                    Text(
                        "Source: YT Client · Protected by multi-layer Ad & Tracker Shield (${controller.blockedCount} blocked this session).",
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF3781FC)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Shield, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "YT Client Shield",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = LiquidColors.TextPrimary
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Multi-layer ad and tracker blocking is active across catalog browsing and playback.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LiquidColors.TextSecondary
                    )
                    Text(
                        "Blocked this session: ${controller.blockedCount} (Network: ${controller.stats.networkBlocked.get()} · Trackers: ${controller.stats.trackersStripped.get()} · Popups: ${controller.stats.popupsBlocked.get()})",
                        style = MaterialTheme.typography.bodySmall,
                        color = LiquidColors.TextPrimary
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        controller.clearSession()
                        controller.showShieldInfo = false
                        controller.loadCatalog(searchQuery, quickFilterLabel, force = true)
                    }
                ) {
                    Text("Clear Session")
                }
            },
            dismissButton = {
                TextButton(onClick = { controller.showShieldInfo = false }) {
                    Text("Done")
                }
            }
        )
    }
}

/**
 * Compact Liquid Glass shield & refresh status bar inside the YT Client Explore feed.
 */
@Composable
fun YtClientStatusHeader(
    blockedCount: Int,
    accentColor: Color,
    onShieldClick: () -> Unit,
    onRefreshClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = "Top Charts",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = LiquidColors.TextPrimary
            )
            Text(
                text = "Ad-shielded songs · tap any song to play",
                style = MaterialTheme.typography.bodySmall,
                color = LiquidColors.TextSecondary
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = accentColor.copy(alpha = 0.16f),
                border = BorderStroke(0.75.dp, accentColor.copy(alpha = 0.35f)),
                modifier = Modifier.clickable { onShieldClick() }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = "Shield status",
                        tint = accentColor,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "$blockedCount",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = LiquidColors.TextPrimary
                    )
                }
            }
            Surface(
                shape = CircleShape,
                color = Color.White.copy(alpha = 0.08f),
                modifier = Modifier
                    .size(34.dp)
                    .clickable { onRefreshClick() }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Refresh YT Client",
                        tint = LiquidColors.TextPrimary,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }
    }
}

/**
 * Horizontal Top Charts shelf matching MusicGallery's Explore artwork cards (#1 · 3:45 + circular play button).
 */
@Composable
fun YtClientTopChartsShelf(
    tracks: List<YtClientTrack>,
    playingVideoId: String?,
    isPlaying: Boolean,
    accentColor: Color,
    onPlayTrack: (YtClientTrack) -> Unit
) {
    if (tracks.isEmpty()) return
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 2.dp)
    ) {
        itemsIndexed(tracks.filter { it.videoId.isNotBlank() }.distinctBy { it.videoId }.take(8), key = { idx, t -> "yt_chart_${idx}_${t.videoId}" }) { idx, track ->
            val isThisPlaying = playingVideoId == track.videoId && isPlaying
            CalmSurfaceCard(
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .width(156.dp)
                    .tactilePress(pressedScale = 0.96f) { onPlayTrack(track) }
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(136.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0x28FFFFFF))
                    ) {
                        AsyncImage(
                            model = track.artworkUrl,
                            contentDescription = track.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        // Rank & duration badge (#1 · 3:45)
                        val rankLabel = if (track.durationText.isNotBlank()) {
                            "#${idx + 1} · ${track.durationText}"
                        } else {
                            "#${idx + 1}"
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(8.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xB80E1015))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = rankLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                                maxLines = 1
                            )
                        }
                        // Bottom-right circular accent play/pause button
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(8.dp)
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(accentColor),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isThisPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isThisPlaying) "Pause" else "Play",
                                tint = LiquidColors.Background,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (playingVideoId == track.videoId) accentColor else LiquidColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = track.artist,
                        style = MaterialTheme.typography.bodySmall,
                        color = LiquidColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Native Liquid Glass song row card matching MusicGallery's SomaFM / All Songs rows.
 */
@Composable
fun YtClientTrackRowCard(
    track: YtClientTrack,
    isSelected: Boolean,
    isPlaying: Boolean,
    isLiked: Boolean,
    accentColor: Color,
    onPlayClick: () -> Unit,
    onLikeClick: () -> Unit,
    onInfoClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    CalmSurfaceCard(
        modifier = modifier
            .fillMaxWidth()
            .tactilePress(pressedScale = 0.975f) { onPlayClick() },
        shape = RoundedCornerShape(22.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0x28FFFFFF)),
                contentAlignment = Alignment.Center
            ) {
                AsyncImage(
                    model = track.artworkUrl,
                    contentDescription = track.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (isSelected) accentColor else LiquidColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = LiquidColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(top = 2.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(accentColor.copy(alpha = 0.16f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "YT Client",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = accentColor,
                            maxLines = 1
                        )
                    }
                    if (track.durationText.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0xFF3781FC).copy(alpha = 0.18f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = track.durationText,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = Color(0xFF8AB4F8),
                                maxLines = 1
                            )
                        }
                    }
                }
            }
            IconButton(onClick = onLikeClick, modifier = Modifier.size(34.dp)) {
                Icon(
                    imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = "Like",
                    tint = if (isLiked) accentColor else LiquidColors.TextSecondary,
                    modifier = Modifier.size(19.dp)
                )
            }
            IconButton(onClick = onInfoClick, modifier = Modifier.size(34.dp)) {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = "Track info",
                    tint = LiquidColors.TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(Modifier.width(4.dp))
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(accentColor)
                    .clickable { onPlayClick() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isSelected && isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isSelected && isPlaying) "Pause" else "Play",
                    tint = LiquidColors.Background,
                    modifier = Modifier.size(21.dp)
                )
            }
        }
    }
}

/**
 * Floating Liquid Glass mini-player docked above the bottom navigation bar whenever a
 * YT Client track is playing.
 */
@Composable
fun YtClientMiniPlayer(
    playbackState: YtPlaybackState,
    isLiked: Boolean,
    accentColor: Color,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onLike: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val track = playbackState.currentTrack ?: return
    val progress = if (playbackState.durationSec > 0.0) {
        (playbackState.currentSec / playbackState.durationSec).toFloat().coerceIn(0f, 1f)
    } else 0f

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = Color(0xEC15181F),
        border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.14f)),
        shadowElevation = 12.dp,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AsyncImage(
                    model = track.artworkUrl,
                    contentDescription = track.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0x28FFFFFF))
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = LiquidColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val timeHint = if (playbackState.durationSec > 0.0) {
                        "${YtClientDomBridge.formatSeconds(playbackState.currentSec)} / ${YtClientDomBridge.formatSeconds(playbackState.durationSec)}"
                    } else if (playbackState.isBuffering) {
                        "Loading audio…"
                    } else {
                        track.artist
                    }
                    Text(
                        text = timeHint,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        color = LiquidColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onLike, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = "Like",
                        tint = if (isLiked) accentColor else LiquidColors.TextSecondary,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.12f))
                        .clickable { onTogglePlayPause() },
                    contentAlignment = Alignment.Center
                ) {
                    if (playbackState.isBuffering && !playbackState.isPlaying) {
                        CircularProgressIndicator(
                            color = accentColor,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Icon(
                            imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = "Play or Pause",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                IconButton(onClick = onNext, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "Next track",
                        tint = Color.White,
                        modifier = Modifier.size(21.dp)
                    )
                }
                IconButton(onClick = onClose, modifier = Modifier.size(30.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Stop YT Client",
                        tint = LiquidColors.TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            if (progress > 0f) {
                LinearProgressIndicator(
                    progress = { progress },
                    color = accentColor,
                    trackColor = Color.White.copy(alpha = 0.08f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.5.dp)
                )
            }
        }
    }
}
