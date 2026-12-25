package com.prathyushin.musicgallery.data

import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.radio.CanonicalTrackMatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.net.URLEncoder

enum class LinkMatchSource(val label: String) {
    LOCAL_LIBRARY("Found in Local Library"),
    OPEN_CATALOG("Available on Open Music"),
    EXTERNAL_ONLY("External Link Only")
}

data class ResolvedMusicLink(
    val originalUrl: String,
    val title: String,
    val artist: String,
    val thumbnailUrl: String = "",
    val matchSource: LinkMatchSource,
    val playableTrack: Track? = null,
    val attribution: String = "",
    val fallbackOpenUrl: String = ""
)

/**
 * Legal "Paste Any Music Link" Resolver.
 * Uses Songlink/Odesli public metadata lookup and MusicBrainz URL Lookup (zero scraping)
 * to identify a pasted music URL and match it against the user's local library or open CC catalogs.
 */
object MusicLinkResolver {
    private const val SONGLINK_ENDPOINT = "https://api.song.link/v1-alpha.1/links"
    private const val MB_URL_ENDPOINT = "https://musicbrainz.org/ws/2/url"

    suspend fun resolveMusicUrl(
        rawUrl: String,
        localTracks: List<Track>
    ): Result<ResolvedMusicLink> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanUrl = rawUrl.trim()
            require(InputSanitizer.isSafePublicHttpsUrl(cleanUrl)) {
                "Paste a valid public https:// music link."
            }

            // 1. Resolve canonical metadata via Songlink/Odesli (zero API key)
            val meta = resolveViaSonglink(cleanUrl) ?: resolveViaMusicBrainz(cleanUrl)
                ?: throw IllegalStateException("Couldn't identify track metadata for that link.")

            // 2. Priority 1: Check user's local offline library
            val localMatch = JspfPlaylistResolver.findBestLocalMatch(meta.title, meta.artist, localTracks)
            if (localMatch != null) {
                return@runCatching ResolvedMusicLink(
                    originalUrl = cleanUrl,
                    title = meta.title,
                    artist = meta.artist,
                    thumbnailUrl = meta.thumbnailUrl,
                    matchSource = LinkMatchSource.LOCAL_LIBRARY,
                    playableTrack = localMatch,
                    attribution = "Ready to play offline from your Music Gallery library"
                )
            }

            // 3. Priority 2: Search all open catalogs in parallel (Openverse, Internet Archive / FMA, Audius)
            val openQuery = "${meta.title} ${meta.artist}".trim()
            val candidates = coroutineScope {
                listOf(
                    async {
                        withTimeoutOrNull(3_000L) {
                            OpenverseAudioClient.searchAudio(openQuery, pageSize = 4)
                                .getOrNull().orEmpty()
                                .map { it.toLegalCatalogTrack() }
                        }.orEmpty()
                    },
                    async {
                        withTimeoutOrNull(3_000L) {
                            AudiusCatalogClient.searchTracks(openQuery, limit = 4)
                                .getOrNull().orEmpty()
                        }.orEmpty()
                    },
                    async {
                        withTimeoutOrNull(3_200L) {
                            OpenMusicCatalog.fetchCatalog(
                                category = OpenMusicCategory.FREE_MUSIC_ARCHIVE,
                                userQuery = openQuery,
                                limit = 3
                            ).getOrNull().orEmpty().mapNotNull { item ->
                                OpenMusicCatalog.resolvePlayableTrack(item).getOrNull()?.let { t ->
                                    LegalCatalogTrack(
                                        id = item.identifier,
                                        provider = "Free Music Archive",
                                        title = item.title,
                                        artist = item.creator,
                                        album = item.licenseBadge,
                                        durationMs = t.durationMs,
                                        streamUrl = t.contentUri.orEmpty(),
                                        artworkUrl = item.artworkUrl,
                                        licenseBadge = item.licenseBadge,
                                        attributionText = "${item.title} by ${item.creator} (${item.licenseBadge}) via Free Music Archive",
                                        downloadAllowed = true
                                    )
                                }
                            }
                        }.orEmpty()
                    }
                ).awaitAll().flatten()
            }
            val bestOpen = candidates
                .map { candidate ->
                    val score = CanonicalTrackMatcher.similarityScore(
                        titleA = meta.title,
                        artistA = meta.artist,
                        durationMsA = 0L,
                        titleB = candidate.title,
                        artistB = candidate.artist,
                        durationMsB = candidate.durationMs
                    )
                    candidate to score
                }
                .maxByOrNull { it.second }
                ?.takeIf { it.second >= 0.35f }
                ?.first

            if (bestOpen != null) {
                return@runCatching ResolvedMusicLink(
                    originalUrl = cleanUrl,
                    title = meta.title,
                    artist = meta.artist,
                    thumbnailUrl = meta.thumbnailUrl.ifBlank { bestOpen.artworkUrl },
                    matchSource = LinkMatchSource.OPEN_CATALOG,
                    playableTrack = bestOpen.toTrack(),
                    attribution = "${bestOpen.provider} · ${bestOpen.attributionText.ifBlank { bestOpen.licenseBadge }}",
                    fallbackOpenUrl = meta.pageUrl.ifBlank { cleanUrl }
                )
            }

            // 4. Priority 3: Clean external handoff (never scrape)
            ResolvedMusicLink(
                originalUrl = cleanUrl,
                title = meta.title,
                artist = meta.artist,
                thumbnailUrl = meta.thumbnailUrl,
                matchSource = LinkMatchSource.EXTERNAL_ONLY,
                playableTrack = null,
                attribution = "Not in your local library or open catalogs. Open in your installed app.",
                fallbackOpenUrl = meta.pageUrl.ifBlank { cleanUrl }
            )
        }
    }

    internal data class LinkMetadata(
        val title: String,
        val artist: String,
        val thumbnailUrl: String = "",
        val pageUrl: String = ""
    )

    private fun resolveViaSonglink(url: String): LinkMetadata? = runCatching {
        val apiUrl = "$SONGLINK_ENDPOINT?url=${URLEncoder.encode(url, "UTF-8")}"
        parseSonglinkJson(httpGetJson(apiUrl))
    }.getOrNull()

    private fun resolveViaMusicBrainz(url: String): LinkMetadata? {
        if (!NetworkRateLimiter.allowRequest("musicbrainz_url", minIntervalMs = 1_100L)) return null
        return runCatching {
            val apiUrl = "$MB_URL_ENDPOINT?resource=${URLEncoder.encode(url, "UTF-8")}&inc=recording-rels+release-rels&fmt=json"
            parseMusicBrainzUrlJson(httpGetJson(apiUrl))
        }.getOrNull()
    }

    internal fun parseSonglinkJson(rawJson: String): LinkMetadata? {
        val root = JSONObject(rawJson)
        val entities = root.optJSONObject("entitiesByUniqueId") ?: return null
        val uniqueId = root.optString("entityUniqueId").trim()
        val chosen = if (uniqueId.isNotEmpty()) {
            entities.optJSONObject(uniqueId)
        } else {
            val keys = entities.keys()
            if (keys.hasNext()) entities.optJSONObject(keys.next()) else null
        } ?: return null

        val title = chosen.optString("title").trim()
        val artist = chosen.optString("artistName").trim()
        if (title.isEmpty()) return null
        return LinkMetadata(
            title = title,
            artist = artist.ifBlank { "Unknown Artist" },
            thumbnailUrl = chosen.optString("thumbnailUrl").trim(),
            pageUrl = root.optString("pageUrl").trim()
        )
    }

    internal fun parseMusicBrainzUrlJson(rawJson: String): LinkMetadata? {
        val root = JSONObject(rawJson)
        val relations = root.optJSONArray("relations") ?: return null
        for (i in 0 until relations.length()) {
            val rel = relations.optJSONObject(i) ?: continue
            val recording = rel.optJSONObject("recording")
            val release = rel.optJSONObject("release")
            val title = recording?.optString("title")?.trim().orEmpty()
                .ifBlank { release?.optString("title")?.trim().orEmpty() }
            if (title.isNotEmpty()) {
                return LinkMetadata(
                    title = title,
                    artist = "MusicBrainz Match",
                    pageUrl = root.optString("resource").trim()
                )
            }
        }
        return null
    }
}
