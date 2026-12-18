package com.prathyushin.musicgallery.data

import com.prathyushin.musicgallery.model.Track
import java.util.Calendar

/**
 * Deterministic Monday-refreshing Weekly Discovery collection (Spotify Discover Weekly cadence).
 *
 * Surfaces underplayed and unplayed tracks aligned with the listener's artist affinity
 * and favorite signals, capped at 2 tracks per artist for genuine variety, with a clear
 * countdown signaling when the next weekly drop arrives.
 */
data class WeeklyDiscoveryDrop(
    val title: String,
    val subtitle: String,
    val refreshCountdown: String,
    val weekKey: String,
    val tracks: List<Track>
)

object WeeklyDiscoveryEngine {

    fun buildWeeklyDiscoveryDrop(
        tracks: List<Track>,
        events: List<MusicGalleryDatabase.PlayEventRow>,
        favoriteIds: Set<Long>,
        nowMs: Long = System.currentTimeMillis(),
        maxTracks: Int = 18
    ): WeeklyDiscoveryDrop? {
        if (tracks.isEmpty()) return null

        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMs
            firstDayOfWeek = Calendar.MONDAY
            minimalDaysInFirstWeek = 4
        }
        val weekYear = cal.get(Calendar.YEAR)
        val weekOfYear = cal.get(Calendar.WEEK_OF_YEAR)
        val weekKey = "$weekYear-W$weekOfYear"
        val dayOfWeek = cal.get(Calendar.DAY_OF_WEEK)
        val daysUntilMonday = when (dayOfWeek) {
            Calendar.MONDAY -> 7
            Calendar.TUESDAY -> 6
            Calendar.WEDNESDAY -> 5
            Calendar.THURSDAY -> 4
            Calendar.FRIDAY -> 3
            Calendar.SATURDAY -> 2
            Calendar.SUNDAY -> 1
            else -> 7
        }
        val countdown = when {
            dayOfWeek == Calendar.MONDAY -> "Fresh today"
            daysUntilMonday == 1 -> "Refreshes tomorrow"
            else -> "Refreshes in ${daysUntilMonday}d"
        }

        val playCountById = HashMap<Long, Int>()
        val artistAffinity = HashMap<String, Int>()
        for (e in events) {
            playCountById[e.trackId] = (playCountById[e.trackId] ?: 0) + 1
            val artistKey = e.artist.trim().lowercase()
            if (artistKey.isNotBlank() && artistKey != "unknown artist") {
                artistAffinity[artistKey] = (artistAffinity[artistKey] ?: 0) + 1
            }
        }

        val seed = (weekYear * 100 + weekOfYear).toLong()
        val scored = tracks.map { track ->
            val plays = playCountById[track.id] ?: 0
            val artistKey = track.artist.trim().lowercase()
            val affinity = artistAffinity[artistKey] ?: 0
            val noveltyScore = when (plays) {
                0 -> 40.0
                1 -> 28.0
                2 -> 16.0
                else -> (6.0 - plays.coerceAtMost(6)).coerceAtLeast(0.0)
            }
            val affinityScore = (affinity.coerceAtMost(12) * 2.5) +
                if (track.id in favoriteIds && plays <= 2) 10.0 else 0.0
            val deterministicJitter =
                (((track.id * 2654435761L) xor (seed * 40503L)) and 0xFFFFL) / 65535.0 * 14.0
            track to (noveltyScore + affinityScore + deterministicJitter)
        }.sortedByDescending { it.second }

        val picked = ArrayList<Track>(maxTracks)
        val perArtist = HashMap<String, Int>()
        for ((track, _) in scored) {
            if (picked.size >= maxTracks) break
            val key = track.artist.trim().lowercase().ifBlank { "unknown" }
            val count = perArtist[key] ?: 0
            if (count < 2) {
                picked.add(track)
                perArtist[key] = count + 1
            }
        }
        if (picked.isEmpty()) return null

        val unplayedCount = picked.count { (playCountById[it.id] ?: 0) == 0 }
        val subtitle = if (unplayedCount >= picked.size / 2) {
            "Unplayed cuts & hidden gems picked for this week"
        } else {
            "Fresh rotation matched to your listening taste"
        }

        return WeeklyDiscoveryDrop(
            title = "Weekly Discovery",
            subtitle = subtitle,
            refreshCountdown = countdown,
            weekKey = weekKey,
            tracks = picked
        )
    }
}
