package com.prathyushin.musicgallery.podcast

import android.content.Context
import com.prathyushin.musicgallery.data.InputSanitizer
import com.prathyushin.musicgallery.webshield.YtClientTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

enum class IntroSkipMode(val id: String, val label: String, val fixedSeconds: Int?) {
    SMART_AUTO("SMART_AUTO", "Smart Auto", null),
    SKIP_30("30", "30s", 30),
    SKIP_45("45", "45s", 45),
    SKIP_60("60", "60s", 60),
    SKIP_90("90", "90s", 90),
    OFF("OFF", "Off", 0);

    companion object {
        fun fromId(raw: String?): IntroSkipMode =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: SMART_AUTO
    }
}

data class FollowedYtPodcastCreator(
    val creatorKey: String,
    val name: String,
    val artworkUrl: String? = null,
    val followedAtMs: Long = System.currentTimeMillis(),
    val introSkipMode: IntroSkipMode = IntroSkipMode.SMART_AUTO
)

data class SavedYtPodcastEpisode(
    val videoId: String,
    val title: String,
    val creatorName: String,
    val artworkUrl: String? = null,
    val durationSec: Int = 0,
    val durationText: String = "",
    val savedAtMs: Long = System.currentTimeMillis()
) {
    fun toYtClientTrack(): YtClientTrack = YtClientTrack(
        videoId = videoId,
        title = title,
        artist = creatorName,
        durationText = durationText,
        durationSec = durationSec,
        artworkUrl = artworkUrl.orEmpty()
    )
}

data class IntroSkipSegment(
    val startSec: Double,
    val endSec: Double,
    val category: String
)

/**
 * 100% on-device local persistence for YT Podcast Creators (Follow/Unfollow),
 * per-creator Intro Skip preferences, and Saved/Bookmarked YT Podcast Episodes.
 * Zero server required — lives safely inside app-private storage.
 */
object YtPodcastLocalStore {

    private const val PREFS_NAME = "mg_yt_podcast_local_store"
    private const val KEY_FOLLOWED_CREATORS = "followed_creators_v1"
    private const val KEY_SAVED_EPISODES = "saved_episodes_v1"
    private const val KEY_CREATOR_INTRO_PREFIX = "creator_intro_mode_"
    private const val FIELD_SEP = "\u001F"
    private const val RECORD_SEP = "\u001E"

    fun normalizeCreatorKey(name: String): String =
        name.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")

    fun getFollowedCreators(context: Context): List<FollowedYtPodcastCreator> {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_FOLLOWED_CREATORS, "").orEmpty()
        if (raw.isBlank()) return emptyList()
        return raw.split(RECORD_SEP).mapNotNull { record ->
            val parts = record.split(FIELD_SEP)
            if (parts.size < 2) return@mapNotNull null
            val key = parts[0].trim()
            val name = parts[1].trim()
            if (key.isEmpty() || name.isEmpty()) return@mapNotNull null
            val artwork = parts.getOrNull(2)?.takeIf { it.isNotBlank() }
            val followedAt = parts.getOrNull(3)?.toLongOrNull() ?: 0L
            val mode = IntroSkipMode.fromId(
                prefs.getString("$KEY_CREATOR_INTRO_PREFIX$key", parts.getOrNull(4))
            )
            FollowedYtPodcastCreator(
                creatorKey = key,
                name = name,
                artworkUrl = artwork,
                followedAtMs = followedAt,
                introSkipMode = mode
            )
        }.sortedByDescending { it.followedAtMs }
    }

    fun isCreatorFollowed(context: Context, creatorName: String): Boolean {
        val key = normalizeCreatorKey(creatorName)
        if (key.isEmpty()) return false
        return getFollowedCreators(context).any { it.creatorKey == key }
    }

    fun toggleFollowCreator(
        context: Context,
        creatorName: String,
        artworkUrl: String? = null
    ): Boolean {
        val key = normalizeCreatorKey(creatorName)
        if (key.isEmpty()) return false
        val current = getFollowedCreators(context).toMutableList()
        val existingIdx = current.indexOfFirst { it.creatorKey == key }
        val nowFollowed = if (existingIdx >= 0) {
            current.removeAt(existingIdx)
            false
        } else {
            val existingMode = getCreatorIntroSkipMode(context, creatorName)
            current.add(
                0,
                FollowedYtPodcastCreator(
                    creatorKey = key,
                    name = creatorName.trim(),
                    artworkUrl = artworkUrl,
                    followedAtMs = System.currentTimeMillis(),
                    introSkipMode = existingMode
                )
            )
            true
        }
        persistFollowedCreators(context, current)
        return nowFollowed
    }

    fun getCreatorIntroSkipMode(context: Context, creatorName: String): IntroSkipMode {
        val key = normalizeCreatorKey(creatorName)
        if (key.isEmpty()) return IntroSkipMode.SMART_AUTO
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return IntroSkipMode.fromId(prefs.getString("$KEY_CREATOR_INTRO_PREFIX$key", null))
    }

    fun setCreatorIntroSkipMode(context: Context, creatorName: String, mode: IntroSkipMode) {
        val key = normalizeCreatorKey(creatorName)
        if (key.isEmpty()) return
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString("$KEY_CREATOR_INTRO_PREFIX$key", mode.id).apply()
    }

    private fun persistFollowedCreators(context: Context, creators: List<FollowedYtPodcastCreator>) {
        val serialized = creators.joinToString(RECORD_SEP) { c ->
            listOf(
                c.creatorKey.cleanSep(),
                c.name.cleanSep(),
                c.artworkUrl.orEmpty().cleanSep(),
                c.followedAtMs.toString(),
                c.introSkipMode.id
            ).joinToString(FIELD_SEP)
        }
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_FOLLOWED_CREATORS, serialized).apply()
    }

    fun getSavedEpisodes(context: Context): List<SavedYtPodcastEpisode> {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_SAVED_EPISODES, "").orEmpty()
        if (raw.isBlank()) return emptyList()
        return raw.split(RECORD_SEP).mapNotNull { record ->
            val parts = record.split(FIELD_SEP)
            if (parts.size < 3) return@mapNotNull null
            val videoId = parts[0].trim()
            val title = parts[1].trim()
            val creator = parts[2].trim()
            if (videoId.isEmpty() || title.isEmpty()) return@mapNotNull null
            SavedYtPodcastEpisode(
                videoId = videoId,
                title = title,
                creatorName = creator.ifBlank { "YouTube Podcast" },
                artworkUrl = parts.getOrNull(3)?.takeIf { it.isNotBlank() },
                durationSec = parts.getOrNull(4)?.toIntOrNull() ?: 0,
                durationText = parts.getOrNull(5).orEmpty(),
                savedAtMs = parts.getOrNull(6)?.toLongOrNull() ?: 0L
            )
        }.sortedByDescending { it.savedAtMs }
    }

    fun toggleSaveEpisode(context: Context, track: YtClientTrack): Boolean {
        val current = getSavedEpisodes(context).toMutableList()
        val existingIdx = current.indexOfFirst { it.videoId == track.videoId }
        val nowSaved = if (existingIdx >= 0) {
            current.removeAt(existingIdx)
            false
        } else {
            current.add(
                0,
                SavedYtPodcastEpisode(
                    videoId = track.videoId,
                    title = track.title,
                    creatorName = track.artist,
                    artworkUrl = track.artworkUrl,
                    durationSec = track.durationSec,
                    durationText = track.durationText,
                    savedAtMs = System.currentTimeMillis()
                )
            )
            true
        }
        val serialized = current.take(150).joinToString(RECORD_SEP) { ep ->
            listOf(
                ep.videoId.cleanSep(),
                ep.title.cleanSep(),
                ep.creatorName.cleanSep(),
                ep.artworkUrl.orEmpty().cleanSep(),
                ep.durationSec.toString(),
                ep.durationText.cleanSep(),
                ep.savedAtMs.toString()
            ).joinToString(FIELD_SEP)
        }
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_SAVED_EPISODES, serialized).apply()
        return nowSaved
    }

    private fun String.cleanSep(): String = replace(FIELD_SEP, " ").replace(RECORD_SEP, " ")
}

/**
 * Smart Intro Skip resolver for YT Client podcasts.
 *
 * Uses the public, zero-API-key SponsorBlock segments endpoint to detect leading video intros,
 * channel trailers, or opening sponsor reads (0..20s start), combined with per-creator custom
 * intro skip preferences saved locally on-device.
 */
object YtPodcastIntroSkipEngine {

    private data class CachedIntroResult(val segment: IntroSkipSegment?)
    private val segmentCache = ConcurrentHashMap<String, CachedIntroResult>()

    /**
     * Resolves the exact number of seconds to skip at the start of a YT podcast episode.
     * Returns 0 if no intro should be skipped.
     */
    suspend fun resolveIntroSkipSeconds(
        videoId: String,
        mode: IntroSkipMode,
        durationSec: Int
    ): Int {
        if (mode == IntroSkipMode.OFF) return 0
        val fixed = mode.fixedSeconds
        if (fixed != null && fixed > 0) {
            return clampSkipSeconds(fixed, durationSec)
        }
        // SMART_AUTO: query SponsorBlock for leading intro/sponsor segment
        val segment = fetchLeadingIntroSegment(videoId) ?: return 0
        val target = segment.endSec.toInt()
        return clampSkipSeconds(target, durationSec)
    }

    internal fun clampSkipSeconds(targetSec: Int, durationSec: Int): Int {
        if (targetSec <= 5) return 0
        if (durationSec > 0 && targetSec >= (durationSec - 15)) return 0
        return targetSec.coerceAtMost(240)
    }

    suspend fun fetchLeadingIntroSegment(videoId: String): IntroSkipSegment? = withContext(Dispatchers.IO) {
        val cleanId = videoId.trim()
        if (cleanId.isEmpty()) return@withContext null
        segmentCache[cleanId]?.let { return@withContext it.segment }

        val parsed = runCatching {
            val encodedId = URLEncoder.encode(cleanId, "UTF-8")
            val cats = URLEncoder.encode("""["intro","sponsor","selfpromo"]""", "UTF-8")
            val url = "https://sponsor.ajay.app/api/skipSegments?videoID=$encodedId&categories=$cats"
            val conn = InputSanitizer.openSafePublicHttpsConnection(
                rawUrl = url,
                allowHttpStream = false,
                connectTimeoutMs = 2_000,
                readTimeoutMs = 2_500,
                headers = mapOf("User-Agent" to "MusicGallery/6.1")
            )
            try {
                if (conn.responseCode !in 200..299) return@runCatching null
                val body = conn.inputStream.use { input ->
                    InputSanitizer.readBoundedUtf8(input, maxBytes = 256 * 1024)
                }
                parseLeadingIntroSegment(body)
            } finally {
                conn.disconnect()
            }
        }.getOrNull()

        segmentCache[cleanId] = CachedIntroResult(parsed)
        parsed
    }

    /**
     * Pure-Kotlin parser for SponsorBlock JSON arrays (100% JVM unit-testable).
     * Picks the latest-ending leading intro/sponsor segment that begins within the first 20 seconds.
     */
    internal fun parseLeadingIntroSegment(rawJson: String): IntroSkipSegment? {
        if (rawJson.isBlank()) return null
        val segmentRegex = Regex(
            """"category"\s*:\s*"([^"]+)"[^\{]*?"segment"\s*:\s*\[\s*([0-9]+(?:\.[0-9]+)?)\s*,\s*([0-9]+(?:\.[0-9]+)?)\s*\]"""
        )
        val altRegex = Regex(
            """"segment"\s*:\s*\[\s*([0-9]+(?:\.[0-9]+)?)\s*,\s*([0-9]+(?:\.[0-9]+)?)\s*\][^\}]*?"category"\s*:\s*"([^"]+)""""
        )
        val candidates = mutableListOf<IntroSkipSegment>()
        segmentRegex.findAll(rawJson).forEach { m ->
            val cat = m.groupValues[1]
            val start = m.groupValues[2].toDoubleOrNull() ?: return@forEach
            val end = m.groupValues[3].toDoubleOrNull() ?: return@forEach
            if (start <= 20.0 && end > start + 5.0 && end <= 240.0) {
                candidates += IntroSkipSegment(startSec = start, endSec = end, category = cat)
            }
        }
        if (candidates.isEmpty()) {
            altRegex.findAll(rawJson).forEach { m ->
                val start = m.groupValues[1].toDoubleOrNull() ?: return@forEach
                val end = m.groupValues[2].toDoubleOrNull() ?: return@forEach
                val cat = m.groupValues[3]
                if (start <= 20.0 && end > start + 5.0 && end <= 240.0) {
                    candidates += IntroSkipSegment(startSec = start, endSec = end, category = cat)
                }
            }
        }
        return candidates.maxByOrNull { it.endSec }
    }
}
