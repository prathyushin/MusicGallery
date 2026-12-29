package com.prathyushin.musicgallery.data

import android.content.Context
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.explorer.api.NuclearSwitch
import com.prathyushin.musicgallery.webshield.JioSaavnDomBridge
import com.prathyushin.musicgallery.webshield.YtClientDomBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.min

enum class SearchSection(val prefSuffix: String, val queryHint: String) {
    ALL("all", ""),
    MUSIC("music", ""),
    PODCAST("podcast", "podcast"),
    ALBUM("album", "album"),
    PLAYLIST("playlist", "playlist")
}

enum class SuggestionKind {
    DID_YOU_MEAN,
    LIVE_AUTOCOMPLETE,
    LOCAL_TRACK,
    LOCAL_ALBUM,
    LOCAL_ARTIST,
    LOCAL_PLAYLIST,
    PODCAST,
    RECENT
}

data class SmartSearchSuggestion(
    val text: String,
    val subtitle: String? = null,
    val kind: SuggestionKind = SuggestionKind.LIVE_AUTOCOMPLETE,
    val isCorrection: Boolean = false
)

data class SmartSearchResult(
    val originalQuery: String,
    val didYouMean: String? = null,
    val suggestions: List<SmartSearchSuggestion> = emptyList()
)

/**
 * Google-style predictive search, typo autocorrect ("Did you mean"), and multi-section
 * autocomplete engine for Music, Podcasts, Albums, and Playlists.
 *
 * Layer 1 (0ms on-device): Damerau-Levenshtein fuzzy & phonetic matching against local tracks,
 * albums, artists, playlists, podcasts, recent searches, and a curated global/Indian catalog lexicon.
 * Layer 2 (online): Live autocomplete queries (with automatic typo-corrected query expansion).
 */
object SmartSearchSuggestionEngine {
    private const val PREFS_NAME = "mg_smart_search_recent_v1"
    private const val MAX_RECENT = 10

    // High-signal phonetic / typo aliases for instant Google-style autocorrect
    private val PHONETIC_CORRECTIONS: Map<String, String> = mapOf(
        "due" to "Dua Lipa",
        "duwa" to "Dua Lipa",
        "dua" to "Dua Lipa",
        "espreso" to "Espresso",
        "expresso" to "Espresso",
        "espressso" to "Espresso",
        "sabrina" to "Sabrina Carpenter",
        "arjit" to "Arijit Singh",
        "arijith" to "Arijit Singh",
        "anirud" to "Anirudh Ravichander",
        "anirudh" to "Anirudh Ravichander",
        "sushin" to "Sushin Shyam",
        "shreya" to "Shreya Ghoshal",
        "shreyagoshal" to "Shreya Ghoshal",
        "rahman" to "A. R. Rahman",
        "arrahman" to "A. R. Rahman",
        "sid sriram" to "Sid Sriram",
        "sidsriram" to "Sid Sriram",
        "pradeep" to "Pradeep Kumar",
        "vineeth" to "Vineeth Sreenivasan",
        "hesam" to "Hesham Abdul Wahab",
        "hesham" to "Hesham Abdul Wahab",
        "weekend" to "The Weeknd",
        "weeknd" to "The Weeknd",
        "bilie" to "Billie Eilish",
        "bille" to "Billie Eilish",
        "tayler" to "Taylor Swift",
        "taylor" to "Taylor Swift",
        "coldply" to "Coldplay",
        "eminem" to "Eminem",
        "enimen" to "Eminem",
        "ed sheeran" to "Ed Sheeran",
        "edsheeran" to "Ed Sheeran",
        "diljit" to "Diljit Dosanjh",
        "ap dhillon" to "AP Dhillon",
        "badsha" to "Badshah",
        "krsna" to "KR\$NA",
        "hanumankind" to "Hanumankind",
        "dabzee" to "Dabzee",
        "fejo" to "Fejo",
        "vedan" to "Vedan",
        "joe rogen" to "Joe Rogan Experience",
        "rogan" to "Joe Rogan Experience",
        "huberman" to "Huberman Lab",
        "hubermann" to "Huberman Lab",
        "lex friedman" to "Lex Fridman Podcast",
        "ranveer" to "The Ranveer Show",
        "raj shamani" to "Figuring Out with Raj Shamani"
    )

    private val POPULAR_MUSIC_LEXICON: List<String> = listOf(
        "Dua Lipa",
        "Dua Lipa Levitating",
        "Dua Lipa Houdini",
        "Espresso Sabrina Carpenter",
        "Sabrina Carpenter",
        "The Weeknd",
        "The Weeknd Blinding Lights",
        "Billie Eilish",
        "Billie Eilish Birds of a Feather",
        "Taylor Swift",
        "Coldplay",
        "Ed Sheeran",
        "Bruno Mars",
        "Arijit Singh",
        "A. R. Rahman",
        "Anirudh Ravichander",
        "Sushin Shyam",
        "Illuminati Aavesham",
        "Shreya Ghoshal",
        "Sid Sriram",
        "Diljit Dosanjh",
        "AP Dhillon",
        "Hanumankind Big Dawgs",
        "Hesham Abdul Wahab",
        "Dabzee",
        "K. S. Chithra",
        "K. J. Yesudas",
        "Ilaiyaraaja",
        "Yuvan Shankar Raja",
        "Pritam",
        "Atif Aslam",
        "Sonu Nigam",
        "Lata Mangeshkar",
        "Kishore Kumar",
        "Lofi Chill Beats",
        "Acoustic Indie",
        "Late Night Drive",
        "Workout Phonk"
    )

    private val POPULAR_PODCAST_LEXICON: List<String> = listOf(
        "Joe Rogan Experience",
        "Huberman Lab",
        "Lex Fridman Podcast",
        "The Ranveer Show",
        "Figuring Out with Raj Shamani",
        "Stuff You Should Know",
        "The Daily",
        "99% Invisible",
        "Radiolab",
        "Waveform MKBHD",
        "Darknet Diaries",
        "Malayalam True Crime",
        "Cyrus Says",
        "Tech & AI Weekly"
    )

    fun recordRecentSearch(context: Context, section: SearchSection, rawQuery: String) {
        val q = rawQuery.trim()
        if (q.length < 2) return
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val key = "recent_${section.prefSuffix}"
        val existing = getRecentSearches(context, section).toMutableList()
        existing.removeAll { it.equals(q, ignoreCase = true) }
        existing.add(0, q)
        val trimmed = existing.take(MAX_RECENT)
        val arr = JSONArray()
        trimmed.forEach { arr.put(it) }
        prefs.edit().putString(key, arr.toString()).apply()
    }

    fun getRecentSearches(context: Context, section: SearchSection): List<String> {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString("recent_${section.prefSuffix}", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i -> arr.optString(i).takeIf { it.isNotBlank() } }
        }.getOrDefault(emptyList())
    }

    /**
     * Layer 1 (0ms): Instant fuzzy + prefix + typo-corrected local suggestions.
     */
    fun suggestLocal(
        rawQuery: String,
        section: SearchSection,
        localTracks: List<Track> = emptyList(),
        localAlbums: List<String> = emptyList(),
        localPlaylists: List<String> = emptyList(),
        podcastTitles: List<String> = emptyList(),
        recentSearches: List<String> = emptyList(),
        maxResults: Int = 6
    ): SmartSearchResult {
        val q = rawQuery.trim()
        if (q.isEmpty()) {
            val recents = recentSearches.take(4).map {
                SmartSearchSuggestion(text = it, subtitle = "Recent", kind = SuggestionKind.RECENT)
            }
            return SmartSearchResult(originalQuery = q, didYouMean = null, suggestions = recents)
        }

        val qLower = q.lowercase()
        val results = LinkedHashMap<String, SmartSearchSuggestion>()

        // 1. Typo / phonetic autocorrect candidate
        val corpus = buildList {
            if (section == SearchSection.PODCAST) {
                addAll(POPULAR_PODCAST_LEXICON)
                addAll(podcastTitles)
            } else {
                addAll(POPULAR_MUSIC_LEXICON)
                localTracks.take(400).forEach { t ->
                    if (t.title.isNotBlank()) add(t.title)
                    if (t.artist.isNotBlank() && !t.artist.equals("Unknown Artist", true)) add(t.artist)
                    if (t.album.isNotBlank() && !t.album.equals("Unknown Album", true)) add(t.album)
                }
                addAll(localAlbums)
                addAll(localPlaylists)
            }
        }

        val correction = computeDidYouMean(q, corpus)
        if (correction != null && !correction.equals(q, ignoreCase = true)) {
            results[correction.lowercase()] = SmartSearchSuggestion(
                text = correction,
                subtitle = "Did you mean",
                kind = SuggestionKind.DID_YOU_MEAN,
                isCorrection = true
            )
        }

        // 2. Recent matching queries
        recentSearches.filter { it.contains(qLower, ignoreCase = true) }
            .take(2)
            .forEach { r ->
                results.putIfAbsent(
                    r.lowercase(),
                    SmartSearchSuggestion(text = r, subtitle = "Recent", kind = SuggestionKind.RECENT)
                )
            }

        // 3. Section-specific local matches (prefix + fuzzy)
        if (section == SearchSection.PODCAST) {
            (podcastTitles + POPULAR_PODCAST_LEXICON)
                .distinctBy { it.lowercase() }
                .map { title -> title to fuzzyMatchScore(qLower, title.lowercase()) }
                .filter { it.second > 0.48 }
                .sortedByDescending { it.second }
                .take(maxResults)
                .forEach { (title, _) ->
                    results.putIfAbsent(
                        title.lowercase(),
                        SmartSearchSuggestion(text = title, subtitle = "Podcast", kind = SuggestionKind.PODCAST)
                    )
                }
        } else {
            // Playlists
            if (section == SearchSection.PLAYLIST || section == SearchSection.ALL) {
                localPlaylists.distinctBy { it.lowercase() }
                    .map { name -> name to fuzzyMatchScore(qLower, name.lowercase()) }
                    .filter { it.second > 0.50 }
                    .sortedByDescending { it.second }
                    .take(2)
                    .forEach { (name, _) ->
                        results.putIfAbsent(
                            name.lowercase(),
                            SmartSearchSuggestion(text = name, subtitle = "Playlist", kind = SuggestionKind.LOCAL_PLAYLIST)
                        )
                    }
            }
            // Albums
            val albumPool = (localAlbums + localTracks.map { it.album }.filter { it.isNotBlank() && !it.equals("Unknown Album", true) })
                .distinctBy { it.lowercase() }
            if (section == SearchSection.ALBUM || section == SearchSection.ALL) {
                albumPool
                    .map { name -> name to fuzzyMatchScore(qLower, name.lowercase()) }
                    .filter { it.second > 0.52 }
                    .sortedByDescending { it.second }
                    .take(if (section == SearchSection.ALBUM) 4 else 2)
                    .forEach { (name, _) ->
                        results.putIfAbsent(
                            name.lowercase(),
                            SmartSearchSuggestion(text = name, subtitle = "Album", kind = SuggestionKind.LOCAL_ALBUM)
                        )
                    }
            }
            // Local Artists & Tracks
            val artistPool = localTracks.map { it.artist }
                .filter { it.isNotBlank() && !it.equals("Unknown Artist", true) }
                .distinctBy { it.lowercase() }
            artistPool
                .map { artist -> artist to fuzzyMatchScore(qLower, artist.lowercase()) }
                .filter { it.second > 0.55 }
                .sortedByDescending { it.second }
                .take(2)
                .forEach { (artist, _) ->
                    results.putIfAbsent(
                        artist.lowercase(),
                        SmartSearchSuggestion(text = artist, subtitle = "Artist", kind = SuggestionKind.LOCAL_ARTIST)
                    )
                }

            localTracks.take(500)
                .map { t -> t to maxOf(fuzzyMatchScore(qLower, t.title.lowercase()), fuzzyMatchScore(qLower, "${t.artist} ${t.title}".lowercase())) }
                .filter { it.second > 0.55 }
                .sortedByDescending { it.second }
                .take(3)
                .forEach { (t, _) ->
                    val label = if (t.artist.isNotBlank() && !t.artist.equals("Unknown Artist", true)) "${t.title} · ${t.artist}" else t.title
                    results.putIfAbsent(
                        t.title.lowercase(),
                        SmartSearchSuggestion(text = t.title, subtitle = label, kind = SuggestionKind.LOCAL_TRACK)
                    )
                }

            // Curated popular lexicon fallback so instant suggestions show even on empty libraries
            POPULAR_MUSIC_LEXICON
                .map { item -> item to fuzzyMatchScore(qLower, item.lowercase()) }
                .filter { it.second > 0.50 }
                .sortedByDescending { it.second }
                .take(4)
                .forEach { (item, _) ->
                    results.putIfAbsent(
                        item.lowercase(),
                        SmartSearchSuggestion(text = item, subtitle = null, kind = SuggestionKind.LIVE_AUTOCOMPLETE)
                    )
                }
        }

        return SmartSearchResult(
            originalQuery = q,
            didYouMean = correction?.takeUnless { it.equals(q, ignoreCase = true) },
            suggestions = results.values.take(maxResults)
        )
    }

    /**
     * Layer 2 (online + local merge): Fetches live Google/YouTube autocomplete suggestions
     * (using the corrected query as well when a typo like "due" -> "Dua Lipa" is detected)
     * and merges them seamlessly with local fuzzy matches.
     */
    suspend fun suggestWithOnline(
        rawQuery: String,
        section: SearchSection,
        localTracks: List<Track> = emptyList(),
        localAlbums: List<String> = emptyList(),
        localPlaylists: List<String> = emptyList(),
        podcastTitles: List<String> = emptyList(),
        recentSearches: List<String> = emptyList(),
        maxResults: Int = 7
    ): SmartSearchResult = withContext(Dispatchers.IO) {
        val local = suggestLocal(
            rawQuery = rawQuery,
            section = section,
            localTracks = localTracks,
            localAlbums = localAlbums,
            localPlaylists = localPlaylists,
            podcastTitles = podcastTitles,
            recentSearches = recentSearches,
            maxResults = maxResults
        )
        val q = rawQuery.trim()
        if (q.length < 2) return@withContext local

        val queryForOnline = buildString {
            append(local.didYouMean ?: q)
            if (section.queryHint.isNotBlank() && !toString().contains(section.queryHint, ignoreCase = true)) {
                append(' ')
                append(section.queryHint)
            }
        }

        val liveRaw = fetchGoogleSuggest(queryForOnline)
            .ifEmpty {
                if (NuclearSwitch.isArmed()) {
                    emptyList()
                } else {
                    (runCatching { YtClientDomBridge.fetchSearchSuggestions(queryForOnline) }.getOrDefault(emptyList()) +
                        runCatching { JioSaavnDomBridge.fetchSearchSuggestions(queryForOnline) }.getOrDefault(emptyList())).distinct()
                }
            }

        val merged = LinkedHashMap<String, SmartSearchSuggestion>()
        // Keep Did You Mean & top local exact/fuzzy hits first, then live Google-style completions
        local.suggestions.filter { it.isCorrection || it.kind == SuggestionKind.RECENT }.forEach {
            merged.putIfAbsent(it.text.lowercase(), it)
        }
        liveRaw.forEach { raw ->
            val cleaned = raw.trim()
            if (cleaned.isNotBlank() && !cleaned.equals(q, ignoreCase = true)) {
                merged.putIfAbsent(
                    cleaned.lowercase(),
                    SmartSearchSuggestion(
                        text = cleaned,
                        subtitle = when (section) {
                            SearchSection.PODCAST -> "Podcast search"
                            SearchSection.ALBUM -> "Album search"
                            SearchSection.PLAYLIST -> "Playlist search"
                            else -> null
                        },
                        kind = SuggestionKind.LIVE_AUTOCOMPLETE
                    )
                )
            }
        }
        local.suggestions.forEach { merged.putIfAbsent(it.text.lowercase(), it) }

        // If online returned a strong first completion that is a close typo fix of q, surface it as didYouMean
        val inferredDidYouMean = local.didYouMean ?: liveRaw.firstOrNull()?.let { top ->
            val firstWordTop = top.trim().split(' ').firstOrNull().orEmpty().lowercase()
            val firstWordQ = q.lowercase().split(' ').firstOrNull().orEmpty()
            if (firstWordQ.length >= 3 && firstWordTop.isNotBlank() && firstWordQ != firstWordTop &&
                damerauLevenshtein(firstWordQ, firstWordTop) == 1
            ) {
                top.trim()
            } else {
                null
            }
        }

        SmartSearchResult(
            originalQuery = q,
            didYouMean = inferredDidYouMean,
            suggestions = merged.values.take(maxResults)
        )
    }

    internal fun computeDidYouMean(rawQuery: String, corpus: List<String>): String? {
        val q = rawQuery.trim().lowercase()
        if (q.length < 3) return null

        // 1. Direct phonetic / common music typo hit
        PHONETIC_CORRECTIONS[q]?.let { return it }
        val tokens = q.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (tokens.size >= 2) {
            val firstFix = PHONETIC_CORRECTIONS[tokens.first()]
            if (firstFix != null) {
                return (listOf(firstFix) + tokens.drop(1)).joinToString(" ")
            }
        }

        // 2. Fuzzy edit-distance match against corpus (only when NOT already an exact prefix)
        val exactPrefixExists = corpus.any { it.lowercase().startsWith(q) }
        if (exactPrefixExists) return null

        var bestCandidate: String? = null
        var bestDist = Int.MAX_VALUE
        val maxAllowedDist = when {
            q.length <= 4 -> 1
            q.length <= 8 -> 2
            else -> 3
        }

        for (candidate in corpus) {
            val cLower = candidate.lowercase().trim()
            if (cLower.isBlank() || cLower == q) continue
            val firstToken = cLower.substringBefore(' ')
            val distFull = damerauLevenshtein(q, cLower)
            val distFirst = if (tokens.size == 1 && firstToken.length >= 3) {
                damerauLevenshtein(q, firstToken)
            } else {
                Int.MAX_VALUE
            }
            val dist = min(distFull, distFirst)
            if (dist in 1..maxAllowedDist && dist < bestDist) {
                bestDist = dist
                bestCandidate = candidate
            }
        }
        return bestCandidate
    }

    internal fun fuzzyMatchScore(queryLower: String, targetLower: String): Double {
        if (queryLower.isBlank() || targetLower.isBlank()) return 0.0
        if (targetLower == queryLower) return 1.0
        if (targetLower.startsWith(queryLower)) return 0.94
        if (targetLower.contains(" $queryLower")) return 0.86
        if (targetLower.contains(queryLower)) return 0.78

        // Check phonetic alias expansion (e.g. "due" -> "dua lipa")
        val alias = PHONETIC_CORRECTIONS[queryLower]?.lowercase()
        if (alias != null && targetLower.contains(alias)) return 0.92

        // Token-level edit distance for typo tolerance
        val qTokens = queryLower.split(' ').filter { it.isNotBlank() }
        val tTokens = targetLower.split(' ').filter { it.isNotBlank() }
        if (qTokens.isEmpty() || tTokens.isEmpty()) return 0.0

        var matched = 0.0
        for (qt in qTokens) {
            var bestTokenSim = 0.0
            for (tt in tTokens) {
                if (tt.startsWith(qt)) {
                    bestTokenSim = maxOf(bestTokenSim, 0.92)
                } else {
                    val dist = damerauLevenshtein(qt, tt)
                    val maxLen = maxOf(qt.length, tt.length).coerceAtLeast(1)
                    val sim = 1.0 - (dist.toDouble() / maxLen.toDouble())
                    if (dist <= 2 && sim > bestTokenSim) {
                        bestTokenSim = sim
                    }
                }
            }
            matched += bestTokenSim
        }
        return matched / qTokens.size.toDouble()
    }

    internal fun damerauLevenshtein(a: String, b: String): Int {
        val m = a.length
        val n = b.length
        if (m == 0) return n
        if (n == 0) return m
        val dp = Array(m + 1) { IntArray(n + 1) }
        for (i in 0..m) dp[i][0] = i
        for (j in 0..n) dp[0][j] = j
        for (i in 1..m) {
            for (j in 1..n) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                var best = min(min(dp[i - 1][j] + 1, dp[i][j - 1] + 1), dp[i - 1][j - 1] + cost)
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                    best = min(best, dp[i - 2][j - 2] + 1)
                }
                dp[i][j] = best
            }
        }
        return dp[m][n]
    }

    private fun fetchGoogleSuggest(query: String): List<String> {
        return runCatching {
            val enc = URLEncoder.encode(query, "UTF-8")
            val url = URL("https://suggestqueries.google.com/complete/search?client=firefox&ds=yt&q=$enc")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 2_200
                readTimeout = 2_500
                requestMethod = "GET"
                setRequestProperty("Accept", "application/json")
            }
            try {
                if (conn.responseCode !in 200..299) return@runCatching emptyList()
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                parseGoogleSuggestJson(body)
            } finally {
                conn.disconnect()
            }
        }.getOrDefault(emptyList())
    }

    internal fun parseGoogleSuggestJson(body: String): List<String> {
        if (body.isBlank()) return emptyList()
        return runCatching {
            val root = JSONArray(body)
            if (root.length() < 2) return@runCatching emptyList()
            val arr = root.optJSONArray(1) ?: return@runCatching emptyList()
            (0 until arr.length())
                .mapNotNull { i -> arr.optString(i).trim().takeIf { it.isNotBlank() } }
                .distinctBy { it.lowercase() }
                .take(8)
        }.getOrDefault(emptyList())
    }
}
