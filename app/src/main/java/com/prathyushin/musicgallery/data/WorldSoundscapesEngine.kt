package com.prathyushin.musicgallery.data

import com.prathyushin.musicgallery.AppVersion
import com.prathyushin.musicgallery.ui.components.ActiveSeason
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class OpenverseAudioItem(
    val id: String,
    val title: String,
    val creator: String,
    val source: String,
    val streamUrl: String,
    val artworkUrl: String = "",
    val waveformUrl: String = "",
    val license: String = "CC",
    val licenseVersion: String = "",
    val licenseUrl: String = "",
    val attribution: String = "",
    val durationMs: Long = 0L,
    val bitRate: Int = 0,
    val sampleRate: Int = 0,
    val genres: List<String> = emptyList(),
    val downloadAllowed: Boolean = true
) {
    val normalizedLicenseBadge: String
        get() {
            val lic = license.uppercase().trim()
            val ver = licenseVersion.trim()
            return when {
                lic == "CC0" || lic == "PDM" -> "CC0 · Public Domain"
                lic.isNotEmpty() && ver.isNotEmpty() -> "CC-$lic $ver"
                lic.isNotEmpty() -> "CC-$lic"
                else -> "Open License"
            }
        }

    fun toLegalCatalogTrack(): LegalCatalogTrack {
        val attr = attribution.ifBlank {
            "\"$title\" by $creator ($normalizedLicenseBadge) via Openverse / $source"
        }
        return LegalCatalogTrack(
            id = id,
            provider = "Openverse",
            title = title,
            artist = creator,
            album = source.ifBlank { "Openverse" },
            durationMs = durationMs,
            streamUrl = streamUrl,
            artworkUrl = artworkUrl,
            licenseBadge = normalizedLicenseBadge,
            attributionText = attr,
            downloadAllowed = downloadAllowed
        )
    }
}

/**
 * WordPress Openverse Audio API client (5.2M+ Creative Commons audio files across
 * Jamendo, Wikimedia Commons, and Freesound). Anonymous access requires zero API key.
 */
object OpenverseAudioClient {
    private const val ENDPOINT = "https://api.openverse.org/v1/audio/"

    suspend fun searchAudio(
        query: String,
        pageSize: Int = 18,
        licenseType: String = ""
    ): Result<List<OpenverseAudioItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = InputSanitizer.sanitizeSearchQuery(query).ifBlank { "ambient nature" }
            val safeSize = pageSize.coerceIn(1, 20)
            val licParam = if (licenseType.isNotBlank()) {
                "&license_type=${URLEncoder.encode(licenseType.trim(), "UTF-8")}"
            } else ""
            val url = "$ENDPOINT?q=${URLEncoder.encode(clean, "UTF-8")}&page_size=$safeSize$licParam"
            parseResponseJson(httpGetJson(url))
        }
    }

    internal fun parseResponseJson(rawJson: String): List<OpenverseAudioItem> {
        val results = JSONObject(rawJson).optJSONArray("results") ?: return emptyList()
        return buildList {
            for (i in 0 until results.length()) {
                val o = results.optJSONObject(i) ?: continue
                val id = o.optString("id").trim()
                val title = o.optString("title").trim()
                val streamUrl = o.optString("url").trim()
                if (id.isEmpty() || title.isEmpty() || !InputSanitizer.isSafePublicHttpsUrl(streamUrl)) continue
                val creator = o.optString("creator").trim().ifBlank { "Openverse Creator" }
                val source = o.optString("source").trim().ifBlank { "Openverse" }
                val license = o.optString("license").trim().ifBlank { "cc" }
                val licenseVer = o.optString("license_version").trim()
                val licenseUrl = o.optString("license_url").trim()
                val attribution = o.optString("attribution").trim()
                val waveformUrl = o.optString("waveform").trim()
                val artworkUrl = o.optString("thumbnail").trim()
                val durationMs = o.optLong("duration", 0L).coerceAtLeast(0L)
                val bitRate = o.optInt("bit_rate", 0).coerceAtLeast(0)
                val sampleRate = o.optInt("sample_rate", 0).coerceAtLeast(0)
                val genresArr = o.optJSONArray("genres")
                val genres = buildList {
                    if (genresArr != null) {
                        for (g in 0 until genresArr.length()) {
                            val gv = genresArr.optString(g).trim()
                            if (gv.isNotEmpty()) add(gv)
                        }
                    }
                }
                add(
                    OpenverseAudioItem(
                        id = id,
                        title = title,
                        creator = creator,
                        source = source,
                        streamUrl = streamUrl,
                        artworkUrl = artworkUrl,
                        waveformUrl = waveformUrl,
                        license = license,
                        licenseVersion = licenseVer,
                        licenseUrl = licenseUrl,
                        attribution = attribution,
                        durationMs = durationMs,
                        bitRate = bitRate,
                        sampleRate = sampleRate,
                        genres = genres,
                        downloadAllowed = true
                    )
                )
            }
        }
    }
}

/**
 * Freesound API v2 client (optional free BYOK API key for non-commercial field recordings).
 * Uses direct preview-hq-mp3 / preview-hq-ogg streams without requiring OAuth2 login.
 */
object FreesoundClient {
    private const val ENDPOINT = "https://freesound.org/apiv2/search/text/"

    suspend fun searchFieldRecordings(
        apiKey: String,
        query: String,
        pageSize: Int = 15
    ): Result<List<LegalCatalogTrack>> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanKey = apiKey.trim()
            require(cleanKey.isNotEmpty()) { "Add a free Freesound API key in Network Keys, or use Openverse without a key." }
            val cleanQ = InputSanitizer.sanitizeSearchQuery(query).ifBlank { "rain forest" }
            val fields = "id,name,username,duration,license,previews,images"
            val url = "$ENDPOINT?query=${URLEncoder.encode(cleanQ, "UTF-8")}" +
                "&fields=$fields&page_size=${pageSize.coerceIn(1, 30)}&token=${URLEncoder.encode(cleanKey, "UTF-8")}"
            parseSearchJson(httpGetJson(url))
        }
    }

    internal fun parseSearchJson(rawJson: String): List<LegalCatalogTrack> {
        val results = JSONObject(rawJson).optJSONArray("results") ?: return emptyList()
        return buildList {
            for (i in 0 until results.length()) {
                val o = results.optJSONObject(i) ?: continue
                val id = o.optString("id").trim()
                val name = o.optString("name").trim()
                val previews = o.optJSONObject("previews")
                val streamUrl = previews?.optString("preview-hq-ogg").orEmpty()
                    .ifBlank { previews?.optString("preview-hq-mp3").orEmpty() }
                    .trim()
                if (id.isEmpty() || name.isEmpty() || !InputSanitizer.isSafePublicHttpsUrl(streamUrl)) continue
                val user = o.optString("username").trim().ifBlank { "Freesound Contributor" }
                val durationSec = o.optDouble("duration", 0.0)
                val licenseUrl = o.optString("license").trim()
                val licenseBadge = when {
                    licenseUrl.contains("zero", ignoreCase = true) -> "CC0 · Freesound"
                    licenseUrl.contains("by-nc", ignoreCase = true) -> "CC-BY-NC · Freesound"
                    else -> "CC-BY · Freesound"
                }
                val artwork = o.optJSONObject("images")?.optString("waveform_l").orEmpty()
                add(
                    LegalCatalogTrack(
                        id = id,
                        provider = "Freesound",
                        title = name,
                        artist = user,
                        album = "World Soundscapes",
                        durationMs = (durationSec * 1000.0).toLong().coerceAtLeast(0L),
                        streamUrl = streamUrl,
                        artworkUrl = artwork,
                        licenseBadge = licenseBadge,
                        attributionText = "\"$name\" by $user ($licenseBadge) via Freesound",
                        downloadAllowed = true
                    )
                )
            }
        }
    }
}

/**
 * xeno-canto Wildlife & Birdsong Field Recording client (Creative Commons nature recordings).
 */
object XenoCantoClient {
    private const val ENDPOINT = "https://xeno-canto.org/api/2/recordings"

    suspend fun searchBirdsong(query: String, limit: Int = 15): Result<List<LegalCatalogTrack>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val clean = InputSanitizer.sanitizeSearchQuery(query).ifBlank { "cnt:india" }
                val url = "$ENDPOINT?query=${URLEncoder.encode(clean, "UTF-8")}"
                parseRecordingsJson(httpGetJson(url), limit.coerceIn(1, 30))
            }
        }

    internal fun parseRecordingsJson(rawJson: String, limit: Int = 15): List<LegalCatalogTrack> {
        val recordings = JSONObject(rawJson).optJSONArray("recordings") ?: return emptyList()
        return buildList {
            for (i in 0 until minOf(recordings.length(), limit)) {
                val o = recordings.optJSONObject(i) ?: continue
                val id = o.optString("id").trim()
                val enName = o.optString("en").trim()
                val rawFile = o.optString("file").trim()
                val streamUrl = when {
                    rawFile.startsWith("https://") -> rawFile
                    rawFile.startsWith("//") -> "https:$rawFile"
                    else -> ""
                }
                if (id.isEmpty() || enName.isEmpty() || !InputSanitizer.isSafePublicHttpsUrl(streamUrl)) continue
                val recordist = o.optString("rec").trim().ifBlank { "xeno-canto Recordist" }
                val location = listOf(o.optString("loc").trim(), o.optString("cnt").trim())
                    .filter { it.isNotEmpty() }
                    .joinToString(", ")
                val license = o.optString("lic").trim()
                val badge = if (license.contains("by-nc-sa", ignoreCase = true)) "CC-BY-NC-SA" else "CC-BY-SA"
                add(
                    LegalCatalogTrack(
                        id = id,
                        provider = "xeno-canto",
                        title = enName,
                        artist = recordist,
                        album = location.ifBlank { "Wildlife Field Recording" },
                        streamUrl = streamUrl,
                        licenseBadge = "$badge · Wildlife",
                        attributionText = "\"$enName\" recorded by $recordist ($location) · xeno-canto",
                        downloadAllowed = true
                    )
                )
            }
        }
    }
}

data class WeatherSoundscapeSuggestion(
    val title: String,
    val subtitle: String,
    val openverseQuery: String,
    val wildlifeQuery: String,
    val season: ActiveSeason
)

data class SonicGlobeHotspot(
    val id: String,
    val city: String,
    val country: String,
    val lat: Double,
    val lon: Double,
    val radioQuery: String,
    val soundscapeQuery: String,
    val vibeLabel: String
) {
    /** Normalized [0f, 1f] equirectangular X coordinate for pure Compose Canvas rendering. */
    val xFraction: Float get() = ((lon + 180.0) / 360.0).toFloat().coerceIn(0.04f, 0.96f)

    /** Normalized [0f, 1f] equirectangular Y coordinate for pure Compose Canvas rendering. */
    val yFraction: Float get() = ((90.0 - lat) / 180.0).toFloat().coerceIn(0.08f, 0.92f)
}

object WorldSoundscapeCatalog {

    fun suggestForSeason(season: ActiveSeason, cityName: String = "your area"): WeatherSoundscapeSuggestion =
        when (season) {
            ActiveSeason.MONSOON -> WeatherSoundscapeSuggestion(
                title = "Monsoon Rain & Distant Thunder",
                subtitle = "Real CC0/CC-BY rainstorm field recordings matched to wet weather in $cityName",
                openverseQuery = "monsoon rain thunder",
                wildlifeQuery = "cnt:india rain",
                season = season
            )
            ActiveSeason.WINTER -> WeatherSoundscapeSuggestion(
                title = "Hearth Fire & Crisp Night Wind",
                subtitle = "Warm acoustic ambience & winter breeze field recordings for $cityName",
                openverseQuery = "fireplace wind night",
                wildlifeQuery = "owl night",
                season = season
            )
            ActiveSeason.SUMMER -> WeatherSoundscapeSuggestion(
                title = "Coastal Waves & Open Sky",
                subtitle = "Ocean surf, cicadas, and breezy outdoor soundscapes for $cityName",
                openverseQuery = "ocean waves beach breeze",
                wildlifeQuery = "coastal birds",
                season = season
            )
            ActiveSeason.AUTUMN -> WeatherSoundscapeSuggestion(
                title = "Golden Forest & Evening Birdsong",
                subtitle = "Rustling leaves and calm dusk ambience for $cityName",
                openverseQuery = "forest birds wind",
                wildlifeQuery = "forest songbird",
                season = season
            )
            ActiveSeason.SPRING -> WeatherSoundscapeSuggestion(
                title = "Morning Meadow & Songbirds",
                subtitle = "Fresh blossom breeze and dawn birdsong for $cityName",
                openverseQuery = "spring birds morning stream",
                wildlifeQuery = "morning songbird",
                season = season
            )
            ActiveSeason.CHRISTMAS -> WeatherSoundscapeSuggestion(
                title = "Winter Chimes & Cozy Hearth",
                subtitle = "Soft sleigh ambience, warm fireplace, and calm night snow",
                openverseQuery = "winter wind fireplace bells",
                wildlifeQuery = "winter owl",
                season = season
            )
            ActiveSeason.ONAM, ActiveSeason.VISHU -> WeatherSoundscapeSuggestion(
                title = "Kerala Dawn & Temple Courtyard",
                subtitle = "Peaceful tropical birdsong, gentle rain, and traditional acoustic warmth",
                openverseQuery = "kerala temple bells birds",
                wildlifeQuery = "cnt:india morning",
                season = season
            )
            ActiveSeason.FESTIVE -> WeatherSoundscapeSuggestion(
                title = "Evening Lanterns & Warm Acoustic Air",
                subtitle = "Celebratory night ambience and resonant acoustic soundscapes",
                openverseQuery = "acoustic ambient night",
                wildlifeQuery = "evening chorus",
                season = season
            )
            ActiveSeason.NONE -> WeatherSoundscapeSuggestion(
                title = "Pure Focus Rain & Room Tone",
                subtitle = "Clean CC0 ambient textures for distraction-free listening",
                openverseQuery = "soft rain ambient",
                wildlifeQuery = "calm forest",
                season = season
            )
        }

    val SONIC_GLOBE_HOTSPOTS: List<SonicGlobeHotspot> = listOf(
        SonicGlobeHotspot("kochi", "Kochi", "India", 9.93, 76.26, "malayalam", "monsoon rain kerala", "Backwaters & Malayalam FM"),
        SonicGlobeHotspot("chennai", "Chennai", "India", 13.08, 80.27, "tamil", "carnatic temple bell", "Carnatic & Tamil Radio"),
        SonicGlobeHotspot("mumbai", "Mumbai", "India", 19.07, 72.87, "hindi", "ocean waves rain", "Bollywood & Coastline"),
        SonicGlobeHotspot("delhi", "New Delhi", "India", 28.61, 77.20, "all india radio", "sitar tabla ambient", "Hindustani & AIR"),
        SonicGlobeHotspot("tokyo", "Tokyo", "Japan", 35.68, 139.65, "japan", "tokyo rain train", "City Pop & Rainy Streets"),
        SonicGlobeHotspot("reykjavik", "Reykjavík", "Iceland", 64.14, -21.94, "iceland", "arctic wind glacier", "Nordic Ambient & Wind"),
        SonicGlobeHotspot("london", "London", "UK", 51.50, -0.12, "london", "london rain cafe", "Jazz, Lo-Fi & UK Radio"),
        SonicGlobeHotspot("newyork", "New York", "USA", 40.71, -74.00, "jazz", "city rain jazz", "Midnight Jazz & Indie"),
        SonicGlobeHotspot("rio", "Rio de Janeiro", "Brazil", -22.90, -43.17, "bossa nova", "tropical rainforest", "Bossa Nova & Rainforest"),
        SonicGlobeHotspot("nairobi", "Nairobi", "Kenya", -1.29, 36.82, "kenya", "african savannah birds", "East African Grooves"),
        SonicGlobeHotspot("sydney", "Sydney", "Australia", -33.86, 151.20, "australia", "ocean surf birds", "Harbour & Surf Chill")
    )
}

internal fun httpGetJson(urlString: String, extraHeaders: Map<String, String> = emptyMap()): String {
    require(InputSanitizer.isSafePublicHttpsUrl(urlString)) { "Blocked unsafe URL" }
    val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = 9_000
        readTimeout = 10_000
        setRequestProperty("User-Agent", AppVersion.USER_AGENT)
        setRequestProperty("Accept", "application/json")
        extraHeaders.forEach { (k, v) -> setRequestProperty(k, v) }
    }
    try {
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        if (code !in 200..299) {
            throw IllegalStateException("HTTP $code")
        }
        return body
    } finally {
        conn.disconnect()
    }
}
