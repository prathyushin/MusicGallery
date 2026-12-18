package com.prathyushin.musicgallery.data

import com.prathyushin.musicgallery.model.RepeatTrackStat
import com.prathyushin.musicgallery.model.TopArtistStat
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.radio.IndexedTrack
import java.text.DateFormatSymbols
import java.util.Calendar
import java.util.Locale

data class AlbumStat(
    val album: String,
    val artist: String,
    val playCount: Int,
    val sampleTrack: Track
)

data class MonthlyRecap(
    val year: Int = 2026,
    val month: Int = 12,
    val monthLabel: String = "",
    val minutesPlayed: Long = 0L,
    val tracksPlayed: Int = 0,
    val uniqueArtists: Int = 0,
    val activeDays: Int = 0,
    val topTracks: List<RepeatTrackStat> = emptyList(),
    val topArtists: List<TopArtistStat> = emptyList(),
    val topAlbums: List<AlbumStat> = emptyList()
)

data class YearlyWrapData(
    val year: Int = 2026,
    val userName: String = "",
    val minutesPlayed: Long = 0L,
    val hoursPlayed: Int = 0,
    val tracksPlayed: Int = 0,
    val uniqueTracks: Int = 0,
    val uniqueArtists: Int = 0,
    val uniqueAlbums: Int = 0,
    val activeDays: Int = 0,
    val longestStreakDays: Int = 0,
    val peakMonthLabel: String = "—",
    val peakMonthMinutes: Long = 0L,
    val peakHourLabel: String = "—",
    val listenerRhythmLabel: String = "Offline Explorer",
    val avgEnergyProxy: Float? = null,
    val avgRmsDb: Float? = null,
    val topTracks: List<RepeatTrackStat> = emptyList(),
    val topArtists: List<TopArtistStat> = emptyList(),
    val topAlbums: List<AlbumStat> = emptyList(),
    val monthlyMinutes: List<Pair<String, Long>> = emptyList()
)


data class ListeningBadge(
    val id: String,
    val title: String,
    val subtitle: String,
    val unlocked: Boolean
)

data class StreaksAndBadges(
    val currentStreakDays: Int = 0,
    val longestStreakDays: Int = 0,
    val graceDaysUsed: Int = 0,
    val graceDaysRemaining: Int = ListeningSessionEngine.MAX_STREAK_GRACE_DAYS,
    val totalPlays: Int = 0,
    val uniqueTracksPlayed: Int = 0,
    val totalMinutes: Long = 0L,
    val badges: List<ListeningBadge> = emptyList()
)

object RecapEngine {

    fun monthRangeMs(year: Int, month: Int): Pair<Long, Long> {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val start = cal.timeInMillis
        cal.add(Calendar.MONTH, 1)
        val end = cal.timeInMillis
        return start to end
    }

    fun yearRangeMs(year: Int): Pair<Long, Long> {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, Calendar.JANUARY)
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val start = cal.timeInMillis
        cal.add(Calendar.YEAR, 1)
        val end = cal.timeInMillis
        return start to end
    }

    fun availableMonths(
        events: List<MusicGalleryDatabase.PlayEventRow>,
        currentYear: Int,
        currentMonth: Int
    ): List<Pair<Int, Int>> {
        val cal = Calendar.getInstance()
        val set = linkedSetOf<Pair<Int, Int>>()
        set += currentYear to currentMonth
        for (e in events) {
            cal.timeInMillis = e.playedAt
            set += cal.get(Calendar.YEAR) to (cal.get(Calendar.MONTH) + 1)
        }
        return set.sortedWith(compareByDescending<Pair<Int, Int>> { it.first }.thenByDescending { it.second })
    }

    fun buildMonthlyRecap(
        year: Int,
        month: Int,
        events: List<MusicGalleryDatabase.PlayEventRow>,
        tracksById: Map<Long, Track>
    ): MonthlyRecap {
        val (startMs, endMs) = monthRangeMs(year, month)
        val monthEvents = events.filter { it.playedAt in startMs until endMs }
        val monthNames = DateFormatSymbols(Locale.getDefault()).months
        val monthName = monthNames.getOrNull(month - 1).orEmpty().ifBlank { "Month $month" }
        val label = "$monthName $year"

        if (monthEvents.isEmpty()) {
            return MonthlyRecap(year = year, month = month, monthLabel = label)
        }

        val cal = Calendar.getInstance()
        val activeDayKeys = mutableSetOf<Int>()
        var totalDurationMs = 0L
        val artistCounts = linkedMapOf<String, Int>()
        val trackCounts = linkedMapOf<Long, Int>()
        val albumCounts = linkedMapOf<String, MutableList<Track>>()

        for (e in monthEvents) {
            totalDurationMs += e.durationMs.coerceAtLeast(0L)
            cal.timeInMillis = e.playedAt
            activeDayKeys += cal.get(Calendar.DAY_OF_YEAR)
            if (e.artist.isNotBlank()) {
                artistCounts[e.artist] = (artistCounts[e.artist] ?: 0) + 1
            }
            trackCounts[e.trackId] = (trackCounts[e.trackId] ?: 0) + 1
            tracksById[e.trackId]?.let { t ->
                if (t.album.isNotBlank()) {
                    albumCounts.getOrPut("${t.album}||${t.artist}") { mutableListOf() }.add(t)
                }
            }
        }

        val topArtists = artistCounts.entries
            .sortedByDescending { it.value }
            .take(5)
            .map { (artist, count) ->
                val artwork = tracksById.values.firstOrNull { it.artist.equals(artist, ignoreCase = true) }?.artworkUri
                TopArtistStat(artist = artist, playCount = count, artworkUri = artwork)
            }

        val topTracks = trackCounts.entries
            .sortedByDescending { it.value }
            .mapNotNull { (trackId, count) ->
                tracksById[trackId]?.let { RepeatTrackStat(track = it, playCount = count) }
            }
            .take(5)

        val topAlbums = albumCounts.entries
            .sortedByDescending { it.value.size }
            .take(5)
            .map { (_, list) ->
                val first = list.first()
                AlbumStat(album = first.album, artist = first.artist, playCount = list.size, sampleTrack = first)
            }

        return MonthlyRecap(
            year = year,
            month = month,
            monthLabel = label,
            minutesPlayed = totalDurationMs / 60_000L,
            tracksPlayed = monthEvents.size,
            uniqueArtists = artistCounts.size,
            activeDays = activeDayKeys.size,
            topTracks = topTracks,
            topArtists = topArtists,
            topAlbums = topAlbums
        )
    }

    fun buildYearlyWrap(
        year: Int,
        userName: String,
        events: List<MusicGalleryDatabase.PlayEventRow>,
        tracksById: Map<Long, Track>,
        indexedTracks: List<IndexedTrack>
    ): YearlyWrapData {
        val (startMs, endMs) = yearRangeMs(year)
        val yearEvents = events.filter { it.playedAt in startMs until endMs }
        val shortMonths = DateFormatSymbols(Locale.getDefault()).shortMonths
        val fullMonths = DateFormatSymbols(Locale.getDefault()).months

        if (yearEvents.isEmpty()) {
            return YearlyWrapData(
                year = year,
                userName = userName,
                monthlyMinutes = (0..11).map { idx ->
                    (shortMonths.getOrNull(idx).orEmpty().take(3)) to 0L
                }
            )
        }

        val cal = Calendar.getInstance()
        var totalDurationMs = 0L
        val activeDayNumbers = mutableSetOf<Int>()
        val monthDurations = LongArray(12)
        val hourCounts = IntArray(24)
        val artistCounts = linkedMapOf<String, Int>()
        val trackCounts = linkedMapOf<Long, Int>()
        val albumCounts = linkedMapOf<String, MutableList<Track>>()

        for (e in yearEvents) {
            val dur = e.durationMs.coerceAtLeast(0L)
            totalDurationMs += dur
            cal.timeInMillis = e.playedAt
            val dayOfYear = cal.get(Calendar.DAY_OF_YEAR)
            val monthIdx = cal.get(Calendar.MONTH).coerceIn(0, 11)
            val hour = cal.get(Calendar.HOUR_OF_DAY).coerceIn(0, 23)
            activeDayNumbers += dayOfYear
            monthDurations[monthIdx] += dur
            hourCounts[hour]++

            if (e.artist.isNotBlank()) {
                artistCounts[e.artist] = (artistCounts[e.artist] ?: 0) + 1
            }
            trackCounts[e.trackId] = (trackCounts[e.trackId] ?: 0) + 1
            tracksById[e.trackId]?.let { t ->
                if (t.album.isNotBlank()) {
                    albumCounts.getOrPut("${t.album}||${t.artist}") { mutableListOf() }.add(t)
                }
            }
        }

        val longestStreak = computeLongestStreak(activeDayNumbers)

        var peakMonthIdx = 0
        for (i in 1..11) {
            if (monthDurations[i] > monthDurations[peakMonthIdx]) peakMonthIdx = i
        }
        val peakMonthLabel = fullMonths.getOrNull(peakMonthIdx).orEmpty().ifBlank { "—" }
        val peakMonthMinutes = monthDurations[peakMonthIdx] / 60_000L

        var peakHour = 0
        for (h in 1..23) {
            if (hourCounts[h] > hourCounts[peakHour]) peakHour = h
        }
        val peakHourLabel = formatHourWindow(peakHour)

        val indexedByMediaId = indexedTracks.associateBy { it.mediaStoreId }
        var energySum = 0.0
        var energyCount = 0
        var rmsSum = 0.0
        var rmsCount = 0
        for (e in yearEvents) {
            val idx = indexedByMediaId[e.trackId] ?: continue
            idx.energyProxy?.let {
                energySum += it
                energyCount++
            }
            idx.rmsDb?.let {
                rmsSum += it
                rmsCount++
            }
        }
        val avgEnergy = if (energyCount > 0) (energySum / energyCount).toFloat() else null
        val avgRms = if (rmsCount > 0) (rmsSum / rmsCount).toFloat() else null

        val rhythmLabel = resolveListenerRhythm(peakHour, avgEnergy, artistCounts.size, yearEvents.size)

        val topArtists = artistCounts.entries
            .sortedByDescending { it.value }
            .take(5)
            .map { (artist, count) ->
                val artwork = tracksById.values.firstOrNull { it.artist.equals(artist, ignoreCase = true) }?.artworkUri
                TopArtistStat(artist = artist, playCount = count, artworkUri = artwork)
            }

        val topTracks = trackCounts.entries
            .sortedByDescending { it.value }
            .mapNotNull { (trackId, count) ->
                tracksById[trackId]?.let { RepeatTrackStat(track = it, playCount = count) }
            }
            .take(5)

        val topAlbums = albumCounts.entries
            .sortedByDescending { it.value.size }
            .take(5)
            .map { (_, list) ->
                val first = list.first()
                AlbumStat(album = first.album, artist = first.artist, playCount = list.size, sampleTrack = first)
            }

        val monthlyMinutes = (0..11).map { idx ->
            (shortMonths.getOrNull(idx).orEmpty().take(3)) to (monthDurations[idx] / 60_000L)
        }

        val totalMinutes = totalDurationMs / 60_000L
        return YearlyWrapData(
            year = year,
            userName = userName,
            minutesPlayed = totalMinutes,
            hoursPlayed = (totalMinutes / 60L).toInt(),
            tracksPlayed = yearEvents.size,
            uniqueTracks = trackCounts.size,
            uniqueArtists = artistCounts.size,
            uniqueAlbums = albumCounts.size,
            activeDays = activeDayNumbers.size,
            longestStreakDays = longestStreak,
            peakMonthLabel = peakMonthLabel,
            peakMonthMinutes = peakMonthMinutes,
            peakHourLabel = peakHourLabel,
            listenerRhythmLabel = rhythmLabel,
            avgEnergyProxy = avgEnergy,
            avgRmsDb = avgRms,
            topTracks = topTracks,
            topArtists = topArtists,
            topAlbums = topAlbums,
            monthlyMinutes = monthlyMinutes
        )
    }

    private fun computeLongestStreak(days: Set<Int>): Int {
        if (days.isEmpty()) return 0
        val sorted = days.sorted()
        var best = 1
        var current = 1
        for (i in 1 until sorted.size) {
            if (sorted[i] == sorted[i - 1] + 1) {
                current++
                if (current > best) best = current
            } else {
                current = 1
            }
        }
        return best
    }

    private fun formatHourWindow(hour24: Int): String {
        val next = (hour24 + 1) % 24
        return "${formatHour(hour24)} – ${formatHour(next)}"
    }


    fun computeStreaksAndBadges(
        events: List<MusicGalleryDatabase.PlayEventRow>,
        nowMs: Long = System.currentTimeMillis()
    ): StreaksAndBadges {
        if (events.isEmpty()) {
            return StreaksAndBadges(
                badges = listOf(
                    ListeningBadge("first_play", "First Spin", "Play your first track", false),
                    ListeningBadge("streak_3", "3-Day Rhythm", "Listen 3 days in a row", false),
                    ListeningBadge("century", "100 Plays Club", "Reach 100 total plays", false),
                    ListeningBadge("night_owl", "Night Owl", "Play 10+ tracks after 10 PM", false),
                    ListeningBadge("explorer", "Sound Explorer", "Listen to 15+ unique artists", false),
                    ListeningBadge("thousand_min", "1,000 Min Club", "Log 1,000 minutes of music", false)
                )
            )
        }

        val cal = Calendar.getInstance()
        val activeDays = sortedSetOf<Long>()
        var nightPlays = 0
        val artists = HashSet<String>()
        val uniqueTrackIds = HashSet<Long>()
        var totalMs = 0L

        for (e in events) {
            totalMs += e.durationMs.coerceAtLeast(0L)
            uniqueTrackIds.add(e.trackId)
            if (e.artist.isNotBlank() && !e.artist.equals("Unknown artist", ignoreCase = true)) {
                artists.add(e.artist.trim().lowercase())
            }
            cal.timeInMillis = e.playedAt
            val h = cal.get(Calendar.HOUR_OF_DAY)
            if (h >= 22 || h <= 4) nightPlays++
            cal.set(Calendar.HOUR_OF_DAY, 0)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            activeDays.add(cal.timeInMillis / 86_400_000L)
        }

        val dayList = activeDays.toList()
        var longest = 1
        var run = 1
        for (i in 1 until dayList.size) {
            if (dayList[i] == dayList[i - 1] + 1L) {
                run++
                if (run > longest) longest = run
            } else {
                run = 1
            }
        }

        cal.timeInMillis = nowMs
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        val todayIdx = cal.timeInMillis / 86_400_000L

        // Gentle streak with up to MAX_STREAK_GRACE_DAYS (2) grace/freeze days so a missed day doesn't punish the user
        var currentStreak = 0
        var graceUsed = 0
        val maxGrace = ListeningSessionEngine.MAX_STREAK_GRACE_DAYS
        var checkDay = if (todayIdx in activeDays) todayIdx else todayIdx - 1L
        if (checkDay !in activeDays && (todayIdx - 2L) in activeDays && maxGrace >= 1) {
            graceUsed++
            checkDay = todayIdx - 2L
        }
        while (checkDay in activeDays || (graceUsed < maxGrace && (checkDay - 1L) in activeDays)) {
            if (checkDay in activeDays) {
                currentStreak++
                checkDay--
            } else {
                graceUsed++
                checkDay--
            }
        }
        if (currentStreak > longest) longest = currentStreak

        val totalMinutes = totalMs / 60_000L
        val badges = listOf(
            ListeningBadge("first_play", "First Spin", "Play your first track", events.isNotEmpty()),
            ListeningBadge("streak_3", "3-Day Rhythm", "Listen 3 days in a row", longest >= 3),
            ListeningBadge("fifty_local", "50 Tracks Explored", "Play 50 unique tracks from your library", uniqueTrackIds.size >= 50),
            ListeningBadge("century", "100 Plays Club", "Reach 100 total plays", events.size >= 100),
            ListeningBadge("night_owl", "Night Owl", "Play 10+ tracks after 10 PM", nightPlays >= 10),
            ListeningBadge("explorer", "Sound Explorer", "Listen to 15+ unique artists", artists.size >= 15),
            ListeningBadge("thousand_min", "1,000 Min Club", "Log 1,000 minutes of music", totalMinutes >= 1000L)
        )

        return StreaksAndBadges(
            currentStreakDays = currentStreak,
            longestStreakDays = longest,
            graceDaysUsed = graceUsed,
            graceDaysRemaining = (maxGrace - graceUsed).coerceAtLeast(0),
            totalPlays = events.size,
            uniqueTracksPlayed = uniqueTrackIds.size,
            totalMinutes = totalMinutes,
            badges = badges
        )
    }

    private fun formatHour(hour24: Int): String {
        val amPm = if (hour24 < 12) "AM" else "PM"
        val h12 = when (val mod = hour24 % 12) {
            0 -> 12
            else -> mod
        }
        return "$h12 $amPm"
    }

    private fun resolveListenerRhythm(
        peakHour: Int,
        avgEnergy: Float?,
        uniqueArtists: Int,
        totalPlays: Int
    ): String {
        val timeProfile = when (peakHour) {
            in 22..23, in 0..4 -> "Late-Night Listener"
            in 5..10 -> "Morning Listener"
            in 11..16 -> "Daytime Listener"
            else -> "Evening Listener"
        }
        val energyTag = when {
            avgEnergy != null && avgEnergy >= 0.62f -> "High-Energy"
            avgEnergy != null && avgEnergy <= 0.32f -> "Mellow"
            uniqueArtists >= 12 && totalPlays >= 25 -> "Wide-Range"
            else -> "Focused"
        }
        return "$energyTag $timeProfile"
    }
}
