package com.prathyushin.musicgallery.data

import android.content.Context
import android.telephony.TelephonyManager
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.radio.HybridEndlessQueueEngine
import com.prathyushin.musicgallery.radio.MoodCluster
import com.prathyushin.musicgallery.recommendation.ondevice.Candidate
import com.prathyushin.musicgallery.recommendation.ondevice.Context as RecoContext
import com.prathyushin.musicgallery.recommendation.ondevice.RecoDao
import com.prathyushin.musicgallery.recommendation.ondevice.RecommendationEngine
import com.prathyushin.musicgallery.recommendation.ondevice.Source
import com.prathyushin.musicgallery.recommendation.ondevice.slotOf
import com.prathyushin.musicgallery.ui.screens.OpenMusicQuickFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

data class RegionalProfile(
    val countryCode: String,
    val regionName: String = "",
    val systemLanguage: String = Locale.getDefault().language.lowercase()
)

data class EnrichedChartEntry(
    val entry: PublicChartEntry,
    val velocityLabel: String? = null,
    val vibeMatchLabel: String? = null,
    val isHighVibeMatch: Boolean = false
)

/**
 * Dynamic, privacy-first Explore & Predictive Chart engine.
 *
 * 3-Tier Region & Language Ordering:
 * 1. On-device zero-permission signals (`Locale`, `TelephonyManager.networkCountryIso`, `TimeZone`,
 *    and local `MediaStore` library language distribution).
 * 2. Optional coarse region-code hint (caches ONLY `countryCode` + `regionName`, never IP/GPS,
 *    toggleable in Settings and disclosed in Privacy Policy).
 * 3. `RecoDao` taste takeover: once real listening events accumulate (`totalEvents >= 5`),
 *    learned `lang:*` weights smoothly override the day-1 regional prior.
 */
object DynamicExploreEngine {
    private const val PREFS_NAME = "music_gallery_dynamic_explore_v1"
    private const val KEY_COUNTRY = "cached_country_code"
    private const val KEY_REGION = "cached_region_name"
    private const val KEY_REGION_FETCHED_AT = "cached_region_ts"
    private const val KEY_REGION_HINT_ENABLED = "region_hint_enabled"
    private const val KEY_PINNED_FILTERS = "pinned_quick_filters"
    private const val KEY_CHART_SNAPSHOT_PREFIX = "chart_snapshot_"
    private const val KEY_CHART_DAY_PREFIX = "chart_day_"
    private const val REGION_CACHE_TTL_MS = 7L * 24L * 60L * 60L * 1000L

    private val FILTER_TO_LANG_CODE = mapOf(
        OpenMusicQuickFilter.MALAYALAM to "malayalam",
        OpenMusicQuickFilter.HINDI to "hindi",
        OpenMusicQuickFilter.TAMIL to "tamil",
        OpenMusicQuickFilter.TELUGU to "telugu",
        OpenMusicQuickFilter.KANNADA to "kannada",
        OpenMusicQuickFilter.PUNJABI to "punjabi",
        OpenMusicQuickFilter.ENGLISH to "english"
    )

    private val ISO_LANG_TO_FILTER = mapOf(
        "ml" to OpenMusicQuickFilter.MALAYALAM,
        "hi" to OpenMusicQuickFilter.HINDI,
        "ta" to OpenMusicQuickFilter.TAMIL,
        "te" to OpenMusicQuickFilter.TELUGU,
        "kn" to OpenMusicQuickFilter.KANNADA,
        "pa" to OpenMusicQuickFilter.PUNJABI,
        "en" to OpenMusicQuickFilter.ENGLISH
    )

    private val DISCOVERY_GENRE_FILTERS = listOf(
        OpenMusicQuickFilter.HIP_HOP,
        OpenMusicQuickFilter.POP,
        OpenMusicQuickFilter.INDIE,
        OpenMusicQuickFilter.LOFI,
        OpenMusicQuickFilter.ROCK,
        OpenMusicQuickFilter.JAZZ,
        OpenMusicQuickFilter.CLASSICAL
    )

    fun isRegionHintEnabled(context: Context): Boolean =
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_REGION_HINT_ENABLED, true)

    fun setRegionHintEnabled(context: Context, enabled: Boolean) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_REGION_HINT_ENABLED, enabled)
            .apply()
    }

    fun getPinnedFilters(context: Context): Set<OpenMusicQuickFilter> {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getStringSet(KEY_PINNED_FILTERS, emptySet())
            .orEmpty()
        return raw.mapNotNull { name ->
            runCatching { OpenMusicQuickFilter.valueOf(name) }.getOrNull()
        }.toSet()
    }

    fun togglePinnedFilter(context: Context, filter: OpenMusicQuickFilter): Set<OpenMusicQuickFilter> {
        if (filter == OpenMusicQuickFilter.TRENDING) return getPinnedFilters(context)
        val current = getPinnedFilters(context).toMutableSet()
        if (!current.add(filter)) current.remove(filter)
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putStringSet(KEY_PINNED_FILTERS, current.map { it.name }.toSet())
            .apply()
        return current
    }

    /**
     * Tier 1: Zero-permission on-device country & language profile.
     */
    fun detectOnDeviceProfile(context: Context): RegionalProfile {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val cachedCountry = prefs.getString(KEY_COUNTRY, "").orEmpty()
        val cachedRegion = prefs.getString(KEY_REGION, "").orEmpty()
        val locale = Locale.getDefault()
        val sysLang = locale.language.lowercase()

        val tmCountry = runCatching {
            val tm = context.applicationContext.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
            tm?.networkCountryIso?.takeIf { it.length == 2 }
                ?: tm?.simCountryIso?.takeIf { it.length == 2 }
        }.getOrNull().orEmpty()

        val tzCountry = if (TimeZone.getDefault().id.equals("Asia/Kolkata", ignoreCase = true) ||
            TimeZone.getDefault().id.equals("Asia/Calcutta", ignoreCase = true)
        ) "IN" else ""

        val resolvedCountry = (
            cachedCountry.ifBlank { tmCountry }
                .ifBlank { locale.country }
                .ifBlank { tzCountry }
                .ifBlank { "GLOBAL" }
            ).uppercase()

        return RegionalProfile(
            countryCode = resolvedCountry,
            regionName = cachedRegion,
            systemLanguage = sysLang
        )
    }

    /**
     * Tier 2: Optional coarse state/region hint (countryCode + regionName only, never stores IP).
     * Cached for 7 days so at most one lightweight request occurs per week.
     */
    suspend fun resolveCoarseRegionHintIfNeeded(context: Context): RegionalProfile = withContext(Dispatchers.IO) {
        val base = detectOnDeviceProfile(context)
        if (!isRegionHintEnabled(context)) return@withContext base

        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val lastFetch = prefs.getLong(KEY_REGION_FETCHED_AT, 0L)
        val now = System.currentTimeMillis()
        if (base.regionName.isNotBlank() && (now - lastFetch) < REGION_CACHE_TTL_MS) {
            return@withContext base
        }

        val fetched = runCatching {
            val conn = (URL("https://ipwho.is/?fields=success,country_code,region").openConnection() as HttpURLConnection).apply {
                connectTimeout = 3_000
                readTimeout = 3_500
                requestMethod = "GET"
                setRequestProperty("Accept", "application/json")
            }
            try {
                if (conn.responseCode !in 200..299) return@runCatching null
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(body)
                if (!json.optBoolean("success", false)) return@runCatching null
                val cc = json.optString("country_code").trim().uppercase()
                val region = json.optString("region").trim()
                if (cc.isBlank()) null else (cc to region)
            } finally {
                conn.disconnect()
            }
        }.getOrNull()

        if (fetched != null) {
            prefs.edit()
                .putString(KEY_COUNTRY, fetched.first)
                .putString(KEY_REGION, fetched.second)
                .putLong(KEY_REGION_FETCHED_AT, now)
                .apply()
            return@withContext base.copy(countryCode = fetched.first, regionName = fetched.second)
        }
        base
    }

    /**
     * Returns the ordered day-1 cold-start language cluster for a country/state.
     * Always includes neighboring languages so regional listeners still see broad discovery.
     */
    fun regionalLanguagePrior(profile: RegionalProfile): List<OpenMusicQuickFilter> {
        val cc = profile.countryCode.uppercase()
        val region = profile.regionName.lowercase()
        val sysLangFilter = ISO_LANG_TO_FILTER[profile.systemLanguage.lowercase()]

        val baseOrder: List<OpenMusicQuickFilter> = if (cc == "IN") {
            when {
                region.contains("kerala") || region.contains("lakshadweep") -> listOf(
                    OpenMusicQuickFilter.MALAYALAM,
                    OpenMusicQuickFilter.TAMIL,
                    OpenMusicQuickFilter.HINDI,
                    OpenMusicQuickFilter.ENGLISH,
                    OpenMusicQuickFilter.TELUGU,
                    OpenMusicQuickFilter.KANNADA,
                    OpenMusicQuickFilter.PUNJABI
                )
                region.contains("tamil") || region.contains("puducherry") || region.contains("pondicherry") -> listOf(
                    OpenMusicQuickFilter.TAMIL,
                    OpenMusicQuickFilter.MALAYALAM,
                    OpenMusicQuickFilter.TELUGU,
                    OpenMusicQuickFilter.HINDI,
                    OpenMusicQuickFilter.ENGLISH,
                    OpenMusicQuickFilter.KANNADA,
                    OpenMusicQuickFilter.PUNJABI
                )
                region.contains("karnataka") -> listOf(
                    OpenMusicQuickFilter.KANNADA,
                    OpenMusicQuickFilter.TELUGU,
                    OpenMusicQuickFilter.TAMIL,
                    OpenMusicQuickFilter.HINDI,
                    OpenMusicQuickFilter.MALAYALAM,
                    OpenMusicQuickFilter.ENGLISH,
                    OpenMusicQuickFilter.PUNJABI
                )
                region.contains("andhra") || region.contains("telangana") -> listOf(
                    OpenMusicQuickFilter.TELUGU,
                    OpenMusicQuickFilter.TAMIL,
                    OpenMusicQuickFilter.HINDI,
                    OpenMusicQuickFilter.KANNADA,
                    OpenMusicQuickFilter.MALAYALAM,
                    OpenMusicQuickFilter.ENGLISH,
                    OpenMusicQuickFilter.PUNJABI
                )
                region.contains("punjab") || region.contains("chandigarh") -> listOf(
                    OpenMusicQuickFilter.PUNJABI,
                    OpenMusicQuickFilter.HINDI,
                    OpenMusicQuickFilter.ENGLISH,
                    OpenMusicQuickFilter.TAMIL,
                    OpenMusicQuickFilter.TELUGU,
                    OpenMusicQuickFilter.MALAYALAM,
                    OpenMusicQuickFilter.KANNADA
                )
                else -> listOf(
                    // Hindi belt, Maharashtra, Gujarat, West Bengal, or unknown Indian state
                    OpenMusicQuickFilter.HINDI,
                    OpenMusicQuickFilter.PUNJABI,
                    OpenMusicQuickFilter.ENGLISH,
                    OpenMusicQuickFilter.TAMIL,
                    OpenMusicQuickFilter.TELUGU,
                    OpenMusicQuickFilter.MALAYALAM,
                    OpenMusicQuickFilter.KANNADA
                )
            }
        } else {
            listOf(
                OpenMusicQuickFilter.ENGLISH,
                OpenMusicQuickFilter.HINDI,
                OpenMusicQuickFilter.PUNJABI,
                OpenMusicQuickFilter.TAMIL,
                OpenMusicQuickFilter.TELUGU,
                OpenMusicQuickFilter.MALAYALAM,
                OpenMusicQuickFilter.KANNADA
            )
        }

        return if (sysLangFilter != null && sysLangFilter != OpenMusicQuickFilter.ENGLISH && sysLangFilter in baseOrder) {
            listOf(sysLangFilter) + baseOrder.filterNot { it == sysLangFilter }
        } else {
            baseOrder
        }
    }

    /**
     * Dynamically orders `OpenMusicQuickFilter` chips combining:
     * 1. `TRENDING` anchored at #0
     * 2. User-pinned chips
     * 3. `RecoDao` learned `lang:*` weights (takes over once `totalEvents >= 5`)
     * 4. Local `MediaStore` library language share
     * 5. Day-1 regional state/country prior
     * 6. Deterministic daily rotation (`dayEpoch`) for untouched genre chips
     */
    fun orderQuickFilters(
        profile: RegionalProfile,
        localTracks: List<Track> = emptyList(),
        recoDao: RecoDao? = null,
        pinned: Set<OpenMusicQuickFilter> = emptySet(),
        dayEpoch: Long = System.currentTimeMillis() / 86_400_000L
    ): List<OpenMusicQuickFilter> {
        val totalEvents = runCatching { recoDao?.totalEvents() ?: 0 }.getOrDefault(0)
        val langKeys = FILTER_TO_LANG_CODE.values.map { "lang:$it" }
        val tasteWeights = runCatching { recoDao?.taste(langKeys).orEmpty() }.getOrDefault(emptyMap())

        // Local library language shares
        val localCounts = HashMap<String, Int>()
        var localTotal = 0
        for (t in localTracks.take(400)) {
            val lang = HybridEndlessQueueEngine.detectLanguageFamily(t) ?: continue
            localCounts[lang] = (localCounts[lang] ?: 0) + 1
            localTotal++
        }

        val regionalPrior = regionalLanguagePrior(profile)
        val priorBlend = (1.0 - (totalEvents / 12.0).coerceIn(0.0, 0.85))

        val scoredLanguages = regionalPrior.mapIndexed { idx, filter ->
            val langCode = FILTER_TO_LANG_CODE[filter]
            val priorScore = ((regionalPrior.size - idx).toDouble() / regionalPrior.size.toDouble()) * priorBlend
            val libraryShare = if (localTotal > 0 && langCode != null) {
                (localCounts[langCode] ?: 0).toDouble() / localTotal.toDouble()
            } else {
                0.0
            }
            val recoWeight = if (langCode != null) {
                (tasteWeights["lang:$langCode"] ?: 0.0).coerceAtLeast(-0.5)
            } else {
                0.0
            }
            val tasteBoost = if (totalEvents >= 5) recoWeight * 4.5 else recoWeight * 1.5
            val totalScore = priorScore + (libraryShare * 1.6) + tasteBoost
            filter to totalScore
        }.sortedByDescending { it.second }.map { it.first }

        // Gently rotate discovery genres once per dayEpoch so Explore stays fresh
        val rot = ((dayEpoch % DISCOVERY_GENRE_FILTERS.size).toInt() + DISCOVERY_GENRE_FILTERS.size) % DISCOVERY_GENRE_FILTERS.size
        val rotatedGenres = DISCOVERY_GENRE_FILTERS.drop(rot) + DISCOVERY_GENRE_FILTERS.take(rot)

        val ordered = LinkedHashSet<OpenMusicQuickFilter>()
        ordered += OpenMusicQuickFilter.TRENDING
        pinned.filterNot { it == OpenMusicQuickFilter.TRENDING }.forEach { ordered += it }
        if (profile.countryCode.equals("IN", ignoreCase = true)) {
            scoredLanguages.forEach { ordered += it }
            rotatedGenres.forEach { ordered += it }
        } else {
            ordered += OpenMusicQuickFilter.ENGLISH
            rotatedGenres.take(4).forEach { ordered += it }
            scoredLanguages.forEach { ordered += it }
            rotatedGenres.drop(4).forEach { ordered += it }
        }
        OpenMusicQuickFilter.entries.forEach { ordered += it }
        return ordered.toList()
    }

    /**
     * Builds a dynamic search bar placeholder reflecting the listener's top 3 chips
     * instead of a hardcoded language string.
     */
    fun buildSearchPlaceholder(orderedFilters: List<OpenMusicQuickFilter>): String {
        val topLabels = orderedFilters
            .filterNot { it == OpenMusicQuickFilter.TRENDING }
            .take(3)
            .map { it.label }
        return if (topLabels.isNotEmpty()) {
            "Search ${topLabels.joinToString(", ")}, artists…"
        } else {
            "Search songs, artists, albums…"
        }
    }

    fun defaultChartRegion(countryCode: String): PublicChartRegion = when (countryCode.uppercase()) {
        "IN" -> PublicChartRegion.INDIA
        "US" -> PublicChartRegion.USA
        "GB" -> PublicChartRegion.UK
        else -> PublicChartRegion.GLOBAL
    }

    fun orderChartRegions(countryCode: String): List<PublicChartRegion> {
        val primary = defaultChartRegion(countryCode)
        val ordered = LinkedHashSet<PublicChartRegion>()
        ordered += primary
        if (primary != PublicChartRegion.GLOBAL) ordered += PublicChartRegion.GLOBAL
        ordered += PublicChartRegion.FULL_SONGS
        PublicChartRegion.entries.forEach { ordered += it }
        return ordered.toList()
    }

    /**
     * Records today's chart rank snapshot and computes honest velocity badges (`▲ +N`, `New`, `#1`)
     * by comparing against the previous day's snapshot.
     */
    fun computeVelocityBadges(
        context: Context,
        region: PublicChartRegion,
        entries: List<PublicChartEntry>,
        dayEpoch: Long = System.currentTimeMillis() / 86_400_000L
    ): Map<String, String> {
        if (entries.isEmpty()) return emptyMap()
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val snapKey = KEY_CHART_SNAPSHOT_PREFIX + region.name
        val dayKey = KEY_CHART_DAY_PREFIX + region.name

        val prevDay = prefs.getLong(dayKey, -1L)
        val prevRaw = prefs.getString(snapKey, null)
        val prevMap = parseRankMap(prevRaw)

        val currentMap = LinkedHashMap<String, Int>(entries.size)
        entries.forEach { e -> currentMap[chartEntryKey(e)] = e.rank }

        val badges = computeVelocityFromSnapshots(entries, prevMap)

        if (prevDay != dayEpoch) {
            val serialized = JSONObject().apply {
                currentMap.forEach { (k, v) -> put(k, v) }
            }.toString()
            prefs.edit()
                .putString(snapKey, serialized)
                .putLong(dayKey, dayEpoch)
                .apply()
        }
        return badges
    }

    internal fun computeVelocityFromSnapshots(
        entries: List<PublicChartEntry>,
        previousRanks: Map<String, Int>
    ): Map<String, String> {
        val out = HashMap<String, String>()
        for (entry in entries) {
            val key = chartEntryKey(entry)
            val prevRank = previousRanks[key]
            val badge = when {
                previousRanks.isNotEmpty() && prevRank == null -> "New"
                prevRank != null && (prevRank - entry.rank) >= 2 -> "▲ +${prevRank - entry.rank}"
                entry.rank == 1 -> "#1 Today"
                else -> null
            }
            if (badge != null) out[key] = badge
        }
        return out
    }

    /**
     * Predictive "Picked Before Your Mind" chart ranking:
     * Scores live chart entries through MusicGallery's production [RecommendationEngine]
     * using live [RecoDao] taste vectors + current time-of-day/context, surfacing the
     * trending tracks that best match the user right now.
     */
    fun enrichAndPredictChart(
        entries: List<PublicChartEntry>,
        recommendationEngine: RecommendationEngine?,
        velocityBadges: Map<String, String> = emptyMap(),
        hourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY),
        dayEpoch: Long = System.currentTimeMillis() / 86_400_000L,
        lastTrackKey: String? = null,
        prioritizePersonalFit: Boolean = false
    ): List<EnrichedChartEntry> {
        if (entries.isEmpty()) return emptyList()
        if (recommendationEngine == null) {
            return entries.map { e ->
                EnrichedChartEntry(
                    entry = e,
                    velocityLabel = velocityBadges[chartEntryKey(e)]
                )
            }
        }

        val entryByKey = LinkedHashMap<String, PublicChartEntry>(entries.size)
        val candidates = ArrayList<Candidate>(entries.size)
        for (e in entries) {
            val key = chartEntryKey(e)
            if (entryByKey.putIfAbsent(key, e) != null) continue
            val tempTrack = e.fullTrack ?: Track(
                id = -((key.hashCode().toLong() and 0x3FFFFFFFL) + 1_000_000L),
                title = e.title,
                artist = e.artist,
                album = e.album.ifBlank { e.genre },
                durationMs = e.durationMs,
                stableTrackKey = key
            )
            val lang = HybridEndlessQueueEngine.detectLanguageFamily(tempTrack)
            val energy = when (HybridEndlessQueueEngine.classifyTrackVibe(tempTrack).cluster) {
                MoodCluster.HIGH_ENERGY_HYPE -> 0.88f
                MoodCluster.UPBEAT_GROOVE -> 0.72f
                MoodCluster.CHILL_MELODIC -> 0.45f
                MoodCluster.SAD_EMOTIONAL -> 0.28f
                MoodCluster.AMBIENT_SLEEP -> 0.16f
            }
            candidates += Candidate(
                id = key,
                artist = e.artist,
                album = e.album.takeIf { it.isNotBlank() },
                language = lang,
                energy = energy,
                source = Source.CC,
                catalogId = "charts",
                isCached = e.fullTrack != null
            )
        }

        val ctx = RecoContext(
            hour = hourOfDay,
            lastTrackId = lastTrackKey,
            dayEpoch = dayEpoch
        )
        val explained = runCatching {
            recommendationEngine.rankWithExplanations(
                cands = candidates,
                ctx = ctx,
                size = candidates.size,
                onlineMix = 1.0
            )
        }.getOrDefault(emptyList())

        val expByKey = explained.associate { it.first.id to it.second }
        val slot = slotOf(hourOfDay)
        val timeLabel = when (slot) {
            "morning" -> "Morning Pick"
            "midday" -> "Midday Vibe"
            "evening" -> "Evening Vibe"
            else -> "Late-Night Pick"
        }

        val orderedEntries = if (prioritizePersonalFit && explained.isNotEmpty()) {
            explained.mapNotNull { entryByKey[it.first.id] }
        } else {
            entries
        }

        return orderedEntries.map { e ->
            val key = chartEntryKey(e)
            val exp = expByKey[key]
            val highMatch = exp != null && (exp.tasteScore >= 0.20 || exp.affinityScore >= 0.25 || exp.reason == "taste_match" || exp.reason == "familiar_affinity")
            val reasonLabel = when {
                exp == null -> null
                exp.reason == "familiar_affinity" -> "Your Sound"
                exp.reason == "taste_match" || exp.tasteScore >= 0.20 -> "Matches Your Vibe"
                exp.reason == "session_continuity" -> "Up Next Fit"
                exp.contextFitScore >= 0.85 -> timeLabel
                else -> null
            }
            EnrichedChartEntry(
                entry = e,
                velocityLabel = velocityBadges[key],
                vibeMatchLabel = reasonLabel,
                isHighVibeMatch = highMatch
            )
        }
    }

    internal fun chartEntryKey(entry: PublicChartEntry): String =
        "${entry.artist.trim().lowercase()}|${entry.title.trim().lowercase()}"

    private fun parseRankMap(raw: String?): Map<String, Int> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val json = JSONObject(raw)
            val map = HashMap<String, Int>()
            val keys = json.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                map[k] = json.optInt(k, 0)
            }
            map
        }.getOrDefault(emptyMap())
    }
}
