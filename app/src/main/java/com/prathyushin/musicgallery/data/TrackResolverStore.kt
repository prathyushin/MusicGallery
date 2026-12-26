package com.prathyushin.musicgallery.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.text.Normalizer
import java.util.Locale

/** A song's identity, independent of any audio file. */
data class CatalogTrack(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String?,
    /** True when no audio source is attached ("Ghost" is a status, not a separate type). */
    val isGhost: Boolean
)

class TrackResolverStore(context: Context, dbName: String? = DB_NAME) :
    SQLiteOpenHelper(context.applicationContext, dbName, null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE catalog_tracks (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                identity_key TEXT NOT NULL UNIQUE,
                title TEXT NOT NULL,
                artist TEXT NOT NULL,
                album TEXT,
                duration_ms INTEGER,
                isrc TEXT,
                added_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE track_sources (
                catalog_id INTEGER NOT NULL,
                kind TEXT NOT NULL,
                uri TEXT NOT NULL,
                added_at INTEGER NOT NULL,
                PRIMARY KEY (catalog_id, uri)
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE playlist_entries (
                playlist_id INTEGER NOT NULL,
                position INTEGER NOT NULL,
                catalog_id INTEGER NOT NULL,
                PRIMARY KEY (playlist_id, position)
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    /** Returns the existing id when the same title and artist are already known; -1 if title is blank. */
    fun upsert(row: ImportRow): Long {
        val key = identityKey(row.title, row.artist) ?: return -1L
        val db = writableDatabase
        db.insertWithOnConflict("catalog_tracks", null, ContentValues().apply {
            put("identity_key", key)
            put("title", row.title.trim())
            put("artist", row.artist.trim())
            put("album", row.album)
            put("added_at", System.currentTimeMillis())
        }, SQLiteDatabase.CONFLICT_IGNORE)
        return db.rawQuery("SELECT id FROM catalog_tracks WHERE identity_key = ?", arrayOf(key))
            .use { c -> if (c.moveToFirst()) c.getLong(0) else -1L }
    }

    /** Copies the old Wanted list. Safe to run repeatedly; the old data is left in place. */
    fun migrateWanted(rows: List<ImportRow>): Int {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val count = rows.count { upsert(it) > 0L }
            db.setTransactionSuccessful()
            return count
        } finally {
            db.endTransaction()
        }
    }

    /** Upgrades a ghost to playable; playlists need no rewrite. */
    fun addSource(catalogId: Long, kind: String, uri: String) {
        writableDatabase.insertWithOnConflict("track_sources", null, ContentValues().apply {
            put("catalog_id", catalogId)
            put("kind", kind)
            put("uri", uri)
            put("added_at", System.currentTimeMillis())
        }, SQLiteDatabase.CONFLICT_IGNORE)
    }

    fun setPlaylistEntry(playlistId: Long, position: Int, catalogId: Long) {
        writableDatabase.insertWithOnConflict("playlist_entries", null, ContentValues().apply {
            put("playlist_id", playlistId)
            put("position", position)
            put("catalog_id", catalogId)
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun playlist(playlistId: Long): List<CatalogTrack> = query(
        "JOIN playlist_entries p ON p.catalog_id = t.id WHERE p.playlist_id = ? ORDER BY p.position",
        arrayOf(playlistId.toString())
    )

    fun allTracks(): List<CatalogTrack> = query("ORDER BY t.id", emptyArray())

    private fun query(tail: String, args: Array<String>): List<CatalogTrack> =
        readableDatabase.rawQuery(
            "SELECT t.id, t.title, t.artist, t.album, " +
                "NOT EXISTS (SELECT 1 FROM track_sources s WHERE s.catalog_id = t.id) " +
                "FROM catalog_tracks t $tail",
            args
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(CatalogTrack(c.getLong(0), c.getString(1), c.getString(2), c.getString(3), c.getInt(4) == 1))
                }
            }
        }

    companion object {
        private const val DB_NAME = "music_gallery_resolver.db"
        private val SEPARATORS = Regex("[^\\p{L}\\p{M}\\p{N}]+")

        /** Keeps words like "live" or "remix", so different versions stay different songs. */
        fun identityKey(title: String, artist: String): String? {
            fun fold(s: String) = Normalizer.normalize(s, Normalizer.Form.NFC)
                .lowercase(Locale.ROOT).replace(SEPARATORS, " ").trim()
            val t = fold(title)
            return if (t.isEmpty()) null else "$t|${fold(artist)}"
        }
    }
}
