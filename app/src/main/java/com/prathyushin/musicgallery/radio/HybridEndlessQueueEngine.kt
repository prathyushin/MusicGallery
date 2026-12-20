package com.prathyushin.musicgallery.radio

import com.prathyushin.musicgallery.data.AudiusCatalogClient
import com.prathyushin.musicgallery.data.FreeMusicMegaAggregator
import com.prathyushin.musicgallery.data.InputSanitizer
import com.prathyushin.musicgallery.data.OpenMusicCatalog
import com.prathyushin.musicgallery.data.OpenMusicCategory
import com.prathyushin.musicgallery.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

/**
 * Endless hybrid queue engine for online/open-source playback.
 *
 * When the user plays an online open-source track (Audius, Internet Archive, ccMixter, etc.),
 * this engine:
 *  1. Builds discovery queries from the seed track + the user's listening profile & [AlgorithmConfig].
 *  2. Fetches fresh online open-source candidates with rotating offsets/pages so the stream never ends.
 *  3. Scores and ranks both online candidates and matching offline library tracks using the user's
 *     listening experience algorithm (artist/genre affinity, duration/energy smoothness, favorite &
 *     top-artist taste boosts, skip-learning penalties, and artist diversity window).
 *  4. Blends online songs with matching offline songs seamlessly into an endless queue batch.
 */
object HybridEndlessQueueEngine {

    private val STOP_WORDS = setOf(
        "the", "and", "for", "with", "from", "feat", "ft", "official", "audio", "video",
        "music", "song", "track", "remix", "version", "mix", "edit", "live", "radio",
        "open", "audius", "stream", "cc", "by", "nc", "sa", "nd", "license", "unknown",
        "artist", "album", "free", "archive", "public", "domain", "original", "mp3", "hq", "hd"
    )

    private val ROTATING_DISCOVERY_SEEDS = listOf(
        "lofi chill",
        "indie pop",
        "malayalam",
        "hindi",
        "electronic ambient",
        "acoustic folk",
        "hip hop beats",
        "jazz groove",
        "tamil",
        "synthwave",
        "deep house",
        "chillwave",
        "dream pop",
        "soul rnb",
        "instrumental beats",
        "indie rock",
        "melodic techno",
        "soft piano",
        "retro funk",
        "bedroom pop",
        "ambient downtempo",
        "cinematic chill",
        "late night vibes",
        "acoustic indie"
    )

    internal fun computeRotatedOffset(pageIndex: Int, step: Int = 15, cycleWindow: Int = 240): Int {
        val safePage = pageIndex.coerceAtLeast(0)
        return (safePage * step) % cycleWindow
    }

    fun isOnlineTrack(track: Track): Boolean {
        if (track.id < 0L) return true
        val uri = track.contentUri.orEmpty()
        return uri.startsWith("http://", ignoreCase = true) || uri.startsWith("https://", ignoreCase = true)
    }

    fun isLiveRadioTrack(track: Track): Boolean {
        return track.album.equals("Live Radio", ignoreCase = true) ||
            track.folderName.equals("Live Radio", ignoreCase = true)
    }

    internal fun extractMeaningfulTokens(text: String): Set<String> {
        return text.lowercase()
            .replace(Regex("""[^\p{L}\p{N}\s]"""), " ")
            .split(Regex("""\s+"""))
            .filter { it.length >= 3 && it !in STOP_WORDS }
            .toSet()
    }

    /**
     * Produces prioritized online search queries for endless refill based on the playing track,
     * the user's top listened artists, their [AlgorithmConfig], and the current refill [pageIndex].
     */
    fun buildDiscoveryQueries(
        seed: Track,
        topArtistNames: List<String> = emptyList(),
        config: AlgorithmConfig = AlgorithmConfig(),
        pageIndex: Int = 0
    ): List<String> {
        val queries = LinkedHashSet<String>()
        val cleanArtist = InputSanitizer.sanitizeSearchQuery(seed.artist, 60)
            .takeUnless {
                it.isBlank() ||
                    it.equals("Open Music Artist", ignoreCase = true) ||
                    it.equals("Audius Artist", ignoreCase = true) ||
                    it.equals("Unknown Artist", ignoreCase = true)
            }
        val cleanAlbumGenre = InputSanitizer.sanitizeSearchQuery(
            seed.album
                .replace("Open Music", "", ignoreCase = true)
                .replace("Audius", "", ignoreCase = true)
                .replace("·", " "),
            40
        ).takeIf { it.length >= 3 && it.lowercase() !in STOP_WORDS }

        val titleKeywords = extractMeaningfulTokens(seed.title).take(2).joinToString(" ")
        val topArtist = topArtistNames
            .asSequence()
            .map { InputSanitizer.sanitizeSearchQuery(it, 50) }
            .filter { it.length >= 3 && !it.equals("Unknown Artist", ignoreCase = true) }
            .drop(pageIndex % topArtistNames.size.coerceAtLeast(1))
            .firstOrNull()

        when (config.radioMode) {
            RadioEngineMode.ARTIST_DEEP_DIVE -> {
                if (cleanArtist != null) queries += cleanArtist
                if (cleanAlbumGenre != null) queries += cleanAlbumGenre
                if (topArtist != null) queries += topArtist
                if (titleKeywords.isNotBlank()) queries += titleKeywords
            }
            RadioEngineMode.DISCOVERY_EXPLORER -> {
                if (cleanAlbumGenre != null) queries += cleanAlbumGenre
                if (titleKeywords.isNotBlank()) queries += titleKeywords
                queries += ROTATING_DISCOVERY_SEEDS[pageIndex % ROTATING_DISCOVERY_SEEDS.size]
                if (cleanArtist != null) queries += cleanArtist
            }
            RadioEngineMode.ACOUSTIC_TWIN -> {
                if (cleanAlbumGenre != null) queries += cleanAlbumGenre
                if (cleanArtist != null) queries += cleanArtist
                if (titleKeywords.isNotBlank()) queries += titleKeywords
                if (topArtist != null) queries += topArtist
            }
            RadioEngineMode.BALANCED -> {
                if (pageIndex % 2 == 0) {
                    if (cleanArtist != null) queries += cleanArtist
                    if (cleanAlbumGenre != null) queries += cleanAlbumGenre
                    if (topArtist != null) queries += topArtist
                    if (titleKeywords.isNotBlank()) queries += titleKeywords
                } else {
                    if (cleanAlbumGenre != null) queries += cleanAlbumGenre
                    if (topArtist != null) queries += topArtist
                    if (titleKeywords.isNotBlank()) queries += titleKeywords
                    if (cleanArtist != null) queries += cleanArtist
                }
            }
        }

        // Always include a rotating open discovery seed and trending fallback so pagination never dries up
        queries += ROTATING_DISCOVERY_SEEDS[(pageIndex + 1) % ROTATING_DISCOVERY_SEEDS.size]
        queries += "" // Audius trending fallback
        return queries.toList()
    }

    /**
     * Computes how well a candidate track (online or offline) matches the seed track and
     * the user's listening experience profile.
     */
    fun scoreCandidate(
        seed: Track,
        candidate: Track,
        topArtistNames: Set<String>,
        favoriteIds: Set<Long>,
        skippedArtists: Set<String>,
        config: AlgorithmConfig
    ): Double {
        val seedTokens = extractMeaningfulTokens("${seed.title} ${seed.artist} ${seed.album}")
        val candTokens = extractMeaningfulTokens("${candidate.title} ${candidate.artist} ${candidate.album}")
        val candArtistNorm = candidate.artist.trim().lowercase()
        val seedArtistNorm = seed.artist.trim().lowercase()

        var score = 0.0

        // 1. Artist match (scaled by metadata weight)
        val sameArtist = candArtistNorm.isNotBlank() && candArtistNorm == seedArtistNorm
        if (sameArtist) {
            score += 0.55 * (0.6 + config.radioMode.metadataWeight)
        } else if (candArtistNorm.isNotBlank() && seedArtistNorm.isNotBlank() &&
            (candArtistNorm.contains(seedArtistNorm) || seedArtistNorm.contains(candArtistNorm))
        ) {
            score += 0.35 * (0.6 + config.radioMode.metadataWeight)
        }

        // 2. Genre / album / title keyword overlap (vibe & language match)
        if (seedTokens.isNotEmpty() && candTokens.isNotEmpty()) {
            val shared = seedTokens.count { it in candTokens }
            if (shared > 0) {
                val jaccard = shared.toDouble() / (seedTokens.size + candTokens.size - shared).coerceAtLeast(1)
                score += jaccard * (0.95 + config.radioMode.acousticWeight * 0.4)
            }
        }

        // 3. Duration / pacing smoothness (when smoothEnergyTransitions is enabled)
        if (config.smoothEnergyTransitions && seed.durationMs > 30_000L && candidate.durationMs > 30_000L) {
            val diffSec = abs(seed.durationMs - candidate.durationMs) / 1000.0
            score += when {
                diffSec <= 25.0 -> 0.22
                diffSec <= 60.0 -> 0.12
                diffSec > 240.0 -> -0.10
                else -> 0.0
            }
        }

        // 4. Listening profile taste boost (top artists + favorites)
        if (candArtistNorm in topArtistNames) {
            score += 0.28 * (0.5 + config.radioMode.metadataWeight)
        }
        if (candidate.id in favoriteIds) {
            score += 0.20
        }

        // 5. Discovery boost for fresh non-same-artist tracks in discovery mode
        if (!sameArtist && isOnlineTrack(candidate)) {
            score += config.radioMode.discoveryBoost * 0.6
        }

        // 6. Skip learning penalty
        if (config.skipLearningEnabled && candArtistNorm in skippedArtists) {
            score -= 0.45
        }

        return score
    }

    /**
     * Ranks and interleaves online open-source candidates with matching offline library tracks
     * while enforcing [AlgorithmConfig.artistDiversityWindow] and excluding already-queued IDs.
     *
     * Ratio: ~2–3 online tracks per 1 matching offline track (when matching offline tracks exist),
     * keeping the queue online-driven while smoothly weaving in matching local songs.
     */
    fun blendOnlineAndOffline(
        seed: Track,
        onlineCandidates: List<Track>,
        offlineLibrary: List<Track>,
        excludedIds: Set<Long>,
        topArtistNames: List<String> = emptyList(),
        favoriteIds: Set<Long> = emptySet(),
        skippedArtists: Set<String> = emptySet(),
        config: AlgorithmConfig = AlgorithmConfig(),
        batchSize: Int = 10
    ): List<Track> {
        val topArtistSet = topArtistNames.map { it.trim().lowercase() }.filter { it.isNotBlank() }.toSet()
        val skippedSet = skippedArtists.map { it.trim().lowercase() }.filter { it.isNotBlank() }.toSet()
        val blockedIds = excludedIds + seed.id

        val rankedOnline = onlineCandidates
            .asSequence()
            .filter { it.id !in blockedIds && !isLiveRadioTrack(it) }
            .distinctBy { it.id }
            .map { track ->
                track to scoreCandidate(seed, track, topArtistSet, favoriteIds, skippedSet, config)
            }
            .sortedByDescending { it.second }
            .map { it.first }
            .toMutableList()

        val scoredOffline = offlineLibrary
            .asSequence()
            .filter { it.id !in blockedIds && !isOnlineTrack(it) }
            .distinctBy { it.id }
            .map { track ->
                track to scoreCandidate(seed, track, topArtistSet, favoriteIds, skippedSet, config)
            }
            .filter { it.second >= 0.22 } // Only blend offline songs that genuinely match the vibe/taste
            .sortedByDescending { it.second }
            .map { it.first }
            .toMutableList()

        val result = ArrayList<Track>(batchSize)
        val recentArtists = ArrayDeque<String>()
        val diversityWindow = config.artistDiversityWindow.coerceIn(1, 8)
        val usedIds = HashSet<Long>(blockedIds)

        fun pickRespectingDiversity(pool: MutableList<Track>): Track? {
            if (pool.isEmpty()) return null
            val idx = pool.indexOfFirst { cand ->
                cand.id !in usedIds && cand.artist.trim().lowercase() !in recentArtists
            }
            val chosenIdx = if (idx >= 0) idx else pool.indexOfFirst { it.id !in usedIds }
            if (chosenIdx < 0) return null
            val chosen = pool.removeAt(chosenIdx)
            usedIds.add(chosen.id)
            val normArtist = chosen.artist.trim().lowercase()
            if (normArtist.isNotBlank()) {
                recentArtists.addLast(normArtist)
                while (recentArtists.size > diversityWindow) {
                    recentArtists.removeFirst()
                }
            }
            return chosen
        }

        // Seed recentArtists with the currently playing artist so the very next track feels fresh
        // unless ARTIST_DEEP_DIVE is explicitly chosen
        if (config.radioMode != RadioEngineMode.ARTIST_DEEP_DIVE) {
            seed.artist.trim().lowercase().takeIf { it.isNotBlank() }?.let { recentArtists.addLast(it) }
        }

        var onlineStreak = 0
        while (result.size < batchSize && (rankedOnline.isNotEmpty() || scoredOffline.isNotEmpty())) {
            val shouldPickOffline = scoredOffline.isNotEmpty() &&
                (onlineStreak >= 2 || rankedOnline.isEmpty())
            val next = if (shouldPickOffline) {
                onlineStreak = 0
                pickRespectingDiversity(scoredOffline) ?: pickRespectingDiversity(rankedOnline)
            } else {
                onlineStreak++
                pickRespectingDiversity(rankedOnline) ?: pickRespectingDiversity(scoredOffline)
            }
            if (next == null) break
            result += next
        }

        return result
    }

    /**
     * Fetches the next endless batch of algorithm-matched online open-source tracks blended with
     * matching offline library tracks.
     */
    suspend fun fetchNextEndlessBatch(
        seed: Track,
        offlineLibrary: List<Track>,
        excludedIds: Set<Long>,
        topArtistNames: List<String> = emptyList(),
        favoriteIds: Set<Long> = emptySet(),
        skippedArtists: Set<String> = emptySet(),
        config: AlgorithmConfig = AlgorithmConfig(),
        pageIndex: Int = 0,
        batchSize: Int = 10
    ): List<Track> = withContext(Dispatchers.IO) {
        if (isLiveRadioTrack(seed)) return@withContext emptyList()

        val queries = buildDiscoveryQueries(seed, topArtistNames, config, pageIndex)
        val collectedOnline = LinkedHashMap<Long, Track>()
        // Rotating offset never freezes at 180, allowing truly infinite multi-hour journeys
        val offset = computeRotatedOffset(pageIndex)
        val recencyExcluded = if (excludedIds.size > 80) {
            excludedIds.toList().takeLast(80).toSet()
        } else {
            excludedIds
        }

        for ((idx, query) in queries.withIndex()) {
            if (collectedOnline.size >= batchSize * 2) break
            val fetched = if (idx == 0) {
                // First pass pulls from the unified multi-catalog mega-aggregator
                FreeMusicMegaAggregator.fetchUnifiedPage(
                    query = query,
                    pageIndex = (pageIndex % 25) + 1,
                    limitPerSource = 12
                ).getOrNull().orEmpty()
            } else {
                AudiusCatalogClient.searchTracks(
                    query = query,
                    limit = 20,
                    offset = offset
                ).getOrNull().orEmpty()
            }
            for (catTrack in fetched) {
                val track = catTrack.toTrack()
                if (track.id !in recencyExcluded && track.id != seed.id) {
                    collectedOnline.putIfAbsent(track.id, track)
                }
            }
        }

        // Secondary open-source fallback (Internet Archive) if online pool is running thin
        if (collectedOnline.size < batchSize) {
            val categories = OpenMusicCategory.entries
            val cat = categories[pageIndex % categories.size]
            val archiveItems = OpenMusicCatalog.fetchCatalog(
                category = cat,
                userQuery = "",
                limit = 10,
                page = ((pageIndex / categories.size) % 20) + 1
            ).getOrNull().orEmpty()
            for (item in archiveItems.take(6)) {
                val resolved = OpenMusicCatalog.resolvePlayableTrack(item).getOrNull() ?: continue
                if (resolved.id !in recencyExcluded && resolved.id != seed.id) {
                    collectedOnline.putIfAbsent(resolved.id, resolved)
                }
            }
        }

        // Tertiary fresh-seed trending guarantee so pagination never dries up
        if (collectedOnline.size < batchSize / 2) {
            val freshSeed = ROTATING_DISCOVERY_SEEDS[(pageIndex + 7) % ROTATING_DISCOVERY_SEEDS.size]
            val fallbackFetched = AudiusCatalogClient.searchTracks(
                query = freshSeed,
                limit = 20,
                offset = 0
            ).getOrNull().orEmpty()
            for (catTrack in fallbackFetched) {
                val track = catTrack.toTrack()
                if (track.id != seed.id) {
                    collectedOnline.putIfAbsent(track.id, track)
                }
            }
        }

        val blended = blendOnlineAndOffline(
            seed = seed,
            onlineCandidates = collectedOnline.values.toList(),
            offlineLibrary = offlineLibrary,
            excludedIds = recencyExcluded,
            topArtistNames = topArtistNames,
            favoriteIds = favoriteIds,
            skippedArtists = skippedArtists,
            config = config,
            batchSize = batchSize
        )

        if (blended.isNotEmpty()) {
            blended
        } else {
            // Never return an empty dead-end: fall back to relaxed online pool or shuffled offline tracks
            val relaxedOnline = collectedOnline.values
                .filter { it.id != seed.id }
                .shuffled()
                .take(batchSize)
            if (relaxedOnline.isNotEmpty()) {
                relaxedOnline
            } else {
                offlineLibrary
                    .filter { it.id != seed.id && !isOnlineTrack(it) }
                    .shuffled()
                    .take(batchSize)
            }
        }
    }
}
