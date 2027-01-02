package com.prathyushin.musicgallery.webshield

import com.prathyushin.musicgallery.data.InputSanitizer
import com.prathyushin.musicgallery.explorer.api.NuclearSwitch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

data class YtMusicArtist(
    val browseId: String,
    val name: String,
    val monthlyListeners: String = "",
    val artworkUrl: String = ""
)

data class YtMusicAlbum(
    val browseId: String,
    val title: String,
    val artist: String = "",
    val year: String = "",
    val typeLabel: String = "Album",
    val artworkUrl: String = ""
)

data class YtMusicPlaylist(
    val browseId: String,
    val title: String,
    val subtitle: String = "",
    val artworkUrl: String = ""
)

data class YtMusicRichSearchResult(
    val query: String,
    val artists: List<YtMusicArtist> = emptyList(),
    val albums: List<YtMusicAlbum> = emptyList(),
    val playlists: List<YtMusicPlaylist> = emptyList(),
    val songs: List<YtClientTrack> = emptyList()
) {
    val isEmpty: Boolean
        get() = artists.isEmpty() && albums.isEmpty() && playlists.isEmpty() && songs.isEmpty()
}

data class YtMusicArtistDetail(
    val browseId: String,
    val name: String,
    val description: String = "",
    val monthlyListeners: String = "",
    val subscribers: String = "",
    val artworkUrl: String = "",
    val topSongs: List<YtClientTrack> = emptyList(),
    val albums: List<YtMusicAlbum> = emptyList(),
    val singles: List<YtMusicAlbum> = emptyList(),
    val relatedArtists: List<YtMusicArtist> = emptyList()
)

data class YtMusicCollectionDetail(
    val browseId: String,
    val title: String,
    val subtitle: String = "",
    val year: String = "",
    val artworkUrl: String = "",
    val isAlbum: Boolean = true,
    val tracks: List<YtClientTrack> = emptyList()
)

/**
 * Full Desktop YouTube Music (`WEB_REMIX`) Rich Discovery & Browse Engine.
 *
 * Collects everything YouTube Music Desktop provides:
 *  - Artists (with monthly listeners / subscribers) & full Artist Profile pages
 *  - Full Movie Soundtracks / Albums / EPs / Singles & complete numbered tracklists
 *  - Curated & Community Playlists with full tracklists
 *  - Songs & Related Artists ("Fans might also like")
 */
object YtMusicRichCatalogEngine {
    private const val SEARCH_URL = "https://music.youtube.com/youtubei/v1/search?prettyPrint=false"
    private const val BROWSE_URL = "https://music.youtube.com/youtubei/v1/browse?prettyPrint=false"
    private const val DESKTOP_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36"
    private const val CACHE_TTL_MS = 10 * 60 * 1000L

    // YouTube Music desktop search filter params
    private const val PARAMS_ARTISTS = "EgWKAQIgAWoMEAMQBBAJEAoQBRAV"
    private const val PARAMS_ALBUMS = "EgWKAQIYAWoMEAMQBBAJEAoQBRAV"
    private const val PARAMS_PLAYLISTS = "EgeKAQQoAEABagwQAxAEEAkQChAFEBU%3D"

    private val searchCache = ConcurrentHashMap<String, Pair<Long, YtMusicRichSearchResult>>()
    private val artistCache = ConcurrentHashMap<String, Pair<Long, YtMusicArtistDetail>>()
    private val collectionCache = ConcurrentHashMap<String, Pair<Long, YtMusicCollectionDetail>>()

    suspend fun searchRich(query: String): YtMusicRichSearchResult = withContext(Dispatchers.IO) {
        if (NuclearSwitch.isArmed()) return@withContext YtMusicRichSearchResult(query)
        val clean = query.trim()
        if (clean.length < 2) return@withContext YtMusicRichSearchResult(clean)

        val key = clean.lowercase()
        val now = System.currentTimeMillis()
        searchCache[key]?.let { (ts, cached) ->
            if (now - ts < CACHE_TTL_MS && !cached.isEmpty) return@withContext cached
        }

        val (broadRes, artistRes, albumRes) = coroutineScope {
            val broadJob = async {
                runCatching { parseRichSearchJson(clean, postWebRemix(SEARCH_URL, buildSearchPayload(clean, null))) }
                    .getOrElse { YtMusicRichSearchResult(clean) }
            }
            val artistJob = async {
                runCatching { parseRichSearchJson(clean, postWebRemix(SEARCH_URL, buildSearchPayload(clean, PARAMS_ARTISTS))) }
                    .getOrElse { YtMusicRichSearchResult(clean) }
            }
            val albumJob = async {
                runCatching { parseRichSearchJson(clean, postWebRemix(SEARCH_URL, buildSearchPayload(clean, PARAMS_ALBUMS))) }
                    .getOrElse { YtMusicRichSearchResult(clean) }
            }
            Triple(broadJob.await(), artistJob.await(), albumJob.await())
        }

        val artists = LinkedHashMap<String, YtMusicArtist>()
        (broadRes.artists + artistRes.artists).forEach { a ->
            val existing = artists[a.browseId]
            if (existing == null || (existing.monthlyListeners.isBlank() && a.monthlyListeners.isNotBlank())) {
                artists[a.browseId] = a
            }
        }

        val albums = LinkedHashMap<String, YtMusicAlbum>()
        (broadRes.albums + albumRes.albums).forEach { alb ->
            albums.putIfAbsent(alb.browseId, alb)
        }

        val playlists = LinkedHashMap<String, YtMusicPlaylist>()
        broadRes.playlists.forEach { pl ->
            playlists.putIfAbsent(pl.browseId, pl)
        }

        val songs = LinkedHashMap<String, YtClientTrack>()
        broadRes.songs.forEach { s ->
            songs.putIfAbsent(s.videoId, s)
        }

        val merged = YtMusicRichSearchResult(
            query = clean,
            artists = artists.values.take(12),
            albums = albums.values.take(14),
            playlists = playlists.values.take(10),
            songs = songs.values.take(24)
        )
        if (!merged.isEmpty) {
            searchCache[key] = now to merged
        }
        merged
    }

    suspend fun fetchArtistDetail(browseId: String): YtMusicArtistDetail? = withContext(Dispatchers.IO) {
        if (NuclearSwitch.isArmed()) return@withContext null
        val safeId = browseId.trim()
        if (!safeId.startsWith("UC") && !safeId.startsWith("MPAD")) return@withContext null

        val now = System.currentTimeMillis()
        artistCache[safeId]?.let { (ts, cached) ->
            if (now - ts < CACHE_TTL_MS) return@withContext cached
        }

        val body = runCatching {
            postWebRemix(BROWSE_URL, buildBrowsePayload(safeId))
        }.getOrNull() ?: return@withContext null

        val detail = parseArtistDetailJson(safeId, body)
        if (detail != null) {
            artistCache[safeId] = now to detail
        }
        detail
    }

    suspend fun fetchCollectionDetail(browseId: String): YtMusicCollectionDetail? = withContext(Dispatchers.IO) {
        if (NuclearSwitch.isArmed()) return@withContext null
        val rawId = browseId.trim()
        if (rawId.isBlank()) return@withContext null
        // YouTube Music playlist browse IDs require the "VL" prefix if given raw "PL..."/"RDCLAK..."
        val safeId = when {
            rawId.startsWith("MPREb_") || rawId.startsWith("OLAK5uy_") || rawId.startsWith("VL") -> rawId
            rawId.startsWith("PL") || rawId.startsWith("RD") -> "VL$rawId"
            else -> rawId
        }

        val now = System.currentTimeMillis()
        collectionCache[safeId]?.let { (ts, cached) ->
            if (now - ts < CACHE_TTL_MS && cached.tracks.isNotEmpty()) return@withContext cached
        }

        val body = runCatching {
            postWebRemix(BROWSE_URL, buildBrowsePayload(safeId))
        }.getOrNull() ?: return@withContext null

        val detail = parseCollectionDetailJson(safeId, body)
        if (detail != null && detail.tracks.isNotEmpty()) {
            collectionCache[safeId] = now to detail
        }
        detail
    }

    private fun buildClientContext(): JSONObject = JSONObject().put(
        "client",
        JSONObject().apply {
            put("clientName", "WEB_REMIX")
            put("clientVersion", "1.20250101.01.00")
            put("hl", "en")
            put("gl", "IN")
        }
    )

    private fun buildSearchPayload(query: String, params: String?): String = JSONObject().apply {
        put("context", buildClientContext())
        put("query", query)
        if (!params.isNullOrBlank()) put("params", params)
    }.toString()

    private fun buildBrowsePayload(browseId: String): String = JSONObject().apply {
        put("context", buildClientContext())
        put("browseId", browseId)
    }.toString()

    private fun postWebRemix(urlStr: String, payload: String): String {
        val conn = InputSanitizer.openSafePublicHttpsConnection(
            rawUrl = urlStr,
            connectTimeoutMs = 7_500,
            readTimeoutMs = 10_000,
            headers = mapOf(
                "Content-Type" to "application/json; charset=UTF-8",
                "Origin" to "https://music.youtube.com",
                "Referer" to "https://music.youtube.com/",
                "User-Agent" to DESKTOP_UA
            )
        )
        return try {
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            if (code !in 200..299) error("HTTP $code")
            InputSanitizer.readBoundedUtf8(conn.inputStream, maxBytes = 3 * 1024 * 1024)
        } finally {
            conn.disconnect()
        }
    }

    // -------------------------------------------------------------------------
    // JSON Parsers (Pure & Unit-Testable)
    // -------------------------------------------------------------------------

    internal fun parseRichSearchJson(query: String, rawJson: String): YtMusicRichSearchResult {
        if (rawJson.isBlank()) return YtMusicRichSearchResult(query)
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return YtMusicRichSearchResult(query)

        val artists = LinkedHashMap<String, YtMusicArtist>()
        val albums = LinkedHashMap<String, YtMusicAlbum>()
        val playlists = LinkedHashMap<String, YtMusicPlaylist>()
        val songs = LinkedHashMap<String, YtClientTrack>()

        fun walk(node: Any?) {
            when (node) {
                is JSONObject -> {
                    // 1. Top Result Card (`musicCardShelfRenderer`)
                    node.optJSONObject("musicCardShelfRenderer")?.let { card ->
                        val title = extractRunsText(card.optJSONObject("title"))
                        val subtitle = extractRunsText(card.optJSONObject("subtitle"))
                        val thumb = extractBestThumb(card.optJSONObject("thumbnail"))
                        val nav = card.optJSONObject("title")
                            ?.optJSONArray("runs")?.optJSONObject(0)
                            ?.optJSONObject("navigationEndpoint")
                            ?: card.optJSONObject("onTap")
                        val browseId = extractBrowseId(nav)
                        val videoId = extractVideoId(nav)
                        classifyAndCollect(
                            title = title,
                            subtitle = subtitle,
                            thumb = thumb,
                            browseId = browseId,
                            videoId = videoId,
                            artists = artists,
                            albums = albums,
                            playlists = playlists,
                            songs = songs
                        )
                    }

                    // 2. List Row (`musicResponsiveListItemRenderer`)
                    node.optJSONObject("musicResponsiveListItemRenderer")?.let { item ->
                        val cols = item.optJSONArray("flexColumns")
                        val col0 = cols?.optJSONObject(0)
                            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                            ?.optJSONObject("text")
                        val col1 = cols?.optJSONObject(1)
                            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                            ?.optJSONObject("text")
                        val title = extractRunsText(col0)
                        val subtitle = extractRunsText(col1)
                        val thumb = extractBestThumb(item.optJSONObject("thumbnail"))

                        val nav = item.optJSONObject("navigationEndpoint")
                            ?: col0?.optJSONArray("runs")?.optJSONObject(0)?.optJSONObject("navigationEndpoint")
                        val browseId = extractBrowseId(nav)
                        val videoId = extractVideoId(nav)
                            ?: extractVideoId(item.optJSONObject("playlistItemData"))
                            ?: extractVideoIdFromOverlay(item)

                        classifyAndCollect(
                            title = title,
                            subtitle = subtitle,
                            thumb = thumb,
                            browseId = browseId,
                            videoId = videoId,
                            artists = artists,
                            albums = albums,
                            playlists = playlists,
                            songs = songs
                        )
                    }

                    // 3. Two-Row Carousel Card (`musicTwoRowItemRenderer`)
                    node.optJSONObject("musicTwoRowItemRenderer")?.let { card ->
                        val title = extractRunsText(card.optJSONObject("title"))
                        val subtitle = extractRunsText(card.optJSONObject("subtitle"))
                        val thumb = extractBestThumb(card.optJSONObject("thumbnailRenderer"))
                        val nav = card.optJSONObject("navigationEndpoint")
                        val browseId = extractBrowseId(nav)
                        val videoId = extractVideoId(nav)
                        classifyAndCollect(
                            title = title,
                            subtitle = subtitle,
                            thumb = thumb,
                            browseId = browseId,
                            videoId = videoId,
                            artists = artists,
                            albums = albums,
                            playlists = playlists,
                            songs = songs
                        )
                    }

                    val keys = node.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        if (k == "musicResponsiveListItemRenderer" || k == "musicTwoRowItemRenderer") continue
                        walk(node.opt(k))
                    }
                }
                is JSONArray -> {
                    for (i in 0 until node.length()) walk(node.opt(i))
                }
            }
        }

        walk(root)

        return YtMusicRichSearchResult(
            query = query,
            artists = artists.values.toList(),
            albums = albums.values.toList(),
            playlists = playlists.values.toList(),
            songs = songs.values.toList()
        )
    }

    internal fun parseArtistDetailJson(browseId: String, rawJson: String): YtMusicArtistDetail? {
        if (rawJson.isBlank()) return null
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return null

        val headerObj = root.optJSONObject("header")
        val immersive = headerObj?.optJSONObject("musicImmersiveHeaderRenderer")
            ?: headerObj?.optJSONObject("musicVisualHeaderRenderer")
        val name = extractRunsText(immersive?.optJSONObject("title")).ifBlank { "Artist" }
        val description = extractRunsText(immersive?.optJSONObject("description"))
        val monthlyListeners = extractRunsText(immersive?.optJSONObject("monthlyListenerCount"))
        val subscribers = extractRunsText(
            immersive?.optJSONObject("subscriptionButton")
                ?.optJSONObject("subscribeButtonRenderer")
                ?.optJSONObject("longSubscriberCountText")
                ?: immersive?.optJSONObject("subscriptionButton")
                    ?.optJSONObject("subscribeButtonRenderer")
                    ?.optJSONObject("shortSubscriberCountText")
        )
        val artworkUrl = extractBestThumb(immersive?.optJSONObject("thumbnail"))

        val topSongs = LinkedHashMap<String, YtClientTrack>()
        val albums = LinkedHashMap<String, YtMusicAlbum>()
        val singles = LinkedHashMap<String, YtMusicAlbum>()
        val relatedArtists = LinkedHashMap<String, YtMusicArtist>()

        fun walkShelves(node: Any?, currentShelfTitle: String) {
            when (node) {
                is JSONObject -> {
                    val shelfHeader = node.optJSONObject("musicShelfRenderer")?.let { shelf ->
                        val shelfTitle = extractRunsText(shelf.optJSONObject("title")).lowercase()
                        walkShelves(shelf.optJSONArray("contents"), shelfTitle.ifBlank { currentShelfTitle })
                        true
                    } ?: false
                    if (shelfHeader) return

                    val carouselHeader = node.optJSONObject("musicCarouselShelfRenderer")?.let { carousel ->
                        val shelfTitle = extractRunsText(
                            carousel.optJSONObject("header")
                                ?.optJSONObject("musicCarouselShelfBasicHeaderRenderer")
                                ?.optJSONObject("title")
                        ).lowercase()
                        walkShelves(carousel.optJSONArray("contents"), shelfTitle.ifBlank { currentShelfTitle })
                        true
                    } ?: false
                    if (carouselHeader) return

                    node.optJSONObject("musicResponsiveListItemRenderer")?.let { item ->
                        val cols = item.optJSONArray("flexColumns")
                        val col0 = cols?.optJSONObject(0)
                            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                            ?.optJSONObject("text")
                        val col1 = cols?.optJSONObject(1)
                            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                            ?.optJSONObject("text")
                        val title = extractRunsText(col0)
                        val subtitle = extractRunsText(col1)
                        val thumb = extractBestThumb(item.optJSONObject("thumbnail"))
                        val vid = extractVideoId(item.optJSONObject("playlistItemData"))
                            ?: extractVideoId(col0?.optJSONArray("runs")?.optJSONObject(0)?.optJSONObject("navigationEndpoint"))
                            ?: extractVideoIdFromOverlay(item)
                        if (!vid.isNullOrBlank() && title.isNotBlank()) {
                            val (durTxt, durSec) = extractDuration(subtitle)
                            topSongs.putIfAbsent(
                                vid,
                                YtClientTrack(
                                    videoId = vid,
                                    title = title,
                                    artist = cleanArtistSubtitle(subtitle).ifBlank { name },
                                    artworkUrl = thumb.ifBlank { "https://i.ytimg.com/vi/$vid/hqdefault.jpg" },
                                    durationText = durTxt,
                                    durationSec = durSec
                                )
                            )
                        }
                        return
                    }

                    node.optJSONObject("musicTwoRowItemRenderer")?.let { card ->
                        val title = extractRunsText(card.optJSONObject("title"))
                        val subtitle = extractRunsText(card.optJSONObject("subtitle"))
                        val thumb = extractBestThumb(card.optJSONObject("thumbnailRenderer"))
                        val bId = extractBrowseId(card.optJSONObject("navigationEndpoint"))
                        if (!bId.isNullOrBlank() && title.isNotBlank()) {
                            when {
                                bId.startsWith("UC") -> {
                                    relatedArtists.putIfAbsent(
                                        bId,
                                        YtMusicArtist(
                                            browseId = bId,
                                            name = title,
                                            monthlyListeners = extractListenersFromSubtitle(subtitle),
                                            artworkUrl = thumb
                                        )
                                    )
                                }
                                bId.startsWith("MPREb_") || bId.startsWith("OLAK5uy_") -> {
                                    val year = extractYear(subtitle)
                                    val isSingle = currentShelfTitle.contains("single") ||
                                        subtitle.contains("single", ignoreCase = true) ||
                                        subtitle.contains("ep", ignoreCase = true)
                                    val alb = YtMusicAlbum(
                                        browseId = bId,
                                        title = title,
                                        artist = name,
                                        year = year,
                                        typeLabel = if (isSingle) "Single / EP" else "Album",
                                        artworkUrl = thumb
                                    )
                                    if (isSingle) singles.putIfAbsent(bId, alb) else albums.putIfAbsent(bId, alb)
                                }
                            }
                        }
                        return
                    }

                    val keys = node.keys()
                    while (keys.hasNext()) {
                        walkShelves(node.opt(keys.next()), currentShelfTitle)
                    }
                }
                is JSONArray -> {
                    for (i in 0 until node.length()) walkShelves(node.opt(i), currentShelfTitle)
                }
            }
        }

        walkShelves(root.optJSONObject("contents"), "")

        if (name == "Artist" && topSongs.isEmpty() && albums.isEmpty() && singles.isEmpty()) return null
        return YtMusicArtistDetail(
            browseId = browseId,
            name = name,
            description = description,
            monthlyListeners = monthlyListeners.ifBlank { subscribers },
            subscribers = subscribers,
            artworkUrl = artworkUrl,
            topSongs = topSongs.values.take(20),
            albums = albums.values.take(16),
            singles = singles.values.take(16),
            relatedArtists = relatedArtists.values.take(12)
        )
    }

    internal fun parseCollectionDetailJson(browseId: String, rawJson: String): YtMusicCollectionDetail? {
        if (rawJson.isBlank()) return null
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return null

        var title = ""
        var subtitle = ""
        var year = ""
        var artworkUrl = ""

        // Extract header metadata from either desktop 2-column header or classic detail header
        fun findHeader(node: Any?) {
            if (title.isNotBlank()) return
            when (node) {
                is JSONObject -> {
                    val hdr = node.optJSONObject("musicResponsiveHeaderRenderer")
                        ?: node.optJSONObject("musicDetailHeaderRenderer")
                        ?: node.optJSONObject("musicEditablePlaylistDetailHeaderRenderer")
                            ?.optJSONObject("header")?.optJSONObject("musicResponsiveHeaderRenderer")
                    if (hdr != null) {
                        title = extractRunsText(hdr.optJSONObject("title"))
                        val sub = extractRunsText(hdr.optJSONObject("subtitle"))
                        val strap = extractRunsText(hdr.optJSONObject("straplineTextOne"))
                        val second = extractRunsText(hdr.optJSONObject("secondSubtitle"))
                        subtitle = listOf(strap, sub, second).filter { it.isNotBlank() }.distinct().joinToString(" · ")
                        year = extractYear("$sub $second")
                        artworkUrl = extractBestThumb(hdr.optJSONObject("thumbnail"))
                        return
                    }
                    val keys = node.keys()
                    while (keys.hasNext()) findHeader(node.opt(keys.next()))
                }
                is JSONArray -> {
                    for (i in 0 until node.length()) findHeader(node.opt(i))
                }
            }
        }
        findHeader(root)

        val tracks = LinkedHashMap<String, YtClientTrack>()
        val fallbackArtist = subtitle.split("·").firstOrNull()?.trim().orEmpty()

        fun walkTracks(node: Any?) {
            when (node) {
                is JSONObject -> {
                    node.optJSONObject("musicResponsiveListItemRenderer")?.let { item ->
                        val cols = item.optJSONArray("flexColumns")
                        val col0 = cols?.optJSONObject(0)
                            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                            ?.optJSONObject("text")
                        val col1 = cols?.optJSONObject(1)
                            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                            ?.optJSONObject("text")
                        val fixedCols = item.optJSONArray("fixedColumns")
                        val fixedText = fixedCols?.optJSONObject(0)
                            ?.optJSONObject("musicResponsiveListItemFixedColumnRenderer")
                            ?.optJSONObject("text")
                        val tTitle = extractRunsText(col0)
                        val tSub = extractRunsText(col1)
                        val durSource = extractRunsText(fixedText).ifBlank { tSub }
                        val (durTxt, durSec) = extractDuration(durSource)
                        val vid = extractVideoId(item.optJSONObject("playlistItemData"))
                            ?: extractVideoId(col0?.optJSONArray("runs")?.optJSONObject(0)?.optJSONObject("navigationEndpoint"))
                            ?: extractVideoIdFromOverlay(item)
                        val thumb = extractBestThumb(item.optJSONObject("thumbnail")).ifBlank { artworkUrl }
                        if (!vid.isNullOrBlank() && tTitle.isNotBlank()) {
                            tracks.putIfAbsent(
                                vid,
                                YtClientTrack(
                                    videoId = vid,
                                    title = tTitle,
                                    artist = cleanArtistSubtitle(tSub).ifBlank { fallbackArtist.ifBlank { "YouTube Music" } },
                                    artworkUrl = thumb.ifBlank { "https://i.ytimg.com/vi/$vid/hqdefault.jpg" },
                                    durationText = durTxt,
                                    durationSec = durSec
                                )
                            )
                        }
                        return
                    }
                    val keys = node.keys()
                    while (keys.hasNext()) walkTracks(node.opt(keys.next()))
                }
                is JSONArray -> {
                    for (i in 0 until node.length()) walkTracks(node.opt(i))
                }
            }
        }
        walkTracks(root.optJSONObject("contents"))

        if (tracks.isEmpty()) return null
        val isAlbum = browseId.startsWith("MPREb_") || browseId.startsWith("OLAK5uy_") ||
            subtitle.contains("Album", ignoreCase = true) || subtitle.contains("EP", ignoreCase = true)
        return YtMusicCollectionDetail(
            browseId = browseId,
            title = title.ifBlank { "Album" },
            subtitle = subtitle,
            year = year,
            artworkUrl = artworkUrl.ifBlank { tracks.values.firstOrNull()?.artworkUrl.orEmpty() },
            isAlbum = isAlbum,
            tracks = tracks.values.toList()
        )
    }

    private fun classifyAndCollect(
        title: String,
        subtitle: String,
        thumb: String,
        browseId: String?,
        videoId: String?,
        artists: LinkedHashMap<String, YtMusicArtist>,
        albums: LinkedHashMap<String, YtMusicAlbum>,
        playlists: LinkedHashMap<String, YtMusicPlaylist>,
        songs: LinkedHashMap<String, YtClientTrack>
    ) {
        if (title.isBlank()) return
        when {
            !browseId.isNullOrBlank() && browseId.startsWith("UC") -> {
                artists.putIfAbsent(
                    browseId,
                    YtMusicArtist(
                        browseId = browseId,
                        name = title,
                        monthlyListeners = extractListenersFromSubtitle(subtitle),
                        artworkUrl = thumb
                    )
                )
            }
            !browseId.isNullOrBlank() && (browseId.startsWith("MPREb_") || browseId.startsWith("OLAK5uy_")) -> {
                val typeLabel = when {
                    subtitle.contains("EP", ignoreCase = true) -> "EP"
                    subtitle.contains("Single", ignoreCase = true) -> "Single"
                    else -> "Album"
                }
                albums.putIfAbsent(
                    browseId,
                    YtMusicAlbum(
                        browseId = browseId,
                        title = title,
                        artist = cleanAlbumArtist(subtitle),
                        year = extractYear(subtitle),
                        typeLabel = typeLabel,
                        artworkUrl = thumb
                    )
                )
            }
            !browseId.isNullOrBlank() && (browseId.startsWith("VL") || browseId.startsWith("RDCLAK")) -> {
                playlists.putIfAbsent(
                    browseId,
                    YtMusicPlaylist(
                        browseId = browseId,
                        title = title,
                        subtitle = subtitle.replace(Regex("^Playlist\\s*[•·]\\s*", RegexOption.IGNORE_CASE), "").trim(),
                        artworkUrl = thumb
                    )
                )
            }
            !videoId.isNullOrBlank() -> {
                val (durTxt, durSec) = extractDuration(subtitle)
                if (durSec in 1..59) return
                songs.putIfAbsent(
                    videoId,
                    YtClientTrack(
                        videoId = videoId,
                        title = title,
                        artist = cleanArtistSubtitle(subtitle).ifBlank { "YouTube Music" },
                        artworkUrl = thumb.ifBlank { "https://i.ytimg.com/vi/$videoId/hqdefault.jpg" },
                        durationText = durTxt,
                        durationSec = durSec
                    )
                )
            }
        }
    }

    private fun extractRunsText(obj: JSONObject?): String {
        if (obj == null) return ""
        val runs = obj.optJSONArray("runs")
        if (runs != null) {
            return buildString {
                for (i in 0 until runs.length()) {
                    append(runs.optJSONObject(i)?.optString("text").orEmpty())
                }
            }.replace(Regex("\\s+"), " ").trim()
        }
        return obj.optString("simpleText").replace(Regex("\\s+"), " ").trim()
    }

    private fun extractBestThumb(thumbContainer: JSONObject?): String {
        if (thumbContainer == null) return ""
        val arr = thumbContainer.optJSONObject("musicThumbnailRenderer")
            ?.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
            ?: thumbContainer.optJSONObject("croppedSquareThumbnailRenderer")
                ?.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
            ?: thumbContainer.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
            ?: thumbContainer.optJSONArray("thumbnails")
            ?: return ""
        var bestUrl = ""
        var bestWidth = -1
        for (i in 0 until arr.length()) {
            val t = arr.optJSONObject(i) ?: continue
            val u = t.optString("url").trim()
            val w = t.optInt("width", 0)
            if (u.startsWith("https://") && w >= bestWidth) {
                bestUrl = u
                bestWidth = w
            }
        }
        return bestUrl
    }

    private fun extractBrowseId(nav: JSONObject?): String? {
        if (nav == null) return null
        val id = nav.optJSONObject("browseEndpoint")?.optString("browseId")?.trim()
        if (!id.isNullOrBlank()) return id
        val watchPl = nav.optJSONObject("watchPlaylistEndpoint")?.optString("playlistId")?.trim()
        if (!watchPl.isNullOrBlank()) return if (watchPl.startsWith("VL")) watchPl else "VL$watchPl"
        return null
    }

    private fun extractVideoId(obj: JSONObject?): String? {
        if (obj == null) return null
        val direct = obj.optString("videoId").trim()
        if (direct.length >= 8) return direct
        val watch = obj.optJSONObject("watchEndpoint")?.optString("videoId")?.trim()
        if (!watch.isNullOrBlank() && watch.length >= 8) return watch
        return null
    }

    private fun extractVideoIdFromOverlay(item: JSONObject): String? {
        val playNav = item.optJSONObject("overlay")
            ?.optJSONObject("musicItemThumbnailOverlayRenderer")
            ?.optJSONObject("content")
            ?.optJSONObject("musicPlayButtonRenderer")
            ?.optJSONObject("playNavigationEndpoint")
        return extractVideoId(playNav)
    }

    private fun extractListenersFromSubtitle(subtitle: String): String {
        val parts = subtitle.split("•", "·").map { it.trim() }.filter { it.isNotBlank() }
        val stat = parts.firstOrNull {
            it.contains("listener", ignoreCase = true) ||
                it.contains("audience", ignoreCase = true) ||
                it.contains("subscriber", ignoreCase = true) ||
                it.contains("plays", ignoreCase = true)
        }
        return stat ?: parts.lastOrNull { !it.equals("Artist", ignoreCase = true) }.orEmpty()
    }

    private fun extractYear(text: String): String =
        Regex("""\b(19\d{2}|20\d{2})\b""").find(text)?.value.orEmpty()

    private fun cleanAlbumArtist(subtitle: String): String {
        val parts = subtitle.split("•", "·").map { it.trim() }.filter {
            it.isNotBlank() &&
                !it.equals("Album", ignoreCase = true) &&
                !it.equals("Single", ignoreCase = true) &&
                !it.equals("EP", ignoreCase = true) &&
                !Regex("""^(19|20)\d{2}$""").matches(it)
        }
        return parts.firstOrNull().orEmpty()
    }

    private fun cleanArtistSubtitle(subtitle: String): String {
        val parts = subtitle.split("•", "·").map { it.trim() }.filter {
            it.isNotBlank() &&
                !it.equals("Song", ignoreCase = true) &&
                !it.equals("Video", ignoreCase = true) &&
                !Regex("""^\d+:\d{2}(?::\d{2})?$""").matches(it) &&
                !it.contains("plays", ignoreCase = true) &&
                !it.contains("views", ignoreCase = true)
        }
        return parts.firstOrNull().orEmpty()
    }

    private fun extractDuration(text: String): Pair<String, Int> {
        val m = Regex("""\b(\d+):(\d{2})(?::(\d{2}))?\b""").find(text) ?: return "" to 0
        val raw = m.value
        val sec = if (m.groupValues[3].isNotEmpty()) {
            m.groupValues[1].toInt() * 3600 + m.groupValues[2].toInt() * 60 + m.groupValues[3].toInt()
        } else {
            m.groupValues[1].toInt() * 60 + m.groupValues[2].toInt()
        }
        return raw to sec
    }
}
