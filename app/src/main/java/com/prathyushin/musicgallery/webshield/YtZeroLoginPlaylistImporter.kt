package com.prathyushin.musicgallery.webshield

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class ImportedYtPlaylist(
    val playlistId: String,
    val title: String,
    val sourceUrl: String,
    val tracks: List<YtClientTrack>
)

data class LinkedYtPlaylistRecord(
    val playlistId: String,
    val title: String,
    val sourceUrl: String,
    val trackCount: Int,
    val lastSyncedAtMs: Long
)

/**
 * Zero-Login, Privacy-First YouTube & YouTube Music Playlist Importer.
 *
 * Imports any Public or Unlisted playlist strictly from its shareable URL—with zero Google login,
 * zero OAuth tokens, zero cookie harvesting, and zero external servers. All synced playlists are
 * stored locally on-device inside Music Gallery's SQLite database.
 */
object YtZeroLoginPlaylistImporter {

    private val LIST_PARAM_REGEX = Regex("""[?&]list=([A-Za-z0-9_-]{10,64})""")
    private val BARE_ID_REGEX = Regex("""^(?:PL|OLAK5uy_|RDCLAK5uy_|UU|FL|LL)[A-Za-z0-9_-]{8,60}$""")

    fun extractPlaylistId(rawInput: String): String? {
        val trimmed = rawInput.trim()
        if (trimmed.isBlank()) return null
        LIST_PARAM_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.let { return it }
        if (BARE_ID_REGEX.matches(trimmed)) return trimmed
        return null
    }

    fun canonicalPlaylistUrl(playlistId: String): String =
        "https://music.youtube.com/playlist?list=$playlistId"

    suspend fun fetchPublicOrUnlistedPlaylist(
        rawUrlOrId: String,
        customTitle: String? = null,
        maxTracks: Int = 200
    ): Result<ImportedYtPlaylist> = withContext(Dispatchers.IO) {
        val playlistId = extractPlaylistId(rawUrlOrId)
            ?: return@withContext Result.failure(
                IllegalArgumentException("Please paste a valid YouTube or YouTube Music playlist link (containing ?list=…).")
            )

        // 1. Primary: Official public YouTube Music WEB_REMIX browse endpoint (supports continuation pagination)
        val merged = LinkedHashMap<String, YtClientTrack>()
        var detectedTitle = ""
        var continuation: String? = null
        var pagesFetched = 0

        while (pagesFetched < 5 && merged.size < maxTracks) {
            val page = if (pagesFetched == 0) {
                postInnertubeBrowse(browseId = "VL$playlistId", continuationToken = null)
            } else {
                val tok = continuation ?: break
                postInnertubeBrowse(browseId = null, continuationToken = tok)
            }
            if (detectedTitle.isBlank() && page.title.isNotBlank()) {
                detectedTitle = page.title
            }
            val before = merged.size
            page.tracks.forEach { merged.putIfAbsent(it.videoId, it) }
            continuation = page.continuationToken
            pagesFetched++
            if (continuation.isNullOrBlank() || merged.size == before) break
        }

        // 2. Fallback: Public youtube.com/playlist?list=<id> HTML ytInitialData
        if (merged.isEmpty()) {
            val htmlPage = fetchYoutubeHtmlPlaylist(playlistId)
            if (detectedTitle.isBlank() && htmlPage.title.isNotBlank()) {
                detectedTitle = htmlPage.title
            }
            htmlPage.tracks.forEach { merged.putIfAbsent(it.videoId, it) }
        }

        if (merged.isEmpty()) {
            return@withContext Result.failure(
                IllegalStateException(
                    "Couldn't load tracks from this playlist. Make sure it is set to Unlisted or Public in YouTube Music and try again."
                )
            )
        }

        val finalTitle = customTitle?.trim().takeIf { !it.isNullOrBlank() }
            ?: detectedTitle.trim().takeIf { it.isNotBlank() && !it.equals("YouTube Music", ignoreCase = true) }
            ?: "YouTube Playlist (${playlistId.take(6)})"

        Result.success(
            ImportedYtPlaylist(
                playlistId = playlistId,
                title = finalTitle,
                sourceUrl = canonicalPlaylistUrl(playlistId),
                tracks = merged.values.take(maxTracks)
            )
        )
    }

    internal data class ParsedPlaylistPage(
        val title: String = "",
        val tracks: List<YtClientTrack> = emptyList(),
        val continuationToken: String? = null
    )

    private fun postInnertubeBrowse(
        browseId: String?,
        continuationToken: String?
    ): ParsedPlaylistPage = runCatching {
        val endpoint = if (!continuationToken.isNullOrBlank()) {
            val encTok = URLEncoder.encode(continuationToken, "UTF-8")
            "https://music.youtube.com/youtubei/v1/browse?ctoken=$encTok&continuation=$encTok&prettyPrint=false"
        } else {
            "https://music.youtube.com/youtubei/v1/browse?prettyPrint=false"
        }
        val url = URL(endpoint)
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 9_000
            readTimeout = 9_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("Origin", "https://music.youtube.com")
            setRequestProperty("Referer", "https://music.youtube.com/")
            setRequestProperty(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
            )
        }
        val payload = JSONObject().apply {
            put(
                "context",
                JSONObject().put(
                    "client",
                    JSONObject().apply {
                        put("clientName", "WEB_REMIX")
                        put("clientVersion", "1.20250101.01.00")
                        put("hl", "en")
                        put("gl", "IN")
                    }
                )
            )
            if (!continuationToken.isNullOrBlank()) {
                put("continuation", continuationToken)
            } else if (!browseId.isNullOrBlank()) {
                put("browseId", browseId)
            }
        }.toString()
        conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        val body = if (code in 200..299) {
            conn.inputStream.bufferedReader().use { it.readText() }
        } else ""
        conn.disconnect()
        if (body.isNotBlank()) parseBrowsePlaylistJson(body) else ParsedPlaylistPage()
    }.getOrDefault(ParsedPlaylistPage())

    private fun fetchYoutubeHtmlPlaylist(playlistId: String): ParsedPlaylistPage = runCatching {
        val url = URL("https://www.youtube.com/playlist?list=$playlistId")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 9_000
            readTimeout = 9_000
            setRequestProperty(
                "User-Agent",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
            )
            setRequestProperty("Accept-Language", "en-US,en;q=0.9")
        }
        val code = conn.responseCode
        val html = if (code in 200..299) {
            conn.inputStream.bufferedReader().use { it.readText() }
        } else ""
        conn.disconnect()
        if (html.isBlank()) return@runCatching ParsedPlaylistPage()
        val jsonStart = html.indexOf("var ytInitialData = ")
        if (jsonStart < 0) return@runCatching ParsedPlaylistPage()
        val bodyStart = jsonStart + "var ytInitialData = ".length
        val endIdx = html.indexOf(";</script>", bodyStart)
        if (endIdx <= bodyStart) return@runCatching ParsedPlaylistPage()
        parseBrowsePlaylistJson(html.substring(bodyStart, endIdx))
    }.getOrDefault(ParsedPlaylistPage())

    internal fun parseBrowsePlaylistJson(rawJson: String): ParsedPlaylistPage {
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return ParsedPlaylistPage()
        val results = ArrayList<YtClientTrack>()
        val seen = HashSet<String>()
        var playlistTitle = ""
        var continuationToken: String? = null

        fun runsText(obj: JSONObject?): String {
            if (obj == null) return ""
            val simple = obj.optString("simpleText").trim()
            if (simple.isNotEmpty()) return simple
            val runs = obj.optJSONArray("runs") ?: return ""
            val sb = StringBuilder()
            for (i in 0 until runs.length()) {
                sb.append(runs.optJSONObject(i)?.optString("text").orEmpty())
            }
            return sb.toString().trim()
        }

        fun parseDurSec(txt: String): Int {
            val m = Regex("""(\d+):(\d{2})(?::(\d{2}))?""").find(txt) ?: return 0
            val g3 = m.groupValues[3]
            return if (g3.isNotEmpty()) {
                m.groupValues[1].toInt() * 3600 + m.groupValues[2].toInt() * 60 + g3.toInt()
            } else {
                m.groupValues[1].toInt() * 60 + m.groupValues[2].toInt()
            }
        }

        fun addTrack(vid: String, title: String, artist: String, thumb: String, durTxt: String) {
            val cleanVid = vid.trim()
            val cleanTitle = title.replace(Regex("""\s+"""), " ").trim()
            if (cleanVid.length < 8 || !seen.add(cleanVid) || YtClientDomBridge.isGenericPlaceholderTitle(cleanTitle)) return
            val cleanArtist = artist
                .replace(Regex("""\b\d+:\d{2}(?::\d{2})?\b"""), "")
                .replace(Regex("""\b(Song|Video|Single|EP|Album)\b""", RegexOption.IGNORE_CASE), "")
                .replace(Regex("[•·]+"), " · ")
                .replace(Regex("""^\s*·\s*|\s*·\s*$"""), "")
                .removeSuffix(" - Topic")
                .trim()
                .ifBlank { "YouTube Music" }
            results += YtClientTrack(
                videoId = cleanVid,
                title = cleanTitle,
                artist = cleanArtist,
                artworkUrl = YtClientDomBridge.upgradeSquareArtworkUrl(thumb, cleanVid),
                durationText = durTxt.trim(),
                durationSec = parseDurSec(durTxt)
            )
        }

        val stack = ArrayDeque<Any>()
        stack.add(root)
        var guard = 0
        while (stack.isNotEmpty() && results.size < 200 && guard < 30_000) {
            guard++
            when (val node = stack.removeLast()) {
                is JSONObject -> {
                    if (playlistTitle.isBlank()) {
                        val metaTitle = node.optJSONObject("playlistMetadataRenderer")?.optString("title").orEmpty().trim()
                        if (metaTitle.isNotBlank()) playlistTitle = metaTitle
                        val headerTitle = runsText(node.optJSONObject("musicDetailHeaderRenderer")?.optJSONObject("title"))
                        if (playlistTitle.isBlank() && headerTitle.isNotBlank()) playlistTitle = headerTitle
                        val respHeaderTitle = runsText(node.optJSONObject("musicResponsiveHeaderRenderer")?.optJSONObject("title"))
                        if (playlistTitle.isBlank() && respHeaderTitle.isNotBlank()) playlistTitle = respHeaderTitle
                        val plHeaderTitle = runsText(node.optJSONObject("playlistHeaderRenderer")?.optJSONObject("title"))
                        if (playlistTitle.isBlank() && plHeaderTitle.isNotBlank()) playlistTitle = plHeaderTitle
                    }

                    if (continuationToken == null) {
                        val nextCont = node.optJSONObject("nextContinuationData")?.optString("continuation").orEmpty().trim()
                        if (nextCont.isNotBlank()) {
                            continuationToken = nextCont
                        } else {
                            val cmdTok = node.optJSONObject("continuationCommand")?.optString("token").orEmpty().trim()
                            if (cmdTok.isNotBlank()) continuationToken = cmdTok
                        }
                    }

                    val mItem = node.optJSONObject("musicResponsiveListItemRenderer")
                    if (mItem != null) {
                        var vid = mItem.optJSONObject("playlistItemData")?.optString("videoId").orEmpty()
                        if (vid.isBlank()) {
                            vid = mItem.optJSONObject("overlay")
                                ?.optJSONObject("musicItemThumbnailOverlayRenderer")
                                ?.optJSONObject("content")
                                ?.optJSONObject("musicPlayButtonRenderer")
                                ?.optJSONObject("playNavigationEndpoint")
                                ?.optJSONObject("watchEndpoint")
                                ?.optString("videoId").orEmpty()
                        }
                        if (vid.isNotBlank()) {
                            val cols = mItem.optJSONArray("flexColumns")
                            val tStr = runsText(
                                cols?.optJSONObject(0)
                                    ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                                    ?.optJSONObject("text")
                            )
                            val aStr = runsText(
                                cols?.optJSONObject(1)
                                    ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                                    ?.optJSONObject("text")
                            )
                            val fixedCols = mItem.optJSONArray("fixedColumns")
                            val fixedDur = runsText(
                                fixedCols?.optJSONObject(0)
                                    ?.optJSONObject("musicResponsiveListItemFixedColumnRenderer")
                                    ?.optJSONObject("text")
                            )
                            val durMatch = Regex("""\b(\d+:\d{2}(?::\d{2})?)\b""").find("$fixedDur $aStr")
                            val thumbs = mItem.optJSONObject("thumbnail")
                                ?.optJSONObject("musicThumbnailRenderer")
                                ?.optJSONObject("thumbnail")
                                ?.optJSONArray("thumbnails")
                            val thUrl = if (thumbs != null && thumbs.length() > 0) {
                                thumbs.optJSONObject(thumbs.length() - 1)?.optString("url").orEmpty()
                            } else ""
                            addTrack(vid, tStr, aStr, thUrl, durMatch?.groupValues?.getOrNull(1).orEmpty())
                        }
                    }

                    val plVid = node.optJSONObject("playlistVideoRenderer")
                    if (plVid != null) {
                        val vid = plVid.optString("videoId").trim()
                        if (vid.isNotBlank()) {
                            val tStr = runsText(plVid.optJSONObject("title"))
                            val aStr = runsText(plVid.optJSONObject("shortBylineText"))
                            val dStr = runsText(plVid.optJSONObject("lengthText"))
                            val thumbs = plVid.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
                            val thUrl = if (thumbs != null && thumbs.length() > 0) {
                                thumbs.optJSONObject(thumbs.length() - 1)?.optString("url").orEmpty()
                            } else ""
                            addTrack(vid, tStr, aStr, thUrl, dStr)
                        }
                    }

                    val keys = node.keys()
                    while (keys.hasNext()) {
                        val v = node.opt(keys.next())
                        if (v is JSONObject || v is JSONArray) stack.add(v)
                    }
                }
                is JSONArray -> {
                    for (i in 0 until node.length()) {
                        val v = node.opt(i)
                        if (v is JSONObject || v is JSONArray) stack.add(v)
                    }
                }
            }
        }
        return ParsedPlaylistPage(
            title = playlistTitle,
            tracks = results,
            continuationToken = continuationToken
        )
    }
}

/**
 * Local-only SharedPreferences store for Zero-Login Linked YouTube Playlists.
 * Never transmits or uploads user playlist links to any third-party backend.
 */
object SavedYtPlaylistLinksStore {
    private const val PREFS = "yt_zero_login_linked_playlists"
    private const val KEY_LIST = "linked_json"

    fun loadAll(context: Context): List<LinkedYtPlaylistRecord> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_LIST, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("playlistId").trim()
                    if (id.isBlank()) continue
                    add(
                        LinkedYtPlaylistRecord(
                            playlistId = id,
                            title = o.optString("title").ifBlank { "YouTube Playlist" },
                            sourceUrl = o.optString("sourceUrl").ifBlank {
                                YtZeroLoginPlaylistImporter.canonicalPlaylistUrl(id)
                            },
                            trackCount = o.optInt("trackCount", 0),
                            lastSyncedAtMs = o.optLong("lastSyncedAtMs", 0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun upsert(context: Context, record: LinkedYtPlaylistRecord): List<LinkedYtPlaylistRecord> {
        val updated = (listOf(record) + loadAll(context).filterNot { it.playlistId == record.playlistId }).take(50)
        saveAll(context, updated)
        return updated
    }

    fun remove(context: Context, playlistId: String): List<LinkedYtPlaylistRecord> {
        val updated = loadAll(context).filterNot { it.playlistId == playlistId }
        saveAll(context, updated)
        return updated
    }

    fun clearAll(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
    }

    private fun saveAll(context: Context, records: List<LinkedYtPlaylistRecord>) {
        val arr = JSONArray()
        records.forEach { r ->
            arr.put(
                JSONObject().apply {
                    put("playlistId", r.playlistId)
                    put("title", r.title)
                    put("sourceUrl", r.sourceUrl)
                    put("trackCount", r.trackCount)
                    put("lastSyncedAtMs", r.lastSyncedAtMs)
                }
            )
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LIST, arr.toString())
            .apply()
    }
}
