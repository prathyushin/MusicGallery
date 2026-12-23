package com.prathyushin.musicgallery.radio

import android.content.Context
import com.prathyushin.musicgallery.AppVersion
import com.prathyushin.musicgallery.playback.QueuePreloadCoordinator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class HybridSimilarCandidate(
    val title: String,
    val artist: String,
    val sourceProtocol: String, // "listenbrainz", "opensubsonic", "audius"
    val externalId: String,
    val streamUrl: String? = null,
    val artworkUrl: String? = null,
    val durationMs: Long = 0L,
    val hookStartMs: Long = 35_000L,
    val similarityScore: Float = 0.7f
)

/**
 * Wi-Fi-guarded Hybrid Online Discovery connectors across three open protocols:
 * 1. ListenBrainz / MetaBrainz Labs (`similar-recordings` / MBID lookups)
 * 2. OpenSubsonic / Navidrome (`getOpenSubsonicExtensions` capability probe + `getSimilarSongs2` /
 *    AudioMuse-AI `getSonicSimilarTracks` & `findSonicPath`, falling back cleanly on 404)
 * 3. Audius Public REST API (zero-account legal independent streaming & Vibe Samples)
 */
object HybridDiscoveryConnectors {
    private const val CONNECT_TIMEOUT_MS = 3_500
    private const val READ_TIMEOUT_MS = 4_500

    fun canUseHybridDiscovery(
        context: Context,
        hybridEnabled: Boolean,
        wifiOnlyGuard: Boolean = true
    ): Boolean {
        if (!hybridEnabled) return false
        return !wifiOnlyGuard || QueuePreloadCoordinator.isOnUnmeteredWifi(context)
    }

    /**
     * Resolves a local track's MusicBrainz Recording MBID via public MusicBrainz search and
     * queries ListenBrainz Labs `similar-recordings` for collaborative-filtering neighbors.
     */
    suspend fun fetchListenBrainzSimilar(
        title: String,
        artist: String,
        limit: Int = 10
    ): List<HybridSimilarCandidate> = withContext(Dispatchers.IO) {
        if (title.isBlank() || artist.isBlank()) return@withContext emptyList()
        runCatching {
            val q = URLEncoder.encode("recording:\"$title\" AND artist:\"$artist\"", "UTF-8")
            val mbJson = httpGetJson("https://musicbrainz.org/ws/2/recording/?query=$q&fmt=json&limit=1")
                ?: return@withContext emptyList()
            val recordings = JSONObject(mbJson).optJSONArray("recordings") ?: return@withContext emptyList()
            if (recordings.length() == 0) return@withContext emptyList()
            val mbid = recordings.getJSONObject(0).optString("id").takeIf { it.isNotBlank() }
                ?: return@withContext emptyList()

            val lbUrl = "https://labs.api.listenbrainz.org/similar-recordings/json" +
                "?recording_mbids=$mbid&algorithm=session_based_days_7500_session_300_contribution_5_threshold_10_limit_100_filter_true_skip_30"
            val lbRaw = httpGetJson(lbUrl) ?: return@withContext emptyList()
            val arr = JSONArray(lbRaw)
            buildList {
                for (i in 0 until minOf(arr.length(), limit)) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val recName = obj.optString("recording_name").trim()
                    val artName = obj.optString("artist_credit_name").trim()
                    val recMbid = obj.optString("recording_mbid").trim()
                    if (recName.isNotEmpty() && artName.isNotEmpty()) {
                        add(
                            HybridSimilarCandidate(
                                title = recName,
                                artist = artName,
                                sourceProtocol = "listenbrainz",
                                externalId = recMbid.ifBlank { "${artName}_$recName" },
                                similarityScore = obj.optDouble("score", 0.72).toFloat().coerceIn(0f, 1f)
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    /**
     * Probes an OpenSubsonic/Navidrome server for the optional `sonicSimilarity` (AudioMuse-AI)
     * extension via `getOpenSubsonicExtensions`, using `getSonicSimilarTracks` when available
     * and gracefully falling back to `getSimilarSongs2`.
     */
    suspend fun fetchOpenSubsonicSimilar(
        baseUrl: String,
        authQueryParams: String,
        songId: String,
        count: Int = 15
    ): List<HybridSimilarCandidate> = withContext(Dispatchers.IO) {
        if (baseUrl.isBlank() || songId.isBlank()) return@withContext emptyList()
        val cleanBase = baseUrl.trimEnd('/')
        runCatching {
            val hasSonicExt = probeOpenSubsonicSonicSimilarity(cleanBase, authQueryParams)
            val endpoint = if (hasSonicExt) {
                "$cleanBase/rest/getSonicSimilarTracks?$authQueryParams&id=$songId&count=$count&f=json"
            } else {
                "$cleanBase/rest/getSimilarSongs2?$authQueryParams&id=$songId&count=$count&f=json"
            }
            val raw = httpGetJson(endpoint) ?: return@withContext emptyList()
            val root = JSONObject(raw).optJSONObject("subsonic-response") ?: return@withContext emptyList()
            val songs = root.optJSONObject("similarSongs2")?.optJSONArray("song")
                ?: root.optJSONObject("sonicSimilarTracks")?.optJSONArray("song")
                ?: return@withContext emptyList()
            buildList {
                for (i in 0 until songs.length()) {
                    val s = songs.optJSONObject(i) ?: continue
                    val id = s.optString("id")
                    val title = s.optString("title")
                    val artist = s.optString("artist")
                    if (id.isNotBlank() && title.isNotBlank()) {
                        add(
                            HybridSimilarCandidate(
                                title = title,
                                artist = artist.ifBlank { "Unknown Artist" },
                                sourceProtocol = "opensubsonic",
                                externalId = id,
                                streamUrl = "$cleanBase/rest/stream?$authQueryParams&id=$id",
                                durationMs = s.optLong("duration", 0L) * 1000L,
                                similarityScore = 0.80f
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun probeOpenSubsonicSonicSimilarity(cleanBase: String, authQueryParams: String): Boolean {
        return runCatching {
            val raw = httpGetJson("$cleanBase/rest/getOpenSubsonicExtensions?$authQueryParams&f=json")
                ?: return false
            val exts = JSONObject(raw)
                .optJSONObject("subsonic-response")
                ?.optJSONArray("openSubsonicExtensions")
                ?: return false
            for (i in 0 until exts.length()) {
                val name = exts.optJSONObject(i)?.optString("name").orEmpty()
                if (name.equals("sonicSimilarity", ignoreCase = true)) return true
            }
            false
        }.getOrDefault(false)
    }

    /**
     * Queries Audius Public REST API for zero-account legal independent tracks (powers Vibe Samples
     * and online discovery arm).
     */
    suspend fun fetchAudiusSamples(
        query: String = "",
        limit: Int = 15
    ): List<HybridSimilarCandidate> = withContext(Dispatchers.IO) {
        runCatching {
            val base = "https://api.audius.co/v1"
            val url = if (query.isBlank()) {
                "$base/tracks/trending?app_name=MusicGallery&limit=$limit"
            } else {
                val enc = URLEncoder.encode(query, "UTF-8")
                "$base/tracks/search?query=$enc&app_name=MusicGallery&limit=$limit"
            }
            val raw = httpGetJson(url) ?: return@withContext emptyList()
            val data = JSONObject(raw).optJSONArray("data") ?: return@withContext emptyList()
            buildList {
                for (i in 0 until data.length()) {
                    val item = data.optJSONObject(i) ?: continue
                    val id = item.optString("id")
                    val title = item.optString("title")
                    val artist = item.optJSONObject("user")?.optString("name").orEmpty()
                    val durationSec = item.optLong("duration", 180L)
                    val art = item.optJSONObject("artwork")?.optString("480x480")
                        ?: item.optJSONObject("artwork")?.optString("150x150")
                    if (id.isNotBlank() && title.isNotBlank()) {
                        val durMs = durationSec * 1000L
                        // Default chorus hook estimate at ~30% into track when DSP offset isn't cached yet
                        val hookMs = (durMs * 0.30).toLong().coerceIn(15_000L, (durMs - 15_000L).coerceAtLeast(15_000L))
                        add(
                            HybridSimilarCandidate(
                                title = title,
                                artist = artist.ifBlank { "Independent Artist" },
                                sourceProtocol = "audius",
                                externalId = id,
                                streamUrl = "$base/tracks/$id/stream?app_name=MusicGallery",
                                artworkUrl = art,
                                durationMs = durMs,
                                hookStartMs = hookMs,
                                similarityScore = 0.75f
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun httpGetJson(urlString: String): String? {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("User-Agent", AppVersion.USER_AGENT)
            setRequestProperty("Accept", "application/json")
        }
        return try {
            if (conn.responseCode !in 200..299) return null
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}
