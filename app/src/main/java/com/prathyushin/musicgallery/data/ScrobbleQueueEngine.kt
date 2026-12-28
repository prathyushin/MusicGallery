package com.prathyushin.musicgallery.data

import android.content.Context
import com.prathyushin.musicgallery.AppVersion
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
        // Idempotent dedupe: ignore duplicate scrobble for the same track within 5s
        if (queue.any { it.trackId == track.id && kotlin.math.abs(it.listenedAtEpochSec - nowEpochSec) <= 5L }) {
            return false
        }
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
    internal fun removeSubmittedItems(submitted: List<QueuedScrobble>) {
        if (submitted.isEmpty()) return
        val keys = submitted.map { it.trackId to it.listenedAtEpochSec }.toSet()
        queue.removeAll { (it.trackId to it.listenedAtEpochSec) in keys }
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

    suspend fun syncPendingToListenBrainz(context: Context): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val token = LegalCatalogCredStore(context).getListenBrainzToken()
            require(token.isNotBlank()) { "Add your ListenBrainz user token first" }
            val items = snapshotQueue()
            if (items.isEmpty()) return@runCatching 0
            if (!NetworkRateLimiter.allowRequest("listenbrainz_submit", 1_000L)) {
                error("ListenBrainz rate limit active, retry shortly")
            }
            val payload = buildListenBrainzPayload(items)
            val conn = (URL(ScrobbleService.LISTENBRAINZ.endpoint).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8_000
                readTimeout = 10_000
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Authorization", "Token $token")
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("User-Agent", AppVersion.USER_AGENT)
            }
            try {
                conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                if (code !in 200..299) error("ListenBrainz HTTP $code")
                removeSubmittedItems(items)
                items.size
            } finally {
                conn.disconnect()
            }
        }
    }
}
