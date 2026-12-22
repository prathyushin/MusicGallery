package com.prathyushin.musicgallery.data

import android.content.Context
import com.prathyushin.musicgallery.model.LyricLine
import com.prathyushin.musicgallery.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class LyricsLookupResult(
    val lines: List<LyricLine>,
    val source: String
)

data class LyricsSearchHit(
    val track: Track,
    val matchedLine: String,
    val timestampMs: Long
)

object LyricsRepository {

    suspend fun loadLyrics(context: Context, track: Track, allowOnline: Boolean = true): LyricsLookupResult =
        withContext(Dispatchers.IO) {
            val local = LyricsParser.loadLocalLrc(track.filePath)
            if (local.isNotEmpty()) {
                return@withContext LyricsLookupResult(local, "Local .lrc")
            }

            val cachedFile = cacheFileFor(context, track.id)
            if (cachedFile.exists() && cachedFile.length() > 0L) {
                val cached = runCatching { LyricsParser.parse(cachedFile.readText()) }.getOrDefault(emptyList())
                if (cached.isNotEmpty()) {
                    return@withContext LyricsLookupResult(cached, "Cached online lyrics")
                }
            }

            if (!allowOnline) {
                return@withContext LyricsLookupResult(emptyList(), "None")
            }

            // Optional source-provider lyrics lookup prior to LRCLIB fallback
            val providerRaw = com.prathyushin.musicgallery.data.sources.MusicSourceRegistry
                .fetchProviderLyrics(context, track)
            if (!providerRaw.isNullOrBlank()) {
                val parsed = parseLrcOrPlain(providerRaw, track.durationMs)
                if (parsed.isNotEmpty()) {
                    runCatching { cachedFile.writeText(providerRaw) }
                    return@withContext LyricsLookupResult(parsed, "Source provider (cached offline)")
                }
            }

            val fetchedRaw = fetchFromLrcLib(track)
            if (!fetchedRaw.isNullOrBlank()) {
                val parsed = parseLrcOrPlain(fetchedRaw, track.durationMs)
                if (parsed.isNotEmpty()) {
                    runCatching { cachedFile.writeText(fetchedRaw) }
                    return@withContext LyricsLookupResult(parsed, "LRCLIB (cached offline)")
                }
            }

            LyricsLookupResult(emptyList(), "None")
        }

    suspend fun searchOfflineLyrics(
        context: Context,
        query: String,
        tracks: List<Track>,
        limit: Int = 15
    ): List<LyricsSearchHit> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.length < 3) return@withContext emptyList()
        val hits = mutableListOf<LyricsSearchHit>()
        val cacheDir = File(context.filesDir, "lyrics")
        for (track in tracks) {
            if (hits.size >= limit) break
            val local = LyricsParser.loadLocalLrc(track.filePath)
            val lines = if (local.isNotEmpty()) {
                local
            } else {
                val cf = File(cacheDir, "${track.id}.lrc")
                if (cf.exists() && cf.length() > 0L) {
                    runCatching { parseLrcOrPlain(cf.readText(), track.durationMs) }.getOrDefault(emptyList())
                } else emptyList()
            }
            val match = lines.firstOrNull { it.text.contains(clean, ignoreCase = true) }
            if (match != null) {
                hits += LyricsSearchHit(track = track, matchedLine = match.text, timestampMs = match.timestampMs)
            }
        }
        hits
    }

    private fun cacheFileFor(context: Context, trackId: Long): File {
        val dir = File(context.filesDir, "lyrics").apply { mkdirs() }
        return File(dir, "$trackId.lrc")
    }

    private fun fetchFromLrcLib(track: Track): String? {
        val cleanTitle = track.title.trim()
        val cleanArtist = track.artist.trim().takeUnless { it.equals("Unknown artist", ignoreCase = true) }.orEmpty()
        if (cleanTitle.isBlank()) return null

        val durationSec = (track.durationMs / 1000L).coerceAtLeast(0L)
        val encodedTitle = URLEncoder.encode(cleanTitle, "UTF-8")
        val encodedArtist = URLEncoder.encode(cleanArtist, "UTF-8")

        val exactUrl = buildString {
            append("https://lrclib.net/api/get?track_name=").append(encodedTitle)
            if (cleanArtist.isNotBlank()) append("&artist_name=").append(encodedArtist)
            if (durationSec > 0L) append("&duration=").append(durationSec)
        }
        httpGet(exactUrl)?.let { body ->
            extractLyricsFromLrcLibJson(body)?.let { return it }
        }

        val query = URLEncoder.encode("$cleanArtist $cleanTitle".trim(), "UTF-8")
        val searchUrl = "https://lrclib.net/api/search?q=$query"
        httpGet(searchUrl)?.let { body ->
            extractLyricsFromLrcLibSearchJson(body)?.let { return it }
        }
        return null
    }

    private fun httpGet(url: String): String? = runCatching {
        if (!NetworkRateLimiter.allowRequest("lrclib", minIntervalMs = 350L)) return@runCatching null
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8_000
            readTimeout = 10_000
            requestMethod = "GET"
            setRequestProperty("User-Agent", "MusicGallery/6.0 (https://github.com/prathyushin/MusicGallery)")
        }
        try {
            if (conn.responseCode in 200..299) {
                conn.inputStream.use { InputSanitizer.readBoundedUtf8(it, maxBytes = 512 * 1024) }
            } else null
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    fun extractLyricsFromLrcLibJson(json: String): String? {
        val root = runCatching { MiniJsonParser(json).parseObject() }.getOrNull() ?: return null
        val synced = (root["syncedLyrics"] as? String)?.trim()
        if (!synced.isNullOrBlank()) return synced
        val plain = (root["plainLyrics"] as? String)?.trim()
        return plain?.takeIf { it.isNotBlank() }
    }

    @Suppress("UNCHECKED_CAST")
    fun extractLyricsFromLrcLibSearchJson(json: String): String? {
        val trimmed = json.trim()
        if (!trimmed.startsWith("[")) return extractLyricsFromLrcLibJson(trimmed)
        // Wrap array into an object so MiniJsonParser.parseObject() can parse it cleanly
        val wrapper = runCatching { MiniJsonParser("{\"items\":$trimmed}").parseObject() }.getOrNull() ?: return null
        val items = wrapper["items"] as? List<Any?> ?: return null
        val syncedFirst = items.asSequence()
            .mapNotNull { it as? Map<String, Any?> }
            .mapNotNull { (it["syncedLyrics"] as? String)?.trim()?.takeIf { s -> s.isNotBlank() } }
            .firstOrNull()
        if (syncedFirst != null) return syncedFirst
        return items.asSequence()
            .mapNotNull { it as? Map<String, Any?> }
            .mapNotNull { (it["plainLyrics"] as? String)?.trim()?.takeIf { s -> s.isNotBlank() } }
            .firstOrNull()
    }

    fun parseLrcOrPlain(raw: String, durationMs: Long): List<LyricLine> {
        val synced = LyricsParser.parse(raw)
        if (synced.isNotEmpty()) return synced
        val plainLines = raw.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        if (plainLines.isEmpty()) return emptyList()
        val effectiveDur = durationMs.coerceAtLeast(60_000L)
        val step = effectiveDur / plainLines.size.coerceAtLeast(1)
        return plainLines.mapIndexed { idx, line ->
            LyricLine(timestampMs = idx * step, text = line)
        }
    }
}
