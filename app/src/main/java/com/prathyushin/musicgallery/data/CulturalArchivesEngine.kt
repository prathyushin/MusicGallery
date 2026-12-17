package com.prathyushin.musicgallery.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class LinerNoteSummary(
    val title: String,
    val subtitle: String,
    val extract: String,
    val thumbnailUrl: String?,
    val canonicalUrl: String
)

data class HeritageRecording(
    val id: String,
    val title: String,
    val contributor: String,
    val year: Int?,
    val pageUrl: String,
    val isPublicDomainPre1923: Boolean
)

data class SheetMusicScore(
    val title: String,
    val url: String,
    val source: String = "IMSLP / Petrucci Music Library"
)

/**
 * Zero-key open cultural musicology clients:
 * 1) Wikipedia REST v1 Digital Liner Notes (Artist, Album, Composer, or Raga context)
 * 2) Library of Congress National Jukebox (pre-1923 public-domain acoustic-era recordings)
 * 3) IMSLP / Petrucci Music Library (public-domain classical sheet music lookup)
 */
object CulturalArchivesEngine {
    private const val USER_AGENT = "MusicGallery-Android/7.1 (https://github.com/prathyushin/MusicGallery)"
    private const val MAX_JSON_BYTES = 512 * 1024

    suspend fun fetchWikipediaLinerNotes(query: String): LinerNoteSummary? = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.isBlank()) return@withContext null
        val slug = URLEncoder.encode(clean.replace(" ", "_"), "UTF-8")
        val raw = httpGetJson("https://en.wikipedia.org/api/rest_v1/page/summary/$slug") ?: return@withContext null
        parseWikipediaSummaryJson(raw)
    }

    fun parseWikipediaSummaryJson(rawJson: String): LinerNoteSummary? {
        return runCatching {
            val obj = JSONObject(rawJson)
            val title = obj.optString("title").trim()
            val extract = obj.optString("extract").trim()
            if (title.isBlank() || extract.isBlank()) return null
            val subtitle = obj.optString("description").trim()
            val thumb = obj.optJSONObject("thumbnail")?.optString("source")?.takeIf { it.startsWith("https://") }
            val pageUrl = obj.optJSONObject("content_urls")
                ?.optJSONObject("mobile")
                ?.optString("page")
                ?.takeIf { it.startsWith("https://") }
                ?: "https://en.wikipedia.org/wiki/${URLEncoder.encode(title.replace(" ", "_"), "UTF-8")}"
            LinerNoteSummary(
                title = title,
                subtitle = subtitle,
                extract = extract,
                thumbnailUrl = thumb,
                canonicalUrl = pageUrl
            )
        }.getOrNull()
    }

    suspend fun searchNationalJukebox(
        query: String = "classical",
        publicDomainOnly: Boolean = true
    ): List<HeritageRecording> = withContext(Dispatchers.IO) {
        val encoded = URLEncoder.encode(query.trim().ifBlank { "classical" }, "UTF-8")
        val url = "https://www.loc.gov/collections/national-jukebox/?fo=json&c=16&q=$encoded"
        val raw = httpGetJson(url) ?: return@withContext emptyList()
        parseNationalJukeboxJson(raw, publicDomainOnly)
    }

    fun parseNationalJukeboxJson(rawJson: String, publicDomainOnly: Boolean = true): List<HeritageRecording> {
        return runCatching {
            val root = JSONObject(rawJson)
            val results = root.optJSONArray("results") ?: return emptyList()
            val out = mutableListOf<HeritageRecording>()
            for (i in 0 until results.length()) {
                val item = results.optJSONObject(i) ?: continue
                val title = item.optString("title").trim()
                if (title.isBlank()) continue
                val id = item.optString("id").ifBlank { "loc_$i" }
                val dateStr = item.optString("date").trim()
                val year = Regex("""(18\d{2}|19\d{2})""").find(dateStr)?.groupValues?.getOrNull(1)?.toIntOrNull()
                val isPd = year != null && year <= 1922
                if (publicDomainOnly && !isPd) continue
                val contributors = item.optJSONArray("contributor")
                val contributor = if (contributors != null && contributors.length() > 0) {
                    contributors.optString(0).trim().ifBlank { "National Jukebox Archive" }
                } else {
                    "National Jukebox Archive"
                }
                val pageUrl = item.optString("url").takeIf { it.startsWith("https://") }
                    ?: "https://www.loc.gov/collections/national-jukebox/"
                out += HeritageRecording(
                    id = id,
                    title = title,
                    contributor = contributor,
                    year = year,
                    pageUrl = pageUrl,
                    isPublicDomainPre1923 = isPd
                )
            }
            out
        }.getOrDefault(emptyList())
    }

    suspend fun searchImslpScores(query: String): List<SheetMusicScore> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.isBlank()) return@withContext emptyList()
        val encoded = URLEncoder.encode(clean, "UTF-8")
        val url = "https://imslp.org/api.php?action=opensearch&search=$encoded&limit=8&format=json"
        val raw = httpGetJson(url) ?: return@withContext emptyList()
        parseImslpOpenSearchJson(raw)
    }

    fun parseImslpOpenSearchJson(rawJson: String): List<SheetMusicScore> {
        return runCatching {
            val arr = JSONArray(rawJson)
            if (arr.length() < 4) return emptyList()
            val titles = arr.optJSONArray(1) ?: return emptyList()
            val urls = arr.optJSONArray(3) ?: return emptyList()
            val count = minOf(titles.length(), urls.length())
            buildList {
                for (i in 0 until count) {
                    val title = titles.optString(i).trim()
                    val url = urls.optString(i).trim()
                    if (title.isNotBlank() && url.startsWith("https://")) {
                        add(SheetMusicScore(title = title, url = url))
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun httpGetJson(urlString: String): String? {
        if (!urlString.startsWith("https://")) return null
        return runCatching {
            val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 6000
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "application/json")
            }
            try {
                if (conn.responseCode in 200..299) {
                    val bytes = conn.inputStream.use { it.readBytes() }
                    if (bytes.size <= MAX_JSON_BYTES) String(bytes, Charsets.UTF_8) else null
                } else null
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }
}
