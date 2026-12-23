package com.prathyushin.musicgallery.recommendation.ondevice

/**
 * SQLite schema for the on-device hybrid recommendation engine.
 * Designed to stay compatible with Android API 28+ (no SQLite 3.24+ upsert syntax required).
 */
object RecoSchema {
    val DDL = listOf(
        """CREATE TABLE IF NOT EXISTS play_events(
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            track_id TEXT NOT NULL,
            ts INTEGER NOT NULL,
            completion REAL NOT NULL,
            early_skip INTEGER NOT NULL,
            replay INTEGER NOT NULL,
            slot TEXT NOT NULL)""",
        """CREATE INDEX IF NOT EXISTS idx_pe_ts ON play_events(ts)""",
        """CREATE TABLE IF NOT EXISTS track_signals(
            track_id TEXT PRIMARY KEY,
            plays INTEGER NOT NULL DEFAULT 0,
            reward_sum REAL NOT NULL DEFAULT 0,
            early_skips INTEGER NOT NULL DEFAULT 0,
            replays INTEGER NOT NULL DEFAULT 0,
            last_played INTEGER NOT NULL DEFAULT 0)""",
        """CREATE TABLE IF NOT EXISTS taste_vectors(
            feature TEXT PRIMARY KEY,
            weight REAL NOT NULL,
            updated INTEGER NOT NULL)""",
        """CREATE TABLE IF NOT EXISTS track_cooc(
            a TEXT NOT NULL,
            b TEXT NOT NULL,
            n INTEGER NOT NULL DEFAULT 0,
            PRIMARY KEY(a,b)) WITHOUT ROWID"""
    )
}
