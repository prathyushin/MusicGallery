package com.prathyushin.musicgallery.data

import android.content.Context
import android.net.Uri
import com.prathyushin.musicgallery.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.OutputStreamWriter
import com.prathyushin.musicgallery.data.sources.ResolvedStream
import com.prathyushin.musicgallery.model.TrackSource
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.UUID
import kotlin.math.abs

enum class RadioGenre(val label: String, val tag: String) {
    LOFI("Lo-Fi", "lofi"),
    CHILL("Chill", "chillout"),
    JAZZ("Jazz", "jazz"),
    AMBIENT("Ambient", "ambient"),
    INDIAN("Indian", "indian"),
    MALAYALAM("Malayalam", "malayalam"),
    ALL_INDIA_RADIO("All India Radio", "all india radio"),
    CLASSICAL("Classical", "classical"),
    INDIE("Indie", "indie"),
    ELECTRONIC("Electronic", "electronic")
}

data class RadioStation(
    val stationUuid: String,
    val name: String,
    val streamUrl: String,
    val country: String = "",
    val tags: String = "",
    val bitrate: Int = 0,
    val favicon: String = "",
    val isHls: Boolean = false
)

enum class ServerProtocol(val label: String, val subtitle: String) {
    SUBSONIC("Navidrome / Subsonic", "Navidrome, Subsonic, Gonic, Airsonic"),
    JELLYFIN("Jellyfin", "Personal Jellyfin Media Server")
}

data class SelfHostedServerConfig(
    val protocol: ServerProtocol = ServerProtocol.SUBSONIC,
    val serverUrl: String = "",
    val username: String = "",
    val password: String = "",
    val jellyfinUserId: String = "",
    val jellyfinAccessToken: String = ""
) {
    val isConfigured: Boolean
        get() = serverUrl.isNotBlank() && username.isNotBlank() &&
            (password.isNotBlank() || jellyfinAccessToken.isNotBlank())
}

data class DiscoveredJellyfinServer(
    val id: String,
    val name: String,
    val address: String
)

data class QuickConnectSession(
    val secret: String,
    val code: String,
    val authenticated: Boolean = false
)

/**
 * Persists optional self-hosted server credentials and starred Internet Radio stations locally.
 */
class NetworkAudioStore(context: Context) {
    private val prefs = context.getSharedPreferences("music_gallery_network_audio", Context.MODE_PRIVATE)

    fun loadServerConfig(): SelfHostedServerConfig {
        val proto = runCatching {
            ServerProtocol.valueOf(prefs.getString(KEY_PROTOCOL, ServerProtocol.SUBSONIC.name) ?: ServerProtocol.SUBSONIC.name)
        }.getOrDefault(ServerProtocol.SUBSONIC)
        return SelfHostedServerConfig(
            protocol = proto,
            serverUrl = prefs.getString(KEY_URL, "").orEmpty(),
            username = prefs.getString(KEY_USER, "").orEmpty(),
            password = SecureCredentialCipher.decrypt(prefs.getString(KEY_PASS, "").orEmpty()),
            jellyfinUserId = prefs.getString(KEY_JF_UID, "").orEmpty(),
            jellyfinAccessToken = SecureCredentialCipher.decrypt(prefs.getString(KEY_JF_TOKEN, "").orEmpty())
        )
    }

    fun saveServerConfig(config: SelfHostedServerConfig) {
        prefs.edit()
            .putString(KEY_PROTOCOL, config.protocol.name)
            .putString(KEY_URL, config.serverUrl.trim())
            .putString(KEY_USER, config.username.trim())
            .putString(KEY_PASS, SecureCredentialCipher.encrypt(config.password))
            .putString(KEY_JF_UID, config.jellyfinUserId)
            .putString(KEY_JF_TOKEN, SecureCredentialCipher.encrypt(config.jellyfinAccessToken))
            .apply()
    }

    fun clearServerConfig() {
        prefs.edit()
            .remove(KEY_URL)
            .remove(KEY_USER)
            .remove(KEY_PASS)
            .remove(KEY_JF_UID)
            .remove(KEY_JF_TOKEN)
            .apply()
    }

    fun loadFavoriteStations(): List<RadioStation> {
        val raw = prefs.getString(KEY_FAV_RADIO, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val url = o.optString("streamUrl").trim()
                    val name = o.optString("name").trim()
                    if (url.isNotEmpty() && name.isNotEmpty()) {
                        add(
                            RadioStation(
                                stationUuid = o.optString("uuid", url.hashCode().toString()),
                                name = name,
                                streamUrl = url,
                                country = o.optString("country"),
                                tags = o.optString("tags"),
                                bitrate = o.optInt("bitrate", 0),
                                favicon = o.optString("favicon")
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveFavoriteStations(stations: List<RadioStation>) {
        val arr = JSONArray()
        stations.forEach { st ->
            arr.put(
                JSONObject().apply {
                    put("uuid", st.stationUuid)
                    put("name", st.name)
                    put("streamUrl", st.streamUrl)
                    put("country", st.country)
                    put("tags", st.tags)
                    put("bitrate", st.bitrate)
                    put("favicon", st.favicon)
                }
            )
        }
        prefs.edit().putString(KEY_FAV_RADIO, arr.toString()).apply()
    }

    companion object {
        private const val KEY_PROTOCOL = "server_protocol"
        private const val KEY_URL = "server_url"
        private const val KEY_USER = "server_user"
        private const val KEY_PASS = "server_pass"
        private const val KEY_JF_UID = "jf_user_id"
        private const val KEY_JF_TOKEN = "jf_access_token"
        private const val KEY_FAV_RADIO = "favorite_radio_stations"
    }
}

/**
 * Zero-API-key client for the community-maintained Radio Browser open directory.
 */
object RadioBrowserClient {
    private val MIRRORS = listOf(
        "https://de1.api.radio-browser.info",
        "https://at1.api.radio-browser.info",
        "https://nl1.api.radio-browser.info"
    )
    private val USER_AGENT get() = com.prathyushin.musicgallery.AppVersion.USER_AGENT
    private const val TIMEOUT_MS = 8_000
    private val cachedStationUrls = java.util.concurrent.ConcurrentHashMap<String, String>()

    fun peekCachedStreamUrl(stationUuid: String): String? = cachedStationUrls[stationUuid]

    suspend fun resolveStationClickUrl(stationUuid: String): String? = withContext(Dispatchers.IO) {
        val cleanId = stationUuid.trim()
        if (cleanId.isEmpty()) return@withContext null
        for (mirror in MIRRORS.shuffled()) {
            val resolved = runCatching {
                val conn = (URL("$mirror/json/url/${URLEncoder.encode(cleanId, "UTF-8")}").openConnection() as HttpURLConnection).apply {
                    connectTimeout = TIMEOUT_MS
                    readTimeout = TIMEOUT_MS
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", USER_AGENT)
                }
                try {
                    if (conn.responseCode in 200..299) {
                        val body = conn.inputStream.use { InputSanitizer.readBoundedUtf8(it, maxBytes = 1 * 1024 * 1024) }
                        JSONObject(body).optString("url").trim()
                            .takeIf { InputSanitizer.isSafePublicHttpsUrl(it, allowHttpStream = true) }
                    } else null
                } finally {
                    conn.disconnect()
                }
            }.getOrNull()
            if (!resolved.isNullOrBlank()) {
                cachedStationUrls[cleanId] = resolved
                return@withContext resolved
            }
        }
        cachedStationUrls[cleanId]
    }

    suspend fun searchStations(
        genre: RadioGenre? = null,
        query: String = "",
        limit: Int = 25
    ): Result<List<RadioStation>> = withContext(Dispatchers.IO) {
        if (!NetworkRateLimiter.allowRequest("radio_browser", minIntervalMs = 450L)) {
            return@withContext Result.failure(IllegalStateException("Please wait a moment before searching again"))
        }
        var lastError: Throwable? = null
        val q = InputSanitizer.sanitizeSearchQuery(query)
        val path = if (q.isNotEmpty()) {
            val encoded = URLEncoder.encode(q, "UTF-8")
            "/json/stations/search?name=$encoded&hidebroken=true&order=votes&reverse=true&limit=$limit"
        } else {
            val tag = URLEncoder.encode(genre?.tag ?: "lofi", "UTF-8")
            "/json/stations/bytag/$tag?hidebroken=true&order=votes&reverse=true&limit=$limit"
        }

        for (mirror in MIRRORS.shuffled()) {
            try {
                val conn = (URL("$mirror$path").openConnection() as HttpURLConnection).apply {
                    connectTimeout = TIMEOUT_MS
                    readTimeout = TIMEOUT_MS
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", USER_AGENT)
                    setRequestProperty("Accept", "application/json")
                }
                val code = conn.responseCode
                if (code !in 200..299) {
                    conn.disconnect()
                    lastError = IllegalStateException("HTTP $code")
                    continue
                }
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()
                return@withContext Result.success(parseStationsJson(body))
            } catch (t: Throwable) {
                lastError = t
            }
        }
        Result.failure(lastError ?: IllegalStateException("Radio directory unavailable"))
    }

    internal fun parseStationsJson(json: String): List<RadioStation> {
        val arr = JSONArray(json)
        val seen = HashSet<String>()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val streamUrl = o.optString("url_resolved").ifBlank { o.optString("url") }.trim()
                val name = o.optString("name").trim()
                if (streamUrl.isEmpty() || name.isEmpty()) continue
                if (!streamUrl.startsWith("http://") && !streamUrl.startsWith("https://")) continue
                if (!seen.add(streamUrl)) continue
                add(
                    RadioStation(
                        stationUuid = o.optString("stationuuid").ifBlank { streamUrl.hashCode().toString() },
                        name = name,
                        streamUrl = streamUrl,
                        country = o.optString("country").trim(),
                        tags = o.optString("tags").trim(),
                        bitrate = o.optInt("bitrate", 0),
                        favicon = o.optString("favicon").trim(),
                        isHls = o.optInt("hls", 0) == 1 || streamUrl.contains(".m3u8", ignoreCase = true)
                    ).also { st -> cachedStationUrls[st.stationUuid] = st.streamUrl }
                )
            }
        }
    }

    fun toTrack(station: RadioStation): Track {
        val stableId = -2_000_000_000L - (abs(station.stationUuid.hashCode().toLong()) % 900_000_000L)
        val bitrateLabel = if (station.bitrate > 0) "${station.bitrate} kbps" else "Live"
        return Track(
            id = stableId,
            title = station.name,
            artist = station.country.ifBlank { "Internet Radio" },
            album = "Live Radio · $bitrateLabel",
            albumId = abs(station.stationUuid.hashCode().toLong()),
            durationMs = 0L,
            contentUri = station.streamUrl,
            artworkUri = station.favicon.ifBlank { null },
            dateAdded = System.currentTimeMillis() / 1000L,
            folderPath = "Internet Radio",
            folderName = "Internet Radio",
            filePath = station.streamUrl
        )
    }
}

/**
 * Standard open-protocol client for self-hosted Navidrome / Subsonic / OpenSubsonic & Jellyfin servers.
 */
object SelfHostedMusicClient {
    private const val SUBSONIC_API_VERSION = "1.16.1"
    private const val SUBSONIC_CLIENT_NAME = "MusicGallery"
    private const val TIMEOUT_MS = 10_000

    fun normalizeServerUrl(raw: String): String =
        InputSanitizer.validateServerUrl(raw).getOrDefault("")

    fun md5Hex(input: String): String {
        val digest = MessageDigest.getInstance("MD5").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun subsonicAuthParams(username: String, password: String, salt: String = generateSalt()): String {
        val token = md5Hex(password + salt)
        val u = URLEncoder.encode(username, "UTF-8")
        val s = URLEncoder.encode(salt, "UTF-8")
        return "u=$u&t=$token&s=$s&v=$SUBSONIC_API_VERSION&c=$SUBSONIC_CLIENT_NAME&f=json"
    }

    private fun generateSalt(): String = UUID.randomUUID().toString().replace("-", "").take(10)

    suspend fun testAndConnect(config: SelfHostedServerConfig): Result<SelfHostedServerConfig> =
        withContext(Dispatchers.IO) {
            runCatching {
                val baseUrl = normalizeServerUrl(config.serverUrl)
                require(baseUrl.isNotEmpty()) { "Enter your server URL" }
                require(config.username.isNotBlank()) { "Enter your username" }

                when (config.protocol) {
                    ServerProtocol.SUBSONIC -> {
                        val auth = subsonicAuthParams(config.username, config.password)
                        val body = httpGet("$baseUrl/rest/ping.view?$auth")
                        val root = JSONObject(body).optJSONObject("subsonic-response")
                            ?: error("Not a valid Subsonic / Navidrome server response")
                        if (root.optString("status") != "ok") {
                            val errMsg = root.optJSONObject("error")?.optString("message")
                                ?: "Authentication failed"
                            error(errMsg)
                        }
                        config.copy(serverUrl = baseUrl)
                    }

                    ServerProtocol.JELLYFIN -> {
                        val authHeader =
                            "MediaBrowser Client=\"MusicGallery\", Device=\"Android\", DeviceId=\"mg-android\", Version=\"6.2.0\""
                        val payload = JSONObject().apply {
                            put("Username", config.username)
                            put("Pw", config.password)
                        }.toString()
                        val body = httpPostJson(
                            url = "$baseUrl/Users/AuthenticateByName",
                            jsonBody = payload,
                            extraHeaders = mapOf("X-Emby-Authorization" to authHeader)
                        )
                        val root = JSONObject(body)
                        val accessToken = root.optString("AccessToken")
                        val userId = root.optJSONObject("User")?.optString("Id").orEmpty()
                        require(accessToken.isNotBlank() && userId.isNotBlank()) {
                            "Jellyfin sign-in succeeded without a session token"
                        }
                        config.copy(
                            serverUrl = baseUrl,
                            jellyfinUserId = userId,
                            jellyfinAccessToken = accessToken
                        )
                    }
                }
            }
        }

    fun buildSubsonicStreamUrl(config: SelfHostedServerConfig, itemId: String): String? {
        val baseUrl = normalizeServerUrl(config.serverUrl)
        if (baseUrl.isEmpty() || itemId.isBlank()) return null
        val auth = subsonicAuthParams(config.username, config.password, generateSalt())
        return "$baseUrl/rest/stream.view?id=${URLEncoder.encode(itemId, "UTF-8")}&$auth"
    }

    fun buildJellyfinStreamUrl(config: SelfHostedServerConfig, itemId: String): String? {
        val baseUrl = normalizeServerUrl(config.serverUrl)
        if (baseUrl.isEmpty() || itemId.isBlank() || config.jellyfinAccessToken.isBlank()) return null
        val encodedToken = URLEncoder.encode(config.jellyfinAccessToken, "UTF-8")
        val encodedUser = URLEncoder.encode(config.jellyfinUserId, "UTF-8")
        return "$baseUrl/Audio/${URLEncoder.encode(itemId, "UTF-8")}/universal?UserId=$encodedUser&api_key=$encodedToken&Container=opus,mp3,aac,m4a,flac,wav&AudioCodec=aac"
    }

    suspend fun fetchTracks(
        config: SelfHostedServerConfig,
        query: String = "",
        limit: Int = 40
    ): Result<List<Track>> = withContext(Dispatchers.IO) {
        runCatching {
            val baseUrl = normalizeServerUrl(config.serverUrl)
            require(baseUrl.isNotEmpty()) { "Server not configured" }
            when (config.protocol) {
                ServerProtocol.SUBSONIC -> {
                    val salt = generateSalt()
                    val auth = subsonicAuthParams(config.username, config.password, salt)
                    val trimmed = query.trim()
                    val endpoint = if (trimmed.isNotEmpty()) {
                        val q = URLEncoder.encode(trimmed, "UTF-8")
                        "$baseUrl/rest/search3.view?$auth&query=$q&songCount=$limit&albumCount=0&artistCount=0"
                    } else {
                        "$baseUrl/rest/getRandomSongs.view?$auth&size=$limit"
                    }
                    val body = httpGet(endpoint)
                    parseSubsonicSongsJson(body, baseUrl, auth)
                }

                ServerProtocol.JELLYFIN -> {
                    val active = if (config.jellyfinAccessToken.isBlank() || config.jellyfinUserId.isBlank()) {
                        testAndConnect(config).getOrThrow()
                    } else {
                        config.copy(serverUrl = baseUrl)
                    }
                    val qParam = query.trim().takeIf { it.isNotEmpty() }?.let {
                        "&SearchTerm=${URLEncoder.encode(it, "UTF-8")}"
                    }.orEmpty()
                    val endpoint =
                        "${active.serverUrl}/Users/${active.jellyfinUserId}/Items?IncludeItemTypes=Audio&Recursive=true&Limit=$limit&SortBy=DateCreated&SortOrder=Descending$qParam"
                    val body = httpGet(
                        url = endpoint,
                        extraHeaders = mapOf("X-Emby-Token" to active.jellyfinAccessToken)
                    )
                    parseJellyfinItemsJson(body, active.serverUrl, active.jellyfinUserId, active.jellyfinAccessToken)
                }
            }
        }
    }

    internal fun parseSubsonicSongsJson(json: String, baseUrl: String, authParams: String): List<Track> {
        val resp = JSONObject(json).optJSONObject("subsonic-response") ?: return emptyList()
        if (resp.optString("status") != "ok") return emptyList()
        val songs = resp.optJSONObject("searchResult3")?.optJSONArray("song")
            ?: resp.optJSONObject("randomSongs")?.optJSONArray("song")
            ?: return emptyList()

        return buildList {
            for (i in 0 until songs.length()) {
                val s = songs.optJSONObject(i) ?: continue
                val id = s.optString("id").trim()
                val title = s.optString("title").trim()
                if (id.isEmpty() || title.isEmpty()) continue
                val coverId = s.optString("coverArt").trim()
                val encodedId = URLEncoder.encode(id, "UTF-8")
                val streamUrl = "$baseUrl/rest/stream.view?id=$encodedId&$authParams"
                val artUrl = if (coverId.isNotEmpty()) {
                    "$baseUrl/rest/getCoverArt.view?id=${URLEncoder.encode(coverId, "UTF-8")}&size=512&$authParams"
                } else {
                    null
                }
                val stableId = -3_000_000_000L - (abs(id.hashCode().toLong()) % 900_000_000L)
                add(
                    Track(
                        id = stableId,
                        title = title,
                        artist = s.optString("artist", "Unknown Artist").ifBlank { "Unknown Artist" },
                        album = s.optString("album", "Navidrome").ifBlank { "Navidrome" },
                        albumId = abs(s.optString("albumId", id).hashCode().toLong()),
                        durationMs = s.optLong("duration", 0L) * 1000L,
                        contentUri = streamUrl,
                        artworkUri = artUrl,
                        dateAdded = System.currentTimeMillis() / 1000L,
                        folderPath = "Self-Hosted · Subsonic",
                        folderName = "Self-Hosted",
                        filePath = streamUrl,
                        source = TrackSource.SelfHosted(baseUrl, "OPENSUBSONIC", id),
                        stableTrackKey = "selfhosted:opensubsonic:$id",
                        serverLoudnessDb = s.optJSONObject("replayGain")?.let { rg ->
                            if (rg.has("trackGain")) rg.optDouble("trackGain").toFloat() else null
                        }
                    )
                )
            }
        }
    }

    internal fun parseJellyfinItemsJson(
        json: String,
        baseUrl: String,
        userId: String,
        accessToken: String
    ): List<Track> {
        val items = JSONObject(json).optJSONArray("Items") ?: return emptyList()
        val encodedToken = URLEncoder.encode(accessToken, "UTF-8")
        val encodedUser = URLEncoder.encode(userId, "UTF-8")
        return buildList {
            for (i in 0 until items.length()) {
                val o = items.optJSONObject(i) ?: continue
                val id = o.optString("Id").trim()
                val title = o.optString("Name").trim()
                if (id.isEmpty() || title.isEmpty()) continue
                val artistsArr = o.optJSONArray("Artists")
                val artist = artistsArr?.optString(0)?.takeIf { it.isNotBlank() }
                    ?: o.optString("AlbumArtist", "Unknown Artist").ifBlank { "Unknown Artist" }
                val album = o.optString("Album", "Jellyfin").ifBlank { "Jellyfin" }
                val ticks = o.optLong("RunTimeTicks", 0L)
                val durationMs = if (ticks > 0L) ticks / 10_000L else 0L
                val streamUrl =
                    "$baseUrl/Audio/$id/universal?UserId=$encodedUser&api_key=$encodedToken&Container=opus,mp3,aac,m4a,flac,wav&AudioCodec=aac"
                val artUrl = "$baseUrl/Items/$id/Images/Primary?maxWidth=512&api_key=$encodedToken"
                val stableId = -4_000_000_000L - (abs(id.hashCode().toLong()) % 900_000_000L)
                add(
                    Track(
                        id = stableId,
                        title = title,
                        artist = artist,
                        album = album,
                        albumId = abs(o.optString("AlbumId", id).hashCode().toLong()),
                        durationMs = durationMs,
                        contentUri = streamUrl,
                        artworkUri = artUrl,
                        dateAdded = System.currentTimeMillis() / 1000L,
                        folderPath = "Self-Hosted · Jellyfin",
                        folderName = "Jellyfin",
                        filePath = streamUrl,
                        source = TrackSource.SelfHosted(baseUrl, "JELLYFIN", id),
                        stableTrackKey = "selfhosted:jellyfin:$id",
                        serverLoudnessDb = if (o.has("NormalizationGain")) o.optDouble("NormalizationGain").toFloat() else null
                    )
                )
            }
        }
    }

    /**
     * OpenSubsonic capability probe (`getOpenSubsonicExtensions`).
     * Returns supported extension names (e.g., `transcodeOffset`, `songLyrics`, `apiKeyAuthentication`).
     */
    suspend fun probeOpenSubsonicExtensions(config: SelfHostedServerConfig): Set<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val baseUrl = normalizeServerUrl(config.serverUrl)
                if (baseUrl.isEmpty() || config.protocol != ServerProtocol.SUBSONIC) return@runCatching emptySet()
                val auth = subsonicAuthParams(config.username, config.password, generateSalt())
                val body = httpGet("$baseUrl/rest/getOpenSubsonicExtensions.view?$auth")
                parseOpenSubsonicExtensionsJson(body)
            }.getOrDefault(emptySet())
        }

    internal fun parseOpenSubsonicExtensionsJson(json: String): Set<String> {
        val resp = JSONObject(json).optJSONObject("subsonic-response") ?: return emptySet()
        val arr = resp.optJSONArray("openSubsonicExtensions") ?: return emptySet()
        return buildSet {
            for (i in 0 until arr.length()) {
                val name = arr.optJSONObject(i)?.optString("name")?.trim().orEmpty()
                if (name.isNotEmpty()) add(name)
            }
        }
    }

    /**
     * Negotiates an OpenSubsonic transcode stream (`POST getTranscodeDecision` -> `getTranscodeStream`,
     * 48h TTL). Falls back cleanly to `null` when a server does not advertise transcode negotiation,
     * allowing callers to use direct `/rest/stream.view`.
     */
    suspend fun negotiateTranscodeStream(
        config: SelfHostedServerConfig,
        itemId: String,
        offsetSec: Int = 0
    ): ResolvedStream? = withContext(Dispatchers.IO) {
        runCatching {
            val baseUrl = normalizeServerUrl(config.serverUrl)
            if (baseUrl.isEmpty() || itemId.isBlank() || config.protocol != ServerProtocol.SUBSONIC) {
                return@runCatching null
            }
            val auth = subsonicAuthParams(config.username, config.password, generateSalt())
            val decisionBody = JSONObject().apply {
                put("mediaId", itemId)
                put("mediaType", "song")
                put("clientProfile", JSONObject().apply {
                    put("name", SUBSONIC_CLIENT_NAME)
                    put("directPlayProfiles", JSONArray().apply {
                        put(JSONObject().apply {
                            put("containers", JSONArray(listOf("flac", "ogg", "opus", "mp3", "m4a", "aac", "wav")))
                        })
                    })
                })
            }.toString()
            val respBody = httpPostJson("$baseUrl/rest/getTranscodeDecision?$auth", decisionBody)
            val resp = JSONObject(respBody).optJSONObject("subsonic-response") ?: return@runCatching null
            if (resp.optString("status") != "ok") return@runCatching null
            val decision = resp.optJSONObject("transcodeDecision") ?: return@runCatching null
            val transcodeParams = decision.optString("transcodeParams").trim()
            if (transcodeParams.isEmpty()) return@runCatching null
            val encodedParams = URLEncoder.encode(transcodeParams, "UTF-8")
            val encodedId = URLEncoder.encode(itemId, "UTF-8")
            val offsetParam = if (offsetSec > 0) "&offset=$offsetSec" else ""
            val url = "$baseUrl/rest/getTranscodeStream?mediaId=$encodedId&mediaType=song&transcodeParams=$encodedParams$offsetParam&$auth"
            ResolvedStream(
                uri = url,
                expiresAtEpochMs = System.currentTimeMillis() + ResolvedStream.OPENSUBSONIC_TRANSCODE_TTL_MS,
                customCacheKey = "opensubsonic:$itemId:transcode"
            )
        }.getOrNull()
    }

    /**
     * OpenSubsonic offline-safe live Now Playing signal (`reportPlayback?ignoreScrobble=true`),
     * falling back to standard `scrobble.view?submission=false` so plays are never double-counted.
     */
    suspend fun reportOpenSubsonicNowPlaying(config: SelfHostedServerConfig, itemId: String): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                val baseUrl = normalizeServerUrl(config.serverUrl)
                if (baseUrl.isEmpty() || itemId.isBlank() || config.protocol != ServerProtocol.SUBSONIC) return@runCatching false
                val auth = subsonicAuthParams(config.username, config.password, generateSalt())
                val encodedId = URLEncoder.encode(itemId, "UTF-8")
                val reported = runCatching {
                    httpGet("$baseUrl/rest/reportPlayback.view?id=$encodedId&ignoreScrobble=true&$auth")
                    true
                }.getOrDefault(false)
                if (reported) return@runCatching true
                httpGet("$baseUrl/rest/scrobble.view?id=$encodedId&submission=false&$auth")
                true
            }.getOrDefault(false)
        }

    /**
     * Submits a timestamped completed play to OpenSubsonic/Navidrome (`scrobble.view?submission=true&time=<ms>`).
     */
    suspend fun submitOpenSubsonicScrobble(
        config: SelfHostedServerConfig,
        itemId: String,
        playedAtEpochSec: Long
    ): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val baseUrl = normalizeServerUrl(config.serverUrl)
            if (baseUrl.isEmpty() || itemId.isBlank() || config.protocol != ServerProtocol.SUBSONIC) return@runCatching false
            val auth = subsonicAuthParams(config.username, config.password, generateSalt())
            val encodedId = URLEncoder.encode(itemId, "UTF-8")
            val epochMs = playedAtEpochSec * 1000L
            val body = httpGet("$baseUrl/rest/scrobble.view?id=$encodedId&submission=true&time=$epochMs&$auth")
            JSONObject(body).optJSONObject("subsonic-response")?.optString("status") == "ok"
        }.getOrDefault(false)
    }

    /**
     * Flushes pending SQLite `scrobble_outbox` items to the configured OpenSubsonic/Navidrome server.
     */
    suspend fun syncOpenSubsonicOutbox(context: Context, config: SelfHostedServerConfig): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(config.isConfigured && config.protocol == ServerProtocol.SUBSONIC) {
                    "Configure an OpenSubsonic / Navidrome server first"
                }
                val db = MusicGalleryDatabase(context)
                val pending = db.getPendingScrobbleOutbox(provider = "opensubsonic", limit = 50)
                if (pending.isEmpty()) return@runCatching 0
                val syncedIds = mutableListOf<Long>()
                for (item in pending) {
                    if (submitOpenSubsonicScrobble(config, item.remoteItemId, item.playedAtEpochSec)) {
                        syncedIds += item.id
                    }
                }
                db.markScrobbleOutboxSynced(syncedIds)
                syncedIds.size
            }
        }

    /**
     * Jellyfin LAN auto-discovery via UDP port 7359 broadcast (`"Who is JellyfinServer?"`).
     * Works for both Jellyfin servers and Navidrome instances running in `[Jellyfin]` API mode.
     */
    suspend fun discoverLanServers(timeoutMs: Int = 2_000): List<DiscoveredJellyfinServer> =
        withContext(Dispatchers.IO) {
            val found = linkedMapOf<String, DiscoveredJellyfinServer>()
            runCatching {
                DatagramSocket().use { socket ->
                    socket.broadcast = true
                    socket.soTimeout = timeoutMs.coerceIn(500, 4_000)
                    val probe = "Who is JellyfinServer?".toByteArray(Charsets.UTF_8)
                    val packet = DatagramPacket(
                        probe,
                        probe.size,
                        InetAddress.getByName("255.255.255.255"),
                        7359
                    )
                    socket.send(packet)

                    val deadline = System.currentTimeMillis() + socket.soTimeout
                    val buf = ByteArray(2048)
                    while (System.currentTimeMillis() < deadline) {
                        val reply = DatagramPacket(buf, buf.size)
                        runCatching { socket.receive(reply) }.getOrNull() ?: break
                        val payload = String(reply.data, 0, reply.length, Charsets.UTF_8)
                        parseJellyfinDiscoveryJson(payload)?.let { server ->
                            found[server.address] = server
                        }
                    }
                }
            }
            found.values.toList()
        }

    internal fun parseJellyfinDiscoveryJson(json: String): DiscoveredJellyfinServer? = runCatching {
        val o = JSONObject(json)
        val addr = o.optString("Address").trim()
        val name = o.optString("Name").trim().ifBlank { "Jellyfin Server" }
        val id = o.optString("Id").trim().ifBlank { addr.hashCode().toString() }
        if (addr.isBlank()) null else DiscoveredJellyfinServer(id = id, name = name, address = addr)
    }.getOrNull()

    /**
     * Initiates Jellyfin 6-digit Quick Connect (`POST /QuickConnect/Initiate`).
     */
    suspend fun initiateQuickConnect(serverUrl: String): Result<QuickConnectSession> =
        withContext(Dispatchers.IO) {
            runCatching {
                val baseUrl = normalizeServerUrl(serverUrl)
                require(baseUrl.isNotEmpty()) { "Enter your Jellyfin server URL first" }
                val authHeader =
                    "MediaBrowser Client=\"MusicGallery\", Device=\"Android\", DeviceId=\"mg-android\", Version=\"6.2.0\""
                val body = httpPostJson(
                    url = "$baseUrl/QuickConnect/Initiate",
                    jsonBody = "{}",
                    extraHeaders = mapOf("X-Emby-Authorization" to authHeader)
                )
                val o = JSONObject(body)
                val secret = o.optString("Secret").trim()
                val code = o.optString("Code").trim()
                require(secret.isNotBlank() && code.isNotBlank()) { "Quick Connect is disabled on this server" }
                QuickConnectSession(secret = secret, code = code, authenticated = o.optBoolean("Authenticated", false))
            }
        }

    /**
     * Polls Jellyfin Quick Connect status and exchanges an approved secret for an authenticated session.
     */
    suspend fun pollQuickConnect(
        serverUrl: String,
        secret: String
    ): Result<SelfHostedServerConfig?> = withContext(Dispatchers.IO) {
        runCatching {
            val baseUrl = normalizeServerUrl(serverUrl)
            require(baseUrl.isNotEmpty() && secret.isNotBlank()) { "Missing Quick Connect secret" }
            val authHeader =
                "MediaBrowser Client=\"MusicGallery\", Device=\"Android\", DeviceId=\"mg-android\", Version=\"6.2.0\""
            val statusBody = httpGet(
                url = "$baseUrl/QuickConnect/Connect?secret=${URLEncoder.encode(secret, "UTF-8")}",
                extraHeaders = mapOf("X-Emby-Authorization" to authHeader)
            )
            val statusObj = JSONObject(statusBody)
            if (!statusObj.optBoolean("Authenticated", false)) {
                return@runCatching null
            }
            val authBody = httpPostJson(
                url = "$baseUrl/Users/AuthenticateWithQuickConnect",
                jsonBody = JSONObject().put("Secret", secret).toString(),
                extraHeaders = mapOf("X-Emby-Authorization" to authHeader)
            )
            val root = JSONObject(authBody)
            val token = root.optString("AccessToken").trim()
            val userObj = root.optJSONObject("User")
            val userId = userObj?.optString("Id").orEmpty()
            val userName = userObj?.optString("Name").orEmpty().ifBlank { "Jellyfin User" }
            require(token.isNotBlank() && userId.isNotBlank()) { "Quick Connect auth returned empty token" }
            SelfHostedServerConfig(
                protocol = ServerProtocol.JELLYFIN,
                serverUrl = baseUrl,
                username = userName,
                jellyfinUserId = userId,
                jellyfinAccessToken = token
            )
        }
    }

    private fun httpGet(url: String, extraHeaders: Map<String, String> = emptyMap()): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            requestMethod = "GET"
            setRequestProperty("Accept", "application/json")
            extraHeaders.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        return try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.use { InputSanitizer.readBoundedUtf8(it, maxBytes = 4 * 1024 * 1024) }.orEmpty()
            if (code !in 200..299) error("HTTP $code: ${body.take(120)}")
            body
        } finally {
            conn.disconnect()
        }
    }

    private fun httpPostJson(
        url: String,
        jsonBody: String,
        extraHeaders: Map<String, String> = emptyMap()
    ): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            requestMethod = "POST"
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")
            extraHeaders.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        return try {
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(jsonBody) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) error("HTTP $code: ${body.take(120)}")
            body
        } finally {
            conn.disconnect()
        }
    }
}


/**
 * Local offline audio cache for self-hosted Navidrome / Subsonic / Jellyfin tracks.
 */
object SelfHostedOfflineCache {
    private const val DIR_NAME = "self_hosted_cache"
    private const val INDEX_FILE = "index.json"
    private const val TIMEOUT_MS = 12_000

    private fun cacheDir(context: Context): File =
        File(context.filesDir, DIR_NAME).apply { if (!exists()) mkdirs() }

    private fun audioFileFor(context: Context, trackId: Long): File =
        File(cacheDir(context), "track_${abs(trackId)}.audio")

    private fun indexFile(context: Context): File = File(cacheDir(context), INDEX_FILE)

    fun isCached(context: Context, trackId: Long): Boolean {
        val f = audioFileFor(context, trackId)
        return f.exists() && f.length() > 0L
    }

    fun cachedTrackOrOriginal(context: Context, track: Track): Track {
        val f = audioFileFor(context, track.id)
        if (!f.exists() || f.length() <= 0L) return track
        val localUri = Uri.fromFile(f).toString()
        return track.copy(
            contentUri = localUri,
            filePath = f.absolutePath,
            folderName = "Offline Cache"
        )
    }

    fun cacheSizeBytes(context: Context): Long {
        val dir = cacheDir(context)
        return dir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".audio") }
            ?.sumOf { it.length() }
            ?: 0L
    }

    fun loadCachedTracks(context: Context): List<Track> {
        val idx = indexFile(context)
        if (!idx.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(idx.readText())
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optLong("id", 0L)
                    val f = audioFileFor(context, id)
                    if (!f.exists() || f.length() <= 0L) continue
                    val localUri = Uri.fromFile(f).toString()
                    add(
                        Track(
                            id = id,
                            title = o.optString("title", "Cached Track"),
                            artist = o.optString("artist", "Unknown Artist"),
                            album = o.optString("album", "Self-Hosted Cache"),
                            albumId = o.optLong("albumId", 0L),
                            durationMs = o.optLong("durationMs", 0L),
                            contentUri = localUri,
                            artworkUri = o.optString("artworkUri").ifBlank { null },
                            dateAdded = o.optLong("dateAdded", System.currentTimeMillis() / 1000L),
                            folderPath = "Self-Hosted · Offline Cache",
                            folderName = "Offline Cache",
                            filePath = f.absolutePath
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    internal fun saveTrackMetadata(context: Context, track: Track) {
        val existing = loadCachedTracks(context).filterNot { it.id == track.id }
        val updated = listOf(track) + existing
        writeIndex(context, updated)
    }

    private fun writeIndex(context: Context, tracks: List<Track>) {
        val arr = JSONArray()
        tracks.forEach { t ->
            arr.put(
                JSONObject().apply {
                    put("id", t.id)
                    put("title", t.title)
                    put("artist", t.artist)
                    put("album", t.album)
                    put("albumId", t.albumId)
                    put("durationMs", t.durationMs)
                    put("artworkUri", t.artworkUri.orEmpty())
                    put("dateAdded", t.dateAdded)
                }
            )
        }
        indexFile(context).writeText(arr.toString())
    }

    fun removeCachedTrack(context: Context, trackId: Long) {
        audioFileFor(context, trackId).delete()
        val remaining = loadCachedTracks(context).filterNot { it.id == trackId }
        writeIndex(context, remaining)
    }

    suspend fun cacheTrackOffline(context: Context, track: Track): Result<Track> = withContext(Dispatchers.IO) {
        runCatching {
            val remoteUrl = track.contentUri?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
                ?: error("Track is not a remote server stream")
            val target = audioFileFor(context, track.id)
            val tmp = File(cacheDir(context), "track_${abs(track.id)}.tmp")

            val conn = (URL(remoteUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = TIMEOUT_MS
                readTimeout = 30_000
                instanceFollowRedirects = true
                requestMethod = "GET"
            }
            try {
                val code = conn.responseCode
                if (code !in 200..299) error("HTTP $code while caching audio")
                conn.inputStream.use { input ->
                    tmp.outputStream().use { out ->
                        InputSanitizer.copyBounded(input, out, maxBytes = 150L * 1024 * 1024)
                    }
                }
            } finally {
                conn.disconnect()
            }
            if (!tmp.exists() || tmp.length() <= 0L) {
                tmp.delete()
                error("Downloaded audio file was empty")
            }
            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
            val offlineTrack = cachedTrackOrOriginal(context, track)
            saveTrackMetadata(context, offlineTrack)
            offlineTrack
        }
    }
}
