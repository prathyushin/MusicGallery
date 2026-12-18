package com.prathyushin.musicgallery.data

import com.prathyushin.musicgallery.model.Track

/**
 * User's primary listening focus chosen during lightweight onboarding (or edited anytime).
 * Drives the Home primary CTA without locking the user out of any tab.
 */
enum class ListeningFocus(val label: String, val shortLabel: String) {
    BOTH("Local + Free Music", "Both"),
    LOCAL_LIBRARY("My Local Library", "Local"),
    DISCOVER_OPEN_MUSIC("Discover Free Music", "Explore")
}

data class SessionProgressSnapshot(
    val tracksPlayed: Int = 0,
    val minutesListened: Int = 0,
    val lastTrackTitle: String = "",
    val lastArtist: String = "",
    val isMeaningfulSession: Boolean = false
)

data class HomePrimaryAction(
    val eyebrow: String,
    val title: String,
    val subtitle: String,
    val actionLabel: String,
    val kind: PrimaryActionKind
)

enum class PrimaryActionKind {
    RESUME_LAST,
    PLAY_DAYLIST,
    SURPRISE_ME,
    DISCOVER_OPEN_MUSIC
}

/**
 * Pure, offline-first core-loop engine for MusicGallery:
 * - Evaluates meaningful listening sessions (>= 2 tracks OR >= 5 minutes)
 * - Resolves the single clearest context-aware Home CTA (reducing time-to-first-play)
 * - Computes weekly listening goal progress & library exploration %
 */
object ListeningSessionEngine {

    const val MEANINGFUL_MIN_TRACKS = 2
    const val MEANINGFUL_MIN_MINUTES = 5
    const val DEFAULT_WEEKLY_GOAL_MINUTES = 180
    const val MAX_STREAK_GRACE_DAYS = 2

    fun isMeaningfulSession(tracksPlayed: Int, minutesListened: Int): Boolean {
        return tracksPlayed >= MEANINGFUL_MIN_TRACKS || minutesListened >= MEANINGFUL_MIN_MINUTES
    }

    fun weeklyGoalProgress(weeklyMinutes: Long, goalMinutes: Int): Float {
        val safeGoal = goalMinutes.coerceAtLeast(30)
        return (weeklyMinutes.toFloat() / safeGoal.toFloat()).coerceIn(0f, 1f)
    }

    fun libraryExploredPercent(uniquePlayedTrackIds: Int, totalLibraryTracks: Int): Int {
        if (totalLibraryTracks <= 0) return 0
        return ((uniquePlayedTrackIds.toFloat() / totalLibraryTracks.toFloat()) * 100f)
            .toInt()
            .coerceIn(0, 100)
    }

    fun resolveHomePrimaryAction(
        focus: ListeningFocus,
        lastCollection: Pair<String, String>?,
        daylistTitle: String?,
        daylistCount: Int,
        localTrackCount: Int,
        recentTrack: Track?
    ): HomePrimaryAction {
        if (localTrackCount == 0 || focus == ListeningFocus.DISCOVER_OPEN_MUSIC) {
            return HomePrimaryAction(
                eyebrow = "FIRST PLAY · FREE OPEN CATALOG",
                title = "Play something good right now",
                subtitle = "Stream legal open-catalog music & live radio — zero ads, zero login",
                actionLabel = "Explore",
                kind = PrimaryActionKind.DISCOVER_OPEN_MUSIC
            )
        }

        if (lastCollection != null) {
            return HomePrimaryAction(
                eyebrow = "CONTINUE LISTENING",
                title = lastCollection.first,
                subtitle = lastCollection.second.ifBlank { "Pick up right where you left off" },
                actionLabel = "Resume",
                kind = PrimaryActionKind.RESUME_LAST
            )
        }

        if (!daylistTitle.isNullOrBlank() && daylistCount > 0) {
            return HomePrimaryAction(
                eyebrow = "FRESH DAYLIST READY",
                title = daylistTitle,
                subtitle = "$daylistCount tracks tuned to your rhythm right now",
                actionLabel = "Play",
                kind = PrimaryActionKind.PLAY_DAYLIST
            )
        }

        if (recentTrack != null) {
            return HomePrimaryAction(
                eyebrow = "JUMP RIGHT IN",
                title = recentTrack.title,
                subtitle = "${recentTrack.artist} · Quick start from your library",
                actionLabel = "Play",
                kind = PrimaryActionKind.SURPRISE_ME
            )
        }

        return HomePrimaryAction(
            eyebrow = "START A SESSION",
            title = "Surprise Me Mix",
            subtitle = "Instant offline radio built from your $localTrackCount songs",
            actionLabel = "Play",
            kind = PrimaryActionKind.SURPRISE_ME
        )
    }
}
