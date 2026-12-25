package com.prathyushin.musicgallery.recommendation.ondevice

import android.database.sqlite.SQLiteDatabase

data class TrackSignal(
    val trackId: String,
    val plays: Int,
    val rewardSum: Double,
    val earlySkips: Int,
    val replays: Int,
    val lastPlayed: Long
)

data class PlayEvent(
    val trackId: String,
    val ts: Long,
    val completion: Float,
    val earlySkip: Boolean,
    val replay: Boolean,
    val slot: String,
    val features: List<String>,
    val prevTrackId: String?,
    val isRemote: Boolean = false,
    val listenedMs: Long = 0L
)

/**
 * Data access layer for on-device recommendation signals.
 * Uses INSERT OR IGNORE + UPDATE so it works cleanly on Android API 28+ (minSdk = 28)
 * without requiring SQLite 3.24+ ON CONFLICT DO UPDATE syntax.
 */
class RecoDao(private val db: SQLiteDatabase) {

    fun ensureSchema() = RecoSchema.DDL.forEach(db::execSQL)

    fun record(e: PlayEvent, reward: Double, lr: Double = 0.15) {
        if (!Scorer.countsAsRealPlay(e.isRemote, e.completion, e.listenedMs, e.earlySkip)) {
            return
        }
        db.runInTransaction {
        val earlySkipInt = if (e.earlySkip) 1 else 0
        val replayInt = if (e.replay) 1 else 0

        db.execSQL(
            "INSERT INTO play_events(track_id,ts,completion,early_skip,replay,slot) VALUES(?,?,?,?,?,?)",
            arrayOf<Any>(e.trackId, e.ts, e.completion, earlySkipInt, replayInt, e.slot)
        )

        db.execSQL(
            "INSERT OR IGNORE INTO track_signals(track_id,plays,reward_sum,early_skips,replays,last_played) VALUES(?,0,0.0,0,0,0)",
            arrayOf<Any>(e.trackId)
        )
        db.execSQL(
            """UPDATE track_signals SET
               plays = plays + 1,
               reward_sum = reward_sum + ?,
               early_skips = early_skips + ?,
               replays = replays + ?,
               last_played = ?
               WHERE track_id = ?""",
            arrayOf<Any>(reward, earlySkipInt, replayInt, e.ts, e.trackId)
        )

        e.features.forEach { f ->
            db.execSQL(
                "INSERT OR IGNORE INTO taste_vectors(feature,weight,updated) VALUES(?,0.0,?)",
                arrayOf<Any>(f, e.ts)
            )
            db.execSQL(
                "UPDATE taste_vectors SET weight = weight * (1.0 - ?) + (? * ?), updated = ? WHERE feature = ?",
                arrayOf<Any>(lr, lr, reward, e.ts, f)
            )
        }

        if (e.prevTrackId != null && e.completion >= 0.5f && e.prevTrackId != e.trackId) {
            db.execSQL(
                "INSERT OR IGNORE INTO track_cooc(a,b,n) VALUES(?,?,0)",
                arrayOf<Any>(e.prevTrackId, e.trackId)
            )
            db.execSQL(
                "UPDATE track_cooc SET n = n + 1 WHERE a = ? AND b = ?",
                arrayOf<Any>(e.prevTrackId, e.trackId)
            )
        }
        }
    }

    private inline fun <T> SQLiteDatabase.runInTransaction(block: () -> T): T {
        beginTransaction()
        try {
            return block().also { setTransactionSuccessful() }
        } finally {
            endTransaction()
        }
    }

    fun signals(ids: Collection<String>): Map<String, TrackSignal> {
        val out = HashMap<String, TrackSignal>()
        ids.chunked(500).forEach { chunk ->
            if (chunk.isEmpty()) return@forEach
            val placeholders = chunk.joinToString(",") { "?" }
            db.rawQuery(
                """SELECT track_id,plays,reward_sum,early_skips,replays,last_played
                   FROM track_signals WHERE track_id IN ($placeholders)""",
                chunk.toTypedArray()
            ).use { c ->
                while (c.moveToNext()) {
                    val id = c.getString(0)
                    out[id] = TrackSignal(
                        trackId = id,
                        plays = c.getInt(1),
                        rewardSum = c.getDouble(2),
                        earlySkips = c.getInt(3),
                        replays = c.getInt(4),
                        lastPlayed = c.getLong(5)
                    )
                }
            }
        }
        return out
    }

    fun taste(features: Collection<String>): Map<String, Double> {
        val out = HashMap<String, Double>()
        features.distinct().chunked(500).forEach { chunk ->
            if (chunk.isEmpty()) return@forEach
            val placeholders = chunk.joinToString(",") { "?" }
            db.rawQuery(
                "SELECT feature,weight FROM taste_vectors WHERE feature IN ($placeholders)",
                chunk.toTypedArray()
            ).use { c ->
                while (c.moveToNext()) {
                    out[c.getString(0)] = c.getDouble(1)
                }
            }
        }
        return out
    }

    fun coocFrom(trackId: String): Map<String, Int> {
        val out = HashMap<String, Int>()
        db.rawQuery(
            "SELECT b,n FROM track_cooc WHERE a=? ORDER BY n DESC LIMIT 200",
            arrayOf(trackId)
        ).use { c ->
            while (c.moveToNext()) {
                out[c.getString(0)] = c.getInt(1)
            }
        }
        return out
    }

    fun totalEvents(): Int = db.rawQuery("SELECT COUNT(*) FROM play_events", null).use {
        if (it.moveToFirst()) it.getInt(0) else 0
    }

    /**
     * Weak cold-start taste prior from imported playlists.
     * Seeds `taste_vectors` with a conservative prior without inserting into `play_events`,
     * so cold-start `alpha = totalEvents() / 40.0` is not prematurely bypassed.
     */
    fun seedTaste(
        features: Collection<String>,
        weakReward: Double = 0.25,
        lr: Double = 0.10,
        ts: Long = System.currentTimeMillis()
    ) = db.runInTransaction {
        val clamped = weakReward.coerceIn(0.0, 0.35)
        features.distinct().forEach { f ->
            db.execSQL(
                "INSERT OR IGNORE INTO taste_vectors(feature,weight,updated) VALUES(?,0.0,?)",
                arrayOf<Any>(f, ts)
            )
            db.execSQL(
                "UPDATE taste_vectors SET weight = weight * (1.0 - ?) + (? * ?), updated = ? WHERE feature = ?",
                arrayOf<Any>(lr, lr, clamped, ts, f)
            )
        }
    }

    /** Weekly maintenance: prune events >180d, decay stale taste weights (>30d), cap cooc table. */
    fun maintain(now: Long) = db.runInTransaction {
        db.execSQL("DELETE FROM play_events WHERE ts < ?", arrayOf<Any>(now - 180L * 86_400_000L))
        db.execSQL(
            "UPDATE taste_vectors SET weight = weight * 0.9 WHERE updated < ?",
            arrayOf<Any>(now - 30L * 86_400_000L)
        )
        db.execSQL("DELETE FROM taste_vectors WHERE abs(weight) < 0.01")
        // Note: track_cooc is WITHOUT ROWID, so cap using explicit (a, b) ordering.
        db.execSQL(
            """DELETE FROM track_cooc WHERE n = 1 AND (a, b) NOT IN (
                   SELECT a, b FROM track_cooc ORDER BY n DESC LIMIT 50000
               )"""
        )
    }
}
