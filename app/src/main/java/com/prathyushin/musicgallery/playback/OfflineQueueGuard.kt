package com.prathyushin.musicgallery.playback

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.radio.HybridEndlessQueueEngine

/**
 * Keeps mixed Local + Streaming World + Open Catalog queues playing seamlessly when the device goes offline.
 */
object OfflineQueueGuard {

    /**
     * Returns true if [track] can be played locally without an active internet connection.
     */
    fun isTrackPlayableOffline(track: Track): Boolean {
        val uri = track.contentUri.orEmpty().trim()
        if (uri.isBlank()) return false
        if (VibeLockedMasterConductor.isYtTrack(track)) return false
        if (HybridEndlessQueueEngine.isOnlineTrack(track)) return false
        return true
    }

    /**
     * Checks whether the device currently has an active internet-capable network.
     */
    fun isDeviceOnline(context: Context): Boolean {
        return runCatching {
            val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return true
            val active = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(active) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }.getOrDefault(true)
    }

    /**
     * Finds the next index in [queue] starting from [currentIndex] moving in direction [delta] (+1 or -1)
     * that is playable when offline. Returns -1 if no offline-playable track exists in that direction.
     */
    fun findNextOfflineTrackIndex(
        queue: List<Track>,
        currentIndex: Int,
        delta: Int
    ): Int {
        if (queue.isEmpty() || delta == 0) return -1
        val step = if (delta > 0) 1 else -1
        var idx = currentIndex + step
        while (idx in queue.indices) {
            if (isTrackPlayableOffline(queue[idx])) return idx
            idx += step
        }
        return -1
    }
}
