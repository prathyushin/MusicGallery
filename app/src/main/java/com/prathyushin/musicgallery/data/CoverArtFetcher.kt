package com.prathyushin.musicgallery.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

data class CoverArtCandidate(
    val artworkUrl: String,
    val title: String,
    val artist: String,
    val album: String
)

/**
 * Fetches high-resolution album cover art from the internet (iTunes Search API, zero API key)
 * for local songs that have no embedded or MediaStore artwork, and lets users manually search
 * and apply covers from the Track Info & Tag Editor sheet.
 */
object CoverArtFetcher {
    private const val CONNECT_TIMEOUT_MS = 6_000
    private const val READ_TIMEOUT_MS = 8_000
    private val failedLookups = ConcurrentHashMap.newKeySet<String>()

    /**
     * Cleans noisy filenames / track titles before querying online cover databases
     * (removes quotes, track numbers, bitrate/extension tags, and "(Official Video)" suffixes).
     */
    fun buildCleanSearchQuery(title: String, artist: String): String {
        val cleanTitle = cleanPiece(title)
        val cleanArtist = cleanPiece(artist)
            .takeUnless {
                it.equals("unknown", ignoreCase = true) ||
                    it.equals("unknown artist", ignoreCase = true) ||
                    it.equals("<unknown>", ignoreCase = true)
            }
            .orEmpty()
        return InputSanitizer.sanitizeSearchQuery(
            listOf(cleanTitle, cleanArtist).filter { it.isNotBlank() }.joinToString(" "),
            maxLength = 100
        )
    }

    private fun cleanPiece(raw: String): String {
        return raw
            .replace(Regex("""\.(mp3|flac|wav|m4a|ogg|aac|opus)$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""^\d{1,3}\s*[-._)]\s*"""), "")
            .replace(Regex("""[\(\[](?:official\s*(?:audio|video|music\s*video|lyric\s*video)|hd|hq|320\s*kbps|128\s*kbps|lyrics?|full\s*song|mp3)[^\)\]]*[\)\]]""", RegexOption.IGNORE_CASE), " ")
            .replace("\"", " ")
            .replace("_", " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    fun upgradeArtworkUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return ""
        return trimmed
            .replace("100x100bb", "600x600bb")
            .replace("60x60bb", "600x600bb")
            .replace("30x30bb", "600x600bb")
    }

    @Suppress("UNCHECKED_CAST")
    fun parseItunesSearchJson(json: String): List<CoverArtCandidate> {
        return runCatching {
            val root = MiniJsonParser(json).parseObject()
            val arr = root["results"] as? List<Any?> ?: return emptyList()
            val out = ArrayList<CoverArtCandidate>(arr.size)
            val seenUrls = HashSet<String>()
            for (entry in arr) {
                val obj = entry as? Map<String, Any?> ?: continue
                val rawArt = (obj["artworkUrl100"] as? String)?.takeIf { it.isNotBlank() }
                    ?: (obj["artworkUrl60"] as? String).orEmpty()
                val highRes = upgradeArtworkUrl(rawArt)
                if (highRes.isBlank() || !InputSanitizer.isSafePublicHttpsUrl(highRes)) continue
                if (!seenUrls.add(highRes)) continue
                val trackName = (obj["trackName"] as? String).orEmpty()
                val collectionName = (obj["collectionName"] as? String).orEmpty()
                val artistName = (obj["artistName"] as? String).orEmpty()
                out += CoverArtCandidate(
                    artworkUrl = highRes,
                    title = trackName.ifBlank { collectionName },
                    artist = artistName,
                    album = collectionName
                )
            }
            out
        }.getOrDefault(emptyList())
    }

    suspend fun searchCovers(query: String, limit: Int = 8): List<CoverArtCandidate> =
        withContext(Dispatchers.IO) {
            val clean = InputSanitizer.sanitizeSearchQuery(query, maxLength = 100)
            if (clean.length < 2) return@withContext emptyList()
            runCatching {
                val encoded = URLEncoder.encode(clean, "UTF-8")
                val url = "https://itunes.apple.com/search?term=$encoded&media=music&entity=song&limit=${limit.coerceIn(1, 12)}"
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    requestMethod = "GET"
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("User-Agent", "MusicGallery/6.0")
                }
                try {
                    if (conn.responseCode !in 200..299) return@runCatching emptyList()
                    val body = conn.inputStream.use { InputSanitizer.readBoundedUtf8(it, maxBytes = 1 * 1024 * 1024) }
                    parseItunesSearchJson(body)
                } finally {
                    conn.disconnect()
                }
            }.getOrDefault(emptyList())
        }

    suspend fun downloadBitmap(imageUrl: String): Bitmap? = withContext(Dispatchers.IO) {
        if (!InputSanitizer.isSafePublicHttpsUrl(imageUrl)) return@withContext null
        runCatching {
            val conn = (URL(imageUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                requestMethod = "GET"
                setRequestProperty("User-Agent", "MusicGallery/6.0")
            }
            try {
                if (conn.responseCode !in 200..299) return@runCatching null
                conn.inputStream.use { stream ->
                    BitmapFactory.decodeStream(stream)
                }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    fun customCoverFile(context: Context, trackId: Long): File {
        val dir = File(context.filesDir, "custom_covers").apply { if (!exists()) mkdirs() }
        return File(dir, "track_$trackId.jpg")
    }

    fun autoCoverCacheFile(context: Context, trackId: Long): File {
        val dir = File(context.cacheDir, "fetched_covers").apply { if (!exists()) mkdirs() }
        return File(dir, "track_$trackId.jpg")
    }

    fun loadSavedCover(context: Context, trackId: Long): Bitmap? {
        val custom = customCoverFile(context, trackId)
        if (custom.exists() && custom.length() > 0L) {
            return runCatching { BitmapFactory.decodeFile(custom.absolutePath) }.getOrNull()
        }
        val cached = autoCoverCacheFile(context, trackId)
        if (cached.exists() && cached.length() > 0L) {
            return runCatching { BitmapFactory.decodeFile(cached.absolutePath) }.getOrNull()
        }
        return null
    }

    suspend fun saveCustomCover(context: Context, trackId: Long, imageUrl: String): Bitmap? =
        withContext(Dispatchers.IO) {
            val bmp = downloadBitmap(imageUrl) ?: return@withContext null
            val target = customCoverFile(context, trackId)
            runCatching {
                FileOutputStream(target).use { out ->
                    bmp.compress(Bitmap.CompressFormat.JPEG, 92, out)
                }
            }
            bmp
        }

    /**
     * Automatically fetches and caches a cover image from the internet for a track missing artwork.
     * Throttled and cached so repeated scrolls never spam the network.
     */
    suspend fun autoFetchAndCacheCover(
        context: Context,
        trackId: Long,
        title: String,
        artist: String
    ): Bitmap? = withContext(Dispatchers.IO) {
        loadSavedCover(context, trackId)?.let { return@withContext it }

        val query = buildCleanSearchQuery(title, artist)
        if (query.length < 3 || query in failedLookups) return@withContext null
        if (!NetworkRateLimiter.allowRequest("cover_autofetch", minIntervalMs = 250L)) return@withContext null

        val candidates = searchCovers(query, limit = 3)
        val best = candidates.firstOrNull()
        if (best == null) {
            failedLookups.add(query)
            return@withContext null
        }
        val bmp = downloadBitmap(best.artworkUrl)
        if (bmp == null) {
            failedLookups.add(query)
            return@withContext null
        }
        val cacheFile = autoCoverCacheFile(context, trackId)
        runCatching {
            FileOutputStream(cacheFile).use { out ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 88, out)
            }
        }
        bmp
    }
}
