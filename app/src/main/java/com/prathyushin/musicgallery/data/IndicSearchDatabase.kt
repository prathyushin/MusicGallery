package com.prathyushin.musicgallery.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.icu.text.Transliterator
import android.os.Build
import com.prathyushin.musicgallery.model.Track

/**
 * Multilingual & Indic (Malayalam, Hindi, Tamil, Telugu, Bengali, etc.) FTS5 Search Engine.
 *
 * Uses `unicode61 remove_diacritics 0 categories 'L* N* Mn Mc'` so Indic vowel signs
 * (combining nonspacing marks `Mn` and spacing combining marks `Mc`, e.g. Malayalam matras
 * & chillaksharangal) remain attached to their base consonants instead of splitting words.
 * Also stores a Romanized Latin shadow column via ICU Transliterator (`Any-Latin; Latin-ASCII`)
 * so users can search native Indic tracks using Romanized queries (e.g. "pranayam").
 */
class IndicSearchDatabase(context: Context) : SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    @Volatile
    private var ftsAvailable: Boolean = true

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS track_search_docs (
                track_id INTEGER PRIMARY KEY,
                title TEXT NOT NULL,
                artist TEXT NOT NULL,
                album TEXT NOT NULL,
                romanized_shadow TEXT NOT NULL
            )
            """.trimIndent()
        )
        runCatching {
            db.execSQL(
                """
                CREATE VIRTUAL TABLE IF NOT EXISTS tracks_fts USING fts5(
                    track_id UNINDEXED,
                    title,
                    artist,
                    album,
                    romanized_shadow,
                    tokenize = "unicode61 remove_diacritics 0 categories 'L* N* Mn Mc'"
                )
                """.trimIndent()
            )
        }.onFailure {
            ftsAvailable = false
        }
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    fun indexTracks(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("track_search_docs", null, null)
            if (ftsAvailable) {
                runCatching { db.delete("tracks_fts", null, null) }
                    .onFailure { ftsAvailable = false }
            }
            for (track in tracks) {
                val shadow = buildRomanizedShadow(track.title, track.artist, track.album, track.folderName)
                val docValues = ContentValues().apply {
                    put("track_id", track.id)
                    put("title", track.title)
                    put("artist", track.artist)
                    put("album", track.album)
                    put("romanized_shadow", shadow)
                }
                db.insertWithOnConflict("track_search_docs", null, docValues, SQLiteDatabase.CONFLICT_REPLACE)

                if (ftsAvailable) {
                    val ftsValues = ContentValues().apply {
                        put("track_id", track.id)
                        put("title", track.title)
                        put("artist", track.artist)
                        put("album", track.album)
                        put("romanized_shadow", shadow)
                    }
                    runCatching { db.insert("tracks_fts", null, ftsValues) }
                        .onFailure { ftsAvailable = false }
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun searchTrackIds(rawQuery: String, limit: Int = 50): List<Long> {
        val clean = InputSanitizer.sanitizeSearchQuery(rawQuery)
        if (clean.isEmpty()) return emptyList()
        val safeLimit = limit.coerceIn(1, 200)
        val db = readableDatabase

        if (ftsAvailable) {
            val ftsQuery = buildFtsPrefixQuery(clean)
            if (ftsQuery.isNotEmpty()) {
                val ftsHits = runCatching {
                    val ids = mutableListOf<Long>()
                    db.rawQuery(
                        "SELECT track_id FROM tracks_fts WHERE tracks_fts MATCH ? ORDER BY bm25(tracks_fts) LIMIT ?",
                        arrayOf(ftsQuery, safeLimit.toString())
                    ).use { c ->
                        while (c.moveToNext()) ids += c.getLong(0)
                    }
                    ids
                }.getOrNull()
                if (ftsHits != null) {
                    if (ftsHits.isNotEmpty()) return ftsHits
                } else {
                    ftsAvailable = false
                }
            }
        }

        // Safe parameterized fallback (also handles partial substring matches & Robolectric without FTS5)
        val pattern = "%$clean%"
        val romanizedPattern = "%${transliterateToLatin(clean)}%"
        val ids = mutableListOf<Long>()
        db.rawQuery(
            """
            SELECT track_id FROM track_search_docs
            WHERE title LIKE ? COLLATE NOCASE
               OR artist LIKE ? COLLATE NOCASE
               OR album LIKE ? COLLATE NOCASE
               OR romanized_shadow LIKE ? COLLATE NOCASE
               OR romanized_shadow LIKE ? COLLATE NOCASE
            LIMIT ?
            """.trimIndent(),
            arrayOf(pattern, pattern, pattern, pattern, romanizedPattern, safeLimit.toString())
        ).use { c ->
            while (c.moveToNext()) ids += c.getLong(0)
        }
        return ids
    }

    companion object {
        private const val DB_NAME = "music_gallery_indic_search.db"
        private const val DB_VERSION = 1

        internal fun buildRomanizedShadow(vararg parts: String): String {
            return parts.joinToString(" ") { part ->
                val trimmed = part.trim()
                if (trimmed.isEmpty()) "" else transliterateToLatin(trimmed)
            }.replace(Regex("\\s+"), " ").trim()
        }

        fun transliterateToLatin(input: String): String {
            if (input.isBlank()) return ""
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                runCatching {
                    Transliterator.getInstance("Any-Latin; Latin-ASCII")
                        .transliterate(input)
                        .replace(Regex("\\s+"), " ")
                        .trim()
                }.getOrDefault(input)
            } else {
                input
            }
        }

        internal fun buildFtsPrefixQuery(sanitizedQuery: String): String {
            val tokens = sanitizedQuery
                .split(Regex("\\s+"))
                .map { token ->
                    // Strip FTS5 syntax operators to prevent query-syntax injection
                    token.replace(Regex("[\"*():^~\\-]"), "").trim()
                }
                .filter { it.isNotEmpty() }
            if (tokens.isEmpty()) return ""
            return tokens.joinToString(" AND ") { "\"$it\"*" }
        }
    }
}
