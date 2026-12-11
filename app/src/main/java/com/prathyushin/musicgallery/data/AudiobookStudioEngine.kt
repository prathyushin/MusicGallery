package com.prathyushin.musicgallery.data

import com.prathyushin.musicgallery.model.Track

data class AudiobookChapter(
    val index: Int,
    val title: String,
    val startMs: Long,
    val endMs: Long
)

data class QuoteHighlight(
    val trackId: Long,
    val positionMs: Long,
    val quoteText: String,
    val createdAtMs: Long = System.currentTimeMillis()
)

data class AudiobookItem(
    val track: Track,
    val chapters: List<AudiobookChapter>,
    val isM4bNative: Boolean
)

/**
 * Long-Form Audiobook Studio Engine:
 * - Detects .m4b chaptered audiobooks and long-form local audio (>= 20 minutes)
 * - Smart Rewind-on-Resume (3s–8s automatic step-back after pauses)
 * - Timestamped quote highlights & offline "Catch Me Up" chapter recap generator
 */
object AudiobookStudioEngine {
    private const val MIN_AUDIOBOOK_DURATION_MS = 20L * 60L * 1000L // 20 minutes

    fun discoverAudiobooks(tracks: List<Track>): List<AudiobookItem> {
        return tracks.filter { isAudiobookTrack(it) }.map { track ->
            val isM4b = track.filePath.endsWith(".m4b", ignoreCase = true)
            AudiobookItem(
                track = track,
                chapters = buildSmartChapters(track.durationMs),
                isM4bNative = isM4b
            )
        }
    }

    fun isAudiobookTrack(track: Track): Boolean {
        val lowerPath = track.filePath.lowercase()
        val lowerFolder = track.folderName.lowercase()
        return lowerPath.endsWith(".m4b") ||
            "audiobook" in lowerFolder ||
            "books" in lowerFolder ||
            track.durationMs >= MIN_AUDIOBOOK_DURATION_MS
    }

    fun buildSmartChapters(durationMs: Long, segmentMinutes: Int = 15): List<AudiobookChapter> {
        if (durationMs <= 0L) return emptyList()
        val segMs = segmentMinutes.coerceAtLeast(5) * 60_000L
        val chapters = mutableListOf<AudiobookChapter>()
        var start = 0L
        var idx = 1
        while (start < durationMs) {
            val end = (start + segMs).coerceAtMost(durationMs)
            chapters += AudiobookChapter(
                index = idx,
                title = "Chapter $idx",
                startMs = start,
                endMs = end
            )
            start = end
            idx++
        }
        return chapters
    }

    /**
     * Smart Rewind-on-Resume: automatically steps back 3–8 seconds depending on how long
     * playback was paused so listeners never lose the thread of a sentence.
     */
    fun computeSmartRewindPositionMs(lastPositionMs: Long, pauseDurationMs: Long): Long {
        val rewindMs = when {
            pauseDurationMs >= 2L * 3_600_000L -> 8_000L // >= 2 hours -> 8s
            pauseDurationMs >= 15L * 60_000L -> 5_000L   // >= 15 min  -> 5s
            pauseDurationMs >= 60_000L -> 3_000L         // >= 1 min   -> 3s
            else -> 0L
        }
        return (lastPositionMs - rewindMs).coerceAtLeast(0L)
    }

    /** Offline "Catch Me Up" recap summarizing current chapter progress and recent quote highlights. */
    fun buildCatchMeUpRecap(
        book: AudiobookItem,
        currentPositionMs: Long,
        highlights: List<QuoteHighlight>
    ): String {
        val chapter = book.chapters.firstOrNull { currentPositionMs in it.startMs..it.endMs }
            ?: book.chapters.lastOrNull()
        val pct = if (book.track.durationMs > 0L) {
            ((currentPositionMs * 100L) / book.track.durationMs).toInt().coerceIn(0, 100)
        } else 0
        val recentQuotes = highlights
            .filter { it.trackId == book.track.id }
            .sortedByDescending { it.positionMs }
            .take(2)

        return buildString {
            append("${book.track.title} — ${chapter?.title ?: "In progress"} ($pct% complete).")
            if (recentQuotes.isNotEmpty()) {
                append(" Recent highlights: ")
                append(recentQuotes.joinToString(" · ") { "\"${it.quoteText.trim()}\"" })
            } else {
                append(" No saved quote highlights yet — tap Bookmark while listening to capture key lines.")
            }
        }
    }
}
