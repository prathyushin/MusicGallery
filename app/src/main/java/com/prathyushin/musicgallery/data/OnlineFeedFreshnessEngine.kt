package com.prathyushin.musicgallery.data

import android.content.Context
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.radio.HybridEndlessQueueEngine
import kotlin.random.Random

/**
 * Persistent online discovery freshness & anti-staleness engine.
 *
 * Solves the "same #1 and #2 song forever" problem in open streaming catalogs:
 *  1. Advances a persisted session cursor across catalog pages & discovery flavors so every visit
 *     or "Fresh Mix" tap pulls a new slice instead of `page = 1, offset = 0`.
 *  2. Remembers recently shown & played online tracks (rolling 250-track canonical history) and
 *     automatically rotates unseen tracks to the top while pushing repeats to the bottom.
 *  3. Captures Liked online artists & vibes so every Heart tap actively steers future fresh tracks
 *     toward the listener's evolving taste.
 */
class OnlineFeedFreshnessEngine(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun nextSessionCursor(scopeKey: String = "global"): Int {
        val key = "cursor_$scopeKey"
        val next = prefs.getInt(key, -1) + 1
        prefs.edit().putInt(key, next).apply()
        return next
    }

    /**
     * Returns a rotating 1-based page index (`1..maxCyclePages`) so repeated visits don't always
     * hit `offset = 0` and return the exact same static top songs.
     */
    fun nextDiscoveryPage(providerKey: String, maxCyclePages: Int = 6): Int {
        val cursor = nextSessionCursor("page_$providerKey")
        return (cursor % maxCyclePages.coerceAtLeast(1)) + 1
    }

    /**
     * Returns a rotating starting page index (`0..11`) for endless online radio refills so
     * seeding radio from the same track produces a fresh sequence each time.
     */
    fun nextEndlessStartPage(): Int {
        val cursor = nextSessionCursor("endless_radio")
        return cursor % 12
    }

    /**
     * When the user hasn't typed a specific search query (e.g. default "Trending"), rotates
     * across fresh discovery flavors and the user's Liked artists so the feed constantly evolves.
     */
    fun resolveDynamicDiscoveryQuery(
        baseQuery: String,
        isDefaultTrending: Boolean,
        cursor: Int
    ): String {
        if (baseQuery.isNotBlank() || !isDefaultTrending) return baseQuery
        val likedArtists = getLikedArtists()
        // Every 3rd refresh, pull directly from one of the user's liked artists if available
        if (likedArtists.isNotEmpty() && cursor % 3 == 1) {
            return likedArtists[(cursor / 3) % likedArtists.size]
        }
        return ROTATING_FRESH_FLAVORS[cursor % ROTATING_FRESH_FLAVORS.size]
    }

    fun recordShownTop(tracks: List<LegalCatalogTrack>, limit: Int = 12) {
        if (tracks.isEmpty()) return
        val newKeys = tracks.take(limit).map { canonicalKey(it) }.filter { it.isNotBlank() }
        appendRollingHistory(KEY_SEEN_HISTORY, newKeys, MAX_HISTORY)
    }

    fun recordPlayedTrack(track: Track) {
        val key = HybridEndlessQueueEngine.canonicalCompositionKey(track)
        if (key.isNotBlank()) {
            appendRollingHistory(KEY_PLAYED_HISTORY, listOf(key), MAX_HISTORY)
        }
    }

    fun recordLikedTrack(track: Track) {
        val artist = InputSanitizer.sanitizeSearchQuery(track.artist, 48).trim()
        if (artist.length >= 2 &&
            !artist.equals("Open Music Artist", ignoreCase = true) &&
            !artist.equals("Audius Artist", ignoreCase = true) &&
            !artist.equals("Unknown Artist", ignoreCase = true)
        ) {
            appendRollingHistory(KEY_LIKED_ARTISTS, listOf(artist), 60)
        }
        val tokens = HybridEndlessQueueEngine.extractMeaningfulTokens("${track.title} ${track.album}").take(4)
        if (tokens.isNotEmpty()) {
            appendRollingHistory(KEY_LIKED_TOKENS, tokens, 80)
        }
        HybridEndlessQueueEngine.recordCompletedTrack(track)
    }

    fun getSeenOrPlayedKeys(): Set<String> {
        val seen = readHistoryList(KEY_SEEN_HISTORY)
        val played = readHistoryList(KEY_PLAYED_HISTORY)
        return (seen + played).toSet()
    }

    fun getLikedArtists(): List<String> = readHistoryList(KEY_LIKED_ARTISTS)

    fun getLikedTokens(): Set<String> = readHistoryList(KEY_LIKED_TOKENS).map { it.lowercase() }.toSet()

    /**
     * Re-ranks and diversifies an online catalog batch:
     *  - Collapses near-duplicate derivative edits of the same composition (preferring clean originals).
     *  - Prioritizes unseen/unplayed tracks ahead of already-seen/played tracks.
     *  - Boosts tracks matching the user's Liked artists & vibes.
     *  - Injects controlled session randomness so Track #1 and Track #2 keep changing every session.
     *  - Prevents back-to-back same-artist clustering.
     */
    fun orderFreshFeed(
        candidates: List<LegalCatalogTrack>,
        seedNonce: Long = System.nanoTime()
    ): List<LegalCatalogTrack> {
        return orderFreshFeedPure(
            candidates = candidates,
            seenOrPlayedKeys = getSeenOrPlayedKeys(),
            likedArtistsLower = getLikedArtists().map { it.lowercase() }.toSet(),
            likedTokensLower = getLikedTokens(),
            seedNonce = seedNonce
        )
    }

    private fun readHistoryList(key: String): List<String> {
        val raw = prefs.getString(key, "").orEmpty()
        if (raw.isBlank()) return emptyList()
        return raw.split(HISTORY_DELIM).filter { it.isNotBlank() }
    }

    private fun appendRollingHistory(key: String, additions: List<String>, maxSize: Int) {
        if (additions.isEmpty()) return
        val existing = readHistoryList(key).toMutableList()
        for (item in additions) {
            val clean = item.replace(HISTORY_DELIM, " ").trim()
            if (clean.isBlank()) continue
            existing.remove(clean)
            existing.add(clean)
        }
        val trimmed = if (existing.size > maxSize) existing.takeLast(maxSize) else existing
        prefs.edit().putString(key, trimmed.joinToString(HISTORY_DELIM)).apply()
    }

    companion object {
        private const val PREFS_NAME = "music_gallery_online_freshness"
        private const val KEY_SEEN_HISTORY = "seen_canonical_keys"
        private const val KEY_PLAYED_HISTORY = "played_canonical_keys"
        private const val KEY_LIKED_ARTISTS = "liked_online_artists"
        private const val KEY_LIKED_TOKENS = "liked_online_tokens"
        private const val HISTORY_DELIM = "\u001F"
        private const val MAX_HISTORY = 250

        private val ROTATING_FRESH_FLAVORS = listOf(
            "",
            "indie vocal",
            "electronic groove",
            "hip hop beats",
            "lofi chill",
            "pop vocal",
            "synthwave",
            "acoustic melody",
            "malayalam melody",
            "hindi acoustic",
            "jazz soul",
            "deep house"
        )

        fun canonicalKey(track: LegalCatalogTrack): String {
            return HybridEndlessQueueEngine.canonicalCompositionKey(track.toTrack())
        }

        /**
         * Pure, deterministic-given-[seedNonce] ranking & freshness rotation function (unit-testable).
         */
        fun orderFreshFeedPure(
            candidates: List<LegalCatalogTrack>,
            seenOrPlayedKeys: Set<String>,
            likedArtistsLower: Set<String>,
            likedTokensLower: Set<String>,
            seedNonce: Long
        ): List<LegalCatalogTrack> {
            if (candidates.size <= 1) return candidates
            val rng = Random(seedNonce)

            // 1. Collapse canonical near-duplicates, keeping clean originals over derivative spam
            val byCanonical = LinkedHashMap<String, LegalCatalogTrack>()
            for (c in candidates) {
                val trackObj = c.toTrack()
                val key = HybridEndlessQueueEngine.canonicalCompositionKey(trackObj)
                    .ifBlank { "${c.provider}_${c.id}" }
                val existing = byCanonical[key]
                if (existing == null) {
                    byCanonical[key] = c
                } else {
                    val existingDeriv = HybridEndlessQueueEngine.isDerivativeEdit(existing.toTrack())
                    val candDeriv = HybridEndlessQueueEngine.isDerivativeEdit(trackObj)
                    if (existingDeriv && !candDeriv) {
                        byCanonical[key] = c
                    }
                }
            }

            // 2. Score with freshness priority + taste match + controlled session jitter
            val scored = byCanonical.entries.map { (canonKey, item) ->
                val trackObj = item.toTrack()
                val isSeen = canonKey in seenOrPlayedKeys
                val isDeriv = HybridEndlessQueueEngine.isDerivativeEdit(trackObj)
                val artistLower = item.artist.trim().lowercase()
                val tokens = HybridEndlessQueueEngine.extractMeaningfulTokens("${item.title} ${item.album}")

                var score = if (isSeen) 0.0 else 2.0 // Unseen always beats already-seen
                if (!isDeriv) score += 0.35 else score -= 0.30
                if (artistLower in likedArtistsLower) score += 0.55
                val likedTokenHits = tokens.count { it in likedTokensLower }
                if (likedTokenHits > 0) score += (likedTokenHits * 0.14).coerceAtMost(0.42)
                // Controlled freshness jitter so Song #1 and Song #2 keep evolving across refreshes
                score += rng.nextDouble(0.0, 0.75)

                Triple(item, score, artistLower)
            }.sortedByDescending { it.second }

            // 3. Light artist-diversity pass so the same artist doesn't dominate back-to-back slots
            val remaining = scored.toMutableList()
            val ordered = ArrayList<LegalCatalogTrack>(remaining.size)
            val recentArtists = ArrayDeque<String>()

            while (remaining.isNotEmpty()) {
                val pickIdx = remaining.indexOfFirst { (_, _, art) ->
                    art.isBlank() || art !in recentArtists
                }.takeIf { it >= 0 } ?: 0
                val picked = remaining.removeAt(pickIdx)
                ordered += picked.first
                if (picked.third.isNotBlank()) {
                    recentArtists.addLast(picked.third)
                    if (recentArtists.size > 2) recentArtists.removeFirst()
                }
            }
            return ordered
        }
    }
}
