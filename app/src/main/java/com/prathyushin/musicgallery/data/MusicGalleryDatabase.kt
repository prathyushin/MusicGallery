package com.prathyushin.musicgallery.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.prathyushin.musicgallery.model.ListeningStats
import com.prathyushin.musicgallery.model.Playlist
import com.prathyushin.musicgallery.model.RepeatTrackStat
import com.prathyushin.musicgallery.model.TopArtistStat
import com.prathyushin.musicgallery.model.Track

class MusicGalleryDatabase(context: Context) : SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE favorites (
                track_id INTEGER PRIMARY KEY,
                added_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE playlists (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE playlist_tracks (
                playlist_id INTEGER NOT NULL,
                track_id INTEGER NOT NULL,
                position INTEGER NOT NULL,
                PRIMARY KEY (playlist_id, track_id)
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE play_events (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                track_id INTEGER NOT NULL,
                artist TEXT NOT NULL,
                duration_ms INTEGER NOT NULL,
                played_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_play_events_time ON play_events(played_at)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Initial schema version 1
    }

    fun getFavoriteIds(): Set<Long> {
        val ids = mutableSetOf<Long>()
        readableDatabase.rawQuery("SELECT track_id FROM favorites", null).use { cursor ->
            while (cursor.moveToNext()) {
                ids.add(cursor.getLong(0))
            }
        }
        return ids
    }

    fun toggleFavorite(trackId: Long): Boolean {
        val db = writableDatabase
        val exists = db.rawQuery("SELECT 1 FROM favorites WHERE track_id = ?", arrayOf(trackId.toString())).use {
            it.moveToFirst()
        }
        return if (exists) {
            db.delete("favorites", "track_id = ?", arrayOf(trackId.toString()))
            false
        } else {
            val values = ContentValues().apply {
                put("track_id", trackId)
                put("added_at", System.currentTimeMillis())
            }
            db.insertWithOnConflict("favorites", null, values, SQLiteDatabase.CONFLICT_REPLACE)
            true
        }
    }

    fun getPlaylists(): List<Playlist> {
        val result = mutableListOf<Playlist>()
        val db = readableDatabase
        db.rawQuery("SELECT id, name, created_at FROM playlists ORDER BY created_at DESC", null).use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getLong(0)
                val name = cursor.getString(1)
                val createdAt = cursor.getLong(2)
                val trackIds = mutableListOf<Long>()
                db.rawQuery(
                    "SELECT track_id FROM playlist_tracks WHERE playlist_id = ? ORDER BY position ASC",
                    arrayOf(id.toString())
                ).use { trackCursor ->
                    while (trackCursor.moveToNext()) {
                        trackIds.add(trackCursor.getLong(0))
                    }
                }
                result += Playlist(id = id, name = name, createdAt = createdAt, trackIds = trackIds)
            }
        }
        return result
    }

    fun createPlaylist(name: String): Long {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return -1L
        val values = ContentValues().apply {
            put("name", trimmed)
            put("created_at", System.currentTimeMillis())
        }
        return writableDatabase.insert("playlists", null, values)
    }

    fun deletePlaylist(playlistId: Long) {
        val db = writableDatabase
        db.delete("playlist_tracks", "playlist_id = ?", arrayOf(playlistId.toString()))
        db.delete("playlists", "id = ?", arrayOf(playlistId.toString()))
    }

    fun addTrackToPlaylist(playlistId: Long, trackId: Long) {
        val db = writableDatabase
        val nextPos = db.rawQuery(
            "SELECT COALESCE(MAX(position), -1) + 1 FROM playlist_tracks WHERE playlist_id = ?",
            arrayOf(playlistId.toString())
        ).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }

        val values = ContentValues().apply {
            put("playlist_id", playlistId)
            put("track_id", trackId)
            put("position", nextPos)
        }
        db.insertWithOnConflict("playlist_tracks", null, values, SQLiteDatabase.CONFLICT_IGNORE)
    }

    fun removeTrackFromPlaylist(playlistId: Long, trackId: Long) {
        writableDatabase.delete(
            "playlist_tracks",
            "playlist_id = ? AND track_id = ?",
            arrayOf(playlistId.toString(), trackId.toString())
        )
    }

    fun recordPlay(track: Track) {
        val values = ContentValues().apply {
            put("track_id", track.id)
            put("artist", track.artist)
            put("duration_ms", track.durationMs.coerceAtLeast(0L))
            put("played_at", System.currentTimeMillis())
        }
        writableDatabase.insert("play_events", null, values)
    }

    fun getWeeklyStats(tracksById: Map<Long, Track>): ListeningStats {
        val weekAgo = System.currentTimeMillis() - SEVEN_DAYS_MS
        val db = readableDatabase
        var totalDurationMs = 0L
        var tracksPlayed = 0
        val artistCounts = linkedMapOf<String, Int>()
        val trackCounts = linkedMapOf<Long, Int>()

        db.rawQuery(
            "SELECT track_id, artist, duration_ms FROM play_events WHERE played_at >= ?",
            arrayOf(weekAgo.toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val trackId = cursor.getLong(0)
                val artist = cursor.getString(1)
                val duration = cursor.getLong(2)
                tracksPlayed++
                totalDurationMs += duration
                if (artist.isNotBlank() && artist != "Unknown artist") {
                    artistCounts[artist] = (artistCounts[artist] ?: 0) + 1
                }
                trackCounts[trackId] = (trackCounts[trackId] ?: 0) + 1
            }
        }

        val topArtists = artistCounts.entries
            .sortedByDescending { it.value }
            .take(10)
            .map { (artist, count) ->
                val art = tracksById.values.firstOrNull { it.artist.equals(artist, ignoreCase = true) }?.artworkUri
                TopArtistStat(artist = artist, playCount = count, artworkUri = art)
            }

        val onRepeat = trackCounts.entries
            .sortedByDescending { it.value }
            .mapNotNull { (id, count) ->
                tracksById[id]?.let { RepeatTrackStat(track = it, playCount = count) }
            }
            .take(9)

        return ListeningStats(
            minutesPlayed = totalDurationMs / 60_000L,
            uniqueArtistsPlayed = artistCounts.size,
            tracksPlayed = tracksPlayed,
            topArtists = topArtists,
            onRepeat = onRepeat
        )
    }

    companion object {
        private const val DB_NAME = "musicgallery.db"
        private const val DB_VERSION = 1
        private const val SEVEN_DAYS_MS = 7L * 24L * 60L * 60L * 1000L
    }
}
