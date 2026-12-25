package com.prathyushin.musicgallery.data

import com.prathyushin.musicgallery.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URLEncoder

data class JspfTrackEntry(
    val title: String,
    val creator: String,
    val album: String = "",
    val durationMs: Long = 0L,
    val recordingMbid: String = ""
)

data class JspfPlaylist(
    val title: String,
    val annotation: String = "",
    val creator: String = "",
    val identifier: String = "",
    val tracks: List<JspfTrackEntry> = emptyList()
)

enum class JspfResolutionSource(val label: String) {
    LOCAL_LIBRARY("Local Offline"),
    OPEN_CATALOG("Open Catalog"),
    UNRESOLVED("Metadata Only")
}

data class ResolvedJspfTrack(
    val entry: JspfTrackEntry,
    val source: JspfResolutionSource,
    val playableTrack: Track? = null,
    val attribution: String = ""
)

/**
 * ListenBrainz JSPF (JSON XSPF) Personalized Mix & Troi Content Resolver.
 * Fetches weekly mixes created for a ListenBrainz username and resolves each track
 * in legal priority order: (1) local offline library -> (2) open Creative Commons catalogs.
 */
object JspfPlaylistResolver {
    private const val LB_BASE = "https://api.listenbrainz.org/1"

    suspend fun fetchCreatedForPlaylists(
        username: String,
        userToken: String = ""
    ): Result<List<JspfPlaylist>> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanUser = InputSanitizer.sanitizeSearchQuery(username)
            require(cleanUser.isNotEmpty()) { "Enter a ListenBrainz username first." }
            val headers = if (userToken.isNotBlank()) {
                mapOf("Authorization" to "Token ${userToken.trim()}")
            } else emptyMap()
            val url = "$LB_BASE/user/${URLEncoder.encode(cleanUser, "UTF-8")}/playlists/createdfor?count=6"
            parseCreatedForListJson(httpGetJson(url, headers))
        }
    }

    suspend fun fetchPlaylistDetails(
        playlistMbid: String,
        userToken: String = ""
    ): Result<JspfPlaylist> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanId = playlistMbid.trim().substringAfterLast('/')
            require(cleanId.isNotEmpty()) { "Missing playlist identifier" }
            val headers = if (userToken.isNotBlank()) {
                mapOf("Authorization" to "Token ${userToken.trim()}")
            } else emptyMap()
            val url = "$LB_BASE/playlist/${URLEncoder.encode(cleanId, "UTF-8")}"
            parseJspfPlaylist(httpGetJson(url, headers))
        }
    }

    internal fun parseCreatedForListJson(rawJson: String): List<JspfPlaylist> {
        val playlists = JSONObject(rawJson).optJSONArray("playlists") ?: return emptyList()
        return buildList {
            for (i in 0 until playlists.length()) {
                val wrapper = playlists.optJSONObject(i) ?: continue
                val pl = wrapper.optJSONObject("playlist") ?: wrapper
                val parsed = parsePlaylistObject(pl)
                if (parsed.title.isNotEmpty()) add(parsed)
            }
        }
    }

    internal fun parseJspfPlaylist(rawJson: String): JspfPlaylist {
        val root = JSONObject(rawJson)
        val pl = root.optJSONObject("playlist") ?: root
        return parsePlaylistObject(pl)
    }

    private fun parsePlaylistObject(pl: JSONObject): JspfPlaylist {
        val title = pl.optString("title").trim().ifBlank { "Weekly Mix" }
        val annotation = pl.optString("annotation").trim()
        val creator = pl.optString("creator").trim()
        val identifier = pl.optString("identifier").trim()
        val trackArr = pl.optJSONArray("track")
        val tracks = buildList {
            if (trackArr != null) {
                for (i in 0 until trackArr.length()) {
                    val t = trackArr.optJSONObject(i) ?: continue
                    val tTitle = t.optString("title").trim()
                    if (tTitle.isEmpty()) continue
                    val tCreator = t.optString("creator").trim().ifBlank { "Unknown Artist" }
                    val tAlbum = t.optString("album").trim()
                    val durationMs = t.optLong("duration", 0L).coerceAtLeast(0L)
                    val idArr = t.optJSONArray("identifier")
                    val mbid = when {
                        idArr != null && idArr.length() > 0 -> idArr.optString(0).trim().substringAfterLast('/')
                        else -> t.optString("identifier").trim().substringAfterLast('/')
                    }
                    add(
                        JspfTrackEntry(
                            title = tTitle,
                            creator = tCreator,
                            album = tAlbum,
                            durationMs = durationMs,
                            recordingMbid = mbid
                        )
                    )
                }
            }
        }
        return JspfPlaylist(
            title = title,
            annotation = annotation,
            creator = creator,
            identifier = identifier,
            tracks = tracks
        )
    }

    /**
     * Resolves JSPF entries against local library first, then optionally against Openverse
     * for tracks not present offline.
     */
    suspend fun resolvePlaylistTracks(
        entries: List<JspfTrackEntry>,
        localTracks: List<Track>,
        resolveOpenCatalog: Boolean = true,
        maxOpenLookups: Int = 6
    ): List<ResolvedJspfTrack> = withContext(Dispatchers.IO) {
        var openLookupsUsed = 0
        entries.map { entry ->
            val localMatch = findBestLocalMatch(entry.title, entry.creator, localTracks)
            if (localMatch != null) {
                ResolvedJspfTrack(
                    entry = entry,
                    source = JspfResolutionSource.LOCAL_LIBRARY,
                    playableTrack = localMatch,
                    attribution = "Matched in your local offline library"
                )
            } else if (resolveOpenCatalog && openLookupsUsed < maxOpenLookups) {
                openLookupsUsed++
                val openHit = OpenverseAudioClient.searchAudio("${entry.title} ${entry.creator}", pageSize = 3)
                    .getOrNull()
                    ?.firstOrNull()
                if (openHit != null) {
                    val catTrack = openHit.toLegalCatalogTrack()
                    ResolvedJspfTrack(
                        entry = entry,
                        source = JspfResolutionSource.OPEN_CATALOG,
                        playableTrack = catTrack.toTrack(),
                        attribution = catTrack.attributionText
                    )
                } else {
                    ResolvedJspfTrack(entry = entry, source = JspfResolutionSource.UNRESOLVED)
                }
            } else {
                ResolvedJspfTrack(entry = entry, source = JspfResolutionSource.UNRESOLVED)
            }
        }
    }

    internal fun findBestLocalMatch(title: String, artist: String, localTracks: List<Track>): Track? {
        val normTitle = normalizeForMatch(title)
        val normArtist = normalizeForMatch(artist)
        if (normTitle.isEmpty()) return null

        // 1. Exact normalized title + artist match
        localTracks.firstOrNull { t ->
            normalizeForMatch(t.title) == normTitle &&
                (normArtist.isEmpty() || normalizeForMatch(t.artist).contains(normArtist) || normArtist.contains(normalizeForMatch(t.artist)))
        }?.let { return it }

        // 2. Fuzzy title contains + artist overlap
        return localTracks.firstOrNull { t ->
            val lt = normalizeForMatch(t.title)
            val la = normalizeForMatch(t.artist)
            (lt.contains(normTitle) || normTitle.contains(lt)) &&
                normArtist.isNotEmpty() &&
                (la.contains(normArtist) || normArtist.contains(la))
        }
    }

    internal fun normalizeForMatch(text: String): String =
        text.lowercase()
            .replace(Regex("\\([^)]*\\)|\\[[^\\]]*\\]"), " ")
            .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
            .trim()
}
