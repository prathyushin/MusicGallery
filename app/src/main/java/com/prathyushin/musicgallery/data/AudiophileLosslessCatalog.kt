package com.prathyushin.musicgallery.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

enum class AudiophileCollection(
    val label: String,
    val subtitle: String
) {
    ALL_HIRES("All Hi-Res & FLAC", "24-bit FLAC masters & lossless live radio"),
    MASTERS_24BIT("24-Bit Masters", "High-resolution 24-bit / 96kHz–192kHz FLAC"),
    FLAC_RADIO("FLAC Live Radio", "24/7 commercial-free lossless FLAC streams"),
    LIVE_CONCERTS_FLAC("Live Concerts", "Soundboard & audience lossless FLAC sets"),
    JAZZ_ACOUSTIC("Jazz & Acoustic", "Lossless FLAC jazz, piano & acoustic masters"),
    CLASSICAL_FLAC("Classical FLAC", "Orchestral, chamber & violin FLAC masters"),
    INDIAN_WORLD_FLAC("Indian & World", "Carnatic, Hindustani & world FLAC recordings")
}

/**
 * Legal, zero-login Hi-Res & Lossless FLAC Audiophile Catalog.
 *
 * Aggregates:
 *  1) Verified 24/7 Lossless FLAC Live Radio (Radio Paradise FLAC + Radio Browser codec=FLAC)
 *  2) Internet Archive 24-bit & 16-bit Lossless FLAC studio/concert/classical/world masters
 *     (Creative Commons, Public Domain, and etree lossless live taper archives)
 */
object AudiophileLosslessCatalog {
    private const val SEARCH_ENDPOINT = "https://archive.org/advancedsearch.php"
    private const val METADATA_ENDPOINT = "https://archive.org/metadata"
    private const val IMAGE_ENDPOINT = "https://archive.org/services/img"
    private const val CACHE_TTL_MS = 10 * 60 * 1000L
    private const val MAX_CONCURRENT_RESOLVE = 6

    private val pageCache = ConcurrentHashMap<String, Pair<Long, List<LegalCatalogTrack>>>()

    val CURATED_LOSSLESS_FLAC_STATIONS: List<LegalCatalogTrack> = listOf(
        LegalCatalogTrack(
            id = "rp_flac_main",
            provider = "Hi-Res FLAC",
            title = "Radio Paradise · Main Mix (FLAC)",
            artist = "Eclectic · Rock · Indie · World · Lossless 16-bit/44.1kHz",
            album = "FLAC Live Radio",
            streamUrl = "https://stream.radioparadise.com/flac",
            artworkUrl = "https://radioparadise.com/apple-touch-icon.png",
            licenseBadge = "LIVE FLAC · LOSSLESS",
            attributionText = "Listener-supported commercial-free Lossless FLAC from Radio Paradise",
            downloadAllowed = false
        ),
        LegalCatalogTrack(
            id = "rp_flac_mellow",
            provider = "Hi-Res FLAC",
            title = "Radio Paradise · Mellow Mix (FLAC)",
            artist = "Acoustic · Chill · Folk · Lossless 16-bit/44.1kHz",
            album = "FLAC Live Radio",
            streamUrl = "https://stream.radioparadise.com/mellow-flac",
            artworkUrl = "https://radioparadise.com/apple-touch-icon.png",
            licenseBadge = "LIVE FLAC · LOSSLESS",
            attributionText = "Listener-supported commercial-free Lossless FLAC from Radio Paradise",
            downloadAllowed = false
        ),
        LegalCatalogTrack(
            id = "rp_flac_rock",
            provider = "Hi-Res FLAC",
            title = "Radio Paradise · Rock Mix (FLAC)",
            artist = "Classic & Modern Rock · Lossless 16-bit/44.1kHz",
            album = "FLAC Live Radio",
            streamUrl = "https://stream.radioparadise.com/rock-flac",
            artworkUrl = "https://radioparadise.com/apple-touch-icon.png",
            licenseBadge = "LIVE FLAC · LOSSLESS",
            attributionText = "Listener-supported commercial-free Lossless FLAC from Radio Paradise",
            downloadAllowed = false
        ),
        LegalCatalogTrack(
            id = "rp_flac_global",
            provider = "Hi-Res FLAC",
            title = "Radio Paradise · Global Mix (FLAC)",
            artist = "World · Indian · Global Grooves · Lossless 16-bit/44.1kHz",
            album = "FLAC Live Radio",
            streamUrl = "https://stream.radioparadise.com/global-flac",
            artworkUrl = "https://radioparadise.com/apple-touch-icon.png",
            licenseBadge = "LIVE FLAC · LOSSLESS",
            attributionText = "Listener-supported commercial-free Lossless FLAC from Radio Paradise",
            downloadAllowed = false
        )
    )

    internal fun isLosslessFilename(name: String): Boolean {
        val lower = name.trim().lowercase()
        return lower.endsWith(".flac") ||
            lower.endsWith(".wav") ||
            lower.endsWith(".alac") ||
            lower.endsWith(".aiff") ||
            lower.endsWith(".aif")
    }

    internal fun detectAudiophileBadge(fileName: String, formatField: String = ""): String {
        val combined = "${fileName.lowercase()} ${formatField.lowercase()}"
        val is24Bit = combined.contains("24bit") || combined.contains("24-bit") || combined.contains("24 bit") || combined.contains("flac24") || combined.contains("24-96") || combined.contains("24_96") || combined.contains("24-192") || combined.contains("24_192") || combined.contains("24-88")
        val has192 = combined.contains("192khz") || combined.contains("192k") || combined.contains("24-192") || combined.contains("24_192")
        val has96 = combined.contains("96khz") || combined.contains("96k") || combined.contains("24-96") || combined.contains("24_96")
        val has88 = combined.contains("88.2khz") || combined.contains("88khz") || combined.contains("24-88")
        val lower = fileName.lowercase()
        return when {
            lower.endsWith(".flac") && is24Bit && has192 -> "HI-RES 24-BIT / 192kHz FLAC"
            lower.endsWith(".flac") && is24Bit && has96 -> "HI-RES 24-BIT / 96kHz FLAC"
            lower.endsWith(".flac") && is24Bit && has88 -> "HI-RES 24-BIT / 88.2kHz FLAC"
            lower.endsWith(".flac") && is24Bit -> "HI-RES 24-BIT FLAC"
            lower.endsWith(".flac") -> "FLAC · LOSSLESS"
            lower.endsWith(".alac") -> "ALAC · LOSSLESS"
            lower.endsWith(".wav") -> "WAV · UNCOMPRESSED"
            lower.endsWith(".aiff") || lower.endsWith(".aif") -> "AIFF · LOSSLESS"
            else -> "LOSSLESS"
        }
    }

    internal fun buildArchiveFlacQuery(
        collection: AudiophileCollection,
        userQuery: String = ""
    ): String {
        val cleanQuery = InputSanitizer.sanitizeSearchQuery(userQuery)
            .replace(Regex("[^A-Za-z0-9\\s\\-]"), " ")
            .trim()

        val formatClause = when (collection) {
            AudiophileCollection.MASTERS_24BIT -> """format:"24bit Flac""""
            else -> """(format:"24bit Flac" OR format:Flac)"""
        }

        val collectionClause = when (collection) {
            AudiophileCollection.LIVE_CONCERTS_FLAC -> "collection:etree"
            AudiophileCollection.MASTERS_24BIT -> "(collection:etree OR collection:audio_music OR collection:opensource_audio OR collection:netlabels)"
            else -> "(collection:etree OR collection:freemusicarchive OR collection:netlabels OR collection:audio_music OR collection:opensource_audio)"
        }

        val topicClause = when (collection) {
            AudiophileCollection.JAZZ_ACOUSTIC -> "(jazz OR acoustic OR piano OR quartet OR guitar OR trio)"
            AudiophileCollection.CLASSICAL_FLAC -> "(classical OR symphony OR orchestra OR violin OR concerto OR sonata OR piano)"
            AudiophileCollection.INDIAN_WORLD_FLAC -> "(indian OR carnatic OR hindustani OR sitar OR tabla OR flute OR malayalam OR raga OR world)"
            else -> ""
        }

        return buildString {
            append("mediatype:audio AND ")
            append(collectionClause)
            append(" AND ")
            append(formatClause)
            if (topicClause.isNotBlank()) {
                append(" AND ")
                append(topicClause)
            }
            if (cleanQuery.isNotBlank()) {
                append(" AND (title:(").append(cleanQuery)
                append(") OR creator:(").append(cleanQuery)
                append(") OR subject:(").append(cleanQuery).append("))")
            }
        }
    }

    suspend fun fetchLosslessCatalog(
        collection: AudiophileCollection = AudiophileCollection.ALL_HIRES,
        userQuery: String = "",
        limit: Int = 16,
        page: Int = 1
    ): Result<List<LegalCatalogTrack>> = withContext(Dispatchers.IO) {
        runCatching {
            val safePage = page.coerceAtLeast(1)
            val safeLimit = limit.coerceIn(6, 28)
            val cleanQ = userQuery.trim()
            val cacheKey = "${collection.name}|${cleanQ.lowercase()}|$safeLimit|$safePage"
            val now = System.currentTimeMillis()
            pageCache[cacheKey]?.let { (ts, cached) ->
                if (now - ts < CACHE_TTL_MS && cached.isNotEmpty()) return@runCatching cached
            }

            if (collection == AudiophileCollection.FLAC_RADIO) {
                val stations = RadioMusicCatalogClient.searchLosslessFlacStations(
                    query = cleanQ,
                    limit = safeLimit,
                    offset = (safePage - 1) * safeLimit
                ).getOrElse { CURATED_LOSSLESS_FLAC_STATIONS }
                if (stations.isNotEmpty()) pageCache[cacheKey] = now to stations
                return@runCatching stations
            }

            val result = mutableListOf<LegalCatalogTrack>()
            // On page 1 of All Hi-Res & FLAC with no specific search, include curated 24/7 Lossless FLAC Radio up front
            if (collection == AudiophileCollection.ALL_HIRES && safePage == 1 && cleanQ.isBlank()) {
                result.addAll(CURATED_LOSSLESS_FLAC_STATIONS)
            }

            val archiveQuery = buildArchiveFlacQuery(collection, cleanQ)
            val urlStr = "$SEARCH_ENDPOINT?q=${urlEnc(archiveQuery)}" +
                "&fl[]=identifier&fl[]=title&fl[]=creator&fl[]=licenseurl&fl[]=downloads" +
                "&sort[]=downloads+desc&rows=${safeLimit.coerceAtMost(20)}&page=$safePage&output=json"

            val searchBody = httpGetString(urlStr)
            val items = OpenMusicCatalog.parseSearchResponse(searchBody)

            // Resolve lossless .flac / .wav / .alac stream URLs in bounded parallel batches
            val resolvedTracks = coroutineScope {
                items.chunked(MAX_CONCURRENT_RESOLVE).flatMap { batch ->
                    batch.map { item ->
                        async { resolveLosslessCatalogTrack(item, collection) }
                    }.awaitAll().filterNotNull()
                }
            }

            result.addAll(resolvedTracks)
            val deduped = result.distinctBy { it.streamUrl }
            if (deduped.isNotEmpty()) {
                pageCache[cacheKey] = now to deduped
            }
            deduped
        }
    }

    private fun resolveLosslessCatalogTrack(
        item: OpenMusicItem,
        collection: AudiophileCollection
    ): LegalCatalogTrack? {
        return runCatching {
            val encodedId = URLEncoder.encode(item.identifier, "UTF-8").replace("+", "%20")
            val metaUrl = "$METADATA_ENDPOINT/$encodedId/files"
            val metaJson = httpGetString(metaUrl)
            val best = OpenMusicCatalog.selectBestAudioFile(
                identifier = item.identifier,
                metadataFilesJson = metaJson,
                preferLossless = true
            ) ?: return null

            // Strictly require lossless audio files for the Hi-Res & FLAC hub
            if (!isLosslessFilename(best.fileName)) return null
            if (!InputSanitizer.isSafePublicHttpsUrl(best.streamUrl)) return null

            val formatHint = extractFileFormatHint(metaJson, best.fileName)
            val badge = detectAudiophileBadge(best.fileName, formatHint)
            val cleanTitle = best.fileName
                .substringAfterLast('/')
                .substringBeforeLast('.')
                .replace('_', ' ')
                .trim()
                .ifBlank { item.title }
            val displayTitle = if (item.title.length in 3..80) item.title else cleanTitle

            LegalCatalogTrack(
                id = "hires_${item.identifier}",
                provider = "Hi-Res FLAC",
                title = displayTitle,
                artist = item.creator.ifBlank { "Audiophile Archive" },
                album = collection.label,
                durationMs = best.durationMs.takeIf { it > 0L } ?: 210_000L,
                streamUrl = best.streamUrl,
                artworkUrl = item.artworkUrl.ifBlank { "$IMAGE_ENDPOINT/$encodedId" },
                licenseBadge = badge,
                attributionText = "Lossless audio via Internet Archive (${item.licenseBadge})",
                downloadAllowed = true
            )
        }.getOrNull()
    }

    private fun extractFileFormatHint(metaJson: String, targetFileName: String): String {
        return runCatching {
            val files = JSONObject(metaJson).optJSONArray("result") ?: return ""
            for (i in 0 until files.length()) {
                val f = files.optJSONObject(i) ?: continue
                if (f.optString("name") == targetFileName) {
                    return f.optString("format").trim()
                }
            }
            ""
        }.getOrDefault("")
    }

    private fun httpGetString(urlStr: String): String {
        val conn = InputSanitizer.openSafePublicHttpsConnection(
            rawUrl = urlStr,
            connectTimeoutMs = 9_000,
            readTimeoutMs = 12_000,
            headers = mapOf(
                "User-Agent" to "MusicGallery/6.0 (Android; Audiophile FLAC)",
                "Accept" to "application/json"
            )
        )
        return try {
            val code = conn.responseCode
            if (code !in 200..299) error("HTTP $code")
            InputSanitizer.readBoundedUtf8(conn.inputStream, maxBytes = 2 * 1024 * 1024)
        } finally {
            conn.disconnect()
        }
    }

    private fun urlEnc(s: String): String = URLEncoder.encode(s, "UTF-8")
}
