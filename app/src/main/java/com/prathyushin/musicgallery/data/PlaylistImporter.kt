package com.prathyushin.musicgallery.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.model.TrackSource
import com.prathyushin.musicgallery.radio.AudioOutputRoute
import com.prathyushin.musicgallery.radio.BanditContextInput
import com.prathyushin.musicgallery.radio.OnDeviceLinUcbBandit
import com.prathyushin.musicgallery.radio.SmartQueueDatabase
import com.prathyushin.musicgallery.radio.StrategyArm
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import kotlin.math.abs

data class ImportRow(
    val title: String,
    val artist: String,
    val album: String?
)

data class ImportedCandidate(
    val track: Track,
    val provider: String,
    val confidence: Float = 0.7f
)

sealed interface MatchResult {
    data class Local(val row: ImportRow, val trackId: Long, val track: Track? = null) : MatchResult
    data class Catalog(val row: ImportRow, val hit: ImportedCandidate) : MatchResult
    data class Unmatched(val row: ImportRow) : MatchResult
}

interface CatalogSearcher {
    val providerName: String
    suspend fun search(title: String, artist: String): ImportedCandidate?
}

/**
 * Local-only RFC-4180 CSV parser for Spotify / Apple Music exports
 * (Exportify, TuneMyMusic, Soundiiz, etc.). No account or API key required.
 */
object CsvPlaylistParser {
    private const val MAX_IMPORT_ROWS = 5000

    fun parse(text: String): List<ImportRow> {
        val cleaned = text.removePrefix("\uFEFF")
        val rows = parseCsv(cleaned)
        if (rows.size < 2) return emptyList()
        val headers = rows[0].map { it.trim().lowercase() }
        fun idx(vararg names: String): Int =
            headers.indexOfFirst { h -> names.any { h.startsWith(it) } }

        val titleIdx = idx("track name", "song name", "title", "name", "track")
        val artistIdx = idx("artist name", "artist", "creator", "performer")
        val albumIdx = idx("album name", "album")
        if (titleIdx < 0 || artistIdx < 0) return emptyList()

        return rows.drop(1).mapNotNull { r ->
            val title = r.getOrNull(titleIdx)?.trim().orEmpty()
            val artist = r.getOrNull(artistIdx)
                ?.split(';', ',')
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            val album = if (albumIdx >= 0) r.getOrNull(albumIdx)?.trim()?.takeIf { it.isNotEmpty() } else null
            if (title.isEmpty()) null else ImportRow(title = title, artist = artist, album = album)
        }.take(MAX_IMPORT_ROWS)
    }

    private fun parseCsv(s: String): List<List<String>> {
        val out = ArrayList<List<String>>()
        var row = ArrayList<String>()
        val sb = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < s.length) {
            val ch = s[i]
            when {
                inQuotes && ch == '"' && s.getOrNull(i + 1) == '"' -> {
                    sb.append('"')
                    i++
                }
                ch == '"' -> inQuotes = !inQuotes
                !inQuotes && ch == ',' -> {
                    row.add(sb.toString())
                    sb.clear()
                }
                !inQuotes && (ch == '\n' || ch == '\r') -> {
                    if (ch == '\r' && s.getOrNull(i + 1) == '\n') i++
                    row.add(sb.toString())
                    sb.clear()
                    if (row.any { it.isNotBlank() }) out.add(row)
                    row = ArrayList()
                }
                else -> sb.append(ch)
            }
            i++
        }
        if (sb.isNotEmpty() || row.isNotEmpty()) {
            row.add(sb.toString())
            if (row.any { it.isNotBlank() }) out.add(row)
        }
        return out
    }
}

/**
 * Matches imported CSV rows against the local library via IndicSearchDatabase (`tracks_fts`),
 * then falls back to open/CC catalogs (Audius, Openverse, Internet Archive / FMA).
 * Anything still unmatched is preserved in a local "Wanted" list.
 */
class PlaylistImporter(
    private val localMatcher: (title: String, artist: String) -> Long?,
    private val localTracksById: Map<Long, Track> = emptyMap(),
    private val catalogs: List<CatalogSearcher> = emptyList(),
    private val sanitize: (String) -> String = { InputSanitizer.sanitizeSearchQuery(it) }
) {
    constructor(
        indicSearchDb: IndicSearchDatabase,
        localTracks: List<Track>,
        catalogs: List<CatalogSearcher> = OpenCatalogSearchers.defaultSearchers(),
        sanitize: (String) -> String = { InputSanitizer.sanitizeSearchQuery(it) }
    ) : this(
        localMatcher = { title, artist ->
            val q = buildSanitizedQuery(title, artist, sanitize)
            if (q == null) null else indicSearchDb.searchTrackIds(q, limit = 1).firstOrNull()
        },
        localTracksById = localTracks.associateBy { it.id },
        catalogs = catalogs,
        sanitize = sanitize
    )

    fun normalize(s: String): String = normalizeText(s)

    fun ftsQuery(title: String, artist: String): String? = buildSanitizedQuery(title, artist, sanitize)

    fun matchLocal(row: ImportRow): Long? {
        val normTitle = normalize(row.title)
        if (normTitle.isEmpty()) return null
        val normArtist = normalize(row.artist)
        return localMatcher(normTitle, normArtist)
    }

    suspend fun import(rows: List<ImportRow>): List<MatchResult> = rows.map { row ->
        val localId = matchLocal(row)
        if (localId != null) {
            return@map MatchResult.Local(row = row, trackId = localId, track = localTracksById[localId])
        }
        for (catalog in catalogs) {
            val hit = runCatching { catalog.search(row.title, row.artist) }.getOrNull()
            if (hit != null) {
                return@map MatchResult.Catalog(row = row, hit = hit)
            }
        }
        MatchResult.Unmatched(row)
    }

    companion object {
        // Android ICU-safe escaped character classes and bracket tokens
        private val PAREN_OR_BRACKET_REGEX = Regex("\\(.*?\\)|\\[.*?\\]")
        private val VERSION_SUFFIX_REGEX = Regex("\\s+-\\s+(remaster|live|feat).*")
        private val NON_ALNUM_SPACE_REGEX = Regex("[^\\p{L}\\p{M}\\p{N} ]")
        private val WHITESPACE_REGEX = Regex("\\s+")

        fun normalizeText(s: String): String = s.lowercase()
            .replace(PAREN_OR_BRACKET_REGEX, " ")
            .replace(VERSION_SUFFIX_REGEX, " ")
            .replace(NON_ALNUM_SPACE_REGEX, " ")
            .replace(WHITESPACE_REGEX, " ")
            .trim()

        internal fun buildSanitizedQuery(
            title: String,
            artist: String,
            sanitize: (String) -> String = { InputSanitizer.sanitizeSearchQuery(it) }
        ): String? {
            val toks = (normalizeText(title) + " " + normalizeText(artist))
                .split(' ')
                .map { sanitize(it).trim() }
                .filter { it.length > 1 }
                .distinct()
                .take(8)
            return if (toks.isEmpty()) null else toks.joinToString(" ")
        }
    }
}

/**
 * Open / Creative Commons catalog searchers (Audius, Openverse, Internet Archive)
 * used as a zero-API-key fallback for CSV tracks not found in the local FTS5 index.
 */
object OpenCatalogSearchers {

    fun defaultSearchers(): List<CatalogSearcher> = listOf(
        AudiusCatalogSearcher,
        OpenverseCatalogSearcher,
        InternetArchiveCatalogSearcher
    )

    private fun tokenOverlapScore(expectedTitle: String, expectedArtist: String, candTitle: String, candArtist: String): Float {
        val expTitleToks = PlaylistImporter.normalizeText(expectedTitle).split(' ').filter { it.length > 1 }.toSet()
        val candTitleToks = PlaylistImporter.normalizeText(candTitle).split(' ').filter { it.length > 1 }.toSet()
        if (expTitleToks.isEmpty() || candTitleToks.isEmpty()) return 0f
        val titleOverlap = expTitleToks.intersect(candTitleToks).size.toFloat() / expTitleToks.size.toFloat()
        if (titleOverlap < 0.5f) return 0f

        val expArtistToks = PlaylistImporter.normalizeText(expectedArtist).split(' ').filter { it.length > 1 }.toSet()
        val candArtistToks = PlaylistImporter.normalizeText(candArtist).split(' ').filter { it.length > 1 }.toSet()
        val artistOverlap = if (expArtistToks.isEmpty()) 0.5f else {
            expArtistToks.intersect(candArtistToks).size.toFloat() / expArtistToks.size.toFloat()
        }
        return (titleOverlap * 0.7f + artistOverlap * 0.3f).coerceIn(0f, 1f)
    }

    private fun LegalCatalogTrack.toImportedTrack(): Track {
        val stableId = -abs("${provider}:${id}:${streamUrl}".hashCode().toLong()).coerceAtMost(-1L)
        return Track(
            id = stableId,
            title = title,
            artist = artist,
            album = album.ifBlank { provider },
            durationMs = durationMs,
            artworkUri = artworkUrl,
            contentUri = streamUrl,
            folderName = provider,
            filePath = streamUrl,
            source = TrackSource.OpenCatalog(
                providerId = provider.uppercase(),
                remoteItemId = id
            ),
            stableTrackKey = "open:${provider.lowercase()}:$id"
        )
    }

    object AudiusCatalogSearcher : CatalogSearcher {
        override val providerName: String = "Audius"
        override suspend fun search(title: String, artist: String): ImportedCandidate? {
            val q = PlaylistImporter.buildSanitizedQuery(title, artist) ?: return null
            val hits = withTimeoutOrNull(2_400L) {
                AudiusCatalogClient.searchTracks(q, limit = 5).getOrNull()
            }.orEmpty()
            val best = hits
                .filter { StreamingQualityFilter.isEligibleStreamingTrack(it, allowUnknownDuration = true) }
                .map { it to tokenOverlapScore(title, artist, it.title, it.artist) }
                .filter { it.second >= 0.55f }
                .maxByOrNull { it.second }
                ?: return null
            return ImportedCandidate(
                track = best.first.toImportedTrack(),
                provider = providerName,
                confidence = best.second
            )
        }
    }

    object OpenverseCatalogSearcher : CatalogSearcher {
        override val providerName: String = "Openverse"
        override suspend fun search(title: String, artist: String): ImportedCandidate? {
            val q = PlaylistImporter.buildSanitizedQuery(title, artist) ?: return null
            val hits = withTimeoutOrNull(2_400L) {
                OpenverseAudioClient.searchAudio(q, pageSize = 5).getOrNull()?.map { it.toLegalCatalogTrack() }
            }.orEmpty()
            val best = hits
                .filter { StreamingQualityFilter.isEligibleStreamingTrack(it, allowUnknownDuration = true) }
                .map { it to tokenOverlapScore(title, artist, it.title, it.artist) }
                .filter { it.second >= 0.55f }
                .maxByOrNull { it.second }
                ?: return null
            return ImportedCandidate(
                track = best.first.toImportedTrack(),
                provider = providerName,
                confidence = best.second
            )
        }
    }

    object InternetArchiveCatalogSearcher : CatalogSearcher {
        override val providerName: String = "Internet Archive"
        override suspend fun search(title: String, artist: String): ImportedCandidate? {
            val q = PlaylistImporter.buildSanitizedQuery(title, artist) ?: return null
            val items = withTimeoutOrNull(2_800L) {
                OpenMusicCatalog.fetchCatalog(
                    category = OpenMusicCategory.FREE_MUSIC_ARCHIVE,
                    userQuery = q,
                    limit = 5,
                    page = 1
                ).getOrNull()
            }.orEmpty()
            val bestItem = items
                .map { it to tokenOverlapScore(title, artist, it.title, it.creator) }
                .filter { it.second >= 0.55f }
                .maxByOrNull { it.second }
                ?: return null
            val resolved = withTimeoutOrNull(2_500L) {
                OpenMusicCatalog.resolvePlayableTrack(bestItem.first).getOrNull()
            } ?: return null
            return ImportedCandidate(
                track = resolved,
                provider = providerName,
                confidence = bestItem.second
            )
        }
    }
}

/**
 * Cold-start taste-vector seeder for imported playlists.
 * Uses a weak prior reward of 0.25 (never counting as full plays) so real listening
 * data quickly outweighs imported priors.
 */
object PlaylistImportTasteSeeder {
    const val IMPORT_PRIOR_REWARD: Float = 0.25f
    const val IMPORT_SESSION_ID: String = "csv_import_prior"

    fun seedTaste(
        smartQueueDb: SmartQueueDatabase,
        matched: List<Track>,
        nowMs: Long = System.currentTimeMillis(),
        hourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY),
        dayOfWeek: Int = (Calendar.getInstance().get(Calendar.DAY_OF_WEEK) - 1).coerceIn(0, 6)
    ): Int {
        if (matched.isEmpty()) return 0
        val contextVec = BanditContextInput(
            hourOfDay = hourOfDay,
            dayOfWeek = dayOfWeek,
            outputRoute = AudioOutputRoute.SPEAKER,
            sessionEnergyEma = 0.55f,
            noveltyPref = 0.15f
        ).toUnitVector()

        val bandit = OnDeviceLinUcbBandit()
        runCatching { bandit.restoreSnapshots(smartQueueDb.loadBanditSnapshots()) }

        var seeded = 0
        for (track in matched) {
            val isRemote = track.isRemoteStream
            val armId = if (isRemote) {
                StrategyArm.ONLINE_SIMILAR_RECORDINGS.armId
            } else {
                StrategyArm.ARTIST_ALBUM_NEIGHBORHOOD.armId
            }
            val trackKey = track.resolvedStableKey().ifBlank { track.id.toString() }
            runCatching {
                smartQueueDb.recordTelemetryEvent(
                    sessionId = IMPORT_SESSION_ID,
                    trackId = trackKey,
                    sourceType = if (isRemote) 1 else 0,
                    startedAtMs = nowMs,
                    listenDurationMs = 0L, // Weak prior only — never counts as a full play
                    trackDurationMs = track.durationMs.coerceAtLeast(0L),
                    skipLatencyMs = null,
                    seekBackCount = 0,
                    immediateReplay = 0,
                    queuedNext = false,
                    explicitLike = 0,
                    prevTrackCompleted = false,
                    armId = armId,
                    contextVec = contextVec,
                    computedReward = IMPORT_PRIOR_REWARD,
                    excludedFromTaste = false
                )
                bandit.update(arm = armId, x = contextVec, reward = IMPORT_PRIOR_REWARD)
                seeded++
            }
        }
        if (seeded > 0) {
            runCatching { smartQueueDb.saveBanditSnapshots(bandit.exportSnapshots()) }
        }
        return seeded
    }
}

/**
 * Local-only persistence for unmatched CSV tracks ("Wanted" list).
 */
object WantedTracksStore {
    private const val PREFS_NAME = "music_gallery_wanted_tracks"
    private const val KEY_ITEMS = "wanted_rows_json"
    private const val MAX_WANTED = 1000

    fun load(context: Context): List<ImportRow> {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_ITEMS, null)
            .orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val title = obj.optString("title").trim()
                    if (title.isNotEmpty()) {
                        add(
                            ImportRow(
                                title = title,
                                artist = obj.optString("artist").trim(),
                                album = obj.optString("album").trim().takeIf { it.isNotEmpty() }
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    fun addAll(context: Context, rows: List<ImportRow>): List<ImportRow> {
        if (rows.isEmpty()) return load(context)
        val existing = load(context)
        val merged = LinkedHashMap<String, ImportRow>()
        for (r in existing + rows) {
            val key = "${PlaylistImporter.normalizeText(r.title)}|${PlaylistImporter.normalizeText(r.artist)}"
            if (key.isNotBlank() && key !in merged) {
                merged[key] = r
            }
        }
        val finalList = merged.values.toList().takeLast(MAX_WANTED)
        save(context, finalList)
        return finalList
    }

    fun clear(context: Context) {
        save(context, emptyList())
    }

    private fun save(context: Context, rows: List<ImportRow>) {
        val arr = JSONArray()
        for (r in rows) {
            arr.put(
                JSONObject().apply {
                    put("title", r.title)
                    put("artist", r.artist)
                    if (!r.album.isNullOrBlank()) put("album", r.album)
                }
            )
        }
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ITEMS, arr.toString())
            .apply()
    }
}

data class CsvImportSummary(
    val playlistName: String,
    val totalRows: Int,
    val localMatches: List<Track>,
    val catalogMatches: List<ImportedCandidate>,
    val unmatchedRows: List<ImportRow>,
    val seededTasteCount: Int,
    val orderedCatalogIds: List<Long> = emptyList()
) {
    val allMatchedTracks: List<Track>
        get() = (localMatches + catalogMatches.map { it.track }).distinctBy { it.id }
}

/**
 * End-to-end Android URI runner for importing Spotify/Apple Music CSV exports locally.
 */
object PlaylistImportUriRunner {

    suspend fun importCsvUri(
        context: Context,
        uri: Uri,
        localTracks: List<Track>,
        maxCatalogLookups: Int = 40
    ): CsvImportSummary {
        val rawCsv = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
        val playlistName = resolveDisplayName(context, uri)
            .substringBeforeLast('.')
            .trim()
            .ifBlank { "Imported Playlist" }

        val rows = CsvPlaylistParser.parse(rawCsv)
        if (rows.isEmpty()) {
            return CsvImportSummary(
                playlistName = playlistName,
                totalRows = 0,
                localMatches = emptyList(),
                catalogMatches = emptyList(),
                unmatchedRows = emptyList(),
                seededTasteCount = 0
            )
        }

        val indicDb = IndicSearchDatabase(context.applicationContext)
        val localById = localTracks.associateBy { it.id }
        val catalogSearchers = OpenCatalogSearchers.defaultSearchers()
        val importer = PlaylistImporter(
            indicSearchDb = indicDb,
            localTracks = localTracks,
            catalogs = emptyList()
        )

        val localMatches = mutableListOf<Track>()
        val catalogMatches = mutableListOf<ImportedCandidate>()
        val unmatchedRows = mutableListOf<ImportRow>()
        val orderedCatalogIds = mutableListOf<Long>()
        var catalogAttempts = 0

        TrackResolverStore(context.applicationContext).use { resolverStore ->
            runCatching {
                resolverStore.migrateWanted(WantedTracksStore.load(context.applicationContext))
            }
            for (row in rows) {
                val catalogId = runCatching { resolverStore.upsert(row) }.getOrDefault(-1L)
                if (catalogId > 0L) {
                    orderedCatalogIds += catalogId
                }
                val localId = importer.matchLocal(row)
                val localTrack = if (localId != null) localById[localId] else null
                if (localTrack != null) {
                    localMatches += localTrack
                    if (catalogId > 0L) {
                        runCatching {
                            resolverStore.addSource(
                                catalogId = catalogId,
                                kind = TrackResolverStore.SOURCE_LOCAL,
                                uri = localTrack.contentUri.toString()
                            )
                        }
                    }
                    continue
                }
                var foundCatalog: ImportedCandidate? = null
                if (catalogAttempts < maxCatalogLookups) {
                    catalogAttempts++
                    for (searcher in catalogSearchers) {
                        val hit = runCatching { searcher.search(row.title, row.artist) }.getOrNull()
                        if (hit != null) {
                            foundCatalog = hit
                            break
                        }
                    }
                }
                if (foundCatalog != null) {
                    catalogMatches += foundCatalog
                    if (catalogId > 0L) {
                        runCatching {
                            resolverStore.addSource(
                                catalogId = catalogId,
                                kind = TrackResolverStore.SOURCE_CC_CATALOG,
                                uri = foundCatalog.track.contentUri.toString()
                            )
                        }
                    }
                } else {
                    unmatchedRows += row
                }
            }
        }

        indicDb.close()

        if (unmatchedRows.isNotEmpty()) {
            WantedTracksStore.addAll(context.applicationContext, unmatchedRows)
        }

        val allMatched = (localMatches + catalogMatches.map { it.track }).distinctBy { it.id }
        val seededCount = if (allMatched.isNotEmpty()) {
            runCatching {
                PlaylistImportTasteSeeder.seedTaste(
                    smartQueueDb = SmartQueueDatabase.getInstance(context.applicationContext),
                    matched = allMatched
                )
            }.getOrDefault(0)
        } else {
            0
        }

        return CsvImportSummary(
            playlistName = playlistName,
            totalRows = rows.size,
            localMatches = localMatches.distinctBy { it.id },
            catalogMatches = catalogMatches.distinctBy { it.track.id },
            unmatchedRows = unmatchedRows,
            seededTasteCount = seededCount,
            orderedCatalogIds = orderedCatalogIds
        )
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val name = c.getString(0)
                    if (!name.isNullOrBlank()) return name
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "Imported Playlist"
    }
}
