package com.prathyushin.musicgallery.radio

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.prathyushin.musicgallery.recommendation.intelligence.AcousticDspFeatures
import com.prathyushin.musicgallery.recommendation.intelligence.AudioEmbeddingEngine
import com.prathyushin.musicgallery.data.BalancedScorecardSnapshot
import com.prathyushin.musicgallery.data.DiurnalVibeSlot
import com.prathyushin.musicgallery.data.MoodCheckRating
import java.nio.ByteBuffer
import java.nio.ByteOrder

enum class RadioEventType(val wireName: String) {
    COMPLETE("complete"),
    EARLY_SKIP("early_skip"),
    QUEUE_ADD("queue_add"),
    REPEAT("repeat"),
    PARTIAL("partial");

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

class SmartQueueDatabase(context: Context) : SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

    init {
        runCatching { setWriteAheadLoggingEnabled(true) }
    }

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        runCatching { db.setForeignKeyConstraintsEnabled(true) }
    }

    override fun onDowngrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Never crash if a debug/test build downgrades schema version
        createV3ArchitectureTables(db)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(DDL_TRACKS)
        db.execSQL(DDL_PLAYBACK_EVENTS)
        db.execSQL(DDL_PLAYBACK_EVENTS_INDEX)
        db.execSQL(DDL_EMBEDDINGS)
        db.execSQL(DDL_TRACK_FEATURES)
        db.execSQL(DDL_RECOMMENDATION_IMPRESSIONS)
        db.execSQL(DDL_RECOMMENDATION_IMPRESSIONS_INDEX)
        createV3ArchitectureTables(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL(DDL_TRACK_FEATURES)
            db.execSQL(DDL_RECOMMENDATION_IMPRESSIONS)
            db.execSQL(DDL_RECOMMENDATION_IMPRESSIONS_INDEX)
        }
        if (oldVersion < 3) {
            createV3ArchitectureTables(db)
        }
    }

    private fun createV3ArchitectureTables(db: SQLiteDatabase) {
        db.execSQL(DDL_TELEMETRY_EVENTS)
        db.execSQL(DDL_TELEMETRY_TRACK_TIME_INDEX)
        db.execSQL(DDL_TELEMETRY_SESSION_INDEX)
        db.execSQL(DDL_TRACK_EMBEDDINGS_INT8)
        db.execSQL(DDL_BANDIT_ARM_STATE)
        db.execSQL(DDL_TRACK_FRESHNESS)
        db.execSQL(DDL_TRACK_COOCCURRENCE)
        db.execSQL(DDL_DIURNAL_VIBE_SLOTS)
        db.execSQL(DDL_MOOD_CHECK_FEEDBACK)
    }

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

    fun upsertTrackFeatures(trackId: Long, features: AcousticDspFeatures) {
        val values = ContentValues().apply {
            put("track_id", trackId)
            put("preprocessing_version", features.preprocessingVersion)
            put("confidence", features.extractionConfidence)
            put("rms_db", features.rmsDb)
            put("energy_proxy", features.energyProxy)
            features.dynamicRangeDb?.let { put("dynamic_range_db", it) } ?: putNull("dynamic_range_db")
            features.onsetRate?.let { put("onset_rate", it) } ?: putNull("onset_rate")
            features.beatRegularity?.let { put("beat_regularity", it) } ?: putNull("beat_regularity")
            features.spectralCentroidProxy?.let { put("spectral_centroid", it) } ?: putNull("spectral_centroid")
            features.lowBandRatio?.let { put("low_band", it) } ?: putNull("low_band")
            features.midBandRatio?.let { put("mid_band", it) } ?: putNull("mid_band")
            features.highBandRatio?.let { put("high_band", it) } ?: putNull("high_band")
            features.segmentContrast?.let { put("segment_contrast", it) } ?: putNull("segment_contrast")
            put("extracted_at", features.extractedAtMs)
        }
        writableDatabase.insertWithOnConflict("track_features", null, values, SQLiteDatabase.CONFLICT_REPLACE)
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

    fun getTracksNeedingEmbeddingUpgrade(
        modelVersion: Int = AudioEmbeddingEngine.MODEL_VERSION,
        limit: Int = 20
    ): List<IndexedTrack> {
        val result = mutableListOf<IndexedTrack>()
        readableDatabase.rawQuery(
            """
            SELECT t.id, t.content_key, t.media_store_id, t.duration_ms, t.artist_norm,
                   t.album_norm, t.rms_db, t.energy_proxy, t.indexed_at
            FROM tracks t
            LEFT JOIN embeddings e ON e.track_id = t.id AND e.model_version = ?
            WHERE t.duration_ms >= 15000 AND (t.indexed_at IS NULL OR e.track_id IS NULL)
            LIMIT ?
            """.trimIndent(),
            arrayOf(modelVersion.toString(), limit.toString())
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

    fun recordRecommendationImpressions(
        trackIds: List<Long>,
        surface: String,
        modelVersion: Int = AudioEmbeddingEngine.MODEL_VERSION,
        ts: Long = System.currentTimeMillis()
    ) {
        if (trackIds.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            trackIds.forEachIndexed { idx, trackId ->
                val values = ContentValues().apply {
                    put("track_id", trackId)
                    put("surface", surface)
                    put("position", idx)
                    put("model_version", modelVersion)
                    put("ts", ts)
                }
                db.insert("recommendation_impressions", null, values)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun getImpressionsCount(): Int {
        readableDatabase.rawQuery("SELECT COUNT(*) FROM recommendation_impressions", null).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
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

    /**
     * Returns embeddings from a single consistent model version (never mixing incompatible versions).
     * Prefers [AudioEmbeddingEngine.MODEL_VERSION] and only falls back to version 1 if v2 is empty.
     */
    fun getActiveEmbeddings(): Pair<Int, Map<Long, FloatArray>> {
        val current = getEmbeddings(AudioEmbeddingEngine.MODEL_VERSION)
        if (current.isNotEmpty()) return AudioEmbeddingEngine.MODEL_VERSION to current
        val legacy = getEmbeddings(1)
        return if (legacy.isNotEmpty()) 1 to legacy else AudioEmbeddingEngine.MODEL_VERSION to emptyMap()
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

    // ── Phase 1–4 Architecture Persistence (v3) ──────────────────────────────

    fun recordTelemetryEvent(
        sessionId: String,
        trackId: String,
        sourceType: Int,
        startedAtMs: Long,
        listenDurationMs: Long,
        trackDurationMs: Long,
        skipLatencyMs: Long?,
        seekBackCount: Int,
        immediateReplay: Int,
        queuedNext: Boolean,
        explicitLike: Int,
        prevTrackCompleted: Boolean,
        armId: Int,
        contextVec: FloatArray,
        computedReward: Float,
        excludedFromTaste: Boolean
    ): Long {
        val values = ContentValues().apply {
            put("session_id", sessionId)
            put("track_id", trackId)
            put("source_type", sourceType)
            put("started_at_ms", startedAtMs)
            put("listen_duration_ms", listenDurationMs.coerceAtLeast(0L))
            put("track_duration_ms", trackDurationMs.coerceAtLeast(0L))
            if (skipLatencyMs != null) put("skip_latency_ms", skipLatencyMs) else putNull("skip_latency_ms")
            put("seek_back_count", seekBackCount.coerceAtLeast(0))
            put("immediate_replay", immediateReplay.coerceAtLeast(0))
            put("queued_next", if (queuedNext) 1 else 0)
            put("explicit_like", explicitLike.coerceIn(-1, 1))
            put("prev_track_completed", if (prevTrackCompleted) 1 else 0)
            put("arm_id", armId)
            put("context_blob", OnDeviceLinUcbBandit.floatsToBytes(contextVec))
            put("computed_reward", computedReward.toDouble())
            put("excluded_from_taste", if (excludedFromTaste) 1 else 0)
        }
        return writableDatabase.insert("telemetry_events", null, values)
    }

    fun upsertQuantizedTrackEmbedding(
        trackId: String,
        audioVec: QuantizedInt8Vector?,
        collabVec: QuantizedInt8Vector? = null,
        bpm: Float? = null,
        energyRms: Float? = null,
        spectralCentroid: Float? = null,
        keyCamelot: Int? = null,
        hookStartMs: Long = 0L,
        updatedAtMs: Long = System.currentTimeMillis()
    ) {
        val values = ContentValues().apply {
            put("track_id", trackId)
            if (audioVec != null) {
                put("audio_vec_int8", audioVec.data)
                put("audio_scale", audioVec.scale.toDouble())
            }
            if (collabVec != null) {
                put("collab_vec_int8", collabVec.data)
                put("collab_scale", collabVec.scale.toDouble())
            }
            bpm?.let { put("bpm", it.toDouble()) }
            energyRms?.let { put("energy_rms", it.toDouble()) }
            spectralCentroid?.let { put("spectral_centroid", it.toDouble()) }
            keyCamelot?.let { put("key_camelot", it) }
            put("hook_start_ms", hookStartMs.coerceAtLeast(0L))
            put("updated_at_ms", updatedAtMs)
        }
        writableDatabase.insertWithOnConflict("track_embeddings", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun getHookStartMs(trackId: String): Long {
        readableDatabase.rawQuery(
            "SELECT hook_start_ms FROM track_embeddings WHERE track_id = ? LIMIT 1",
            arrayOf(trackId)
        ).use { c ->
            return if (c.moveToFirst()) c.getLong(0) else 0L
        }
    }

    fun saveBanditSnapshots(snapshots: List<BanditArmSnapshot>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            for (s in snapshots) {
                val values = ContentValues().apply {
                    put("arm_id", s.armId)
                    put("arm_name", s.armName)
                    put("a_inv_blob", s.aInvBlob)
                    put("b_vec_blob", s.bVecBlob)
                    put("pull_count", s.pullCount)
                    put("reward_sum", s.rewardSum)
                    put("updated_at_ms", s.updatedAtMs)
                }
                db.insertWithOnConflict("bandit_arm_state", null, values, SQLiteDatabase.CONFLICT_REPLACE)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun loadBanditSnapshots(): List<BanditArmSnapshot> {
        val out = mutableListOf<BanditArmSnapshot>()
        readableDatabase.rawQuery(
            "SELECT arm_id, arm_name, a_inv_blob, b_vec_blob, pull_count, reward_sum, updated_at_ms FROM bandit_arm_state ORDER BY arm_id ASC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                out += BanditArmSnapshot(
                    armId = c.getInt(0),
                    armName = c.getString(1),
                    aInvBlob = c.getBlob(2),
                    bVecBlob = c.getBlob(3),
                    pullCount = c.getInt(4),
                    rewardSum = c.getDouble(5),
                    updatedAtMs = c.getLong(6)
                )
            }
        }
        return out
    }

    fun updateTrackFreshness(
        trackId: String,
        artistKey: String,
        playedAtMs: Long,
        computedReward: Float,
        excludedFromTaste: Boolean
    ) {
        val db = writableDatabase
        var prevCount7 = 0
        var prevCount30 = 0
        var prevEma = 0.0
        var prevSnoozed = 0L
        var prevExcluded = if (excludedFromTaste) 1 else 0
        db.rawQuery(
            "SELECT play_count_7d, play_count_30d, snoozed_until_ms, taste_excluded, user_affinity_ema FROM track_freshness WHERE track_id = ? LIMIT 1",
            arrayOf(trackId)
        ).use { c ->
            if (c.moveToFirst()) {
                prevCount7 = c.getInt(0)
                prevCount30 = c.getInt(1)
                prevSnoozed = c.getLong(2)
                prevExcluded = if (excludedFromTaste) 1 else c.getInt(3)
                prevEma = c.getDouble(4)
            }
        }
        val nextEma = if (prevExcluded == 1) prevEma else (0.75 * prevEma + 0.25 * computedReward)
        val values = ContentValues().apply {
            put("track_id", trackId)
            put("artist_key", normalizeText(artistKey))
            put("last_played_ms", playedAtMs)
            put("play_count_7d", prevCount7 + 1)
            put("play_count_30d", prevCount30 + 1)
            put("snoozed_until_ms", prevSnoozed)
            put("taste_excluded", prevExcluded)
            put("user_affinity_ema", nextEma)
        }
        db.insertWithOnConflict("track_freshness", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun snoozeTrackFor30Days(trackId: String, artistKey: String, nowMs: Long = System.currentTimeMillis()) {
        val untilMs = nowMs + 30L * 24L * 60L * 60L * 1000L
        val db = writableDatabase
        val values = ContentValues().apply {
            put("track_id", trackId)
            put("artist_key", normalizeText(artistKey))
            put("last_played_ms", nowMs)
            put("snoozed_until_ms", untilMs)
        }
        val updated = db.update("track_freshness", ContentValues().apply { put("snoozed_until_ms", untilMs) }, "track_id = ?", arrayOf(trackId))
        if (updated == 0) {
            db.insertWithOnConflict("track_freshness", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        }
    }

    fun setTrackTasteExcluded(trackId: String, artistKey: String, excluded: Boolean, nowMs: Long = System.currentTimeMillis()) {
        val flag = if (excluded) 1 else 0
        val db = writableDatabase
        val updated = db.update("track_freshness", ContentValues().apply { put("taste_excluded", flag) }, "track_id = ?", arrayOf(trackId))
        if (updated == 0) {
            val values = ContentValues().apply {
                put("track_id", trackId)
                put("artist_key", normalizeText(artistKey))
                put("last_played_ms", nowMs)
                put("taste_excluded", flag)
            }
            db.insertWithOnConflict("track_freshness", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        }
    }

    fun getLastPlayedByTrackId(): Map<String, Long> {
        val map = mutableMapOf<String, Long>()
        readableDatabase.rawQuery("SELECT track_id, last_played_ms FROM track_freshness", null).use { c ->
            while (c.moveToNext()) {
                map[c.getString(0)] = c.getLong(1)
            }
        }
        return map
    }

    fun recordCooccurrenceTransition(srcTrackId: String, dstTrackId: String, deltaWeight: Float, nowMs: Long = System.currentTimeMillis()) {
        if (srcTrackId == dstTrackId || srcTrackId.isBlank() || dstTrackId.isBlank()) return
        val db = writableDatabase
        var existing = 0.0
        db.rawQuery(
            "SELECT weight FROM track_cooccurrence WHERE src_track_id = ? AND dst_track_id = ? LIMIT 1",
            arrayOf(srcTrackId, dstTrackId)
        ).use { c ->
            if (c.moveToFirst()) existing = c.getDouble(0)
        }
        val nextWeight = (existing * 0.92 + deltaWeight).coerceIn(0.0, 20.0)
        val values = ContentValues().apply {
            put("src_track_id", srcTrackId)
            put("dst_track_id", dstTrackId)
            put("weight", nextWeight)
            put("last_updated_ms", nowMs)
        }
        db.insertWithOnConflict("track_cooccurrence", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun upsertDiurnalVibeSlot(slot: DiurnalVibeSlot) {
        val values = ContentValues().apply {
            put("slot_id", slot.slotId.coerceIn(0, 41))
            put("centroid_vec_int8", slot.centroidVecInt8)
            put("centroid_scale", slot.centroidScale.toDouble())
            put("top_genres_json", slot.topGenresJson)
            put("generated_title", slot.generatedTitle)
            put("updated_at_ms", slot.updatedAtMs)
        }
        writableDatabase.insertWithOnConflict("diurnal_vibe_slots", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun getDiurnalVibeSlot(slotId: Int): DiurnalVibeSlot? {
        readableDatabase.rawQuery(
            "SELECT slot_id, centroid_vec_int8, centroid_scale, top_genres_json, generated_title, updated_at_ms FROM diurnal_vibe_slots WHERE slot_id = ? LIMIT 1",
            arrayOf(slotId.coerceIn(0, 41).toString())
        ).use { c ->
            if (!c.moveToFirst()) return null
            return DiurnalVibeSlot(
                slotId = c.getInt(0),
                centroidVecInt8 = c.getBlob(1),
                centroidScale = c.getFloat(2),
                topGenresJson = c.getString(3),
                generatedTitle = c.getString(4),
                updatedAtMs = c.getLong(5)
            )
        }
    }

    /**
     * Flushes SQLite WAL frames into the main database file before raw DB backup or diagnostics.
     */
    fun checkpointWalTruncate() {
        runCatching {
            writableDatabase.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { it.moveToFirst() }
        }
    }

    /**
     * Prunes raw telemetry rows older than [retentionDays] while preserving bandit state & freshness.
     */
    fun pruneOldTelemetryEvents(retentionDays: Int = 120, nowMs: Long = System.currentTimeMillis()): Int {
        val cutoff = nowMs - retentionDays.coerceAtLeast(30) * 24L * 60L * 60L * 1000L
        return writableDatabase.delete("telemetry_events", "started_at_ms < ?", arrayOf(cutoff.toString()))
    }

    fun recordMoodCheckFeedback(rating: MoodCheckRating, sessionCount: Int, nowMs: Long = System.currentTimeMillis()) {
        val values = ContentValues().apply {
            put("rating", rating.wireName)
            put("session_count", sessionCount)
            put("ts", nowMs)
        }
        writableDatabase.insert("mood_check_feedback", null, values)
    }

    fun computeBalancedScorecard(
        armSelectionEntropyBits: Double,
        medianTimeToFirstFrameMs: Long = 85L,
        widgetOrDaylistShare: Double = 0.0
    ): BalancedScorecardSnapshot {
        var totalEvents = 0
        var earlySkips = 0
        var completed = 0
        readableDatabase.rawQuery(
            "SELECT listen_duration_ms, track_duration_ms, skip_latency_ms FROM telemetry_events",
            null
        ).use { c ->
            while (c.moveToNext()) {
                totalEvents++
                val listenMs = c.getLong(0)
                val durMs = c.getLong(1)
                val skipLat = if (c.isNull(2)) null else c.getLong(2)
                if (skipLat != null && skipLat < 10_000L) earlySkips++
                if (durMs > 0L && listenMs >= (durMs * 0.75).toLong()) completed++
            }
        }
        var totalMood = 0
        var positiveMood = 0
        readableDatabase.rawQuery("SELECT rating FROM mood_check_feedback", null).use { c ->
            while (c.moveToNext()) {
                totalMood++
                if (c.getString(0) == MoodCheckRating.YES.wireName) positiveMood++
            }
        }
        var totalFreshness = 0
        var snoozedOrExcluded = 0
        val now = System.currentTimeMillis()
        readableDatabase.rawQuery("SELECT snoozed_until_ms, taste_excluded FROM track_freshness", null).use { c ->
            while (c.moveToNext()) {
                totalFreshness++
                if (c.getLong(0) > now || c.getInt(1) == 1) snoozedOrExcluded++
            }
        }
        return BalancedScorecardSnapshot(
            earlySkipRateUnder10s = if (totalEvents > 0) earlySkips.toDouble() / totalEvents else 0.0,
            sessionCompletionRate = if (totalEvents > 0) completed.toDouble() / totalEvents else 0.0,
            armSelectionEntropyBits = armSelectionEntropyBits,
            medianTimeToFirstFrameMs = medianTimeToFirstFrameMs,
            moodMatchPositiveRate = if (totalMood > 0) positiveMood.toDouble() / totalMood else 1.0,
            snoozeOrExcludeRate = if (totalFreshness > 0) snoozedOrExcluded.toDouble() / totalFreshness else 0.0,
            widgetOrDaylistShare = widgetOrDaylistShare
        )
    }

    companion object {
        private const val DB_NAME = "smart_queue.db"
        private const val DB_VERSION = 3

        @Volatile
        private var sharedInstance: SmartQueueDatabase? = null

        fun getInstance(context: Context): SmartQueueDatabase {
            return sharedInstance ?: synchronized(this) {
                sharedInstance ?: SmartQueueDatabase(context.applicationContext).also { sharedInstance = it }
            }
        }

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

        const val DDL_TRACK_FEATURES = """
            CREATE TABLE IF NOT EXISTS track_features (
                track_id INTEGER PRIMARY KEY,
                preprocessing_version INTEGER NOT NULL,
                confidence REAL NOT NULL,
                rms_db REAL NOT NULL,
                energy_proxy REAL NOT NULL,
                dynamic_range_db REAL,
                onset_rate REAL,
                beat_regularity REAL,
                spectral_centroid REAL,
                low_band REAL,
                mid_band REAL,
                high_band REAL,
                segment_contrast REAL,
                extracted_at INTEGER NOT NULL,
                FOREIGN KEY(track_id) REFERENCES tracks(id) ON DELETE CASCADE
            )
        """

        const val DDL_RECOMMENDATION_IMPRESSIONS = """
            CREATE TABLE IF NOT EXISTS recommendation_impressions (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                track_id INTEGER NOT NULL,
                surface TEXT NOT NULL,
                position INTEGER NOT NULL,
                model_version INTEGER NOT NULL,
                ts INTEGER NOT NULL,
                FOREIGN KEY(track_id) REFERENCES tracks(id) ON DELETE CASCADE
            )
        """

        const val DDL_RECOMMENDATION_IMPRESSIONS_INDEX =
            "CREATE INDEX IF NOT EXISTS idx_rec_impressions_ts ON recommendation_impressions(surface, ts DESC)"

        const val DDL_TELEMETRY_EVENTS = """
            CREATE TABLE IF NOT EXISTS telemetry_events (
                event_id INTEGER PRIMARY KEY AUTOINCREMENT,
                session_id TEXT NOT NULL,
                track_id TEXT NOT NULL,
                source_type INTEGER NOT NULL,
                started_at_ms INTEGER NOT NULL,
                listen_duration_ms INTEGER NOT NULL,
                track_duration_ms INTEGER NOT NULL,
                skip_latency_ms INTEGER,
                seek_back_count INTEGER DEFAULT 0,
                immediate_replay INTEGER DEFAULT 0,
                queued_next INTEGER DEFAULT 0,
                explicit_like INTEGER DEFAULT 0,
                prev_track_completed INTEGER NOT NULL,
                arm_id INTEGER NOT NULL,
                context_blob BLOB NOT NULL,
                computed_reward REAL NOT NULL,
                excluded_from_taste INTEGER DEFAULT 0
            )
        """

        const val DDL_TELEMETRY_TRACK_TIME_INDEX =
            "CREATE INDEX IF NOT EXISTS idx_telemetry_track_time ON telemetry_events(track_id, started_at_ms DESC)"

        const val DDL_TELEMETRY_SESSION_INDEX =
            "CREATE INDEX IF NOT EXISTS idx_telemetry_session ON telemetry_events(session_id, started_at_ms ASC)"

        const val DDL_TRACK_EMBEDDINGS_INT8 = """
            CREATE TABLE IF NOT EXISTS track_embeddings (
                track_id TEXT PRIMARY KEY,
                audio_vec_int8 BLOB,
                audio_scale REAL,
                collab_vec_int8 BLOB,
                collab_scale REAL,
                bpm REAL,
                energy_rms REAL,
                spectral_centroid REAL,
                key_camelot INTEGER,
                hook_start_ms INTEGER DEFAULT 0,
                updated_at_ms INTEGER NOT NULL
            )
        """

        const val DDL_BANDIT_ARM_STATE = """
            CREATE TABLE IF NOT EXISTS bandit_arm_state (
                arm_id INTEGER PRIMARY KEY,
                arm_name TEXT NOT NULL,
                a_inv_blob BLOB NOT NULL,
                b_vec_blob BLOB NOT NULL,
                pull_count INTEGER DEFAULT 0,
                reward_sum REAL DEFAULT 0.0,
                updated_at_ms INTEGER NOT NULL
            )
        """

        const val DDL_TRACK_FRESHNESS = """
            CREATE TABLE IF NOT EXISTS track_freshness (
                track_id TEXT PRIMARY KEY,
                artist_key TEXT NOT NULL,
                last_played_ms INTEGER NOT NULL,
                play_count_7d INTEGER DEFAULT 0,
                play_count_30d INTEGER DEFAULT 0,
                snoozed_until_ms INTEGER DEFAULT 0,
                taste_excluded INTEGER DEFAULT 0,
                user_affinity_ema REAL DEFAULT 0.0
            )
        """

        const val DDL_TRACK_COOCCURRENCE = """
            CREATE TABLE IF NOT EXISTS track_cooccurrence (
                src_track_id TEXT NOT NULL,
                dst_track_id TEXT NOT NULL,
                weight REAL NOT NULL,
                last_updated_ms INTEGER NOT NULL,
                PRIMARY KEY (src_track_id, dst_track_id)
            )
        """

        const val DDL_DIURNAL_VIBE_SLOTS = """
            CREATE TABLE IF NOT EXISTS diurnal_vibe_slots (
                slot_id INTEGER PRIMARY KEY,
                centroid_vec_int8 BLOB NOT NULL,
                centroid_scale REAL NOT NULL,
                top_genres_json TEXT NOT NULL,
                generated_title TEXT NOT NULL,
                updated_at_ms INTEGER NOT NULL
            )
        """

        const val DDL_MOOD_CHECK_FEEDBACK = """
            CREATE TABLE IF NOT EXISTS mood_check_feedback (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                rating TEXT NOT NULL,
                session_count INTEGER NOT NULL,
                ts INTEGER NOT NULL
            )
        """

        fun normalizeText(raw: String): String {
            return raw.trim().lowercase().replace(Regex("\\s+"), " ")
        }
    }
}
