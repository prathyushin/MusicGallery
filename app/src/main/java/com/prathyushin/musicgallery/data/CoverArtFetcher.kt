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
    val durationMs: Long = 0L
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
    private val failedLookups = ConcurrentHashMap.newKeySet<String>()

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

    private fun fetchJson(url: String, userAgent: String = "MusicGallery/6.0"): String? {
        return runCatching {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                requestMethod = "GET"
                instanceFollowRedirects = true
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", userAgent)
            }
            try {
                if (conn.responseCode !in 200..299) return@runCatching null
                conn.inputStream.use { InputSanitizer.readBoundedUtf8(it, maxBytes = 1 * 1024 * 1024) }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    suspend fun searchItunesCovers(query: String, limit: Int = 8): List<CoverArtCandidate> =
        withContext(Dispatchers.IO) {
            val clean = InputSanitizer.sanitizeSearchQuery(query, maxLength = 100)
            if (clean.length < 2) return@withContext emptyList()
            val encoded = URLEncoder.encode(clean, "UTF-8")
            val url = "https://itunes.apple.com/search?term=$encoded&media=music&entity=song&limit=${limit.coerceIn(1, 12)}"
            val body = fetchJson(url) ?: return@withContext emptyList()
            parseItunesSearchJson(body)
        }

    suspend fun searchDeezerCovers(query: String, limit: Int = 8): List<CoverArtCandidate> =
        withContext(Dispatchers.IO) {
            val clean = InputSanitizer.sanitizeSearchQuery(query, maxLength = 100)
            if (clean.length < 2) return@withContext emptyList()
            val encoded = URLEncoder.encode(clean, "UTF-8")
            val url = "https://api.deezer.com/search?q=$encoded&limit=${limit.coerceIn(1, 12)}"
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
     * Searches iTunes and Deezer (plus MusicBrainz + Cover Art Archive if needed) and deduplicates
     * candidates so users and auto-fetchers always get broad international + indie coverage.
     */
    suspend fun searchCovers(query: String, limit: Int = 8): List<CoverArtCandidate> =
        withContext(Dispatchers.IO) {
            val clean = InputSanitizer.sanitizeSearchQuery(query, maxLength = 100)
            if (clean.length < 2) return@withContext emptyList()

            val combined = ArrayList<CoverArtCandidate>()
            val seenUrls = HashSet<String>()

            fun appendUnique(items: List<CoverArtCandidate>) {
                for (item in items) {
                    if (seenUrls.add(item.artworkUrl)) {
                        combined += item
                    }
                }
            }

            appendUnique(searchItunesCovers(clean, limit = limit))
            appendUnique(searchDeezerCovers(clean, limit = limit))
            if (combined.size < 3) {
                appendUnique(searchMusicBrainzCovers(clean, limit = 4))
            }
            combined.take(limit.coerceIn(1, 16))
        }

    suspend fun downloadBitmap(imageUrl: String): Bitmap? = withContext(Dispatchers.IO) {
        if (!InputSanitizer.isSafePublicHttpsUrl(imageUrl)) return@withContext null
        runCatching {
            val conn = (URL(imageUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                requestMethod = "GET"
                instanceFollowRedirects = true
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

        val candidates = searchCovers(query, limit = 10)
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
