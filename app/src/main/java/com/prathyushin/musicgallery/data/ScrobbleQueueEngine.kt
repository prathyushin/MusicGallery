package com.prathyushin.musicgallery.data

import android.content.Context
import com.prathyushin.musicgallery.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

enum class ScrobbleService(val label: String, val endpoint: String) {
    LISTENBRAINZ("ListenBrainz", "https://api.listenbrainz.org/1/submit-listens"),
    LASTFM("Last.fm", "https://ws.audioscrobbler.com/2.0/")
}

data class QueuedScrobble(
    val trackId: Long,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val listenedAtEpochSec: Long
)

/**
 * Privacy-first, offline-queued ListenBrainz / Last.fm scrobbler.
 * Strictly opt-in: queues qualified listens locally while offline and formats
 * standards-compliant ListenBrainz v1 JSON batches for sync when online.
 */
object ScrobbleQueueEngine {
    private val queue = mutableListOf<QueuedScrobble>()

    /** Standard scrobble rule: track > 30s and played >= 50% or >= 4 minutes. */
    fun isQualifiedScrobble(durationMs: Long, playedMs: Long): Boolean {
        if (durationMs < 30_000L) return false
        return playedMs >= (durationMs / 2L) || playedMs >= 240_000L
    }

    @Synchronized
    fun enqueueIfQualified(track: Track, playedMs: Long, nowEpochSec: Long = System.currentTimeMillis() / 1000L): Boolean {
        if (!isQualifiedScrobble(track.durationMs, playedMs)) return false
        queue += QueuedScrobble(
            trackId = track.id,
            title = track.title,
            artist = track.artist,
            album = track.album,
            durationMs = track.durationMs,
            listenedAtEpochSec = nowEpochSec
        )
        return true
    }

    @Synchronized
    fun pendingCount(): Int = queue.size

    @Synchronized
    fun snapshotQueue(): List<QueuedScrobble> = queue.toList()

    @Synchronized
    fun clearQueue() {
        queue.clear()
    }

    /** Builds a ListenBrainz API v1 `import` JSON payload for all queued offline listens. */
    fun buildListenBrainzPayload(items: List<QueuedScrobble>): String {
        fun esc(s: String) = s.replace("\\", "\\\\").replace("\"", "\\\"")
        val entries = items.joinToString(",") { item ->
            "{\"listened_at\":${item.listenedAtEpochSec}," +
                "\"track_metadata\":{" +
                "\"artist_name\":\"${esc(item.artist)}\"," +
                "\"track_name\":\"${esc(item.title)}\"," +
                "\"release_name\":\"${esc(item.album)}\"}}"
        }
        return "{\"listen_type\":\"import\",\"payload\":[$entries]}"
    }
}
