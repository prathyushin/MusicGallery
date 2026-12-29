package com.prathyushin.musicgallery.playback

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import com.prathyushin.musicgallery.data.OfflineDownloadManager
import com.prathyushin.musicgallery.data.OfflineDownloadStatus
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.radio.HybridEndlessQueueEngine
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.abs

/**
 * Bookmark saved when an online song runs out of buffer mid-track in a cellular dead zone
 * (e.g. driving into a forest or tunnel), allowing seamless auto-resume if playback had to pause.
 */
data class OfflineResumeBookmark(
    val track: Track,
    val positionMs: Long,
    val savedAtMs: Long = System.currentTimeMillis()
)

enum class OfflineFallbackTier {
    VIBE_LOCKED_LOCAL,
    CLOSEST_ENERGY_LOCAL,
    NO_LOCAL_TRACKS
}

data class OfflineFailoverPlan(
    val tier: OfflineFallbackTier,
    val tracks: List<Track>,
    val statusLabel: String
)

/**
 * Tracks mid-song buffer exhaustion on online WebView engines (YT Client & JioSaavn).
 * Lets buffered audio finish naturally in a dead zone, then triggers failover the instant
 * progress freezes for [OFFLINE_STALL_THRESHOLD_MS].
 */
class MidTrackStallTracker(
    private val offlineStallThresholdMs: Long = OFFLINE_STALL_THRESHOLD_MS
) {
    private var trackedId: String? = null
    private var lastSec: Double = -1.0
    private var lastProgressAtMs: Long = 0L
    private var triggeredForId: String? = null

    fun reset() {
        trackedId = null
        lastSec = -1.0
        lastProgressAtMs = 0L
        triggeredForId = null
    }

    /**
     * Call on each playback poll tick. Returns `true` exactly once when an online track
     * has stalled while offline and should fail over to local/downloaded music.
     */
    fun onPoll(
        trackKey: String,
        currentSec: Double,
        isPlaying: Boolean,
        isOnline: Boolean,
        userPaused: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (userPaused) {
            lastProgressAtMs = nowMs
            return false
        }
        if (trackedId != trackKey) {
            trackedId = trackKey
            lastSec = currentSec
            lastProgressAtMs = nowMs
            triggeredForId = null
            return false
        }
        // Still actively making progress (buffered audio playing through the dead zone)
        if (isPlaying && abs(currentSec - lastSec) >= 0.15) {
            lastSec = currentSec
            lastProgressAtMs = nowMs
            return false
        }
        // Online: do not trigger offline dead-zone failover
        if (isOnline) {
            if (isPlaying) lastProgressAtMs = nowMs
            return false
        }
        // Offline & progress frozen beyond threshold -> trigger failover once for this track
        if (triggeredForId != trackKey && (nowMs - lastProgressAtMs) >= offlineStallThresholdMs) {
            triggeredForId = trackKey
            return true
        }
        return false
    }

    companion object {
        const val OFFLINE_STALL_THRESHOLD_MS: Long = 4_500L
    }
}

/**
 * Offline Resilience & Dead-Zone Continuity Engine (Car / Forest / Tunnel mode):
 * - Observes live validated internet connectivity (`NET_CAPABILITY_VALIDATED`)
 * - Resolves local device songs + completed offline downloads from [OfflineDownloadManager]
 * - Builds a 3-tier Vibe-Locked Local Emergency Queue so music never drops into silence
 *   or clashes in mood when driving into a no-network zone
 * - Restores online discovery cleanly when signal stabilizes after leaving the dead zone
 */
object OfflineResilienceEngine {

    const val SIGNAL_RESTORE_DEBOUNCE_MS: Long = 3_500L

    @Volatile
    var testOnlineOverride: Boolean? = null

    fun isOnlineNow(context: Context): Boolean {
        testOnlineOverride?.let { return it }
        return runCatching {
            val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return true
            val active = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(active) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        }.getOrDefault(true)
    }

    fun observeOnlineStatus(context: Context): Flow<Boolean> = callbackFlow {
        trySend(isOnlineNow(context))
        val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        if (cm == null) {
            awaitClose {}
            return@callbackFlow
        }
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                trySend(isOnlineNow(context))
            }

            override fun onLost(network: Network) {
                trySend(isOnlineNow(context))
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                val validated = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                trySend(testOnlineOverride ?: validated)
            }
        }
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        val registered = runCatching {
            cm.registerNetworkCallback(request, callback)
            true
        }.getOrDefault(false)
        awaitClose {
            if (registered) {
                runCatching { cm.unregisterNetworkCallback(callback) }
            }
        }
    }.distinctUntilChanged()

    /**
     * Returns `true` if [track] requires an active internet connection (and is not downloaded locally).
     */
    fun requiresNetwork(track: Track): Boolean {
        if (resolveOfflinePlayableTrack(track) != null) return false
        return VibeLockedMasterConductor.isYtTrack(track) ||
            VibeLockedMasterConductor.isJioSaavnTrack(track) ||
            HybridEndlessQueueEngine.isOnlineTrack(track)
    }

    /**
     * Resolves [track] to an offline-playable [Track] if it is a local file OR a completed
     * offline download in [OfflineDownloadManager]; returns `null` if it requires network.
     */
    fun resolveOfflinePlayableTrack(track: Track): Track? {
        val isRemote = VibeLockedMasterConductor.isYtTrack(track) ||
            VibeLockedMasterConductor.isJioSaavnTrack(track) ||
            HybridEndlessQueueEngine.isOnlineTrack(track)
        if (!isRemote) return track

        val downloadTask = runCatching { OfflineDownloadManager.taskForTrack(track) }.getOrNull()
        if (downloadTask != null && downloadTask.status == OfflineDownloadStatus.COMPLETED) {
            return downloadTask.effectiveTrack()
        }
        return null
    }

    /**
     * Finds the next offline-playable index in [queue] starting at [startIndex] (stepping by [delta]).
     */
    fun findNextPlayableIndex(
        queue: List<Track>,
        startIndex: Int,
        delta: Int,
        isOnline: Boolean
    ): Int {
        if (queue.isEmpty() || delta == 0) return -1
        var idx = startIndex + delta
        while (idx in queue.indices) {
            if (isOnline || !requiresNetwork(queue[idx])) {
                return idx
            }
            idx += delta
        }
        return -1
    }

    /**
     * 3-Tier Forest Dead-Zone Fallback Queue Builder:
     * - Tier 1: Vibe-Locked Local/Downloaded tracks matching [seed] (zero whiplash, car-friendly)
     * - Tier 2: Closest-energy Local/Downloaded tracks (avoiding hard mood clashes when possible)
     * - Tier 3: Empty (device has 0 local/downloaded audio files)
     */
    fun buildOfflineFailoverPlan(
        seed: Track,
        localLibrary: List<Track>,
        downloadedTracks: List<Track> = emptyList(),
        favoriteIds: Set<Long> = emptySet(),
        outputCategory: AudioOutputCategory = AudioOutputCategory.CAR_AUDIO,
        limit: Int = 20
    ): OfflineFailoverPlan {
        val offlinePool = LinkedHashMap<String, Track>()
        (downloadedTracks + localLibrary).forEach { cand ->
            val resolved = resolveOfflinePlayableTrack(cand) ?: return@forEach
            if (resolved.id == seed.id) return@forEach
            offlinePool.putIfAbsent(resolved.resolvedStableKey(), resolved)
        }

        if (offlinePool.isEmpty()) {
            return OfflineFailoverPlan(
                tier = OfflineFallbackTier.NO_LOCAL_TRACKS,
                tracks = emptyList(),
                statusLabel = "No signal · Will resume when back online"
            )
        }

        val allOffline = offlinePool.values.toList()

        // Tier 1: Strict Vibe-Locked Local/Downloaded mix via VibeLockedMasterConductor
        val vibeLocked = VibeLockedMasterConductor.buildVibeLockedMixedQueue(
            seed = seed,
            localPool = allOffline,
            openPool = emptyList(),
            ytPool = emptyList(),
            jioSaavnPool = emptyList(),
            favoriteIds = favoriteIds,
            outputCategory = outputCategory,
            limit = limit + 1
        ).drop(1) // drop the online seed itself

        if (vibeLocked.isNotEmpty()) {
            return OfflineFailoverPlan(
                tier = OfflineFallbackTier.VIBE_LOCKED_LOCAL,
                tracks = vibeLocked,
                statusLabel = "Offline · Local Vibe Mix"
            )
        }

        // Tier 2: Closest-energy local tracks (preferring non-clashing mood clusters first)
        val seedVibe = HybridEndlessQueueEngine.classifyTrackVibe(seed)
        val sortedByEnergy = allOffline.sortedWith(
            compareBy<Track>(
                { HybridEndlessQueueEngine.isHardMoodClash(seedVibe.cluster, HybridEndlessQueueEngine.classifyTrackVibe(it).cluster) },
                { abs(HybridEndlessQueueEngine.classifyTrackVibe(it).energy - seedVibe.energy) }
            )
        ).take(limit)

        return OfflineFailoverPlan(
            tier = OfflineFallbackTier.CLOSEST_ENERGY_LOCAL,
            tracks = sortedByEnergy,
            statusLabel = "Offline · Local Library Fallback"
        )
    }
}
