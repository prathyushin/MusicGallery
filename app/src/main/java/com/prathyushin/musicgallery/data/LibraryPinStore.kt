package com.prathyushin.musicgallery.data

import android.content.Context
import com.prathyushin.musicgallery.model.AlbumGroup
import com.prathyushin.musicgallery.model.ArtistGroup
import com.prathyushin.musicgallery.model.Playlist
import com.prathyushin.musicgallery.model.Track
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

enum class PinTargetType(val label: String) {
    PLAYLIST("Playlist"),
    ALBUM("Album"),
    ARTIST("Artist"),
    TRACK("Song")
}

data class PinnedLibraryItem(
    val type: PinTargetType,
    val key: String,
    val title: String,
    val subtitle: String = "",
    val artworkUri: String? = null,
    val pinnedAtMs: Long = System.currentTimeMillis()
) {
    val compositeId: String get() = "${type.name}:$key"
}

/**
 * Persistent, reactive Pin-to-Library store for playlists, albums, artists, and tracks.
 * Keeps pinned items surfaced at the top of the Library and across contextual menus.
 */
object LibraryPinStore {
    private const val PREFS_NAME = "music_gallery_library_pins"
    private const val KEY_PINNED_JSON = "pinned_items_v1"

    private val _pinnedItems = MutableStateFlow<List<PinnedLibraryItem>>(emptyList())
    val pinnedItems: StateFlow<List<PinnedLibraryItem>> = _pinnedItems.asStateFlow()

    @Volatile
    private var loaded = false

    fun ensureLoaded(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val raw = prefs.getString(KEY_PINNED_JSON, null)
            _pinnedItems.value = parseJson(raw)
            loaded = true
        }
    }

    fun isPinned(type: PinTargetType, key: String): Boolean {
        val target = "${type.name}:$key"
        return _pinnedItems.value.any { it.compositeId == target }
    }

    fun isTrackPinned(track: Track): Boolean =
        isPinned(PinTargetType.TRACK, trackPinKey(track))

    fun isAlbumPinned(album: AlbumGroup): Boolean =
        isPinned(PinTargetType.ALBUM, albumPinKey(album.name, album.artist))

    fun isArtistPinned(artist: ArtistGroup): Boolean =
        isPinned(PinTargetType.ARTIST, artistPinKey(artist.name))

    fun isPlaylistPinned(playlist: Playlist): Boolean =
        isPinned(PinTargetType.PLAYLIST, playlistPinKey(playlist.id, playlist.name))

    fun togglePin(context: Context, item: PinnedLibraryItem): Boolean {
        ensureLoaded(context)
        val current = _pinnedItems.value.toMutableList()
        val existingIdx = current.indexOfFirst { it.compositeId == item.compositeId }
        val nowPinned = if (existingIdx >= 0) {
            current.removeAt(existingIdx)
            false
        } else {
            current.add(0, item.copy(pinnedAtMs = System.currentTimeMillis()))
            true
        }
        _pinnedItems.value = current
        persist(context, current)
        return nowPinned
    }

    fun toggleTrackPin(context: Context, track: Track): Boolean = togglePin(
        context = context,
        item = PinnedLibraryItem(
            type = PinTargetType.TRACK,
            key = trackPinKey(track),
            title = track.title,
            subtitle = track.artist,
            artworkUri = track.artworkUri
        )
    )

    fun toggleAlbumPin(context: Context, album: AlbumGroup): Boolean = togglePin(
        context = context,
        item = PinnedLibraryItem(
            type = PinTargetType.ALBUM,
            key = albumPinKey(album.name, album.artist),
            title = album.name,
            subtitle = album.artist,
            artworkUri = album.tracks.firstOrNull()?.artworkUri
        )
    )

    fun toggleArtistPin(context: Context, artist: ArtistGroup): Boolean = togglePin(
        context = context,
        item = PinnedLibraryItem(
            type = PinTargetType.ARTIST,
            key = artistPinKey(artist.name),
            title = artist.name,
            subtitle = "${artist.tracks.size} songs",
            artworkUri = artist.tracks.firstOrNull()?.artworkUri
        )
    )

    fun togglePlaylistPin(context: Context, playlist: Playlist, coverUri: String? = null): Boolean = togglePin(
        context = context,
        item = PinnedLibraryItem(
            type = PinTargetType.PLAYLIST,
            key = playlistPinKey(playlist.id, playlist.name),
            title = playlist.name,
            subtitle = "${playlist.trackIds.size} songs",
            artworkUri = coverUri
        )
    )

    fun unpin(context: Context, type: PinTargetType, key: String) {
        ensureLoaded(context)
        val target = "${type.name}:$key"
        val updated = _pinnedItems.value.filterNot { it.compositeId == target }
        if (updated.size != _pinnedItems.value.size) {
            _pinnedItems.value = updated
            persist(context, updated)
        }
    }

    fun trackPinKey(track: Track): String = track.resolvedStableKey().ifBlank { "id:${track.id}" }
    fun albumPinKey(name: String, artist: String): String = "${name.trim().lowercase()}|${artist.trim().lowercase()}"
    fun artistPinKey(name: String): String = name.trim().lowercase()
    fun playlistPinKey(id: Long, name: String): String = if (id > 0L) "pl:$id" else "pl_name:${name.trim().lowercase()}"

    private fun persist(context: Context, items: List<PinnedLibraryItem>) {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("type", item.type.name)
                    put("key", item.key)
                    put("title", item.title)
                    put("subtitle", item.subtitle)
                    if (item.artworkUri != null) put("artworkUri", item.artworkUri)
                    put("pinnedAtMs", item.pinnedAtMs)
                }
            )
        }
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PINNED_JSON, arr.toString())
            .apply()
    }

    private fun parseJson(raw: String?): List<PinnedLibraryItem> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val result = mutableListOf<PinnedLibraryItem>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val type = runCatching { PinTargetType.valueOf(obj.optString("type")) }.getOrNull() ?: continue
                val key = obj.optString("key").takeIf { it.isNotBlank() } ?: continue
                result += PinnedLibraryItem(
                    type = type,
                    key = key,
                    title = obj.optString("title"),
                    subtitle = obj.optString("subtitle"),
                    artworkUri = obj.optString("artworkUri").takeIf { it.isNotBlank() },
                    pinnedAtMs = obj.optLong("pinnedAtMs", 0L)
                )
            }
            result
        }.getOrDefault(emptyList())
    }
}
