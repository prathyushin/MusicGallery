package com.prathyushin.musicgallery.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.Size
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.radio.CanonicalTrackMatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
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
    val album: String,
    val source: String = "iTunes",
    val durationMs: Long = 0L,
    val thumbnailUrl: String = ""
)

data class BatchCoverFetchResult(
    val scanned: Int,
    val missingFound: Int,
    val updated: Int,
    val skippedAlreadyHaveArt: Int
)

/**
 * Multi-source accurate album art engine + custom song & playlist cover store.
 *
 * Automatic artwork resolution cascades across zero-API-key open/public music metadata catalogs
 * (iTunes Search, Deezer Public Search, and MusicBrainz + Cover Art Archive) and ranks candidates
 * with [CanonicalTrackMatcher] so downloaded songs from any source receive the exact right cover.
 *
 * Custom user-picked photos for both songs and playlists are persisted in `filesDir/custom_covers/`.
 */
object CoverArtFetcher {
    private const val CONNECT_TIMEOUT_MS = 6_000
    private const val READ_TIMEOUT_MS = 8_000
    private const val MAX_CUSTOM_COVER_PX = 1024
    private const val MIN_AUTO_MATCH_SCORE = 0.42f
    private const val BROWSER_UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
    private const val DESKTOP_BROWSER_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
    private val failedLookups = ConcurrentHashMap.newKeySet<String>()
    private val ddgVqdCache = ConcurrentHashMap<String, String>()
    private val previewThumbCache = android.util.LruCache<String, Bitmap>(90)

    /**
     * Cleans noisy filenames / track titles before querying online cover databases
     * (removes quotes, track numbers, bitrate/extension tags, and "(Official Video)" suffixes).
     */
    fun buildCleanSearchQuery(title: String, artist: String): String {
        val cleanTitle = cleanPiece(title)
        val cleanArtist = cleanPiece(artist)
            .takeUnless { isUnknownMetadata(it) }
            .orEmpty()
        return InputSanitizer.sanitizeSearchQuery(
            listOf(cleanTitle, cleanArtist).filter { it.isNotBlank() }.joinToString(" "),
            maxLength = 100
        )
    }

    private fun isUnknownMetadata(value: String): Boolean {
        val trimmed = value.trim()
        return trimmed.isEmpty() ||
            trimmed.equals("unknown", ignoreCase = true) ||
            trimmed.equals("unknown artist", ignoreCase = true) ||
            trimmed.equals("unknown album", ignoreCase = true) ||
            trimmed.equals("<unknown>", ignoreCase = true)
    }

    private fun cleanPiece(raw: String): String {
        return raw
            .replace(Regex("""\.(mp3|flac|wav|m4a|ogg|aac|opus)$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""^\d{1,3}\s*[-._)]\s*"""), "")
            .replace(
                Regex(
                    """[\(\[](?:official\s*(?:audio|video|music\s*video|lyric\s*video)|hd|hq|320\s*kbps|128\s*kbps|lyrics?|full\s*song|mp3)[^\)\]]*[\)\]]""",
                    RegexOption.IGNORE_CASE
                ),
                " "
            )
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
                val durationMs = (obj["trackTimeMillis"] as? Number)?.toLong() ?: 0L
                out += CoverArtCandidate(
                    artworkUrl = highRes,
                    title = trackName.ifBlank { collectionName },
                    artist = artistName,
                    album = collectionName,
                    source = "iTunes",
                    durationMs = durationMs
                )
            }
            out
        }.getOrDefault(emptyList())
    }

    @Suppress("UNCHECKED_CAST")
    fun parseDeezerSearchJson(json: String): List<CoverArtCandidate> {
        return runCatching {
            val root = MiniJsonParser(json).parseObject()
            val arr = root["data"] as? List<Any?> ?: return emptyList()
            val out = ArrayList<CoverArtCandidate>(arr.size)
            val seenUrls = HashSet<String>()
            for (entry in arr) {
                val obj = entry as? Map<String, Any?> ?: continue
                val albumObj = obj["album"] as? Map<String, Any?>
                val artistObj = obj["artist"] as? Map<String, Any?>
                val rawArt = (albumObj?.get("cover_xl") as? String)?.takeIf { it.isNotBlank() }
                    ?: (albumObj?.get("cover_big") as? String)?.takeIf { it.isNotBlank() }
                    ?: (albumObj?.get("cover_medium") as? String).orEmpty()
                val httpsArt = rawArt.trim().replaceFirst("http://", "https://")
                if (httpsArt.isBlank() || !InputSanitizer.isSafePublicHttpsUrl(httpsArt)) continue
                if (!seenUrls.add(httpsArt)) continue
                val trackName = (obj["title"] as? String).orEmpty()
                val albumTitle = (albumObj?.get("title") as? String).orEmpty()
                val artistName = (artistObj?.get("name") as? String).orEmpty()
                val durationSec = (obj["duration"] as? Number)?.toLong() ?: 0L
                out += CoverArtCandidate(
                    artworkUrl = httpsArt,
                    title = trackName.ifBlank { albumTitle },
                    artist = artistName,
                    album = albumTitle,
                    source = "Deezer",
                    durationMs = durationSec * 1000L
                )
            }
            out
        }.getOrDefault(emptyList())
    }

    @Suppress("UNCHECKED_CAST")
    fun parseMusicBrainzSearchJson(json: String): List<CoverArtCandidate> {
        return runCatching {
            val root = MiniJsonParser(json).parseObject()
            val recordings = root["recordings"] as? List<Any?> ?: return emptyList()
            val out = ArrayList<CoverArtCandidate>(recordings.size)
            val seenReleases = HashSet<String>()
            for (entry in recordings) {
                val rec = entry as? Map<String, Any?> ?: continue
                val title = (rec["title"] as? String).orEmpty()
                val lengthMs = (rec["length"] as? Number)?.toLong() ?: 0L
                val credits = rec["artist-credit"] as? List<Any?>
                val artist = credits.orEmpty()
                    .mapNotNull { (it as? Map<String, Any?>)?.get("name") as? String }
                    .joinToString(", ")
                val releases = rec["releases"] as? List<Any?> ?: continue
                for (relEntry in releases) {
                    val rel = relEntry as? Map<String, Any?> ?: continue
                    val relId = (rel["id"] as? String)?.trim().orEmpty()
                    if (relId.length < 8 || !seenReleases.add(relId)) continue
                    val album = (rel["title"] as? String).orEmpty()
                    val caaUrl = "https://coverartarchive.org/release/$relId/front-500"
                    if (!InputSanitizer.isSafePublicHttpsUrl(caaUrl)) continue
                    out += CoverArtCandidate(
                        artworkUrl = caaUrl,
                        title = title.ifBlank { album },
                        artist = artist,
                        album = album,
                        source = "CoverArtArchive",
                        durationMs = lengthMs
                    )
                    break
                }
            }
            out
        }.getOrDefault(emptyList())
    }

    /**
     * Scores and ranks candidates across multiple APIs against the target track using
     * [CanonicalTrackMatcher] plus album-name agreement so the returned top match is accurate.
     */
    fun rankCandidatesForTrack(
        candidates: List<CoverArtCandidate>,
        title: String,
        artist: String,
        album: String = "",
        durationMs: Long = 0L
    ): List<Pair<CoverArtCandidate, Float>> {
        if (candidates.isEmpty()) return emptyList()
        val cleanTitle = cleanPiece(title)
        val cleanArtist = if (isUnknownMetadata(artist)) "" else cleanPiece(artist)
        val cleanAlbum = if (isUnknownMetadata(album)) "" else cleanPiece(album).lowercase()

        return candidates.map { candidate ->
            val baseSim = CanonicalTrackMatcher.similarityScore(
                titleA = cleanTitle,
                artistA = cleanArtist,
                durationMsA = durationMs,
                titleB = candidate.title,
                artistB = candidate.artist,
                durationMsB = candidate.durationMs
            )
            val albumBonus = if (
                cleanAlbum.length >= 3 &&
                candidate.album.isNotBlank() &&
                (candidate.album.lowercase().contains(cleanAlbum) ||
                    cleanAlbum.contains(candidate.album.lowercase()))
            ) {
                0.12f
            } else {
                0f
            }
            candidate to (baseSim + albumBonus).coerceAtMost(1.0f)
        }.sortedByDescending { it.second }
    }

    private fun fetchText(
        url: String,
        accept: String = "application/json",
        userAgent: String = BROWSER_UA,
        referer: String? = null,
        cookie: String? = null,
        maxBytes: Int = 1 * 1024 * 1024
    ): String? {
        return runCatching {
            val headers = buildMap {
                put("Accept", accept)
                put("User-Agent", userAgent)
                put("Accept-Language", "en-US,en;q=0.9")
                if (!referer.isNullOrBlank()) put("Referer", referer)
                if (!cookie.isNullOrBlank()) put("Cookie", cookie)
            }
            val conn = InputSanitizer.openSafePublicHttpsConnection(
                rawUrl = url,
                allowHttpStream = false,
                maxRedirects = 3,
                connectTimeoutMs = CONNECT_TIMEOUT_MS,
                readTimeoutMs = READ_TIMEOUT_MS,
                headers = headers
            )
            try {
                if (conn.responseCode !in 200..299) return@runCatching null
                conn.inputStream.use { InputSanitizer.readBoundedUtf8(it, maxBytes = maxBytes) }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    private fun fetchJson(url: String, userAgent: String = "MusicGallery/6.0"): String? =
        fetchText(url = url, accept = "application/json", userAgent = userAgent)

    suspend fun searchItunesCovers(query: String, limit: Int = 8): List<CoverArtCandidate> =
        withContext(Dispatchers.IO) {
            val clean = InputSanitizer.sanitizeSearchQuery(query, maxLength = 100)
            if (clean.length < 2) return@withContext emptyList()
            val encoded = URLEncoder.encode(clean, "UTF-8")
            val url = "https://itunes.apple.com/search?term=$encoded&media=music&entity=song,album&explicit=Yes&limit=${limit.coerceIn(1, 16)}"
            val body = fetchJson(url) ?: return@withContext emptyList()
            parseItunesSearchJson(body)
        }

    suspend fun searchDeezerCovers(query: String, limit: Int = 8): List<CoverArtCandidate> =
        withContext(Dispatchers.IO) {
            val clean = InputSanitizer.sanitizeSearchQuery(query, maxLength = 100)
            if (clean.length < 2) return@withContext emptyList()
            val encoded = URLEncoder.encode(clean, "UTF-8")
            val url = "https://api.deezer.com/search?q=$encoded&limit=${limit.coerceIn(1, 16)}"
            val body = fetchJson(url) ?: return@withContext emptyList()
            parseDeezerSearchJson(body)
        }

    suspend fun searchMusicBrainzCovers(query: String, limit: Int = 5): List<CoverArtCandidate> =
        withContext(Dispatchers.IO) {
            val clean = InputSanitizer.sanitizeSearchQuery(query, maxLength = 100)
            if (clean.length < 2) return@withContext emptyList()
            val encoded = URLEncoder.encode(clean, "UTF-8")
            val url = "https://musicbrainz.org/ws/2/recording/?query=$encoded&fmt=json&limit=${limit.coerceIn(1, 8)}"
            val body = fetchJson(
                url = url,
                userAgent = "MusicGallery/6.0 (https://github.com/prathyushin/MusicGallery)"
            ) ?: return@withContext emptyList()
            parseMusicBrainzSearchJson(body)
        }

    /**
     * Parses Bing public image search / async HTML (`murl` high-res URLs + `turl` fast thumbnails)
     * from across every website without filtering.
     */
    fun parseBingImageHtml(html: String, query: String = "", limit: Int = 60): List<CoverArtCandidate> {
        if (html.isBlank()) return emptyList()
        val unescaped = html
            .replace("&quot;", "\"")
            .replace("&amp;", "&")
            .replace("\\u002f", "/")
            .replace("\\/", "/")
        val out = ArrayList<CoverArtCandidate>(limit)
        val seen = HashSet<String>()

        // Match full Bing metadata objects so we can pair each murl with its fast turl + title
        val itemRegex = Regex("\\{[^{}]*\"murl\"\\s*:\\s*\"(https?://[^\"]+)\"[^{}]*\\}")
        val turlRegex = Regex("\"turl\"\\s*:\\s*\"(https?://[^\"]+)\"")
        val titleRegex = Regex("\"t\"\\s*:\\s*\"([^\"]+)\"")
        for (match in itemRegex.findAll(unescaped)) {
            if (out.size >= limit) break
            val block = match.value
            val imgUrl = match.groupValues[1].trim().replaceFirst("http://", "https://")
            if (!isUsableWebPhotoUrl(imgUrl) || !seen.add(imgUrl)) continue
            val thumbUrl = turlRegex.find(block)?.groupValues?.get(1)?.trim()
                ?.replaceFirst("http://", "https://")
                ?.takeIf { InputSanitizer.isSafePublicHttpsUrl(it) }
                .orEmpty()
            val itemTitle = titleRegex.find(block)?.groupValues?.get(1)?.trim()
                ?.ifBlank { query.ifBlank { "Web photo" } }
                ?: query.ifBlank { "Web photo" }
            out += CoverArtCandidate(
                artworkUrl = imgUrl,
                title = itemTitle,
                artist = extractHostLabel(imgUrl),
                album = "",
                source = "Web",
                thumbnailUrl = thumbUrl
            )
        }

        // Fallback plain murl extraction if Bing changes object nesting
        if (out.size < limit) {
            val murlRegex = Regex("\"murl\"\\s*:\\s*\"(https?://[^\"]+)\"")
            for (match in murlRegex.findAll(unescaped)) {
                if (out.size >= limit) break
                val imgUrl = match.groupValues[1].trim().replaceFirst("http://", "https://")
                if (!isUsableWebPhotoUrl(imgUrl) || !seen.add(imgUrl)) continue
                out += CoverArtCandidate(
                    artworkUrl = imgUrl,
                    title = query.ifBlank { "Web photo" },
                    artist = extractHostLabel(imgUrl),
                    album = "",
                    source = "Web"
                )
            }
        }
        return out
    }

    /**
     * Parses DuckDuckGo image search JSON (`results[].image` + `results[].thumbnail`) from every website.
     */
    @Suppress("UNCHECKED_CAST")
    fun parseDuckDuckGoImageJson(json: String, query: String = "", limit: Int = 60): List<CoverArtCandidate> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val root = MiniJsonParser(json).parseObject()
            val arr = root["results"] as? List<Any?> ?: return emptyList()
            val out = ArrayList<CoverArtCandidate>(minOf(arr.size, limit))
            val seen = HashSet<String>()
            for (entry in arr) {
                if (out.size >= limit) break
                val obj = entry as? Map<String, Any?> ?: continue
                val imgUrl = (obj["image"] as? String)?.trim()?.replaceFirst("http://", "https://").orEmpty()
                if (!isUsableWebPhotoUrl(imgUrl) || !seen.add(imgUrl)) continue
                val thumbUrl = (obj["thumbnail"] as? String)?.trim()?.replaceFirst("http://", "https://")
                    ?.takeIf { InputSanitizer.isSafePublicHttpsUrl(it) }
                    .orEmpty()
                val title = (obj["title"] as? String)?.trim().orEmpty().ifBlank { query.ifBlank { "Web photo" } }
                out += CoverArtCandidate(
                    artworkUrl = imgUrl,
                    title = title,
                    artist = extractHostLabel(imgUrl),
                    album = "",
                    source = "Web",
                    thumbnailUrl = thumbUrl
                )
            }
            out
        }.getOrDefault(emptyList())
    }

    /**
     * Parses Yahoo Images search HTML (`vm=p` unfiltered) for raw web photo URLs.
     */
    fun parseYahooImageHtml(html: String, query: String = "", limit: Int = 45): List<CoverArtCandidate> {
        if (html.isBlank()) return emptyList()
        val unescaped = html
            .replace("&quot;", "\"")
            .replace("&amp;", "&")
            .replace("\\/", "/")
        val out = ArrayList<CoverArtCandidate>(limit)
        val seen = HashSet<String>()
        val iurlRegex = Regex("\"iurl\"\\s*:\\s*\"(https?://[^\"]+)\"")
        for (match in iurlRegex.findAll(unescaped)) {
            if (out.size >= limit) break
            val imgUrl = match.groupValues[1].trim().replaceFirst("http://", "https://")
            if (!isUsableWebPhotoUrl(imgUrl) || !seen.add(imgUrl)) continue
            out += CoverArtCandidate(
                artworkUrl = imgUrl,
                title = query.ifBlank { "Web photo" },
                artist = extractHostLabel(imgUrl),
                album = "",
                source = "Web"
            )
        }
        return out
    }

    /**
     * Searches Bing Images (unfiltered `adlt=off` + `SRCHHPGUSR=ADLT=OFF`),
     * DuckDuckGo Images (unfiltered `p=-1`), and Yahoo Images (unfiltered `vm=p`) in parallel,
     * with full pagination (`page = 0, 1, 2, ...`) for raw scrollable web photo results.
     */
    suspend fun searchWebImages(query: String, limit: Int = 60, page: Int = 0): List<CoverArtCandidate> =
        withContext(Dispatchers.IO) {
            val clean = InputSanitizer.sanitizeSearchQuery(query, maxLength = 120)
            if (clean.length < 2) return@withContext emptyList()
            val encoded = URLEncoder.encode(clean, "UTF-8")

            val results = ArrayList<CoverArtCandidate>()
            val seen = HashSet<String>()

            fun addOne(item: CoverArtCandidate) {
                if (results.size < limit && seen.add(item.artworkUrl)) {
                    results += item
                }
            }

            // 1. Bing Async, DuckDuckGo, and Yahoo unfiltered web image search in parallel
            val (bing, ddg, yahoo) = coroutineScope {
                val bingDeferred = async { searchBingImages(clean, encoded, limit = 40, page = page) }
                val ddgDeferred = async { searchDuckDuckGoImages(clean, encoded, limit = 50, page = page) }
                val yahooDeferred = async { searchYahooImages(clean, encoded, limit = 35, page = page) }
                Triple(bingDeferred.await(), ddgDeferred.await(), yahooDeferred.await())
            }

            val maxLen = maxOf(bing.size, ddg.size, yahoo.size)
            for (i in 0 until maxLen) {
                if (i < bing.size) addOne(bing[i])
                if (i < ddg.size) addOne(ddg[i])
                if (i < yahoo.size) addOne(yahoo[i])
            }

            // 2. Wikipedia page-image fallback only on page 0 if search engines return very few hits
            if (page == 0 && results.size < 6) {
                searchWikipediaImages(clean, encoded, limit = 12).forEach { addOne(it) }
            }

            results.take(limit)
        }

    private fun searchBingImages(
        query: String,
        encodedQuery: String,
        limit: Int,
        page: Int = 0
    ): List<CoverArtCandidate> {
        val first = 1 + (page.coerceAtLeast(0) * 35)
        val asyncUrl = "https://www.bing.com/images/async?q=$encodedQuery&first=$first&count=35&adlt=off&mmasync=1"
        val asyncHtml = fetchText(
            url = asyncUrl,
            accept = "text/html,application/xhtml+xml,*/*;q=0.8",
            userAgent = DESKTOP_BROWSER_UA,
            referer = "https://www.bing.com/images/search?q=$encodedQuery&adlt=off",
            cookie = "SRCHHPGUSR=ADLT=OFF",
            maxBytes = 2 * 1024 * 1024
        )
        val parsedAsync = if (!asyncHtml.isNullOrBlank()) {
            parseBingImageHtml(asyncHtml, query = query, limit = limit)
        } else {
            emptyList()
        }
        if (parsedAsync.isNotEmpty() || page > 0) return parsedAsync

        val fallbackUrl = "https://www.bing.com/images/search?q=$encodedQuery&adlt=off&first=1&form=HDRSC2"
        val fallbackHtml = fetchText(
            url = fallbackUrl,
            accept = "text/html,application/xhtml+xml,*/*;q=0.8",
            userAgent = DESKTOP_BROWSER_UA,
            cookie = "SRCHHPGUSR=ADLT=OFF",
            maxBytes = 2 * 1024 * 1024
        ) ?: return emptyList()
        return parseBingImageHtml(fallbackHtml, query = query, limit = limit)
    }

    private fun searchDuckDuckGoImages(
        query: String,
        encodedQuery: String,
        limit: Int,
        page: Int = 0
    ): List<CoverArtCandidate> {
        val cacheKey = query.lowercase()
        val vqd = ddgVqdCache[cacheKey] ?: run {
            val tokenPage = fetchText(
                url = "https://duckduckgo.com/?q=$encodedQuery&iax=images&ia=images",
                accept = "text/html,application/xhtml+xml,*/*;q=0.8",
                userAgent = DESKTOP_BROWSER_UA
            ) ?: return emptyList()
            val vqdMatch = Regex("""vqd=['"]?([0-9a-zA-Z_-]+)['"]?""").find(tokenPage)
                ?: Regex("""vqd=([0-9-]+)""").find(tokenPage)
                ?: return emptyList()
            vqdMatch.groupValues[1].also {
                if (ddgVqdCache.size > 40) ddgVqdCache.clear()
                ddgVqdCache[cacheKey] = it
            }
        }
        val offset = page.coerceAtLeast(0) * 50
        val apiUrl = "https://duckduckgo.com/i.js?l=us-en&o=json&q=$encodedQuery&vqd=$vqd&f=,,,,,&p=-1&s=$offset"
        val json = fetchText(
            url = apiUrl,
            accept = "application/json",
            userAgent = DESKTOP_BROWSER_UA,
            referer = "https://duckduckgo.com/"
        ) ?: return emptyList()
        return parseDuckDuckGoImageJson(json, query = query, limit = limit)
    }

    private fun searchYahooImages(
        query: String,
        encodedQuery: String,
        limit: Int,
        page: Int = 0
    ): List<CoverArtCandidate> {
        val offset = 1 + (page.coerceAtLeast(0) * 40)
        val url = "https://images.search.yahoo.com/search/images?p=$encodedQuery&vm=p&b=$offset"
        val html = fetchText(
            url = url,
            accept = "text/html,application/xhtml+xml,*/*;q=0.8",
            userAgent = DESKTOP_BROWSER_UA,
            maxBytes = 2 * 1024 * 1024
        ) ?: return emptyList()
        return parseYahooImageHtml(html, query = query, limit = limit)
    }

    @Suppress("UNCHECKED_CAST")
    private fun searchWikipediaImages(query: String, encodedQuery: String, limit: Int): List<CoverArtCandidate> {
        val url = "https://en.wikipedia.org/w/api.php?action=query&generator=search&gsrsearch=$encodedQuery&gsrlimit=$limit&prop=pageimages&pithumbsize=600&format=json"
        val body = fetchJson(url) ?: return emptyList()
        return runCatching {
            val root = MiniJsonParser(body).parseObject()
            val queryObj = root["query"] as? Map<String, Any?> ?: return emptyList()
            val pages = queryObj["pages"] as? Map<String, Any?> ?: return emptyList()
            val out = ArrayList<CoverArtCandidate>()
            for ((_, rawPage) in pages) {
                val page = rawPage as? Map<String, Any?> ?: continue
                val thumb = page["thumbnail"] as? Map<String, Any?> ?: continue
                val src = (thumb["source"] as? String)?.trim().orEmpty()
                if (!isUsableWebPhotoUrl(src)) continue
                val title = (page["title"] as? String)?.trim().orEmpty().ifBlank { query }
                out += CoverArtCandidate(
                    artworkUrl = src,
                    title = title,
                    artist = "wikipedia.org",
                    album = "",
                    source = "Web"
                )
            }
            out
        }.getOrDefault(emptyList())
    }

    /**
     * Extracts image URLs (`og:image`, `twitter:image`, `<link rel="image_src">`, and `<img>` tags)
     * from any webpage HTML so users can paste any website URL and pick any photo on that page.
     */
    fun extractImagesFromHtml(html: String, baseUrl: String, limit: Int = 18): List<CoverArtCandidate> {
        if (html.isBlank()) return emptyList()
        val out = ArrayList<CoverArtCandidate>(limit)
        val seen = HashSet<String>()
        val hostLabel = extractHostLabel(baseUrl)

        fun tryAdd(rawUrl: String, label: String = "Website photo") {
            if (out.size >= limit) return
            val resolved = resolveAgainstBase(rawUrl, baseUrl) ?: return
            if (!isUsableWebPhotoUrl(resolved) || !seen.add(resolved)) return
            out += CoverArtCandidate(
                artworkUrl = resolved,
                title = label,
                artist = hostLabel,
                album = "",
                source = "Website"
            )
        }

        // 1. OpenGraph & Twitter card hero photos first (highest quality)
        val metaRegex = Regex(
            """<meta[^>]+(?:property|name)\s*=\s*["'](?:og:image|og:image:secure_url|twitter:image|twitter:image:src)["'][^>]+content\s*=\s*["']([^"']+)["']|<meta[^>]+content\s*=\s*["']([^"']+)["'][^>]+(?:property|name)\s*=\s*["'](?:og:image|og:image:secure_url|twitter:image|twitter:image:src)["']""",
            RegexOption.IGNORE_CASE
        )
        for (m in metaRegex.findAll(html)) {
            val u = m.groupValues[1].ifBlank { m.groupValues[2] }
            tryAdd(u, "Featured photo")
        }

        // 2. Standard <img src / data-src / data-original> elements
        val imgRegex = Regex(
            """<img[^>]+(?:data-original|data-src|src)\s*=\s*["']([^"']+)["']""",
            RegexOption.IGNORE_CASE
        )
        for (m in imgRegex.findAll(html)) {
            tryAdd(m.groupValues[1], "Page photo")
        }

        return out
    }

    /**
     * Fetches any website URL and extracts selectable photos from that page.
     */
    suspend fun fetchImagesFromWebsite(pageUrl: String, limit: Int = 18): List<CoverArtCandidate> =
        withContext(Dispatchers.IO) {
            val trimmed = pageUrl.trim()
            if (!InputSanitizer.isSafePublicHttpsUrl(trimmed)) return@withContext emptyList()
            val html = fetchText(
                url = trimmed,
                accept = "text/html,application/xhtml+xml,*/*;q=0.8",
                userAgent = BROWSER_UA,
                maxBytes = 2 * 1024 * 1024
            ) ?: return@withContext emptyList()
            extractImagesFromHtml(html, trimmed, limit)
        }

    private fun resolveAgainstBase(rawUrl: String, baseUrl: String): String? {
        val clean = rawUrl.trim().replace("&amp;", "&")
        if (clean.isBlank() || clean.startsWith("data:") || clean.startsWith("javascript:")) return null
        val resolved = runCatching { URL(URL(baseUrl), clean).toString() }.getOrNull() ?: return null
        return resolved.replaceFirst("http://", "https://")
    }

    private fun isUsableWebPhotoUrl(url: String): Boolean {
        if (!InputSanitizer.isSafePublicHttpsUrl(url)) return false
        val lower = url.lowercase()
        if (lower.endsWith(".svg") || lower.contains(".svg?")) return false
        if (lower.contains("favicon") || lower.contains("spacer.") || lower.contains("1x1.") || lower.contains("sprite")) {
            return false
        }
        return true
    }

    private fun extractHostLabel(url: String): String =
        runCatching { URL(url).host.removePrefix("www.") }.getOrDefault("web")

    /**
     * Searches across music catalogs (iTunes with `explicit=Yes`, Deezer, MusicBrainz) AND
     * unfiltered web image search (every website) in parallel so users can find both exact album art
     * and any particular photo on the internet.
     */
    suspend fun searchCovers(
        query: String,
        limit: Int = 60,
        includeWebImages: Boolean = true,
        page: Int = 0,
        rawWebFirst: Boolean = false
    ): List<CoverArtCandidate> =
        withContext(Dispatchers.IO) {
            val clean = InputSanitizer.sanitizeSearchQuery(query, maxLength = 120)
            if (clean.length < 2) return@withContext emptyList()
            val safeLimit = limit.coerceIn(1, 120)

            // Pagination pages (page >= 1) fetch fresh raw web images directly
            if (page > 0) {
                return@withContext if (includeWebImages) {
                    searchWebImages(clean, limit = safeLimit, page = page)
                } else {
                    emptyList()
                }
            }

            val combined = ArrayList<CoverArtCandidate>()
            val seenUrls = HashSet<String>()

            fun appendUnique(items: List<CoverArtCandidate>) {
                for (item in items) {
                    if (seenUrls.add(item.artworkUrl)) {
                        combined += item
                    }
                }
            }

            if (includeWebImages) {
                val (web, itunes, deezer) = coroutineScope {
                    val webDeferred = async { searchWebImages(clean, limit = safeLimit, page = 0) }
                    val itunesDeferred = async { searchItunesCovers(clean, limit = 16) }
                    val deezerDeferred = async { searchDeezerCovers(clean, limit = 16) }
                    Triple(webDeferred.await(), itunesDeferred.await(), deezerDeferred.await())
                }
                if (rawWebFirst) {
                    // Raw exact web search results first, music catalog appended after
                    appendUnique(web)
                    appendUnique(itunes)
                    appendUnique(deezer)
                } else {
                    // Interleave web photos + music catalog covers
                    val maxLen = maxOf(web.size, itunes.size, deezer.size)
                    for (i in 0 until maxLen) {
                        if (i < web.size) appendUnique(listOf(web[i]))
                        if (i < itunes.size) appendUnique(listOf(itunes[i]))
                        if (i < deezer.size) appendUnique(listOf(deezer[i]))
                    }
                }
            } else {
                appendUnique(searchItunesCovers(clean, limit = safeLimit))
                appendUnique(searchDeezerCovers(clean, limit = safeLimit))
                if (combined.size < 3) {
                    appendUnique(searchMusicBrainzCovers(clean, limit = 4))
                }
            }
            combined.take(safeLimit)
        }

    /**
     * Fast, memory-safe thumbnail downloader with in-memory LRU caching for scrollable photo grids.
     * Falls back to [fallbackUrl] if [primaryUrl] fails.
     */
    suspend fun downloadPreviewThumbnail(
        primaryUrl: String,
        fallbackUrl: String = "",
        maxDimPx: Int = 360
    ): Bitmap? = withContext(Dispatchers.IO) {
        val key = primaryUrl.ifBlank { fallbackUrl }
        if (key.isBlank()) return@withContext null
        previewThumbCache.get(key)?.let { if (!it.isRecycled) return@withContext it }

        val raw: Bitmap = downloadBitmap(primaryUrl)
            ?: (if (fallbackUrl.isNotBlank() && fallbackUrl != primaryUrl) downloadBitmap(fallbackUrl) else null)
            ?: return@withContext null

        val scaled = if (raw.width > maxDimPx || raw.height > maxDimPx) {
            val ratio = maxDimPx.toFloat() / maxOf(raw.width, raw.height).toFloat()
            val w = (raw.width * ratio).toInt().coerceAtLeast(1)
            val h = (raw.height * ratio).toInt().coerceAtLeast(1)
            runCatching { Bitmap.createScaledBitmap(raw, w, h, true) }.getOrDefault(raw).also {
                if (it !== raw) raw.recycle()
            }
        } else {
            raw
        }
        previewThumbCache.put(key, scaled)
        scaled
    }

    suspend fun downloadBitmap(imageUrl: String): Bitmap? = withContext(Dispatchers.IO) {
        if (!InputSanitizer.isSafePublicHttpsUrl(imageUrl)) return@withContext null
        runCatching {
            val origin = runCatching {
                val u = URL(imageUrl)
                "${u.protocol}://${u.host}/"
            }.getOrNull()
            val headers = buildMap {
                put("User-Agent", BROWSER_UA)
                put("Accept", "image/avif,image/webp,image/apng,image/*,*/*;q=0.8")
                if (!origin.isNullOrBlank()) put("Referer", origin)
            }
            val conn = InputSanitizer.openSafePublicHttpsConnection(
                rawUrl = imageUrl,
                allowHttpStream = false,
                maxRedirects = 3,
                connectTimeoutMs = CONNECT_TIMEOUT_MS,
                readTimeoutMs = READ_TIMEOUT_MS,
                headers = headers
            )
            try {
                if (conn.responseCode !in 200..299) return@runCatching null
                val bytes = java.io.ByteArrayOutputStream()
                conn.inputStream.use { stream ->
                    InputSanitizer.copyBounded(stream, bytes, maxBytes = 12L * 1024L * 1024L)
                }
                val rawBytes = bytes.toByteArray()
                if (rawBytes.isEmpty()) return@runCatching null
                // Two-pass bounded decode to block decompression-bomb OOM crashes
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0 ||
                    bounds.outWidth > 12_000 || bounds.outHeight > 12_000
                ) {
                    return@runCatching null
                }
                var sample = 1
                while ((bounds.outWidth / sample) > MAX_CUSTOM_COVER_PX * 2 ||
                    (bounds.outHeight / sample) > MAX_CUSTOM_COVER_PX * 2
                ) {
                    sample *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
                BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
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

    fun playlistCoverFile(context: Context, playlistId: Long): File {
        val dir = File(context.filesDir, "custom_covers").apply { if (!exists()) mkdirs() }
        return File(dir, "playlist_$playlistId.jpg")
    }

    fun albumCoverFile(context: Context, albumId: Long): File {
        val dir = File(context.filesDir, "custom_covers").apply { if (!exists()) mkdirs() }
        return File(dir, "album_$albumId.jpg")
    }

    fun hasCustomCover(context: Context, trackId: Long): Boolean {
        val f = customCoverFile(context, trackId)
        return f.exists() && f.length() > 0L
    }

    fun hasCustomPlaylistCover(context: Context, playlistId: Long): Boolean {
        val f = playlistCoverFile(context, playlistId)
        return f.exists() && f.length() > 0L
    }

    fun hasCustomAlbumCover(context: Context, albumId: Long): Boolean {
        if (albumId == 0L) return false
        val f = albumCoverFile(context, albumId)
        return f.exists() && f.length() > 0L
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

    fun loadSavedPlaylistCover(context: Context, playlistId: Long): Bitmap? {
        val custom = playlistCoverFile(context, playlistId)
        if (custom.exists() && custom.length() > 0L) {
            return runCatching { BitmapFactory.decodeFile(custom.absolutePath) }.getOrNull()
        }
        return null
    }

    fun loadSavedAlbumCover(context: Context, albumId: Long): Bitmap? {
        if (albumId == 0L) return null
        val custom = albumCoverFile(context, albumId)
        if (custom.exists() && custom.length() > 0L) {
            return runCatching { BitmapFactory.decodeFile(custom.absolutePath) }.getOrNull()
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

    suspend fun saveCustomCoverFromUri(context: Context, trackId: Long, uri: Uri): Bitmap? =
        withContext(Dispatchers.IO) {
            val bmp = decodeScaledBitmapFromUri(context, uri, MAX_CUSTOM_COVER_PX) ?: return@withContext null
            val target = customCoverFile(context, trackId)
            runCatching {
                FileOutputStream(target).use { out ->
                    bmp.compress(Bitmap.CompressFormat.JPEG, 92, out)
                }
            }
            bmp
        }

    fun clearCustomCover(context: Context, trackId: Long): Boolean {
        val target = customCoverFile(context, trackId)
        return if (target.exists()) target.delete() else false
    }

    suspend fun saveCustomPlaylistCoverFromUri(context: Context, playlistId: Long, uri: Uri): Bitmap? =
        withContext(Dispatchers.IO) {
            val bmp = decodeScaledBitmapFromUri(context, uri, MAX_CUSTOM_COVER_PX) ?: return@withContext null
            val target = playlistCoverFile(context, playlistId)
            runCatching {
                FileOutputStream(target).use { out ->
                    bmp.compress(Bitmap.CompressFormat.JPEG, 92, out)
                }
            }
            bmp
        }

    suspend fun saveCustomPlaylistCover(context: Context, playlistId: Long, imageUrl: String): Bitmap? =
        withContext(Dispatchers.IO) {
            val bmp = downloadBitmap(imageUrl) ?: return@withContext null
            val target = playlistCoverFile(context, playlistId)
            runCatching {
                FileOutputStream(target).use { out ->
                    bmp.compress(Bitmap.CompressFormat.JPEG, 92, out)
                }
            }
            bmp
        }

    fun clearCustomPlaylistCover(context: Context, playlistId: Long): Boolean {
        val target = playlistCoverFile(context, playlistId)
        return if (target.exists()) target.delete() else false
    }

    suspend fun saveCustomAlbumCover(context: Context, albumId: Long, imageUrl: String): Bitmap? =
        withContext(Dispatchers.IO) {
            if (albumId == 0L) return@withContext null
            val bmp = downloadBitmap(imageUrl) ?: return@withContext null
            val target = albumCoverFile(context, albumId)
            runCatching {
                FileOutputStream(target).use { out ->
                    bmp.compress(Bitmap.CompressFormat.JPEG, 92, out)
                }
            }
            bmp
        }

    suspend fun saveCustomAlbumCoverFromUri(context: Context, albumId: Long, uri: Uri): Bitmap? =
        withContext(Dispatchers.IO) {
            if (albumId == 0L) return@withContext null
            val bmp = decodeScaledBitmapFromUri(context, uri, MAX_CUSTOM_COVER_PX) ?: return@withContext null
            val target = albumCoverFile(context, albumId)
            runCatching {
                FileOutputStream(target).use { out ->
                    bmp.compress(Bitmap.CompressFormat.JPEG, 92, out)
                }
            }
            bmp
        }

    fun clearCustomAlbumCover(context: Context, albumId: Long): Boolean {
        if (albumId == 0L) return false
        val target = albumCoverFile(context, albumId)
        return if (target.exists()) target.delete() else false
    }

    private fun decodeScaledBitmapFromUri(context: Context, uri: Uri, maxDimPx: Int): Bitmap? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            val rawW = bounds.outWidth
            val rawH = bounds.outHeight
            if (rawW <= 0 || rawH <= 0) return@runCatching null
            var sample = 1
            while ((rawW / sample) > maxDimPx * 2 || (rawH / sample) > maxDimPx * 2) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            } ?: return@runCatching null

            val maxSide = maxOf(decoded.width, decoded.height)
            if (maxSide <= maxDimPx) return@runCatching decoded
            val scale = maxDimPx.toFloat() / maxSide.toFloat()
            val targetW = (decoded.width * scale).toInt().coerceAtLeast(1)
            val targetH = (decoded.height * scale).toInt().coerceAtLeast(1)
            val scaled = Bitmap.createScaledBitmap(decoded, targetW, targetH, true)
            if (scaled !== decoded) decoded.recycle()
            scaled
        }.getOrNull()
    }

    /**
     * Checks whether a track already has local artwork (custom cover, cached auto-cover,
     * embedded audio file picture, or MediaStore thumbnail).
     */
    fun hasAnyLocalArtwork(context: Context, track: Track): Boolean {
        if (hasCustomCover(context, track.id)) return true
        val cached = autoCoverCacheFile(context, track.id)
        if (cached.exists() && cached.length() > 0L) return true
        if (!track.contentUri.isNullOrBlank() && track.contentUri.startsWith("content://")) {
            val hasEmbedded = runCatching {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(context, Uri.parse(track.contentUri))
                    val pic = retriever.embeddedPicture
                    pic != null && pic.isNotEmpty()
                } finally {
                    runCatching { retriever.release() }
                }
            }.getOrDefault(false)
            if (hasEmbedded) return true

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val hasThumb = runCatching {
                    context.contentResolver.loadThumbnail(Uri.parse(track.contentUri), Size(128, 128), null) != null
                }.getOrDefault(false)
                if (hasThumb) return true
            }
        }
        val artUri = track.artworkUri
        if (!artUri.isNullOrBlank()) {
            val opened = runCatching {
                context.contentResolver.openInputStream(Uri.parse(artUri))?.use { it.read() != -1 } ?: false
            }.getOrDefault(false)
            if (opened) return true
        }
        return false
    }

    /**
     * Automatically fetches and caches the most accurate album cover from iTunes, Deezer,
     * or MusicBrainz + Cover Art Archive for a track missing artwork.
     */
    suspend fun autoFetchAndCacheCover(
        context: Context,
        trackId: Long,
        title: String,
        artist: String,
        album: String = "",
        durationMs: Long = 0L,
        forceRefresh: Boolean = false
    ): Bitmap? = withContext(Dispatchers.IO) {
        if (!forceRefresh) {
            loadSavedCover(context, trackId)?.let { return@withContext it }
        }

        val query = buildCleanSearchQuery(title, artist)
        if (query.length < 3) return@withContext null
        if (!forceRefresh && query in failedLookups) return@withContext null
        if (!forceRefresh && !NetworkRateLimiter.allowRequest("cover_autofetch", minIntervalMs = 220L)) {
            return@withContext null
        }

        val candidates = searchCovers(query, limit = 10, includeWebImages = false)
        val ranked = rankCandidatesForTrack(
            candidates = candidates,
            title = title,
            artist = artist,
            album = album,
            durationMs = durationMs
        )

        val qualifying = ranked.filter { it.second >= MIN_AUTO_MATCH_SCORE }
        val orderedToTry = if (qualifying.isNotEmpty()) {
            qualifying.map { it.first }
        } else if (isUnknownMetadata(artist) && ranked.isNotEmpty() && ranked.first().second >= 0.30f) {
            listOf(ranked.first().first)
        } else {
            emptyList()
        }

        if (orderedToTry.isEmpty()) {
            if (!forceRefresh) failedLookups.add(query)
            return@withContext null
        }

        var bmp: Bitmap? = null
        for (candidate in orderedToTry.take(3)) {
            val downloaded = downloadBitmap(candidate.artworkUrl)
            if (downloaded != null && downloaded.width > 0 && downloaded.height > 0) {
                bmp = downloaded
                break
            }
        }
        if (bmp == null) {
            if (!forceRefresh) failedLookups.add(query)
            return@withContext null
        }

        val cacheFile = autoCoverCacheFile(context, trackId)
        runCatching {
            FileOutputStream(cacheFile).use { out ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 90, out)
            }
        }
        failedLookups.remove(query)
        bmp
    }

    /**
     * Scans a list of tracks, identifies all songs missing cover art, and automatically fetches
     * accurate album art for each one with live progress callbacks.
     */
    suspend fun batchAutoFetchMissingCovers(
        context: Context,
        tracks: List<Track>,
        onTrackUpdated: (Track) -> Unit = {},
        onProgress: (completed: Int, total: Int, updated: Int, currentTitle: String) -> Unit = { _, _, _, _ -> }
    ): BatchCoverFetchResult = withContext(Dispatchers.IO) {
        val eligible = tracks.filter { track ->
            val isLiveRadio = track.album.equals("Live Radio", ignoreCase = true) ||
                track.folderName.equals("Live Radio", ignoreCase = true)
            !isLiveRadio
        }
        val missing = eligible.filter { !hasAnyLocalArtwork(context, it) }
        val skipped = eligible.size - missing.size
        if (missing.isEmpty()) {
            return@withContext BatchCoverFetchResult(
                scanned = eligible.size,
                missingFound = 0,
                updated = 0,
                skippedAlreadyHaveArt = skipped
            )
        }

        var updatedCount = 0
        missing.forEachIndexed { idx, track ->
            onProgress(idx, missing.size, updatedCount, track.title)
            val fetched = autoFetchAndCacheCover(
                context = context,
                trackId = track.id,
                title = track.title,
                artist = track.artist,
                album = track.album,
                durationMs = track.durationMs,
                forceRefresh = true
            )
            if (fetched != null) {
                updatedCount++
                onTrackUpdated(track)
            }
            onProgress(idx + 1, missing.size, updatedCount, track.title)
        }

        BatchCoverFetchResult(
            scanned = eligible.size,
            missingFound = missing.size,
            updated = updatedCount,
            skippedAlreadyHaveArt = skipped
        )
    }
}
