package com.prathyushin.musicgallery.data

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.prathyushin.musicgallery.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

enum class OpenMusicCategory(
    val label: String,
    val queryTerm: String,
    val subtitle: String
) {
    HI_RES_FLAC(
        label = "Lossless FLAC",
        queryTerm = """(format:Flac OR format:"24bit Flac")""",
        subtitle = "High-resolution 16-bit & 24-bit lossless FLAC streams"
    ),
    MALAYALAM(
        label = "Malayalam",
        queryTerm = "(malayalam OR kerala OR melody OR indie)",
        subtitle = "Open Malayalam songs, melodies & classics"
    ),
    HINDI(
        label = "Hindi",
        queryTerm = "(hindi OR bollywood OR ghazal OR hindustani)",
        subtitle = "Open Hindi songs, ghazals & classics"
    ),
    TAMIL(
        label = "Tamil",
        queryTerm = "(tamil OR carnatic OR kollywood OR folk)",
        subtitle = "Open Tamil songs & vocal recordings"
    ),
    HIP_HOP(
        label = "Hip Hop",
        queryTerm = "(hiphop OR rap OR boom-bap OR beats)",
        subtitle = "Independent open-license Hip Hop & Rap"
    ),
    JAZZ(
        label = "Jazz",
        queryTerm = "(jazz OR swing OR bebop OR saxophone)",
        subtitle = "Open Jazz standards, live sets & grooves"
    ),
    POP_VOCAL(
        label = "Pop & Indie",
        queryTerm = "(pop OR indie OR vocal OR singer OR rock)",
        subtitle = "Independent vocal songs, indie & pop"
    ),
    FREE_MUSIC_ARCHIVE(
        label = "Free Music Archive",
        queryTerm = "collection:freemusicarchive",
        subtitle = "Independent Creative Commons tracks from Free Music Archive"
    ),
    SHORT_BEATS(
        label = "Short Beats",
        queryTerm = "(beats OR loop OR instrumental OR short)",
        subtitle = "Short open-license beats, loops & instrumentals"
    ),
    LOFI_CHILL(
        label = "Lo-Fi & Chill",
        queryTerm = "(lofi OR chillhop OR chill OR downtempo)",
        subtitle = "Warm study & late-night Creative Commons beats"
    ),
    AMBIENT_FOCUS(
        label = "Ambient",
        queryTerm = "(ambient OR drone OR meditation OR soundscape)",
        subtitle = "Deep atmospheric & focus soundscapes"
    ),
    ELECTRONIC(
        label = "Electronic",
        queryTerm = "(electronic OR synthwave OR chiptune OR techno)",
        subtitle = "Netlabel synth, electronic & chiptune tracks"
    ),
    ACOUSTIC(
        label = "Acoustic",
        queryTerm = "(acoustic OR folk OR guitar OR indie)",
        subtitle = "Free acoustic, indie & folk recordings"
    ),
    CLASSICAL(
        label = "Classical",
        queryTerm = "(classical OR piano OR violin OR orchestra)",
        subtitle = "Public domain & CC classical performances"
    ),
    CARNATIC_CLASSICAL(
        label = "Carnatic",
        queryTerm = "(carnatic OR raga OR veena OR mridangam OR instrumental)",
        subtitle = "Public Domain & CC Carnatic classical recordings"
    ),
    HINDUSTANI_CLASSICAL(
        label = "Hindustani",
        queryTerm = "(hindustani OR sitar OR tabla OR sarod OR khayal)",
        subtitle = "Public Domain & CC Hindustani classical recordings"
    ),
    LIVE_CONCERTS(
        label = "Live Concerts",
        queryTerm = "collection:etree",
        subtitle = "250,000+ free full-length live concerts from Live Music Archive"
    ),
    VINTAGE_78RPM(
        label = "Vintage 78s",
        queryTerm = "collection:78rpm",
        subtitle = "400,000+ digitized public-domain vintage recordings"
    )
}

data class OpenMusicItem(
    val identifier: String,
    val title: String,
    val creator: String,
    val licenseBadge: String,
    val licenseUrl: String,
    val artworkUrl: String,
    val downloads: Long = 0L
)

data class ResolvedAudioFile(
    val fileName: String,
    val streamUrl: String,
    val durationMs: Long
)

data class ResolvedAlbumAudioFile(
    val fileName: String,
    val title: String,
    val artist: String,
    val trackNumber: Int,
    val streamUrl: String,
    val durationMs: Long,
    val formatBadge: String,
    val isOriginalSource: Boolean
)

/**
 * 100% legal, zero-API-key, ad-free Open-Source & Creative Commons music catalog
 * powered by Internet Archive's open audio & netlabel collections (CC0 / CC-BY / Public Domain).
 */
object OpenMusicCatalog {
    private const val SEARCH_ENDPOINT = "https://archive.org/advancedsearch.php"
    private const val METADATA_ENDPOINT = "https://archive.org/metadata"
    private const val DOWNLOAD_ENDPOINT = "https://archive.org/download"
    private const val IMAGE_ENDPOINT = "https://archive.org/services/img"
    private val USER_AGENT get() = com.prathyushin.musicgallery.AppVersion.USER_AGENT
    private const val TIMEOUT_MS = 4_500
    private const val CACHE_TTL_MS = 10 * 60 * 1000L
    private val catalogCache = ConcurrentHashMap<String, Pair<Long, List<OpenMusicItem>>>()
    private val resolvedTrackCache = ConcurrentHashMap<String, Track>()

    internal fun buildCatalogQuery(
        category: OpenMusicCategory,
        userQuery: String = ""
    ): String {
        val cleanQuery = userQuery.trim()
            .replace(Regex("[^A-Za-z0-9\\s\\-]"), " ")
            .trim()
        val collections = when (category) {
            OpenMusicCategory.FREE_MUSIC_ARCHIVE -> "collection:freemusicarchive"
            OpenMusicCategory.LIVE_CONCERTS -> "collection:etree"
            OpenMusicCategory.VINTAGE_78RPM -> "collection:78rpm"
            else -> "(collection:freemusicarchive OR collection:netlabels OR collection:audio_music OR collection:opensource_audio OR collection:etree)"
        }
        val licenseClause = if (category == OpenMusicCategory.LIVE_CONCERTS || category == OpenMusicCategory.VINTAGE_78RPM) {
            ""
        } else {
            " AND (licenseurl:*creativecommons* OR licenseurl:*publicdomain*)"
        }
        val formatClause = if (category == OpenMusicCategory.HI_RES_FLAC) {
            """(format:"24bit Flac" OR format:Flac)"""
        } else {
            "format:MP3"
        }
        val base = "mediatype:audio AND $collections AND $formatClause$licenseClause"
        return when {
            cleanQuery.isNotEmpty() -> "$base AND (title:($cleanQuery) OR creator:($cleanQuery) OR subject:($cleanQuery))"
            category == OpenMusicCategory.FREE_MUSIC_ARCHIVE ||
                category == OpenMusicCategory.LIVE_CONCERTS ||
                category == OpenMusicCategory.VINTAGE_78RPM -> base
            else -> "$base AND ${category.queryTerm}"
        }
    }

    suspend fun fetchCatalog(
        category: OpenMusicCategory = OpenMusicCategory.POP_VOCAL,
        userQuery: String = "",
        limit: Int = 20,
        page: Int = 1
    ): Result<List<OpenMusicItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val safePage = page.coerceAtLeast(1)
            val cacheKey = "${category.name}|${userQuery.trim().lowercase()}|$limit|$safePage"
            val now = System.currentTimeMillis()
            catalogCache[cacheKey]?.let { (ts, cached) ->
                if (now - ts < CACHE_TTL_MS && cached.isNotEmpty()) return@runCatching cached
            }
            val fullQuery = buildCatalogQuery(category, userQuery)

            val urlStr = "$SEARCH_ENDPOINT?q=${urlEncode(fullQuery)}" +
                "&fl[]=identifier&fl[]=title&fl[]=creator&fl[]=licenseurl&fl[]=downloads" +
                "&sort[]=downloads+desc&rows=${limit.coerceIn(5, 40)}&page=$safePage&output=json"

            val body = httpGetString(urlStr)
            parseSearchResponse(body).also { parsed ->
                if (parsed.isNotEmpty()) catalogCache[cacheKey] = now to parsed
            }
        }
    }

    suspend fun resolveFirstPlayableUrl(identifier: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            val metaUrl = "$METADATA_ENDPOINT/${urlEncodePathSegment(identifier)}/files"
            val body = httpGetString(metaUrl)
            selectBestAudioFile(identifier, body)?.streamUrl
        }.getOrNull()
    }

    suspend fun resolvePlayableTrack(item: OpenMusicItem): Result<Track> = withContext(Dispatchers.IO) {
        resolvedTrackCache[item.identifier]?.let { return@withContext Result.success(it) }
        runCatching {
            val metaUrl = "$METADATA_ENDPOINT/${urlEncodePathSegment(item.identifier)}/files"
            val body = httpGetString(metaUrl)
            val resolved = selectBestAudioFile(item.identifier, body)
                ?: error("No playable MP3 stream found for '${item.title}'")
            if (resolved.durationMs in 1L until StreamingQualityFilter.MIN_STREAMING_SONG_MS) {
                error("Skipped short audio clip under 60 seconds")
            }
            toStreamTrack(item, resolved).also { track ->
                resolvedTrackCache[item.identifier] = track
            }
        }
    }

    /**
     * Resolves ALL eligible full-length tracks from a multi-track Internet Archive or
     * Free Music Archive album / soundtrack release (deduplicating format derivatives).
     */
    suspend fun resolveAllAlbumTracks(
        item: OpenMusicItem,
        preferLossless: Boolean = true
    ): Result<List<Track>> = withContext(Dispatchers.IO) {
        runCatching {
            val metaUrl = "$METADATA_ENDPOINT/${urlEncodePathSegment(item.identifier)}/files"
            val body = httpGetString(metaUrl)
            val files = selectAllAlbumAudioFiles(
                identifier = item.identifier,
                metadataFilesJson = body,
                fallbackArtist = item.creator,
                preferLossless = preferLossless
            )
            files.mapIndexed { index, file ->
                Track(
                    id = deterministicStreamId("${item.identifier}::${file.fileName}"),
                    title = file.title,
                    artist = file.artist.ifBlank { item.creator },
                    album = item.title,
                    durationMs = file.durationMs.takeIf { it > 0L } ?: 180_000L,
                    artworkUri = item.artworkUrl,
                    contentUri = file.streamUrl,
                    albumId = deterministicStreamId("album::${item.identifier}"),
                    folderPath = "Open Album (${item.licenseBadge})",
                    folderName = "Internet Archive",
                    filePath = file.streamUrl,
                    trackNumber = file.trackNumber.takeIf { it > 0 } ?: (index + 1),
                    stableTrackKey = "open:archive:${item.identifier}:${index + 1}"
                )
            }
        }
    }

    suspend fun downloadTrackOffline(context: Context, track: Track): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val rawStreamUrl = track.contentUri?.trim().orEmpty()
            val streamUrl = DownloadSecurityGuard.validateMusicDownloadUrl(rawStreamUrl).getOrThrow()
            if (!DownloadSecurityGuard.isPermittedOpenLicense(track.album)) {
                throw SecurityException("Blocked: track license does not permit offline download")
            }
            DownloadSecurityGuard.acquireDownloadSlot(context).getOrThrow()

            val safeTitle = track.title.replace(Regex("[^A-Za-z0-9_\\- ]"), "").trim().ifBlank { "OpenMusicTrack" }
            val fileName = "${safeTitle.take(64)}.mp3"
            val stagingFile = File(context.cacheDir, "mg_dl_${System.currentTimeMillis()}_${abs(fileName.hashCode())}.part")

            try {
                val conn = InputSanitizer.openSafePublicHttpsConnection(
                    rawUrl = streamUrl,
                    allowHttpStream = false,
                    connectTimeoutMs = TIMEOUT_MS,
                    readTimeoutMs = 25_000,
                    headers = mapOf("User-Agent" to USER_AGENT)
                )
                val bytesWritten: Long = try {
                    if (conn.responseCode !in 200..299) {
                        error("HTTP ${conn.responseCode} downloading track")
                    }
                    // Re-verify final redirected host is still an authorized legal open-catalog host
                    DownloadSecurityGuard.validateMusicDownloadUrl(conn.url.toString()).getOrThrow()
                    DownloadSecurityGuard.validateAudioContentType(conn.contentType).getOrThrow()

                    // Stream to private staging file with upfront magic-byte & size cap security scan
                    stagingFile.outputStream().use { stagingOut ->
                        conn.inputStream.use { input ->
                            DownloadSecurityGuard.copyVerifiedAudioStream(
                                input = input,
                                output = stagingOut,
                                maxBytes = DownloadSecurityGuard.MAX_TRACK_BYTES
                            )
                        }
                    }
                } finally {
                    conn.disconnect()
                }

                // Commit verified audio file atomically into MediaStore / Music/MusicGallery
                val resultMessage = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
                        put(MediaStore.Audio.Media.MIME_TYPE, mimeTypeForFilename(fileName))
                        put(MediaStore.Audio.Media.TITLE, track.title)
                        put(MediaStore.Audio.Media.ARTIST, track.artist)
                        put(MediaStore.Audio.Media.ALBUM, track.album)
                        put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/MusicGallery")
                        put(MediaStore.Audio.Media.IS_PENDING, 1)
                    }
                    val resolver = context.contentResolver
                    val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
                        ?: error("Unable to create MusicGallery download entry")
                    try {
                        resolver.openOutputStream(uri)?.use { out ->
                            stagingFile.inputStream().use { verifiedIn -> verifiedIn.copyTo(out) }
                        } ?: error("Unable to open output stream")
                        values.clear()
                        values.put(MediaStore.Audio.Media.IS_PENDING, 0)
                        resolver.update(uri, values, null, null)
                        "Saved '$fileName' to Music/MusicGallery"
                    } catch (e: Throwable) {
                        runCatching { resolver.delete(uri, null, null) }
                        throw e
                    }
                } else {
                    @Suppress("DEPRECATION")
                    val dir = File(
                        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC),
                        "MusicGallery"
                    )
                    if (!dir.exists()) dir.mkdirs()
                    val outFile = File(dir, fileName)
                    stagingFile.copyTo(outFile, overwrite = true)
                    "Saved '${outFile.name}' to Music/MusicGallery"
                }

                DownloadSecurityGuard.recordDownloadSuccess(context, bytesWritten)
                resultMessage
            } finally {
                if (stagingFile.exists()) runCatching { stagingFile.delete() }
                DownloadSecurityGuard.releaseDownloadSlot()
            }
        }
    }

    fun parseSearchResponse(json: String): List<OpenMusicItem> {
        val root = runCatching { JSONObject(json) }.getOrNull() ?: return emptyList()
        val response = root.optJSONObject("response") ?: return emptyList()
        val docs = response.optJSONArray("docs") ?: return emptyList()
        val items = mutableListOf<OpenMusicItem>()
        for (i in 0 until docs.length()) {
            val doc = docs.optJSONObject(i) ?: continue
            val id = doc.optString("identifier").trim()
            if (id.isBlank()) continue
            val title = extractStringOrFirst(doc, "title").ifBlank { id }
            val creator = extractStringOrFirst(doc, "creator").ifBlank { "Open Music Artist" }
            if (StreamingQualityFilter.containsReligiousContent(title, creator) ||
                StreamingQualityFilter.isNonSongClip(title)
            ) continue
            val licenseUrl = extractStringOrFirst(doc, "licenseurl")
            val downloads = doc.optLong("downloads", 0L)
            items += OpenMusicItem(
                identifier = id,
                title = title,
                creator = creator,
                licenseBadge = formatLicenseBadge(licenseUrl),
                licenseUrl = licenseUrl,
                artworkUrl = "$IMAGE_ENDPOINT/$id",
                downloads = downloads
            )
        }
        return items
    }

    private val SUPPORTED_AUDIO_EXTENSIONS = setOf(
        ".flac", ".wav", ".alac", ".aiff", ".aif",
        ".opus", ".m4a", ".mp4", ".aac", ".ogg",
        ".mp3", ".webm", ".wma"
    )

    fun isSupportedAudioFilename(fileName: String): Boolean {
        val lower = fileName.lowercase()
        return SUPPORTED_AUDIO_EXTENSIONS.any { lower.endsWith(it) }
    }

    fun mimeTypeForFilename(fileName: String): String {
        val lower = fileName.lowercase()
        return when {
            lower.endsWith(".flac") -> "audio/flac"
            lower.endsWith(".wav") -> "audio/wav"
            lower.endsWith(".m4a") || lower.endsWith(".alac") || lower.endsWith(".mp4") -> "audio/mp4"
            lower.endsWith(".aac") -> "audio/aac"
            lower.endsWith(".opus") -> "audio/opus"
            lower.endsWith(".ogg") -> "audio/ogg"
            lower.endsWith(".aiff") || lower.endsWith(".aif") -> "audio/aiff"
            lower.endsWith(".webm") -> "audio/webm"
            lower.endsWith(".wma") -> "audio/x-ms-wma"
            else -> "audio/mpeg"
        }
    }

    fun selectBestAudioFile(
        identifier: String,
        metadataFilesJson: String,
        preferLossless: Boolean = true
    ): ResolvedAudioFile? {
        val root = runCatching { JSONObject(metadataFilesJson) }.getOrNull() ?: return null
        val files = root.optJSONArray("result") ?: return null
        var fallback: ResolvedAudioFile? = null
        var bestShortOrStandard: ResolvedAudioFile? = null
        var bestScore = Int.MIN_VALUE

        for (i in 0 until files.length()) {
            val f = files.optJSONObject(i) ?: continue
            val name = f.optString("name").trim()
            if (name.isBlank()) continue
            val lower = name.lowercase()
            if (!isSupportedAudioFilename(lower)) continue
            if (lower.contains("_vbr") && lower.endsWith(".m3u")) continue

            val durationSec = parseDurationSeconds(f.optString("length"))
            val durationMs = (durationSec * 1000.0).toLong().coerceAtLeast(0L)
            val streamUrl = "$DOWNLOAD_ENDPOINT/${urlEncodePathSegment(identifier)}/${encodeRelativePath(name)}"
            if (durationMs in 1L until LibraryAudioFilter.MIN_TRACK_DURATION_MS) continue
            val candidate = ResolvedAudioFile(name, streamUrl, durationMs)
            if (fallback == null) fallback = candidate

            var score = 0
            if (preferLossless) {
                score += when {
                    lower.endsWith(".flac") -> 90
                    lower.endsWith(".alac") -> 80
                    lower.endsWith(".wav") || lower.endsWith(".aiff") || lower.endsWith(".aif") -> 70
                    lower.endsWith(".opus") || lower.endsWith(".m4a") -> 50
                    lower.endsWith(".mp3") -> 40
                    else -> 25
                }
            } else {
                if (lower.endsWith(".mp3")) score += 40
                else if (lower.endsWith(".m4a") || lower.endsWith(".opus")) score += 38
                else if (lower.endsWith(".flac")) score += 30
            }
            if (durationSec in 20.0..480.0) score += 35 // Prefer standard music tracks (20s–8m)
            else if (durationSec in 10.0..900.0) score += 15
            if (f.optString("source").equals("original", ignoreCase = true)) score += 12
            if (lower.contains("24bit") || lower.contains("hi-res") || lower.contains("96khz")) score += 10
            if (lower.contains("64kb")) score -= 15

            if (score > bestScore) {
                bestScore = score
                bestShortOrStandard = candidate
            }
        }
        return bestShortOrStandard ?: fallback
    }

    /**
     * Extracts every full-length (>= 60s) non-religious music track inside a multi-track
     * Internet Archive / Free Music Archive item, deduplicating format derivatives
     * (e.g. keeping FLAC over 64kbps MP3 for the same track stem) and sorting by track number.
     */
    fun selectAllAlbumAudioFiles(
        identifier: String,
        metadataFilesJson: String,
        fallbackArtist: String = "Open Music Artist",
        preferLossless: Boolean = true
    ): List<ResolvedAlbumAudioFile> {
        val root = runCatching { JSONObject(metadataFilesJson) }.getOrNull() ?: return emptyList()
        val files = root.optJSONArray("result") ?: return emptyList()
        val bestByStem = LinkedHashMap<String, Pair<Int, ResolvedAlbumAudioFile>>()

        for (i in 0 until files.length()) {
            val f = files.optJSONObject(i) ?: continue
            val name = f.optString("name").trim()
            if (name.isBlank()) continue
            val lower = name.lowercase()
            if (!isSupportedAudioFilename(lower)) continue
            if (lower.contains("_vbr") && lower.endsWith(".m3u")) continue

            val durationSec = parseDurationSeconds(f.optString("length"))
            val durationMs = (durationSec * 1000.0).toLong().coerceAtLeast(0L)
            if (durationMs > 0L && durationMs < StreamingQualityFilter.MIN_STREAMING_SONG_MS) continue

            val rawTitle = f.optString("title").trim().ifBlank { cleanTitleFromFileName(name) }
            val trackArtist = f.optString("artist").trim()
                .ifBlank { f.optString("creator").trim() }
                .ifBlank { fallbackArtist }
            if (!StreamingQualityFilter.isEligibleStreamingSong(
                    title = rawTitle,
                    artist = trackArtist,
                    album = f.optString("album"),
                    durationMs = durationMs,
                    allowUnknownDuration = durationMs == 0L
                )
            ) continue

            val trackNum = parseTrackNumber(f.optString("track"), name)
            val streamUrl = "$DOWNLOAD_ENDPOINT/${urlEncodePathSegment(identifier)}/${encodeRelativePath(name)}"
            val isOriginal = f.optString("source").equals("original", ignoreCase = true)
            val formatBadge = when {
                lower.endsWith(".flac") -> "FLAC"
                lower.endsWith(".opus") -> "Opus"
                lower.endsWith(".m4a") || lower.endsWith(".aac") -> "AAC"
                lower.endsWith(".ogg") -> "OGG"
                else -> "MP3"
            }

            var qualityScore = when {
                preferLossless && lower.endsWith(".flac") -> 95
                lower.endsWith(".opus") || lower.endsWith(".m4a") -> 75
                lower.endsWith(".mp3") -> 65
                else -> 40
            }
            if (isOriginal) qualityScore += 15
            if (lower.contains("64kb")) qualityScore -= 25

            val stem = name.substringAfterLast('/').substringBeforeLast('.').lowercase()
                .replace(Regex("_vbr$|_64kb$|_128kb$"), "")
            val candidate = ResolvedAlbumAudioFile(
                fileName = name,
                title = rawTitle,
                artist = trackArtist,
                trackNumber = trackNum,
                streamUrl = streamUrl,
                durationMs = durationMs,
                formatBadge = formatBadge,
                isOriginalSource = isOriginal
            )
            val existing = bestByStem[stem]
            if (existing == null || qualityScore > existing.first) {
                bestByStem[stem] = qualityScore to candidate
            }
        }

        return bestByStem.values
            .map { it.second }
            .sortedWith(compareBy<ResolvedAlbumAudioFile> { if (it.trackNumber > 0) it.trackNumber else Int.MAX_VALUE }.thenBy { it.fileName.lowercase() })
    }

    private fun parseTrackNumber(rawTrackField: String, fileName: String): Int {
        val fromField = rawTrackField.trim().substringBefore('/').toIntOrNull()
        if (fromField != null && fromField in 1..200) return fromField
        val base = fileName.substringAfterLast('/')
        val leading = Regex("""^(\d{1,3})[\s._\-]+""").find(base)?.groupValues?.getOrNull(1)?.toIntOrNull()
        return if (leading != null && leading in 1..200) leading else 0
    }

    private fun cleanTitleFromFileName(fileName: String): String {
        val base = fileName.substringAfterLast('/').substringBeforeLast('.')
        return base
            .replace(Regex("""^\d{1,3}[\s._\-]+"""), "")
            .replace('_', ' ')
            .replace(Regex("""\s+"""), " ")
            .trim()
            .ifBlank { base }
    }

    fun toStreamTrack(item: OpenMusicItem, resolved: ResolvedAudioFile): Track {
        return Track(
            id = deterministicStreamId(item.identifier),
            title = item.title,
            artist = item.creator,
            album = "Open Music · ${item.licenseBadge}",
            durationMs = resolved.durationMs.takeIf { it > 0L } ?: 180_000L,
            artworkUri = item.artworkUrl,
            contentUri = resolved.streamUrl,
            albumId = 0L,
            folderPath = "Open Music (${item.licenseBadge})",
            folderName = "Open Music",
            filePath = resolved.streamUrl
        )
    }

    fun deterministicStreamId(identifier: String): Long {
        val positiveHash = abs(identifier.hashCode().toLong()).coerceAtLeast(1L)
        return -(1_000_000_000L + positiveHash)
    }

    fun formatLicenseBadge(licenseUrl: String): String {
        val lower = licenseUrl.lowercase()
        return when {
            "publicdomain/zero" in lower || "cc0" in lower -> "CC0"
            "publicdomain" in lower -> "Public Domain"
            "by-sa" in lower -> "CC-BY-SA"
            "by-nc-sa" in lower -> "CC-BY-NC-SA"
            "by-nc-nd" in lower -> "CC-BY-NC-ND"
            "by-nc" in lower -> "CC-BY-NC"
            "by-nd" in lower -> "CC-BY-ND"
            "licenses/by" in lower -> "CC-BY"
            "creativecommons" in lower -> "Creative Commons"
            else -> "Open License"
        }
    }

    fun parseDurationSeconds(raw: String): Double {
        val clean = raw.trim()
        if (clean.isBlank()) return 0.0
        clean.toDoubleOrNull()?.let { return it.coerceAtLeast(0.0) }
        val parts = clean.split(":").mapNotNull { it.toDoubleOrNull() }
        return when (parts.size) {
            2 -> parts[0] * 60.0 + parts[1]
            3 -> parts[0] * 3600.0 + parts[1] * 60.0 + parts[2]
            else -> 0.0
        }.coerceAtLeast(0.0)
    }

    private fun extractStringOrFirst(obj: JSONObject, key: String): String {
        val arr = obj.optJSONArray(key)
        if (arr != null && arr.length() > 0) {
            return arr.optString(0).trim()
        }
        return obj.optString(key).trim()
    }

    private fun encodeRelativePath(path: String): String {
        return path.split("/").joinToString("/") { seg -> urlEncodePathSegment(seg) }
    }

    private fun urlEncodePathSegment(segment: String): String {
        return URLEncoder.encode(segment, "UTF-8").replace("+", "%20")
    }

    private fun urlEncode(value: String): String {
        return URLEncoder.encode(value, "UTF-8")
    }

    private fun httpGetString(urlStr: String): String {
        val conn = InputSanitizer.openSafePublicHttpsConnection(
            rawUrl = urlStr,
            allowHttpStream = false,
            connectTimeoutMs = TIMEOUT_MS,
            readTimeoutMs = TIMEOUT_MS,
            headers = mapOf("User-Agent" to USER_AGENT, "Accept" to "application/json")
        )
        return try {
            if (conn.responseCode !in 200..299) {
                error("HTTP ${conn.responseCode}")
            }
            conn.inputStream.use { InputSanitizer.readBoundedUtf8(it, maxBytes = 4 * 1024 * 1024) }
        } finally {
            conn.disconnect()
        }
    }
}
