package com.prathyushin.musicgallery.data

import android.content.Context
import org.json.JSONObject

/**
 * Persistent auto-resume bookmark store for long audio tracks (>= 12 minutes),
 * such as DJ mixes, live concert recordings, lo-fi study sets, and local audiobooks.
 *
 * Normal songs (< 12 min) are never bookmarked so they always start cleanly at 0:00.
 * Reaching >= 95% of a long track automatically clears its bookmark so replaying starts fresh.
 */
object LongTrackBookmarkStore {
    private const val PREFS_NAME = "mg_long_track_bookmarks_v1"
    private const val KEY_MAP = "bookmarks_json"
    private const val MAX_ENTRIES = 100

    const val MIN_LONG_TRACK_DURATION_MS: Long = 12L * 60_000L
    const val MIN_RESUME_POSITION_MS: Long = 15_000L
    const val COMPLETION_CLEAR_RATIO: Double = 0.95

    fun isLongTrack(durationMs: Long): Boolean = durationMs >= MIN_LONG_TRACK_DURATION_MS

    fun savePositionIfLong(
        context: Context,
        trackKey: String,
        positionMs: Long,
        durationMs: Long
    ) {
        if (trackKey.isBlank() || !isLongTrack(durationMs)) return
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val root = loadJson(prefs.getString(KEY_MAP, null))

        val completed = positionMs >= (durationMs * COMPLETION_CLEAR_RATIO).toLong()
        if (positionMs < MIN_RESUME_POSITION_MS || completed) {
            if (root.has(trackKey)) {
                root.remove(trackKey)
                prefs.edit().putString(KEY_MAP, root.toString()).apply()
            }
            return
        }

        val entry = JSONObject().apply {
            put("pos", positionMs)
            put("ts", System.currentTimeMillis())
        }
        root.put(trackKey, entry)
        trimOldestIfNeeded(root)
        prefs.edit().putString(KEY_MAP, root.toString()).apply()
    }

    fun getBookmarkMs(
        context: Context,
        trackKey: String,
        durationMs: Long
    ): Long {
        if (trackKey.isBlank() || !isLongTrack(durationMs)) return 0L
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val root = loadJson(prefs.getString(KEY_MAP, null))
        val entry = root.optJSONObject(trackKey) ?: return 0L
        val pos = entry.optLong("pos", 0L)
        if (pos < MIN_RESUME_POSITION_MS || pos >= (durationMs * COMPLETION_CLEAR_RATIO).toLong()) {
            return 0L
        }
        return pos
    }

    fun clearBookmark(context: Context, trackKey: String) {
        if (trackKey.isBlank()) return
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val root = loadJson(prefs.getString(KEY_MAP, null))
        if (root.has(trackKey)) {
            root.remove(trackKey)
            prefs.edit().putString(KEY_MAP, root.toString()).apply()
        }
    }

    private fun loadJson(raw: String?): JSONObject {
        if (raw.isNullOrBlank()) return JSONObject()
        return runCatching { JSONObject(raw) }.getOrElse { JSONObject() }
    }

    private fun trimOldestIfNeeded(root: JSONObject) {
        if (root.length() <= MAX_ENTRIES) return
        val keysWithTs = ArrayList<Pair<String, Long>>(root.length())
        val iter = root.keys()
        while (iter.hasNext()) {
            val k = iter.next()
            val ts = root.optJSONObject(k)?.optLong("ts", 0L) ?: 0L
            keysWithTs.add(k to ts)
        }
        keysWithTs.sortBy { it.second }
        val toRemove = root.length() - MAX_ENTRIES
        for (i in 0 until toRemove) {
            root.remove(keysWithTs[i].first)
        }
    }
}
