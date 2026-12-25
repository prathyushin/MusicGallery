package com.prathyushin.musicgallery.data

import android.content.Context
import android.net.ConnectivityManager
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.model.TrackSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

enum class LibraryOrigin(val badgeLabel: String) {
    LOCAL("Local"),
    DOWNLOADED("Downloaded"),
    STREAMED("Streamed")
}

enum class LibraryOriginFilter(val label: String) {
    ALL("All"),
    LOCAL("Local"),
    DOWNLOADED("Downloaded"),
    STREAMED("Streamed")
}

enum class TrackDownloadStatus {
    IDLE,
    DOWNLOADING,
    DOWNLOADED,
    FAILED
}

data class UnifiedLibraryEntry(
    val track: Track,
    val origin: LibraryOrigin
)

/**
 * Core coordinator for MusicGallery's Hybrid Music Platform:
 * - Unifies Local, Downloaded, and Streamed tracks into one deduplicated Library
 * - Prefers instant local/downloaded playback over remote streaming when a matching copy exists
 * - Provides Wi-Fi-aware prefetch budgeting for aggressive caching on unmetered networks
 */
object HybridLibraryManager {

    private val punctuationRegex = Regex("[^a-z0-9\\s]")
    private val whitespaceRegex = Regex("\\s+")

    /**
     * Classifies a [Track] as [LibraryOrigin.DOWNLOADED], [LibraryOrigin.LOCAL], or [LibraryOrigin.STREAMED].
     */
    fun classifyOrigin(
        track: Track,
        downloadedTrackIds: Set<Long> = emptySet()
    ): LibraryOrigin {
        val isRemote = LibraryAudioFilter.isStreamTrack(track.id, track.contentUri) ||
            track.source is TrackSource.OpenCatalog ||
            track.source is TrackSource.SelfHosted ||
            track.source is TrackSource.PluginStream

        if (track.id in downloadedTrackIds) {
            return LibraryOrigin.DOWNLOADED
        }

        val pathLower = "${track.filePath} ${track.folderPath} ${track.folderName}".lowercase(Locale.ROOT)
        val isAppDownloadFolder = pathLower.contains("musicgallery") ||
            pathLower.contains("music_gallery") ||
            pathLower.contains("offline_downloads")

        return when {
            !isRemote && isAppDownloadFolder -> LibraryOrigin.DOWNLOADED
            !isRemote -> LibraryOrigin.LOCAL
            else -> LibraryOrigin.STREAMED
        }
    }

    /**
     * Builds a canonical match key (`normalizedTitle::normalizedArtist`) for deduplicating
     * streamed tracks against local/downloaded copies.
     */
    fun canonicalKey(track: Track): String {
        val cleanTitle = track.title
            .lowercase(Locale.ROOT)
            .replace(punctuationRegex, " ")
            .replace(whitespaceRegex, " ")
            .trim()
        val cleanArtist = track.artist
            .lowercase(Locale.ROOT)
            .replace(punctuationRegex, " ")
            .replace(whitespaceRegex, " ")
            .trim()
        return "$cleanTitle::$cleanArtist"
    }

    /**
     * Merges local/downloaded library tracks and saved/played stream tracks into a single
     * deduplicated Unified Library. When both an offline copy and a streamed version exist,
     * the offline copy is kept and the duplicate stream entry is suppressed.
     */
    fun mergeUnifiedLibrary(
        localTracks: List<Track>,
        streamedTracks: List<Track>,
        downloadedTrackIds: Set<Long> = emptySet()
    ): List<UnifiedLibraryEntry> {
        val result = ArrayList<UnifiedLibraryEntry>(localTracks.size + streamedTracks.size)
        val seenIds = HashSet<Long>(localTracks.size + streamedTracks.size)
        val seenOfflineKeys = HashSet<String>(localTracks.size)

        for (local in localTracks) {
            if (!seenIds.add(local.id)) continue
            val origin = classifyOrigin(local, downloadedTrackIds)
            result += UnifiedLibraryEntry(track = local, origin = origin)
            val key = canonicalKey(local)
            if (key != "::") seenOfflineKeys += key
        }

        for (stream in streamedTracks) {
            if (!seenIds.add(stream.id)) continue
            val key = canonicalKey(stream)
            if (key != "::" && key in seenOfflineKeys) {
                // Offline/downloaded copy already present in unified library — prefer offline
                continue
            }
            val origin = classifyOrigin(stream, downloadedTrackIds)
            result += UnifiedLibraryEntry(track = stream, origin = origin)
        }

        return result
    }

    fun filterByOrigin(
        entries: List<UnifiedLibraryEntry>,
        filter: LibraryOriginFilter
    ): List<UnifiedLibraryEntry> = when (filter) {
        LibraryOriginFilter.ALL -> entries
        LibraryOriginFilter.LOCAL -> entries.filter { it.origin == LibraryOrigin.LOCAL }
        LibraryOriginFilter.DOWNLOADED -> entries.filter { it.origin == LibraryOrigin.DOWNLOADED }
        LibraryOriginFilter.STREAMED -> entries.filter { it.origin == LibraryOrigin.STREAMED }
    }

    /**
     * Smart Playback Resolver: if [requested] is a remote stream and a matching local or
     * downloaded copy exists in [localLibrary], returns the offline copy for instant zero-buffering playback.
     */
    fun resolvePreferredPlaybackTrack(
        requested: Track,
        localLibrary: List<Track>
    ): Track {
        if (!LibraryAudioFilter.isStreamTrack(requested.id, requested.contentUri)) {
            return requested
        }
        if (localLibrary.isEmpty()) return requested

        val targetKey = canonicalKey(requested)
        if (targetKey == "::") return requested

        val offlineMatch = localLibrary.firstOrNull { candidate ->
            !LibraryAudioFilter.isStreamTrack(candidate.id, candidate.contentUri) &&
                canonicalKey(candidate) == targetKey
        }
        return offlineMatch ?: requested
    }

    /**
     * Resolves an entire queue with local-first preference, returning the upgraded queue
     * and the count of streamed tracks that were seamlessly upgraded to offline copies.
     */
    fun resolvePreferredQueue(
        queue: List<Track>,
        localLibrary: List<Track>
    ): Pair<List<Track>, Int> {
        if (queue.isEmpty() || localLibrary.isEmpty()) return queue to 0

        val offlineByKey = HashMap<String, Track>(localLibrary.size)
        for (candidate in localLibrary) {
            if (LibraryAudioFilter.isStreamTrack(candidate.id, candidate.contentUri)) continue
            val key = canonicalKey(candidate)
            if (key != "::") offlineByKey.putIfAbsent(key, candidate)
        }
        if (offlineByKey.isEmpty()) return queue to 0

        var upgradedCount = 0
        val resolved = queue.map { track ->
            if (!LibraryAudioFilter.isStreamTrack(track.id, track.contentUri)) {
                track
            } else {
                val match = offlineByKey[canonicalKey(track)]
                if (match != null) {
                    upgradedCount++
                    match
                } else {
                    track
                }
            }
        }
        return resolved to upgradedCount
    }

    /**
     * Wi-Fi-aware prefetch depth: aggressively caches upcoming tracks on unmetered Wi-Fi,
     * while conserving mobile data on metered cellular networks.
     */
    fun recommendedPrefetchCount(isUnmeteredWifi: Boolean): Int =
        if (isUnmeteredWifi) 3 else 1

    fun isOnUnmeteredWifi(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        return !cm.isActiveNetworkMetered
    }
}

/**
 * Live observable download state registry enabling stream-first → download-later workflows
 * across Library, Discover, and Now Playing.
 */
object HybridDownloadCoordinator {
    private val _statuses = MutableStateFlow<Map<Long, TrackDownloadStatus>>(emptyMap())
    val statuses: StateFlow<Map<Long, TrackDownloadStatus>> = _statuses.asStateFlow()

    fun markDownloading(trackId: Long) {
        _statuses.value = _statuses.value + (trackId to TrackDownloadStatus.DOWNLOADING)
    }

    fun markDownloaded(trackId: Long) {
        _statuses.value = _statuses.value + (trackId to TrackDownloadStatus.DOWNLOADED)
    }

    fun markFailed(trackId: Long) {
        _statuses.value = _statuses.value + (trackId to TrackDownloadStatus.FAILED)
    }

    fun downloadedTrackIds(): Set<Long> =
        _statuses.value.filterValues { it == TrackDownloadStatus.DOWNLOADED }.keys
}
