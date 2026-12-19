package com.prathyushin.musicgallery.playback

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaConstants
import com.prathyushin.musicgallery.data.MusicGalleryDatabase
import com.prathyushin.musicgallery.model.Playlist
import com.prathyushin.musicgallery.model.Track

/**
 * Pure, testable Android Auto Media3 browse tree & voice-search resolver.
 * Exposes 4 driver-friendly top-level tabs (Songs, Favorites, Albums, Playlists)
 * plus drill-down navigation and hands-free search.
 */
@OptIn(UnstableApi::class)
object AndroidAutoLibraryBrowser {
    const val ROOT_ID = "mg_auto_root"
    const val NODE_SONGS = "mg_auto_songs"
    const val NODE_FAVORITES = "mg_auto_favorites"
    const val NODE_ALBUMS = "mg_auto_albums"
    const val NODE_PLAYLISTS = "mg_auto_playlists"
    const val PREFIX_ALBUM = "mg_auto_album:"
    const val PREFIX_PLAYLIST = "mg_auto_playlist:"

    fun rootItem(): MediaItem {
        val extras = Bundle().apply {
            putInt(
                MediaConstants.EXTRAS_KEY_CONTENT_STYLE_BROWSABLE,
                MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM
            )
            putInt(
                MediaConstants.EXTRAS_KEY_CONTENT_STYLE_PLAYABLE,
                MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM
            )
        }
        return MediaItem.Builder()
            .setMediaId(ROOT_ID)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle("Music Gallery")
                    .setIsBrowsable(true)
                    .setIsPlayable(false)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                    .setExtras(extras)
                    .build()
            )
            .build()
    }

    fun getChildren(
        parentId: String,
        tracks: List<Track>,
        favoriteIds: Set<Long>,
        playlists: List<Playlist>
    ): List<MediaItem> {
        return when {
            parentId == ROOT_ID -> listOf(
                browsableFolder(
                    id = NODE_SONGS,
                    title = "Songs",
                    subtitle = "${tracks.size} tracks",
                    mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED,
                    gridChildren = false
                ),
                browsableFolder(
                    id = NODE_FAVORITES,
                    title = "Favorites",
                    subtitle = "${tracks.count { it.id in favoriteIds }} liked",
                    mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS,
                    gridChildren = false
                ),
                browsableFolder(
                    id = NODE_ALBUMS,
                    title = "Albums",
                    subtitle = "${tracks.map { it.albumId }.distinct().size} albums",
                    mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_ALBUMS,
                    gridChildren = true
                ),
                browsableFolder(
                    id = NODE_PLAYLISTS,
                    title = "Playlists",
                    subtitle = "${playlists.size} playlists",
                    mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS,
                    gridChildren = false
                )
            )

            parentId == NODE_SONGS -> tracks.map { it.toPlayableMediaItem() }

            parentId == NODE_FAVORITES -> tracks
                .filter { it.id in favoriteIds }
                .map { it.toPlayableMediaItem() }

            parentId == NODE_ALBUMS -> tracks
                .groupBy { it.albumId }
                .values
                .sortedBy { it.firstOrNull()?.album?.lowercase().orEmpty() }
                .mapNotNull { albumTracks ->
                    val first = albumTracks.firstOrNull() ?: return@mapNotNull null
                    browsableFolder(
                        id = "$PREFIX_ALBUM${first.albumId}",
                        title = first.album,
                        subtitle = first.artist,
                        mediaType = MediaMetadata.MEDIA_TYPE_ALBUM,
                        artworkUri = first.artworkUri,
                        gridChildren = false
                    )
                }

            parentId == NODE_PLAYLISTS -> playlists.map { playlist ->
                val firstTrack = tracks.firstOrNull { it.id in playlist.trackIds }
                browsableFolder(
                    id = "$PREFIX_PLAYLIST${playlist.id}",
                    title = playlist.name,
                    subtitle = "${playlist.trackIds.size} songs",
                    mediaType = MediaMetadata.MEDIA_TYPE_PLAYLIST,
                    artworkUri = firstTrack?.artworkUri,
                    gridChildren = false
                )
            }

            parentId.startsWith(PREFIX_ALBUM) -> {
                val albumId = parentId.removePrefix(PREFIX_ALBUM).toLongOrNull() ?: return emptyList()
                tracks.filter { it.albumId == albumId }.map { it.toPlayableMediaItem() }
            }

            parentId.startsWith(PREFIX_PLAYLIST) -> {
                val playlistId = parentId.removePrefix(PREFIX_PLAYLIST).toLongOrNull() ?: return emptyList()
                val pl = playlists.firstOrNull { it.id == playlistId } ?: return emptyList()
                val byId = tracks.associateBy { it.id }
                pl.trackIds.mapNotNull { byId[it]?.toPlayableMediaItem() }
            }

            else -> emptyList()
        }
    }

    fun getItem(
        mediaId: String,
        tracks: List<Track>,
        favoriteIds: Set<Long>,
        playlists: List<Playlist>
    ): MediaItem? {
        if (mediaId == ROOT_ID) return rootItem()
        val topLevel = getChildren(ROOT_ID, tracks, favoriteIds, playlists).firstOrNull { it.mediaId == mediaId }
        if (topLevel != null) return topLevel
        val trackId = mediaId.toLongOrNull()
        if (trackId != null) {
            return tracks.firstOrNull { it.id == trackId }?.toPlayableMediaItem()
        }
        return null
    }

    fun search(query: String, tracks: List<Track>): List<MediaItem> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return tracks.take(25).map { it.toPlayableMediaItem() }
        return tracks.filter { t ->
            t.title.lowercase().contains(q) ||
                t.artist.lowercase().contains(q) ||
                t.album.lowercase().contains(q)
        }.take(40).map { it.toPlayableMediaItem() }
    }

    fun resolvePlayableItems(
        requested: List<MediaItem>,
        tracks: List<Track>
    ): List<MediaItem> {
        val byId = tracks.associateBy { it.id.toString() }
        return requested.map { item ->
            if (item.localConfiguration?.uri != null) {
                item
            } else {
                byId[item.mediaId]?.toPlayableMediaItem() ?: item
            }
        }
    }

    fun queryDeviceTracks(context: Context): List<Track> {
        val tracks = mutableListOf<Track>()
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION
        )
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"
        val sortOrder = "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"

        runCatching {
            context.contentResolver.query(collection, projection, selection, null, sortOrder)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val albumArtBase = Uri.parse("content://media/external/audio/albumart")

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val duration = cursor.getLong(durCol)
                    if (duration < com.prathyushin.musicgallery.data.LibraryAudioFilter.MIN_TRACK_DURATION_MS) continue
                    val albumId = cursor.getLong(albumIdCol)
                    val contentUri = ContentUris.withAppendedId(collection, id).toString()
                    val artworkUri = if (albumId > 0L) {
                        ContentUris.withAppendedId(albumArtBase, albumId).toString()
                    } else null
                    tracks += Track(
                        id = id,
                        title = cursor.getString(titleCol).orEmpty().ifBlank { "Unknown Title" },
                        artist = cursor.getString(artistCol).orEmpty().ifBlank { "Unknown Artist" },
                        album = cursor.getString(albumCol).orEmpty().ifBlank { "Unknown Album" },
                        albumId = albumId,
                        durationMs = duration,
                        contentUri = contentUri,
                        artworkUri = artworkUri
                    )
                }
            }
        }
        return tracks
    }

    fun loadSnapshot(
        context: Context,
        database: MusicGalleryDatabase
    ): Triple<List<Track>, Set<Long>, List<Playlist>> {
        val tracks = queryDeviceTracks(context)
        val favs = runCatching { database.getFavoriteIds() }.getOrDefault(emptySet())
        val playlists = runCatching { database.getPlaylists() }.getOrDefault(emptyList())
        return Triple(tracks, favs, playlists)
    }

    private fun Track.toPlayableMediaItem(): MediaItem {
        val uri = contentUri?.let { Uri.parse(it) } ?: Uri.EMPTY
        val artUri = artworkUri?.let { Uri.parse(it) }
        return MediaItem.Builder()
            .setMediaId(id.toString())
            .setUri(uri)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setArtist(artist)
                    .setAlbumTitle(album)
                    .setArtworkUri(artUri)
                    .setIsBrowsable(false)
                    .setIsPlayable(true)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
                    .build()
            )
            .build()
    }

    private fun browsableFolder(
        id: String,
        title: String,
        subtitle: String,
        mediaType: Int,
        artworkUri: String? = null,
        gridChildren: Boolean = false
    ): MediaItem {
        val extras = Bundle().apply {
            putInt(
                MediaConstants.EXTRAS_KEY_CONTENT_STYLE_BROWSABLE,
                if (gridChildren) {
                    MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_GRID_ITEM
                } else {
                    MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM
                }
            )
            putInt(
                MediaConstants.EXTRAS_KEY_CONTENT_STYLE_PLAYABLE,
                MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM
            )
        }
        return MediaItem.Builder()
            .setMediaId(id)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setSubtitle(subtitle)
                    .setArtworkUri(artworkUri?.let { Uri.parse(it) })
                    .setIsBrowsable(true)
                    .setIsPlayable(false)
                    .setMediaType(mediaType)
                    .setExtras(extras)
                    .build()
            )
            .build()
    }
}
