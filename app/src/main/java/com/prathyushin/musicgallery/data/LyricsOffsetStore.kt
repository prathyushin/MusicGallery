package com.prathyushin.musicgallery.data

import android.content.Context
import com.prathyushin.musicgallery.model.Track

/**
 * Persists per-track synced lyrics timing offsets (in milliseconds) across sessions.
 * Keyed by [Track.resolvedStableKey] so both local files and streaming tracks remember their sync nudge.
 */
object LyricsOffsetStore {
    private const val PREFS_NAME = "mg_lyrics_offsets_v1"
    const val MIN_OFFSET_MS = -15_000L
    const val MAX_OFFSET_MS = 15_000L

    fun getOffsetMs(context: Context, track: Track): Long {
        return getOffsetMs(context, track.resolvedStableKey())
    }

    fun getOffsetMs(context: Context, stableKey: String): Long {
        if (stableKey.isBlank()) return 0L
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getLong(stableKey, 0L).coerceIn(MIN_OFFSET_MS, MAX_OFFSET_MS)
    }

    fun setOffsetMs(context: Context, track: Track, offsetMs: Long): Long {
        return setOffsetMs(context, track.resolvedStableKey(), offsetMs)
    }

    fun setOffsetMs(context: Context, stableKey: String, offsetMs: Long): Long {
        val clamped = offsetMs.coerceIn(MIN_OFFSET_MS, MAX_OFFSET_MS)
        if (stableKey.isBlank()) return clamped
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (clamped == 0L) {
            prefs.edit().remove(stableKey).apply()
        } else {
            prefs.edit().putLong(stableKey, clamped).apply()
        }
        return clamped
    }
}
