package com.prathyushin.musicgallery.radio

import com.prathyushin.musicgallery.data.MusicGalleryDatabase
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.ui.components.ActiveSeason
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.exp

enum class MusicMood(
    val label: String,
    val subtitle: String,
    val targetEnergy: Float,
    val targetRmsDb: Float,
    val keywords: List<String>
) {
    HAPPY(
        label = "Happy",
        subtitle = "Bright, feel-good grooves",
        targetEnergy = 0.68f,
        targetRmsDb = -11f,
        keywords = listOf("happy", "joy", "sun", "smile", "dance", "good", "feel", "love", "party", "pop")
    ),
    CHILL(
        label = "Chill",
        subtitle = "Laid-back, easygoing flow",
        targetEnergy = 0.34f,
        targetRmsDb = -16f,
        keywords = listOf("chill", "lofi", "lo-fi", "ambient", "soft", "acoustic", "easy", "breeze", "calm")
    ),
    ENERGETIC(
        label = "Energetic",
        subtitle = "High-voltage momentum",
        targetEnergy = 0.84f,
        targetRmsDb = -8f,
        keywords = listOf("energy", "power", "hype", "electro", "edm", "rock", "remix", "fast", "rush")
    ),
    WORKOUT(
        label = "Workout",
        subtitle = "Driving tempo for training",
        targetEnergy = 0.88f,
        targetRmsDb = -7.5f,
        keywords = listOf("workout", "gym", "run", "cardio", "beast", "pump", "phonk", "training", "sprint")
    ),
    HIP_HOP(
        label = "Hip-Hop",
        subtitle = "Beats, bars & heavy groove",
        targetEnergy = 0.64f,
        targetRmsDb = -10f,
        keywords = listOf("hip hop", "hip-hop", "hiphop", "rap", "trap", "beat", "beats", "drill", "freestyle", "cypher")
    ),
    FOCUS(
        label = "Focus",
        subtitle = "Steady, low-distraction flow",
        targetEnergy = 0.38f,
        targetRmsDb = -17f,
        keywords = listOf("focus", "study", "instrumental", "piano", "classical", "deep", "score", "theme")
    ),
    LATE_NIGHT(
        label = "Late Night",
        subtitle = "Nocturnal & atmospheric",
        targetEnergy = 0.30f,
        targetRmsDb = -16.5f,
        keywords = listOf("night", "midnight", "moon", "dark", "late", "slow", "dream", "neon", "drive")
    ),
    MELANCHOLY(
        label = "Melancholy",
        subtitle = "Reflective & soulful",
        targetEnergy = 0.26f,
        targetRmsDb = -18f,
        keywords = listOf("sad", "blue", "rain", "miss", "alone", "cry", "heart", "memory", "acoustic")
    )
}

data class CuratedMix(
    val title: String,
    val subtitle: String,
    val tracks: List<Track>
)

object VibeRecommendationEngine {
    private const val ARTIST_WINDOW_SIZE = 5
    private const val MS_PER_DAY = 86_400_000.0

    fun buildMoodMix(
        mood: MusicMood,
        tracks: List<Track>,
        indexedByMediaId: Map<Long, IndexedTrack>,
        radioEvents: List<PlaybackEventRecord>,
        favoriteIds: Set<Long>,
        nowMs: Long,
        limit: Int = 25
    ): CuratedMix {
        if (tracks.isEmpty()) return CuratedMix(mood.label, mood.subtitle, emptyList())
        val engagementByTrackId = computeRadioEngagement(radioEvents, nowMs)

        val scored = tracks.map { track ->
            val indexed = indexedByMediaId[track.id]
            var score = 0f

            val energy = indexed?.energyProxy ?: 0.5f
            val rms = indexed?.rmsDb ?: -13f
            val energyCloseness = 1f - abs(mood.targetEnergy - energy).coerceIn(0f, 1f)
            val rmsCloseness = 1f - (abs(mood.targetRmsDb - rms) / 24f).coerceIn(0f, 1f)
            score += 0.45f * energyCloseness + 0.20f * rmsCloseness

            val haystack = "${track.title} ${track.album} ${track.artist} ${track.folderName}".lowercase()
            val keywordHits = mood.keywords.count { haystack.contains(it) }
            if (keywordHits > 0) {
                score += (0.28f * keywordHits).coerceAtMost(0.55f)
            }

            if (track.id in favoriteIds) score += 0.08f
            indexed?.let { idx ->
                score += (engagementByTrackId[idx.id] ?: 0f).coerceIn(-0.35f, 0.25f)
            }

            track to score
        }.sortedByDescending { it.second }

        return CuratedMix(
            title = "${mood.label} Mix",
            subtitle = mood.subtitle,
            tracks = enforceArtistDiversity(scored.map { it.first }, limit)
        )
    }

    fun buildWeatherMix(
        season: ActiveSeason,
        tracks: List<Track>,
        indexedByMediaId: Map<Long, IndexedTrack>,
        favoriteIds: Set<Long>,
        limit: Int = 25
    ): CuratedMix {
        val (title, subtitle, targetEnergy, targetRms, keywords) = when (season) {
            ActiveSeason.WINTER -> WeatherTarget(
                "Winter Warmth",
                "Cozy acoustic & mellow picks for cold days",
                0.35f,
                -15.5f,
                listOf("winter", "snow", "cold", "warm", "acoustic", "fire", "chill", "soft")
            )
            ActiveSeason.CHRISTMAS -> WeatherTarget(
                "Holiday Glow",
                "Festive & warm tracks for the season",
                0.48f,
                -13f,
                listOf("christmas", "xmas", "holiday", "snow", "winter", "bell", "joy", "star")
            )
            ActiveSeason.MONSOON -> WeatherTarget(
                "Monsoon Rain Vibes",
                "Atmospheric & soothing tracks for rainy skies",
                0.32f,
                -16f,
                listOf("rain", "monsoon", "mazha", "cloud", "storm", "lofi", "ambient", "slow")
            )
            ActiveSeason.SUMMER -> WeatherTarget(
                "Summer Sunburst",
                "Upbeat, bright tracks for sunny hours",
                0.74f,
                -10f,
                listOf("summer", "sun", "beach", "heat", "party", "dance", "bright", "drive")
            )
            ActiveSeason.SPRING -> WeatherTarget(
                "Spring Bloom",
                "Fresh, uplifting melodies",
                0.60f,
                -12f,
                listOf("spring", "bloom", "fresh", "morning", "sky", "happy", "light")
            )
            ActiveSeason.AUTUMN -> WeatherTarget(
                "Autumn Nostalgia",
                "Golden-hour & reflective favorites",
                0.42f,
                -14.5f,
                listOf("autumn", "fall", "gold", "fade", "memory", "acoustic", "folk")
            )
            ActiveSeason.ONAM, ActiveSeason.VISHU, ActiveSeason.FESTIVE -> WeatherTarget(
                "Festival Energy",
                "Celebratory, high-spirit picks",
                0.78f,
                -9.5f,
                listOf("onam", "vishu", "fest", "celebrat", "dance", "beat", "happy")
            )
            ActiveSeason.NONE -> WeatherTarget(
                "Daily Weather Mix",
                "Balanced soundtrack for right now",
                0.52f,
                -12.5f,
                emptyList()
            )
        }

        if (tracks.isEmpty()) return CuratedMix(title, subtitle, emptyList())

        val scored = tracks.map { track ->
            val indexed = indexedByMediaId[track.id]
            val energy = indexed?.energyProxy ?: 0.5f
            val rms = indexed?.rmsDb ?: -13f
            var score = 0.55f * (1f - abs(targetEnergy - energy).coerceIn(0f, 1f)) +
                0.25f * (1f - (abs(targetRms - rms) / 24f).coerceIn(0f, 1f))
            val haystack = "${track.title} ${track.album} ${track.artist}".lowercase()
            if (keywords.any { haystack.contains(it) }) score += 0.30f
            if (track.id in favoriteIds) score += 0.08f
            track to score
        }.sortedByDescending { it.second }

        return CuratedMix(title, subtitle, enforceArtistDiversity(scored.map { it.first }, limit))
    }

    fun buildTimeOfDayHabitMix(
        currentHour24: Int,
        tracks: List<Track>,
        playEvents: List<MusicGalleryDatabase.PlayEventRow>,
        indexedByMediaId: Map<Long, IndexedTrack>,
        limit: Int = 25
    ): CuratedMix {
        val (title, subtitle) = when (currentHour24) {
            in 5..11 -> "Morning Momentum" to "What you play to start the day"
            in 12..16 -> "Afternoon Flow" to "Your midday listening habit"
            in 17..21 -> "Evening Wind-Down" to "Your go-to evening soundtrack"
            else -> "Late-Night Session" to "Tracks you reach for after dark"
        }
        if (tracks.isEmpty()) return CuratedMix(title, subtitle, emptyList())

        val cal = Calendar.getInstance()
        val hourMatchCounts = mutableMapOf<Long, Int>()
        for (e in playEvents) {
            cal.timeInMillis = e.playedAt
            val h = cal.get(Calendar.HOUR_OF_DAY)
            val diff = minOf(abs(h - currentHour24), 24 - abs(h - currentHour24))
            if (diff <= 2) {
                hourMatchCounts[e.trackId] = (hourMatchCounts[e.trackId] ?: 0) + 1
            }
        }
        if (hourMatchCounts.isEmpty()) return CuratedMix(title, subtitle, emptyList())

        val targetEnergy = when (currentHour24) {
            in 5..11 -> 0.62f
            in 12..16 -> 0.54f
            in 17..21 -> 0.48f
            else -> 0.32f
        }

        val scored = tracks.mapNotNull { track ->
            val hits = hourMatchCounts[track.id] ?: 0
            if (hits == 0) return@mapNotNull null
            val energy = indexedByMediaId[track.id]?.energyProxy ?: targetEnergy
            val acousticFit = 1f - abs(targetEnergy - energy).coerceIn(0f, 1f)
            track to (hits.toFloat() + acousticFit * 0.5f)
        }.sortedByDescending { it.second }

        return CuratedMix(title, subtitle, enforceArtistDiversity(scored.map { it.first }, limit))
    }

    fun buildRediscoverMix(
        tracks: List<Track>,
        playEvents: List<MusicGalleryDatabase.PlayEventRow>,
        favoriteIds: Set<Long>,
        nowMs: Long,
        limit: Int = 25
    ): CuratedMix {
        val title = "Rediscover Gems"
        val subtitle = "Favorites & past repeats you haven't played lately"
        if (tracks.isEmpty()) return CuratedMix(title, subtitle, emptyList())

        val sevenDaysAgo = nowMs - 7L * 86_400_000L
        val lastPlayed = mutableMapOf<Long, Long>()
        val historicalCount = mutableMapOf<Long, Int>()

        for (e in playEvents) {
            historicalCount[e.trackId] = (historicalCount[e.trackId] ?: 0) + 1
            val prev = lastPlayed[e.trackId] ?: 0L
            if (e.playedAt > prev) lastPlayed[e.trackId] = e.playedAt
        }

        val scored = tracks.mapNotNull { track ->
            val last = lastPlayed[track.id] ?: 0L
            if (last >= sevenDaysAgo) return@mapNotNull null
            val count = historicalCount[track.id] ?: 0
            val isFav = track.id in favoriteIds
            if (count < 2 && !isFav) return@mapNotNull null
            val score = count.toFloat() + if (isFav) 2.5f else 0f
            track to score
        }.sortedByDescending { it.second }

        return CuratedMix(title, subtitle, enforceArtistDiversity(scored.map { it.first }, limit))
    }

    private fun computeRadioEngagement(events: List<PlaybackEventRecord>, nowMs: Long): Map<Long, Float> {
        val map = mutableMapOf<Long, Float>()
        for (e in events) {
            val ageDays = ((nowMs - e.ts).coerceAtLeast(0L) / MS_PER_DAY)
            val decay = exp(-ageDays / 14.0).toFloat()
            val w = when (e.eventType) {
                RadioEventType.COMPLETE -> 0.12f
                RadioEventType.REPEAT -> 0.18f
                RadioEventType.QUEUE_ADD -> 0.10f
                RadioEventType.EARLY_SKIP -> -0.25f
            }
            map[e.trackId] = (map[e.trackId] ?: 0f) + w * decay
        }
        return map
    }

    private fun enforceArtistDiversity(ordered: List<Track>, limit: Int): List<Track> {
        val remaining = ordered.toMutableList()
        val result = mutableListOf<Track>()
        val window = ArrayDeque<String>()

        while (result.size < limit && remaining.isNotEmpty()) {
            val idx = remaining.indexOfFirst { t ->
                val norm = t.artist.trim().lowercase()
                norm.isBlank() || norm !in window
            }
            val chosen = if (idx >= 0) remaining.removeAt(idx) else remaining.removeAt(0)
            result += chosen
            val norm = chosen.artist.trim().lowercase()
            if (norm.isNotBlank()) {
                window.addLast(norm)
                while (window.size >= ARTIST_WINDOW_SIZE) {
                    window.removeFirst()
                }
            }
        }
        return result
    }

    private data class WeatherTarget(
        val title: String,
        val subtitle: String,
        val targetEnergy: Float,
        val targetRmsDb: Float,
        val keywords: List<String>
    )
}
