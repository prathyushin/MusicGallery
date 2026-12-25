package com.prathyushin.musicgallery.playback

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.exoplayer.source.preload.DefaultPreloadManager
import androidx.media3.exoplayer.source.preload.TargetPreloadStatusControl
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Tiered proximity preloading policy for Media3's [DefaultPreloadManager]:
 * - `delta == +1`: buffer 5,000 ms (or hook range in Vibe Samples) for zero-latency next transition
 * - `delta == -1`: buffer 1,500 ms for instant back-skip
 * - `|delta| == 2`: `PRELOAD_STATUS_TRACKS_SELECTED`
 * - `|delta| in 3..4`: `PRELOAD_STATUS_SOURCE_PREPARED`
 * - `|delta| > 4`: `PRELOAD_STATUS_NOT_PRELOADED` (evicted via sliding window to prevent OOM)
 */
@OptIn(UnstableApi::class)
class QueueTargetPreloadControl :
    TargetPreloadStatusControl<Int, DefaultPreloadManager.PreloadStatus> {

    @Volatile
    var currentPlayingIndex: Int = C.INDEX_UNSET

    @Volatile
    var hookOffsetsMs: Map<Int, Long> = emptyMap()

    override fun getTargetPreloadStatus(rankingData: Int): DefaultPreloadManager.PreloadStatus {
        if (currentPlayingIndex == C.INDEX_UNSET) {
            return DefaultPreloadManager.PreloadStatus.PRELOAD_STATUS_NOT_PRELOADED
        }
        val delta = rankingData - currentPlayingIndex
        return when {
            delta == 1 -> {
                val hookStart = hookOffsetsMs[rankingData]
                if (hookStart != null && hookStart > 0L) {
                    DefaultPreloadManager.PreloadStatus.specifiedRangeLoaded(hookStart, 5_000L)
                } else {
                    DefaultPreloadManager.PreloadStatus.specifiedRangeLoaded(5_000L)
                }
            }
            delta == -1 -> DefaultPreloadManager.PreloadStatus.specifiedRangeLoaded(1_500L)
            abs(delta) == 2 -> DefaultPreloadManager.PreloadStatus.PRELOAD_STATUS_TRACKS_SELECTED
            abs(delta) <= 4 -> DefaultPreloadManager.PreloadStatus.PRELOAD_STATUS_SOURCE_PREPARED
            else -> DefaultPreloadManager.PreloadStatus.PRELOAD_STATUS_NOT_PRELOADED
        }
    }
}

/**
 * Coordinates Media3 sliding-window preload eviction and Wi-Fi-gated 96 KB byte-range disk
 * pre-caching (`CacheWriter`) for the top 3 upcoming online items (~4-6 seconds of 128-192 kbps
 * AAC/Opus audio).
 */
@OptIn(UnstableApi::class)
class QueuePreloadCoordinator(
    private val context: Context,
    private val scope: CoroutineScope,
    private val preloadControl: QueueTargetPreloadControl = QueueTargetPreloadControl()
) {
    private val trackedWindow = linkedMapOf<Int, MediaItem>()
    private var byteRangeJob: Job? = null

    private var virtualResolveJob: Job? = null

    fun syncWindow(
        preloadManager: DefaultPreloadManager?,
        queueItems: List<MediaItem>,
        currentIndex: Int,
        cacheDataSourceFactory: CacheDataSource.Factory? = null,
        wifiOnlyPreCache: Boolean = true,
        streamUriResolver: MgStreamUriResolver? = null
    ) {
        preloadControl.currentPlayingIndex = currentIndex
        if (preloadManager != null) {
            val keepRange = (currentIndex - 1).coerceAtLeast(0)..(currentIndex + 4).coerceAtMost(queueItems.lastIndex)
            val staleIndices = trackedWindow.keys.filter { it !in keepRange }
            for (idx in staleIndices) {
                trackedWindow.remove(idx)?.let { staleItem ->
                    runCatching { preloadManager.remove(staleItem) }
                }
            }
            for (idx in keepRange) {
                if (idx !in trackedWindow && idx in queueItems.indices) {
                    val item = queueItems[idx]
                    trackedWindow[idx] = item
                    runCatching { preloadManager.add(item, idx) }
                }
            }
            runCatching { preloadManager.invalidate() }
        }

        // Lazily resolve virtual stream IDs (mg-stream:// / mg://) for the next 2–3 queue items
        // while the current track plays so transitions stay instant without storing expiring URLs.
        if (streamUriResolver != null) {
            val upcomingVirtual = (1..3)
                .mapNotNull { offset -> queueItems.getOrNull(currentIndex + offset)?.localConfiguration?.uri }
                .filter { MgStreamUriResolver.isVirtualStreamScheme(it.scheme) }
            if (upcomingVirtual.isNotEmpty()) {
                virtualResolveJob?.cancel()
                virtualResolveJob = scope.launch(Dispatchers.IO) {
                    upcomingVirtual.forEach { uri ->
                        runCatching { streamUriResolver.prefetchVirtualUri(uri) }
                    }
                }
            }
        }

        if (cacheDataSourceFactory != null && (!wifiOnlyPreCache || isOnUnmeteredWifi(context))) {
            val upcomingOnline = (1..3)
                .mapNotNull { offset -> queueItems.getOrNull(currentIndex + offset) }
                .mapNotNull { item ->
                    val uri = item.localConfiguration?.uri ?: return@mapNotNull null
                    if (uri.scheme != "http" && uri.scheme != "https") return@mapNotNull null
                    val stableKey = item.localConfiguration?.customCacheKey
                        ?.takeIf { it.isNotBlank() }
                        ?: item.mediaId.takeIf { it.isNotBlank() }
                    uri to stableKey
                }
            if (upcomingOnline.isNotEmpty()) {
                prefetchByteRanges(upcomingOnline, cacheDataSourceFactory)
            }
        }
    }

    fun cancelPendingPrefetch() {
        byteRangeJob?.cancel()
        byteRangeJob = null
        virtualResolveJob?.cancel()
        virtualResolveJob = null
    }

    private fun prefetchByteRanges(
        targets: List<Pair<Uri, String?>>,
        cacheDataSourceFactory: CacheDataSource.Factory
    ) {
        byteRangeJob?.cancel()
        byteRangeJob = scope.launch(Dispatchers.IO) {
            for ((uri, stableKey) in targets) {
                runCatching {
                    val dataSource = cacheDataSourceFactory.createDataSource()
                    val spec = DataSpec.Builder()
                        .setUri(uri)
                        .setPosition(0L)
                        .setLength(PREFETCH_BYTE_RANGE_BYTES)
                        .apply { if (stableKey != null) setKey(stableKey) }
                        .build()
                    CacheWriter(dataSource, spec, null, null).cache()
                }
            }
        }
    }

    fun clear(preloadManager: DefaultPreloadManager?) {
        byteRangeJob?.cancel()
        if (preloadManager != null) {
            for (item in trackedWindow.values) {
                runCatching { preloadManager.remove(item) }
            }
        }
        trackedWindow.clear()
        preloadControl.currentPlayingIndex = C.INDEX_UNSET
    }

    companion object {
        const val PRELOAD_BUFFER_CAP_BYTES = 128 * 1024 * 1024
        const val PREFETCH_BYTE_RANGE_BYTES = 96L * 1024L

        fun isOnUnmeteredWifi(context: Context): Boolean {
            return runCatching {
                val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                    ?: return false
                val network = cm.activeNetwork ?: return false
                val caps = cm.getNetworkCapabilities(network) ?: return false
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
            }.getOrDefault(false)
        }
    }
}
