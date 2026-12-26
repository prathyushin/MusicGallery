package com.prathyushin.musicgallery.data

import com.prathyushin.musicgallery.recommendation.ondevice.Scorer
import com.prathyushin.musicgallery.recommendation.ondevice.TrackSignal
import android.content.Context
import android.provider.MediaStore
import java.util.Calendar
import java.util.TimeZone

/**
 * Minimal local track projection needed for on-device candidate generation without loading bitmaps
 * or touching network APIs.
 */
data class LocalPlayableTrackInfo(
    val trackId: Long,
    val stableKey: String,
    val title: String,
    val artist: String,
    val isPlayableLocally: Boolean
)

/**
 * Pure, local-first P1 candidate generator for Music Gallery's Listening Companion.
 *
 * Generates ONLY the two P1 quiet-launch candidate types:
 * 1. High-confidence **Rediscovery** (reusing existing on-device `Scorer.affinity` + local favorites/play history).
 * 2. Meaningful **Weekly Listening Recap** (Sunday evening, >= 30 min across >= 3 distinct tracks).
 *
 * Returns `null` (`NO_NOTIFICATION`) for cold-start users, tiny libraries, metadata-poor tracks,
 * unplayable/offline-missing tracks, or low-confidence candidates.
 */
object NotificationCandidateGenerator {

    const val MIN_LIBRARY_TRACKS_FOR_REDISCOVERY = 5
    const val MIN_PLAYS_FOR_REDISCOVERY = 3
    const val MIN_SILENCE_DAYS_FOR_REDISCOVERY = 21L
    const val MAX_SILENCE_DAYS_FOR_REDISCOVERY = 365L
    const val MIN_WEEKLY_MINUTES = 30L
    const val MIN_WEEKLY_DISTINCT_TRACKS = 3

    private const val DAY_MS = 24L * 3600L * 1000L

    fun selectBestP1Candidate(
        playableTracks: List<LocalPlayableTrackInfo>,
        favoriteTrackIds: Set<Long>,
        trackSignals: Map<String, TrackSignal>,
        playEvents: List<MusicGalleryDatabase.PlayEventRow>,
        nowMs: Long,
        timeZone: TimeZone = TimeZone.getDefault(),
        prefs: NotificationPreferences = NotificationPreferences(smartSuggestionsEnabled = true),
        fatiguePenalty: Float = 0f
    ): ProactiveNotificationCandidate? {
        val candidates = ArrayList<ProactiveNotificationCandidate>(2)

        if (prefs.listeningInsightsEnabled) {
            buildWeeklyRecapCandidate(
                playEvents = playEvents,
                nowMs = nowMs,
                timeZone = timeZone,
                fatiguePenalty = fatiguePenalty
            )?.let { candidates += it }
        }

        if (prefs.rediscoveryEnabled) {
            buildRediscoveryCandidate(
                playableTracks = playableTracks,
                favoriteTrackIds = favoriteTrackIds,
                trackSignals = trackSignals,
                playEvents = playEvents,
                nowMs = nowMs,
                fatiguePenalty = fatiguePenalty
            )?.let { candidates += it }
        }

        return candidates
            .filter { it.hasPlayableDestination && it.confidenceScore >= NotificationCoordinator.MIN_NOTIFICATION_SCORE }
            .maxByOrNull { it.confidenceScore }
    }

    fun buildWeeklyRecapCandidate(
        playEvents: List<MusicGalleryDatabase.PlayEventRow>,
        nowMs: Long,
        timeZone: TimeZone = TimeZone.getDefault(),
        fatiguePenalty: Float = 0f
    ): ProactiveNotificationCandidate? {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = nowMs }
        val dayOfWeek = cal.get(Calendar.DAY_OF_WEEK)
        val localHour = cal.get(Calendar.HOUR_OF_DAY)
        if (dayOfWeek != Calendar.SUNDAY || localHour !in 17..20) return null

        val weekCutoff = nowMs - (7L * DAY_MS)
        val recentEvents = playEvents.filter { it.playedAt in weekCutoff..nowMs && it.durationMs >= 20_000L }
        val weeklyMinutes = recentEvents.sumOf { it.durationMs.coerceAtLeast(0L) } / 60_000L
        val distinctTracks = recentEvents.map { it.trackId }.distinct().size
        if (weeklyMinutes < MIN_WEEKLY_MINUTES || distinctTracks < MIN_WEEKLY_DISTINCT_TRACKS) {
            return null
        }

        val evidenceConfidence = ((weeklyMinutes.toFloat() / 90f).coerceIn(0.65f, 1f) +
            (distinctTracks.toFloat() / 10f).coerceIn(0.65f, 1f)) / 2f
        val score = computeTransparentScore(
            tasteAffinity = 0.88f,
            usefulNovelty = 0.85f,
            contextFit = 0.90f,
            actionValue = 0.92f,
            timingFit = 0.95f,
            evidenceConfidence = evidenceConfidence,
            fatiguePenalty = fatiguePenalty
        )

        val weekBucket = "${cal.get(Calendar.YEAR)}-W${cal.get(Calendar.WEEK_OF_YEAR)}"
        return ProactiveNotificationCandidate(
            candidateKey = "weekly_recap:$weekBucket",
            category = NotificationCategory.LISTENING_INSIGHTS,
            title = "Your Music Gallery week",
            message = "Your listening recap is ready, with $weeklyMinutes minutes across $distinctTracks tracks.",
            actionLabel = "View recap",
            actionPayload = NotificationActionPayload.OpenWeeklyRecap(weekStartMs = weekCutoff),
            confidenceScore = score,
            scoreBand = scoreBandOf(score),
            hasPlayableDestination = true
        )
    }

    fun buildRediscoveryCandidate(
        playableTracks: List<LocalPlayableTrackInfo>,
        favoriteTrackIds: Set<Long>,
        trackSignals: Map<String, TrackSignal>,
        playEvents: List<MusicGalleryDatabase.PlayEventRow>,
        nowMs: Long,
        fatiguePenalty: Float = 0f
    ): ProactiveNotificationCandidate? {
        val validPlayable = playableTracks.filter { it.isPlayableLocally && isCleanMetadata(it.title) }
        if (validPlayable.size < MIN_LIBRARY_TRACKS_FOR_REDISCOVERY) return null
        if (playEvents.isEmpty() && favoriteTrackIds.isEmpty()) return null

        val lastPlayedFromEvents = HashMap<Long, Long>()
        val playCountFromEvents = HashMap<Long, Int>()
        for (ev in playEvents) {
            if (ev.durationMs < 20_000L) continue
            playCountFromEvents[ev.trackId] = (playCountFromEvents[ev.trackId] ?: 0) + 1
            val prev = lastPlayedFromEvents[ev.trackId] ?: 0L
            if (ev.playedAt > prev) lastPlayedFromEvents[ev.trackId] = ev.playedAt
        }

        var bestCandidate: ProactiveNotificationCandidate? = null
        var bestScore = -1f

        for (track in validPlayable) {
            val signal = trackSignals[track.stableKey] ?: trackSignals[track.trackId.toString()]
            val isFavorite = track.trackId in favoriteTrackIds
            val totalPlays = maxOf(signal?.plays ?: 0, playCountFromEvents[track.trackId] ?: 0)
            val earlySkips = signal?.earlySkips ?: 0

            // Must have strong historical affinity and not be a frequently skipped track
            if (!isFavorite && totalPlays < MIN_PLAYS_FOR_REDISCOVERY) continue
            if (earlySkips >= 2 && earlySkips >= totalPlays) continue

            val lastPlayedAt = maxOf(signal?.lastPlayed ?: 0L, lastPlayedFromEvents[track.trackId] ?: 0L)
            if (lastPlayedAt <= 0L) continue

            val silenceDays = (nowMs - lastPlayedAt) / DAY_MS
            if (silenceDays < MIN_SILENCE_DAYS_FOR_REDISCOVERY || silenceDays > MAX_SILENCE_DAYS_FOR_REDISCOVERY) {
                continue
            }

            // Reuse on-device Scorer { nowMs }.affinity(signal) mapped from [-1, 1] -> [0, 1]
            val rawAffinity = if (signal != null) {
                ((Scorer { nowMs }.affinity(signal).toFloat() + 1f) / 2f).coerceIn(0f, 1f)
            } else {
                0.70f
            }
            val tasteAffinity = if (isFavorite) maxOf(rawAffinity, 0.88f) else rawAffinity
            if (tasteAffinity < 0.72f) continue

            val usefulNovelty = when {
                silenceDays in 30L..180L -> 0.92f
                silenceDays in 21L..29L -> 0.80f
                else -> 0.78f
            }
            val evidenceConfidence = (
                (totalPlays.toFloat() / 6f).coerceIn(0.55f, 1f) * 0.6f +
                    (if (isFavorite) 0.4f else 0.25f)
                ).coerceIn(0f, 1f)

            val score = computeTransparentScore(
                tasteAffinity = tasteAffinity,
                usefulNovelty = usefulNovelty,
                contextFit = 0.80f,
                actionValue = 0.90f,
                timingFit = 0.82f,
                evidenceConfidence = evidenceConfidence,
                fatiguePenalty = fatiguePenalty
            )

            if (score > bestScore) {
                bestScore = score
                val cleanArtist = track.artist.takeIf { isCleanMetadata(it) }
                val body = if (cleanArtist != null) {
                    "\"${track.title}\" by $cleanArtist is ready to revisit."
                } else {
                    "\"${track.title}\" is ready to revisit."
                }
                val stableKey = track.stableKey.ifBlank { "track:${track.trackId}" }
                bestCandidate = ProactiveNotificationCandidate(
                    candidateKey = "rediscovery:$stableKey",
                    category = NotificationCategory.REDISCOVERY,
                    title = "A favourite, back in rotation",
                    message = body,
                    actionLabel = "Play",
                    actionPayload = NotificationActionPayload.OpenTrack(stableKey),
                    confidenceScore = score,
                    scoreBand = scoreBandOf(score),
                    hasPlayableDestination = true
                )
            }
        }

        return bestCandidate
    }

    /**
     * Transparent normalized P1 candidate score (Section 9 of blueprint).
     */
    fun computeTransparentScore(
        tasteAffinity: Float,
        usefulNovelty: Float,
        contextFit: Float,
        actionValue: Float,
        timingFit: Float,
        evidenceConfidence: Float,
        fatiguePenalty: Float = 0f
    ): Float {
        val raw = 0.35f * tasteAffinity.coerceIn(0f, 1f) +
            0.15f * usefulNovelty.coerceIn(0f, 1f) +
            0.10f * contextFit.coerceIn(0f, 1f) +
            0.20f * actionValue.coerceIn(0f, 1f) +
            0.10f * timingFit.coerceIn(0f, 1f) +
            0.10f * evidenceConfidence.coerceIn(0f, 1f) -
            fatiguePenalty.coerceIn(0f, 0.25f)
        return raw.coerceIn(0f, 1f)
    }

    private fun isCleanMetadata(value: String): Boolean {
        val trimmed = value.trim()
        return trimmed.length >= 2 &&
            !trimmed.equals("unknown", ignoreCase = true) &&
            !trimmed.equals("unknown artist", ignoreCase = true) &&
            !trimmed.equals("<unknown>", ignoreCase = true)
    }

    private fun scoreBandOf(score: Float): String = when {
        score >= 0.88f -> "VERY_HIGH"
        score >= 0.78f -> "HIGH"
        else -> "MEDIUM"
    }

    fun loadLocalPlayableTracks(context: Context, limit: Int = 400): List<LocalPlayableTrackInfo> {
        val out = ArrayList<LocalPlayableTrackInfo>()
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST
        )
        runCatching {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} >= 45000",
                null,
                null
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                while (cursor.moveToNext() && out.size < limit) {
                    val id = cursor.getLong(idIdx)
                    val title = cursor.getString(titleIdx).orEmpty()
                    val artist = cursor.getString(artistIdx).orEmpty()
                    out += LocalPlayableTrackInfo(
                        trackId = id,
                        stableKey = id.toString(),
                        title = title,
                        artist = artist,
                        isPlayableLocally = true
                    )
                }
            }
        }
        return out
    }
}
