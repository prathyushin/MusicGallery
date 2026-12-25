package com.prathyushin.musicgallery.data

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import java.util.TimeZone
import kotlin.math.abs

enum class NotificationEventState {
    RESERVED,
    POSTED,
    FAILED,
    OPENED,
    DISMISSED,
    NOT_INTERESTED,
    MUTED
}

data class NotificationLedgerEvent(
    val eventId: Long,
    val candidateKey: String,
    val category: NotificationCategory,
    val state: NotificationEventState,
    val reservedAtMs: Long,
    val postedAtMs: Long,
    val stateChangedAtMs: Long,
    val scoreBand: String,
    val algorithmVersion: String,
    val actionKind: String,
    val notificationId: Int
)

sealed class ReservationOutcome {
    data class Reserved(
        val eventId: Long,
        val notificationId: Int
    ) : ReservationOutcome()

    data class Blocked(
        val reason: NotificationBlockReason
    ) : ReservationOutcome()
}

/**
 * Reservation-based transactional SQLite ledger for proactive notifications.
 *
 * Because Android's `NotificationManagerCompat.notify()` cannot participate in a SQLite transaction:
 * 1. [tryReserve] atomically evaluates policy & inserts a `RESERVED` row inside a SQLite transaction.
 * 2. Delivery occurs outside the transaction using the stable [ReservationOutcome.Reserved.notificationId].
 * 3. [markPosted] commits `POSTED` (`posted_at_ms > 0`) on success, or [markFailed] releases the reservation.
 * 4. Every delivered event (`posted_at_ms > 0`) continues to count toward budget even after transitioning
 *    to `OPENED`, `DISMISSED`, `NOT_INTERESTED`, or `MUTED`.
 */
class NotificationEventLedger(
    private val databaseProvider: () -> SQLiteDatabase
) {
    fun tryReserve(
        candidateKey: String,
        category: NotificationCategory,
        prefs: NotificationPreferences,
        nowMs: Long,
        timeZone: TimeZone = TimeZone.getDefault(),
        scoreBand: String = "HIGH",
        algorithmVersion: String = ALGORITHM_VERSION_P0,
        actionKind: String = ""
    ): ReservationOutcome {
        synchronized(LEDGER_LOCK) {
            val db = databaseProvider()
            db.beginTransaction()
            try {
                reapStaleReservationsLocked(db, nowMs)
                val snapshot = buildSnapshotLocked(db, candidateKey, category, nowMs)
                val decision = NotificationPolicyEngine.evaluateProactive(
                    category = category,
                    prefs = prefs,
                    ledger = snapshot,
                    nowMs = nowMs,
                    timeZone = timeZone
                )
                if (decision != NotificationBlockReason.ALLOWED) {
                    db.setTransactionSuccessful()
                    return ReservationOutcome.Blocked(decision)
                }

                val notifId = stableNotificationId(candidateKey)
                val cv = ContentValues().apply {
                    put("candidate_key", candidateKey)
                    put("category", category.name)
                    put("state", NotificationEventState.RESERVED.name)
                    put("reserved_at_ms", nowMs)
                    put("posted_at_ms", 0L)
                    put("state_changed_at_ms", nowMs)
                    put("score_band", scoreBand)
                    put("algorithm_version", algorithmVersion)
                    put("action_kind", actionKind)
                    put("notification_id", notifId)
                }
                val eventId = db.insertOrThrow(TABLE_NAME, null, cv)
                db.setTransactionSuccessful()
                return ReservationOutcome.Reserved(eventId = eventId, notificationId = notifId)
            } finally {
                db.endTransaction()
            }
        }
    }

    fun markPosted(eventId: Long, postedAtMs: Long) {
        synchronized(LEDGER_LOCK) {
            val db = databaseProvider()
            val cv = ContentValues().apply {
                put("state", NotificationEventState.POSTED.name)
                put("posted_at_ms", postedAtMs)
                put("state_changed_at_ms", postedAtMs)
            }
            db.update(TABLE_NAME, cv, "event_id = ?", arrayOf(eventId.toString()))
        }
    }

    fun markFailed(eventId: Long, failedAtMs: Long) {
        synchronized(LEDGER_LOCK) {
            val db = databaseProvider()
            val cv = ContentValues().apply {
                put("state", NotificationEventState.FAILED.name)
                put("posted_at_ms", 0L)
                put("state_changed_at_ms", failedAtMs)
            }
            db.update(TABLE_NAME, cv, "event_id = ?", arrayOf(eventId.toString()))
        }
    }

    fun recordStateTransition(eventId: Long, newState: NotificationEventState, changedAtMs: Long) {
        if (eventId <= 0L) return
        synchronized(LEDGER_LOCK) {
            val db = databaseProvider()
            val cv = ContentValues().apply {
                put("state", newState.name)
                put("state_changed_at_ms", changedAtMs)
            }
            // Preserves posted_at_ms so delivered notifications continue to count against budget.
            db.update(TABLE_NAME, cv, "event_id = ?", arrayOf(eventId.toString()))
        }
    }

    fun recordStateTransitionByCandidate(
        candidateKey: String,
        newState: NotificationEventState,
        changedAtMs: Long
    ) {
        if (candidateKey.isBlank()) return
        synchronized(LEDGER_LOCK) {
            val db = databaseProvider()
            val latestId = db.rawQuery(
                "SELECT event_id FROM $TABLE_NAME WHERE candidate_key = ? ORDER BY event_id DESC LIMIT 1",
                arrayOf(candidateKey)
            ).use { c ->
                if (c.moveToFirst()) c.getLong(0) else -1L
            }
            if (latestId > 0L) {
                val cv = ContentValues().apply {
                    put("state", newState.name)
                    put("state_changed_at_ms", changedAtMs)
                }
                db.update(TABLE_NAME, cv, "event_id = ?", arrayOf(latestId.toString()))
            }
        }
    }

    fun getEvent(eventId: Long): NotificationLedgerEvent? {
        synchronized(LEDGER_LOCK) {
            val db = databaseProvider()
            return db.rawQuery(
                """
                SELECT event_id, candidate_key, category, state, reserved_at_ms, posted_at_ms,
                       state_changed_at_ms, score_band, algorithm_version, action_kind, notification_id
                FROM $TABLE_NAME WHERE event_id = ?
                """.trimIndent(),
                arrayOf(eventId.toString())
            ).use { c ->
                if (!c.moveToFirst()) return null
                NotificationLedgerEvent(
                    eventId = c.getLong(0),
                    candidateKey = c.getString(1),
                    category = runCatching { NotificationCategory.valueOf(c.getString(2)) }
                        .getOrDefault(NotificationCategory.RECOMMENDATIONS),
                    state = runCatching { NotificationEventState.valueOf(c.getString(3)) }
                        .getOrDefault(NotificationEventState.POSTED),
                    reservedAtMs = c.getLong(4),
                    postedAtMs = c.getLong(5),
                    stateChangedAtMs = c.getLong(6),
                    scoreBand = c.getString(7).orEmpty(),
                    algorithmVersion = c.getString(8).orEmpty(),
                    actionKind = c.getString(9).orEmpty(),
                    notificationId = c.getInt(10)
                )
            }
        }
    }

    fun countDeliveredGlobalProactive(nowMs: Long, windowMs: Long = NotificationPolicyEngine.GLOBAL_BUDGET_WINDOW_MS): Int {
        synchronized(LEDGER_LOCK) {
            val db = databaseProvider()
            val cutoff = nowMs - windowMs
            val globalCats = NotificationCategory.entries
                .filter { it.countsTowardGlobalProactiveBudget }
                .joinToString(",") { "'${it.name}'" }
            return db.rawQuery(
                "SELECT COUNT(*) FROM $TABLE_NAME WHERE category IN ($globalCats) AND posted_at_ms >= ? AND posted_at_ms <= ?",
                arrayOf(cutoff.toString(), nowMs.toString())
            ).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }
        }
    }

    fun pruneOldEvents(nowMs: Long): Int {
        synchronized(LEDGER_LOCK) {
            val db = databaseProvider()
            val cutoff = nowMs - RETENTION_MS
            return db.delete(
                TABLE_NAME,
                "state_changed_at_ms < ? AND state != ?",
                arrayOf(cutoff.toString(), NotificationEventState.RESERVED.name)
            )
        }
    }

    private fun reapStaleReservationsLocked(db: SQLiteDatabase, nowMs: Long) {
        val staleBefore = nowMs - STALE_RESERVATION_MS
        val cv = ContentValues().apply {
            put("state", NotificationEventState.FAILED.name)
            put("state_changed_at_ms", nowMs)
        }
        db.update(
            TABLE_NAME,
            cv,
            "state = ? AND reserved_at_ms < ?",
            arrayOf(NotificationEventState.RESERVED.name, staleBefore.toString())
        )
    }

    private fun buildSnapshotLocked(
        db: SQLiteDatabase,
        candidateKey: String,
        category: NotificationCategory,
        nowMs: Long
    ): ProactivePolicyLedgerSnapshot {
        val globalCutoff = nowMs - NotificationPolicyEngine.GLOBAL_BUDGET_WINDOW_MS
        val globalCats = NotificationCategory.entries
            .filter { it.countsTowardGlobalProactiveBudget }
            .joinToString(",") { "'${it.name}'" }

        // Count every delivered event (posted_at_ms > 0 regardless of later OPENED/DISMISSED transitions)
        // PLUS active non-stale RESERVED events so concurrent triggers cannot double-spend budget.
        val globalTimestamps = ArrayList<Long>()
        db.rawQuery(
            """
            SELECT CASE WHEN posted_at_ms > 0 THEN posted_at_ms ELSE reserved_at_ms END AS eff_ts
            FROM $TABLE_NAME
            WHERE category IN ($globalCats)
              AND (
                    (posted_at_ms > 0 AND posted_at_ms >= ? AND posted_at_ms <= ?)
                 OR (state = 'RESERVED' AND reserved_at_ms >= ? AND reserved_at_ms <= ?)
              )
            """.trimIndent(),
            arrayOf(globalCutoff.toString(), nowMs.toString(), globalCutoff.toString(), nowMs.toString())
        ).use { c ->
            while (c.moveToNext()) {
                globalTimestamps += c.getLong(0)
            }
        }

        val catWindow = category.windowMs.coerceAtLeast(NotificationPolicyEngine.GLOBAL_BUDGET_WINDOW_MS)
        val catCutoff = nowMs - catWindow
        val categoryTimestamps = ArrayList<Long>()
        db.rawQuery(
            """
            SELECT CASE WHEN posted_at_ms > 0 THEN posted_at_ms ELSE reserved_at_ms END AS eff_ts
            FROM $TABLE_NAME
            WHERE category = ?
              AND (
                    (posted_at_ms > 0 AND posted_at_ms >= ? AND posted_at_ms <= ?)
                 OR (state = 'RESERVED' AND reserved_at_ms >= ? AND reserved_at_ms <= ?)
              )
            """.trimIndent(),
            arrayOf(category.name, catCutoff.toString(), nowMs.toString(), catCutoff.toString(), nowMs.toString())
        ).use { c ->
            while (c.moveToNext()) {
                categoryTimestamps += c.getLong(0)
            }
        }

        val candidateLastEventAt = db.rawQuery(
            """
            SELECT MAX(CASE WHEN posted_at_ms > 0 THEN posted_at_ms ELSE reserved_at_ms END)
            FROM $TABLE_NAME
            WHERE candidate_key = ?
              AND (posted_at_ms > 0 OR state = 'RESERVED')
            """.trimIndent(),
            arrayOf(candidateKey)
        ).use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else null
        }

        val candidateNegativeAt = db.rawQuery(
            """
            SELECT MAX(state_changed_at_ms)
            FROM $TABLE_NAME
            WHERE candidate_key = ?
              AND state IN ('NOT_INTERESTED', 'MUTED')
            """.trimIndent(),
            arrayOf(candidateKey)
        ).use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else null
        }

        val negCutoff = nowMs - NotificationPolicyEngine.CATEGORY_NEGATIVE_PAUSE_WINDOW_MS
        val recentCategoryNegatives = ArrayList<Long>()
        db.rawQuery(
            """
            SELECT state_changed_at_ms
            FROM $TABLE_NAME
            WHERE category = ?
              AND state IN ('NOT_INTERESTED', 'MUTED')
              AND state_changed_at_ms >= ?
              AND state_changed_at_ms <= ?
            """.trimIndent(),
            arrayOf(category.name, negCutoff.toString(), nowMs.toString())
        ).use { c ->
            while (c.moveToNext()) {
                recentCategoryNegatives += c.getLong(0)
            }
        }

        return ProactivePolicyLedgerSnapshot(
            globalProactiveEventTimestampsMs = globalTimestamps,
            categoryEventTimestampsMs = categoryTimestamps,
            candidateLastEventAtMs = candidateLastEventAt,
            candidateExplicitNegativeAtMs = candidateNegativeAt,
            recentCategoryNegativeTimestampsMs = recentCategoryNegatives
        )
    }

    companion object {
        const val TABLE_NAME = "notification_events"
        const val ALGORITHM_VERSION_P0 = "p0.1"
        const val STALE_RESERVATION_MS = 5L * 60L * 1000L
        const val RETENTION_MS = 90L * 24L * 3600L * 1000L
        private const val NOTIF_ID_BASE = 6400
        private const val NOTIF_ID_SPAN = 500
        private val LEDGER_LOCK = Any()

        fun stableNotificationId(candidateKey: String): Int {
            return NOTIF_ID_BASE + (abs(candidateKey.hashCode()) % NOTIF_ID_SPAN)
        }

        fun createTableSql(): List<String> = listOf(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_NAME (
                event_id INTEGER PRIMARY KEY AUTOINCREMENT,
                candidate_key TEXT NOT NULL,
                category TEXT NOT NULL,
                state TEXT NOT NULL,
                reserved_at_ms INTEGER NOT NULL,
                posted_at_ms INTEGER NOT NULL DEFAULT 0,
                state_changed_at_ms INTEGER NOT NULL,
                score_band TEXT NOT NULL DEFAULT '',
                algorithm_version TEXT NOT NULL DEFAULT '$ALGORITHM_VERSION_P0',
                action_kind TEXT NOT NULL DEFAULT '',
                notification_id INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent(),
            "CREATE INDEX IF NOT EXISTS idx_notif_events_reserved ON $TABLE_NAME(reserved_at_ms)",
            "CREATE INDEX IF NOT EXISTS idx_notif_events_posted ON $TABLE_NAME(posted_at_ms)",
            "CREATE INDEX IF NOT EXISTS idx_notif_events_candidate ON $TABLE_NAME(candidate_key)",
            "CREATE INDEX IF NOT EXISTS idx_notif_events_category ON $TABLE_NAME(category)"
        )
    }
}
