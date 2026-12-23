package com.prathyushin.musicgallery.radio

import com.prathyushin.musicgallery.data.AudiusCatalogClient
import com.prathyushin.musicgallery.data.FunkwhaleCatalogClient
import java.util.Calendar
import java.util.concurrent.ConcurrentHashMap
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

    // Real-time session feedback vectors (decayed in-memory momentum)
    private val sessionCompletedArtists = ConcurrentHashMap<String, Double>()
    private val sessionCompletedTokens = ConcurrentHashMap<String, Double>()
    private val sessionSkippedArtists = ConcurrentHashMap<String, Double>()
    private val sessionSkippedTokens = ConcurrentHashMap<String, Double>()

    fun recordCompletedTrack(track: Track) {
        decayMap(sessionCompletedArtists, 0.88)
        decayMap(sessionCompletedTokens, 0.88)
        val artist = track.artist.trim().lowercase()
        if (artist.isNotBlank()) {
            sessionCompletedArtists[artist] = ((sessionCompletedArtists[artist] ?: 0.0) + 1.0).coerceAtMost(3.0)
            sessionSkippedArtists.remove(artist)
        }
        extractMeaningfulTokens("${track.title} ${track.album}").forEach { tok ->
            sessionCompletedTokens[tok] = ((sessionCompletedTokens[tok] ?: 0.0) + 0.6).coerceAtMost(2.5)
        }
    }

    fun recordEarlySkip(track: Track) {
        decayMap(sessionSkippedArtists, 0.90)
        decayMap(sessionSkippedTokens, 0.90)
        val artist = track.artist.trim().lowercase()
        if (artist.isNotBlank()) {
            sessionSkippedArtists[artist] = ((sessionSkippedArtists[artist] ?: 0.0) + 1.0).coerceAtMost(3.0)
        }
        extractMeaningfulTokens("${track.title} ${track.album}").forEach { tok ->
            sessionSkippedTokens[tok] = ((sessionSkippedTokens[tok] ?: 0.0) + 0.5).coerceAtMost(2.5)
        }
    }

    fun resetSessionFeedback() {
        sessionCompletedArtists.clear()
        sessionCompletedTokens.clear()
        sessionSkippedArtists.clear()
        sessionSkippedTokens.clear()
    }

    private fun decayMap(map: ConcurrentHashMap<String, Double>, factor: Double) {
        val iter = map.entries.iterator()
        while (iter.hasNext()) {
            val e = iter.next()
            val next = e.value * factor
            if (next < 0.05) iter.remove() else e.setValue(next)
        }
    }

    /**
     * Detects Indic & regional language families from Unicode scripts and metadata keywords
     * so Malayalam/Hindi/Tamil/Telugu/Kannada/Punjabi sessions maintain strong cultural cohesion.
     */
    fun detectLanguageFamily(track: Track): String? {
        val text = "${track.title} ${track.artist} ${track.album} ${track.folderName}"
        for (ch in text) {
            when (ch.code) {
                in 0x0D00..0x0D7F -> return "malayalam"
                in 0x0900..0x097F -> return "hindi"
                in 0x0B80..0x0BFF -> return "tamil"
                in 0x0C00..0x0C7F -> return "telugu"
                in 0x0C80..0x0CFF -> return "kannada"
                in 0x0A00..0x0A7F -> return "punjabi"
            }
        }
        val lower = text.lowercase()
        return when {
            lower.contains("malayalam") || lower.contains("mollywood") || lower.contains("kerala") -> "malayalam"
            lower.contains("hindi") || lower.contains("bollywood") || lower.contains("hindustani") -> "hindi"
            lower.contains("tamil") || lower.contains("kollywood") || lower.contains("carnatic") -> "tamil"
            lower.contains("telugu") || lower.contains("tollywood") -> "telugu"
            lower.contains("kannada") || lower.contains("sandalwood") -> "kannada"
            lower.contains("punjabi") || lower.contains("bhangra") -> "punjabi"
            else -> null
        }
    }

    /**
     * Circadian vibe shaping: subtly nudges candidates whose vibe matches the listener's
     * current time of day (Morning, Afternoon, Evening, Late Night).
     */
    fun circadianVibeBonus(tokens: Set<String>, hourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)): Double {
        if (tokens.isEmpty()) return 0.0
        val desired = when (hourOfDay) {
            in 5..10 -> setOf("acoustic", "morning", "indie", "folk", "classical", "piano", "sunrise", "fresh", "vocal")
            in 11..16 -> setOf("pop", "groove", "funk", "hip", "hop", "rock", "beats", "upbeat", "house", "focus")
            in 17..21 -> setOf("chill", "soul", "rnb", "melodic", "indie", "evening", "sunset", "bollywood", "malayalam", "synthwave")
            else -> setOf("lofi", "ambient", "downtempo", "night", "jazz", "piano", "dream", "sleep", "calm", "soft", "rain")
        }
        val hits = tokens.count { it in desired }
        return (hits * 0.09).coerceAtMost(0.24)
    }

    /**
     * Computes how well a candidate track (online or offline) matches the seed track,
     * cultural/language affinity, circadian time-of-day vibe, and live session momentum.
     */
    fun scoreCandidate(
        seed: Track,
        candidate: Track,
        topArtistNames: Set<String>,
        favoriteIds: Set<Long>,
        skippedArtists: Set<String>,
        config: AlgorithmConfig,
        hourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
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

        // 6. Skip learning penalty (historical + live session early skips)
        if (config.skipLearningEnabled) {
            if (candArtistNorm in skippedArtists) {
                score -= 0.45
            }
            val liveSkipArtist = sessionSkippedArtists[candArtistNorm] ?: 0.0
            if (liveSkipArtist > 0.0) {
                score -= (0.35 * liveSkipArtist).coerceAtMost(0.75)
            }
            val liveSkipTok = candTokens.sumOf { sessionSkippedTokens[it] ?: 0.0 }
            if (liveSkipTok > 0.0) {
                score -= (0.14 * liveSkipTok).coerceAtMost(0.35)
            }
        }

        // 7. Live session completion momentum (reinforces artists & vibes the listener finishes)
        val liveCompleteArtist = sessionCompletedArtists[candArtistNorm] ?: 0.0
        if (liveCompleteArtist > 0.0) {
            score += (0.22 * liveCompleteArtist).coerceAtMost(0.45)
        }
        val liveCompleteTok = candTokens.sumOf { sessionCompletedTokens[it] ?: 0.0 }
        if (liveCompleteTok > 0.0) {
            score += (0.10 * liveCompleteTok).coerceAtMost(0.28)
        }

        // 8. Language & cultural affinity preservation
        val seedLang = detectLanguageFamily(seed)
        val candLang = detectLanguageFamily(candidate)
        if (seedLang != null && candLang != null) {
            score += if (seedLang == candLang) 0.48 else -0.12
        }

        // 9. Circadian time-of-day vibe shaping
        score += circadianVibeBonus(candTokens, hourOfDay)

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

        val seedNormKey = seed.normalizedMatchKey()
        val seenNormKeys = HashSet<String>().apply { add(seedNormKey) }

        val rankedOnline = onlineCandidates
            .asSequence()
            .filter { it.id !in blockedIds && !isLiveRadioTrack(it) }
            .distinctBy { it.normalizedMatchKey() }
            .map { track ->
                track to scoreCandidate(seed, track, topArtistSet, favoriteIds, skippedSet, config)
            }
            .sortedByDescending { it.second }
            .toMutableList()

        val scoredOffline = offlineLibrary
            .asSequence()
            .filter { it.id !in blockedIds && !isOnlineTrack(it) }
            .distinctBy { it.normalizedMatchKey() }
            .map { track ->
                track to scoreCandidate(seed, track, topArtistSet, favoriteIds, skippedSet, config)
            }
            .filter { it.second >= 0.22 } // Only blend offline songs that genuinely match the vibe/taste
            .sortedByDescending { it.second }
            .toMutableList()

        val result = ArrayList<Track>(batchSize)
        val selectedTokensHistory = ArrayList<Set<String>>(batchSize)
        val recentArtists = ArrayDeque<String>()
        val diversityWindow = config.artistDiversityWindow.coerceIn(1, 8)
        val usedIds = HashSet<Long>(blockedIds)

        // Maximal Marginal Relevance (MMR) + smooth energy-arc selector
        fun pickRespectingDiversity(pool: MutableList<Pair<Track, Double>>): Track? {
            if (pool.isEmpty()) return null
            val prevTrack = result.lastOrNull() ?: seed
            var bestIdx = -1
            var bestMmr = Double.NEGATIVE_INFINITY
            val scanLimit = pool.size.coerceAtMost(24)

            for (pass in 0..1) {
                for (i in 0 until scanLimit) {
                    val (cand, relScore) = pool[i]
                    if (cand.id in usedIds) continue
                    val normKey = cand.normalizedMatchKey()
                    if (normKey in seenNormKeys) continue
                    val normArtist = cand.artist.trim().lowercase()
                    if (pass == 0 && normArtist.isNotBlank() && normArtist in recentArtists) continue

                    val candTok = extractMeaningfulTokens("${cand.title} ${cand.artist} ${cand.album}")
                    val maxRedundancy = if (selectedTokensHistory.isEmpty() || candTok.isEmpty()) {
                        0.0
                    } else {
                        selectedTokensHistory.maxOf { prevTok ->
                            val shared = candTok.count { it in prevTok }
                            val union = (candTok.size + prevTok.size - shared).coerceAtLeast(1)
                            shared.toDouble() / union.toDouble()
                        }
                    }
                    // Smooth pacing continuity from the immediately preceding track
                    val pacingBonus = if (config.smoothEnergyTransitions && prevTrack.durationMs > 30_000L && cand.durationMs > 30_000L) {
                        val diffSec = abs(prevTrack.durationMs - cand.durationMs) / 1000.0
                        if (diffSec <= 35.0) 0.08 else 0.0
                    } else 0.0

                    val mmr = 0.72 * relScore - 0.28 * maxRedundancy + pacingBonus
                    if (mmr > bestMmr) {
                        bestMmr = mmr
                        bestIdx = i
                    }
                }
                if (bestIdx >= 0) break
            }

            if (bestIdx < 0) return null
            val chosen = pool.removeAt(bestIdx).first
            usedIds.add(chosen.id)
            seenNormKeys.add(chosen.normalizedMatchKey())
            selectedTokensHistory.add(extractMeaningfulTokens("${chosen.title} ${chosen.artist} ${chosen.album}"))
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

        // Secondary open-source enrichment (Funkwhale Open.Audio) for diverse indie/CC discovery
        if (collectedOnline.size < batchSize * 2) {
            val fwQuery = queries.firstOrNull { it.isNotBlank() }.orEmpty()
            val fwTracks = FunkwhaleCatalogClient.searchTracks(
                query = fwQuery,
                limit = 12,
                page = (pageIndex % 10) + 1
            ).getOrNull().orEmpty()
            for (catTrack in fwTracks) {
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
