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

data class DaylistMix(
    val title: String,
    val subtitle: String,
    val refreshCountdown: String,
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
        limit: Int = 25,
        diversityWindow: Int = ARTIST_WINDOW_SIZE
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
            tracks = enforceArtistDiversity(scored.map { it.first }, limit, diversityWindow)
        )
    }

    fun buildWeatherMix(
        season: ActiveSeason,
        tracks: List<Track>,
        indexedByMediaId: Map<Long, IndexedTrack>,
        favoriteIds: Set<Long>,
        limit: Int = 25,
        diversityWindow: Int = ARTIST_WINDOW_SIZE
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

        return CuratedMix(title, subtitle, enforceArtistDiversity(scored.map { it.first }, limit, diversityWindow))
    }

    fun buildTimeOfDayHabitMix(
        currentHour24: Int,
        tracks: List<Track>,
        playEvents: List<MusicGalleryDatabase.PlayEventRow>,
        indexedByMediaId: Map<Long, IndexedTrack>,
        limit: Int = 25,
        diversityWindow: Int = ARTIST_WINDOW_SIZE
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

        return CuratedMix(title, subtitle, enforceArtistDiversity(scored.map { it.first }, limit, diversityWindow))
    }

    fun buildRediscoverMix(
        tracks: List<Track>,
        playEvents: List<MusicGalleryDatabase.PlayEventRow>,
        favoriteIds: Set<Long>,
        nowMs: Long,
        limit: Int = 25,
        diversityWindow: Int = ARTIST_WINDOW_SIZE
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

        return CuratedMix(title, subtitle, enforceArtistDiversity(scored.map { it.first }, limit, diversityWindow))
    }


    fun buildDeepCutsMix(
        tracks: List<Track>,
        playEvents: List<MusicGalleryDatabase.PlayEventRow>,
        favoriteIds: Set<Long>,
        indexedByMediaId: Map<Long, IndexedTrack>,
        diversityWindow: Int = ARTIST_WINDOW_SIZE,
        limit: Int = 25
    ): CuratedMix {
        val title = "Deep Cuts & Unheard"
        val subtitle = "Unplayed & rare album tracks from artists you love"
        if (tracks.isEmpty()) return CuratedMix(title, subtitle, emptyList())

        val playCounts = mutableMapOf<Long, Int>()
        val artistAffinity = mutableMapOf<String, Float>()
        for (e in playEvents) {
            playCounts[e.trackId] = (playCounts[e.trackId] ?: 0) + 1
            val norm = e.artist.trim().lowercase()
            if (norm.isNotBlank() && norm != "unknown artist") {
                artistAffinity[norm] = (artistAffinity[norm] ?: 0f) + 1f
            }
        }
        val tracksById = tracks.associateBy { it.id }
        for (favId in favoriteIds) {
            val norm = tracksById[favId]?.artist?.trim()?.lowercase().orEmpty()
            if (norm.isNotBlank() && norm != "unknown artist") {
                artistAffinity[norm] = (artistAffinity[norm] ?: 0f) + 3f
            }
        }
        if (artistAffinity.isEmpty()) return CuratedMix(title, subtitle, emptyList())

        val scored = tracks.mapNotNull { track ->
            val plays = playCounts[track.id] ?: 0
            if (plays > 1) return@mapNotNull null
            val artistScore = artistAffinity[track.artist.trim().lowercase()] ?: 0f
            if (artistScore <= 0f) return@mapNotNull null
            val unplayedBonus = if (plays == 0) 2.5f else 0.8f
            val acousticBonus = if (indexedByMediaId[track.id]?.energyProxy != null) 0.4f else 0f
            track to (artistScore + unplayedBonus + acousticBonus)
        }.sortedByDescending { it.second }

        return CuratedMix(
            title = title,
            subtitle = subtitle,
            tracks = enforceArtistDiversity(scored.map { it.first }, limit, diversityWindow)
        )
    }

    fun buildArtistConstellationMix(
        tracks: List<Track>,
        playEvents: List<MusicGalleryDatabase.PlayEventRow>,
        indexedByMediaId: Map<Long, IndexedTrack>,
        embeddings: Map<Long, FloatArray>,
        diversityWindow: Int = ARTIST_WINDOW_SIZE,
        limit: Int = 25
    ): CuratedMix {
        val title = "Soundalike Constellation"
        val subtitle = "Cross-artist tracks matching your signature sound"
        if (tracks.isEmpty() || playEvents.isEmpty()) return CuratedMix(title, subtitle, emptyList())

        val artistCounts = mutableMapOf<String, Int>()
        for (e in playEvents) {
            val norm = e.artist.trim().lowercase()
            if (norm.isNotBlank() && norm != "unknown artist") {
                artistCounts[norm] = (artistCounts[norm] ?: 0) + 1
            }
        }
        val topArtists = artistCounts.entries.sortedByDescending { it.value }.take(4).map { it.key }.toSet()
        if (topArtists.isEmpty()) return CuratedMix(title, subtitle, emptyList())

        val anchorTracks = tracks.filter { it.artist.trim().lowercase() in topArtists }
        val anchorVectors = anchorTracks.mapNotNull { t ->
            indexedByMediaId[t.id]?.let { idx -> embeddings[idx.id] }
        }
        val avgEnergy = anchorTracks.mapNotNull { indexedByMediaId[it.id]?.energyProxy }.average()
            .takeIf { !it.isNaN() }?.toFloat() ?: 0.5f
        val avgRms = anchorTracks.mapNotNull { indexedByMediaId[it.id]?.rmsDb }.average()
            .takeIf { !it.isNaN() }?.toFloat() ?: -13f

        val centroid: FloatArray? = if (anchorVectors.isNotEmpty()) {
            val dim = anchorVectors.first().size
            FloatArray(dim) { d -> anchorVectors.sumOf { it[d].toDouble() }.toFloat() / anchorVectors.size }
        } else null

        // Score tracks from OTHER artists that match the acoustic centroid & energy signature
        val scored = tracks.mapNotNull { track ->
            val norm = track.artist.trim().lowercase()
            if (norm in topArtists) return@mapNotNull null
            val idx = indexedByMediaId[track.id]
            val energyFit = 1f - abs((idx?.energyProxy ?: 0.5f) - avgEnergy).coerceIn(0f, 1f)
            val rmsFit = 1f - (abs((idx?.rmsDb ?: -13f) - avgRms) / 24f).coerceIn(0f, 1f)
            val vec = idx?.let { embeddings[it.id] }
            val score = if (centroid != null && vec != null && vec.size == centroid.size) {
                val cos = (RadioQueueRanker.cosineSimilarity(centroid, vec).coerceIn(-1f, 1f) + 1f) / 2f
                0.65f * cos + 0.25f * energyFit + 0.10f * rmsFit
            } else {
                0.70f * energyFit + 0.30f * rmsFit
            }
            track to score
        }.sortedByDescending { it.second }

        return CuratedMix(
            title = title,
            subtitle = subtitle,
            tracks = enforceArtistDiversity(scored.map { it.first }, limit, diversityWindow)
        )
    }

    fun buildEnergyArcFlow(
        tracks: List<Track>,
        indexedByMediaId: Map<Long, IndexedTrack>,
        diversityWindow: Int = ARTIST_WINDOW_SIZE,
        limit: Int = 25
    ): CuratedMix {
        val title = "Smooth Energy Flow"
        val subtitle = "DJ-ordered energy arc from warm-up to peak & cool-down"
        if (tracks.isEmpty()) return CuratedMix(title, subtitle, emptyList())

        val pool = tracks.filter { indexedByMediaId[it.id]?.energyProxy != null }
            .ifEmpty { tracks }
            .toMutableList()
        if (pool.isEmpty()) return CuratedMix(title, subtitle, emptyList())

        val count = minOf(limit, pool.size)
        val result = mutableListOf<Track>()
        val recentArtists = ArrayDeque<String>()

        for (step in 0 until count) {
            val t = if (count <= 1) 0.5f else step.toFloat() / (count - 1).toFloat()
            // Smooth bell-shaped energy curve: 0.32 -> 0.84 -> 0.42
            val targetEnergy = if (t <= 0.65f) {
                0.32f + (t / 0.65f) * 0.52f
            } else {
                0.84f - ((t - 0.65f) / 0.35f) * 0.42f
            }

            val best = pool.minByOrNull { cand ->
                val e = indexedByMediaId[cand.id]?.energyProxy ?: 0.5f
                val artistNorm = cand.artist.trim().lowercase()
                val repeatPenalty = if (artistNorm.isNotBlank() && artistNorm in recentArtists) 0.45f else 0f
                abs(e - targetEnergy) + repeatPenalty
            } ?: break

            pool.remove(best)
            result += best
            val artistNorm = best.artist.trim().lowercase()
            if (artistNorm.isNotBlank()) {
                recentArtists.addLast(artistNorm)
                while (recentArtists.size >= diversityWindow.coerceIn(1, 10)) {
                    recentArtists.removeFirst()
                }
            }
        }
        return CuratedMix(title, subtitle, result)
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
                RadioEventType.PARTIAL -> 0.05f
                RadioEventType.EARLY_SKIP -> -0.25f
            }
            map[e.trackId] = (map[e.trackId] ?: 0f) + w * decay
        }
        return map
    }

    private fun enforceArtistDiversity(ordered: List<Track>, limit: Int, windowSize: Int = ARTIST_WINDOW_SIZE): List<Track> {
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
                while (window.size >= windowSize.coerceIn(1, 10)) {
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

    fun buildDaylistMix(
        tracks: List<Track>,
        playEvents: List<MusicGalleryDatabase.PlayEventRow>,
        indexedByMediaId: Map<Long, IndexedTrack>,
        nowMs: Long = System.currentTimeMillis(),
        limit: Int = 20,
        diversityWindow: Int = ARTIST_WINDOW_SIZE
    ): DaylistMix {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val dayName = when (cal.get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> "Monday"
            Calendar.TUESDAY -> "Tuesday"
            Calendar.WEDNESDAY -> "Wednesday"
            Calendar.THURSDAY -> "Thursday"
            Calendar.FRIDAY -> "Friday"
            Calendar.SATURDAY -> "Saturday"
            else -> "Sunday"
        }
        val (slotName, vibeAdj, targetEnergy, nextBoundaryHour) = when (hour) {
            in 5..10 -> Quad("Morning", "Golden", 0.56f, 11)
            in 11..15 -> Quad("Afternoon", "Breezy", 0.64f, 16)
            in 16..20 -> Quad("Evening", "Velvet", 0.52f, 21)
            else -> Quad("Late Night", "Midnight", 0.34f, if (hour < 5) 5 else 29)
        }
        val hoursLeft = (nextBoundaryHour - hour).coerceAtLeast(1)
        val countdown = "Refreshes in ${hoursLeft}h"
        val title = "$vibeAdj $dayName $slotName"
        val subtitle = "Daylist · Adapts to your $dayName ${slotName.lowercase()} rhythm"

        if (tracks.isEmpty()) {
            return DaylistMix(title, subtitle, countdown, emptyList())
        }

        val slotAffinity = mutableMapOf<Long, Int>()
        val eventCal = Calendar.getInstance()
        for (ev in playEvents) {
            eventCal.timeInMillis = ev.playedAt
            val eh = eventCal.get(Calendar.HOUR_OF_DAY)
            val sameSlot = when (hour) {
                in 5..10 -> eh in 5..10
                in 11..15 -> eh in 11..15
                in 16..20 -> eh in 16..20
                else -> eh >= 21 || eh < 5
            }
            if (sameSlot) {
                slotAffinity[ev.trackId] = (slotAffinity[ev.trackId] ?: 0) + 1
            }
        }

        val scored = tracks.map { track ->
            val idx = indexedByMediaId[track.id]
            val energy = idx?.energyProxy ?: 0.5f
            val energyFit = 1f - abs(energy - targetEnergy).coerceIn(0f, 1f)
            val habitBoost = ((slotAffinity[track.id] ?: 0).coerceAtMost(5)) * 0.14f
            track to (energyFit * 0.72f + habitBoost)
        }.sortedByDescending { it.second }

        return DaylistMix(
            title = title,
            subtitle = subtitle,
            refreshCountdown = countdown,
            tracks = enforceArtistDiversity(scored.map { it.first }, limit, ARTIST_WINDOW_SIZE)
        )
    }

    private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
}
