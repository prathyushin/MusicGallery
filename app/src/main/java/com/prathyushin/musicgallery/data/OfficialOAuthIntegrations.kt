package com.prathyushin.musicgallery.data

import android.content.Context
import com.prathyushin.musicgallery.AppVersion
import android.net.Uri
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Persists user-supplied Official OAuth 2.0 credentials and synced taste profiles
 * (Spotify Web API / Connect PKCE + ListenBrainz Official API).
 */
class OfficialOAuthStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun readEncrypted(key: String): String {
        val raw = prefs.getString(key, "").orEmpty()
        if (raw.isEmpty()) return ""
        val plain = SecureCredentialCipher.decrypt(raw)
        if (!SecureCredentialCipher.isEncrypted(raw) && plain.isNotEmpty()) {
            runCatching { prefs.edit().putString(key, SecureCredentialCipher.encrypt(plain)).apply() }
        }
        return plain
    }

    fun saveSpotifyClientId(clientId: String) {
        val clean = clientId.trim()
        prefs.edit().putString(KEY_SPOTIFY_CLIENT_ID, SecureCredentialCipher.encrypt(clean)).apply()
    }

    fun getSpotifyClientId(): String = readEncrypted(KEY_SPOTIFY_CLIENT_ID)

    fun saveSpotifyAccessToken(token: String) {
        val clean = token.trim()
        prefs.edit().putString(KEY_SPOTIFY_ACCESS_TOKEN, SecureCredentialCipher.encrypt(clean)).apply()
    }

    fun getSpotifyAccessToken(): String = readEncrypted(KEY_SPOTIFY_ACCESS_TOKEN)

    fun saveSpotifyPkceVerifier(verifier: String) {
        val clean = verifier.trim()
        prefs.edit().putString(KEY_SPOTIFY_PKCE_VERIFIER, SecureCredentialCipher.encrypt(clean)).apply()
    }

    fun getSpotifyPkceVerifier(): String = readEncrypted(KEY_SPOTIFY_PKCE_VERIFIER)

    fun saveListenBrainzUsername(username: String) {
        prefs.edit().putString(KEY_LB_USERNAME, username.trim()).apply()
    }

    fun getListenBrainzUsername(): String = prefs.getString(KEY_LB_USERNAME, "").orEmpty()

    fun saveSyncedTasteArtists(artists: List<String>) {
        val clean = artists.map { it.trim() }.filter { it.isNotBlank() }.distinct().take(40)
        prefs.edit().putString(KEY_SYNCED_TASTE_ARTISTS, JSONArray(clean).toString()).apply()
    }

    fun getSyncedTasteArtists(): List<String> {
        val raw = prefs.getString(KEY_SYNCED_TASTE_ARTISTS, "").orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i).trim()
                    if (v.isNotBlank()) add(v)
                }
            }
        }.getOrDefault(emptyList())
    }

    companion object {
        private const val PREFS_NAME = "mg_official_oauth_store"
        private const val KEY_SPOTIFY_CLIENT_ID = "spotify_client_id"
        private const val KEY_SPOTIFY_ACCESS_TOKEN = "spotify_access_token"
        private const val KEY_SPOTIFY_PKCE_VERIFIER = "spotify_pkce_verifier"
        private const val KEY_LB_USERNAME = "listenbrainz_username"
        private const val KEY_SYNCED_TASTE_ARTISTS = "synced_taste_artists"
    }
}

data class SpotifyNowPlayingState(
    val isPlaying: Boolean,
    val title: String,
    val artist: String,
    val album: String,
    val deviceName: String
)

/**
 * Official Spotify OAuth 2.0 PKCE + Web API Connect Remote & Taste Sync client.
 * Strictly uses official `accounts.spotify.com` & `api.spotify.com/v1` endpoints.
 */
object SpotifyOfficialClient {
    const val REDIRECT_URI = "musicgallery://action/spotify-callback"
    private const val SCOPES = "user-read-playback-state user-modify-playback-state user-read-currently-playing user-top-read"

    fun generatePkceVerifier(): String {
        val bytes = ByteArray(48)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }

    fun computePkceChallengeS256(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
        return Base64.encodeToString(digest, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }

    fun generateOAuthState(): String {
        val bytes = ByteArray(24)
        SecureRandom().nextBytes(bytes)
        return runCatching {
            Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
        }.getOrElse {
            java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
        }
    }

    fun buildAuthorizeUrl(
        clientId: String,
        codeChallenge: String,
        state: String = generateOAuthState()
    ): String {
        return Uri.parse("https://accounts.spotify.com/authorize").buildUpon()
            .appendQueryParameter("client_id", clientId.trim())
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("redirect_uri", REDIRECT_URI)
            .appendQueryParameter("scope", SCOPES)
            .appendQueryParameter("code_challenge_method", "S256")
            .appendQueryParameter("code_challenge", codeChallenge)
            .appendQueryParameter("state", state)
            .build()
            .toString()
    }

    suspend fun getCurrentlyPlaying(accessToken: String): Result<SpotifyNowPlayingState?> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(accessToken.isNotBlank()) { "Spotify OAuth access token required" }
                val (code, body) = spotifyRequest("GET", "https://api.spotify.com/v1/me/player", accessToken)
                if (code == 204 || body.isBlank()) return@runCatching null
                if (code !in 200..299) error("Spotify API HTTP $code")
                parsePlayerStateJson(body)
            }
        }

    suspend fun sendConnectCommand(accessToken: String, action: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(accessToken.isNotBlank()) { "Spotify OAuth access token required" }
                val (method, endpoint) = when (action.lowercase()) {
                    "play" -> "PUT" to "https://api.spotify.com/v1/me/player/play"
                    "pause" -> "PUT" to "https://api.spotify.com/v1/me/player/pause"
                    "next" -> "POST" to "https://api.spotify.com/v1/me/player/next"
                    "previous" -> "POST" to "https://api.spotify.com/v1/me/player/previous"
                    else -> error("Unsupported Spotify Connect action: $action")
                }
                val (code, _) = spotifyRequest(method, endpoint, accessToken)
                if (code !in 200..299) error("Spotify Connect HTTP $code (requires an active Spotify device)")
                "Spotify Connect: $action sent"
            }
        }

    suspend fun fetchTopArtists(accessToken: String, limit: Int = 20): Result<List<String>> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(accessToken.isNotBlank()) { "Spotify OAuth access token required" }
                val url = "https://api.spotify.com/v1/me/top/artists?time_range=medium_term&limit=${limit.coerceIn(5, 40)}"
                val (code, body) = spotifyRequest("GET", url, accessToken)
                if (code !in 200..299) error("Spotify Top Artists HTTP $code")
                parseTopArtistsJson(body)
            }
        }

    internal fun parsePlayerStateJson(raw: String): SpotifyNowPlayingState? {
        val root = JSONObject(raw)
        val item = root.optJSONObject("item") ?: return null
        val title = item.optString("name").trim()
        if (title.isBlank()) return null
        val artistsArr = item.optJSONArray("artists")
        val artist = buildList {
            if (artistsArr != null) {
                for (i in 0 until artistsArr.length()) {
                    val n = artistsArr.optJSONObject(i)?.optString("name")?.trim().orEmpty()
                    if (n.isNotBlank()) add(n)
                }
            }
        }.joinToString(", ").ifBlank { "Spotify Artist" }
        val album = item.optJSONObject("album")?.optString("name")?.trim().orEmpty()
        val device = root.optJSONObject("device")?.optString("name")?.trim().orEmpty().ifBlank { "Spotify Connect" }
        return SpotifyNowPlayingState(
            isPlaying = root.optBoolean("is_playing", false),
            title = title,
            artist = artist,
            album = album,
            deviceName = device
        )
    }

    internal fun parseTopArtistsJson(raw: String): List<String> {
        val items = JSONObject(raw).optJSONArray("items") ?: return emptyList()
        return buildList {
            for (i in 0 until items.length()) {
                val name = items.optJSONObject(i)?.optString("name")?.trim().orEmpty()
                if (name.isNotBlank()) add(name)
            }
        }
    }

    private fun spotifyRequest(method: String, urlStr: String, token: String): Pair<Int, String> {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 9_000
            readTimeout = 9_000
            setRequestProperty("Authorization", "Bearer ${token.trim()}")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", AppVersion.USER_AGENT)
            if (method == "PUT" || method == "POST") {
                doOutput = true
                setRequestProperty("Content-Length", "0")
            }
        }
        return try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            code to body
        } finally {
            conn.disconnect()
        }
    }
}

/**
 * Official ListenBrainz API v1 client for personalized open-source recommendations
 * and official listen submission (`api.listenbrainz.org/1/`).
 */
object ListenBrainzOfficialClient {
    suspend fun fetchRecommendedArtists(username: String, count: Int = 25): Result<List<String>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cleanUser = InputSanitizer.sanitizeSearchQuery(username, 60)
                require(cleanUser.isNotBlank()) { "Enter your ListenBrainz username first" }
                val url = "https://api.listenbrainz.org/1/user/${Uri.encode(cleanUser)}/recommendations/recording?count=${count.coerceIn(5, 50)}"
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 9_000
                    readTimeout = 9_000
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("User-Agent", AppVersion.USER_AGENT)
                }
                try {
                    val code = conn.responseCode
                    if (code !in 200..299) error("ListenBrainz HTTP $code")
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    parseRecommendationsJson(body)
                } finally {
                    conn.disconnect()
                }
            }
        }

    internal fun parseRecommendationsJson(raw: String): List<String> {
        val payload = JSONObject(raw).optJSONObject("payload") ?: return emptyList()
        val mbids = payload.optJSONArray("mbids") ?: return emptyList()
        return buildList {
            for (i in 0 until mbids.length()) {
                val item = mbids.optJSONObject(i) ?: continue
                val artist = item.optString("artist_name").trim()
                    .ifBlank { item.optJSONObject("track_metadata")?.optString("artist_name")?.trim().orEmpty() }
                if (artist.isNotBlank()) add(artist)
            }
        }.distinct()
    }
}
