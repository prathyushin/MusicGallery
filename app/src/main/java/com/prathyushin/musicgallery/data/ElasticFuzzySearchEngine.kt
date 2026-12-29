package com.prathyushin.musicgallery.data

import com.prathyushin.musicgallery.model.Track
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Elasticsearch-inspired on-device fuzzy search & autocorrect engine.
 *
 * Combines 4 complementary signals so even first-letter typos (e.g., "veliever" -> "Believer"),
 * transposed characters ("beleiver" -> "Believer"), missing/extra characters ("bliever", "believr"),
 * and phonetic mistakes ("arjit" -> "Arijit", "phaded" -> "Faded") resolve cleanly in milliseconds:
 *  1. Keyboard-proximity & phonetic-weighted Damerau-Levenshtein edit distance.
 *  2. Character trigram / bigram Dice similarity (n-gram analyzer, insensitive to first-letter typos).
 *  3. Consonant / phonetic skeleton matching (handles b/v, c/k/q, s/z, f/ph, w/v, i/y/e).
 *  4. Token-level scoring across EVERY token in title, artist, and album (not just token 0).
 */
object ElasticFuzzySearchEngine {

    private val NON_ALNUM_REGEX = Regex("[^\\p{L}\\p{N}\\s]+")
    private val WHITESPACE_REGEX = Regex("\\s+")

    // QWERTY keyboard coordinates (row, col) for proximity-weighted typo cost
    private val QWERTY_COORDS: Map<Char, Pair<Int, Int>> = buildMap {
        val rows = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
        rows.forEachIndexed { r, row ->
            row.forEachIndexed { c, ch -> put(ch, r to c) }
        }
    }

    // Phonetic equivalence groups common in English & Indian transliterated song names
    private val PHONETIC_PAIRS: Set<Pair<Char, Char>> = setOf(
        'b' to 'v', 'v' to 'b',
        'v' to 'w', 'w' to 'v',
        'c' to 'k', 'k' to 'c',
        'c' to 's', 's' to 'c',
        's' to 'z', 'z' to 's',
        'f' to 'p', 'p' to 'f',
        'g' to 'j', 'j' to 'g',
        'i' to 'e', 'e' to 'i',
        'i' to 'y', 'y' to 'i',
        'u' to 'o', 'o' to 'u',
        'a' to 'e', 'e' to 'a',
        'd' to 't', 't' to 'd',
        'm' to 'n', 'n' to 'm'
    )

    fun normalize(raw: String): String {
        return raw.lowercase()
            .replace(NON_ALNUM_REGEX, " ")
            .replace(WHITESPACE_REGEX, " ")
            .trim()
    }

    fun tokenize(raw: String): List<String> {
        val norm = normalize(raw)
        if (norm.isEmpty()) return emptyList()
        return norm.split(' ').filter { it.isNotBlank() }
    }

    /**
     * Phonetic skeleton that collapses vowels and maps phonetically interchangeable letters
     * (e.g. "veliever" -> "blvr", "believer" -> "blvr", "beleiver" -> "blvr").
     */
    fun phoneticSkeleton(word: String): String {
        val w = normalize(word).replace(" ", "")
        if (w.isEmpty()) return ""
        val collapsed = w
            .replace("ph", "f")
            .replace("sh", "s")
            .replace("ch", "c")
            .replace("th", "t")
            .replace("dh", "d")
            .replace("kh", "k")
            .replace("gh", "g")
            .replace("bh", "b")
        val sb = StringBuilder(collapsed.length)
        var prev = '\u0000'
        for (ch in collapsed) {
            val mapped = when (ch) {
                'v', 'w' -> 'b'
                'q', 'c' -> 'k'
                'z' -> 's'
                'j' -> 'g'
                'a', 'e', 'i', 'o', 'u', 'y', 'h' -> continue
                else -> ch
            }
            if (mapped != prev) {
                sb.append(mapped)
                prev = mapped
            }
        }
        return sb.toString()
    }

    /**
     * Substitution cost between two characters:
     * - 0.0 if identical
     * - 0.45 if phonetically equivalent or QWERTY-adjacent (handles first-letter typos like v<->b, n<->m)
     * - 1.0 otherwise
     */
    private fun substitutionCost(a: Char, b: Char): Double {
        if (a == b) return 0.0
        if ((a to b) in PHONETIC_PAIRS) return 0.45
        val ca = QWERTY_COORDS[a]
        val cb = QWERTY_COORDS[b]
        if (ca != null && cb != null) {
            val dr = abs(ca.first - cb.first)
            val dc = abs(ca.second - cb.second)
            if (dr <= 1 && dc <= 1) return 0.50
        }
        return 1.0
    }

    /**
     * Weighted Damerau-Levenshtein distance supporting transpositions ("beleiver" -> "believer"),
     * keyboard-adjacent typos ("veliever" -> "believer"), and phonetic swaps.
     */
    fun weightedEditDistance(a: String, b: String): Double {
        if (a == b) return 0.0
        if (a.isEmpty()) return b.length.toDouble()
        if (b.isEmpty()) return a.length.toDouble()

        val n = a.length
        val m = b.length
        val dp = Array(n + 1) { DoubleArray(m + 1) }
        for (i in 0..n) dp[i][0] = i.toDouble()
        for (j in 0..m) dp[0][j] = j.toDouble()

        for (i in 1..n) {
            val ca = a[i - 1]
            for (j in 1..m) {
                val cb = b[j - 1]
                val subCost = substitutionCost(ca, cb)
                var best = min(
                    min(dp[i - 1][j] + 1.0, dp[i][j - 1] + 1.0),
                    dp[i - 1][j - 1] + subCost
                )
                if (i > 1 && j > 1 && ca == b[j - 2] && a[i - 2] == cb) {
                    best = min(best, dp[i - 2][j - 2] + 0.50)
                }
                dp[i][j] = best
            }
        }
        return dp[n][m]
    }

    /**
     * Character n-gram (trigram for len >= 4, bigram otherwise) Dice coefficient.
     * Naturally resilient to first-letter typos because interior & suffix n-grams still match.
     */
    fun ngramSimilarity(a: String, b: String): Double {
        if (a == b) return 1.0
        if (a.length < 2 || b.length < 2) return 0.0
        val n = if (min(a.length, b.length) >= 4) 3 else 2
        val gramsA = HashSet<String>(a.length)
        for (i in 0..(a.length - n)) gramsA.add(a.substring(i, i + n))
        val gramsB = HashSet<String>(b.length)
        for (i in 0..(b.length - n)) gramsB.add(b.substring(i, i + n))
        if (gramsA.isEmpty() || gramsB.isEmpty()) return 0.0
        var intersection = 0
        for (g in gramsA) {
            if (g in gramsB) intersection++
        }
        return (2.0 * intersection.toDouble()) / (gramsA.size + gramsB.size).toDouble()
    }

    /**
     * Computes a [0.0, 1.0] Elasticsearch-style fuzzy similarity between a single query token
     * and a single target token, tolerating first-letter mistakes, transpositions, and missing letters.
     */
    fun tokenSimilarity(queryToken: String, targetToken: String): Double {
        if (queryToken.isEmpty() || targetToken.isEmpty()) return 0.0
        if (queryToken == targetToken) return 1.0
        if (targetToken.startsWith(queryToken)) {
            return (0.90 + 0.08 * (queryToken.length.toDouble() / targetToken.length.toDouble())).coerceAtMost(0.98)
        }
        // Prefix-with-first-letter-typo check (e.g., "veliev" vs "believer")
        if (queryToken.length >= 3 && targetToken.length >= queryToken.length) {
            val targetPrefix = targetToken.substring(0, queryToken.length)
            val prefixDist = weightedEditDistance(queryToken, targetPrefix)
            if (prefixDist <= 1.0) {
                return (0.88 - prefixDist * 0.14).coerceAtLeast(0.68)
            }
        }
        // Length guard to skip wildly different tokens fast
        val lenDiff = abs(queryToken.length - targetToken.length)
        val maxLen = max(queryToken.length, targetToken.length)
        if (lenDiff > max(3, maxLen / 2)) return 0.0

        val wDist = weightedEditDistance(queryToken, targetToken)
        val maxAllowedDist = when {
            maxLen <= 4 -> 1.1
            maxLen <= 7 -> 2.1
            else -> 3.1
        }
        val editSim = if (wDist <= maxAllowedDist) {
            (1.0 - (wDist / maxLen.toDouble())).coerceIn(0.0, 1.0)
        } else {
            0.0
        }

        val ngramSim = ngramSimilarity(queryToken, targetToken)

        val qSkel = phoneticSkeleton(queryToken)
        val tSkel = phoneticSkeleton(targetToken)
        val phoneticSim = when {
            qSkel.length >= 3 && qSkel == tSkel -> 0.88
            qSkel.length >= 3 && tSkel.startsWith(qSkel) -> 0.78
            qSkel.length >= 3 && tSkel.length >= 3 && weightedEditDistance(qSkel, tSkel) <= 1.0 -> 0.72
            else -> 0.0
        }

        return maxOf(
            editSim,
            if (ngramSim >= 0.45) ngramSim * 0.92 else 0.0,
            phoneticSim
        )
    }

    /**
     * Multi-token phrase similarity between [rawQuery] and [rawTarget].
     */
    fun phraseSimilarity(rawQuery: String, rawTarget: String): Double {
        val q = normalize(rawQuery)
        val t = normalize(rawTarget)
        if (q.isEmpty() || t.isEmpty()) return 0.0
        if (t == q) return 1.0
        if (t.startsWith(q)) return 0.95
        if (t.contains(" $q")) return 0.89
        if (t.contains(q)) return 0.82

        val qTokens = q.split(' ').filter { it.isNotBlank() }
        val tTokens = t.split(' ').filter { it.isNotBlank() }
        if (qTokens.isEmpty() || tTokens.isEmpty()) return 0.0

        var sum = 0.0
        for (qt in qTokens) {
            var bestToken = 0.0
            for (tt in tTokens) {
                val sim = tokenSimilarity(qt, tt)
                if (sim > bestToken) bestToken = sim
                if (bestToken >= 0.98) break
            }
            sum += bestToken
        }
        val avgTokenSim = sum / qTokens.size.toDouble()

        // Also compare concatenated no-space strings (catches "arrahman" vs "a r rahman" or "beliver" vs "believer")
        val qCompact = q.replace(" ", "")
        val tCompact = t.replace(" ", "")
        val compactSim = if (abs(qCompact.length - tCompact.length) <= 3 && qCompact.length >= 4) {
            tokenSimilarity(qCompact, tCompact) * 0.96
        } else {
            0.0
        }

        return max(avgTokenSim, compactSim)
    }

    /**
     * Finds the best autocorrect ("Did you mean") candidate from [corpus] for [rawQuery],
     * tolerating spelling mistakes and first-letter errors on ANY token of a candidate title.
     */
    fun findBestAutocorrect(rawQuery: String, corpus: List<String>): String? {
        val q = normalize(rawQuery)
        if (q.length < 3) return null

        // If an exact normalized prefix already exists in the corpus, no correction needed
        if (corpus.any { normalize(it).startsWith(q) }) return null

        val qTokens = q.split(' ').filter { it.isNotBlank() }
        var bestCandidate: String? = null
        var bestScore = 0.0

        for (candidate in corpus) {
            val cNorm = normalize(candidate)
            if (cNorm.isBlank() || cNorm == q) continue

            val score = if (qTokens.size == 1) {
                // Match against full candidate OR best individual token (e.g., "veliever" -> "Believer" inside "Imagine Dragons Believer")
                val cTokens = cNorm.split(' ').filter { it.length >= 3 }
                val bestTok = cTokens.maxOfOrNull { tokenSimilarity(qTokens[0], it) } ?: 0.0
                val fullSim = phraseSimilarity(q, cNorm)
                // Prefer tighter candidate length when token matches equally (e.g., "Believer" over "Believer (Remix 2024)")
                val compactnessBonus = if (cTokens.size <= 2) 0.04 else 0.0
                max(fullSim, bestTok) + compactnessBonus
            } else {
                phraseSimilarity(q, cNorm)
            }

            if (score >= 0.64 && score > bestScore) {
                bestScore = score
                bestCandidate = candidate.trim()
            }
        }
        return bestCandidate
    }

    /**
     * Searches ALL [tracks] with Elasticsearch-style fuzzy scoring across title, artist, album, and folder.
     * Exact & prefix matches always rank above typo-corrected fuzzy matches.
     */
    fun searchTracks(
        rawQuery: String,
        tracks: List<Track>,
        minScore: Double = 0.56,
        limit: Int = 80
    ): List<Track> {
        val q = normalize(rawQuery)
        if (q.isEmpty() || tracks.isEmpty()) return emptyList()

        val scored = ArrayList<Pair<Track, Double>>(min(tracks.size, limit * 2))
        for (track in tracks) {
            val titleScore = phraseSimilarity(q, track.title) * 1.05
            val artistScore = if (track.artist.isNotBlank() && !track.artist.equals("Unknown Artist", true)) {
                phraseSimilarity(q, track.artist) * 0.96
            } else 0.0
            val combinedScore = phraseSimilarity(q, "${track.title} ${track.artist}") * 0.98
            val albumScore = if (track.album.isNotBlank() && !track.album.equals("Unknown Album", true)) {
                phraseSimilarity(q, track.album) * 0.84
            } else 0.0
            val folderScore = if (track.folderName.isNotBlank()) {
                phraseSimilarity(q, track.folderName) * 0.72
            } else 0.0

            val best = maxOf(titleScore, artistScore, combinedScore, albumScore, folderScore)
            if (best >= minScore) {
                scored.add(track to best)
            }
        }
        return scored
            .sortedByDescending { it.second }
            .take(limit)
            .map { it.first }
    }
}
