package com.prathyushin.musicgallery.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.prathyushin.musicgallery.model.ListeningStats
import com.prathyushin.musicgallery.model.Playlist
import com.prathyushin.musicgallery.model.RepeatTrackStat
import com.prathyushin.musicgallery.model.TopArtistStat
import com.prathyushin.musicgallery.intelligence.CanonicalListeningEvent
import com.prathyushin.musicgallery.intelligence.ListeningEventType
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.playback.TrackIdentity

class MusicGalleryDatabase(context: Context) : SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        runCatching { db.enableWriteAheadLogging() }
        runCatching { db.rawQuery("PRAGMA busy_timeout = 5000", null).use { it.moveToFirst() } }
    }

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
                played_at INTEGER NOT NULL,
                source_type TEXT NOT NULL DEFAULT 'LOCAL',
                stable_track_key TEXT
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_play_events_time ON play_events(played_at)")
        createOverridesTable(db)
        createSongNotesTable(db)
        createStreamHistoryTable(db)
        createHybridLinkingAndOutboxTables(db)
        createNotificationEventsTable(db)
        ensureCanonicalEventsTable(db)
    }

    private fun ensureCanonicalEventsTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS canonical_listening_events (
                event_id TEXT PRIMARY KEY,
                source_id TEXT NOT NULL,
                remote_id TEXT NOT NULL,
                event_type TEXT NOT NULL,
                occurred_at_ms INTEGER NOT NULL,
                session_id TEXT NOT NULL,
                playback_position_ms INTEGER,
                duration_ms INTEGER,
                artist_name TEXT NOT NULL DEFAULT '',
                language_tag TEXT NOT NULL DEFAULT '',
                schema_version INTEGER NOT NULL DEFAULT 1
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_canonical_events_time ON canonical_listening_events(occurred_at_ms)")
    }

    /**
     * Idempotently persists a [CanonicalListeningEvent] using PRIMARY KEY (event_id) + CONFLICT_IGNORE.
     * Returns true if inserted, false if this eventId was already recorded.
     */
    fun insertCanonicalEventIdempotent(event: CanonicalListeningEvent): Boolean {
        val db = writableDatabase
        ensureCanonicalEventsTable(db)
        val cv = ContentValues().apply {
            put("event_id", event.eventId)
            put("source_id", event.trackIdentity.sourceId)
            put("remote_id", event.trackIdentity.remoteId)
            put("event_type", event.eventType.name)
            put("occurred_at_ms", event.occurredAtEpochMs)
            put("session_id", event.sessionId)
            if (event.playbackPositionMs != null) put("playback_position_ms", event.playbackPositionMs) else putNull("playback_position_ms")
            if (event.durationMs != null) put("duration_ms", event.durationMs) else putNull("duration_ms")
            put("artist_name", event.artistName)
            put("language_tag", event.languageTag)
            put("schema_version", event.schemaVersion)
        }
        val rowId = db.insertWithOnConflict("canonical_listening_events", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
        return rowId != -1L
    }

    fun readCanonicalEvents(limit: Int = 500): List<CanonicalListeningEvent> {
        val db = readableDatabase
        ensureCanonicalEventsTable(db)
        val out = ArrayList<CanonicalListeningEvent>()
        db.rawQuery(
            "SELECT event_id, source_id, remote_id, event_type, occurred_at_ms, session_id, playback_position_ms, duration_ms, artist_name, language_tag, schema_version " +
                "FROM canonical_listening_events ORDER BY occurred_at_ms ASC LIMIT ?",
            arrayOf(limit.coerceIn(1, 5000).toString())
        ).use { c ->
            while (c.moveToNext()) {
                val type = runCatching { ListeningEventType.valueOf(c.getString(3)) }
                    .getOrDefault(ListeningEventType.PLAY_STARTED)
                out += CanonicalListeningEvent(
                    eventId = c.getString(0),
                    trackIdentity = TrackIdentity(c.getString(1), c.getString(2)),
                    sourceId = c.getString(1),
                    eventType = type,
                    occurredAtEpochMs = c.getLong(4),
                    sessionId = c.getString(5),
                    playbackPositionMs = if (c.isNull(6)) null else c.getLong(6),
                    durationMs = if (c.isNull(7)) null else c.getLong(7),
                    artistName = c.getString(8).orEmpty(),
                    languageTag = c.getString(9).orEmpty(),
                    schemaVersion = c.getInt(10)
                )
            }
        }
        return out
    }

    fun clearCanonicalEvents() {
        val db = writableDatabase
        ensureCanonicalEventsTable(db)
        db.delete("canonical_listening_events", null, null)
    }

    private fun createOverridesTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS track_overrides (
                track_id INTEGER PRIMARY KEY,
                title TEXT NOT NULL,
                artist TEXT NOT NULL,
                album TEXT NOT NULL,
                year INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    private fun createSongNotesTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS song_notes (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                track_id INTEGER NOT NULL,
                timestamp_ms INTEGER NOT NULL,
                note TEXT NOT NULL,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_song_notes_track ON song_notes(track_id)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            createOverridesTable(db)
        }
        if (oldVersion < 3) {
            createSongNotesTable(db)
        }
        if (oldVersion < 4) {
            createStreamHistoryTable(db)
        }
        if (oldVersion < 5) {
            runCatching { db.execSQL("ALTER TABLE play_events ADD COLUMN source_type TEXT NOT NULL DEFAULT 'LOCAL'") }
            runCatching { db.execSQL("ALTER TABLE play_events ADD COLUMN stable_track_key TEXT") }
            createHybridLinkingAndOutboxTables(db)
        }
        if (oldVersion < 6) {
            createNotificationEventsTable(db)
        }
    }

    private fun createNotificationEventsTable(db: SQLiteDatabase) {
        NotificationEventLedger.createTableSql().forEach { sql ->
            db.execSQL(sql)
        }
    }

    private fun createHybridLinkingAndOutboxTables(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS normalized_track_links (
                norm_key TEXT PRIMARY KEY,
                stable_track_key TEXT NOT NULL,
                track_id INTEGER NOT NULL,
                source_type TEXT NOT NULL,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS scrobble_outbox (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                provider TEXT NOT NULL,
                remote_item_id TEXT NOT NULL,
                title TEXT NOT NULL,
                artist TEXT NOT NULL,
                album TEXT NOT NULL,
                duration_ms INTEGER NOT NULL,
                played_at_epoch_sec INTEGER NOT NULL,
                synced INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_scrobble_outbox_pending ON scrobble_outbox(synced, played_at_epoch_sec)")
    }

    private fun createStreamHistoryTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS stream_track_history (
                track_id INTEGER PRIMARY KEY,
                title TEXT NOT NULL,
                artist TEXT NOT NULL,
                album TEXT NOT NULL,
                duration_ms INTEGER NOT NULL,
                artwork_uri TEXT,
                content_uri TEXT,
                last_played_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    fun getStreamTrackHistory(): Map<Long, Track> {
        val out = linkedMapOf<Long, Track>()
        readableDatabase.rawQuery(
            "SELECT track_id, title, artist, album, duration_ms, artwork_uri, content_uri, last_played_at FROM stream_track_history ORDER BY last_played_at DESC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                out[id] = Track(
                    id = id,
                    title = c.getString(1).orEmpty().ifBlank { "Online Track" },
                    artist = c.getString(2).orEmpty().ifBlank { "Online Radio" },
                    album = c.getString(3).orEmpty().ifBlank { "Online Stream" },
                    durationMs = c.getLong(4).coerceAtLeast(0L),
                    artworkUri = c.getString(5),
                    contentUri = c.getString(6),
                    folderName = "Online"
                )
            }
        }
        return out
    }

    data class SongNote(
        val id: Long,
        val trackId: Long,
        val timestampMs: Long,
        val note: String,
        val createdAt: Long
    )

    fun addSongNote(trackId: Long, timestampMs: Long, note: String): Long {
        val clean = note.trim()
        if (clean.isEmpty()) return -1L
        val cv = ContentValues().apply {
            put("track_id", trackId)
            put("timestamp_ms", timestampMs.coerceAtLeast(0L))
            put("note", clean)
            put("created_at", System.currentTimeMillis())
        }
        return writableDatabase.insert("song_notes", null, cv)
    }

    fun getSongNotes(trackId: Long): List<SongNote> {
        val out = mutableListOf<SongNote>()
        readableDatabase.rawQuery(
            "SELECT id, track_id, timestamp_ms, note, created_at FROM song_notes WHERE track_id = ? ORDER BY timestamp_ms ASC",
            arrayOf(trackId.toString())
        ).use { c ->
            while (c.moveToNext()) {
                out += SongNote(
                    id = c.getLong(0),
                    trackId = c.getLong(1),
                    timestampMs = c.getLong(2),
                    note = c.getString(3),
                    createdAt = c.getLong(4)
                )
            }
        }
        return out
    }

    fun deleteSongNote(noteId: Long) {
        writableDatabase.delete("song_notes", "id = ?", arrayOf(noteId.toString()))
    }

    data class TrackOverride(
        val trackId: Long,
        val title: String,
        val artist: String,
        val album: String,
        val year: Int
    )

    fun saveTrackOverride(trackId: Long, title: String, artist: String, album: String, year: Int) {
        val values = ContentValues().apply {
            put("track_id", trackId)
            put("title", title.trim())
            put("artist", artist.trim())
            put("album", album.trim())
            put("year", year)
        }
        writableDatabase.insertWithOnConflict("track_overrides", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun getTrackOverrides(): Map<Long, TrackOverride> {
        val map = mutableMapOf<Long, TrackOverride>()
        readableDatabase.rawQuery(
            "SELECT track_id, title, artist, album, year FROM track_overrides",
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getLong(0)
                map[id] = TrackOverride(
                    trackId = id,
                    title = cursor.getString(1),
                    artist = cursor.getString(2),
                    album = cursor.getString(3),
                    year = cursor.getInt(4)
                )
            }
        }
        return map
    }

    fun getMostPlayedTrackIds(limit: Int = 25): List<Long> {
        val ids = mutableListOf<Long>()
        readableDatabase.rawQuery(
            "SELECT track_id, COUNT(*) AS cnt FROM play_events GROUP BY track_id ORDER BY cnt DESC LIMIT ?",
            arrayOf(limit.toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                ids += cursor.getLong(0)
            }
        }
        return ids
    }

    fun getRecentlyPlayedTrackIds(limit: Int = 25): List<Long> {
        val ids = mutableListOf<Long>()
        readableDatabase.rawQuery(
            "SELECT track_id, MAX(played_at) AS last_play FROM play_events GROUP BY track_id ORDER BY last_play DESC LIMIT ?",
            arrayOf(limit.toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                ids += cursor.getLong(0)
            }
        }
        return ids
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

    fun renamePlaylist(playlistId: Long, newName: String) {
        val clean = newName.trim()
        if (clean.isEmpty()) return
        val cv = ContentValues().apply { put("name", clean) }
        writableDatabase.update("playlists", cv, "id = ?", arrayOf(playlistId.toString()))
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

    fun recordPlay(track: Track, listenedMs: Long = track.durationMs) {
        val safeListenedMs = listenedMs.coerceAtLeast(0L)
        if (safeListenedMs < com.prathyushin.musicgallery.playback.ListeningTimeTracker.MIN_LOGGABLE_MS) {
            return
        }
        val nowMs = System.currentTimeMillis()
        val resolvedSource = track.resolvedSource()
        val stableKey = track.resolvedStableKey()
        val values = ContentValues().apply {
            put("track_id", track.id)
            put("artist", track.artist)
            put("duration_ms", safeListenedMs)
            put("played_at", nowMs)
            put("source_type", resolvedSource.sourceType)
            put("stable_track_key", stableKey)
        }
        writableDatabase.insert("play_events", null, values)
        upsertNormalizedTrackLink(track, nowMs)
        if (LibraryAudioFilter.isStreamTrack(track.id, track.contentUri)) {
            val streamCv = ContentValues().apply {
                put("track_id", track.id)
                put("title", track.title.ifBlank { "Online Track" })
                put("artist", track.artist.ifBlank { "Online Radio" })
                put("album", track.album.ifBlank { "Online Stream" })
                put("duration_ms", track.durationMs.coerceAtLeast(0L))
                put("artwork_uri", track.artworkUri)
                put("content_uri", track.contentUri)
                put("last_played_at", nowMs)
            }
            writableDatabase.insertWithOnConflict(
                "stream_track_history",
                null,
                streamCv,
                SQLiteDatabase.CONFLICT_REPLACE
            )
        }
    }

    data class PlayEventRow(
        val trackId: Long,
        val artist: String,
        val durationMs: Long,
        val playedAt: Long
    )

    fun getPlayEventsInRange(startMs: Long, endMs: Long): List<PlayEventRow> {
        val rows = mutableListOf<PlayEventRow>()
        readableDatabase.rawQuery(
            "SELECT track_id, artist, duration_ms, played_at FROM play_events WHERE played_at >= ? AND played_at < ? ORDER BY played_at ASC",
            arrayOf(startMs.toString(), endMs.toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                rows += PlayEventRow(
                    trackId = cursor.getLong(0),
                    artist = cursor.getString(1),
                    durationMs = cursor.getLong(2),
                    playedAt = cursor.getLong(3)
                )
            }
        }
        return rows
    }

    fun getWeeklyStats(tracksById: Map<Long, Track>): ListeningStats {
        val weekAgo = System.currentTimeMillis() - SEVEN_DAYS_MS
        val db = readableDatabase
        var totalDurationMs = 0L
        var tracksPlayed = 0
        val artistCounts = linkedMapOf<String, Int>()
        val trackCounts = linkedMapOf<Long, Int>()

        // Aggregate periodic listening chunks (e.g., 10s UI flushes) into logical listening
        // sessions per track (5-minute inactivity boundary) before applying MIN_PLAY_COUNT_MS.
        val sessionGapMs = 5L * 60_000L
        var curTrackId: Long? = null
        var curArtist = ""
        var curSessionDurationMs = 0L
        var curLastPlayedAt = 0L

        fun commitLogicalSession() {
            val tid = curTrackId ?: return
            if (curSessionDurationMs >= com.prathyushin.musicgallery.playback.ListeningTimeTracker.MIN_PLAY_COUNT_MS) {
                tracksPlayed++
                if (curArtist.isNotBlank() && curArtist != "Unknown artist") {
                    artistCounts[curArtist] = (artistCounts[curArtist] ?: 0) + 1
                }
                trackCounts[tid] = (trackCounts[tid] ?: 0) + 1
            }
        }

        db.rawQuery(
            "SELECT track_id, artist, duration_ms, played_at FROM play_events WHERE played_at >= ? ORDER BY track_id ASC, played_at ASC",
            arrayOf(weekAgo.toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val trackId = cursor.getLong(0)
                val artist = cursor.getString(1)
                val duration = cursor.getLong(2).coerceAtLeast(0L)
                val playedAt = cursor.getLong(3)
                totalDurationMs += duration

                val sameSession = (curTrackId == trackId) && (playedAt - curLastPlayedAt in 0L..sessionGapMs)
                if (sameSession) {
                    curSessionDurationMs += duration
                    curLastPlayedAt = playedAt
                    if (curArtist.isBlank() && artist.isNotBlank()) curArtist = artist
                } else {
                    commitLogicalSession()
                    curTrackId = trackId
                    curArtist = artist
                    curSessionDurationMs = duration
                    curLastPlayedAt = playedAt
                }
            }
        }
        commitLogicalSession()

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


    fun getAllFavoriteEntries(): List<Pair<Long, Long>> {
        val list = mutableListOf<Pair<Long, Long>>()
        readableDatabase.rawQuery("SELECT track_id, added_at FROM favorites ORDER BY added_at ASC", null).use { cursor ->
            while (cursor.moveToNext()) {
                list += cursor.getLong(0) to cursor.getLong(1)
            }
        }
        return list
    }

    data class ArtistListeningStats(
        val artistName: String,
        val totalPlays: Int,
        val totalListenedMs: Long,
        val lastPlayedAtMs: Long?,
        val playCountByTrackId: Map<Long, Int>
    )

    fun getArtistListeningStats(artistName: String): ArtistListeningStats {
        val clean = artistName.trim()
        if (clean.isBlank()) {
            return ArtistListeningStats(artistName, 0, 0L, null, emptyMap())
        }
        var totalPlays = 0
        var totalMs = 0L
        var lastPlayed: Long? = null
        val trackCounts = mutableMapOf<Long, Int>()
        runCatching {
            readableDatabase.rawQuery(
                "SELECT track_id, duration_ms, played_at FROM play_events WHERE LOWER(artist) = LOWER(?) ORDER BY played_at DESC",
                arrayOf(clean)
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    val tid = cursor.getLong(0)
                    val dur = cursor.getLong(1).coerceAtLeast(0L)
                    val ts = cursor.getLong(2)
                    totalPlays++
                    totalMs += dur
                    if (lastPlayed == null || ts > lastPlayed!!) lastPlayed = ts
                    trackCounts[tid] = (trackCounts[tid] ?: 0) + 1
                }
            }
        }
        return ArtistListeningStats(
            artistName = clean,
            totalPlays = totalPlays,
            totalListenedMs = totalMs,
            lastPlayedAtMs = lastPlayed,
            playCountByTrackId = trackCounts
        )
    }

    fun getAllPlayEvents(): List<PlayEventRow> {
        val rows = mutableListOf<PlayEventRow>()
        readableDatabase.rawQuery(
            "SELECT track_id, artist, duration_ms, played_at FROM play_events ORDER BY played_at ASC",
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                rows += PlayEventRow(
                    trackId = cursor.getLong(0),
                    artist = cursor.getString(1),
                    durationMs = cursor.getLong(2),
                    playedAt = cursor.getLong(3)
                )
            }
        }
        return rows
    }

    fun restoreFromBackup(
        favorites: List<Pair<Long, Long>>,
        playlists: List<Playlist>,
        overrides: List<TrackOverride>,
        playEvents: List<PlayEventRow>
    ) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            favorites.forEach { (trackId, addedAt) ->
                val cv = ContentValues().apply {
                    put("track_id", trackId)
                    put("added_at", addedAt)
                }
                db.insertWithOnConflict("favorites", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            }

            overrides.forEach { ov ->
                val cv = ContentValues().apply {
                    put("track_id", ov.trackId)
                    put("title", ov.title)
                    put("artist", ov.artist)
                    put("album", ov.album)
                    put("year", ov.year)
                }
                db.insertWithOnConflict("track_overrides", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            }

            val existingPlaylists = mutableMapOf<String, Long>()
            db.rawQuery("SELECT id, name FROM playlists", null).use { c ->
                while (c.moveToNext()) {
                    existingPlaylists[c.getString(1).lowercase()] = c.getLong(0)
                }
            }

            playlists.forEach { pl ->
                val cleanName = pl.name.trim()
                if (cleanName.isNotEmpty()) {
                    val targetId = existingPlaylists[cleanName.lowercase()] ?: run {
                        val cv = ContentValues().apply {
                            put("name", cleanName)
                            put("created_at", pl.createdAt)
                        }
                        val inserted = db.insert("playlists", null, cv)
                        existingPlaylists[cleanName.lowercase()] = inserted
                        inserted
                    }
                    if (targetId > 0L) {
                        pl.trackIds.forEachIndexed { idx, tid ->
                            val cv = ContentValues().apply {
                                put("playlist_id", targetId)
                                put("track_id", tid)
                                put("position", idx)
                            }
                            db.insertWithOnConflict("playlist_tracks", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
                        }
                    }
                }
            }

            val existingPlayKeys = HashSet<String>()
            db.rawQuery("SELECT track_id, played_at FROM play_events", null).use { c ->
                while (c.moveToNext()) {
                    existingPlayKeys.add("${c.getLong(0)}:${c.getLong(1)}")
                }
            }
            playEvents.forEach { ev ->
                val key = "${ev.trackId}:${ev.playedAt}"
                if (existingPlayKeys.add(key)) {
                    val cv = ContentValues().apply {
                        put("track_id", ev.trackId)
                        put("artist", ev.artist)
                        put("duration_ms", ev.durationMs.coerceAtLeast(0L))
                        put("played_at", ev.playedAt)
                    }
                    db.insert("play_events", null, cv)
                }
            }

            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    data class ScrobbleOutboxItem(
        val id: Long,
        val provider: String,
        val remoteItemId: String,
        val title: String,
        val artist: String,
        val album: String,
        val durationMs: Long,
        val playedAtEpochSec: Long
    )

    fun upsertNormalizedTrackLink(track: Track, nowMs: Long = System.currentTimeMillis()) {
        val normKey = track.normalizedMatchKey()
        if (normKey.isBlank() || normKey.startsWith("|")) return
        val cv = ContentValues().apply {
            put("norm_key", normKey)
            put("stable_track_key", track.resolvedStableKey())
            put("track_id", track.id)
            put("source_type", track.resolvedSource().sourceType)
            put("updated_at", nowMs)
        }
        writableDatabase.insertWithOnConflict("normalized_track_links", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun findLinkedTrackId(track: Track): Long? {
        val normKey = track.normalizedMatchKey()
        if (normKey.isBlank() || normKey.startsWith("|")) return null
        readableDatabase.rawQuery(
            "SELECT track_id FROM normalized_track_links WHERE norm_key = ? LIMIT 1",
            arrayOf(normKey)
        ).use { c ->
            return if (c.moveToFirst()) c.getLong(0) else null
        }
    }

    fun enqueueScrobbleOutbox(
        provider: String,
        remoteItemId: String,
        title: String,
        artist: String,
        album: String,
        durationMs: Long,
        playedAtEpochSec: Long = System.currentTimeMillis() / 1000L
    ): Long {
        val cv = ContentValues().apply {
            put("provider", provider.trim().lowercase())
            put("remote_item_id", remoteItemId.trim())
            put("title", title)
            put("artist", artist)
            put("album", album)
            put("duration_ms", durationMs.coerceAtLeast(0L))
            put("played_at_epoch_sec", playedAtEpochSec)
            put("synced", 0)
        }
        return writableDatabase.insert("scrobble_outbox", null, cv)
    }

    fun getPendingScrobbleOutbox(provider: String? = null, limit: Int = 50): List<ScrobbleOutboxItem> {
        val out = mutableListOf<ScrobbleOutboxItem>()
        val sql = if (provider.isNullOrBlank()) {
            "SELECT id, provider, remote_item_id, title, artist, album, duration_ms, played_at_epoch_sec FROM scrobble_outbox WHERE synced = 0 ORDER BY played_at_epoch_sec ASC LIMIT ?"
        } else {
            "SELECT id, provider, remote_item_id, title, artist, album, duration_ms, played_at_epoch_sec FROM scrobble_outbox WHERE synced = 0 AND provider = ? ORDER BY played_at_epoch_sec ASC LIMIT ?"
        }
        val args = if (provider.isNullOrBlank()) {
            arrayOf(limit.toString())
        } else {
            arrayOf(provider.trim().lowercase(), limit.toString())
        }
        readableDatabase.rawQuery(sql, args).use { c ->
            while (c.moveToNext()) {
                out += ScrobbleOutboxItem(
                    id = c.getLong(0),
                    provider = c.getString(1),
                    remoteItemId = c.getString(2),
                    title = c.getString(3),
                    artist = c.getString(4),
                    album = c.getString(5),
                    durationMs = c.getLong(6),
                    playedAtEpochSec = c.getLong(7)
                )
            }
        }
        return out
    }

    fun markScrobbleOutboxSynced(ids: List<Long>) {
        if (ids.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            val cv = ContentValues().apply { put("synced", 1) }
            ids.forEach { id ->
                db.update("scrobble_outbox", cv, "id = ?", arrayOf(id.toString()))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun countPlayEventsBySourceType(): Map<String, Int> {
        val out = linkedMapOf<String, Int>()
        readableDatabase.rawQuery(
            "SELECT source_type, COUNT(*) FROM play_events GROUP BY source_type",
            null
        ).use { c ->
            while (c.moveToNext()) {
                out[c.getString(0) ?: "LOCAL"] = c.getInt(1)
            }
        }
        return out
    }

    companion object {
        private const val DB_NAME = "musicgallery.db"
        private const val DB_VERSION = 6
        private const val SEVEN_DAYS_MS = 7L * 24L * 60L * 60L * 1000L
    }
}
