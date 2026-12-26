package com.prathyushin.musicgallery.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.prathyushin.musicgallery.model.Track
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

/** A concrete playable audio source bound to a [CatalogTrack]. */
data class TrackSourceEntry(
    val kind: String,
    val uri: String,
    val addedAt: Long
)

/** Result of automatically fulfilling a ghost track with a newly available local audio file. */
data class FulfilledTrack(
    val catalogId: Long,
    val title: String,
    val artist: String,
    val track: Track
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
        if (rows.isEmpty()) return 0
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
        if (catalogId <= 0L || uri.isBlank()) return
        writableDatabase.insertWithOnConflict("track_sources", null, ContentValues().apply {
            put("catalog_id", catalogId)
            put("kind", kind)
            put("uri", uri)
            put("added_at", System.currentTimeMillis())
        }, SQLiteDatabase.CONFLICT_IGNORE)
    }

    fun sourcesFor(catalogId: Long): List<TrackSourceEntry> =
        readableDatabase.rawQuery(
            "SELECT kind, uri, added_at FROM track_sources WHERE catalog_id = ? ORDER BY added_at ASC",
            arrayOf(catalogId.toString())
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(TrackSourceEntry(c.getString(0), c.getString(1), c.getLong(2)))
                }
            }
        }

    fun setPlaylistEntry(playlistId: Long, position: Int, catalogId: Long) {
        writableDatabase.insertWithOnConflict("playlist_entries", null, ContentValues().apply {
            put("playlist_id", playlistId)
            put("position", position)
            put("catalog_id", catalogId)
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    /** Records an ordered list of canonical catalog IDs for a playlist in a single transaction. */
    fun recordPlaylistEntries(playlistId: Long, catalogIds: List<Long>) {
        if (playlistId <= 0L || catalogIds.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            catalogIds.forEachIndexed { index, catalogId ->
                if (catalogId > 0L) {
                    setPlaylistEntry(playlistId, index, catalogId)
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun playlist(playlistId: Long): List<CatalogTrack> = query(
        "JOIN playlist_entries p ON p.catalog_id = t.id WHERE p.playlist_id = ? ORDER BY p.position",
        arrayOf(playlistId.toString())
    )

    fun allTracks(): List<CatalogTrack> = query("ORDER BY t.id", emptyArray())

    /** Returns only canonical tracks that do not yet have any audio source attached. */
    fun ghostTracks(): List<CatalogTrack> = query(
        "WHERE NOT EXISTS (SELECT 1 FROM track_sources s WHERE s.catalog_id = t.id) ORDER BY t.added_at DESC, t.id DESC",
        emptyArray()
    )

    /**
     * Scans current ghost tracks against [localTracks] and upgrades matches in place by attaching
     * a `LOCAL` audio source. Playlists referencing these catalog IDs automatically become playable.
     */
    fun autoFulfillFromLocal(localTracks: List<Track>): List<FulfilledTrack> {
        if (localTracks.isEmpty()) return emptyList()
        val ghosts = ghostTracks()
        if (ghosts.isEmpty()) return emptyList()

        val exactByIdentity = HashMap<String, Track>(localTracks.size)
        val normalizedByKey = HashMap<String, Track>(localTracks.size)
        for (track in localTracks) {
            identityKey(track.title, track.artist)?.let { k ->
                exactByIdentity.putIfAbsent(k, track)
            }
            val normTitle = PlaylistImporter.normalizeText(track.title)
            val normArtist = PlaylistImporter.normalizeText(track.artist)
            if (normTitle.isNotEmpty()) {
                normalizedByKey.putIfAbsent("$normTitle|$normArtist", track)
            }
        }

        val fulfilled = ArrayList<FulfilledTrack>()
        val db = writableDatabase
        db.beginTransaction()
        try {
            for (ghost in ghosts) {
                val exactKey = identityKey(ghost.title, ghost.artist)
                val match = (exactKey?.let { exactByIdentity[it] }) ?: run {
                    val normTitle = PlaylistImporter.normalizeText(ghost.title)
                    val normArtist = PlaylistImporter.normalizeText(ghost.artist)
                    if (normTitle.isNotEmpty()) normalizedByKey["$normTitle|$normArtist"] else null
                }
                if (match != null) {
                    addSource(ghost.id, SOURCE_LOCAL, match.contentUri.toString())
                    fulfilled += FulfilledTrack(
                        catalogId = ghost.id,
                        title = ghost.title,
                        artist = ghost.artist,
                        track = match
                    )
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return fulfilled
    }

    /** Deletes only ghost tracks (tracks with no audio sources) while keeping resolved tracks intact. */
    fun clearGhosts(): Int {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.execSQL(
                "DELETE FROM playlist_entries WHERE catalog_id IN (" +
                    "SELECT id FROM catalog_tracks t WHERE NOT EXISTS " +
                    "(SELECT 1 FROM track_sources s WHERE s.catalog_id = t.id))"
            )
            val deleted = db.delete(
                "catalog_tracks",
                "NOT EXISTS (SELECT 1 FROM track_sources s WHERE s.catalog_id = catalog_tracks.id)",
                null
            )
            db.setTransactionSuccessful()
            return deleted
        } finally {
            db.endTransaction()
        }
    }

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
        const val SOURCE_LOCAL = "LOCAL"
        const val SOURCE_CC_CATALOG = "CC_CATALOG"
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
