package com.prathyushin.musicgallery.radio

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.nio.ByteBuffer
import java.nio.ByteOrder

enum class RadioEventType(val wireName: String) {
    COMPLETE("complete"),
    EARLY_SKIP("early_skip"),
    QUEUE_ADD("queue_add"),
    REPEAT("repeat");

    companion object {
        fun fromWire(value: String): RadioEventType {
            return entries.firstOrNull { it.wireName == value } ?: COMPLETE
        }
    }
}

data class IndexedTrack(
    val id: Long,
    val contentKey: String,
    val mediaStoreId: Long,
    val durationMs: Long,
    val artistNorm: String,
    val albumNorm: String,
    val rmsDb: Float?,
    val energyProxy: Float?,
    val indexedAt: Long?
)

data class PlaybackEventRecord(
    val trackId: Long,
    val ts: Long,
    val eventType: RadioEventType,
    val msPlayed: Long
)

class SmartQueueDatabase(context: Context) : SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(DDL_TRACKS)
        db.execSQL(DDL_PLAYBACK_EVENTS)
        db.execSQL(DDL_PLAYBACK_EVENTS_INDEX)
        db.execSQL(DDL_EMBEDDINGS)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    fun upsertTrackIdentity(
        contentKey: String,
        mediaStoreId: Long,
        durationMs: Long,
        artist: String,
        album: String
    ): Long {
        val artistNorm = normalizeText(artist)
        val albumNorm = normalizeText(album)
        val db = writableDatabase

        db.rawQuery("SELECT id FROM tracks WHERE content_key = ?", arrayOf(contentKey)).use { c ->
            if (c.moveToFirst()) {
                val existingId = c.getLong(0)
                val update = ContentValues().apply {
                    put("media_store_id", mediaStoreId)
                    put("duration_ms", durationMs)
                    put("artist_norm", artistNorm)
                    put("album_norm", albumNorm)
                }
                db.update("tracks", update, "id = ?", arrayOf(existingId.toString()))
                return existingId
            }
        }

        val insert = ContentValues().apply {
            put("content_key", contentKey)
            put("media_store_id", mediaStoreId)
            put("duration_ms", durationMs)
            put("artist_norm", artistNorm)
            put("album_norm", albumNorm)
        }
        return db.insert("tracks", null, insert)
    }

    fun updateAcousticFeatures(trackId: Long, rmsDb: Float, energyProxy: Float) {
        val values = ContentValues().apply {
            put("rms_db", rmsDb)
            put("energy_proxy", energyProxy)
            put("indexed_at", System.currentTimeMillis())
        }
        writableDatabase.update("tracks", values, "id = ?", arrayOf(trackId.toString()))
    }

    fun getUnindexedTracks(limit: Int = 20): List<IndexedTrack> {
        val result = mutableListOf<IndexedTrack>()
        readableDatabase.rawQuery(
            "SELECT id, content_key, media_store_id, duration_ms, artist_norm, album_norm, rms_db, energy_proxy, indexed_at " +
                "FROM tracks WHERE indexed_at IS NULL LIMIT ?",
            arrayOf(limit.toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result += cursorToTrack(cursor)
            }
        }
        return result
    }

    fun getAllTracks(): List<IndexedTrack> {
        val result = mutableListOf<IndexedTrack>()
        readableDatabase.rawQuery(
            "SELECT id, content_key, media_store_id, duration_ms, artist_norm, album_norm, rms_db, energy_proxy, indexed_at FROM tracks",
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result += cursorToTrack(cursor)
            }
        }
        return result
    }

    fun getTrackByMediaStoreId(mediaStoreId: Long): IndexedTrack? {
        readableDatabase.rawQuery(
            "SELECT id, content_key, media_store_id, duration_ms, artist_norm, album_norm, rms_db, energy_proxy, indexed_at " +
                "FROM tracks WHERE media_store_id = ? LIMIT 1",
            arrayOf(mediaStoreId.toString())
        ).use { cursor ->
            return if (cursor.moveToFirst()) cursorToTrack(cursor) else null
        }
    }

    fun recordPlaybackEvent(trackId: Long, eventType: RadioEventType, msPlayed: Long) {
        val values = ContentValues().apply {
            put("track_id", trackId)
            put("ts", System.currentTimeMillis())
            put("event_type", eventType.wireName)
            put("ms_played", msPlayed.coerceAtLeast(0L))
        }
        writableDatabase.insert("playback_events", null, values)
    }

    fun getRecentPlaybackEvents(windowDays: Int = 90): List<PlaybackEventRecord> {
        val cutoff = System.currentTimeMillis() - windowDays * 24L * 60L * 60L * 1000L
        val events = mutableListOf<PlaybackEventRecord>()
        readableDatabase.rawQuery(
            "SELECT track_id, ts, event_type, ms_played FROM playback_events WHERE ts >= ?",
            arrayOf(cutoff.toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                events += PlaybackEventRecord(
                    trackId = cursor.getLong(0),
                    ts = cursor.getLong(1),
                    eventType = RadioEventType.fromWire(cursor.getString(2)),
                    msPlayed = cursor.getLong(3)
                )
            }
        }
        return events
    }

    fun upsertEmbedding(trackId: Long, modelVersion: Int, vector: FloatArray) {
        val buf = ByteBuffer.allocate(vector.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        vector.forEach { buf.putFloat(it) }
        val values = ContentValues().apply {
            put("track_id", trackId)
            put("model_version", modelVersion)
            put("dim", vector.size)
            put("vec_blob", buf.array())
        }
        writableDatabase.insertWithOnConflict("embeddings", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun getEmbeddings(modelVersion: Int): Map<Long, FloatArray> {
        val map = mutableMapOf<Long, FloatArray>()
        readableDatabase.rawQuery(
            "SELECT track_id, dim, vec_blob FROM embeddings WHERE model_version = ?",
            arrayOf(modelVersion.toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val trackId = cursor.getLong(0)
                val dim = cursor.getInt(1)
                val blob = cursor.getBlob(2)
                if (blob.size == dim * 4) {
                    val buf = ByteBuffer.wrap(blob).order(ByteOrder.LITTLE_ENDIAN)
                    val vec = FloatArray(dim) { buf.getFloat() }
                    map[trackId] = vec
                }
            }
        }
        return map
    }

    private fun cursorToTrack(cursor: android.database.Cursor): IndexedTrack {
        return IndexedTrack(
            id = cursor.getLong(0),
            contentKey = cursor.getString(1),
            mediaStoreId = cursor.getLong(2),
            durationMs = cursor.getLong(3),
            artistNorm = cursor.getString(4),
            albumNorm = cursor.getString(5),
            rmsDb = if (cursor.isNull(6)) null else cursor.getFloat(6),
            energyProxy = if (cursor.isNull(7)) null else cursor.getFloat(7),
            indexedAt = if (cursor.isNull(8)) null else cursor.getLong(8)
        )
    }

    companion object {
        private const val DB_NAME = "smart_queue.db"
        private const val DB_VERSION = 1

        const val DDL_TRACKS = """
            CREATE TABLE IF NOT EXISTS tracks (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                content_key TEXT NOT NULL UNIQUE,
                media_store_id INTEGER NOT NULL,
                duration_ms INTEGER NOT NULL,
                artist_norm TEXT NOT NULL,
                album_norm TEXT NOT NULL,
                rms_db REAL,
                energy_proxy REAL,
                indexed_at INTEGER
            )
        """

        const val DDL_PLAYBACK_EVENTS = """
            CREATE TABLE IF NOT EXISTS playback_events (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                track_id INTEGER NOT NULL,
                ts INTEGER NOT NULL,
                event_type TEXT NOT NULL CHECK(event_type IN ('complete', 'early_skip', 'queue_add', 'repeat')),
                ms_played INTEGER NOT NULL,
                FOREIGN KEY(track_id) REFERENCES tracks(id) ON DELETE CASCADE
            )
        """

        const val DDL_PLAYBACK_EVENTS_INDEX =
            "CREATE INDEX IF NOT EXISTS idx_pq_events_track_ts ON playback_events(track_id, ts DESC)"

        const val DDL_EMBEDDINGS = """
            CREATE TABLE IF NOT EXISTS embeddings (
                track_id INTEGER NOT NULL,
                model_version INTEGER NOT NULL,
                dim INTEGER NOT NULL,
                vec_blob BLOB NOT NULL,
                PRIMARY KEY(track_id, model_version),
                FOREIGN KEY(track_id) REFERENCES tracks(id) ON DELETE CASCADE
            )
        """

        fun normalizeText(raw: String): String {
            return raw.trim().lowercase().replace(Regex("\\s+"), " ")
        }
    }
}
