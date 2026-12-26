package com.prathyushin.musicgallery.radio

import java.text.Normalizer
import kotlin.math.abs

/**
 * Parsed canonical identity for any local or online track.
 *
 * Strips noisy uploader tags (`(Official Audio)`, `[4K]`, `(Lyric Video)`, `(From "Movie")`,
 * `ft.`/`feat.`, pipes), preserves intentional musical variants (`Acoustic`, `Live`, `Remix`,
 * `Slowed`, `Instrumental`, `Cover`) separately, and folds diacritics + Indic/phonetic spelling
 * variations (`Aaradhike` == `Aradhike`, `Sooraj Santhosh` == `Sooraj Santosh`,
 * `A. R. Rahman` == `AR Rehman`, `Kesariya` == `Kesaria`) so the recommendation engine and
 * internet song feeds unify duplicate spellings under one canonical song identity.
 */
data class CanonicalIdentity(
    val cleanTitle: String,
    val cleanArtist: String,
    val phoneticTitle: String,
    val phoneticArtist: String,
    val variantTag: String?, // e.g. "remix", "slowed", "acoustic", "live", null for original
    val canonicalKey: String, // "canon:<phoneticArtist>::<phoneticTitle>"
    val noisePenalty: Int     // lower = cleaner/more official title
)

data class CanonicalMatchResult<T>(
    val matchedItem: T,
    val confidence: Float,    // 0..1
    val isExactOriginal: Boolean,
    val canonicalKey: String
)

object CanonicalTrackMatcher {
    private const val DURATION_TOLERANCE_MS = 12_000L

    private val VARIANT_KEYWORDS = listOf(
        "slowed", "reverb", "sped up", "nightcore", "8d", "remix",
        "acoustic", "unplugged", "live", "instrumental", "karaoke",
        "cover", "mashup", "lo-fi", "lofi", "version", "reprise"
    )

    private val NOISE_BRACKET_REGEX = Regex(
        """[\(\[\{][^)\]\}]*(official|video|audio|lyric|lyrics|hd|4k|hq|full\s*song|remaster|remastered|from\s+"?[^)\]\}]*"?|ost|soundtrack|explicit|clean|album\s*version|single|teaser|promo|whatsapp\s*status|ringtone)[^)\]\}]*[\)\]\}]""",
        RegexOption.IGNORE_CASE
    )

    private val FEAT_SPLIT_REGEX = Regex(
        """\b(feat\.?|ft\.?|featuring|with|prod\.?\s*by)\b.*$""",
        RegexOption.IGNORE_CASE
    )

    private val PIPE_OR_DASH_SUFFIX_REGEX = Regex(
        """\s*(\||//|–|—|\s-\s)\s*.*$"""
    )

    private val TRAILING_NOISE_WORDS = Regex(
        """\b(official\s*audio|official\s*video|lyric\s*video|full\s*song|4k|hd|hq|mp3|flac)\b""",
        RegexOption.IGNORE_CASE
    )

    private val ANY_BRACKET_REGEX = Regex("\\([^)]*\\)|\\[[^\\]]*\\]|\\{[^}]*\\}")
    private val ARTIST_SPLIT_REGEX = Regex("""[,&+/]""")
    private val COMBINING_MARKS_REGEX = Regex("""\p{Mn}+""")
    private val NON_ALNUM_REGEX = Regex("""[^a-z0-9\s]""")
    private val MULTI_SPACE_REGEX = Regex("""\s+""")
    private val VARIANT_REGEXES: List<Pair<String, Regex>> = VARIANT_KEYWORDS.map { kw ->
        kw to Regex("""\b${Regex.escape(kw)}\b""")
    }

    fun extractIdentity(rawTitle: String, rawArtist: String): CanonicalIdentity {
        val lowerTitle = rawTitle.lowercase()
        val detectedVariant = VARIANT_REGEXES.firstOrNull { (_, rx) ->
            rx.containsMatchIn(lowerTitle)
        }?.first

        // Count noisy uploader artifacts so deduplication prefers official/clean originals
        var noise = 0
        if (NOISE_BRACKET_REGEX.containsMatchIn(rawTitle)) noise += 2
        if (TRAILING_NOISE_WORDS.containsMatchIn(rawTitle)) noise += 1
        if (rawTitle.contains("|") || rawTitle.contains("//")) noise += 1
        if (detectedVariant != null) noise += 3

        // Some uploaders put "Artist - Song Title" in the title field when artist is generic
        var workingTitle = rawTitle
        var workingArtist = rawArtist
        if (workingArtist.isBlank() ||
            workingArtist.equals("unknown", ignoreCase = true) ||
            workingArtist.equals("unknown artist", ignoreCase = true) ||
            workingArtist.equals("various artists", ignoreCase = true)
        ) {
            val parts = workingTitle.split(" - ", limit = 2)
            if (parts.size == 2 && parts[0].length in 2..40 && parts[1].length >= 2) {
                workingArtist = parts[0]
                workingTitle = parts[1]
            }
        }

        // Strip noise brackets, variant parentheticals, feat clauses, and pipe suffixes
        var cleanTitle = workingTitle
            .replace(NOISE_BRACKET_REGEX, " ")
            .replace(ANY_BRACKET_REGEX) { match ->
                val inner = match.value.lowercase()
                if (VARIANT_KEYWORDS.any { inner.contains(it) }) " " else match.value
            }
            .replace(FEAT_SPLIT_REGEX, " ")
            .replace(PIPE_OR_DASH_SUFFIX_REGEX, " ")
            .replace(TRAILING_NOISE_WORDS, " ")
            .let(::normalizeText)

        var cleanArtist = workingArtist
            .replace(FEAT_SPLIT_REGEX, " ")
            .replace(ARTIST_SPLIT_REGEX, " ")
            .let(::normalizeText)

        // Collapse dotted initials ("a. r. rahman" -> "ar rahman")
        cleanArtist = collapseInitials(cleanArtist)

        val phoneticTitle = phoneticFold(cleanTitle)
        val phoneticArtist = phoneticFold(cleanArtist)
        val canonicalKey = "canon:$phoneticArtist::$phoneticTitle"

        return CanonicalIdentity(
            cleanTitle = cleanTitle,
            cleanArtist = cleanArtist,
            phoneticTitle = phoneticTitle,
            phoneticArtist = phoneticArtist,
            variantTag = detectedVariant,
            canonicalKey = canonicalKey,
            noisePenalty = noise
        )
    }

    fun canonicalKey(title: String, artist: String): String =
        extractIdentity(title, artist).canonicalKey

    /**
     * Multi-signal similarity score in `[0, 1]` between two songs combining phonetic key equality,
     * token Jaccard, normalized Levenshtein distance, artist agreement, and duration bucketing.
     */
    fun similarityScore(
        titleA: String,
        artistA: String,
        durationMsA: Long,
        titleB: String,
        artistB: String,
        durationMsB: Long
    ): Float {
        val idA = extractIdentity(titleA, artistA)
        val idB = extractIdentity(titleB, artistB)
        return similarityScore(idA, durationMsA, idB, durationMsB)
    }

    fun similarityScore(
        idA: CanonicalIdentity,
        durationMsA: Long,
        idB: CanonicalIdentity,
        durationMsB: Long
    ): Float {
        if (idA.phoneticTitle.isBlank() || idB.phoneticTitle.isBlank()) return 0f

        val titleSim = if (idA.phoneticTitle == idB.phoneticTitle) {
            1.0f
        } else {
            val lev = normalizedLevenshtein(idA.phoneticTitle, idB.phoneticTitle)
            val jac = tokenJaccard(idA.phoneticTitle, idB.phoneticTitle)
            0.60f * lev + 0.40f * jac
        }
        if (titleSim < 0.62f) return titleSim * 0.5f

        val artistSim = when {
            idA.phoneticArtist.isBlank() || idB.phoneticArtist.isBlank() -> 0.55f
            idA.phoneticArtist == idB.phoneticArtist -> 1.0f
            idA.phoneticArtist.contains(idB.phoneticArtist) ||
                idB.phoneticArtist.contains(idA.phoneticArtist) -> 0.90f
            else -> {
                val lev = normalizedLevenshtein(idA.phoneticArtist, idB.phoneticArtist)
                val jac = tokenJaccard(idA.phoneticArtist, idB.phoneticArtist)
                maxOf(lev, jac)
            }
        }

        val durationBonus = if (durationMsA > 15_000L && durationMsB > 15_000L) {
            val diff = abs(durationMsA - durationMsB)
            when {
                diff <= 4_000L -> 0.08f
                diff <= DURATION_TOLERANCE_MS -> 0.03f
                diff >= 45_000L -> -0.15f
                else -> -0.05f
            }
        } else 0f

        val variantPenalty = if (idA.variantTag != idB.variantTag) -0.06f else 0f
        return (0.64f * titleSim + 0.36f * artistSim + durationBonus + variantPenalty).coerceIn(0f, 1f)
    }

    /**
     * Matches an internet track against a list of local/official library tracks so recommendations
     * and Likes recognize when an alternate-spelling internet upload is actually a song the user
     * already knows.
     */
    fun <T> matchToCatalog(
        queryTitle: String,
        queryArtist: String,
        queryDurationMs: Long,
        catalog: List<T>,
        titleOf: (T) -> String,
        artistOf: (T) -> String,
        durationOf: (T) -> Long,
        minConfidence: Float = 0.80f
    ): CanonicalMatchResult<T>? {
        val queryId = extractIdentity(queryTitle, queryArtist)
        var best: T? = null
        var bestScore = 0f
        var bestId: CanonicalIdentity? = null

        for (item in catalog) {
            val candId = extractIdentity(titleOf(item), artistOf(item))
            val score = similarityScore(queryId, queryDurationMs, candId, durationOf(item))
            if (score > bestScore) {
                bestScore = score
                best = item
                bestId = candId
            }
        }

        val winner = best ?: return null
        if (bestScore < minConfidence) return null
        val winnerId = bestId!!
        return CanonicalMatchResult(
            matchedItem = winner,
            confidence = bestScore,
            isExactOriginal = queryId.variantTag == winnerId.variantTag,
            canonicalKey = winnerId.canonicalKey
        )
    }

    /**
     * Deduplicates a list of internet songs by canonical identity (including spelling/transliteration
     * variants), keeping the cleanest original studio upload over noisy re-uploads.
     */
    fun <T> deduplicatePreferOriginal(
        items: List<T>,
        titleOf: (T) -> String,
        artistOf: (T) -> String,
        durationOf: (T) -> Long,
        alreadyShownKeys: Set<String> = emptySet(),
        mergeThreshold: Float = 0.84f
    ): List<T> {
        if (items.isEmpty()) return emptyList()
        data class Entry<T>(val item: T, val id: CanonicalIdentity, val durationMs: Long)

        val kept = mutableListOf<Entry<T>>()
        for (item in items) {
            val id = extractIdentity(titleOf(item), artistOf(item))
            val dur = durationOf(item)
            if (id.canonicalKey in alreadyShownKeys) continue

            val dupIndex = kept.indexOfFirst { existing ->
                // Never merge two intentionally distinct variants (e.g. Original vs Acoustic)
                // unless both have the same variant tag; if one is noisy re-upload, prefer original.
                val sameVariantOrNoisy = existing.id.variantTag == id.variantTag
                sameVariantOrNoisy && (
                    existing.id.canonicalKey == id.canonicalKey ||
                        similarityScore(existing.id, existing.durationMs, id, dur) >= mergeThreshold
                    )
            }

            if (dupIndex < 0) {
                kept += Entry(item, id, dur)
            } else {
                // Keep whichever version has a cleaner, more official title
                if (id.noisePenalty < kept[dupIndex].id.noisePenalty) {
                    kept[dupIndex] = Entry(item, id, dur)
                }
            }
        }
        return kept.map { it.item }
    }

    internal fun phoneticFold(input: String): String {
        if (input.isBlank()) return ""
        val sb = StringBuilder(input.length)
        var s = input
            .replace("ph", "f")
            .replace("kh", "k")
            .replace("gh", "g")
            .replace("th", "t")
            .replace("dh", "d")
            .replace("bh", "b")
            .replace("sh", "s")
            .replace("zh", "l")
            .replace("ee", "i")
            .replace("oo", "u")
            .replace("aa", "a")
            .replace("ii", "i")
            .replace("uu", "u")
            .replace("eh", "e")
            .replace("ah", "a")
            .replace('w', 'v')
            .replace('y', 'i')
            .replace('z', 's')
            .replace('q', 'k')
            .replace("reh", "rah")

        // Collapse consecutive repeated letters ("santhosh" -> "santos", "premaloo" -> "premalu")
        var prev = '\u0000'
        for (ch in s) {
            if (ch != prev || ch == ' ') {
                sb.append(ch)
                prev = ch
            }
        }
        return sb.toString().trim()
    }

    private fun normalizeText(raw: String): String {
        val decomposed = Normalizer.normalize(raw, Normalizer.Form.NFD)
            .replace(COMBINING_MARKS_REGEX, "")
        return decomposed
            .lowercase()
            .replace(NON_ALNUM_REGEX, " ")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
    }

    private fun collapseInitials(normalized: String): String {
        val tokens = normalized.split(' ').filter { it.isNotBlank() }
        if (tokens.size < 2) return normalized
        val out = mutableListOf<String>()
        var i = 0
        while (i < tokens.size) {
            if (tokens[i].length == 1) {
                val merged = StringBuilder()
                while (i < tokens.size && tokens[i].length == 1) {
                    merged.append(tokens[i])
                    i++
                }
                out += merged.toString()
            } else {
                out += tokens[i]
                i++
            }
        }
        return out.joinToString(" ")
    }

    private fun tokenJaccard(a: String, b: String): Float {
        val setA = a.split(' ').filter { it.isNotBlank() }.toSet()
        val setB = b.split(' ').filter { it.isNotBlank() }.toSet()
        if (setA.isEmpty() || setB.isEmpty()) return 0f
        val inter = setA.intersect(setB).size.toFloat()
        val union = setA.union(setB).size.toFloat()
        return if (union > 0f) inter / union else 0f
    }

    private fun normalizedLevenshtein(a: String, b: String): Float {
        if (a == b) return 1f
        val maxLen = maxOf(a.length, b.length)
        if (maxLen == 0) return 1f
        var prev = IntArray(b.length + 1) { it }
        var curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = minOf(
                    prev[j] + 1,
                    curr[j - 1] + 1,
                    prev[j - 1] + cost
                )
            }
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return (1f - prev[b.length].toFloat() / maxLen.toFloat()).coerceIn(0f, 1f)
    }
}
