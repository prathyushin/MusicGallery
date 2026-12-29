package com.prathyushin.musicgallery.playback

import com.prathyushin.musicgallery.model.Track
import kotlin.math.max

/**
 * Snapshot of a queue state saved right before a destructive queue action
 * (clear upcoming, remove track, deduplicate, or replacing an existing queue).
 */
data class QueueUndoSnapshot(
    val entries: List<QueueEntry>,
    val activeIndex: Int,
    val reason: String,
    val savedAtMs: Long = System.currentTimeMillis()
)

/**
 * Bounded in-memory undo stack for queue mutations.
 */
class QueueUndoStack(private val maxDepth: Int = 5) {
    private val stack = ArrayDeque<QueueUndoSnapshot>(maxDepth)

    @Synchronized
    fun push(snapshot: QueueUndoSnapshot) {
        if (snapshot.entries.isEmpty()) return
        if (stack.size >= maxDepth) {
            stack.removeFirst()
        }
        stack.addLast(snapshot)
    }

    @Synchronized
    fun pop(): QueueUndoSnapshot? = stack.removeLastOrNull()

    @Synchronized
    fun peekReason(): String? = stack.lastOrNull()?.reason

    @Synchronized
    fun canUndo(): Boolean = stack.isNotEmpty()

    @Synchronized
    fun size(): Int = stack.size

    @Synchronized
    fun clear() {
        stack.clear()
    }
}

/**
 * Pure, testable helpers for queue health:
 *  - Duplicate detection across both exact IDs and canonical title+artist fingerprints
 *    (e.g., catching a local copy + streamed copy of the same song in Up Next).
 *  - Live remaining queue duration calculation & compact human formatting.
 */
object QueueHealthHelper {
    private val PAREN_TAG_REGEX = Regex("\\s*[(\\[](official|audio|video|lyrics?|hd|4k|remastered|explicit|clean|live)[^)\\]]*[)\\]]", RegexOption.IGNORE_CASE)
    private val NON_ALNUM_REGEX = Regex("[^\\p{L}\\p{N}\\s]+")
    private val SPACE_REGEX = Regex("\\s+")

    /**
     * Canonical composition fingerprint used to spot duplicate songs in a queue even when
     * one copy is local and another is streamed or tagged with "(Official Audio)".
     */
    fun canonicalTrackFingerprint(track: Track): String {
        val cleanTitle = track.title
            .replace(PAREN_TAG_REGEX, " ")
            .lowercase()
            .replace(NON_ALNUM_REGEX, " ")
            .replace(SPACE_REGEX, " ")
            .trim()
        val cleanArtist = track.artist
            .takeUnless { it.isBlank() || it.equals("Unknown Artist", ignoreCase = true) }
            ?.lowercase()
            ?.replace(NON_ALNUM_REGEX, " ")
            ?.replace(SPACE_REGEX, " ")
            ?.trim()
            .orEmpty()
        return if (cleanTitle.isEmpty()) {
            "id:${track.id}"
        } else {
            "$cleanTitle|$cleanArtist"
        }
    }

    /**
     * Returns sorted list of indices in [tracks] that are duplicates of an earlier track
     * (or of the currently playing track at [activeIndex]).
     * Never includes [activeIndex] so the currently playing track is never disturbed.
     */
    fun findDuplicateIndices(tracks: List<Track>, activeIndex: Int): List<Int> {
        if (tracks.size <= 1) return emptyList()
        val seenIds = HashSet<Long>(tracks.size)
        val seenKeys = HashSet<String>(tracks.size)
        val seenFingerprints = HashSet<String>(tracks.size)

        // Reserve the currently playing track first so it is always the survivor
        if (activeIndex in tracks.indices) {
            val active = tracks[activeIndex]
            seenIds.add(active.id)
            seenKeys.add(active.resolvedStableKey())
            seenFingerprints.add(canonicalTrackFingerprint(active))
        }

        val duplicates = ArrayList<Int>()
        tracks.forEachIndexed { idx, track ->
            if (idx == activeIndex) return@forEachIndexed
            val stableKey = track.resolvedStableKey()
            val fp = canonicalTrackFingerprint(track)
            val isDup = (track.id in seenIds) || (stableKey in seenKeys) || (fp in seenFingerprints)
            if (isDup) {
                duplicates.add(idx)
            } else {
                seenIds.add(track.id)
                seenKeys.add(stableKey)
                seenFingerprints.add(fp)
            }
        }
        return duplicates
    }

    /**
     * Computes remaining listening time from [activeIndex] (accounting for [currentPositionMs])
     * through the end of [tracks].
     */
    fun computeRemainingDurationMs(
        tracks: List<Track>,
        activeIndex: Int,
        currentPositionMs: Long
    ): Long {
        if (tracks.isEmpty()) return 0L
        val startIdx = activeIndex.coerceIn(0, tracks.lastIndex)
        var total = 0L
        for (i in startIdx until tracks.size) {
            val dur = tracks[i].durationMs.coerceAtLeast(0L)
            total += if (i == startIdx) {
                max(0L, dur - currentPositionMs.coerceAtLeast(0L))
            } else {
                dur
            }
        }
        return total
    }

    /**
     * Compact human-readable remaining queue duration (e.g., "1h 14m left", "28m left", "<1m left").
     */
    fun formatRemainingDuration(remainingMs: Long): String {
        if (remainingMs <= 0L) return ""
        val totalMinutes = remainingMs / 60_000L
        val hours = totalMinutes / 60L
        val mins = totalMinutes % 60L
        return when {
            hours > 0L && mins > 0L -> "${hours}h ${mins}m left"
            hours > 0L -> "${hours}h left"
            totalMinutes > 0L -> "${totalMinutes}m left"
            else -> "<1m left"
        }
    }
}
