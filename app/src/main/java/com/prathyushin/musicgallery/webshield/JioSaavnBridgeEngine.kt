package com.prathyushin.musicgallery.webshield

import com.prathyushin.musicgallery.explorer.api.NuclearSwitch
import com.prathyushin.musicgallery.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

enum class JioSaavnPlaylistKind {
    TOP_CHART,
    EDITORIAL_PLAYLIST,
    CUSTOM_PLAYLIST
}

/**
 * A song surfaced from the Brave-Shielded JioSaavn Web Sandbox.
 */
data class JioSaavnTrack(
    val songId: String,
    val title: String,
    val artist: String,
    val album: String = "JioSaavn",
    val artworkUrl: String = "",
    val durationSec: Int = 0,
    val durationText: String = "",
    val language: String = "",
    val permaUrl: String = "",
    val playCount: String = ""
) {
    fun stableTrackId(): Long {
        val h = abs(songId.hashCode().toLong())
        return -(2_000_000_000L + (h % 900_000_000L) + 1L)
    }

    fun watchUrl(): String {
        val validated = permaUrl.trim().takeIf { JioSaavnDomBridge.isAllowedJioSaavnUrl(it) }
        if (validated != null) return validated
        val safeId = URLEncoder.encode(songId.trim(), "UTF-8")
        return "https://www.jiosaavn.com/song/-/$safeId"
    }

    fun toTrack(liveDurationSec: Double = 0.0): Track {
        val resolvedDurMs = when {
            liveDurationSec > 1.0 -> (liveDurationSec * 1000.0).toLong()
            durationSec > 0 -> durationSec * 1000L
            else -> 0L
        }
        return Track(
            id = stableTrackId(),
            title = title,
            artist = artist.ifBlank { "JioSaavn" },
            album = album.ifBlank { "JioSaavn" },
            durationMs = resolvedDurMs,
            contentUri = "jiosaavn://$songId",
            artworkUri = artworkUrl.ifBlank { null },
            stableTrackKey = "jiosaavn:$songId"
        )
    }

    /**
     * Converts to [YtClientTrack] shape for shared system MediaSession / Notification / Widget display.
     */
    fun toMediaBridgeTrack(): YtClientTrack = YtClientTrack(
        videoId = "js_$songId",
        title = title,
        artist = artist.ifBlank { "JioSaavn" },
        artworkUrl = artworkUrl,
        durationText = durationText,
        durationSec = durationSec
    )
}

/**
 * A Top Chart, Editorial Playlist, or Custom Playlist surfaced from JioSaavn.
 */
data class JioSaavnPlaylist(
    val playlistId: String,
    val title: String,
    val subtitle: String = "",
    val artworkUrl: String = "",
    val permaUrl: String = "",
    val songCount: Int = 0,
    val kind: JioSaavnPlaylistKind = JioSaavnPlaylistKind.EDITORIAL_PLAYLIST
)

/**
 * Structured Explore feed for JioSaavn: Top Charts, Top Hits, and Curated/Custom Playlists.
 */
data class JioSaavnExploreFeed(
    val topCharts: List<JioSaavnPlaylist> = emptyList(),
    val topHits: List<JioSaavnTrack> = emptyList(),
    val editorialPlaylists: List<JioSaavnPlaylist> = emptyList()
)

data class JioSaavnPlaybackState(
    val currentTrack: JioSaavnTrack? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val currentSec: Double = 0.0,
    val durationSec: Double = 0.0,
    val errorMessage: String? = null
)

/**
 * Brave-Shielded JioSaavn Catalog & WebView DOM Playback Bridge.
 * Every network entry point is gated by [NuclearSwitch.isArmed].
 */
object JioSaavnDomBridge {
    private const val API_BASE = "https://www.jiosaavn.com/api.php"
    private const val WEB_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
    const val DESKTOP_WEB_USER_AGENT =
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
    private val permaUrlCache = ConcurrentHashMap<String, String>()

    /**
     * Strict HTTPS origin allowlist for JioSaavn WebView navigation.
     * Prevents tampered API responses or crafted track objects from loading arbitrary origins.
     */
    fun isAllowedJioSaavnUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) return false
        val uri = runCatching { java.net.URI(trimmed) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        if (!uri.userInfo.isNullOrBlank()) return false
        val host = uri.host?.lowercase()?.trim().orEmpty()
        if (host.isBlank()) return false
        return host == "jiosaavn.com" ||
            host.endsWith(".jiosaavn.com") ||
            host == "saavn.com" ||
            host.endsWith(".saavn.com")
    }

    internal fun rememberPermaUrl(songId: String, permaUrl: String) {
        val cleanId = songId.trim()
        val cleanUrl = permaUrl.trim()
        if (cleanId.isNotBlank() && isAllowedJioSaavnUrl(cleanUrl)) {
            permaUrlCache[cleanId] = cleanUrl
        }
    }

    fun buildSongUrl(track: JioSaavnTrack): String {
        val cached = permaUrlCache[track.songId.trim()]
        if (!cached.isNullOrBlank() && isAllowedJioSaavnUrl(cached)) return cached
        return track.watchUrl()
    }

    /**
     * Resolves the canonical JioSaavn song page URL via song.getDetails when a track
     * came from the unified queue without a cached perma_url.
     */
    suspend fun fetchSongPermaUrl(songId: String): String? = withContext(Dispatchers.IO) {
        if (NuclearSwitch.isArmed()) return@withContext null
        val cleanId = songId.trim()
        if (cleanId.isBlank()) return@withContext null
        permaUrlCache[cleanId]?.let { return@withContext it }
        val encoded = URLEncoder.encode(cleanId, "UTF-8")
        val url = "$API_BASE?__call=song.getDetails&pids=$encoded&_format=json&_marker=0&api_version=4&ctx=web6dot0"
        val raw = httpGetJson(url) ?: return@withContext null
        val resolved = parseSongPermaUrlFromDetails(raw, cleanId)
        if (!resolved.isNullOrBlank()) {
            rememberPermaUrl(cleanId, resolved)
        }
        resolved
    }

    internal fun parseSongPermaUrlFromDetails(rawJson: String, songId: String): String? {
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return null
        val songsArr = root.optJSONArray("songs")
        if (songsArr != null) {
            for (i in 0 until songsArr.length()) {
                val obj = songsArr.optJSONObject(i) ?: continue
                val pu = obj.optString("perma_url").trim()
                if (isAllowedJioSaavnUrl(pu)) return pu
            }
        }
        val keyed = root.optJSONObject(songId)
        val keyedUrl = keyed?.optString("perma_url")?.trim().orEmpty()
        if (isAllowedJioSaavnUrl(keyedUrl)) return keyedUrl
        return null
    }

    fun fromTrack(track: Track): JioSaavnTrack? {
        val uri = track.contentUri.orEmpty().trim()
        val songId = when {
            uri.startsWith("jiosaavn://", ignoreCase = true) -> uri.removePrefix("jiosaavn://").trim()
            track.stableTrackKey?.startsWith("jiosaavn:", ignoreCase = true) == true ->
                track.stableTrackKey.removePrefix("jiosaavn:").trim()
            else -> ""
        }
        if (songId.isBlank()) return null
        val durSec = (track.durationMs / 1000L).toInt().coerceAtLeast(0)
        return JioSaavnTrack(
            songId = songId,
            title = track.title,
            artist = track.artist,
            album = track.album,
            artworkUrl = track.artworkUri.orEmpty(),
            durationSec = durSec,
            durationText = formatDuration(durSec),
            language = "",
            permaUrl = permaUrlCache[songId].orEmpty()
        )
    }

    internal fun mapQuickFilterToLanguage(quickFilterLabel: String): String {
        return when (quickFilterLabel.trim().lowercase()) {
            "malayalam" -> "malayalam"
            "hindi" -> "hindi"
            "tamil" -> "tamil"
            "telugu" -> "telugu"
            "kannada" -> "kannada"
            "punjabi" -> "punjabi"
            "english", "pop", "rock", "jazz", "hip hop", "indie", "classical", "lo-fi" -> "english"
            else -> "malayalam,hindi,english"
        }
    }

    private fun httpGetJson(urlStr: String, languageCookie: String = "malayalam,hindi,english"): String? {
        if (NuclearSwitch.isArmed()) return null
        return runCatching {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 9_000
                readTimeout = 10_000
                setRequestProperty("User-Agent", WEB_USER_AGENT)
                setRequestProperty("Accept", "application/json, text/plain, */*")
                setRequestProperty("Referer", "https://www.jiosaavn.com/")
                setRequestProperty("Cookie", "L=$languageCookie")
            }
            try {
                if (conn.responseCode in 200..299) {
                    conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                } else {
                    null
                }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    /**
     * Fetches JioSaavn Explore feed: Top Charts, Top Hits, and Curated/Custom Playlists.
     */
    suspend fun fetchExploreFeed(quickFilterLabel: String = "Trending"): JioSaavnExploreFeed =
        withContext(Dispatchers.IO) {
            if (NuclearSwitch.isArmed()) return@withContext JioSaavnExploreFeed()
            val lang = mapQuickFilterToLanguage(quickFilterLabel)
            val url = "$API_BASE?__call=webapi.getLaunchData&api_version=4&_format=json&_marker=0&ctx=web6dot0"
            val raw = httpGetJson(url, languageCookie = lang) ?: return@withContext JioSaavnExploreFeed()
            parseLaunchDataJson(raw)
        }

    /**
     * Searches JioSaavn songs for a query (or quick filter genre/language).
     */
    suspend fun fetchSearchTracks(query: String, quickFilterLabel: String = "Trending", page: Int = 1): List<JioSaavnTrack> =
        withContext(Dispatchers.IO) {
            if (NuclearSwitch.isArmed()) return@withContext emptyList()
            val clean = query.trim().ifBlank {
                when (quickFilterLabel.trim().lowercase()) {
                    "trending", "" -> "top hits"
                    else -> "$quickFilterLabel top hits"
                }
            }
            val encoded = URLEncoder.encode(clean, "UTF-8")
            val url = "$API_BASE?__call=search.getResults&q=$encoded&p=$page&n=25&_format=json&_marker=0&api_version=4&ctx=web6dot0"
            val raw = httpGetJson(url, languageCookie = mapQuickFilterToLanguage(quickFilterLabel))
                ?: return@withContext emptyList()
            parseSearchResultsJson(raw)
        }

    /**
     * Searches JioSaavn custom & editorial playlists matching a query.
     */
    suspend fun fetchSearchPlaylists(query: String, quickFilterLabel: String = "Trending"): List<JioSaavnPlaylist> =
        withContext(Dispatchers.IO) {
            if (NuclearSwitch.isArmed()) return@withContext emptyList()
            val clean = query.trim().ifBlank { return@withContext emptyList() }
            val encoded = URLEncoder.encode(clean, "UTF-8")
            val url = "$API_BASE?__call=search.getPlaylistResults&q=$encoded&p=1&n=12&_format=json&_marker=0&api_version=4&ctx=web6dot0"
            val raw = httpGetJson(url, languageCookie = mapQuickFilterToLanguage(quickFilterLabel))
                ?: return@withContext emptyList()
            parseSearchPlaylistsJson(raw)
        }

    /**
     * Expands a JioSaavn Top Chart or Playlist into its full ordered track list.
     */
    suspend fun fetchPlaylistTracks(playlistId: String): List<JioSaavnTrack> =
        withContext(Dispatchers.IO) {
            if (NuclearSwitch.isArmed()) return@withContext emptyList()
            val cleanId = playlistId.trim()
            if (cleanId.isBlank()) return@withContext emptyList()
            val encoded = URLEncoder.encode(cleanId, "UTF-8")
            val url = "$API_BASE?__call=playlist.getDetails&listid=$encoded&_format=json&_marker=0&api_version=4&ctx=web6dot0"
            val raw = httpGetJson(url) ?: return@withContext emptyList()
            parsePlaylistDetailsJson(raw)
        }

    /**
     * Fetches related "Up Next" song recommendations for seamless radio & Vibe-Locked Master Queue handoff.
     */
    suspend fun fetchNextUpTracks(songId: String): List<JioSaavnTrack> =
        withContext(Dispatchers.IO) {
            if (NuclearSwitch.isArmed()) return@withContext emptyList()
            val cleanId = songId.trim()
            if (cleanId.isBlank()) return@withContext emptyList()
            val encoded = URLEncoder.encode(cleanId, "UTF-8")
            val url = "$API_BASE?__call=reco.getreco&pid=$encoded&api_version=4&_format=json&_marker=0&ctx=web6dot0"
            val raw = httpGetJson(url) ?: return@withContext emptyList()
            parseRecoJson(raw)
        }

    /**
     * Fetches live autocomplete search suggestions from JioSaavn.
     */
    suspend fun fetchSearchSuggestions(query: String): List<String> =
        withContext(Dispatchers.IO) {
            if (NuclearSwitch.isArmed()) return@withContext emptyList()
            val clean = query.trim()
            if (clean.length < 2) return@withContext emptyList()
            val encoded = URLEncoder.encode(clean, "UTF-8")
            val url = "$API_BASE?__call=autocomplete.get&query=$encoded&_format=json&_marker=0&api_version=4&ctx=web6dot0"
            val raw = httpGetJson(url) ?: return@withContext emptyList()
            parseAutocompleteSuggestionsJson(raw)
        }

    internal fun parseLaunchDataJson(rawJson: String): JioSaavnExploreFeed {
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return JioSaavnExploreFeed()

        val topCharts = mutableListOf<JioSaavnPlaylist>()
        val chartsArr = root.optJSONArray("charts")
        if (chartsArr != null) {
            for (i in 0 until chartsArr.length()) {
                val obj = chartsArr.optJSONObject(i) ?: continue
                parsePlaylistObject(obj, JioSaavnPlaylistKind.TOP_CHART)?.let { topCharts += it }
            }
        }

        val editorialPlaylists = mutableListOf<JioSaavnPlaylist>()
        val plArr = root.optJSONArray("top_playlists")
        if (plArr != null) {
            for (i in 0 until plArr.length()) {
                val obj = plArr.optJSONObject(i) ?: continue
                parsePlaylistObject(obj, JioSaavnPlaylistKind.EDITORIAL_PLAYLIST)?.let { editorialPlaylists += it }
            }
        }

        val topHits = mutableListOf<JioSaavnTrack>()
        val trendingArr = root.optJSONArray("new_trending")
        if (trendingArr != null) {
            for (i in 0 until trendingArr.length()) {
                val obj = trendingArr.optJSONObject(i) ?: continue
                val type = obj.optString("type").lowercase()
                if (type == "song" || obj.has("more_info")) {
                    if (type == "playlist") {
                        parsePlaylistObject(obj, JioSaavnPlaylistKind.CUSTOM_PLAYLIST)?.let { editorialPlaylists += it }
                    } else if (type == "song" || type.isBlank()) {
                        parseSongObject(obj)?.let { topHits += it }
                    }
                }
            }
        }

        return JioSaavnExploreFeed(
            topCharts = topCharts.distinctBy { it.playlistId },
            topHits = topHits.distinctBy { it.songId },
            editorialPlaylists = editorialPlaylists.distinctBy { it.playlistId }
        )
    }

    internal fun parseSearchResultsJson(rawJson: String): List<JioSaavnTrack> {
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return emptyList()
        val arr = root.optJSONArray("results") ?: return emptyList()
        val out = ArrayList<JioSaavnTrack>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            parseSongObject(obj)?.let { out += it }
        }
        return out.distinctBy { it.songId }
    }

    internal fun parseSearchPlaylistsJson(rawJson: String): List<JioSaavnPlaylist> {
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return emptyList()
        val arr = root.optJSONArray("results") ?: return emptyList()
        val out = ArrayList<JioSaavnPlaylist>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            parsePlaylistObject(obj, JioSaavnPlaylistKind.CUSTOM_PLAYLIST)?.let { out += it }
        }
        return out.distinctBy { it.playlistId }
    }

    internal fun parsePlaylistDetailsJson(rawJson: String): List<JioSaavnTrack> {
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return emptyList()
        val arr = root.optJSONArray("list") ?: root.optJSONArray("songs") ?: return emptyList()
        val out = ArrayList<JioSaavnTrack>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            parseSongObject(obj)?.let { out += it }
        }
        return out.distinctBy { it.songId }
    }

    internal fun parseRecoJson(rawJson: String): List<JioSaavnTrack> {
        val trimmed = rawJson.trim()
        val arr = if (trimmed.startsWith("[")) {
            runCatching { JSONArray(trimmed) }.getOrNull()
        } else {
            runCatching { JSONObject(trimmed).optJSONArray("songs") }.getOrNull()
        } ?: return emptyList()
        val out = ArrayList<JioSaavnTrack>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            parseSongObject(obj)?.let { out += it }
        }
        return out.distinctBy { it.songId }
    }

    internal fun parseAutocompleteSuggestionsJson(rawJson: String): List<String> {
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return emptyList()
        val out = LinkedHashSet<String>()
        listOf("songs", "artists", "albums", "playlists").forEach { section ->
            val data = root.optJSONObject(section)?.optJSONArray("data") ?: return@forEach
            for (i in 0 until data.length().coerceAtMost(4)) {
                val title = decodeHtmlEntities(data.optJSONObject(i)?.optString("title").orEmpty()).trim()
                if (title.isNotBlank()) out += title
            }
        }
        return out.take(8)
    }

    private fun parsePlaylistObject(obj: JSONObject, kind: JioSaavnPlaylistKind): JioSaavnPlaylist? {
        val id = obj.optString("id").ifBlank { obj.optString("listid") }.trim()
        val title = decodeHtmlEntities(obj.optString("title").ifBlank { obj.optString("listname") }).trim()
        if (id.isBlank() || title.isBlank()) return null
        val moreInfo = obj.optJSONObject("more_info")
        val subtitle = decodeHtmlEntities(
            obj.optString("subtitle").ifBlank { moreInfo?.optString("firstname").orEmpty() }
        ).trim()
        val count = obj.optString("count").toIntOrNull()
            ?: moreInfo?.optString("song_count")?.toIntOrNull()
            ?: obj.optInt("list_count", 0)
        return JioSaavnPlaylist(
            playlistId = id,
            title = title,
            subtitle = subtitle,
            artworkUrl = upgradeArtworkUrl(obj.optString("image")),
            permaUrl = obj.optString("perma_url").trim(),
            songCount = count,
            kind = kind
        )
    }

    private fun parseSongObject(obj: JSONObject): JioSaavnTrack? {
        val id = obj.optString("id").trim()
        val title = decodeHtmlEntities(obj.optString("title").ifBlank { obj.optString("song") }).trim()
        if (id.isBlank() || title.isBlank()) return null

        val moreInfo = obj.optJSONObject("more_info")
        val primaryArtists = buildArtistString(obj, moreInfo)
        val album = decodeHtmlEntities(
            moreInfo?.optString("album").orEmpty()
                .ifBlank { obj.optString("album") }
        ).trim().ifBlank { "JioSaavn" }
        val durationSec = moreInfo?.optString("duration")?.toIntOrNull()
            ?: obj.optString("duration").toIntOrNull()
            ?: 0
        val language = obj.optString("language").trim()
        val permaUrl = obj.optString("perma_url").trim()
        val playCount = obj.optString("play_count").trim()

        if (permaUrl.startsWith("https://", ignoreCase = true)) {
            rememberPermaUrl(id, permaUrl)
        }
        return JioSaavnTrack(
            songId = id,
            title = title,
            artist = primaryArtists.ifBlank { "JioSaavn" },
            album = album,
            artworkUrl = upgradeArtworkUrl(obj.optString("image")),
            durationSec = durationSec,
            durationText = formatDuration(durationSec),
            language = language,
            permaUrl = permaUrl,
            playCount = playCount
        )
    }

    private fun buildArtistString(obj: JSONObject, moreInfo: JSONObject?): String {
        val artistMap = moreInfo?.optJSONObject("artistMap")
        val primaryArr = artistMap?.optJSONArray("primary_artists")
        if (primaryArr != null && primaryArr.length() > 0) {
            val names = mutableListOf<String>()
            for (i in 0 until primaryArr.length().coerceAtMost(3)) {
                val n = decodeHtmlEntities(primaryArr.optJSONObject(i)?.optString("name").orEmpty()).trim()
                if (n.isNotBlank()) names += n
            }
            if (names.isNotEmpty()) return names.joinToString(", ")
        }
        val subtitle = decodeHtmlEntities(obj.optString("subtitle")).trim()
        if (subtitle.isNotBlank()) {
            return subtitle.substringBefore(" - ").trim()
        }
        return decodeHtmlEntities(
            moreInfo?.optString("music").orEmpty().ifBlank { obj.optString("primary_artists") }
        ).trim()
    }

    internal fun upgradeArtworkUrl(rawUrl: String): String {
        val clean = rawUrl.trim()
        if (clean.isBlank()) return ""
        return clean
            .replace("50x50.jpg", "500x500.jpg")
            .replace("150x150.jpg", "500x500.jpg")
            .replace("http://", "https://")
    }

    internal fun decodeHtmlEntities(input: String): String {
        if (input.isBlank()) return ""
        return input
            .replace("&quot;", "\"")
            .replace("&#039;", "'")
            .replace("&apos;", "'")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
    }

    internal fun formatDuration(sec: Int): String {
        if (sec <= 0) return ""
        val m = sec / 60
        val s = sec % 60
        return "%d:%02d".format(m, s)
    }

    // --- Brave-Shielded JioSaavn WebView Playback DOM Bridge ---

    /**
     * Document-start hook that tracks detached `new Audio()` / `HTMLMediaElement` instances
     * created by JioSaavn's web player (even when never appended to `document.body`).
     */
    fun buildAudioHookScript(): String = """
        (function() {
          try {
            if (window.__mgJioAudioHooked) return;
            window.__mgJioAudioHooked = true;
            window.__mgAudioList = window.__mgAudioList || [];
            function trackAudio(el) {
              if (!el) return;
              if (window.__mgAudioList.indexOf(el) === -1) {
                window.__mgAudioList.push(el);
                if (window.__mgAudioList.length > 12) window.__mgAudioList.shift();
              }
              window.__mgActiveAudio = el;
            }
            var origPlay = HTMLMediaElement && HTMLMediaElement.prototype && HTMLMediaElement.prototype.play;
            if (typeof origPlay === 'function') {
              HTMLMediaElement.prototype.play = function() {
                trackAudio(this);
                return origPlay.apply(this, arguments);
              };
            }
            var OrigAudio = window.Audio;
            if (typeof OrigAudio === 'function') {
              window.Audio = function(src) {
                var inst = src !== undefined ? new OrigAudio(src) : new OrigAudio();
                trackAudio(inst);
                return inst;
              };
              window.Audio.prototype = OrigAudio.prototype;
            }
          } catch(e){}
        })();
    """.trimIndent()

    fun buildPlaybackStateJs(autoPlayIfIdle: Boolean): String = """
        (function() {
          try {
            if (!window.__mgJioAudioHooked) {
              ${buildAudioHookScript()}
            }
            function findMedia() {
              var list = [];
              if (window.__mgActiveAudio) list.push(window.__mgActiveAudio);
              if (Array.isArray(window.__mgAudioList)) {
                for (var k = window.__mgAudioList.length - 1; k >= 0; k--) {
                  if (list.indexOf(window.__mgAudioList[k]) === -1) list.push(window.__mgAudioList[k]);
                }
              }
              var domList = document.querySelectorAll('audio, video');
              for (var d = 0; d < domList.length; d++) {
                if (list.indexOf(domList[d]) === -1) list.push(domList[d]);
              }
              for (var a = 0; a < list.length; a++) {
                var m = list[a];
                if (m && !m.paused && !m.ended) return m;
              }
              for (var b = 0; b < list.length; b++) {
                var m2 = list[b];
                if (m2 && (m2.currentSrc || m2.src || m2.readyState >= 1)) return m2;
              }
              return list.length > 0 ? list[0] : null;
            }
            var media = findMedia();
            if ($autoPlayIfIdle) {
              if (!media || (media.paused && (media.currentTime || 0) < 0.5)) {
                if (media && media.paused && (media.readyState >= 1 || media.currentSrc || media.src)) {
                  try {
                    media.muted = false;
                    var p = media.play();
                    if (p && typeof p.catch === 'function') { p.catch(function(){}); }
                  } catch(e){}
                }
                var playSelectors = [
                  '[data-testid="play-button"]',
                  'button.c-btn--primary',
                  'a.c-btn--primary',
                  '#player_play_pause',
                  'button[aria-label*="Play" i]',
                  'a[title*="Play" i]',
                  'button[title*="Play" i]',
                  '.o-icon-play',
                  '.c-btn--primary',
                  'figure button',
                  'main button'
                ];
                var now = Date.now();
                if (!window.__mgJioClickAt || (now - window.__mgJioClickAt) > 1500) {
                  for (var i = 0; i < playSelectors.length; i++) {
                    var btns = document.querySelectorAll(playSelectors[i]);
                    var clicked = false;
                    for (var j = 0; j < btns.length; j++) {
                      var btn = btns[j];
                      if (!btn || typeof btn.click !== 'function' || btn.disabled) continue;
                      var txt = (btn.innerText || btn.textContent || btn.getAttribute('aria-label') || btn.getAttribute('title') || '').trim().toLowerCase();
                      if (txt.indexOf('download') >= 0 || txt.indexOf('app') >= 0 || txt.indexOf('pro') >= 0 || txt.indexOf('login') >= 0 || txt.indexOf('sign') >= 0 || txt.indexOf('pause') >= 0) continue;
                      if (playSelectors[i] === 'main button' && txt !== 'play' && txt !== 'play now') continue;
                      window.__mgJioClickAt = now;
                      btn.click();
                      clicked = true;
                      break;
                    }
                    if (clicked) break;
                  }
                }
              }
            }
            media = findMedia();
            if (!media) {
              return JSON.stringify({ playing: false, buffering: $autoPlayIfIdle, currentTime: 0, duration: 0 });
            }
            var dur = isFinite(media.duration) && media.duration > 0 ? media.duration : 0;
            var cur = isFinite(media.currentTime) ? media.currentTime : 0;
            var isBuffering = media.readyState < 3 && !media.paused;
            return JSON.stringify({
              playing: !media.paused && !media.ended,
              buffering: isBuffering,
              currentTime: cur,
              duration: dur
            });
          } catch (e) {
            return JSON.stringify({ playing: false, buffering: false, currentTime: 0, duration: 0 });
          }
        })();
    """.trimIndent()

    fun parsePlaybackStateJson(raw: String?, track: JioSaavnTrack): JioSaavnPlaybackState {
        if (raw.isNullOrBlank() || raw == "null") {
            return JioSaavnPlaybackState(currentTrack = track, durationSec = track.durationSec.toDouble())
        }
        return runCatching {
            val unwrapped = if (raw.startsWith("\"") && raw.endsWith("\"")) {
                JSONObject("{\"v\":$raw}").getString("v")
            } else {
                raw
            }
            val obj = JSONObject(unwrapped)
            val dur = obj.optDouble("duration", 0.0).takeIf { it > 1.0 } ?: track.durationSec.toDouble()
            JioSaavnPlaybackState(
                currentTrack = track,
                isPlaying = obj.optBoolean("playing", false),
                isBuffering = obj.optBoolean("buffering", false),
                currentSec = obj.optDouble("currentTime", 0.0).coerceAtLeast(0.0),
                durationSec = dur
            )
        }.getOrElse {
            JioSaavnPlaybackState(currentTrack = track, durationSec = track.durationSec.toDouble())
        }
    }

    fun buildPlayJs(): String = """
        (function(){
          try {
            var m = window.__mgActiveAudio || document.querySelector('audio') || document.querySelector('video');
            if (m) {
              m.muted = false;
              var p = m.play();
              if (p && typeof p.catch === 'function') { p.catch(function(){}); }
              return 'ok';
            }
            var btn = document.querySelector('[data-testid="play-button"], button.c-btn--primary, a.c-btn--primary, #player_play_pause, button[aria-label*="Play" i]');
            if (btn) btn.click();
          } catch(e){}
        })();
    """.trimIndent()

    fun buildPauseJs(): String = """
        (function(){
          try {
            if (window.__mgActiveAudio && !window.__mgActiveAudio.paused) {
              window.__mgActiveAudio.pause();
            }
            if (Array.isArray(window.__mgAudioList)) {
              window.__mgAudioList.forEach(function(m){ if (m && !m.paused) m.pause(); });
            }
            document.querySelectorAll('audio, video').forEach(function(m){
              if (!m.paused) m.pause();
            });
          } catch(e){}
        })();
    """.trimIndent()

    fun buildSeekToJs(targetSec: Double): String = """
        (function(){
          try {
            var m = window.__mgActiveAudio || document.querySelector('audio') || document.querySelector('video');
            if (m) m.currentTime = $targetSec;
          } catch(e){}
        })();
    """.trimIndent()
}
