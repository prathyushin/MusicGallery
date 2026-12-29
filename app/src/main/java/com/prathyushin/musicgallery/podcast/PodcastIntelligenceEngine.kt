package com.prathyushin.musicgallery.podcast

import android.content.Context
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.model.TrackSource
import com.prathyushin.musicgallery.webshield.YtClientTrack
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.exp
import kotlin.math.ln

enum class MediaDomain {
    MUSIC,
    PODCAST
}

enum class PodcastDurationBucket(val label: String) {
    SHORT_UNDER_20M("Short (<20m)"),
    MEDIUM_20_TO_50M("Medium (20–50m)"),
    LONG_FORM_OVER_50M("Deep Dive (50m+)")
}

data class PodcastCandidate(
    val episodeId: String,
    val title: String,
    val creator: String,
    val topicTags: List<String> = emptyList(),
    val language: String = "en",
    val durationSec: Int = 0,
    val artworkUrl: String = "",
    val isYtPodcast: Boolean = false
)

data class PodcastListeningEvent(
    val episodeId: String,
    val title: String,
    val creator: String,
    val topicTags: List<String>,
    val language: String,
    val durationMs: Long,
    val playedMs: Long,
    val positionMs: Long,
    val isCompleted: Boolean,
    val isEarlySkip: Boolean,
    val isReplay: Boolean = false,
    val timestampMs: Long = System.currentTimeMillis(),
    val hourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY),
    val isYtPodcast: Boolean = false,
    val artworkUrl: String = ""
)

data class PodcastRecentEntry(
    val episodeId: String,
    val title: String,
    val creator: String,
    val artworkUrl: String,
    val durationMs: Long,
    val positionMs: Long,
    val lastPlayedAtMs: Long,
    val isYtPodcast: Boolean,
    val isCompleted: Boolean
) {
    val progressFraction: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
}

/**
 * Dedicated on-device Podcast Listener Fingerprint — completely isolated from Music's taste profile.
 */
data class PodcastListenerFingerprint(
    val fingerprintId: String,
    val creatorAffinities: Map<String, Double>,
    val topicAffinities: Map<String, Double>,
    val languageAffinities: Map<String, Double>,
    val durationBucketAffinities: Map<PodcastDurationBucket, Double>,
    val timeSlotAffinities: Map<Int, Double>,
    val preferredDurationBucket: PodcastDurationBucket,
    val completionRate: Double,
    val skipRate: Double,
    val totalEvents: Int,
    val completedEpisodeIds: Set<String>
) {
    val topTopics: List<String>
        get() = topicAffinities.entries.sortedByDescending { it.value }.map { it.key }.take(5)

    val topCreators: List<String>
        get() = creatorAffinities.entries.sortedByDescending { it.value }.map { it.key }.take(5)
}

data class RankedPodcastCandidate(
    val candidate: PodcastCandidate,
    val score: Double,
    val reason: String
)

/**
 * Isolated Podcast Intelligence Engine:
 * - Enforces strict Music <-> Podcast domain separation so Podcasts NEVER pollute Music's
 *   Recently Played, Most Played, RecoDao, or Taste Vectors (while still allowing mini-player
 *   play/pause controls across the app).
 * - Maintains a dedicated on-device Podcast Recently Played & Continue Listening store.
 * - Computes an on-device Podcast Listener Fingerprint (creators, topics, languages, duration
 *   preference, time-of-day slots) and ranks Podcast Feeds, Up Next, and Search results.
 */
object PodcastIntelligenceEngine {
    private const val PREFS_NAME = "mg_podcast_intelligence_v1"
    private const val KEY_EVENTS_JSON = "podcast_events_json"
    private const val KEY_RECENTS_JSON = "podcast_recents_json"
    private const val KEY_KNOWN_YT_PODCAST_IDS = "known_yt_podcast_ids_v1"
    private const val MAX_EVENTS = 250
    private const val MAX_RECENTS = 40

    private val knownPodcastVideoIds = ConcurrentHashMap.newKeySet<String>()
    private val inMemoryEvents = ArrayList<PodcastListeningEvent>()
    private val inMemoryRecents = LinkedHashMap<String, PodcastRecentEntry>()

    private val TOPIC_KEYWORDS: Map<String, List<String>> = mapOf(
        "tech" to listOf("tech", "technology", "ai", "software", "coding", "programming", "developer", "gadget", "startup", "cyber"),
        "malayalam" to listOf("malayalam", "kerala", "mallu", "kochi", "trivandrum", "kozhikode"),
        "india" to listOf("india", "indian", "bharat", "bollywood", "desi", "hindi", "tamil"),
        "science" to listOf("science", "physics", "space", "biology", "neuroscience", "huberman", "cosmos", "research"),
        "comedy" to listOf("comedy", "funny", "standup", "humor", "laugh", "roast", "banter"),
        "stories" to listOf("story", "stories", "storytelling", "thriller", "mystery", "crime", "fiction", "audiobook", "horror"),
        "business" to listOf("business", "finance", "investing", "money", "entrepreneur", "founder", "market", "economy"),
        "news" to listOf("news", "daily", "world", "politics", "geopolitics", "current affairs", "briefing"),
        "music_talk" to listOf("music", "composer", "singer", "producer", "songwriter", "behind the music", "album breakdown")
    )

    // --- Domain Classification (Strict Music vs Podcast Separation) ---

    fun registerPodcastVideoId(videoId: String, context: Context? = null) {
        val clean = videoId.trim()
        if (clean.isEmpty()) return
        knownPodcastVideoIds.add(clean)
        if (context != null) {
            runCatching {
                val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                val existing = prefs.getStringSet(KEY_KNOWN_YT_PODCAST_IDS, emptySet())?.toMutableSet() ?: mutableSetOf()
                if (existing.add(clean)) {
                    val trimmed = if (existing.size > 300) existing.take(300).toSet() else existing
                    prefs.edit().putStringSet(KEY_KNOWN_YT_PODCAST_IDS, trimmed).apply()
                }
            }
        }
    }

    fun hydrateKnownPodcastIds(context: Context) {
        runCatching {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.getStringSet(KEY_KNOWN_YT_PODCAST_IDS, emptySet())?.forEach { id ->
                if (id.isNotBlank()) knownPodcastVideoIds.add(id)
            }
        }
    }

    fun isKnownPodcastId(videoId: String?): Boolean {
        val clean = videoId?.trim().orEmpty()
        return clean.isNotEmpty() && clean in knownPodcastVideoIds
    }

    fun classifyDomain(track: Track): MediaDomain =
        if (isPodcastTrack(track)) MediaDomain.PODCAST else MediaDomain.MUSIC

    fun isPodcastTrack(track: Track): Boolean {
        if (track.source is TrackSource.PodcastEpisodeSource) return true
        val key = track.resolvedStableKey().lowercase(Locale.ROOT)
        if (key.startsWith("podcast:") || key.startsWith("ytpodcast:")) return true
        val uri = track.contentUri?.lowercase(Locale.ROOT).orEmpty()
        if (uri.startsWith("podcast:") || uri.contains("podcast_episode")) return true
        if (track.folderName.contains("podcast", ignoreCase = true) ||
            track.folderPath.contains("podcast", ignoreCase = true)
        ) {
            return true
        }
        val ytId = extractYtVideoId(track)
        if (ytId != null && isKnownPodcastId(ytId)) return true
        return false
    }

    private fun extractYtVideoId(track: Track): String? {
        val key = track.resolvedStableKey()
        if (key.startsWith("yt:", ignoreCase = true)) return key.substringAfter("yt:").trim().takeIf { it.isNotEmpty() }
        val uri = track.contentUri.orEmpty()
        val match = Regex("""(?:v=|youtu\.be/|yt://)([A-Za-z0-9_-]{8,})""").find(uri)
        return match?.groupValues?.getOrNull(1)
    }

    // --- Inference Helpers ---

    fun durationBucketOf(durationSec: Int): PodcastDurationBucket = when {
        durationSec in 1 until 1200 -> PodcastDurationBucket.SHORT_UNDER_20M
        durationSec in 1200 until 3000 -> PodcastDurationBucket.MEDIUM_20_TO_50M
        durationSec >= 3000 -> PodcastDurationBucket.LONG_FORM_OVER_50M
        else -> PodcastDurationBucket.MEDIUM_20_TO_50M
    }

    fun inferTopics(title: String, creator: String, explicitTags: List<String> = emptyList()): List<String> {
        val combined = "$title $creator ${explicitTags.joinToString(" ")}".lowercase(Locale.ROOT)
        val out = LinkedHashSet<String>()
        explicitTags.map { it.trim().lowercase(Locale.ROOT) }.filter { it.isNotBlank() }.forEach { out.add(it) }
        TOPIC_KEYWORDS.forEach { (topic, keywords) ->
            if (keywords.any { kw -> combined.contains(kw) }) {
                out.add(topic)
            }
        }
        if (out.isEmpty()) out.add("general")
        return out.toList()
    }

    fun inferLanguage(title: String, creator: String): String {
        val text = "$title $creator".lowercase(Locale.ROOT)
        return when {
            text.any { it in '\u0D00'..'\u0D7F' } || text.contains("malayalam") || text.contains("kerala") -> "ml"
            text.any { it in '\u0900'..'\u097F' } || text.contains("hindi") -> "hi"
            text.any { it in '\u0B80'..'\u0BFF' } || text.contains("tamil") -> "ta"
            text.any { it in '\u0C00'..'\u0C7F' } || text.contains("telugu") -> "te"
            else -> "en"
        }
    }

    fun timeSlotOf(hourOfDay: Int): Int = when (hourOfDay.coerceIn(0, 23)) {
        in 5..10 -> 0  // Morning / Commute
        in 11..16 -> 1 // Workday
        in 17..21 -> 2 // Evening
        else -> 3      // Late Night
    }

    fun fromYtPodcastTrack(track: YtClientTrack, categoryHint: String = ""): PodcastCandidate {
        val explicit = if (categoryHint.isNotBlank() && !categoryHint.equals("Trending", ignoreCase = true)) {
            listOf(categoryHint.lowercase(Locale.ROOT))
        } else {
            emptyList()
        }
        return PodcastCandidate(
            episodeId = track.videoId,
            title = track.title,
            creator = track.artist,
            topicTags = inferTopics(track.title, track.artist, explicit),
            language = inferLanguage(track.title, track.artist),
            durationSec = track.durationSec,
            artworkUrl = track.artworkUrl,
            isYtPodcast = true
        )
    }

    // --- Event Recording & Dedicated Podcast Recently Played ---

    @Synchronized
    fun recordEpisodeStarted(
        context: Context?,
        episodeId: String,
        title: String,
        creator: String,
        artworkUrl: String = "",
        durationMs: Long = 0L,
        isYtPodcast: Boolean = false,
        nowMs: Long = System.currentTimeMillis()
    ) {
        val cleanId = episodeId.trim()
        if (cleanId.isEmpty()) return
        if (isYtPodcast) registerPodcastVideoId(cleanId, context)
        if (context != null && inMemoryRecents.isEmpty()) loadFromPrefs(context)

        val existing = inMemoryRecents[cleanId]
        val entry = PodcastRecentEntry(
            episodeId = cleanId,
            title = title.trim().ifBlank { existing?.title ?: "Podcast Episode" },
            creator = creator.trim().ifBlank { existing?.creator ?: "Podcast" },
            artworkUrl = artworkUrl.ifBlank { existing?.artworkUrl.orEmpty() },
            durationMs = if (durationMs > 0L) durationMs else (existing?.durationMs ?: 0L),
            positionMs = existing?.positionMs ?: 0L,
            lastPlayedAtMs = nowMs,
            isYtPodcast = isYtPodcast,
            isCompleted = false
        )
        inMemoryRecents.remove(cleanId)
        inMemoryRecents[cleanId] = entry
        trimRecents()
        if (context != null) persistRecents(context)
    }

    @Synchronized
    fun recordListeningEvent(
        context: Context?,
        event: PodcastListeningEvent
    ) {
        if (event.episodeId.isBlank()) return
        if (event.isYtPodcast) registerPodcastVideoId(event.episodeId, context)
        if (context != null && inMemoryEvents.isEmpty() && inMemoryRecents.isEmpty()) {
            loadFromPrefs(context)
        }

        inMemoryEvents.add(event)
        while (inMemoryEvents.size > MAX_EVENTS) {
            inMemoryEvents.removeAt(0)
        }

        val existing = inMemoryRecents[event.episodeId]
        val mergedDur = if (event.durationMs > 0L) event.durationMs else (existing?.durationMs ?: 0L)
        val updatedRecent = PodcastRecentEntry(
            episodeId = event.episodeId,
            title = event.title.ifBlank { existing?.title ?: "Podcast Episode" },
            creator = event.creator.ifBlank { existing?.creator ?: "Podcast" },
            artworkUrl = event.artworkUrl.ifBlank { existing?.artworkUrl.orEmpty() },
            durationMs = mergedDur,
            positionMs = event.positionMs.coerceAtLeast(0L),
            lastPlayedAtMs = event.timestampMs,
            isYtPodcast = event.isYtPodcast,
            isCompleted = event.isCompleted || (mergedDur > 0L && event.positionMs >= (mergedDur * 0.90).toLong())
        )
        inMemoryRecents.remove(event.episodeId)
        inMemoryRecents[event.episodeId] = updatedRecent
        trimRecents()

        if (context != null) {
            persistEvents(context)
            persistRecents(context)
        }
    }

    @Synchronized
    fun getRecentlyPlayedPodcasts(context: Context? = null, limit: Int = 20): List<PodcastRecentEntry> {
        if (context != null && inMemoryRecents.isEmpty()) loadFromPrefs(context)
        return inMemoryRecents.values
            .sortedByDescending { it.lastPlayedAtMs }
            .take(limit)
    }

    // --- Podcast Listener Fingerprinting ---

    @Synchronized
    fun buildFingerprint(
        context: Context? = null,
        followedCreators: Set<String> = emptySet(),
        nowMs: Long = System.currentTimeMillis()
    ): PodcastListenerFingerprint {
        if (context != null && inMemoryEvents.isEmpty()) loadFromPrefs(context)

        val creatorScores = LinkedHashMap<String, Double>()
        val topicScores = LinkedHashMap<String, Double>()
        val langScores = LinkedHashMap<String, Double>()
        val bucketScores = LinkedHashMap<PodcastDurationBucket, Double>()
        val slotScores = LinkedHashMap<Int, Double>()
        val completedIds = LinkedHashSet<String>()

        followedCreators.forEach { creator ->
            val norm = creator.trim().lowercase(Locale.ROOT)
            if (norm.isNotEmpty()) {
                creatorScores[norm] = (creatorScores[norm] ?: 0.0) + 1.5
            }
        }

        var completedCount = 0
        var skipCount = 0

        for (ev in inMemoryEvents) {
            val ageDays = ((nowMs - ev.timestampMs).coerceAtLeast(0L)).toDouble() / (24.0 * 3600.0 * 1000.0)
            val decay = exp(-ageDays / 21.0) // 21-day half-life for podcast habits
            val completion = when {
                ev.isCompleted -> 1.0
                ev.durationMs > 0L -> (ev.playedMs.toDouble() / ev.durationMs.toDouble()).coerceIn(0.0, 1.0)
                else -> (ev.playedMs.toDouble() / 1_200_000.0).coerceIn(0.0, 0.85)
            }
            val reward = when {
                ev.isEarlySkip -> -1.1
                ev.isCompleted -> 1.4 + (if (ev.isReplay) 0.5 else 0.0)
                completion >= 0.5 -> 0.8 + completion * 0.5
                ev.playedMs >= 180_000L -> 0.45
                else -> 0.1
            } * decay

            if (ev.isCompleted || completion >= 0.80) {
                completedCount++
                completedIds.add(ev.episodeId)
            }
            if (ev.isEarlySkip) skipCount++

            val normCreator = ev.creator.trim().lowercase(Locale.ROOT)
            if (normCreator.isNotEmpty()) {
                creatorScores[normCreator] = (creatorScores[normCreator] ?: 0.0) + reward
            }
            val topics = if (ev.topicTags.isNotEmpty()) ev.topicTags else inferTopics(ev.title, ev.creator)
            topics.forEach { t ->
                val nt = t.trim().lowercase(Locale.ROOT)
                if (nt.isNotEmpty()) {
                    topicScores[nt] = (topicScores[nt] ?: 0.0) + reward
                }
            }
            val lang = ev.language.trim().lowercase(Locale.ROOT).ifBlank { inferLanguage(ev.title, ev.creator) }
            langScores[lang] = (langScores[lang] ?: 0.0) + reward

            val bucket = durationBucketOf((ev.durationMs / 1000L).toInt())
            bucketScores[bucket] = (bucketScores[bucket] ?: 0.0) + reward

            val slot = timeSlotOf(ev.hourOfDay)
            slotScores[slot] = (slotScores[slot] ?: 0.0) + reward.coerceAtLeast(0.0)
        }

        val preferredBucket = bucketScores.entries.maxByOrNull { it.value }?.key
            ?: PodcastDurationBucket.MEDIUM_20_TO_50M
        val total = inMemoryEvents.size
        val compRate = if (total > 0) completedCount.toDouble() / total else 0.0
        val skRate = if (total > 0) skipCount.toDouble() / total else 0.0

        val sigInput = buildString {
            append("topics:")
            append(topicScores.entries.sortedByDescending { it.value }.take(4).joinToString(",") { it.key })
            append("|creators:")
            append(creatorScores.entries.sortedByDescending { it.value }.take(3).joinToString(",") { it.key })
            append("|bucket:")
            append(preferredBucket.name)
            append("|lang:")
            append(langScores.entries.sortedByDescending { it.value }.take(2).joinToString(",") { it.key })
        }
        val fpId = sha256Short(sigInput)

        return PodcastListenerFingerprint(
            fingerprintId = fpId,
            creatorAffinities = creatorScores,
            topicAffinities = topicScores,
            languageAffinities = langScores,
            durationBucketAffinities = bucketScores,
            timeSlotAffinities = slotScores,
            preferredDurationBucket = preferredBucket,
            completionRate = compRate,
            skipRate = skRate,
            totalEvents = total,
            completedEpisodeIds = completedIds
        )
    }

    // --- Personalized Podcast Feed & Search Ranking ---

    fun rankEpisodes(
        candidates: List<PodcastCandidate>,
        fingerprint: PodcastListenerFingerprint,
        followedCreators: Set<String> = emptySet(),
        currentHourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY),
        maxPerCreator: Int = 2,
        limit: Int = 30
    ): List<RankedPodcastCandidate> {
        if (candidates.isEmpty()) return emptyList()
        val followedNorm = followedCreators.map { it.trim().lowercase(Locale.ROOT) }.toSet()
        val activeSlot = timeSlotOf(currentHourOfDay)
        val slotWeight = ((fingerprint.timeSlotAffinities[activeSlot] ?: 0.0) / 5.0).coerceIn(0.0, 0.35)

        val scored = candidates.mapIndexed { idx, cand ->
            val normCreator = cand.creator.trim().lowercase(Locale.ROOT)
            val topics = if (cand.topicTags.isNotEmpty()) cand.topicTags else inferTopics(cand.title, cand.creator)
            val lang = cand.language.trim().lowercase(Locale.ROOT).ifBlank { inferLanguage(cand.title, cand.creator) }
            val bucket = durationBucketOf(cand.durationSec)

            val creatorAff = (fingerprint.creatorAffinities[normCreator] ?: 0.0).coerceIn(-3.0, 6.0)
            val followBoost = if (normCreator in followedNorm) 2.2 else 0.0
            val topicAff = topics.sumOf { (fingerprint.topicAffinities[it.lowercase(Locale.ROOT)] ?: 0.0).coerceIn(-2.5, 5.0) } /
                topics.size.coerceAtLeast(1)
            val langAff = (fingerprint.languageAffinities[lang] ?: 0.0).coerceIn(-2.0, 4.0)
            val bucketAff = (fingerprint.durationBucketAffinities[bucket] ?: 0.0).coerceIn(-2.0, 3.0)
            val bucketMatchBonus = if (fingerprint.totalEvents > 0 && bucket == fingerprint.preferredDurationBucket) 0.75 else 0.0
            val completedPenalty = if (cand.episodeId in fingerprint.completedEpisodeIds) -4.5 else 0.0
            val basePositionBonus = 0.25 / ln(idx + 2.0)

            val totalScore = (creatorAff * 1.35) +
                followBoost +
                (topicAff * 1.45) +
                (langAff * 0.85) +
                (bucketAff * 0.65) +
                bucketMatchBonus +
                slotWeight +
                completedPenalty +
                basePositionBonus

            val reason = when {
                normCreator in followedNorm -> "From a creator you follow"
                creatorAff >= 1.2 -> "Matches your favorite host"
                topicAff >= 1.0 -> "Matches your ${topics.first()} taste"
                bucketMatchBonus > 0.0 -> "Fits your ${bucket.label} listening style"
                else -> "Fresh podcast pick"
            }
            RankedPodcastCandidate(candidate = cand, score = totalScore, reason = reason)
        }.sortedByDescending { it.score }

        // Diversity cap: avoid flooding feed with a single creator
        val creatorCounts = HashMap<String, Int>()
        val result = ArrayList<RankedPodcastCandidate>(limit.coerceAtMost(scored.size))
        val overflow = ArrayList<RankedPodcastCandidate>()
        for (item in scored) {
            val key = item.candidate.creator.trim().lowercase(Locale.ROOT).ifBlank { item.candidate.episodeId }
            val count = creatorCounts[key] ?: 0
            if (count < maxPerCreator) {
                creatorCounts[key] = count + 1
                result.add(item)
            } else {
                overflow.add(item)
            }
            if (result.size >= limit) break
        }
        for (item in overflow) {
            if (result.size >= limit) break
            result.add(item)
        }
        return result
    }

    fun rankSearchResults(
        query: String,
        candidates: List<PodcastCandidate>,
        fingerprint: PodcastListenerFingerprint,
        followedCreators: Set<String> = emptySet(),
        limit: Int = 25
    ): List<RankedPodcastCandidate> {
        val clean = query.trim().lowercase(Locale.ROOT)
        if (clean.isEmpty()) {
            return rankEpisodes(candidates, fingerprint, followedCreators, limit = limit)
        }
        val tokens = clean.split(Regex("\\s+")).filter { it.length >= 2 }
        val baseRanked = rankEpisodes(candidates, fingerprint, followedCreators, maxPerCreator = 4, limit = candidates.size)
        return baseRanked.map { item ->
            val titleLow = item.candidate.title.lowercase(Locale.ROOT)
            val creatorLow = item.candidate.creator.lowercase(Locale.ROOT)
            var lexScore = 0.0
            if (titleLow == clean || creatorLow == clean) lexScore += 10.0
            if (creatorLow.contains(clean)) lexScore += 6.0
            if (titleLow.contains(clean)) lexScore += 5.0
            tokens.forEach { tok ->
                if (titleLow.contains(tok)) lexScore += 1.6
                if (creatorLow.contains(tok)) lexScore += 1.8
            }
            item.copy(score = lexScore + (item.score * 0.45))
        }.sortedByDescending { it.score }.take(limit)
    }

    // --- Persistence ---

    private fun trimRecents() {
        while (inMemoryRecents.size > MAX_RECENTS) {
            val oldestKey = inMemoryRecents.entries.minByOrNull { it.value.lastPlayedAtMs }?.key ?: break
            inMemoryRecents.remove(oldestKey)
        }
    }

    private fun persistEvents(context: Context) {
        runCatching {
            val arr = JSONArray()
            inMemoryEvents.takeLast(MAX_EVENTS).forEach { ev ->
                arr.put(
                    JSONObject().apply {
                        put("id", ev.episodeId)
                        put("title", ev.title)
                        put("creator", ev.creator)
                        put("topics", JSONArray(ev.topicTags))
                        put("lang", ev.language)
                        put("dur", ev.durationMs)
                        put("played", ev.playedMs)
                        put("pos", ev.positionMs)
                        put("comp", ev.isCompleted)
                        put("skip", ev.isEarlySkip)
                        put("rep", ev.isReplay)
                        put("ts", ev.timestampMs)
                        put("hr", ev.hourOfDay)
                        put("yt", ev.isYtPodcast)
                        put("art", ev.artworkUrl)
                    }
                )
            }
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_EVENTS_JSON, arr.toString())
                .apply()
        }
    }

    private fun persistRecents(context: Context) {
        runCatching {
            val arr = JSONArray()
            inMemoryRecents.values.sortedByDescending { it.lastPlayedAtMs }.take(MAX_RECENTS).forEach { r ->
                arr.put(
                    JSONObject().apply {
                        put("id", r.episodeId)
                        put("title", r.title)
                        put("creator", r.creator)
                        put("art", r.artworkUrl)
                        put("dur", r.durationMs)
                        put("pos", r.positionMs)
                        put("ts", r.lastPlayedAtMs)
                        put("yt", r.isYtPodcast)
                        put("comp", r.isCompleted)
                    }
                )
            }
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_RECENTS_JSON, arr.toString())
                .apply()
        }
    }

    private fun loadFromPrefs(context: Context) {
        hydrateKnownPodcastIds(context)
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        runCatching {
            val rawEvents = prefs.getString(KEY_EVENTS_JSON, null)
            if (!rawEvents.isNullOrBlank()) {
                val arr = JSONArray(rawEvents)
                inMemoryEvents.clear()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val topicsArr = o.optJSONArray("topics")
                    val topics = buildList {
                        if (topicsArr != null) {
                            for (j in 0 until topicsArr.length()) {
                                topicsArr.optString(j).takeIf { it.isNotBlank() }?.let(::add)
                            }
                        }
                    }
                    inMemoryEvents.add(
                        PodcastListeningEvent(
                            episodeId = o.optString("id"),
                            title = o.optString("title"),
                            creator = o.optString("creator"),
                            topicTags = topics,
                            language = o.optString("lang", "en"),
                            durationMs = o.optLong("dur", 0L),
                            playedMs = o.optLong("played", 0L),
                            positionMs = o.optLong("pos", 0L),
                            isCompleted = o.optBoolean("comp", false),
                            isEarlySkip = o.optBoolean("skip", false),
                            isReplay = o.optBoolean("rep", false),
                            timestampMs = o.optLong("ts", 0L),
                            hourOfDay = o.optInt("hr", 12),
                            isYtPodcast = o.optBoolean("yt", false),
                            artworkUrl = o.optString("art", "")
                        )
                    )
                }
            }
        }
        runCatching {
            val rawRecents = prefs.getString(KEY_RECENTS_JSON, null)
            if (!rawRecents.isNullOrBlank()) {
                val arr = JSONArray(rawRecents)
                inMemoryRecents.clear()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id")
                    if (id.isBlank()) continue
                    val entry = PodcastRecentEntry(
                        episodeId = id,
                        title = o.optString("title"),
                        creator = o.optString("creator"),
                        artworkUrl = o.optString("art", ""),
                        durationMs = o.optLong("dur", 0L),
                        positionMs = o.optLong("pos", 0L),
                        lastPlayedAtMs = o.optLong("ts", 0L),
                        isYtPodcast = o.optBoolean("yt", false),
                        isCompleted = o.optBoolean("comp", false)
                    )
                    inMemoryRecents[id] = entry
                    if (entry.isYtPodcast) knownPodcastVideoIds.add(id)
                }
            }
        }
    }

    private fun sha256Short(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.take(6).joinToString("") { "%02x".format(it) }
    }

    @Synchronized
    internal fun resetForTesting() {
        knownPodcastVideoIds.clear()
        inMemoryEvents.clear()
        inMemoryRecents.clear()
    }
}
