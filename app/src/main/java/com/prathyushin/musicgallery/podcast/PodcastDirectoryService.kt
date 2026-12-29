package com.prathyushin.musicgallery.podcast

import com.prathyushin.musicgallery.data.InputSanitizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

data class PodcastDirectoryItem(
    val id: String,
    val title: String,
    val author: String,
    val artworkUrl: String?,
    val feedUrl: String,
    val genre: String,
    val episodeCount: Int = 0
)

enum class PodcastCategory(val label: String, val searchTerm: String) {
    TRENDING("Trending", "top podcasts"),
    MUSIC("Music", "music podcast"),
    INDIA("India", "india podcast"),
    MALAYALAM("Malayalam", "malayalam podcast"),
    TECH("Tech", "technology podcast"),
    COMEDY("Comedy", "comedy podcast"),
    SCIENCE("Science", "science podcast"),
    NEWS("News", "daily news podcast"),
    BUSINESS("Business", "business startup podcast"),
    STORIES("Stories", "storytelling podcast")
}

/**
 * Free, zero-API-key podcast directory powered by the public iTunes Search API,
 * backed by a verified curated starter catalog so Podcast Studio is never empty.
 */
object PodcastDirectoryService {
    private const val CACHE_TTL_MS = 10 * 60 * 1000L
    private val searchCache = ConcurrentHashMap<String, Pair<Long, List<PodcastDirectoryItem>>>()

    val curatedStarterShows: List<PodcastDirectoryItem> = listOf(
        PodcastDirectoryItem(
            id = "curated_song_exploder",
            title = "Song Exploder",
            author = "Hrishikesh Hirway",
            artworkUrl = null,
            feedUrl = "https://feeds.prx.org/songexploder",
            genre = "Music"
        ),
        PodcastDirectoryItem(
            id = "curated_99_invisible",
            title = "99% Invisible",
            author = "Roman Mars",
            artworkUrl = null,
            feedUrl = "https://feeds.simplecast.com/BqbsxVfO",
            genre = "Design & Culture"
        ),
        PodcastDirectoryItem(
            id = "curated_ted_talks_daily",
            title = "TED Talks Daily",
            author = "TED",
            artworkUrl = null,
            feedUrl = "https://feeds.feedburner.com/TEDTalks_audio",
            genre = "Ideas & Science"
        ),
        PodcastDirectoryItem(
            id = "curated_radiolab",
            title = "Radiolab",
            author = "WNYC Studios",
            artworkUrl = null,
            feedUrl = "https://feeds.simplecast.com/EmVW7VGp",
            genre = "Science"
        ),
        PodcastDirectoryItem(
            id = "curated_lex_fridman",
            title = "Lex Fridman Podcast",
            author = "Lex Fridman",
            artworkUrl = null,
            feedUrl = "https://lexfridman.com/feed/podcast/",
            genre = "Technology"
        ),
        PodcastDirectoryItem(
            id = "curated_vergecast",
            title = "The Vergecast",
            author = "The Verge",
            artworkUrl = null,
            feedUrl = "https://feeds.megaphone.fm/vergecast",
            genre = "Technology"
        ),
        PodcastDirectoryItem(
            id = "curated_syntax",
            title = "Syntax - Tasty Web Development Treats",
            author = "Wes Bos & Scott Tolinski",
            artworkUrl = null,
            feedUrl = "https://feed.syntax.fm/rss",
            genre = "Technology"
        ),
        PodcastDirectoryItem(
            id = "curated_planet_money",
            title = "Planet Money",
            author = "NPR",
            artworkUrl = null,
            feedUrl = "https://feeds.npr.org/510289/podcast.xml",
            genre = "Business"
        )
    )

    suspend fun browseCategory(category: PodcastCategory, limit: Int = 20): List<PodcastDirectoryItem> {
        val live = searchPodcasts(category.searchTerm, limit = limit)
        if (live.isNotEmpty()) return live
        return if (category == PodcastCategory.TRENDING) {
            curatedStarterShows
        } else {
            curatedStarterShows.filter {
                it.genre.contains(category.label, ignoreCase = true)
            }.ifEmpty { curatedStarterShows }
        }
    }

    suspend fun searchPodcasts(query: String, limit: Int = 24): List<PodcastDirectoryItem> =
        withContext(Dispatchers.IO) {
            val trimmed = query.trim()
            if (trimmed.isEmpty()) return@withContext curatedStarterShows
            val cacheKey = "${trimmed.lowercase()}|$limit"
            val now = System.currentTimeMillis()
            searchCache[cacheKey]?.let { (ts, cached) ->
                if (now - ts < CACHE_TTL_MS && cached.isNotEmpty()) return@withContext cached
            }
            val encoded = URLEncoder.encode(trimmed, "UTF-8")
            val safeLimit = limit.coerceIn(1, 30)
            val (primaryHits, authorHits) = coroutineScope {
                val pJob = async {
                    fetchItunesEndpoint("https://itunes.apple.com/search?media=podcast&entity=podcast&limit=$safeLimit&term=$encoded")
                }
                val aJob = async {
                    fetchItunesEndpoint("https://itunes.apple.com/search?media=podcast&entity=podcast&attribute=authorTerm&limit=${(safeLimit / 2).coerceAtLeast(8)}&term=$encoded")
                }
                pJob.await() to aJob.await()
            }
            val merged = LinkedHashMap<String, PodcastDirectoryItem>()
            (authorHits + primaryHits).forEach { item ->
                merged.putIfAbsent(item.feedUrl.lowercase(), item)
            }
            val ranked = rankSearchResults(trimmed, merged.values.toList()).take(safeLimit)
            if (ranked.isNotEmpty()) searchCache[cacheKey] = now to ranked
            ranked
        }

    /**
     * Pure-Kotlin JSON parser for iTunes Podcast Search responses (100% JVM unit-testable
     * without relying on Android's stubbed org.json.JSONObject).
     */
    private fun fetchItunesEndpoint(url: String): List<PodcastDirectoryItem> = runCatching {
        val conn = InputSanitizer.openSafePublicHttpsConnection(
            rawUrl = url,
            allowHttpStream = false,
            connectTimeoutMs = 4_500,
            readTimeoutMs = 5_500,
            headers = mapOf("User-Agent" to "MusicGallery/6.1")
        )
        try {
            if (conn.responseCode !in 200..299) return@runCatching emptyList()
            val body = conn.inputStream.use { input ->
                InputSanitizer.readBoundedUtf8(input, maxBytes = 2 * 1024 * 1024)
            }
            parseItunesSearchResponse(body)
        } finally {
            conn.disconnect()
        }
    }.getOrDefault(emptyList())

    internal fun rankSearchResults(
        query: String,
        items: List<PodcastDirectoryItem>
    ): List<PodcastDirectoryItem> {
        val q = query.trim().lowercase()
        if (q.isEmpty() || items.size <= 1) return items
        val tokens = q.split(Regex("\\s+")).filter { it.length >= 2 }
        return items.sortedByDescending { item ->
            val title = item.title.lowercase()
            val author = item.author.lowercase()
            var score = 0
            if (author == q) score += 120
            if (title == q) score += 110
            if (author.contains(q)) score += 75
            if (title.contains(q)) score += 65
            if (tokens.isNotEmpty()) {
                val authorHits = tokens.count { author.contains(it) }
                val titleHits = tokens.count { title.contains(it) }
                score += authorHits * 20 + titleHits * 15
            }
            score
        }
    }

    internal fun parseItunesSearchResponse(rawJson: String): List<PodcastDirectoryItem> {
        val resultsIdx = rawJson.indexOf("\"results\"")
        if (resultsIdx < 0) return emptyList()
        val arrayStart = rawJson.indexOf('[', resultsIdx)
        if (arrayStart < 0) return emptyList()

        val objects = splitTopLevelJsonObjects(rawJson, arrayStart + 1)
        val seenFeeds = HashSet<String>()
        val items = ArrayList<PodcastDirectoryItem>(objects.size)

        for (obj in objects) {
            val rawFeed = extractJsonString(obj, "feedUrl")?.trim().orEmpty()
            if (rawFeed.isBlank()) continue
            val normalizedFeed = if (rawFeed.startsWith("http://", ignoreCase = true)) {
                "https://" + rawFeed.removePrefix("http://").removePrefix("HTTP://")
            } else {
                rawFeed
            }
            if (!normalizedFeed.startsWith("https://", ignoreCase = true)) continue
            if (!seenFeeds.add(normalizedFeed.lowercase())) continue

            val title = extractJsonString(obj, "collectionName")
                ?: extractJsonString(obj, "trackName")
                ?: continue
            val author = extractJsonString(obj, "artistName").orEmpty().ifBlank { "Podcast" }
            val artwork = extractJsonString(obj, "artworkUrl600")
                ?: extractJsonString(obj, "artworkUrl100")
            val genre = extractJsonString(obj, "primaryGenreName").orEmpty().ifBlank { "Podcast" }
            val trackCount = extractJsonInt(obj, "trackCount") ?: 0
            val id = extractJsonLong(obj, "collectionId")?.toString()
                ?: normalizedFeed.hashCode().toString()

            items += PodcastDirectoryItem(
                id = id,
                title = title,
                author = author,
                artworkUrl = artwork,
                feedUrl = normalizedFeed,
                genre = genre,
                episodeCount = trackCount
            )
        }
        return items
    }

    private fun splitTopLevelJsonObjects(src: String, startIndex: Int): List<String> {
        val result = mutableListOf<String>()
        var i = startIndex
        var depth = 0
        var inString = false
        var escaped = false
        var objStart = -1

        while (i < src.length) {
            val c = src[i]
            if (inString) {
                if (escaped) {
                    escaped = false
                } else if (c == '\\') {
                    escaped = true
                } else if (c == '"') {
                    inString = false
                }
            } else {
                when (c) {
                    '"' -> inString = true
                    '{' -> {
                        if (depth == 0) objStart = i
                        depth++
                    }
                    '}' -> {
                        depth--
                        if (depth == 0 && objStart >= 0) {
                            result += src.substring(objStart, i + 1)
                            objStart = -1
                        }
                    }
                    ']' -> if (depth == 0) break
                }
            }
            i++
        }
        return result
    }

    private fun extractJsonString(obj: String, key: String): String? {
        val token = "\"$key\""
        var idx = obj.indexOf(token)
        while (idx >= 0) {
            var pos = idx + token.length
            while (pos < obj.length && obj[pos].isWhitespace()) pos++
            if (pos < obj.length && obj[pos] == ':') {
                pos++
                while (pos < obj.length && obj[pos].isWhitespace()) pos++
                if (pos < obj.length && obj[pos] == '"') {
                    return readJsonString(obj, pos + 1)
                }
                return null
            }
            idx = obj.indexOf(token, idx + token.length)
        }
        return null
    }

    private fun extractJsonInt(obj: String, key: String): Int? =
        extractJsonLong(obj, key)?.toInt()

    private fun extractJsonLong(obj: String, key: String): Long? {
        val token = "\"$key\""
        var idx = obj.indexOf(token)
        while (idx >= 0) {
            var pos = idx + token.length
            while (pos < obj.length && obj[pos].isWhitespace()) pos++
            if (pos < obj.length && obj[pos] == ':') {
                pos++
                while (pos < obj.length && obj[pos].isWhitespace()) pos++
                val start = pos
                while (pos < obj.length && (obj[pos].isDigit() || obj[pos] == '-')) pos++
                return obj.substring(start, pos).toLongOrNull()
            }
            idx = obj.indexOf(token, idx + token.length)
        }
        return null
    }

    private fun readJsonString(src: String, start: Int): String {
        val sb = StringBuilder()
        var i = start
        while (i < src.length) {
            val c = src[i]
            if (c == '\\' && i + 1 < src.length) {
                when (val next = src[i + 1]) {
                    '"' -> { sb.append('"'); i += 2 }
                    '\\' -> { sb.append('\\'); i += 2 }
                    '/' -> { sb.append('/'); i += 2 }
                    'n' -> { sb.append('\n'); i += 2 }
                    'r' -> { sb.append('\r'); i += 2 }
                    't' -> { sb.append('\t'); i += 2 }
                    'u' -> {
                        if (i + 5 < src.length) {
                            val code = src.substring(i + 2, i + 6).toIntOrNull(16)
                            if (code != null) sb.append(code.toChar())
                            i += 6
                        } else {
                            i += 2
                        }
                    }
                    else -> { sb.append(next); i += 2 }
                }
            } else if (c == '"') {
                break
            } else {
                sb.append(c)
                i++
            }
        }
        return sb.toString()
    }
}
