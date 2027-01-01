package com.prathyushin.musicgallery.data

import android.content.Context
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.radio.CanonicalTrackMatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.security.MessageDigest
import kotlin.math.abs

data class LegalCatalogTrack(
    val id: String,
    val provider: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val durationMs: Long = 0L,
    val streamUrl: String,
    val artworkUrl: String = "",
    val licenseBadge: String = "CC / Open",
    val attributionText: String = "",
    val downloadAllowed: Boolean = true,
    val chaptersUrl: String = "",
    val transcriptUrl: String = "",
    val playCount: Long = 0L,
    val favoriteCount: Long = 0L,
    val repostCount: Long = 0L
) {
    fun toTrack(): Track {
        val numericId = -abs("${provider}_$id".hashCode().toLong()).coerceAtLeast(1L)
        return Track(
            id = numericId,
            title = title,
            artist = artist,
            album = album.ifBlank { provider },
            albumId = -abs(provider.hashCode().toLong()),
            durationMs = durationMs,
            filePath = streamUrl,
            folderName = provider,
            year = 0,
            artworkUri = artworkUrl.takeIf { it.isNotBlank() },
            contentUri = streamUrl
        )
    }
}

data class PodcastChapter(
    val startTimeSec: Double,
    val title: String
)

/**
 * Local "Report Licensing Issue / Hide Item" blocklist for open catalogs.
 */
class LicensingReportStore(context: Context) {
    private val prefs = context.getSharedPreferences("music_gallery_licensing_reports", Context.MODE_PRIVATE)

    fun hideItem(itemKey: String, reason: String = "User reported licensing concern") {
        val clean = itemKey.trim()
        if (clean.isEmpty()) return
        val existing = getHiddenIds().toMutableSet()
        existing += clean
        prefs.edit()
            .putStringSet(KEY_HIDDEN, existing)
            .putString("reason_$clean", reason.take(200))
            .apply()
    }

    fun getHiddenIds(): Set<String> = prefs.getStringSet(KEY_HIDDEN, emptySet()).orEmpty()

    fun isHidden(itemKey: String): Boolean = itemKey in getHiddenIds()

    fun unhideAll() {
        prefs.edit().clear().apply()
    }

    companion object {
        private const val KEY_HIDDEN = "hidden_item_keys"
    }
}

/**
 * Encrypted credential & metadata TTL store for optional BYOK open catalogs
 * (Jamendo v3, Podcast Index, ListenBrainz).
 */
class LegalCatalogCredStore(context: Context) {
    private val prefs = context.getSharedPreferences("music_gallery_legal_catalog_creds", Context.MODE_PRIVATE)

    fun saveJamendoClientId(clientId: String) {
        prefs.edit().putString(KEY_JAMENDO_ID, SecureCredentialCipher.encrypt(clientId.trim())).apply()
    }

    fun getJamendoClientId(): String =
        SecureCredentialCipher.decrypt(prefs.getString(KEY_JAMENDO_ID, "").orEmpty())

    fun savePodcastIndexKeys(apiKey: String, apiSecret: String) {
        prefs.edit()
            .putString(KEY_PI_KEY, SecureCredentialCipher.encrypt(apiKey.trim()))
            .putString(KEY_PI_SECRET, SecureCredentialCipher.encrypt(apiSecret.trim()))
            .apply()
    }

    fun getPodcastIndexKey(): String =
        SecureCredentialCipher.decrypt(prefs.getString(KEY_PI_KEY, "").orEmpty())

    fun getPodcastIndexSecret(): String =
        SecureCredentialCipher.decrypt(prefs.getString(KEY_PI_SECRET, "").orEmpty())

    fun saveListenBrainzToken(token: String) {
        prefs.edit().putString(KEY_LB_TOKEN, SecureCredentialCipher.encrypt(token.trim())).apply()
    }

    fun getListenBrainzToken(): String =
        SecureCredentialCipher.decrypt(prefs.getString(KEY_LB_TOKEN, "").orEmpty())

    fun saveSoundCloudToken(token: String) {
        prefs.edit().putString(KEY_SC_TOKEN, SecureCredentialCipher.encrypt(token.trim())).apply()
    }

    fun getSoundCloudToken(): String =
        SecureCredentialCipher.decrypt(prefs.getString(KEY_SC_TOKEN, "").orEmpty())

    fun saveJamendoFormat(format: String) {
        val allowed = setOf("mp31", "mp32", "ogg", "flac")
        val clean = format.trim().lowercase().takeIf { it in allowed } ?: "mp32"
        prefs.edit().putString(KEY_JAMENDO_FORMAT, clean).apply()
    }

    fun getJamendoFormat(): String =
        prefs.getString(KEY_JAMENDO_FORMAT, "mp32") ?: "mp32"

    fun saveTtlCache(cacheKey: String, payload: String, ttlMs: Long = 48L * 3600L * 1000L) {
        val expiresAt = System.currentTimeMillis() + ttlMs.coerceIn(3600_000L, 72L * 3600L * 1000L)
        prefs.edit()
            .putString("ttl_data_$cacheKey", payload)
            .putLong("ttl_exp_$cacheKey", expiresAt)
            .apply()
    }

    fun getTtlCache(cacheKey: String, nowMs: Long = System.currentTimeMillis()): String? {
        val exp = prefs.getLong("ttl_exp_$cacheKey", 0L)
        if (exp <= nowMs) return null
        return prefs.getString("ttl_data_$cacheKey", null)
    }

    companion object {
        private const val KEY_JAMENDO_ID = "jamendo_client_id"
        private const val KEY_PI_KEY = "podcast_index_key"
        private const val KEY_PI_SECRET = "podcast_index_secret"
        private const val KEY_LB_TOKEN = "listenbrainz_token"
        private const val KEY_SC_TOKEN = "soundcloud_oauth_token"
        private const val KEY_JAMENDO_FORMAT = "jamendo_audio_format"
    }
}

/**
 * Audius v1 Open Streaming Client (zero API key, dynamic discovery host selection + fallback).
 */
object AudiusCatalogClient {
    private const val DISCOVERY_BOOTSTRAP = "https://api.audius.co"
    private const val FALLBACK_HOST = "https://discoveryprovider.audius.co"
    private const val APP_NAME = "MusicGallery"

    @Volatile
    private var cachedHost: String? = null

    suspend fun discoverHost(): String = withContext(Dispatchers.IO) {
        cachedHost?.let { return@withContext it }
        val resolved = withTimeoutOrNull(1_500L) {
            runCatching {
                val body = httpGet(DISCOVERY_BOOTSTRAP)
                val arr = JSONObject(body).optJSONArray("data")
                if (arr != null && arr.length() > 0) {
                    val candidate = arr.optString(0).trim().trimEnd('/')
                    if (InputSanitizer.isSafePublicHttpsUrl(candidate)) candidate else FALLBACK_HOST
                } else FALLBACK_HOST
            }.getOrNull()
        } ?: FALLBACK_HOST
        cachedHost = resolved
        resolved
    }

    private val TRENDING_TIME_WINDOWS = listOf("week", "month", "allTime")
    private val TRENDING_GENRES = listOf(
        "", "Electronic", "Hip-Hop/Rap", "Pop", "R&B/Soul",
        "Lo-Fi", "Jazz", "Rock", "Ambient", "World", "Acoustic", "Classical"
    )

    suspend fun searchTracks(
        query: String,
        limit: Int = 20,
        offset: Int = 0
    ): Result<List<LegalCatalogTrack>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val host = discoverHost()
                val clean = InputSanitizer.sanitizeSearchQuery(query)
                val safeLimit = limit.coerceIn(5, 40)
                val safeOffset = offset.coerceAtLeast(0)
                val url = if (clean.isBlank()) {
                    val pageBucket = safeOffset / safeLimit
                    val timeWin = TRENDING_TIME_WINDOWS[pageBucket % TRENDING_TIME_WINDOWS.size]
                    val genre = TRENDING_GENRES[(pageBucket / TRENDING_TIME_WINDOWS.size) % TRENDING_GENRES.size]
                    val genreParam = if (genre.isNotBlank()) "&genre=${urlEnc(genre)}" else ""
                    val pageOffset = (safeOffset % 100)
                    "$host/v1/tracks/trending?app_name=$APP_NAME&time=$timeWin$genreParam&limit=$safeLimit&offset=$pageOffset"
                } else {
                    "$host/v1/tracks/search?query=${urlEnc(clean)}&app_name=$APP_NAME&limit=$safeLimit&offset=$safeOffset"
                }
                val primary = parseTracksJson(httpGet(url), host)
                if (primary.isNotEmpty() || clean.isBlank() || !clean.contains(" ")) {
                    primary
                } else {
                    // Fallback to primary language/genre token if multi-word query had no exact hits
                    val firstWord = clean.substringBefore(" ").trim()
                    if (firstWord.length >= 3) {
                        val fallbackUrl = "$host/v1/tracks/search?query=${urlEnc(firstWord)}&app_name=$APP_NAME&limit=$safeLimit&offset=$safeOffset"
                        parseTracksJson(httpGet(fallbackUrl), host)
                    } else {
                        primary
                    }
                }
            }
        }

    suspend fun resolveStreamUrl(trackId: String): String? = withContext(Dispatchers.IO) {
        val cleanId = trackId.trim()
        if (cleanId.isEmpty()) return@withContext null
        val host = discoverHost()
        val candidate = "$host/v1/tracks/$cleanId/stream?app_name=$APP_NAME"
        if (InputSanitizer.isSafePublicHttpsUrl(candidate)) candidate else null
    }

    internal fun parseTracksJson(rawJson: String, host: String = FALLBACK_HOST): List<LegalCatalogTrack> {
        val data = JSONObject(rawJson).optJSONArray("data") ?: return emptyList()
        return buildList {
            for (i in 0 until data.length()) {
                val o = data.optJSONObject(i) ?: continue
                val id = o.optString("id").trim()
                val title = o.optString("title").trim()
                if (id.isEmpty() || title.isEmpty()) continue
                val user = o.optJSONObject("user")
                val artist = user?.optString("name")?.trim().orEmpty().ifBlank { "Audius Artist" }
                val artObj = o.optJSONObject("artwork")
                val art = artObj?.optString("1000x1000")?.takeIf { it.startsWith("https://") }
                    ?: artObj?.optString("480x480")?.takeIf { it.startsWith("https://") }
                    ?: ""
                val durationMs = o.optLong("duration", 0L) * 1000L
                val isStreamable = o.optBoolean("is_streamable", true)
                val genre = o.optString("genre", "Audius")
                val tags = o.optString("tags", "")
                if (!isStreamable) continue
                if (!StreamingQualityFilter.isEligibleStreamingSong(
                        title = title,
                        artist = artist,
                        album = genre,
                        durationMs = durationMs,
                        extraText = tags,
                        allowUnknownDuration = false
                    )
                ) continue
                add(
                    LegalCatalogTrack(
                        id = id,
                        provider = "Audius",
                        title = title,
                        artist = artist,
                        album = genre,
                        durationMs = durationMs,
                        streamUrl = "$host/v1/tracks/$id/stream?app_name=$APP_NAME",
                        artworkUrl = art,
                        licenseBadge = if (o.optBoolean("is_downloadable", false)) "Audius CC" else "Audius Stream",
                        downloadAllowed = o.optBoolean("is_downloadable", false),
                        playCount = o.optLong("play_count", 0L),
                        favoriteCount = o.optLong("favorite_count", 0L),
                        repostCount = o.optLong("repost_count", 0L)
                    )
                )
            }
        }
    }
}

/**
 * Multi-language & genre live music radio directory adapter (zero API key, powered by Radio Browser).
 * Supports Indian languages (Malayalam, Hindi, Tamil, Telugu, Kannada, Punjabi) and global genres
 * (English, Hip Hop, Jazz, Pop, Rock, Classical).
 */
object RadioMusicCatalogClient {
    private val MIRRORS = listOf(
        "https://de1.api.radio-browser.info",
        "https://fi1.api.radio-browser.info",
        "https://at1.api.radio-browser.info",
        "https://nl1.api.radio-browser.info"
    )

    private val UNPLAYABLE_PLAYLIST_EXTS = listOf(".pls", ".m3u", ".asx", ".xspf")

    /**
     * Verified 24/7 ad-free HTTPS live music radio streams (SomaFM & Radio Paradise)
     * used to guarantee instant, reliable HTTPS playback even if a Radio Browser mirror is slow.
     */
    internal val CURATED_HTTPS_STATIONS = listOf(
        LegalCatalogTrack(
            id = "somafm_groovesalad",
            provider = "Live Radio",
            title = "SomaFM · Groove Salad",
            artist = "Ambient · Downtempo · 128 kbps",
            album = "Live Radio",
            streamUrl = "https://ice2.somafm.com/groovesalad-128-mp3",
            artworkUrl = "https://somafm.com/img3/groovesalad-400.jpg",
            licenseBadge = "LIVE · 128k",
            attributionText = "Listener-supported, commercial-free radio from SomaFM (https://somafm.com)",
            downloadAllowed = false
        ),
        LegalCatalogTrack(
            id = "somafm_dronezone",
            provider = "Live Radio",
            title = "SomaFM · Drone Zone",
            artist = "Atmospheric · Ambient · 128 kbps",
            album = "Live Radio",
            streamUrl = "https://ice2.somafm.com/dronezone-128-mp3",
            artworkUrl = "https://somafm.com/img3/dronezone-400.jpg",
            licenseBadge = "LIVE · 128k",
            attributionText = "Listener-supported, commercial-free radio from SomaFM (https://somafm.com)",
            downloadAllowed = false
        ),
        LegalCatalogTrack(
            id = "somafm_lush",
            provider = "Live Radio",
            title = "SomaFM · Lush",
            artist = "Mellow Vocals · Indie · 128 kbps",
            album = "Live Radio",
            streamUrl = "https://ice2.somafm.com/lush-128-mp3",
            artworkUrl = "https://somafm.com/img3/lush-400.jpg",
            licenseBadge = "LIVE · 128k",
            attributionText = "Listener-supported, commercial-free radio from SomaFM (https://somafm.com)",
            downloadAllowed = false
        ),
        LegalCatalogTrack(
            id = "somafm_beatblender",
            provider = "Live Radio",
            title = "SomaFM · Beat Blender",
            artist = "Deep House · Chill Beats · 128 kbps",
            album = "Live Radio",
            streamUrl = "https://ice2.somafm.com/beatblender-128-mp3",
            artworkUrl = "https://somafm.com/img3/beatblender-400.jpg",
            licenseBadge = "LIVE · 128k",
            attributionText = "Listener-supported, commercial-free radio from SomaFM (https://somafm.com)",
            downloadAllowed = false
        ),
        LegalCatalogTrack(
            id = "somafm_indiepop",
            provider = "Live Radio",
            title = "SomaFM · Indie Pop Rocks!",
            artist = "Indie · Pop · Rock · 128 kbps",
            album = "Live Radio",
            streamUrl = "https://ice2.somafm.com/indiepop-128-mp3",
            artworkUrl = "https://somafm.com/img3/indiepop-400.jpg",
            licenseBadge = "LIVE · 128k",
            attributionText = "Listener-supported, commercial-free radio from SomaFM (https://somafm.com)",
            downloadAllowed = false
        ),
        LegalCatalogTrack(
            id = "somafm_sonicuniverse",
            provider = "Live Radio",
            title = "SomaFM · Sonic Universe",
            artist = "Nu-Jazz · Avant-Garde Jazz · 128 kbps",
            album = "Live Radio",
            streamUrl = "https://ice2.somafm.com/sonicuniverse-128-mp3",
            artworkUrl = "https://somafm.com/img3/sonicuniverse-400.jpg",
            licenseBadge = "LIVE · 128k",
            attributionText = "Listener-supported, commercial-free radio from SomaFM (https://somafm.com)",
            downloadAllowed = false
        ),
        LegalCatalogTrack(
            id = "radioparadise_main",
            provider = "Live Radio",
            title = "Radio Paradise · Main Mix",
            artist = "Eclectic · Rock · Indie · World · 320 kbps",
            album = "Live Radio",
            streamUrl = "https://stream.radioparadise.com/aac-320",
            artworkUrl = "https://radioparadise.com/apple-touch-icon.png",
            licenseBadge = "LIVE · 320k",
            attributionText = "Listener-supported commercial-free streaming from Radio Paradise",
            downloadAllowed = false
        ),
        LegalCatalogTrack(
            id = "radioparadise_mellow",
            provider = "Live Radio",
            title = "Radio Paradise · Mellow Mix",
            artist = "Chill · Acoustic · Folk · 320 kbps",
            album = "Live Radio",
            streamUrl = "https://stream.radioparadise.com/mellow-320",
            artworkUrl = "https://radioparadise.com/apple-touch-icon.png",
            licenseBadge = "LIVE · 320k",
            attributionText = "Listener-supported commercial-free streaming from Radio Paradise",
            downloadAllowed = false
        ),
        LegalCatalogTrack(
            id = "radioparadise_global",
            provider = "Live Radio",
            title = "Radio Paradise · Global Mix",
            artist = "World · Indian · Global Grooves · 320 kbps",
            album = "Live Radio",
            streamUrl = "https://stream.radioparadise.com/global-320",
            artworkUrl = "https://radioparadise.com/apple-touch-icon.png",
            licenseBadge = "LIVE · 320k",
            attributionText = "Listener-supported commercial-free streaming from Radio Paradise",
            downloadAllowed = false
        )
    )

    internal fun isPlayableHttpsRadioUrl(url: String): Boolean {
        val clean = url.trim()
        if (!clean.startsWith("https://", ignoreCase = true)) return false
        if (!InputSanitizer.isSafePublicHttpsUrl(clean)) return false
        val path = clean.substringBefore('?').lowercase()
        // Allow .m3u8 (HLS) but reject static playlist wrappers (.pls, .m3u, .asx, .xspf)
        if (UNPLAYABLE_PLAYLIST_EXTS.any { path.endsWith(it) }) return false
        return true
    }

    suspend fun searchMusicStations(
        query: String,
        limit: Int = 24,
        offset: Int = 0
    ): Result<List<LegalCatalogTrack>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val clean = InputSanitizer.sanitizeSearchQuery(query).lowercase().trim()
                val safeLimit = limit.coerceIn(5, 40)
                val safeOffset = offset.coerceAtLeast(0)
                // Request extra rows because we strictly filter to verified HTTPS playable streams
                val fetchLimit = (safeLimit * 2).coerceAtMost(60)
                val tag = clean.ifBlank { "music" }
                val paths = if (clean.isBlank()) {
                    listOf("/json/stations/search?hidebroken=true&lastcheckok=1&order=votes&reverse=true&limit=$fetchLimit&offset=$safeOffset")
                } else {
                    listOf(
                        "/json/stations/search?tag=${urlEnc(tag)}&hidebroken=true&lastcheckok=1&order=clickcount&reverse=true&limit=$fetchLimit&offset=$safeOffset",
                        "/json/stations/search?name=${urlEnc(clean)}&hidebroken=true&lastcheckok=1&order=clickcount&reverse=true&limit=$fetchLimit&offset=$safeOffset",
                        "/json/stations/search?language=${urlEnc(clean)}&hidebroken=true&lastcheckok=1&order=clickcount&reverse=true&limit=$fetchLimit&offset=$safeOffset"
                    )
                }

                val collected = LinkedHashMap<String, LegalCatalogTrack>()
                // Include matching curated 24/7 HTTPS stations on page 1 so playback is always instant
                if (safeOffset == 0) {
                    val curatedMatches = if (clean.isBlank()) {
                        CURATED_HTTPS_STATIONS
                    } else {
                        CURATED_HTTPS_STATIONS.filter {
                            it.title.contains(clean, ignoreCase = true) ||
                                it.artist.contains(clean, ignoreCase = true)
                        }
                    }
                    curatedMatches.forEach { collected[it.streamUrl] = it }
                }

                for (path in paths) {
                    if (collected.size >= safeLimit) break
                    for (mirror in MIRRORS.shuffled()) {
                        val parsed = runCatching {
                            parseStationsAsCatalogTracks(httpGet("$mirror$path"))
                        }.getOrNull()
                        if (!parsed.isNullOrEmpty()) {
                            parsed.forEach { collected.putIfAbsent(it.streamUrl, it) }
                            break
                        }
                    }
                }

                if (collected.isEmpty() && safeOffset == 0) {
                    CURATED_HTTPS_STATIONS
                } else {
                    collected.values.take(safeLimit)
                }
            }
        }

    /**
     * Searches live verified HTTPS Lossless FLAC radio stations worldwide via Radio Browser
     * (`codec=FLAC`), prepending curated 24/7 commercial-free Radio Paradise FLAC channels.
     */
    suspend fun searchLosslessFlacStations(
        query: String = "",
        limit: Int = 20,
        offset: Int = 0
    ): Result<List<LegalCatalogTrack>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val clean = InputSanitizer.sanitizeSearchQuery(query).lowercase().trim()
                val safeLimit = limit.coerceIn(5, 40)
                val safeOffset = offset.coerceAtLeast(0)
                val fetchLimit = (safeLimit * 2).coerceAtMost(60)

                val collected = LinkedHashMap<String, LegalCatalogTrack>()
                if (safeOffset == 0) {
                    val curated = AudiophileLosslessCatalog.CURATED_LOSSLESS_FLAC_STATIONS
                    val matched = if (clean.isBlank()) {
                        curated
                    } else {
                        curated.filter {
                            it.title.contains(clean, ignoreCase = true) ||
                                it.artist.contains(clean, ignoreCase = true)
                        }
                    }
                    matched.forEach { collected[it.streamUrl] = it }
                }

                val paths = if (clean.isBlank()) {
                    listOf("/json/stations/search?codec=FLAC&hidebroken=true&lastcheckok=1&order=votes&reverse=true&limit=$fetchLimit&offset=$safeOffset")
                } else {
                    listOf(
                        "/json/stations/search?codec=FLAC&tag=${urlEnc(clean)}&hidebroken=true&lastcheckok=1&order=votes&reverse=true&limit=$fetchLimit&offset=$safeOffset",
                        "/json/stations/search?codec=FLAC&name=${urlEnc(clean)}&hidebroken=true&lastcheckok=1&order=votes&reverse=true&limit=$fetchLimit&offset=$safeOffset"
                    )
                }

                for (path in paths) {
                    if (collected.size >= safeLimit) break
                    for (mirror in MIRRORS.shuffled()) {
                        val parsed = runCatching {
                            parseStationsAsCatalogTracks(httpGet("$mirror$path"), forceFlacBadge = true)
                        }.getOrNull()
                        if (!parsed.isNullOrEmpty()) {
                            parsed.forEach { collected.putIfAbsent(it.streamUrl, it) }
                            break
                        }
                    }
                }

                if (collected.isEmpty() && safeOffset == 0) {
                    AudiophileLosslessCatalog.CURATED_LOSSLESS_FLAC_STATIONS
                } else {
                    collected.values.take(safeLimit)
                }
            }
        }

    internal fun parseStationsAsCatalogTracks(rawJson: String, forceFlacBadge: Boolean = false): List<LegalCatalogTrack> {
        val arr = JSONArray(rawJson)
        val seen = HashSet<String>()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                if (o.optInt("lastcheckok", 1) == 0) continue
                val streamUrl = o.optString("url_resolved").ifBlank { o.optString("url") }.trim()
                val name = o.optString("name").trim()
                if (streamUrl.isEmpty() || name.isEmpty()) continue
                // Strictly require HTTPS playable stream URLs (cleartext HTTP is blocked by Android network_security_config)
                if (!isPlayableHttpsRadioUrl(streamUrl)) continue
                if (!seen.add(streamUrl)) continue
                val uuid = o.optString("stationuuid").ifBlank { streamUrl.hashCode().toString() }
                val country = o.optString("country").trim()
                val bitrate = o.optInt("bitrate", 0)
                val tags = o.optString("tags").trim()
                val subtitle = buildList {
                    if (country.isNotBlank()) add(country)
                    if (bitrate > 0) add("${bitrate} kbps")
                    if (tags.isNotBlank()) add(tags.split(",").take(2).joinToString(" · ") { it.trim() })
                }.joinToString(" · ").ifBlank { "Live Music Radio" }
                val rawFavicon = o.optString("favicon").trim()
                val safeFavicon = if (rawFavicon.startsWith("https://", ignoreCase = true)) rawFavicon else ""
                add(
                    LegalCatalogTrack(
                        id = uuid,
                        provider = "Live Radio",
                        title = name,
                        artist = subtitle,
                        album = "Live Radio",
                        durationMs = 0L,
                        streamUrl = streamUrl,
                        artworkUrl = safeFavicon,
                        licenseBadge = if (bitrate > 0) "LIVE · ${bitrate}k" else "LIVE RADIO",
                        downloadAllowed = false
                    )
                )
            }
        }
    }
}

/**
 * Unified Multi-Catalog Free Music Aggregator (100% legal, zero API key).
 * Queries Audius, ccMixter, Openverse Audio, and Musopen Commons in parallel and interleaves
 * results round-robin so online-first listeners get millions of playable full-length free tracks.
 */
object FreeMusicMegaAggregator {
    private const val CACHE_TTL_MS = 10 * 60 * 1000L
    private val pageCache = ConcurrentHashMap<String, Pair<Long, List<LegalCatalogTrack>>>()

    fun getCachedPage(query: String, pageIndex: Int = 1): List<LegalCatalogTrack>? {
        val key = "${InputSanitizer.sanitizeSearchQuery(query).lowercase()}|${pageIndex.coerceAtLeast(1)}"
        val entry = pageCache[key] ?: return null
        return if (System.currentTimeMillis() - entry.first < CACHE_TTL_MS && entry.second.isNotEmpty()) {
            entry.second
        } else {
            null
        }
    }

    /**
     * Progressive fast-first aggregator: emits songs to [onPartial] as soon as the fastest
     * provider (typically Audius in ~300ms on 5G) responds, then merges the remaining
     * providers as they complete — eliminating the multi-second spinner wall.
     */
    suspend fun fetchUnifiedPageProgressive(
        query: String,
        pageIndex: Int = 1,
        limitPerSource: Int = 12,
        onPartial: suspend (List<LegalCatalogTrack>) -> Unit = {}
    ): Result<List<LegalCatalogTrack>> = withContext(Dispatchers.IO) {
        runCatching {
            val safePage = pageIndex.coerceAtLeast(1)
            val cleanQuery = InputSanitizer.sanitizeSearchQuery(query)
            val cacheKey = "${cleanQuery.lowercase()}|$safePage"
            getCachedPage(cleanQuery, safePage)?.let { cached ->
                withContext(Dispatchers.Main) { onPartial(cached) }
                return@runCatching cached
            }

            val offset = (safePage - 1) * limitPerSource
            val lock = Any()
            val accumulated = ArrayList<List<LegalCatalogTrack>>()

            suspend fun publishBatch(batch: List<LegalCatalogTrack>) {
                if (batch.isEmpty()) return
                val snapshot = synchronized(lock) {
                    accumulated += batch
                    interleaveDeduplicated(accumulated.toList())
                }
                if (snapshot.isNotEmpty()) {
                    withContext(Dispatchers.Main) { onPartial(snapshot) }
                }
            }

            coroutineScope {
                val jobs = listOf(
                    async {
                        val list = withTimeoutOrNull(3_200L) {
                            AudiusCatalogClient.searchTracks(cleanQuery, limit = limitPerSource + 6, offset = offset)
                                .getOrNull().orEmpty()
                        }.orEmpty()
                        publishBatch(list)
                    },
                    async {
                        val list = withTimeoutOrNull(2_800L) {
                            FunkwhaleCatalogClient.searchTracks(cleanQuery, limit = limitPerSource, page = safePage)
                                .getOrNull().orEmpty()
                        }.orEmpty()
                        publishBatch(list)
                    },
                    async {
                        val list = withTimeoutOrNull(2_500L) {
                            CcMixterCatalogClient.searchTracks(cleanQuery, limit = limitPerSource, offset = offset)
                                .getOrNull().orEmpty()
                        }.orEmpty()
                        publishBatch(list)
                    },
                    async {
                        if (safePage <= 3) {
                            val list = withTimeoutOrNull(2_500L) {
                                val ovQuery = cleanQuery.ifBlank {
                                    listOf("music song", "lofi beat", "indie vocal")[(safePage - 1) % 3]
                                }
                                OpenverseAudioClient.searchAudio(ovQuery, limitPerSource)
                                    .getOrNull().orEmpty()
                                    .map { it.toLegalCatalogTrack() }
                            }.orEmpty()
                            publishBatch(list)
                        }
                    },
                    async {
                        val list = withTimeoutOrNull(3_200L) {
                            val fmaItems = OpenMusicCatalog.fetchCatalog(
                                category = OpenMusicCategory.FREE_MUSIC_ARCHIVE,
                                userQuery = cleanQuery,
                                limit = limitPerSource.coerceAtMost(8),
                                page = safePage
                            ).getOrNull().orEmpty()
                            fmaItems.take(6).mapNotNull { item ->
                                OpenMusicCatalog.resolvePlayableTrack(item).getOrNull()?.let { t ->
                                    LegalCatalogTrack(
                                        id = item.identifier,
                                        provider = "Free Music Archive",
                                        title = item.title,
                                        artist = item.creator,
                                        album = item.licenseBadge,
                                        durationMs = t.durationMs,
                                        streamUrl = t.contentUri.orEmpty(),
                                        artworkUrl = item.artworkUrl,
                                        licenseBadge = item.licenseBadge,
                                        attributionText = "${item.title} by ${item.creator} (${item.licenseBadge}) via Free Music Archive",
                                        downloadAllowed = true,
                                        playCount = item.downloads
                                    )
                                }
                            }
                        }.orEmpty()
                        publishBatch(list)
                    },
                    async {
                        if (cleanQuery.contains("classical", ignoreCase = true) ||
                            cleanQuery.contains("piano", ignoreCase = true) ||
                            cleanQuery.contains("violin", ignoreCase = true) ||
                            safePage % 3 == 0
                        ) {
                            val list = withTimeoutOrNull(2_500L) {
                                MusopenCommonsClient.searchRecordings(cleanQuery.ifBlank { "Musopen" }, limit = 8, offset = offset)
                                    .getOrNull().orEmpty()
                            }.orEmpty()
                            publishBatch(list)
                        }
                    }
                )
                jobs.forEach { it.await() }
            }

            val merged = synchronized(lock) { interleaveDeduplicated(accumulated.toList()) }
            if (merged.isNotEmpty()) {
                pageCache[cacheKey] = System.currentTimeMillis() to merged
            }
            merged
        }
    }

    suspend fun fetchUnifiedPage(
        query: String,
        pageIndex: Int = 1,
        limitPerSource: Int = 12
    ): Result<List<LegalCatalogTrack>> = fetchUnifiedPageProgressive(
        query = query,
        pageIndex = pageIndex,
        limitPerSource = limitPerSource
    )

    internal fun interleaveDeduplicated(batches: List<List<LegalCatalogTrack>>): List<LegalCatalogTrack> {
        val queues = batches.map { ArrayDeque(it) }.filter { it.isNotEmpty() }.toMutableList()
        val seenKeys = HashSet<String>()
        val out = ArrayList<LegalCatalogTrack>()
        while (queues.isNotEmpty()) {
            val iter = queues.iterator()
            while (iter.hasNext()) {
                val q = iter.next()
                if (q.isEmpty()) {
                    iter.remove()
                    continue
                }
                val item = q.removeFirst()
                if (!StreamingQualityFilter.isEligibleStreamingTrack(item, allowUnknownDuration = false)) {
                    continue
                }
                val key = CanonicalTrackMatcher.canonicalKey(item.title, item.artist)
                    .ifBlank { "${item.title.trim().lowercase()}|${item.artist.trim().lowercase()}" }
                if (seenKeys.add(key)) {
                    out += item
                }
            }
        }
        return out
    }

    /**
     * Finds similar open-license tracks across all integrated free catalogs using
     * seed artist, genre/title tokens, and canonical deduplication.
     */
    suspend fun fetchSimilarFreeTracks(
        seedTitle: String,
        seedArtist: String,
        seedGenreHint: String = "",
        limit: Int = 12
    ): Result<List<LegalCatalogTrack>> = withContext(Dispatchers.IO) {
        runCatching {
            val seedKey = CanonicalTrackMatcher.canonicalKey(seedTitle, seedArtist)
            val queryParts = listOf(seedArtist, seedGenreHint, seedTitle)
                .map { InputSanitizer.sanitizeSearchQuery(it) }
                .filter { it.length >= 3 && !it.equals("unknown artist", ignoreCase = true) }
            val primaryQuery = queryParts.firstOrNull().orEmpty().ifBlank { "indie instrumental" }
            val candidates = fetchUnifiedPage(query = primaryQuery, pageIndex = 1, limitPerSource = 8)
                .getOrNull().orEmpty()
                .filter { track ->
                    val k = CanonicalTrackMatcher.canonicalKey(track.title, track.artist)
                    k != seedKey && !track.title.equals(seedTitle, ignoreCase = true)
                }
            candidates.take(limit)
        }
    }

    /**
     * Curates high-artwork, full-length (>= 90s), zero-religion, popularity-ranked streaming songs
     * for the Hybrid Home Screen showcase based on real listener engagement (plays, likes, reposts).
     */
    suspend fun fetchHomeFeaturedStreamingTracks(limit: Int = 16): Result<List<LegalCatalogTrack>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val collected = coroutineScope {
                    val audiusJob = async {
                        withTimeoutOrNull(3_500L) {
                            AudiusCatalogClient.searchTracks(query = "", limit = 28, offset = 0)
                                .getOrNull().orEmpty()
                        }.orEmpty()
                    }
                    val fmaJob = async {
                        withTimeoutOrNull(3_500L) {
                            OpenMusicCatalog.fetchCatalog(
                                category = OpenMusicCategory.FREE_MUSIC_ARCHIVE,
                                userQuery = "",
                                limit = 10,
                                page = 1
                            ).getOrNull().orEmpty().take(6).mapNotNull { item ->
                                OpenMusicCatalog.resolvePlayableTrack(item).getOrNull()?.let { t ->
                                    LegalCatalogTrack(
                                        id = item.identifier,
                                        provider = "Free Music Archive",
                                        title = item.title,
                                        artist = item.creator,
                                        album = item.licenseBadge,
                                        durationMs = t.durationMs,
                                        streamUrl = t.contentUri.orEmpty(),
                                        artworkUrl = item.artworkUrl,
                                        licenseBadge = item.licenseBadge,
                                        attributionText = "${item.title} by ${item.creator} (${item.licenseBadge})",
                                        downloadAllowed = true,
                                        playCount = item.downloads
                                    )
                                }
                            }
                        }.orEmpty()
                    }
                    val funkJob = async {
                        withTimeoutOrNull(2_800L) {
                            FunkwhaleCatalogClient.searchTracks(query = "", limit = 10, page = 1)
                                .getOrNull().orEmpty()
                        }.orEmpty()
                    }
                    audiusJob.await() + fmaJob.await() + funkJob.await()
                }

                val seen = HashSet<String>()
                collected
                    .filter { StreamingQualityFilter.isEligibleHomeFeaturedStreamingTrack(it) }
                    .sortedByDescending { StreamingQualityFilter.homeCuratedScore(it) }
                    .filter { track ->
                        val key = CanonicalTrackMatcher.canonicalKey(track.title, track.artist)
                            .ifBlank { "${track.title.lowercase()}|${track.artist.lowercase()}" }
                        seen.add(key)
                    }
                    .take(limit)
            }
        }
}

/**
 * Jamendo v3 Client (BYOK client_id, strict `audiodownload_allowed` gate, 48h TTL cache).
 */
object JamendoCatalogClient {
    private const val ENDPOINT = "https://api.jamendo.com/v3.0/tracks/"

    suspend fun searchTracks(
        context: Context,
        query: String,
        limit: Int = 40,
        offset: Int = 0
    ): Result<List<LegalCatalogTrack>> = withContext(Dispatchers.IO) {
        runCatching {
            val credStore = LegalCatalogCredStore(context)
            val clientId = credStore.getJamendoClientId()
            require(clientId.isNotBlank()) { "Add your Jamendo client_id in Optional Catalog Settings" }
            val clean = InputSanitizer.sanitizeSearchQuery(query)
            val safeOffset = offset.coerceAtLeast(0)
            val audioFmt = credStore.getJamendoFormat()
            val cacheKey = "jamendo_${audioFmt}_${clean.lowercase()}_${limit}_$safeOffset"
            val cached = credStore.getTtlCache(cacheKey)
            val raw = if (cached != null) {
                cached
            } else {
                val url = "$ENDPOINT?client_id=${urlEnc(clientId)}&format=json&audioformat=${urlEnc(audioFmt)}" +
                    "&type=single+albumtrack&limit=${limit.coerceIn(10, 200)}&offset=$safeOffset&include=licenses" +
                    if (clean.isNotBlank()) "&search=${urlEnc(clean)}" else "&order=popularity_total"
                httpGet(url).also { credStore.saveTtlCache(cacheKey, it) }
            }
            parseTracksJson(raw)
        }
    }

    internal fun parseTracksJson(rawJson: String): List<LegalCatalogTrack> {
        val results = JSONObject(rawJson).optJSONArray("results") ?: return emptyList()
        return buildList {
            for (i in 0 until results.length()) {
                val o = results.optJSONObject(i) ?: continue
                val id = o.optString("id").trim()
                val title = o.optString("name").trim()
                val streamUrl = o.optString("audio").trim()
                if (id.isEmpty() || title.isEmpty() || !InputSanitizer.isSafePublicHttpsUrl(streamUrl)) continue
                val jamDurMs = o.optLong("duration", 0L) * 1000L
                if (!LibraryAudioFilter.isValidOnlineTrack(jamDurMs)) continue
                val dlAllowed = o.optBoolean("audiodownload_allowed", false)
                add(
                    LegalCatalogTrack(
                        id = id,
                        provider = "Jamendo",
                        title = title,
                        artist = o.optString("artist_name", "Jamendo Artist"),
                        album = o.optString("album_name", "Jamendo"),
                        durationMs = o.optLong("duration", 0L) * 1000L,
                        streamUrl = streamUrl,
                        artworkUrl = o.optString("album_image"),
                        licenseBadge = o.optString("license_ccurl").let {
                            if (it.contains("by-nc", true)) "CC BY-NC" else "CC-BY"
                        },
                        downloadAllowed = dlAllowed
                    )
                )
            }
        }
    }
}

/**
 * ccMixter Open Remix & Stems Catalog (zero API key).
 */
object CcMixterCatalogClient {
    private const val ENDPOINT = "https://ccmixter.org/api/query?f=json"

    suspend fun searchTracks(query: String, limit: Int = 20, offset: Int = 0): Result<List<LegalCatalogTrack>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val clean = InputSanitizer.sanitizeSearchQuery(query)
                val safeOffset = offset.coerceAtLeast(0)
                val url = "$ENDPOINT&limit=${limit.coerceIn(5, 40)}&offset=$safeOffset" +
                    if (clean.isNotBlank()) "&tags=${urlEnc(clean.replace(' ', ','))}" else "&tags=remix,instrumental"
                parseResponse(httpGet(url))
            }
        }

    internal fun parseResponse(rawJson: String): List<LegalCatalogTrack> {
        val arr = JSONArray(rawJson)
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("upload_id").trim()
                val title = o.optString("upload_name").trim()
                val artist = o.optString("user_real_name").ifBlank { o.optString("user_name") }.trim()
                val files = o.optJSONArray("files") ?: continue
                var mp3Url = ""
                for (f in 0 until files.length()) {
                    val fileObj = files.optJSONObject(f) ?: continue
                    val u = fileObj.optString("download_url").trim()
                    if (u.endsWith(".mp3", ignoreCase = true) && InputSanitizer.isSafePublicHttpsUrl(u)) {
                        mp3Url = u
                        break
                    }
                }
                if (id.isEmpty() || title.isEmpty() || mp3Url.isEmpty()) continue
                add(
                    LegalCatalogTrack(
                        id = id,
                        provider = "ccMixter",
                        title = title,
                        artist = artist.ifBlank { "ccMixter Creator" },
                        album = "ccMixter Remixes",
                        streamUrl = mp3Url,
                        licenseBadge = o.optString("license_name", "CC-BY").ifBlank { "CC-BY" },
                        downloadAllowed = true
                    )
                )
            }
        }
    }
}

/**
 * Wikimedia Commons / Musopen Public Domain Classical Recordings.
 */
object MusopenCommonsClient {
    private const val API = "https://commons.wikimedia.org/w/api.php"

    suspend fun searchRecordings(query: String = "Musopen", limit: Int = 20, offset: Int = 0): Result<List<LegalCatalogTrack>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val clean = InputSanitizer.sanitizeSearchQuery(query).ifBlank { "Musopen" }
                val safeOffset = offset.coerceAtLeast(0)
                val url = "$API?action=query&generator=search&gsrnamespace=6&gsrsearch=${urlEnc("$clean filetype:audio")}" +
                    "&gsrlimit=${limit.coerceIn(5, 30)}&gsroffset=$safeOffset&prop=imageinfo&iiprop=url|size|mime&format=json"
                parseResponse(httpGet(url))
            }
        }

    internal fun parseResponse(rawJson: String): List<LegalCatalogTrack> {
        val pages = JSONObject(rawJson).optJSONObject("query")?.optJSONObject("pages") ?: return emptyList()
        val entries = mutableListOf<Pair<Int, LegalCatalogTrack>>()
        val keys = pages.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val page = pages.optJSONObject(k) ?: continue
            val index = page.optInt("index", Int.MAX_VALUE)
            val title = page.optString("title").removePrefix("File:").substringBeforeLast('.').trim()
            val info = page.optJSONArray("imageinfo")?.optJSONObject(0) ?: continue
            val url = info.optString("url").trim()
            if (!InputSanitizer.isSafePublicHttpsUrl(url)) continue
            entries += index to LegalCatalogTrack(
                id = k,
                provider = "Musopen",
                title = title.ifBlank { "Classical Recording" },
                artist = "Public Domain / Musopen",
                album = "Musopen Commons",
                streamUrl = url,
                licenseBadge = "PD / CC0",
                attributionText = "Courtesy of Musopen (https://musopen.org/)",
                downloadAllowed = true
            )
        }
        return entries.sortedBy { it.first }.map { it.second }
    }
}

/**
 * LibriVox Public Domain Audiobooks Client.
 * Handles LibriVox's dynamic-key single-ID object quirk vs. array responses.
 */
object LibriVoxCatalogClient {
    private const val ENDPOINT = "https://librivox.org/api/feed/audiobooks/?format=json&extended=1"

    suspend fun searchAudiobooks(query: String, limit: Int = 15, offset: Int = 0): Result<List<LegalCatalogTrack>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val clean = InputSanitizer.sanitizeSearchQuery(query)
                val safeOffset = offset.coerceAtLeast(0)
                val url = "$ENDPOINT&limit=${limit.coerceIn(5, 30)}&offset=$safeOffset" +
                    if (clean.isNotBlank()) "&title=${urlEnc("^$clean")}" else ""
                parseResponse(httpGet(url), clean)
            }
        }

    internal fun parseResponse(rawJson: String, filterQuery: String = ""): List<LegalCatalogTrack> {
        val root = JSONObject(rawJson)
        val booksList = mutableListOf<JSONObject>()
        val booksAny = root.opt("books")
        when (booksAny) {
            is JSONArray -> for (i in 0 until booksAny.length()) {
                booksAny.optJSONObject(i)?.let { booksList += it }
            }
            is JSONObject -> {
                val keys = booksAny.keys()
                while (keys.hasNext()) {
                    booksAny.optJSONObject(keys.next())?.let { booksList += it }
                }
            }
        }
        val qLower = filterQuery.lowercase()
        return booksList.mapNotNull { book ->
            val id = book.optString("id").trim()
            val title = book.optString("title").trim()
            if (id.isEmpty() || title.isEmpty()) return@mapNotNull null
            if (qLower.isNotEmpty() && !title.lowercase().contains(qLower)) return@mapNotNull null
            val authors = book.optJSONArray("authors")?.optJSONObject(0)
            val authorName = listOfNotNull(
                authors?.optString("first_name")?.trim(),
                authors?.optString("last_name")?.trim()
            ).joinToString(" ").ifBlank { "LibriVox" }
            val sections = book.optJSONArray("sections")
            val firstListenUrl = sections?.optJSONObject(0)?.optString("listen_url")?.trim().orEmpty()
            val zipUrl = book.optString("url_zip_file").trim()
            val stream = firstListenUrl.ifBlank { zipUrl }
            if (!InputSanitizer.isSafePublicHttpsUrl(stream, allowHttpStream = true)) return@mapNotNull null
            LegalCatalogTrack(
                id = id,
                provider = "LibriVox",
                title = title,
                artist = authorName,
                album = "LibriVox Public Domain",
                streamUrl = stream,
                licenseBadge = "Public Domain",
                downloadAllowed = true
            )
        }
    }
}

/**
 * Podcast Index Client (BYOK SHA-1 auth headers, locked=1 respect, JSON Chapters 1.2.0 & transcripts).
 */
object PodcastIndexClient {
    private const val SEARCH_URL = "https://api.podcastindex.org/api/1.0/search/byterm"

    fun computeAuthHeaders(apiKey: String, apiSecret: String, epochSec: Long = System.currentTimeMillis() / 1000L): Map<String, String> {
        val raw = "$apiKey$apiSecret$epochSec"
        val sha1 = MessageDigest.getInstance("SHA-1").digest(raw.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return mapOf(
            "X-Auth-Date" to epochSec.toString(),
            "X-Auth-Key" to apiKey,
            "Authorization" to sha1,
            "User-Agent" to com.prathyushin.musicgallery.AppVersion.USER_AGENT
        )
    }

    suspend fun searchPodcasts(context: Context, query: String): Result<List<LegalCatalogTrack>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val creds = LegalCatalogCredStore(context)
                val key = creds.getPodcastIndexKey()
                val secret = creds.getPodcastIndexSecret()
                require(key.isNotBlank() && secret.isNotBlank()) {
                    "Add your Podcast Index API Key & Secret in Optional Catalog Settings"
                }
                val clean = InputSanitizer.sanitizeSearchQuery(query).ifBlank { "music" }
                val headers = computeAuthHeaders(key, secret)
                val body = httpGet("$SEARCH_URL?q=${urlEnc(clean)}&max=20", headers)
                parseFeedsJson(body)
            }
        }

    internal fun parseFeedsJson(rawJson: String): List<LegalCatalogTrack> {
        val feeds = JSONObject(rawJson).optJSONArray("feeds") ?: return emptyList()
        return buildList {
            for (i in 0 until feeds.length()) {
                val f = feeds.optJSONObject(i) ?: continue
                if (f.optInt("locked", 0) == 1) continue
                val id = f.optString("id").trim()
                val title = f.optString("title").trim()
                val feedUrl = f.optString("url").trim()
                if (id.isEmpty() || title.isEmpty() || !InputSanitizer.isSafePublicHttpsUrl(feedUrl)) continue
                add(
                    LegalCatalogTrack(
                        id = id,
                        provider = "PodcastIndex",
                        title = title,
                        artist = f.optString("author", "Podcast Creator"),
                        album = "Podcast Index",
                        streamUrl = feedUrl,
                        artworkUrl = f.optString("artwork"),
                        licenseBadge = "Open RSS",
                        downloadAllowed = true
                    )
                )
            }
        }
    }

    fun parseJsonChapters(rawJson: String): List<PodcastChapter> {
        val arr = JSONObject(rawJson).optJSONArray("chapters") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val c = arr.optJSONObject(i) ?: continue
                val title = c.optString("title").trim()
                if (title.isNotEmpty()) {
                    add(PodcastChapter(startTimeSec = c.optDouble("startTime", 0.0), title = title))
                }
            }
        }
    }
}

/**
 * MetaBrainz MusicBrainz + Cover Art Archive client (strictly 1 req/sec rate-limited).
 */
object MusicBrainzClient {
    private const val MB_BASE = "https://musicbrainz.org/ws/2"
    private const val CAA_BASE = "https://coverartarchive.org/release"

    suspend fun findCoverArtUrl(artist: String, album: String): String? = withContext(Dispatchers.IO) {
        if (artist.isBlank() || album.isBlank()) return@withContext null
        if (!NetworkRateLimiter.allowRequest("musicbrainz_api", 1050L)) return@withContext null
        runCatching {
            val q = "release:\"${album.trim()}\" AND artist:\"${artist.trim()}\""
            val body = httpGet("$MB_BASE/release/?query=${urlEnc(q)}&limit=1&fmt=json")
            val releases = JSONObject(body).optJSONArray("releases") ?: return@runCatching null
            val mbid = releases.optJSONObject(0)?.optString("id")?.trim().orEmpty()
            if (mbid.isEmpty()) null else "$CAA_BASE/$mbid/front-500"
        }.getOrNull()
    }
}

/**
 * Phase 3: Federated ActivityPub Pods (Funkwhale & PeerTube Audio/HLS).
 */
object FederatedPodClient {
    suspend fun detectFunkwhalePod(baseUrl: String): Boolean = withContext(Dispatchers.IO) {
        val cleanBase = InputSanitizer.validateServerUrl(baseUrl).getOrNull() ?: return@withContext false
        runCatching {
            val nodeInfoWellKnown = httpGet("$cleanBase/.well-known/nodeinfo")
            val links = JSONObject(nodeInfoWellKnown).optJSONArray("links") ?: return@runCatching false
            val href = links.optJSONObject(0)?.optString("href")?.trim().orEmpty()
            if (href.isEmpty()) return@runCatching false
            val info = JSONObject(httpGet(href))
            info.optJSONObject("software")?.optString("name").equals("funkwhale", ignoreCase = true) ||
                info.optString("type").equals("funkwhale", ignoreCase = true)
        }.getOrDefault(false)
    }

    suspend fun fetchPeerTubeAudioTracks(instanceUrl: String, query: String = "music"): Result<List<LegalCatalogTrack>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cleanBase = InputSanitizer.validateServerUrl(instanceUrl).getOrThrow()
                val cleanQ = InputSanitizer.sanitizeSearchQuery(query)
                val url = "$cleanBase/api/v1/videos?count=20&isLive=false" +
                    if (cleanQ.isNotBlank()) "&search=${urlEnc(cleanQ)}" else ""
                parsePeerTubeVideos(httpGet(url), cleanBase)
            }
        }

    internal fun parsePeerTubeVideos(rawJson: String, baseUrl: String): List<LegalCatalogTrack> {
        val data = JSONObject(rawJson).optJSONArray("data") ?: return emptyList()
        return buildList {
            for (i in 0 until data.length()) {
                val v = data.optJSONObject(i) ?: continue
                val uuid = v.optString("uuid").trim()
                val name = v.optString("name").trim()
                if (uuid.isEmpty() || name.isEmpty()) continue
                val hlsUrl = v.optJSONArray("streamingPlaylists")?.optJSONObject(0)?.optString("playlistUrl").orEmpty()
                val fileUrl = v.optJSONArray("files")?.optJSONObject(0)?.optString("fileUrl").orEmpty()
                val stream = hlsUrl.ifBlank { fileUrl }
                if (stream.isBlank()) continue
                val ptDurMs = v.optLong("duration", 0L) * 1000L
                if (!LibraryAudioFilter.isValidOnlineTrack(ptDurMs)) continue
                val thumb = v.optString("thumbnailPath").let { if (it.startsWith("/")) "$baseUrl$it" else it }
                add(
                    LegalCatalogTrack(
                        id = uuid,
                        provider = "PeerTube",
                        title = name,
                        artist = v.optJSONObject("channel")?.optString("displayName", "PeerTube") ?: "PeerTube",
                        album = "PeerTube Audio",
                        durationMs = v.optLong("duration", 0L) * 1000L,
                        streamUrl = stream,
                        artworkUrl = thumb,
                        licenseBadge = v.optJSONObject("licence")?.optString("label", "Open") ?: "Open",
                        downloadAllowed = false
                    )
                )
            }
        }
    }
}


/**
 * SomaFM Official Public Channels Client (zero API key, 30+ ad-free listener-supported Hi-Fi channels).
 */
object SomaFmCatalogClient {
    private const val CHANNELS_URL = "https://somafm.com/channels.json"

    suspend fun fetchChannels(query: String = "", limit: Int = 35): Result<List<LegalCatalogTrack>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val raw = httpGet(CHANNELS_URL)
                val all = parseChannelsJson(raw)
                val q = InputSanitizer.sanitizeSearchQuery(query, 60).lowercase()
                val filtered = if (q.isBlank()) {
                    all
                } else {
                    all.filter { ch ->
                        ch.title.lowercase().contains(q) ||
                            ch.artist.lowercase().contains(q) ||
                            ch.album.lowercase().contains(q) ||
                            ch.attributionText.lowercase().contains(q)
                    }
                }
                filtered.take(limit.coerceIn(5, 50))
            }
        }

    internal fun parseChannelsJson(rawJson: String): List<LegalCatalogTrack> {
        val channels = JSONObject(rawJson).optJSONArray("channels") ?: return emptyList()
        return buildList {
            for (i in 0 until channels.length()) {
                val ch = channels.optJSONObject(i) ?: continue
                val id = ch.optString("id").trim()
                val title = ch.optString("title").trim()
                if (id.isEmpty() || title.isEmpty()) continue
                val genre = ch.optString("genre").trim().replace("|", " · ").ifBlank { "Electronic" }
                val dj = ch.optString("dj").trim().ifBlank { "SomaFM" }
                val desc = ch.optString("description").trim()
                val art = ch.optString("xlimage").ifBlank { ch.optString("largeimage").ifBlank { ch.optString("image") } }
                val streamUrl = "https://ice2.somafm.com/${id}-128-mp3"
                if (!InputSanitizer.isSafePublicHttpsUrl(streamUrl)) continue
                add(
                    LegalCatalogTrack(
                        id = "somafm_$id",
                        provider = "SomaFM",
                        title = title,
                        artist = "$dj · $genre",
                        album = "Live Radio",
                        durationMs = 0L,
                        streamUrl = streamUrl,
                        artworkUrl = art,
                        licenseBadge = "SomaFM Ad-Free",
                        downloadAllowed = false,
                        attributionText = desc.ifBlank { "SomaFM listener-supported commercial-free radio" }
                    )
                )
            }
        }
    }
}

/**
 * Funkwhale / Fediverse Open.Audio Public API v1 Client (zero API key, Creative Commons independent music).
 */
object FunkwhaleCatalogClient {
    private const val DEFAULT_INSTANCE = "https://open.audio"

    suspend fun searchTracks(
        query: String,
        limit: Int = 20,
        page: Int = 1,
        instanceBaseUrl: String = DEFAULT_INSTANCE
    ): Result<List<LegalCatalogTrack>> = withContext(Dispatchers.IO) {
        runCatching {
            val base = instanceBaseUrl.trim().trimEnd('/')
            require(InputSanitizer.isSafePublicHttpsUrl(base)) { "Unsafe Funkwhale instance URL" }
            val clean = InputSanitizer.sanitizeSearchQuery(query, 60)
            val safeLimit = limit.coerceIn(5, 40)
            val safePage = page.coerceAtLeast(1)
            val qParam = if (clean.isNotBlank()) "&q=${urlEnc(clean)}" else "&ordering=-creation_date"
            val url = "$base/api/v1/tracks/?playable=true&page_size=$safeLimit&page=$safePage$qParam"
            parseTracksJson(httpGet(url), base)
        }
    }

    internal fun parseTracksJson(rawJson: String, baseUrl: String = DEFAULT_INSTANCE): List<LegalCatalogTrack> {
        val results = JSONObject(rawJson).optJSONArray("results") ?: return emptyList()
        return buildList {
            for (i in 0 until results.length()) {
                val o = results.optJSONObject(i) ?: continue
                val id = o.optString("id").ifBlank { o.optString("fid") }.trim()
                val title = o.optString("title").trim()
                if (id.isEmpty() || title.isEmpty()) continue
                val listenPath = o.optString("listen_url").trim()
                if (listenPath.isBlank()) continue
                val streamUrl = if (listenPath.startsWith("http")) listenPath else "$baseUrl$listenPath"
                if (!InputSanitizer.isSafePublicHttpsUrl(streamUrl)) continue
                val artist = o.optJSONObject("artist")?.optString("name")?.trim().orEmpty().ifBlank { "Open.Audio Artist" }
                val albumObj = o.optJSONObject("album")
                val album = albumObj?.optString("title")?.trim().orEmpty().ifBlank { "Funkwhale Open Catalog" }
                val coverObj = albumObj?.optJSONObject("cover")?.optJSONObject("urls")
                val artPath = coverObj?.optString("medium_square_crop")
                    ?.ifBlank { coverObj.optString("original") }
                    .orEmpty()
                val artUrl = if (artPath.startsWith("/")) "$baseUrl$artPath" else artPath
                val uploads = o.optJSONArray("uploads")
                val durSec = uploads?.optJSONObject(0)?.optLong("duration", 0L) ?: 0L
                val durMs = durSec * 1000L
                if (durMs > 0L && !LibraryAudioFilter.isValidOnlineTrack(durMs)) continue
                val license = o.optString("license").trim().ifBlank { "CC Open" }
                add(
                    LegalCatalogTrack(
                        id = "fw_$id",
                        provider = "Funkwhale",
                        title = title,
                        artist = artist,
                        album = album,
                        durationMs = durMs,
                        streamUrl = streamUrl,
                        artworkUrl = artUrl,
                        licenseBadge = license,
                        downloadAllowed = false,
                        attributionText = "'$title' by $artist via Funkwhale Open.Audio ($license)"
                    )
                )
            }
        }
    }
}

private fun urlEnc(s: String): String = URLEncoder.encode(s, "UTF-8")

private fun httpGet(urlStr: String, extraHeaders: Map<String, String> = emptyMap()): String {
    val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
        connectTimeout = 3_000
        readTimeout = 4_000
        instanceFollowRedirects = true
        setRequestProperty("User-Agent", com.prathyushin.musicgallery.AppVersion.USER_AGENT)
        setRequestProperty("Api-User-Agent", com.prathyushin.musicgallery.AppVersion.USER_AGENT)
        setRequestProperty("Accept", "application/json")
        extraHeaders.forEach { (k, v) -> setRequestProperty(k, v) }
    }
    return try {
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        if (code !in 200..299) error("HTTP $code")
        body
    } finally {
        conn.disconnect()
    }
}
