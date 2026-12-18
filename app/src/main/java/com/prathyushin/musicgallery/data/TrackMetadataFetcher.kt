package com.prathyushin.musicgallery.data

import com.prathyushin.musicgallery.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

data class OnlineTrackMetadata(
    val title: String,
    val artist: String,
    val album: String,
    val year: Int = 0,
    val genre: String = "",
    val durationMs: Long = 0L,
    val artworkUrl: String = ""
)

data class MergedTrackMetadata(
    val title: String,
    val artist: String,
    val album: String,
    val year: Int
)

/**
 * Fetches missing song metadata (artist / composer credit, album, release year, and cover art URL)
 * from the internet (iTunes Search API, zero API key, HTTPS-only) using the song's title/filename.
 *
 * Uses [MiniJsonParser] for 100% JVM unit-test compatibility, [InputSanitizer] for bounded reads
 * and query hygiene, and [NetworkRateLimiter] to avoid spamming the network.
 */
object TrackMetadataFetcher {
    private const val CONNECT_TIMEOUT_MS = 6_000
    private const val READ_TIMEOUT_MS = 8_000

    private val attemptedTrackIds = ConcurrentHashMap.newKeySet<Long>()
    private val failedQueries = ConcurrentHashMap.newKeySet<String>()

    private val UNKNOWN_ARTIST_TOKENS = setOf(
        "",
        "unknown",
        "unknown artist",
        "<unknown>",
        "various",
        "various artists",
        "none",
        "null",
        "n/a",
        "na",
        "audio",
        "artist",
        "no artist"
    )

    private val UNKNOWN_ALBUM_TOKENS = setOf(
        "",
        "unknown",
        "unknown album",
        "<unknown>",
        "download",
        "downloads",
        "music",
        "audio",
        "whatsapp audio",
        "telegram audio",
        "bluetooth",
        "recordings",
        "sound recorder",
        "none",
        "null",
        "n/a"
    )

    fun isUnknownArtist(artist: String): Boolean {
        val norm = artist.trim().lowercase()
        return norm in UNKNOWN_ARTIST_TOKENS || norm.startsWith("<unknown")
    }

    fun isUnknownAlbum(album: String): Boolean {
        val norm = album.trim().lowercase()
        return norm in UNKNOWN_ALBUM_TOKENS || norm.startsWith("<unknown")
    }

    /**
     * Returns true when a local track is missing its artist tag (and is not a live radio stream).
     */
    fun needsMetadataEnrichment(track: Track): Boolean {
        if (track.album.equals("Live Radio", ignoreCase = true) ||
            track.folderName.equals("Live Radio", ignoreCase = true)
        ) {
            return false
        }
        return isUnknownArtist(track.artist)
    }

    /**
     * Cleans noisy filenames / track titles before querying online music databases
     * (removes extensions, leading track numbers, bitrate/video tags, and underscores).
     */
    fun buildCleanTitleQuery(title: String, filePath: String = ""): String {
        val rawSource = title.trim().ifBlank {
            if (filePath.isNotBlank()) File(filePath).nameWithoutExtension else ""
        }
        val cleaned = cleanPiece(rawSource)
        return InputSanitizer.sanitizeSearchQuery(cleaned, maxLength = 100)
    }

    private fun cleanPiece(raw: String): String {
        return raw
            .replace(Regex("""\.(mp3|flac|wav|m4a|ogg|aac|opus|wma)$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""^\d{1,3}\s*[-._)]\s*"""), "")
            .replace(
                Regex(
                    """[\(\[](?:official\s*(?:audio|video|music\s*video|lyric\s*video)|hd|hq|4k|320\s*kbps|128\s*kbps|256\s*kbps|lyrics?|full\s*song|mp3|audio|video\s*song|from\s+[^\)\]]+)[^\)\]]*[\)\]]""",
                    RegexOption.IGNORE_CASE
                ),
                " "
            )
            .replace(Regex("""\s*\|\s*.*$"""), " ")
            .replace("\"", " ")
            .replace("_", " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private fun normalizeTokens(text: String): Set<String> {
        return cleanPiece(text)
            .lowercase()
            .replace(Regex("""[^\p{L}\p{N}\s]"""), " ")
            .split(Regex("""\s+"""))
            .filter { it.length >= 2 }
            .toSet()
    }

    internal fun parseReleaseYear(releaseDate: String?): Int {
        if (releaseDate.isNullOrBlank()) return 0
        val match = Regex("""^(\d{4})""").find(releaseDate.trim()) ?: return 0
        val y = match.groupValues[1].toIntOrNull() ?: return 0
        return if (y in 1900..2100) y else 0
    }

    @Suppress("UNCHECKED_CAST")
    fun parseItunesMetadataJson(json: String): List<OnlineTrackMetadata> {
        return runCatching {
            val root = MiniJsonParser(json).parseObject()
            val arr = root["results"] as? List<Any?> ?: return emptyList()
            val out = ArrayList<OnlineTrackMetadata>(arr.size)
            val seenKeys = HashSet<String>()
            for (entry in arr) {
                val obj = entry as? Map<String, Any?> ?: continue
                val artistName = (obj["artistName"] as? String).orEmpty().trim()
                if (artistName.isBlank() || isUnknownArtist(artistName)) continue
                val trackName = (obj["trackName"] as? String).orEmpty().trim()
                val collectionName = (obj["collectionName"] as? String).orEmpty().trim()
                if (trackName.isBlank() && collectionName.isBlank()) continue

                val dedupKey = "${trackName.lowercase()}|${artistName.lowercase()}|${collectionName.lowercase()}"
                if (!seenKeys.add(dedupKey)) continue

                val year = parseReleaseYear(obj["releaseDate"] as? String)
                val genre = (obj["primaryGenreName"] as? String).orEmpty().trim()
                val durationMs = when (val rawDur = obj["trackTimeMillis"]) {
                    is Number -> rawDur.toLong().coerceAtLeast(0L)
                    is String -> rawDur.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
                    else -> 0L
                }
                val rawArt = (obj["artworkUrl100"] as? String)?.takeIf { it.isNotBlank() }
                    ?: (obj["artworkUrl60"] as? String).orEmpty()
                val upgradedArt = CoverArtFetcher.upgradeArtworkUrl(rawArt)
                val safeArt = if (upgradedArt.isNotBlank() && InputSanitizer.isSafePublicHttpsUrl(upgradedArt)) {
                    upgradedArt
                } else {
                    ""
                }

                out += OnlineTrackMetadata(
                    title = trackName.ifBlank { collectionName },
                    artist = artistName,
                    album = collectionName,
                    year = year,
                    genre = genre,
                    durationMs = durationMs,
                    artworkUrl = safeArt
                )
            }
            out
        }.getOrDefault(emptyList())
    }

    /**
     * Ranks iTunes candidates by title similarity and optional track duration proximity so we
     * never overwrite a track with an unrelated match.
     */
    fun pickBestCandidate(
        trackTitle: String,
        durationMs: Long,
        candidates: List<OnlineTrackMetadata>
    ): OnlineTrackMetadata? {
        if (candidates.isEmpty()) return null
        val queryClean = cleanPiece(trackTitle).lowercase()
        val queryTokens = normalizeTokens(trackTitle)
        if (queryClean.length < 2 && queryTokens.isEmpty()) return null

        var best: OnlineTrackMetadata? = null
        var bestScore = Double.NEGATIVE_INFINITY

        for (candidate in candidates) {
            val candTitleClean = cleanPiece(candidate.title).lowercase()
            val candTokens = normalizeTokens(candidate.title)
            val candFullTokens = normalizeTokens("${candidate.title} ${candidate.artist} ${candidate.album}")

            var score = 0.0
            when {
                candTitleClean == queryClean -> score += 1.0
                candTitleClean.contains(queryClean) || queryClean.contains(candTitleClean) -> score += 0.72
                queryTokens.isNotEmpty() -> {
                    val titleOverlap = queryTokens.count { it in candTokens }.toDouble() / queryTokens.size
                    val fullOverlap = queryTokens.count { it in candFullTokens }.toDouble() / queryTokens.size
                    score += maxOf(titleOverlap * 0.85, fullOverlap * 0.65)
                }
            }

            if (durationMs > 15_000L && candidate.durationMs > 15_000L) {
                val diffMs = abs(durationMs - candidate.durationMs)
                score += when {
                    diffMs <= 4_000L -> 0.25
                    diffMs <= 12_000L -> 0.12
                    diffMs > 60_000L -> -0.20
                    else -> 0.0
                }
            }

            if (candidate.album.isNotBlank()) score += 0.03
            if (candidate.year > 0) score += 0.02

            if (score > bestScore) {
                bestScore = score
                best = candidate
            }
        }

        // Require a reasonable title/token confidence before auto-applying
        return if (bestScore >= 0.45) best else null
    }

    /**
     * Merges an online metadata candidate into an existing [Track], filling missing artist/album/year
     * while preserving valid user/MediaStore metadata.
     */
    fun mergeMetadata(track: Track, candidate: OnlineTrackMetadata): MergedTrackMetadata? {
        val resolvedArtist = if (isUnknownArtist(track.artist) && !isUnknownArtist(candidate.artist)) {
            candidate.artist.trim()
        } else {
            track.artist
        }
        val resolvedAlbum = if (isUnknownAlbum(track.album) && candidate.album.isNotBlank()) {
            candidate.album.trim()
        } else {
            track.album
        }
        val resolvedYear = if (track.year <= 0 && candidate.year > 0) {
            candidate.year
        } else {
            track.year
        }
        val resolvedTitle = track.title.trim().ifBlank { candidate.title.trim() }

        val changed = resolvedArtist != track.artist ||
            resolvedAlbum != track.album ||
            resolvedYear != track.year ||
            resolvedTitle != track.title
        if (!changed) return null

        return MergedTrackMetadata(
            title = resolvedTitle,
            artist = resolvedArtist,
            album = resolvedAlbum,
            year = resolvedYear
        )
    }

    suspend fun searchMetadata(query: String, limit: Int = 8): List<OnlineTrackMetadata> =
        withContext(Dispatchers.IO) {
            val clean = InputSanitizer.sanitizeSearchQuery(query, maxLength = 100)
            if (clean.length < 2) return@withContext emptyList()
            runCatching {
                val encoded = URLEncoder.encode(clean, "UTF-8")
                val url =
                    "https://itunes.apple.com/search?term=$encoded&media=music&entity=song&limit=${limit.coerceIn(1, 12)}"
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    requestMethod = "GET"
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("User-Agent", "MusicGallery/6.1")
                }
                try {
                    if (conn.responseCode !in 200..299) return@runCatching emptyList()
                    val body = conn.inputStream.use {
                        InputSanitizer.readBoundedUtf8(it, maxBytes = 1 * 1024 * 1024)
                    }
                    parseItunesMetadataJson(body)
                } finally {
                    conn.disconnect()
                }
            }.getOrDefault(emptyList())
        }

    /**
     * Automatically searches online by song title for a track missing its artist tag.
     * Deduplicated per track ID and rate-limited so repeated playback/scrolling never spams the network.
     */
    suspend fun autoFetchMetadata(
        track: Track,
        force: Boolean = false
    ): OnlineTrackMetadata? = withContext(Dispatchers.IO) {
        if (!needsMetadataEnrichment(track)) return@withContext null
        if (!force && !attemptedTrackIds.add(track.id)) return@withContext null

        val query = buildCleanTitleQuery(track.title, track.filePath)
        if (query.length < 3) return@withContext null
        if (!force && query in failedQueries) return@withContext null
        if (!NetworkRateLimiter.allowRequest("metadata_autofetch", minIntervalMs = 300L)) {
            if (!force) attemptedTrackIds.remove(track.id)
            return@withContext null
        }

        val candidates = searchMetadata(query, limit = 6)
        val best = pickBestCandidate(track.title.ifBlank { query }, track.durationMs, candidates)
        if (best == null) {
            failedQueries.add(query)
        }
        best
    }

    internal fun resetSessionCache() {
        attemptedTrackIds.clear()
        failedQueries.clear()
    }
}
