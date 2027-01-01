package com.prathyushin.musicgallery.data

import android.content.Context
import android.net.Uri
import com.prathyushin.musicgallery.model.Playlist

data class FavoriteBackup(
    val trackId: Long,
    val addedAt: Long
)

data class PlaylistBackup(
    val name: String,
    val createdAt: Long,
    val trackIds: List<Long>
)

data class TrackOverrideBackup(
    val trackId: Long,
    val title: String,
    val artist: String,
    val album: String,
    val year: Int
)

data class PlayEventBackup(
    val trackId: Long,
    val artist: String,
    val durationMs: Long,
    val playedAt: Long
)

data class BackupSnapshot(
    val version: Int = 1,
    val exportedAtMs: Long,
    val userName: String,
    val userRegion: String,
    val seasonPreference: String,
    val liveWeatherEnabled: Boolean,
    val weatherCityId: String,
    val customization: AppCustomization,
    val podcastFeeds: List<String>,
    val favorites: List<FavoriteBackup>,
    val playlists: List<PlaylistBackup>,
    val trackOverrides: List<TrackOverrideBackup>,
    val playEvents: List<PlayEventBackup>
)

data class BackupSummary(
    val favoriteCount: Int,
    val playlistCount: Int,
    val overrideCount: Int,
    val playEventCount: Int,
    val podcastFeedCount: Int
)

object BackupManager {

    fun createSnapshot(db: MusicGalleryDatabase, sessionStore: SessionStore): BackupSnapshot {
        val favorites = db.getAllFavoriteEntries().map { (id, addedAt) ->
            FavoriteBackup(trackId = id, addedAt = addedAt)
        }
        val playlists = db.getPlaylists().map { pl ->
            PlaylistBackup(name = pl.name, createdAt = pl.createdAt, trackIds = pl.trackIds)
        }
        val overrides = db.getTrackOverrides().values.map { ov ->
            TrackOverrideBackup(
                trackId = ov.trackId,
                title = ov.title,
                artist = ov.artist,
                album = ov.album,
                year = ov.year
            )
        }
        val playEvents = db.getAllPlayEvents().map { ev ->
            PlayEventBackup(
                trackId = ev.trackId,
                artist = ev.artist,
                durationMs = ev.durationMs,
                playedAt = ev.playedAt
            )
        }
        return BackupSnapshot(
            version = 1,
            exportedAtMs = System.currentTimeMillis(),
            userName = sessionStore.getUserName(),
            userRegion = sessionStore.getUserRegion().name,
            seasonPreference = sessionStore.getSeasonPreference(),
            liveWeatherEnabled = sessionStore.isLiveWeatherEnabled(),
            weatherCityId = sessionStore.getWeatherCityId(),
            customization = sessionStore.loadCustomization(),
            podcastFeeds = sessionStore.getSavedPodcastFeeds(),
            favorites = favorites,
            playlists = playlists,
            trackOverrides = overrides,
            playEvents = playEvents
        )
    }

    fun exportToUri(
        context: Context,
        uri: Uri,
        db: MusicGalleryDatabase,
        sessionStore: SessionStore
    ): Result<BackupSummary> = runCatching {
        val snapshot = createSnapshot(db, sessionStore)
        val json = serializeToJson(snapshot)
        context.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(json.toByteArray(Charsets.UTF_8))
            out.flush()
        } ?: error("Unable to open destination file")
        BackupSummary(
            favoriteCount = snapshot.favorites.size,
            playlistCount = snapshot.playlists.size,
            overrideCount = snapshot.trackOverrides.size,
            playEventCount = snapshot.playEvents.size,
            podcastFeedCount = snapshot.podcastFeeds.size
        )
    }

    fun importFromUri(
        context: Context,
        uri: Uri,
        db: MusicGalleryDatabase,
        sessionStore: SessionStore
    ): Result<BackupSummary> = runCatching {
        val json = context.contentResolver.openInputStream(uri)?.use { input ->
            InputSanitizer.readBoundedUtf8(input, maxBytes = 5 * 1024 * 1024)
        } ?: error("Unable to read backup file")
        val snapshot = parseFromJson(json)
        applySnapshot(snapshot, db, sessionStore)
    }

    fun applySnapshot(
        snapshot: BackupSnapshot,
        db: MusicGalleryDatabase,
        sessionStore: SessionStore
    ): BackupSummary {
        val region = runCatching { UserRegion.valueOf(snapshot.userRegion) }.getOrDefault(UserRegion.GLOBAL)
        if (snapshot.userName.isNotBlank() || !sessionStore.isOnboardingCompleted()) {
            sessionStore.saveUserProfile(snapshot.userName, region)
        }
        sessionStore.saveSeasonPreference(snapshot.seasonPreference)
        sessionStore.saveLiveWeatherEnabled(snapshot.liveWeatherEnabled)
        if (snapshot.weatherCityId.isNotBlank()) {
            sessionStore.saveWeatherCityId(snapshot.weatherCityId)
        }
        sessionStore.saveCustomization(snapshot.customization)
        snapshot.podcastFeeds.forEach { feed ->
            if (feed.isNotBlank()) sessionStore.addPodcastFeed(feed)
        }

        db.restoreFromBackup(
            favorites = snapshot.favorites.map { it.trackId to it.addedAt },
            playlists = snapshot.playlists.map { pl ->
                Playlist(id = 0L, name = pl.name, createdAt = pl.createdAt, trackIds = pl.trackIds)
            },
            overrides = snapshot.trackOverrides.map { ov ->
                MusicGalleryDatabase.TrackOverride(
                    trackId = ov.trackId,
                    title = ov.title,
                    artist = ov.artist,
                    album = ov.album,
                    year = ov.year
                )
            },
            playEvents = snapshot.playEvents.map { ev ->
                MusicGalleryDatabase.PlayEventRow(
                    trackId = ev.trackId,
                    artist = ev.artist,
                    durationMs = ev.durationMs,
                    playedAt = ev.playedAt
                )
            }
        )

        return BackupSummary(
            favoriteCount = snapshot.favorites.size,
            playlistCount = snapshot.playlists.size,
            overrideCount = snapshot.trackOverrides.size,
            playEventCount = snapshot.playEvents.size,
            podcastFeedCount = snapshot.podcastFeeds.size
        )
    }

    fun serializeToJson(snapshot: BackupSnapshot): String {
        val sb = StringBuilder(2048)
        sb.append("{\n")
        sb.append("  \"version\": ").append(snapshot.version).append(",\n")
        sb.append("  \"exportedAtMs\": ").append(snapshot.exportedAtMs).append(",\n")
        sb.append("  \"userName\": ").append(q(snapshot.userName)).append(",\n")
        sb.append("  \"userRegion\": ").append(q(snapshot.userRegion)).append(",\n")
        sb.append("  \"seasonPreference\": ").append(q(snapshot.seasonPreference)).append(",\n")
        sb.append("  \"liveWeatherEnabled\": ").append(snapshot.liveWeatherEnabled).append(",\n")
        sb.append("  \"weatherCityId\": ").append(q(snapshot.weatherCityId)).append(",\n")

        val c = snapshot.customization
        sb.append("  \"customization\": {\n")
        sb.append("    \"accentPreset\": ").append(q(c.accentPreset.name)).append(",\n")
        sb.append("    \"cornerStyle\": ").append(q(c.cornerStyle.name)).append(",\n")
        sb.append("    \"playerCoverStyle\": ").append(q(c.playerCoverStyle.name)).append(",\n")
        sb.append("    \"scrubberStyle\": ").append(q(c.scrubberStyle.name)).append(",\n")
        sb.append("    \"showQuickPicks\": ").append(c.showQuickPicks).append(",\n")
        sb.append("    \"showSmartMixes\": ").append(c.showSmartMixes).append(",\n")
        sb.append("    \"showAlbumsRail\": ").append(c.showAlbumsRail).append(",\n")
        sb.append("    \"showRecentlyAdded\": ").append(c.showRecentlyAdded).append("\n")
        sb.append("  },\n")

        sb.append("  \"podcastFeeds\": [")
        sb.append(snapshot.podcastFeeds.joinToString(", ") { q(it) })
        sb.append("],\n")

        sb.append("  \"favorites\": [")
        sb.append(snapshot.favorites.joinToString(", ") { "{\"trackId\": ${it.trackId}, \"addedAt\": ${it.addedAt}}" })
        sb.append("],\n")

        sb.append("  \"playlists\": [")
        sb.append(snapshot.playlists.joinToString(", ") { pl ->
            "{\"name\": ${q(pl.name)}, \"createdAt\": ${pl.createdAt}, \"trackIds\": [${pl.trackIds.joinToString(", ")}]}"
        })
        sb.append("],\n")

        sb.append("  \"trackOverrides\": [")
        sb.append(snapshot.trackOverrides.joinToString(", ") { ov ->
            "{\"trackId\": ${ov.trackId}, \"title\": ${q(ov.title)}, \"artist\": ${q(ov.artist)}, \"album\": ${q(ov.album)}, \"year\": ${ov.year}}"
        })
        sb.append("],\n")

        sb.append("  \"playEvents\": [")
        sb.append(snapshot.playEvents.joinToString(", ") { ev ->
            "{\"trackId\": ${ev.trackId}, \"artist\": ${q(ev.artist)}, \"durationMs\": ${ev.durationMs}, \"playedAt\": ${ev.playedAt}}"
        })
        sb.append("]\n")
        sb.append("}")
        return sb.toString()
    }

    @Suppress("UNCHECKED_CAST")
    fun parseFromJson(json: String): BackupSnapshot {
        val root = MiniJsonParser(json).parseObject()
        val custMap = (root["customization"] as? Map<String, Any?>).orEmpty()
        val customization = AppCustomization(
            accentPreset = enumOrDefault(custMap["accentPreset"] as? String, AccentPreset.DYNAMIC),
            cornerStyle = enumOrDefault(custMap["cornerStyle"] as? String, CornerStyle.BALANCED),
            playerCoverStyle = enumOrDefault(custMap["playerCoverStyle"] as? String, PlayerCoverStyle.COVER_FLOW),
            scrubberStyle = enumOrDefault(custMap["scrubberStyle"] as? String, ScrubberStyle.MATERIAL_3),
            showQuickPicks = custMap["showQuickPicks"] as? Boolean ?: true,
            showSmartMixes = custMap["showSmartMixes"] as? Boolean ?: true,
            showAlbumsRail = custMap["showAlbumsRail"] as? Boolean ?: true,
            showRecentlyAdded = custMap["showRecentlyAdded"] as? Boolean ?: true
        )

        val podcastFeeds = (root["podcastFeeds"] as? List<Any?>).orEmpty().mapNotNull { it as? String }

        val favorites = (root["favorites"] as? List<Any?>).orEmpty().mapNotNull { item ->
            val m = item as? Map<String, Any?> ?: return@mapNotNull null
            val tid = (m["trackId"] as? Number)?.toLong() ?: return@mapNotNull null
            val added = (m["addedAt"] as? Number)?.toLong() ?: System.currentTimeMillis()
            FavoriteBackup(trackId = tid, addedAt = added)
        }

        val playlists = (root["playlists"] as? List<Any?>).orEmpty().mapNotNull { item ->
            val m = item as? Map<String, Any?> ?: return@mapNotNull null
            val name = (m["name"] as? String)?.trim().orEmpty()
            if (name.isEmpty()) return@mapNotNull null
            val createdAt = (m["createdAt"] as? Number)?.toLong() ?: System.currentTimeMillis()
            val trackIds = (m["trackIds"] as? List<Any?>).orEmpty().mapNotNull { (it as? Number)?.toLong() }
            PlaylistBackup(name = name, createdAt = createdAt, trackIds = trackIds)
        }

        val overrides = (root["trackOverrides"] as? List<Any?>).orEmpty().mapNotNull { item ->
            val m = item as? Map<String, Any?> ?: return@mapNotNull null
            val tid = (m["trackId"] as? Number)?.toLong() ?: return@mapNotNull null
            TrackOverrideBackup(
                trackId = tid,
                title = (m["title"] as? String).orEmpty(),
                artist = (m["artist"] as? String).orEmpty(),
                album = (m["album"] as? String).orEmpty(),
                year = (m["year"] as? Number)?.toInt() ?: 0
            )
        }

        val playEvents = (root["playEvents"] as? List<Any?>).orEmpty().mapNotNull { item ->
            val m = item as? Map<String, Any?> ?: return@mapNotNull null
            val tid = (m["trackId"] as? Number)?.toLong() ?: return@mapNotNull null
            PlayEventBackup(
                trackId = tid,
                artist = (m["artist"] as? String).orEmpty(),
                durationMs = (m["durationMs"] as? Number)?.toLong() ?: 0L,
                playedAt = (m["playedAt"] as? Number)?.toLong() ?: System.currentTimeMillis()
            )
        }

        return BackupSnapshot(
            version = (root["version"] as? Number)?.toInt() ?: 1,
            exportedAtMs = (root["exportedAtMs"] as? Number)?.toLong() ?: 0L,
            userName = (root["userName"] as? String).orEmpty(),
            userRegion = (root["userRegion"] as? String).orEmpty().ifBlank { UserRegion.GLOBAL.name },
            seasonPreference = (root["seasonPreference"] as? String).orEmpty().ifBlank { "AUTO" },
            liveWeatherEnabled = root["liveWeatherEnabled"] as? Boolean ?: false,
            weatherCityId = (root["weatherCityId"] as? String).orEmpty().ifBlank { "kochi" },
            customization = customization,
            podcastFeeds = podcastFeeds,
            favorites = favorites,
            playlists = playlists,
            trackOverrides = overrides,
            playEvents = playEvents
        )
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(raw: String?, default: T): T {
        if (raw.isNullOrBlank()) return default
        return runCatching { enumValueOf<T>(raw) }.getOrDefault(default)
    }

    private fun q(value: String): String {
        val sb = StringBuilder(value.length + 2)
        sb.append('"')
        value.forEach { ch ->
            when (ch) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> if (ch.code < 0x20) sb.append(String.format("\\u%04x", ch.code)) else sb.append(ch)
            }
        }
        sb.append('"')
        return sb.toString()
    }
}

internal class MiniJsonParser(private val src: String) {
    private var idx = 0

    fun parseObject(): Map<String, Any?> {
        skipWs()
        expect('{')
        val map = linkedMapOf<String, Any?>()
        skipWs()
        if (peek() == '}') {
            idx++
            return map
        }
        while (idx < src.length) {
            skipWs()
            val key = parseString()
            skipWs()
            expect(':')
            val value = parseValue()
            map[key] = value
            skipWs()
            when (peek()) {
                ',' -> idx++
                '}' -> {
                    idx++
                    return map
                }
                else -> error("Expected ',' or '}' at $idx")
            }
        }
        error("Unterminated JSON object")
    }

    private fun parseArray(): List<Any?> {
        expect('[')
        val list = mutableListOf<Any?>()
        skipWs()
        if (peek() == ']') {
            idx++
            return list
        }
        while (idx < src.length) {
            list += parseValue()
            skipWs()
            when (peek()) {
                ',' -> idx++
                ']' -> {
                    idx++
                    return list
                }
                else -> error("Expected ',' or ']' at $idx")
            }
        }
        error("Unterminated JSON array")
    }

    private fun parseValue(): Any? {
        skipWs()
        return when (val ch = peek()) {
            '{' -> parseObject()
            '[' -> parseArray()
            '"' -> parseString()
            't' -> {
                expectLiteral("true")
                true
            }
            'f' -> {
                expectLiteral("false")
                false
            }
            'n' -> {
                expectLiteral("null")
                null
            }
            '-', in '0'..'9' -> parseNumber()
            else -> error("Unexpected char '$ch' at $idx")
        }
    }

    private fun parseString(): String {
        expect('"')
        val sb = StringBuilder()
        while (idx < src.length) {
            val ch = src[idx++]
            if (ch == '"') return sb.toString()
            if (ch == '\\') {
                if (idx >= src.length) error("Unterminated escape")
                when (val esc = src[idx++]) {
                    '"' -> sb.append('"')
                    '\\' -> sb.append('\\')
                    '/' -> sb.append('/')
                    'b' -> sb.append('\b')
                    'f' -> sb.append('\u000C')
                    'n' -> sb.append('\n')
                    'r' -> sb.append('\r')
                    't' -> sb.append('\t')
                    'u' -> {
                        val hex = src.substring(idx, idx + 4)
                        sb.append(hex.toInt(16).toChar())
                        idx += 4
                    }
                    else -> sb.append(esc)
                }
            } else {
                sb.append(ch)
            }
        }
        error("Unterminated string")
    }

    private fun parseNumber(): Number {
        val start = idx
        if (src[idx] == '-') idx++
        while (idx < src.length && (src[idx].isDigit() || src[idx] == '.' || src[idx] == 'e' || src[idx] == 'E' || src[idx] == '+' || src[idx] == '-')) {
            idx++
        }
        val raw = src.substring(start, idx)
        return if (raw.contains('.') || raw.contains('e') || raw.contains('E')) {
            raw.toDouble()
        } else {
            raw.toLong()
        }
    }

    private fun expect(ch: Char) {
        if (idx >= src.length || src[idx] != ch) error("Expected '$ch' at $idx")
        idx++
    }

    private fun expectLiteral(lit: String) {
        if (!src.startsWith(lit, idx)) error("Expected '$lit' at $idx")
        idx += lit.length
    }

    private fun peek(): Char = if (idx < src.length) src[idx] else '\u0000'

    private fun skipWs() {
        while (idx < src.length && src[idx].isWhitespace()) idx++
    }
}
