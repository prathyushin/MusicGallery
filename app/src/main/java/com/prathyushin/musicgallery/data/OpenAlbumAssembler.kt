package com.prathyushin.musicgallery.data

import com.prathyushin.musicgallery.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap

/**
 * A complete multi-track open-license album or public-domain/CC film soundtrack
 * assembled from legal open catalogs (Internet Archive, Free Music Archive, etc.).
 */
data class OpenAlbumRelease(
    val albumId: String,
    val title: String,
    val artist: String,
    val year: Int = 0,
    val sourceBadge: String,
    val licenseBadge: String,
    val artworkUrl: String,
    val tracks: List<Track>,
    val totalDurationMs: Long = tracks.sumOf { it.durationMs },
    val downloads: Long = 0L,
    val isSoundtrack: Boolean = false,
    val downloadAllowed: Boolean = true
) {
    val trackCount: Int get() = tracks.size
}

/**
 * Discovers and assembles complete multi-track albums and film soundtracks from legal open catalogs
 * instead of discarding sibling tracks from multi-file releases.
 */
object OpenAlbumAssembler {
    private const val CACHE_TTL_MS = 10 * 60 * 1000L
    private val albumCache = ConcurrentHashMap<String, Pair<Long, List<OpenAlbumRelease>>>()

    private val SOUNDTRACK_HINT_REGEX = Regex(
        """\b(soundtrack|ost|original\s*score|film\s*score|motion\s*picture|cinema|movie)\b""",
        RegexOption.IGNORE_CASE
    )

    /**
     * Fetches complete multi-track (>= 2 full-length tracks) open-license albums and soundtracks,
     * filtered for >= 60s full songs and zero religious content.
     */
    suspend fun fetchFeaturedOpenAlbums(
        query: String = "",
        limit: Int = 8
    ): Result<List<OpenAlbumRelease>> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanQuery = InputSanitizer.sanitizeSearchQuery(query)
            val cacheKey = "${cleanQuery.lowercase()}|$limit"
            val now = System.currentTimeMillis()
            albumCache[cacheKey]?.let { (ts, cached) ->
                if (now - ts < CACHE_TTL_MS && cached.isNotEmpty()) return@runCatching cached
            }

            val seedItems = coroutineScope {
                val fmaJob = async {
                    withTimeoutOrNull(3_500L) {
                        OpenMusicCatalog.fetchCatalog(
                            category = OpenMusicCategory.FREE_MUSIC_ARCHIVE,
                            userQuery = cleanQuery,
                            limit = 10,
                            page = 1
                        ).getOrNull().orEmpty().map { it to "Free Music Archive" }
                    }.orEmpty()
                }
                val soundtrackJob = async {
                    withTimeoutOrNull(3_500L) {
                        val stQuery = if (cleanQuery.isBlank()) "soundtrack album" else cleanQuery
                        OpenMusicCatalog.fetchCatalog(
                            category = OpenMusicCategory.POP_VOCAL,
                            userQuery = stQuery,
                            limit = 8,
                            page = 1
                        ).getOrNull().orEmpty().map { it to "Internet Archive" }
                    }.orEmpty()
                }
                (fmaJob.await() + soundtrackJob.await())
                    .distinctBy { it.first.identifier }
                    .filterNot { (item, _) ->
                        StreamingQualityFilter.containsReligiousContent(item.title, item.creator) ||
                            StreamingQualityFilter.isNonSongClip(item.title)
                    }
                    .take(10)
            }

            val assembled = coroutineScope {
                seedItems.map { (item, sourceBadge) ->
                    async {
                        withTimeoutOrNull(3_200L) {
                            val tracks = OpenMusicCatalog.resolveAllAlbumTracks(item, preferLossless = true)
                                .getOrNull()
                                .orEmpty()
                            if (tracks.size < 2) return@withTimeoutOrNull null
                            val soundtrack = SOUNDTRACK_HINT_REGEX.containsMatchIn(item.title) ||
                                SOUNDTRACK_HINT_REGEX.containsMatchIn(item.creator)
                            OpenAlbumRelease(
                                albumId = item.identifier,
                                title = item.title,
                                artist = item.creator,
                                sourceBadge = sourceBadge,
                                licenseBadge = item.licenseBadge,
                                artworkUrl = item.artworkUrl,
                                tracks = tracks,
                                totalDurationMs = tracks.sumOf { it.durationMs },
                                downloads = item.downloads,
                                isSoundtrack = soundtrack,
                                downloadAllowed = DownloadSecurityGuard.isPermittedOpenLicense(item.licenseBadge)
                            )
                        }
                    }
                }.awaitAll().filterNotNull()
            }

            val ranked = assembled
                .sortedWith(
                    compareByDescending<OpenAlbumRelease> { it.isSoundtrack }
                        .thenByDescending { it.downloads }
                        .thenByDescending { it.trackCount }
                )
                .take(limit)

            if (ranked.isNotEmpty()) {
                albumCache[cacheKey] = now to ranked
            }
            ranked
        }
    }

    /**
     * Formats total album runtime cleanly (e.g. "9 tracks · 34 min").
     */
    fun formatAlbumSummary(album: OpenAlbumRelease): String {
        val mins = (album.totalDurationMs / 60_000L).coerceAtLeast(1L)
        val kind = if (album.isSoundtrack) "Soundtrack" else "Album"
        return "$kind · ${album.trackCount} tracks · $mins min"
    }
}
